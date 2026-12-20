/* Custom Workbox Service Worker for PokéVault PWA (supports Android Periodic Background Sync). */
import { clientsClaim } from 'workbox-core';
import { ExpirationPlugin } from 'workbox-expiration';
import { cleanupOutdatedCaches, createHandlerBoundToURL, precacheAndRoute, type PrecacheEntry } from 'workbox-precaching';
import { NavigationRoute, registerRoute } from 'workbox-routing';
import { NetworkFirst } from 'workbox-strategies';

const PRICES_URL = 'https://vbagieta.github.io/cradmarket-prices/prices.json';
const SYNC_META_CACHE = 'pokevault-sync-meta';
const SYNC_META_URL = '/PokeVault/__pokevault_sync_meta__';
const PERIODIC_SYNC_TAG = 'pokevault-price-sync';
const ONE_SHOT_SYNC_TAG = 'pokevault-price-sync-once';
const MIN_SYNC_INTERVAL_MS = 6 * 60 * 60 * 1000;
const FULL_SYNC_INTERVAL_MS = 12 * 60 * 60 * 1000;
const SYNC_SLOT_HOURS = [6, 18];

interface SwScopeLike {
  __WB_MANIFEST: Array<string | PrecacheEntry>;
  skipWaiting(): void;
  addEventListener(type: string, listener: (event: SwEventLike) => void): void;
  clients: {
    matchAll(opts?: { type?: string; includeUncontrolled?: boolean }): Promise<Array<{ postMessage(msg: unknown): void }>>;
  };
}

interface SwEventLike {
  tag?: string;
  waitUntil(promise: Promise<unknown>): void;
}

interface SyncMeta {
  databaseImported: boolean;
  eurPlnRate: number;
  priceMetricMode: string;
  lastPriceSyncAtMillis: number;
  lastPriceGuideTag: string;
}

interface PriceEntry {
  trendEur: number | null;
  trendHoloEur: number | null;
  avg7Eur: number | null;
  lowEur: number | null;
  lowHoloEur: number | null;
}

interface CardRow {
  cardId: string;
  cardmarketProductId?: number | null;
  trendEur?: number | null;
  trendHoloEur?: number | null;
  avg7Eur?: number | null;
  lowEur?: number | null;
  lowHoloEur?: number | null;
  manualPricePln?: number | null;
  cardmarketUpdated?: string | null;
  priceUpdatedAt?: number;
}

interface SealedRow {
  sealedId: string;
  cardmarketProductId?: number | null;
  trendEur?: number | null;
  avg7Eur?: number | null;
  lowEur?: number | null;
  manualPricePln?: number | null;
  priceUpdatedAt?: number;
}

interface CollectionRow {
  cardId: string;
  variant: string;
  quantity: number;
  purchasePricePln: number;
}

interface SealedCollectionRow {
  sealedId: string;
  quantity: number;
  purchasePricePln: number;
}

const sw = self as unknown as SwScopeLike;

sw.skipWaiting();
clientsClaim();

precacheAndRoute((self as unknown as { __WB_MANIFEST: Array<string | PrecacheEntry> }).__WB_MANIFEST);
cleanupOutdatedCaches();
registerRoute(new NavigationRoute(createHandlerBoundToURL('index.html')));

registerRoute(
  /^https:\/\/vbagieta\.github\.io\/cradmarket-prices\/prices\.json/i,
  new NetworkFirst({
    cacheName: 'pokevault-prices',
    plugins: [new ExpirationPlugin({ maxEntries: 1, maxAgeSeconds: 24 * 60 * 60 })],
  }),
  'GET',
);

function posOrNull(v: unknown): number | null {
  if (typeof v !== 'number' || !Number.isFinite(v) || v <= 0) return null;
  return v;
}

function firstPos(...vals: Array<number | null | undefined>): number | null {
  for (const v of vals) {
    if (typeof v === 'number' && Number.isFinite(v) && v > 0) return v;
  }
  return null;
}

function validRate(v: unknown): number | null {
  if (typeof v !== 'number' || !Number.isFinite(v)) return null;
  return v >= 2.5 && v <= 8.0 ? v : null;
}

function localDateKey(now: number): string {
  const d = new Date(now);
  const p = (n: number) => String(n).padStart(2, '0');
  return `${d.getFullYear()}-${p(d.getMonth() + 1)}-${p(d.getDate())}`;
}

function lastSlotBoundary(now: number): number {
  const d = new Date(now);
  const candidates: number[] = [];
  for (const dayOffset of [0, -1]) {
    for (const h of SYNC_SLOT_HOURS) {
      const t = new Date(d.getFullYear(), d.getMonth(), d.getDate() + dayOffset, h, 0, 0, 0).getTime();
      if (t <= now) candidates.push(t);
    }
  }
  return Math.max(...candidates);
}

function isSyncDue(lastSyncAt: number, now: number): boolean {
  if (lastSyncAt <= 0) return true;
  const elapsed = now - lastSyncAt;
  if (elapsed < MIN_SYNC_INTERVAL_MS) return false;
  if (elapsed >= FULL_SYNC_INTERVAL_MS) return true;
  return lastSlotBoundary(now) > lastSyncAt;
}

function idbReq<T>(req: IDBRequest<T>): Promise<T> {
  return new Promise((resolve, reject) => {
    req.onsuccess = () => resolve(req.result);
    req.onerror = () => reject(req.error);
  });
}

function idbDone(tx: IDBTransaction): Promise<void> {
  return new Promise((resolve, reject) => {
    tx.oncomplete = () => resolve();
    tx.onerror = () => reject(tx.error);
    tx.onabort = () => reject(tx.error);
  });
}

function openVaultDb(): Promise<IDBDatabase> {
  return new Promise((resolve, reject) => {
    const req = indexedDB.open('pokevault');
    req.onsuccess = () => resolve(req.result);
    req.onerror = () => reject(req.error);
  });
}

function effectiveCardEur(card: CardRow, variant: string, mode: string): number | null {
  const isHolo = variant === 'HOLO' || variant === 'FIRST_EDITION' || variant === 'REVERSE_HOLO';
  if (mode === 'AVG') {
    return isHolo
      ? firstPos(card.avg7Eur, card.trendHoloEur, card.trendEur, card.lowHoloEur, card.lowEur)
      : firstPos(card.avg7Eur, card.trendEur, card.lowEur, card.trendHoloEur);
  }
  if (mode === 'LOW') {
    return isHolo
      ? firstPos(card.lowHoloEur, card.lowEur, card.trendHoloEur, card.trendEur, card.avg7Eur)
      : firstPos(card.lowEur, card.trendEur, card.avg7Eur, card.lowHoloEur);
  }
  return isHolo
    ? firstPos(card.trendHoloEur, card.trendEur, card.avg7Eur, card.lowHoloEur, card.lowEur)
    : firstPos(card.trendEur, card.avg7Eur, card.lowEur, card.trendHoloEur);
}

function effectiveSealedEur(sealed: SealedRow, mode: string): number | null {
  if (mode === 'AVG') return firstPos(sealed.avg7Eur, sealed.trendEur, sealed.lowEur);
  if (mode === 'LOW') return firstPos(sealed.lowEur, sealed.trendEur, sealed.avg7Eur);
  return firstPos(sealed.trendEur, sealed.avg7Eur, sealed.lowEur);
}

async function readMeta(): Promise<SyncMeta | null> {
  try {
    const cache = await caches.open(SYNC_META_CACHE);
    const res = await cache.match(SYNC_META_URL);
    if (!res) return null;
    const raw = (await res.json()) as Partial<SyncMeta>;
    return {
      databaseImported: Boolean(raw.databaseImported),
      eurPlnRate: validRate(raw.eurPlnRate) ?? 4.3,
      priceMetricMode: typeof raw.priceMetricMode === 'string' ? raw.priceMetricMode : 'TREND',
      lastPriceSyncAtMillis: typeof raw.lastPriceSyncAtMillis === 'number' ? raw.lastPriceSyncAtMillis : 0,
      lastPriceGuideTag: typeof raw.lastPriceGuideTag === 'string' ? raw.lastPriceGuideTag : '',
    };
  } catch {
    return null;
  }
}

async function writeMeta(meta: SyncMeta): Promise<void> {
  const cache = await caches.open(SYNC_META_CACHE);
  await cache.put(
    SYNC_META_URL,
    new Response(JSON.stringify(meta), { headers: { 'Content-Type': 'application/json' } }),
  );
}

async function runBackgroundPriceSync(force = false): Promise<void> {
  const meta = await readMeta();
  if (!meta || !meta.databaseImported) return;
  const now = Date.now();
  if (!force && !isSyncDue(meta.lastPriceSyncAtMillis, now)) return;

  const res = await fetch(PRICES_URL, { cache: 'no-cache' });
  if (!res.ok) return;
  const json = (await res.json()) as {
    updated_at?: string;
    source_date?: string;
    eur_pln?: number;
    fields?: string[];
    prices?: Record<string, unknown[]>;
  };
  if (!json.prices || typeof json.prices !== 'object') return;

  const fields = Array.isArray(json.fields)
    ? json.fields.map((f) => String(f).toLowerCase())
    : ['avg', 'low', 'trend', 'avg1', 'avg7', 'avg30'];
  const iAvg = fields.indexOf('avg');
  const iLow = fields.indexOf('low');
  const iTrend = fields.indexOf('trend');
  const iAvg7 = fields.indexOf('avg7');
  const iAvg30 = fields.indexOf('avg30');
  const iAvgHolo = fields.indexOf('avg-holo');
  const iLowHolo = fields.indexOf('low-holo');
  const iTrendHolo = fields.indexOf('trend-holo');

  const updatedAt = typeof json.updated_at === 'string' ? json.updated_at : typeof json.source_date === 'string' ? json.source_date : null;
  const eurPlnRate = validRate(json.eur_pln) ?? meta.eurPlnRate;
  const pricesMap = json.prices;

  const lookupPrice = (pid: number): PriceEntry | null => {
    const row = pricesMap[String(pid)];
    if (!Array.isArray(row)) return null;
    const at = (idx: number): unknown => (idx >= 0 && idx < row.length ? row[idx] : null);
    const avg = posOrNull(at(iAvg));
    const low = posOrNull(at(iLow));
    const trend = posOrNull(at(iTrend));
    const avg7 = posOrNull(at(iAvg7));
    const avg30 = posOrNull(at(iAvg30));
    const avgHolo = posOrNull(at(iAvgHolo));
    const lowHolo = posOrNull(at(iLowHolo));
    const trendHolo = posOrNull(at(iTrendHolo));
    const entry: PriceEntry = {
      trendEur: trend ?? avg ?? avg7 ?? avg30,
      trendHoloEur: trendHolo ?? avgHolo,
      avg7Eur: avg7 ?? avg ?? avg30,
      lowEur: low,
      lowHoloEur: lowHolo,
    };
    if (entry.trendEur || entry.trendHoloEur || entry.avg7Eur || entry.lowEur || entry.lowHoloEur) {
      return entry;
    }
    return null;
  };

  const db = await openVaultDb();
  try {
    const required = ['cards_catalog', 'sealed_products', 'collection_items', 'sealed_collection_items', 'portfolio_snapshots'];
    if (!required.every((s) => db.objectStoreNames.contains(s))) return;

    const readTx = db.transaction(required, 'readonly');
    const [cards, sealed, ownedCards, ownedSealed] = await Promise.all([
      idbReq<CardRow[]>(readTx.objectStore('cards_catalog').getAll()),
      idbReq<SealedRow[]>(readTx.objectStore('sealed_products').getAll()),
      idbReq<CollectionRow[]>(readTx.objectStore('collection_items').getAll()),
      idbReq<SealedCollectionRow[]>(readTx.objectStore('sealed_collection_items').getAll()),
    ]);

    const updatedCards: CardRow[] = [];
    const cardById = new Map<string, CardRow>();
    for (const c of cards) {
      let next = c;
      if (c.cardmarketProductId != null && c.cardmarketProductId > 0) {
        const entry = lookupPrice(c.cardmarketProductId);
        if (entry) {
          next = {
            ...c,
            trendEur: entry.trendEur,
            trendHoloEur: entry.trendHoloEur,
            avg7Eur: entry.avg7Eur,
            lowEur: entry.lowEur,
            lowHoloEur: entry.lowHoloEur,
            cardmarketUpdated: updatedAt,
            priceUpdatedAt: now,
          };
          updatedCards.push(next);
        }
      }
      cardById.set(next.cardId, next);
    }

    const updatedSealed: SealedRow[] = [];
    const sealedById = new Map<string, SealedRow>();
    for (const s of sealed) {
      let next = s;
      if (s.cardmarketProductId != null && s.cardmarketProductId > 0) {
        const entry = lookupPrice(s.cardmarketProductId);
        if (entry) {
          next = {
            ...s,
            trendEur: entry.trendEur,
            avg7Eur: entry.avg7Eur,
            lowEur: entry.lowEur,
            priceUpdatedAt: now,
          };
          updatedSealed.push(next);
        }
      }
      sealedById.set(next.sealedId, next);
    }

    // Write updated cards/sealed in small transactions
    for (let i = 0; i < updatedCards.length; i += 500) {
      const tx = db.transaction('cards_catalog', 'readwrite');
      const store = tx.objectStore('cards_catalog');
      for (const row of updatedCards.slice(i, i + 500)) store.put(row);
      await idbDone(tx);
    }
    for (let i = 0; i < updatedSealed.length; i += 500) {
      const tx = db.transaction('sealed_products', 'readwrite');
      const store = tx.objectStore('sealed_products');
      for (const row of updatedSealed.slice(i, i + 500)) store.put(row);
      await idbDone(tx);
    }

    // Record today's portfolio snapshot if user owns anything
    if (ownedCards.length > 0 || ownedSealed.length > 0) {
      let totalValuePln = 0;
      let totalCostPln = 0;
      let totalCopies = 0;
      for (const item of ownedCards) {
        const c = cardById.get(item.cardId);
        if (!c) continue;
        const unitPln = posOrNull(c.manualPricePln) ?? (effectiveCardEur(c, item.variant, meta.priceMetricMode) ?? 0) * eurPlnRate;
        totalValuePln += unitPln * item.quantity;
        totalCostPln += (item.purchasePricePln || 0) * item.quantity;
        totalCopies += item.quantity;
      }
      for (const item of ownedSealed) {
        const s = sealedById.get(item.sealedId);
        if (!s) continue;
        const unitPln = posOrNull(s.manualPricePln) ?? (effectiveSealedEur(s, meta.priceMetricMode) ?? 0) * eurPlnRate;
        totalValuePln += unitPln * item.quantity;
        totalCostPln += (item.purchasePricePln || 0) * item.quantity;
        totalCopies += item.quantity;
      }
      const snapTx = db.transaction('portfolio_snapshots', 'readwrite');
      snapTx.objectStore('portfolio_snapshots').put({
        dateKey: localDateKey(now),
        totalValuePln,
        totalValueEur: eurPlnRate > 0 ? totalValuePln / eurPlnRate : 0,
        totalCostPln,
        eurPlnRate,
        totalCardsCount: totalCopies,
        recordedAt: now,
      });
      await idbDone(snapTx);
    }

    const nextMeta: SyncMeta = {
      ...meta,
      eurPlnRate,
      lastPriceSyncAtMillis: now,
      lastPriceGuideTag: updatedAt ?? meta.lastPriceGuideTag,
    };
    await writeMeta(nextMeta);

    const clients = await sw.clients.matchAll({ type: 'window', includeUncontrolled: true });
    for (const c of clients) {
      c.postMessage({ type: 'PRICE_SYNC_COMPLETE', syncedAtMillis: now, eurPlnRate });
    }
  } finally {
    db.close();
  }
}

sw.addEventListener('periodicsync', (event) => {
  if (event.tag === PERIODIC_SYNC_TAG) {
    event.waitUntil(runBackgroundPriceSync(false).catch(() => undefined));
  }
});

sw.addEventListener('sync', (event) => {
  if (event.tag === ONE_SHOT_SYNC_TAG) {
    event.waitUntil(runBackgroundPriceSync(false).catch(() => undefined));
  }
});
