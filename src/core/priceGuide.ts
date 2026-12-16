/**
 * Cardmarket price guide client (port of CardmarketPriceGuideClient.kt) + NBP EUR/PLN rate.
 *
 * Browser caveat: downloads.s3.cardmarket.com may not send CORS headers. In that case
 * `fetchPriceGuide` resolves `{ok:false, error:{kind:'network'}}` and the UI should offer
 * `importPriceGuideFromFile(file)` (repository.ts) so the user can load price_guide_6.json manually.
 */

export const CARDMARKET_PRICE_GUIDE_URL =
  'https://downloads.s3.cardmarket.com/productCatalog/priceGuide/price_guide_6.json';
export const NBP_EUR_RATE_URL = 'https://api.nbp.pl/api/exchangerates/rates/a/eur/?format=json';

export interface CardmarketPriceEntry {
  idProduct: number;
  trendEur: number | null;
  trendHoloEur: number | null;
  avg7Eur: number | null;
  lowEur: number | null;
  lowHoloEur: number | null;
}

export const entryHasAnyPrice = (e: CardmarketPriceEntry): boolean =>
  [e.trendEur, e.trendHoloEur, e.avg7Eur, e.lowEur, e.lowHoloEur].some((v) => v != null && v > 0);

export interface CardmarketPriceGuideResult {
  createdAt: string | null;
  remoteVersionTag: string | null;
  notModified: boolean;
  pricesByProductId: Map<number, CardmarketPriceEntry>;
}

export type PriceGuideErrorKind =
  | 'network' // fetch failed (offline / CORS blocked / timeout)
  | 'http' // non-200 status
  | 'parse'; // body is not a valid price guide

export interface PriceGuideError {
  kind: PriceGuideErrorKind;
  message: string;
  status?: number;
}

export type PriceGuideFetchResult =
  | { ok: true; value: CardmarketPriceGuideResult }
  | { ok: false; error: PriceGuideError };

const num = (v: unknown): number | null => {
  if (v == null || v === '') return null;
  const n = typeof v === 'number' ? v : Number(v);
  return Number.isFinite(n) ? n : null;
};
const posOrNull = (v: number | null): number | null => (v != null && v > 0 ? v : null);

/** Port of readSinglePriceEntry (null when not in `targetProductIds`). */
export function parsePriceEntry(raw: Record<string, unknown>, targetProductIds: ReadonlySet<number>): CardmarketPriceEntry | null {
  const idProduct = num(raw.idProduct) ?? -1;
  if (idProduct <= 0 || !targetProductIds.has(idProduct)) return null;
  const avg = num(raw.avg);
  const low = num(raw.low);
  const trend = num(raw.trend);
  const avg7 = num(raw.avg7);
  const avg30 = num(raw.avg30);
  const avgHolo = num(raw['avg-holo']);
  const lowHolo = num(raw['low-holo']);
  const trendHolo = num(raw['trend-holo']);
  return {
    idProduct,
    trendEur: posOrNull(trend) ?? posOrNull(avg),
    trendHoloEur: posOrNull(trendHolo) ?? posOrNull(avgHolo),
    avg7Eur: posOrNull(avg) ?? posOrNull(avg7) ?? posOrNull(avg30),
    lowEur: posOrNull(low),
    lowHoloEur: posOrNull(lowHolo),
  };
}

/** Port of parsePriceGuideStream operating on the parsed JSON ({createdAt, priceGuides:[...]}). */
export function parsePriceGuide(json: unknown, targetProductIds: ReadonlySet<number>): CardmarketPriceGuideResult {
  if (!json || typeof json !== 'object') throw new Error('Nieprawidłowy plik cen Cardmarket.');
  const obj = json as Record<string, unknown>;
  const guides = obj.priceGuides;
  if (!Array.isArray(guides)) throw new Error('Plik cen Cardmarket nie zawiera pola priceGuides.');
  const createdAt = typeof obj.createdAt === 'string' ? obj.createdAt : null;
  const matched = new Map<number, CardmarketPriceEntry>();
  for (const g of guides) {
    if (!g || typeof g !== 'object') continue;
    const entry = parsePriceEntry(g as Record<string, unknown>, targetProductIds);
    if (entry && entryHasAnyPrice(entry)) matched.set(entry.idProduct, entry);
  }
  return { createdAt, remoteVersionTag: createdAt, notModified: false, pricesByProductId: matched };
}

async function timedFetch(url: string, init: RequestInit, timeoutMs: number): Promise<Response> {
  const ctrl = typeof AbortController !== 'undefined' ? new AbortController() : null;
  const timer = ctrl ? setTimeout(() => ctrl.abort(), timeoutMs) : null;
  try {
    return await fetch(url, { ...init, signal: ctrl?.signal });
  } finally {
    if (timer) clearTimeout(timer);
  }
}

function versionTagFromHeaders(res: Response): string | null {
  const etag = res.headers.get('ETag')?.trim().replace(/^"+|"+$/g, '') ?? '';
  const lastMod = res.headers.get('Last-Modified')?.trim() ?? '';
  const tag = [etag, lastMod].filter((s) => s.length > 0).join('|');
  return tag.length > 0 ? tag : null;
}

/** HEAD check; null when unknown (CORS hides headers) or request failed. */
export async function checkRemoteVersionTag(): Promise<string | null> {
  try {
    const res = await timedFetch(CARDMARKET_PRICE_GUIDE_URL, { method: 'HEAD' }, 8000);
    if (!res.ok) return null;
    return versionTagFromHeaders(res);
  } catch {
    return null;
  }
}

/**
 * Download the price guide and return prices only for `targetProductIds`.
 * If `lastKnownTag` equals the server's tag (and !forceDownload) → `notModified`.
 */
export async function fetchPriceGuide(
  targetProductIds: ReadonlySet<number>,
  opts: { lastKnownTag?: string | null; forceDownload?: boolean } = {},
): Promise<PriceGuideFetchResult> {
  const { lastKnownTag = null, forceDownload = false } = opts;
  if (targetProductIds.size === 0) {
    return {
      ok: true,
      value: { createdAt: null, remoteVersionTag: lastKnownTag, notModified: true, pricesByProductId: new Map() },
    };
  }
  if (!forceDownload && lastKnownTag) {
    const current = await checkRemoteVersionTag();
    if (current != null && current === lastKnownTag) {
      return {
        ok: true,
        value: { createdAt: null, remoteVersionTag: current, notModified: true, pricesByProductId: new Map() },
      };
    }
  }
  let res: Response;
  try {
    res = await timedFetch(CARDMARKET_PRICE_GUIDE_URL, { method: 'GET', headers: { Accept: 'application/json' } }, 120000);
  } catch (e) {
    return {
      ok: false,
      error: {
        kind: 'network',
        message:
          'Nie udało się pobrać pliku cen Cardmarket (brak sieci lub blokada CORS). Wczytaj plik price_guide_6.json ręcznie.',
      },
    };
  }
  if (!res.ok) {
    return { ok: false, error: { kind: 'http', status: res.status, message: `Cardmarket zwrócił błąd HTTP ${res.status}.` } };
  }
  try {
    const versionTag = versionTagFromHeaders(res);
    const parsed = parsePriceGuide(await res.json(), targetProductIds);
    return { ok: true, value: { ...parsed, remoteVersionTag: versionTag ?? parsed.createdAt } };
  } catch (e) {
    return { ok: false, error: { kind: 'parse', message: e instanceof Error ? e.message : String(e) } };
  }
}

/** NBP EUR/PLN mid rate (accepted range 2.5..8.0) or null. */
export async function fetchEurPlnRate(): Promise<number | null> {
  try {
    const res = await timedFetch(NBP_EUR_RATE_URL, { headers: { Accept: 'application/json' } }, 8000);
    if (!res.ok) return null;
    const json = (await res.json()) as { rates?: { mid?: number }[] };
    const mid = json.rates?.[0]?.mid;
    return typeof mid === 'number' && mid >= 2.5 && mid <= 8.0 ? mid : null;
  } catch {
    return null;
  }
}

// ───────────────────────── Sync schedule (replaces Android JobScheduler) ─────────────────────────

export const PRICE_SYNC_MIN_INTERVAL_MS = 6 * 60 * 60 * 1000; // checkAndSyncCardmarketPricesIfDue
export const PRICE_SYNC_INTERVAL_MS = 12 * 60 * 60 * 1000; // periodic job interval (twice a day)
/** Local-time sync slots ("morning & evening"). */
export const PRICE_SYNC_SLOT_HOURS = [8, 20];

/** Most recent slot boundary (local time) at or before `now`. */
export function lastSlotBoundary(now: number): number {
  const d = new Date(now);
  const candidates: number[] = [];
  for (const dayOffset of [0, -1]) {
    for (const h of PRICE_SYNC_SLOT_HOURS) {
      const t = new Date(d.getFullYear(), d.getMonth(), d.getDate() + dayOffset, h, 0, 0, 0).getTime();
      if (t <= now) candidates.push(t);
    }
  }
  return Math.max(...candidates);
}

/**
 * Is an automatic price check due? Never synced → yes. Otherwise at least 6h since last sync AND
 * (≥12h elapsed OR a morning/evening slot boundary passed since last sync).
 */
export function isPriceSyncDue(lastSyncAtMillis: number, now: number = Date.now()): boolean {
  if (lastSyncAtMillis <= 0) return true;
  const elapsed = now - lastSyncAtMillis;
  if (elapsed < PRICE_SYNC_MIN_INTERVAL_MS) return false;
  if (elapsed >= PRICE_SYNC_INTERVAL_MS) return true;
  return lastSlotBoundary(now) > lastSyncAtMillis;
}
