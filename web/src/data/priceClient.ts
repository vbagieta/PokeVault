// Client for https://vbagieta.github.io/cradmarket-prices/prices.json
// Exact schema from cradmarket-prices/fetch_prices.py:
// {
//   updated_at, source_date, currency: "EUR", eur_pln, eur_pln_date,
//   fields: ["avg", "low", "trend", "avg1", "avg7", "avg30", "avg-holo", "low-holo", "trend-holo"],
//   count, prices: { "<idProduct>": [avg, low, trend, avg1, avg7, avg30, avg-holo, low-holo, trend-holo] }
// }

import { getDb } from './db';

export const PRICES_JSON_URL = 'https://vbagieta.github.io/cradmarket-prices/prices.json';
const PRICE_CACHE_KV_KEY = 'prices_json_cache_v1';
const CACHE_TTL_MS = 12 * 60 * 60 * 1000;

export interface CardmarketPriceEntry {
  idProduct: number;
  trendEur: number | null;
  trendHoloEur: number | null;
  avg7Eur: number | null;
  lowEur: number | null;
  lowHoloEur: number | null;
}

export function entryHasAnyPrice(entry: CardmarketPriceEntry | null | undefined): entry is CardmarketPriceEntry {
  if (!entry) return false;
  return [entry.trendEur, entry.trendHoloEur, entry.avg7Eur, entry.lowEur, entry.lowHoloEur].some(
    (v) => typeof v === 'number' && Number.isFinite(v) && v > 0
  );
}

interface RawPricesPayload {
  updated_at?: string;
  source_date?: string;
  currency?: string;
  eur_pln?: number;
  eur_pln_date?: string;
  fields?: string[];
  count?: number;
  prices?: Record<string, (number | null)[]>;
}

interface CachedPricesRecord {
  fetchedAt: number;
  tag: string;
  sourceDate: string | null;
  eurPln: number | null;
  eurPlnDate: string | null;
  fields: string[];
  prices: Record<string, (number | null)[]>;
}

export interface PriceGuideResult {
  createdAt: string | null;
  remoteVersionTag: string | null;
  eurPlnRate: number | null;
  eurPlnDate: string | null;
  notModified: boolean;
  pricesByProductId: Map<number, CardmarketPriceEntry>;
}

const DEFAULT_FIELDS = ['avg', 'low', 'trend', 'avg1', 'avg7', 'avg30', 'avg-holo', 'low-holo', 'trend-holo'];

function pos(v: unknown): number | null {
  if (typeof v !== 'number' || !Number.isFinite(v) || v <= 0) return null;
  return v;
}

function mapRowToEntry(idProduct: number, row: (number | null)[], fields: string[]): CardmarketPriceEntry | null {
  if (!Array.isArray(row)) return null;
  const idx = (name: string) => fields.indexOf(name);
  const get = (name: string): number | null => {
    const i = idx(name);
    return i >= 0 ? pos(row[i]) : null;
  };
  const avg = get('avg');
  const low = get('low');
  const trend = get('trend');
  const avg7 = get('avg7');
  const avg30 = get('avg30');
  const avgHolo = get('avg-holo');
  const lowHolo = get('low-holo');
  const trendHolo = get('trend-holo');

  // Exact resolution logic from Android CardmarketPriceGuideClient.kt
  const resolvedTrend = trend ?? avg;
  const resolvedTrendHolo = trendHolo ?? avgHolo;
  const resolvedAvg7 = avg ?? avg7 ?? avg30;
  const resolvedLow = low;
  const resolvedLowHolo = lowHolo;

  const entry: CardmarketPriceEntry = {
    idProduct,
    trendEur: resolvedTrend,
    trendHoloEur: resolvedTrendHolo,
    avg7Eur: resolvedAvg7,
    lowEur: resolvedLow,
    lowHoloEur: resolvedLowHolo,
  };
  return entryHasAnyPrice(entry) ? entry : null;
}

export class CardmarketPriceClient {
  private memCache: CachedPricesRecord | null = null;
  private inflight: Promise<CachedPricesRecord | null> | null = null;

  private async loadCache(forceFresh: boolean): Promise<CachedPricesRecord | null> {
    const now = Date.now();
    if (!forceFresh && this.memCache && now - this.memCache.fetchedAt < CACHE_TTL_MS) {
      return this.memCache;
    }
    if (!forceFresh && !this.memCache) {
      try {
        const db = await getDb();
        const stored = (await db.get('kv', PRICE_CACHE_KV_KEY)) as CachedPricesRecord | undefined;
        if (stored && stored.prices && now - stored.fetchedAt < CACHE_TTL_MS) {
          this.memCache = stored;
          return stored;
        }
      } catch {
        // Ignore IDB read issues
      }
    }
    if (this.inflight) return this.inflight;

    this.inflight = (async () => {
      try {
        const resp = await fetch(PRICES_JSON_URL, {
          method: 'GET',
          headers: { Accept: 'application/json' },
          cache: forceFresh ? 'no-cache' : 'default',
        });
        if (!resp.ok) return this.memCache;
        const etag = resp.headers.get('ETag')?.replace(/^"|"$/g, '').trim() || '';
        const lastMod = resp.headers.get('Last-Modified')?.trim() || '';
        const data = (await resp.json()) as RawPricesPayload;
        if (!data || typeof data !== 'object' || !data.prices) {
          return this.memCache;
        }
        const tag = [etag, lastMod].filter(Boolean).join('|') || data.updated_at || data.source_date || '';
        const eurPln =
          typeof data.eur_pln === 'number' && data.eur_pln >= 2.5 && data.eur_pln <= 8.0
            ? data.eur_pln
            : null;
        const record: CachedPricesRecord = {
          fetchedAt: Date.now(),
          tag,
          sourceDate: data.source_date ?? data.updated_at ?? null,
          eurPln,
          eurPlnDate: data.eur_pln_date ?? null,
          fields: Array.isArray(data.fields) && data.fields.length > 0 ? data.fields : DEFAULT_FIELDS,
          prices: data.prices,
        };
        this.memCache = record;
        // Persist in IDB for fast single-card lookups offline/across reloads (best effort)
        try {
          const db = await getDb();
          await db.put('kv', record, PRICE_CACHE_KV_KEY);
        } catch {
          // Quota error shouldn't break live pricing
        }
        return record;
      } catch {
        return this.memCache;
      } finally {
        this.inflight = null;
      }
    })();

    return this.inflight;
  }

  async fetchPriceGuide(params: {
    targetProductIds: Set<number>;
    lastKnownTag?: string | null;
    forceDownload?: boolean;
    ignoreLastTag?: boolean;
  }): Promise<PriceGuideResult | null> {
    const record = await this.loadCache(Boolean(params.forceDownload));
    if (!record) return null;

    if (params.targetProductIds.size === 0) {
      return {
        createdAt: record.sourceDate,
        remoteVersionTag: record.tag || params.lastKnownTag || null,
        eurPlnRate: record.eurPln,
        eurPlnDate: record.eurPlnDate,
        notModified: true,
        pricesByProductId: new Map(),
      };
    }

    if (
      !params.forceDownload &&
      !params.ignoreLastTag &&
      params.lastKnownTag &&
      record.tag &&
      record.tag === params.lastKnownTag
    ) {
      return {
        createdAt: record.sourceDate,
        remoteVersionTag: record.tag,
        eurPlnRate: record.eurPln,
        eurPlnDate: record.eurPlnDate,
        notModified: true,
        pricesByProductId: new Map(),
      };
    }

    const matched = new Map<number, CardmarketPriceEntry>();
    for (const pid of params.targetProductIds) {
      if (!pid || pid <= 0) continue;
      const row = record.prices[String(pid)];
      if (!row) continue;
      const entry = mapRowToEntry(pid, row, record.fields);
      if (entry) matched.set(pid, entry);
    }

    return {
      createdAt: record.sourceDate,
      remoteVersionTag: record.tag || record.sourceDate,
      eurPlnRate: record.eurPln,
      eurPlnDate: record.eurPlnDate,
      notModified: false,
      pricesByProductId: matched,
    };
  }
}
