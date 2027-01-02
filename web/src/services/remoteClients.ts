import { gunzipSync } from 'fflate';
import type { RemoteEraCatalogDto } from '../domain/types';

export const REMOTE_CATALOG_MANIFEST_URL = 'https://vbagieta.github.io/pokevault-assets/manifest.json';
export const CARDMARKET_PRICES_URL = 'https://vbagieta.github.io/cradmarket-prices/prices.json';
export const CARDMARKET_HISTORY_BASE_URL = 'https://vbagieta.github.io/cradmarket-prices/history';
export const CARDMARKET_HISTORY_INDEX_URL = `${CARDMARKET_HISTORY_BASE_URL}/index.json`;
export const NBP_EUR_URL = 'https://api.nbp.pl/api/exchangerates/rates/a/eur/?format=json';
export const NBP_USD_URL = 'https://api.nbp.pl/api/exchangerates/rates/a/usd/?format=json';

export async function fetchRemoteCatalog(url = REMOTE_CATALOG_MANIFEST_URL): Promise<RemoteEraCatalogDto> {
  const resp = await fetch(url, { cache: 'no-cache' });
  if (!resp.ok) throw new Error(`Nie udało się pobrać katalogu modułów (HTTP ${resp.status}).`);
  return (await resp.json()) as RemoteEraCatalogDto;
}

export async function downloadBytesWithProgress(
  url: string,
  expectedSize: number,
  onProgress?: (loaded: number, total: number) => void
): Promise<ArrayBuffer> {
  const resp = await fetch(url);
  if (!resp.ok) throw new Error(`Błąd pobierania ${url} (HTTP ${resp.status}).`);
  const contentLength = Number(resp.headers.get('Content-Length') || expectedSize || 0);
  if (!resp.body) {
    const buf = await resp.arrayBuffer();
    onProgress?.(buf.byteLength, buf.byteLength);
    return buf;
  }
  const reader = resp.body.getReader();
  const chunks: Uint8Array[] = [];
  let loaded = 0;
  while (true) {
    const { done, value } = await reader.read();
    if (done) break;
    if (value) {
      chunks.push(value);
      loaded += value.byteLength;
      onProgress?.(loaded, contentLength || loaded);
    }
  }
  const merged = new Uint8Array(loaded);
  let offset = 0;
  for (const c of chunks) {
    merged.set(c, offset);
    offset += c.byteLength;
  }
  return merged.buffer;
}

export interface CardmarketPricesSnapshot {
  updatedAt: string;
  sourceDate: string;
  eurPln?: number;
  eurPlnDate?: string;
  usdPln?: number;
  usdPlnDate?: string;
  fields: string[];
  prices: Record<string, Array<number | null>>;
}

export async function fetchCardmarketPrices(): Promise<CardmarketPricesSnapshot> {
  const resp = await fetch(CARDMARKET_PRICES_URL, { cache: 'no-cache' });
  if (!resp.ok) throw new Error(`Nie udało się pobrać cen Cardmarket (HTTP ${resp.status}).`);
  const data = await resp.json();
  return {
    updatedAt: String(data.updated_at ?? ''),
    sourceDate: String(data.source_date ?? ''),
    eurPln: typeof data.eur_pln === 'number' && data.eur_pln > 2 && data.eur_pln < 8 ? data.eur_pln : undefined,
    eurPlnDate: data.eur_pln_date ? String(data.eur_pln_date) : undefined,
    usdPln: typeof data.usd_pln === 'number' && data.usd_pln > 2 && data.usd_pln < 8 ? data.usd_pln : undefined,
    usdPlnDate: data.usd_pln_date ? String(data.usd_pln_date) : undefined,
    fields: Array.isArray(data.fields) ? data.fields : ['avg', 'low', 'trend', 'avg1', 'avg7', 'avg30'],
    prices: data.prices ?? {},
  };
}

export interface CardmarketHistoryIndex {
  updatedAt: string;
  fields: string[];
  dates: string[];
}

export async function fetchCardmarketHistoryIndex(): Promise<CardmarketHistoryIndex | null> {
  try {
    const resp = await fetch(CARDMARKET_HISTORY_INDEX_URL, { cache: 'no-cache' });
    if (!resp.ok) return null;
    const data = await resp.json();
    const dates = Array.isArray(data.dates)
      ? data.dates.map((d: unknown) => String(d).trim()).filter((d: string) => d.length === 10).sort()
      : [];
    return {
      updatedAt: String(data.updated_at ?? ''),
      fields: Array.isArray(data.fields) ? data.fields : ['avg', 'avg7', 'avg30', 'avg-holo'],
      dates,
    };
  } catch {
    return null;
  }
}

export interface HistoryDayData {
  date: string;
  fields: string[];
  prices: Record<string, Array<number | null>>;
}

export async function fetchHistoryDayPrices(dateKey: string): Promise<HistoryDayData | null> {
  try {
    const resp = await fetch(`${CARDMARKET_HISTORY_BASE_URL}/${dateKey}.json.gz`, { cache: 'no-cache' });
    if (!resp.ok) return null;
    const rawBuf = new Uint8Array(await resp.arrayBuffer());
    if (rawBuf.length === 0) return null;
    const jsonBytes = rawBuf[0] === 0x1f && rawBuf[1] === 0x8b ? gunzipSync(rawBuf) : rawBuf;
    const jsonText = new TextDecoder('utf-8').decode(jsonBytes);
    const parsed = JSON.parse(jsonText);
    return {
      date: String(parsed.date ?? dateKey),
      fields: Array.isArray(parsed.fields) ? parsed.fields : ['avg', 'avg7', 'avg30', 'avg-holo'],
      prices: parsed.prices ?? {},
    };
  } catch (err) {
    console.warn(`[PokeVault] Failed to load history ${dateKey}:`, err);
    return null;
  }
}

export async function fetchLiveNbpRate(url: string): Promise<{ rate: number; date: string } | null> {
  try {
    const resp = await fetch(url, { cache: 'no-cache' });
    if (!resp.ok) return null;
    const data = await resp.json();
    const first = data?.rates?.[0];
    const mid = Number(first?.mid);
    if (!Number.isFinite(mid) || mid < 2 || mid > 8) return null;
    return { rate: mid, date: String(first?.effectiveDate ?? '') };
  } catch {
    return null;
  }
}

const nbpRangeCache = new Map<string, { ts: number; rates: Record<string, number> }>();
const NBP_CACHE_TTL_MS = 10 * 60 * 1000;

export async function fetchHistoricalEurPlnRates(
  startDate: string,
  endDate: string
): Promise<Record<string, number>> {
  const cacheKey = `${startDate}|${endDate}`;
  const cached = nbpRangeCache.get(cacheKey);
  if (cached && Date.now() - cached.ts < NBP_CACHE_TTL_MS) {
    return cached.rates;
  }

  const out: Record<string, number> = {};
  const start = new Date(`${startDate}T00:00:00Z`);
  const end = new Date(`${endDate}T00:00:00Z`);
  if (Number.isNaN(start.getTime()) || Number.isNaN(end.getTime()) || start > end) return out;

  const cursor = new Date(start);
  while (cursor <= end) {
    const windowEnd = new Date(cursor.getTime() + 89 * 86_400_000);
    const actualEnd = windowEnd > end ? end : windowEnd;
    const s = cursor.toISOString().slice(0, 10);
    const e = actualEnd.toISOString().slice(0, 10);
    try {
      const resp = await fetch(`https://api.nbp.pl/api/exchangerates/rates/a/eur/${s}/${e}/?format=json`);
      if (resp.ok) {
        const json = await resp.json();
        const rates = Array.isArray(json?.rates) ? json.rates : [];
        for (const r of rates) {
          const d = String(r?.effectiveDate ?? '').trim();
          const mid = Number(r?.mid);
          if (d.length === 10 && Number.isFinite(mid) && mid > 2.5 && mid < 8) {
            out[d] = mid;
          }
        }
      } else if (resp.status === 429) {
        // Respect rate limit and stop retrying; caller falls back to cradmarket-prices eur_pln rate
        break;
      }
    } catch {
      // Ignore individual window failures; caller falls back to cradmarket-prices eur_pln rate
      break;
    }
    cursor.setTime(actualEnd.getTime() + 86_400_000);
  }
  if (Object.keys(out).length > 0) {
    nbpRangeCache.set(cacheKey, { ts: Date.now(), rates: out });
  }
  return out;
}

export function resolveRateForDate(
  dateKey: string,
  ratesByDate: Record<string, number>,
  fallbackRate: number
): number {
  if (ratesByDate[dateKey] != null) return ratesByDate[dateKey];
  const keys = Object.keys(ratesByDate).filter((k) => k <= dateKey).sort();
  if (keys.length > 0) return ratesByDate[keys[keys.length - 1]];
  return fallbackRate;
}

export async function sha256Hex(buffer: ArrayBuffer): Promise<string> {
  if (!crypto?.subtle) return '';
  const digest = await crypto.subtle.digest('SHA-256', buffer);
  return [...new Uint8Array(digest)].map((b) => b.toString(16).padStart(2, '0')).join('');
}
