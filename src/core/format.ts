/**
 * Pure formatting + sorting helpers (ports of ui/util/Formatters.kt and CardSortUtils.kt).
 */
import type { CardCatalogEntity } from './types';
import {
  effectiveUnitPricePlnWithFallback,
  normalizedRarityBucket,
  rarityDisplayPriority,
  type CardmarketPriceType,
} from './models';

// ───────────────────────── Formatters ─────────────────────────

/** Java DecimalFormat("#,##0.00") with ',' decimal and ' ' grouping separators. */
function formatDecimal2(amount: number): string {
  if (!Number.isFinite(amount)) return '0,00';
  const negative = amount < 0;
  const fixed = Math.abs(amount).toFixed(2);
  const [intPart, frac] = fixed.split('.');
  const grouped = intPart.replace(/\B(?=(\d{3})+(?!\d))/g, ' ');
  const isZero = /^0+$/.test(intPart) && /^0+$/.test(frac);
  return `${negative && !isZero ? '-' : ''}${grouped},${frac}`;
}

export const formatPln = (amount: number): string => `${formatDecimal2(amount)} zł`;
export const formatEur = (amount: number): string => `${formatDecimal2(amount)} €`;

/** "dd.MM.yyyy · HH:mm" (local time), or "Brak synchronizacji" for millis <= 0. */
export function formatTimestamp(millis: number): string {
  if (millis <= 0) return 'Brak synchronizacji';
  const d = new Date(millis);
  const p = (n: number) => String(n).padStart(2, '0');
  return `${p(d.getDate())}.${p(d.getMonth() + 1)}.${d.getFullYear()} · ${p(d.getHours())}:${p(d.getMinutes())}`;
}

/** "2026-12-16" -> "16.12" */
export function formatDateKeyShort(dateKey: string): string {
  const parts = dateKey.split('-');
  return parts.length === 3 ? `${parts[2]}.${parts[1]}` : dateKey;
}

/** Signed percent like "+12,3%" / "-4,0%". */
export function formatPercent(value: number, digits = 1): string {
  const s = Math.abs(value).toFixed(digits).replace('.', ',');
  return `${value > 0 ? '+' : value < 0 ? '-' : ''}${s}%`;
}

// ───────────────────────── Card sorting ─────────────────────────

export interface LocalIdSortKey {
  prefixBucket: number;
  prefix: string;
  numericPart: number;
  suffix: string;
  raw: string;
}

const INT_MAX = 2147483647;
const localIdRegex = /^([A-Z]*)(\d+)(.*)$/;
const cmp = <T extends string | number>(a: T, b: T): number => (a < b ? -1 : a > b ? 1 : 0);

export function parseLocalIdSortKey(localId: string): LocalIdSortKey {
  const clean = localId.trim().toUpperCase();
  const m = localIdRegex.exec(clean);
  if (m) {
    const n = Number(m[2]);
    return {
      prefixBucket: m[1].length === 0 ? 0 : 1,
      prefix: m[1],
      numericPart: Number.isSafeInteger(n) && n <= INT_MAX ? n : INT_MAX,
      suffix: m[3],
      raw: clean,
    };
  }
  return { prefixBucket: 2, prefix: clean, numericPart: INT_MAX, suffix: '', raw: clean };
}

export function compareByNumber(a: CardCatalogEntity, b: CardCatalogEntity): number {
  const ka = parseLocalIdSortKey(a.localId);
  const kb = parseLocalIdSortKey(b.localId);
  return (
    cmp(ka.prefixBucket, kb.prefixBucket) ||
    cmp(ka.prefix, kb.prefix) ||
    cmp(ka.numericPart, kb.numericPart) ||
    cmp(ka.suffix, kb.suffix) ||
    cmp(ka.raw, kb.raw)
  );
}

export function rarityRank(card: CardCatalogEntity, customOrder: string[] = []): number {
  const bucket = normalizedRarityBucket(card);
  if (bucket.toLowerCase() === 'unknown' || bucket.toLowerCase() === 'other') return INT_MAX;
  return rarityDisplayPriority(bucket, customOrder);
}

export function compareByRarityDesc(a: CardCatalogEntity, b: CardCatalogEntity, customOrder: string[] = []): number {
  const ra = rarityRank(a, customOrder);
  const rb = rarityRank(b, customOrder);
  return ra !== rb ? cmp(ra, rb) : compareByNumber(a, b);
}

export function compareByRarityAsc(a: CardCatalogEntity, b: CardCatalogEntity, customOrder: string[] = []): number {
  const ra = rarityRank(a, customOrder);
  const rb = rarityRank(b, customOrder);
  if (ra === INT_MAX && rb === INT_MAX) return compareByNumber(a, b);
  if (ra === INT_MAX) return 1;
  if (rb === INT_MAX) return -1;
  const c = cmp(rb, ra);
  return c !== 0 ? c : compareByNumber(a, b);
}

function priceOf(
  c: CardCatalogEntity,
  eurPlnRate: number,
  siblings: CardCatalogEntity[],
  priceType: CardmarketPriceType,
): number | null {
  const p = effectiveUnitPricePlnWithFallback(c, 'NORMAL', eurPlnRate, siblings, priceType).price;
  return p != null && p > 0 ? p : null;
}

export function compareByPriceDesc(
  a: CardCatalogEntity,
  b: CardCatalogEntity,
  eurPlnRate: number,
  aSiblings: CardCatalogEntity[] = [],
  bSiblings: CardCatalogEntity[] = [],
  priceType: CardmarketPriceType = 'TREND',
): number {
  const pa = priceOf(a, eurPlnRate, aSiblings, priceType);
  const pb = priceOf(b, eurPlnRate, bSiblings, priceType);
  if (pa == null && pb == null) return compareByNumber(a, b);
  if (pa == null) return 1;
  if (pb == null) return -1;
  const c = cmp(pb, pa);
  return c !== 0 ? c : compareByNumber(a, b);
}

export function compareByPriceAsc(
  a: CardCatalogEntity,
  b: CardCatalogEntity,
  eurPlnRate: number,
  aSiblings: CardCatalogEntity[] = [],
  bSiblings: CardCatalogEntity[] = [],
  priceType: CardmarketPriceType = 'TREND',
): number {
  const pa = priceOf(a, eurPlnRate, aSiblings, priceType);
  const pb = priceOf(b, eurPlnRate, bSiblings, priceType);
  if (pa == null && pb == null) return compareByNumber(a, b);
  if (pa == null) return 1;
  if (pb == null) return -1;
  const c = cmp(pa, pb);
  return c !== 0 ? c : compareByNumber(a, b);
}
