/**
 * Cardmarket prices client powered by https://vbagieta.github.io/cradmarket-prices/prices.json
 * (EUR Cardmarket prices + NBP EUR/PLN mid rate in a single CORS-enabled JSON payload).
 * Also keeps fallback support for legacy price_guide_6.json ({ priceGuides: [...] }) manual imports.
 */

export const CARDMARKET_PRICE_GUIDE_URL =
  'https://vbagieta.github.io/cradmarket-prices/prices.json';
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
  eurPlnRate: number | null;
  eurPlnDate: string | null;
  notModified: boolean;
  pricesByProductId: Map<number, CardmarketPriceEntry>;
}

export type PriceGuideErrorKind = 'network' | 'http' | 'parse';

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
const validRate = (v: unknown): number | null => {
  const n = num(v);
  return n != null && n >= 2.5 && n <= 8.0 ? n : null;
};

/** Parse a single legacy priceGuides object entry. */
export function parsePriceEntry(
  raw: Record<string, unknown>,
  targetProductIds: ReadonlySet<number>,
): CardmarketPriceEntry | null {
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

/**
 * Parse either:
 * 1) New compact format: { updated_at, source_date, eur_pln, eur_pln_date, fields: [...], prices: { id: [...] } }
 * 2) Legacy Cardmarket format: { createdAt, priceGuides: [...] }
 */
export function parsePriceGuide(
  json: unknown,
  targetProductIds: ReadonlySet<number>,
): CardmarketPriceGuideResult {
  if (!json || typeof json !== 'object') throw new Error('Nieprawidłowy plik cen Cardmarket.');
  const obj = json as Record<string, unknown>;

  // New compact format from vbagieta.github.io/cradmarket-prices/prices.json
  if (obj.prices && typeof obj.prices === 'object' && !Array.isArray(obj.prices)) {
    const fields = Array.isArray(obj.fields)
      ? obj.fields.map((f) => String(f).toLowerCase())
      : ['avg', 'low', 'trend', 'avg1', 'avg7', 'avg30'];
    const iAvg = fields.indexOf('avg');
    const iLow = fields.indexOf('low');
    const iTrend = fields.indexOf('trend');
    const iAvg7 = fields.indexOf('avg7');
    const iAvg30 = fields.indexOf('avg30');
    const iAvgHolo = fields.indexOf('avg-holo');
    const iLowHolo = fields.indexOf('low-holo');
    const iTrendHolo = fields.indexOf('trend-holo');

    const pricesMap = obj.prices as Record<string, unknown>;
    const matched = new Map<number, CardmarketPriceEntry>();

    for (const id of targetProductIds) {
      const row = pricesMap[String(id)];
      if (!Array.isArray(row)) continue;
      const at = (idx: number): number | null => (idx >= 0 && idx < row.length ? num(row[idx]) : null);
      const avg = at(iAvg);
      const low = at(iLow);
      const trend = at(iTrend);
      const avg7 = at(iAvg7);
      const avg30 = at(iAvg30);
      const avgHolo = at(iAvgHolo);
      const lowHolo = at(iLowHolo);
      const trendHolo = at(iTrendHolo);
      const entry: CardmarketPriceEntry = {
        idProduct: id,
        trendEur: posOrNull(trend) ?? posOrNull(avg) ?? posOrNull(avg7) ?? posOrNull(avg30),
        trendHoloEur: posOrNull(trendHolo) ?? posOrNull(avgHolo),
        avg7Eur: posOrNull(avg7) ?? posOrNull(avg) ?? posOrNull(avg30),
        lowEur: posOrNull(low),
        lowHoloEur: posOrNull(lowHolo),
      };
      if (entryHasAnyPrice(entry)) matched.set(id, entry);
    }

    const updatedAt =
      typeof obj.updated_at === 'string'
        ? obj.updated_at
        : typeof obj.source_date === 'string'
          ? obj.source_date
          : null;
    const eurPlnRate = validRate(obj.eur_pln);
    const eurPlnDate = typeof obj.eur_pln_date === 'string' ? obj.eur_pln_date : null;

    return {
      createdAt: updatedAt,
      remoteVersionTag: updatedAt,
      eurPlnRate,
      eurPlnDate,
      notModified: false,
      pricesByProductId: matched,
    };
  }

  // Legacy Cardmarket price_guide_6.json format
  const guides = obj.priceGuides;
  if (!Array.isArray(guides)) {
    throw new Error('Plik cen nie zawiera pola prices ani priceGuides.');
  }
  const createdAt = typeof obj.createdAt === 'string' ? obj.createdAt : null;
  const matched = new Map<number, CardmarketPriceEntry>();
  for (const g of guides) {
    if (!g || typeof g !== 'object') continue;
    const entry = parsePriceEntry(g as Record<string, unknown>, targetProductIds);
    if (entry && entryHasAnyPrice(entry)) matched.set(entry.idProduct, entry);
  }
  return {
    createdAt,
    remoteVersionTag: createdAt,
    eurPlnRate: null,
    eurPlnDate: null,
    notModified: false,
    pricesByProductId: matched,
  };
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

/** HEAD check on prices.json; null when unavailable. */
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
 * Download prices.json from GitHub Pages (CORS-enabled) and extract entries for `targetProductIds`.
 * Also returns the embedded NBP EUR/PLN rate.
 */
export async function fetchPriceGuide(
  targetProductIds: ReadonlySet<number>,
  opts: { lastKnownTag?: string | null; forceDownload?: boolean } = {},
): Promise<PriceGuideFetchResult> {
  const { lastKnownTag = null, forceDownload = false } = opts;
  if (!forceDownload && lastKnownTag) {
    const current = await checkRemoteVersionTag();
    if (current != null && current === lastKnownTag) {
      return {
        ok: true,
        value: {
          createdAt: null,
          remoteVersionTag: current,
          eurPlnRate: null,
          eurPlnDate: null,
          notModified: true,
          pricesByProductId: new Map(),
        },
      };
    }
  }
  let res: Response;
  try {
    res = await timedFetch(
      CARDMARKET_PRICE_GUIDE_URL,
      { method: 'GET', headers: { Accept: 'application/json' }, cache: forceDownload ? 'no-cache' : 'default' },
      60000,
    );
  } catch {
    return {
      ok: false,
      error: {
        kind: 'network',
        message: 'Nie udało się pobrać aktualnych cen. Sprawdź połączenie z internetem.',
      },
    };
  }
  if (!res.ok) {
    return {
      ok: false,
      error: { kind: 'http', status: res.status, message: `Serwer cen zwrócił błąd HTTP ${res.status}.` },
    };
  }
  try {
    const versionTag = versionTagFromHeaders(res);
    const parsed = parsePriceGuide(await res.json(), targetProductIds);
    return { ok: true, value: { ...parsed, remoteVersionTag: versionTag ?? parsed.createdAt } };
  } catch (e) {
    return { ok: false, error: { kind: 'parse', message: e instanceof Error ? e.message : String(e) } };
  }
}

/** Fallback NBP EUR/PLN mid rate fetch (2.5..8.0) or null. */
export async function fetchEurPlnRate(): Promise<number | null> {
  try {
    const res = await timedFetch(NBP_EUR_RATE_URL, { headers: { Accept: 'application/json' } }, 8000);
    if (!res.ok) return null;
    const json = (await res.json()) as { rates?: { mid?: number }[] };
    return validRate(json.rates?.[0]?.mid);
  } catch {
    return null;
  }
}

// ───────────────────────── Sync schedule (morning & evening) ─────────────────────────

export const PRICE_SYNC_MIN_INTERVAL_MS = 6 * 60 * 60 * 1000;
export const PRICE_SYNC_INTERVAL_MS = 12 * 60 * 60 * 1000;
/** Local-time sync slots: 06:00 and 18:00 (matching Android CardmarketPriceSyncJobService). */
export const PRICE_SYNC_SLOT_HOURS = [6, 18];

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

export function isPriceSyncDue(lastSyncAtMillis: number, now: number = Date.now()): boolean {
  if (lastSyncAtMillis <= 0) return true;
  const elapsed = now - lastSyncAtMillis;
  if (elapsed < PRICE_SYNC_MIN_INTERVAL_MS) return false;
  if (elapsed >= PRICE_SYNC_INTERVAL_MS) return true;
  return lastSlotBoundary(now) > lastSyncAtMillis;
}
