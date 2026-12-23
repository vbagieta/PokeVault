import 'fake-indexeddb/auto';
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';
import { db } from './db';
import { resetDb } from './testUtils';
import { makeCard, makeSealed } from './models';
import { fetchPriceGuide, parsePriceEntry, parsePriceGuide, CARDMARKET_PRICE_GUIDE_URL, entryHasAnyPrice } from './priceGuide';
import { addCardToCollection, importPriceGuideFromFile, priceSyncStore, syncCollectionPricesAndRecordSnapshot, healOwnedCardsMetadataFromCatalog } from './repository';
import { prefsStore } from './prefs';

const GUIDE = {
  version: 1,
  createdAt: '2026-12-16T02:36:51+0100',
  priceGuides: [
    { idProduct: 111, avg: 1.5, low: 0.5, trend: 1.2, avg1: 1, avg7: 1.4, avg30: 1.6, 'avg-holo': 3, 'low-holo': 2, 'trend-holo': 0 },
    { idProduct: 112, avg: null, low: null, trend: null, avg7: null, avg30: 0.9 },
    { idProduct: 113, avg: 0, low: 0, trend: 0 },
    { idProduct: 900, avg: 45, low: 40, trend: 42 },
    { idProduct: 999, avg: 10, low: 9, trend: 9.5 }, // not in our catalog
  ],
};

beforeEach(async () => {
  await resetDb();
  priceSyncStore.set({ running: false, lastError: null, manualFileSuggested: false });
  vi.stubGlobal('fetch', vi.fn(async () => {
    throw new TypeError('Failed to fetch');
  }));
});
afterEach(() => vi.unstubAllGlobals());

describe('price guide parsing', () => {
  it('matches idProduct and resolves fallbacks like Android', () => {
    const e = parsePriceEntry(GUIDE.priceGuides[0], new Set([111]))!;
    expect(e).toEqual({ idProduct: 111, trendEur: 1.2, trendHoloEur: 3, avg7Eur: 1.5, lowEur: 0.5, lowHoloEur: 2 });
    // trend-holo 0 → falls back to avg-holo; avg preferred over avg7 for avg7Eur
    const e2 = parsePriceEntry(GUIDE.priceGuides[1], new Set([112]))!;
    expect(e2).toMatchObject({ trendEur: null, avg7Eur: 0.9 });
    expect(parsePriceEntry(GUIDE.priceGuides[0], new Set([5]))).toBeNull();
    expect(entryHasAnyPrice(parsePriceEntry(GUIDE.priceGuides[2], new Set([113]))!)).toBe(false);
  });

  it('parsePriceGuide keeps only target ids with any price', () => {
    const r = parsePriceGuide(GUIDE, new Set([111, 112, 113, 900]));
    expect([...r.pricesByProductId.keys()].sort()).toEqual([111, 112, 900]);
    expect(r.createdAt).toBe('2026-12-16T02:36:51+0100');
    expect(r.remoteVersionTag).toBe(r.createdAt);
    expect(() => parsePriceGuide({}, new Set([1]))).toThrow();
  });
});

describe('price guide fetch', () => {
  it('returns a typed network error on fetch/CORS failure', async () => {
    const r = await fetchPriceGuide(new Set([111]), { forceDownload: true });
    expect(r.ok).toBe(false);
    if (!r.ok) expect(r.error.kind).toBe('network');
  });

  it('downloads, parses and tags via headers', async () => {
    const fetchMock = vi.fn(async (_url: string, init?: RequestInit) => {
      expect(init?.method ?? 'GET').toBe('GET');
      return new Response(JSON.stringify(GUIDE), { status: 200, headers: { ETag: '"abc"', 'Last-Modified': 'Wed' } });
    });
    vi.stubGlobal('fetch', fetchMock);
    const r = await fetchPriceGuide(new Set([111]), { forceDownload: true });
    expect(r.ok).toBe(true);
    if (r.ok) {
      expect(r.value.remoteVersionTag).toBe('abc|Wed');
      expect(r.value.pricesByProductId.get(111)?.trendEur).toBe(1.2);
    }
    expect(fetchMock).toHaveBeenCalledWith(CARDMARKET_PRICE_GUIDE_URL, expect.anything());
  });

  it('http error → kind http; HEAD tag equal → notModified', async () => {
    vi.stubGlobal('fetch', vi.fn(async () => new Response('x', { status: 503 })));
    const r = await fetchPriceGuide(new Set([1]), { forceDownload: true });
    expect(r).toMatchObject({ ok: false, error: { kind: 'http', status: 503 } });
    vi.stubGlobal('fetch', vi.fn(async () => new Response(null, { status: 200, headers: { ETag: '"t1"' } })));
    const nm = await fetchPriceGuide(new Set([1]), { lastKnownTag: 't1' });
    expect(nm).toMatchObject({ ok: true, value: { notModified: true } });
  });
});

async function seed() {
  await db.cards_catalog.bulkPut([
    makeCard({ cardId: 'c111', setId: 's', name: 'A', cardmarketProductId: 111 }),
    makeCard({ cardId: 'c112', setId: 's', name: 'B', cardmarketProductId: 112, trendEur: 9 }),
    makeCard({ cardId: 'cnone', setId: 's', name: 'C' }),
  ]);
  await db.sealed_products.put(makeSealed({ sealedId: 'etb', setId: 's', name: 'ETB', cardmarketProductId: 900 }));
}

describe('price guide application', () => {
  it('importPriceGuideFromFile matches idProduct==cardmarketId for cards and sealed', async () => {
    await seed();
    await addCardToCollection((await db.cards_catalog.get('c111'))!, 'NORMAL', 'NM', 2);
    const file = new Blob([JSON.stringify(GUIDE)], { type: 'application/json' });
    const res = await importPriceGuideFromFile(file);
    expect(res.ok).toBe(true);
    if (!res.ok) return;
    expect(res.value).toMatchObject({ checkedCount: 3, pricedCount: 3 });
    const c = (await db.cards_catalog.get('c111'))!;
    expect(c).toMatchObject({ trendEur: 1.2, trendHoloEur: 3, avg7Eur: 1.5, lowEur: 0.5, lowHoloEur: 2, cardmarketUpdated: GUIDE.createdAt });
    expect(c.priceUpdatedAt).toBeGreaterThan(0);
    // plain overwrite semantic of updateCardPricingByProductId
    expect(await db.cards_catalog.get('c112')).toMatchObject({ trendEur: null, avg7Eur: 0.9 });
    expect((await db.cards_catalog.get('cnone'))!.trendEur).toBeNull();
    expect(await db.sealed_products.get('etb')).toMatchObject({ trendEur: 42, avg7Eur: 45, lowEur: 40 });
    expect(prefsStore.get().lastPriceGuideTag).toBe(GUIDE.createdAt);
    expect(prefsStore.get().lastPriceSyncAtMillis).toBeGreaterThan(0);
    // snapshot recorded with fresh value in default AVG mode: 2 × 1.5 EUR × 4.30
    const snap = (await db.portfolio_snapshots.toArray())[0];
    expect(snap.totalValuePln).toBeCloseTo(2 * 1.5 * 4.3);
  });

  it('invalid file → typed parse error', async () => {
    await seed();
    const bad = await importPriceGuideFromFile(new Blob(['not json']));
    expect(bad).toMatchObject({ ok: false, guideError: { kind: 'parse' } });
    const wrong = await importPriceGuideFromFile(new Blob(['{"a":1}']));
    expect(wrong).toMatchObject({ ok: false, guideError: { kind: 'parse' } });
  });

  it('automatic sync on network failure suggests manual file import', async () => {
    await seed();
    const res = await syncCollectionPricesAndRecordSnapshot(true);
    expect(res.ok).toBe(false);
    expect(priceSyncStore.get()).toMatchObject({ running: false, manualFileSuggested: true });
    expect(priceSyncStore.get().lastError?.guideError?.kind).toBe('network');
  });

  it('parsePriceGuide supports compact cradmarket-prices format with embedded eur_pln and holo fields', () => {
    const compact = {
      updated_at: '2026-12-20T14:00:32Z',
      source_date: '2026-12-20T02:41:23+0100',
      currency: 'EUR',
      eur_pln: 4.447,
      eur_pln_date: '2026-12-18',
      fields: ['avg', 'low', 'trend', 'avg1', 'avg7', 'avg30', 'avg-holo', 'low-holo', 'trend-holo'],
      count: 3,
      prices: {
        '111': [1.5, 0.5, 1.2, 1.0, 1.4, 1.6, 3.0, 2.0, 0],
        '112': [null, null, null, null, null, 0.9, null, null, null],
        '113': [0, 0, 0, 0, 0, 0, 0, 0, 0],
        '999': [10, 9, 9.5, null, null, null, null, null, null],
      },
    };
    const r = parsePriceGuide(compact, new Set([111, 112, 113]));
    expect([...r.pricesByProductId.keys()].sort()).toEqual([111, 112]);
    expect(r.pricesByProductId.get(111)).toEqual({
      idProduct: 111,
      trendEur: 1.2,
      trendHoloEur: 3.0,
      avg7Eur: 1.5,
      lowEur: 0.5,
      lowHoloEur: 2.0,
    });
    // trendEur matches Android (trend ?? avg only), avg7Eur falls back to avg30
    expect(r.pricesByProductId.get(112)).toMatchObject({ trendEur: null, avg7Eur: 0.9 });
    expect(r.eurPlnRate).toBe(4.447);
    expect(r.eurPlnDate).toBe('2026-12-18');
    expect(r.createdAt).toBe('2026-12-20T14:00:32Z');
  });

  it('automatic sync uses embedded eur_pln from prices.json without calling NBP', async () => {
    await seed();
    const compact = {
      updated_at: '2026-12-20T14:00:32Z',
      eur_pln: 4.45,
      eur_pln_date: '2026-12-18',
      fields: ['avg', 'low', 'trend', 'avg1', 'avg7', 'avg30'],
      prices: {
        '111': [1.5, 0.5, 1.2, 1.0, 1.4, 1.6],
        '900': [45, 40, 42, null, 44, null],
      },
    };
    const fetchMock = vi.fn(async (url: string) => {
      if (url.includes('nbp.pl')) throw new Error('NBP should not be called when eur_pln is embedded');
      return new Response(JSON.stringify(compact), { status: 200 });
    });
    vi.stubGlobal('fetch', fetchMock);
    const res = await syncCollectionPricesAndRecordSnapshot(true);
    expect(res).toMatchObject({ ok: true, value: { pricedCount: 2, eurPlnRate: 4.45 } });
    expect(prefsStore.get().eurPlnRate).toBe(4.45);
    expect(fetchMock).toHaveBeenCalledTimes(1);
  });

  it('automatic sync success uses NBP rate and guide', async () => {
    await seed();
    vi.stubGlobal('fetch', vi.fn(async (url: string) => {
      if (url.includes('nbp.pl')) return new Response(JSON.stringify({ rates: [{ mid: 4.5 }] }), { status: 200 });
      return new Response(JSON.stringify(GUIDE), { status: 200 });
    }));
    const res = await syncCollectionPricesAndRecordSnapshot(true);
    expect(res).toMatchObject({ ok: true, value: { pricedCount: 3, eurPlnRate: 4.5 } });
    expect(prefsStore.get().eurPlnRate).toBe(4.5);
    expect(priceSyncStore.get().manualFileSuggested).toBe(false);
  });

  it('heal re-links owned cards without product id to catalog entries', async () => {
    await db.cards_catalog.bulkPut([
      makeCard({ cardId: 'new-1', setId: 's2', setName: 'Set', name: 'Pika', apiCardId: 'api-1', cardmarketProductId: 111, trendEur: 5 }),
      makeCard({ cardId: 'old-1', setId: 's1', setName: 'Set', name: 'Pika', apiCardId: 'api-1' }),
    ]);
    await db.collection_items.add({ cardId: 'old-1', variant: 'NORMAL', condition: 'NM', quantity: 1, purchasePricePln: 0, addedAt: 1 });
    await healOwnedCardsMetadataFromCatalog();
    expect(await db.cards_catalog.get('old-1')).toMatchObject({ cardmarketProductId: 111, trendEur: 5 });
  });
});
