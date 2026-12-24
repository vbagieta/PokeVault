// 1:1 port of com.example.ui.util.CardSortUtils

import {
  CardCatalogEntity,
  CardmarketPriceType,
  effectiveUnitPricePlnWithFallback,
  normalizedRarityBucket,
  rarityDisplayPriority,
} from '../domain/models';

export interface LocalIdSortKey {
  prefixBucket: number;
  prefix: string;
  numericPart: number;
  suffix: string;
  raw: string;
}

const localIdRegex = /^([A-Z]*)(\d+)(.*)$/;

export function parseLocalIdSortKey(localId: string): LocalIdSortKey {
  const clean = (localId ?? '').trim().toUpperCase();
  const match = localIdRegex.exec(clean);
  if (match) {
    const prefix = match[1];
    const num = parseInt(match[2], 10);
    return {
      prefixBucket: prefix.length === 0 ? 0 : 1,
      prefix,
      numericPart: Number.isNaN(num) ? Number.MAX_SAFE_INTEGER : num,
      suffix: match[3],
      raw: clean,
    };
  }
  return {
    prefixBucket: 2,
    prefix: clean,
    numericPart: Number.MAX_SAFE_INTEGER,
    suffix: '',
    raw: clean,
  };
}

export function compareByNumber(a: CardCatalogEntity, b: CardCatalogEntity): number {
  const ka = parseLocalIdSortKey(a.localId);
  const kb = parseLocalIdSortKey(b.localId);
  if (ka.prefixBucket !== kb.prefixBucket) return ka.prefixBucket - kb.prefixBucket;
  if (ka.prefix !== kb.prefix) return ka.prefix.localeCompare(kb.prefix);
  if (ka.numericPart !== kb.numericPart) return ka.numericPart - kb.numericPart;
  if (ka.suffix !== kb.suffix) return ka.suffix.localeCompare(kb.suffix);
  return ka.raw.localeCompare(kb.raw);
}

export function rarityRank(card: CardCatalogEntity, customOrder: string[] = []): number {
  const bucket = normalizedRarityBucket(card);
  const lower = bucket.toLowerCase();
  if (lower === 'unknown' || lower === 'other') return Number.MAX_SAFE_INTEGER;
  return rarityDisplayPriority(bucket, customOrder);
}

export function compareByRarityDesc(
  a: CardCatalogEntity,
  b: CardCatalogEntity,
  customOrder: string[] = []
): number {
  const ra = rarityRank(a, customOrder);
  const rb = rarityRank(b, customOrder);
  return ra !== rb ? ra - rb : compareByNumber(a, b);
}

export function compareByRarityAsc(
  a: CardCatalogEntity,
  b: CardCatalogEntity,
  customOrder: string[] = []
): number {
  const ra = rarityRank(a, customOrder);
  const rb = rarityRank(b, customOrder);
  const max = Number.MAX_SAFE_INTEGER;
  if (ra === max && rb === max) return compareByNumber(a, b);
  if (ra === max) return 1;
  if (rb === max) return -1;
  return rb !== ra ? rb - ra : compareByNumber(a, b);
}

export function compareByPriceDesc(
  a: CardCatalogEntity,
  b: CardCatalogEntity,
  eurPlnRate: number,
  aSiblings: CardCatalogEntity[] = [],
  bSiblings: CardCatalogEntity[] = [],
  priceType: CardmarketPriceType = 'AVG'
): number {
  const paRaw = effectiveUnitPricePlnWithFallback(a, 'NORMAL', eurPlnRate, aSiblings, priceType).pricePln;
  const pbRaw = effectiveUnitPricePlnWithFallback(b, 'NORMAL', eurPlnRate, bSiblings, priceType).pricePln;
  const pa = paRaw && paRaw > 0 ? paRaw : null;
  const pb = pbRaw && pbRaw > 0 ? pbRaw : null;
  if (pa === null && pb === null) return compareByNumber(a, b);
  if (pa === null) return 1;
  if (pb === null) return -1;
  return pb !== pa ? pb - pa : compareByNumber(a, b);
}

export function compareByPriceAsc(
  a: CardCatalogEntity,
  b: CardCatalogEntity,
  eurPlnRate: number,
  aSiblings: CardCatalogEntity[] = [],
  bSiblings: CardCatalogEntity[] = [],
  priceType: CardmarketPriceType = 'AVG'
): number {
  const paRaw = effectiveUnitPricePlnWithFallback(a, 'NORMAL', eurPlnRate, aSiblings, priceType).pricePln;
  const pbRaw = effectiveUnitPricePlnWithFallback(b, 'NORMAL', eurPlnRate, bSiblings, priceType).pricePln;
  const pa = paRaw && paRaw > 0 ? paRaw : null;
  const pb = pbRaw && pbRaw > 0 ? pbRaw : null;
  if (pa === null && pb === null) return compareByNumber(a, b);
  if (pa === null) return 1;
  if (pb === null) return -1;
  return pa !== pb ? pa - pb : compareByNumber(a, b);
}
