import type {
  CardCatalogEntity,
  CardmarketPriceType,
  CardVariant,
  ChartPoint,
  ChartRange,
  ItemPriceSnapshotEntity,
  ItemPriceTrend,
  MarketPriceSource,
  SealedProductEntity,
} from './types';

export const CARD_VARIANT_LABELS: Record<CardVariant, string> = {
  NORMAL: 'Normal',
  HOLO: 'Holo',
  REVERSE_HOLO: 'Reverse Holo',
  FIRST_EDITION: '1st Edition',
};

export const CARD_CONDITIONS: Array<{ code: 'NM' | 'LP' | 'MP' | 'HP' | 'DMG'; label: string }> = [
  { code: 'NM', label: 'NM' },
  { code: 'LP', label: 'LP' },
  { code: 'MP', label: 'MP' },
  { code: 'HP', label: 'HP' },
  { code: 'DMG', label: 'DMG' },
];

export const CHART_RANGES: Array<{ value: ChartRange; label: string; days: number | null }> = [
  { value: 'D7', label: '7D', days: 7 },
  { value: 'D30', label: '1M', days: 30 },
  { value: 'D90', label: '3M', days: 90 },
  { value: 'ALL', label: 'MAX', days: null },
];

export function languageShortBadge(language?: string | null): string {
  const clean = (language ?? 'en').trim().toLowerCase();
  if (clean === 'ja' || clean === 'jp') return 'JP';
  if (clean === 'zh' || clean === 'cn') return 'ZH';
  if (clean === 'pl') return 'PL';
  if (clean === 'de') return 'DE';
  if (clean === 'fr') return 'FR';
  if (clean === 'es') return 'ES';
  if (clean === 'it') return 'IT';
  if (clean === 'ko') return 'KO';
  return clean ? clean.toUpperCase() : 'EN';
}

export function normalizeLangCode(raw?: string | null): string {
  const clean = (raw ?? 'en').trim().toLowerCase();
  if (clean === 'jp') return 'ja';
  if (clean === 'cn') return 'zh';
  return clean || 'en';
}

export function availableVariants(card: CardCatalogEntity): CardVariant[] {
  const list: CardVariant[] = [];
  if (card.hasNormal) list.push('NORMAL');
  if (card.hasHolo) list.push('HOLO');
  if (card.hasReverse) list.push('REVERSE_HOLO');
  if (card.hasFirstEdition) list.push('FIRST_EDITION');
  if (list.length === 0) list.push('NORMAL');
  return list;
}

export function isHoloVariant(variant: CardVariant): boolean {
  return variant === 'HOLO' || variant === 'REVERSE_HOLO' || variant === 'FIRST_EDITION';
}

export function normalizedRarityBucket(rarity?: string | null): string {
  const r = (rarity ?? '').trim();
  const lower = r.toLowerCase();
  if (!r || lower === 'unknown' || lower === 'none') return 'Other';
  return r;
}

export function defaultRarityPriority(bucket: string): number {
  switch (bucket.trim().toLowerCase()) {
    case 'mega hyper rare':
    case 'mur':
      return 0;
    case 'hyper rare':
    case 'ur':
    case 'secret rare':
    case 'crown':
      return 1;
    case 'mega attack rare':
    case 'ma':
    case 'bwr':
    case 'black white rare':
    case 'fur':
      return 2;
    case 'special illustration rare':
    case 'sar':
      return 3;
    case 'shiny ultra rare':
    case 'ssr':
      return 4;
    case 'ultra rare':
    case 'sr':
    case 'full art trainer':
      return 5;
    case 'illustration rare':
    case 'ar':
      return 6;
    case 'shiny rare':
    case 'shiny rare v':
    case 'shiny rare vmax':
    case 's':
      return 7;
    case 'ace spec rare':
    case 'ace':
      return 8;
    case 'promo':
    case 'black star promo':
    case 'black star promos':
      return 9;
    case 'classic collection':
    case 'classic':
      return 10;
    case 'pikachu rare':
    case 'pikachurare':
      return 11;
    case 'double rare':
    case 'rr':
    case 'holo rare v':
    case 'holo rare vmax':
    case 'holo rare vstar':
      return 13;
    case 'rare':
    case 'r':
    case 'holo rare':
    case 'rare holo':
      return 14;
    case 'uncommon':
    case 'u':
      return 15;
    case 'common':
    case 'c':
      return 16;
    default:
      return 12;
  }
}

export function rarityDisplayPriority(bucket: string, customOrder: string[] = []): number {
  if (customOrder.length > 0) {
    const idx = customOrder.findIndex((x) => x.toLowerCase() === bucket.trim().toLowerCase());
    if (idx >= 0) return idx;
    return customOrder.length + defaultRarityPriority(bucket);
  }
  return defaultRarityPriority(bucket);
}

const VARIANT_PARENS_SUFFIX = /\s*\(([^()]+)\)\s*$/;
const VARIANT_BRACKETS_SUFFIX = /\s*\[([^\[\]]+)\]\s*$/;
const TRAILING_NUM_SUFFIX = /\s*[-–]\s*[A-Za-z]{0,4}\d{1,4}(?:\/[A-Za-z0-9-]+)?\s*$/;

export function cardNumberGroupKey(card: CardCatalogEntity): string {
  const disp = card.displayNumber.trim();
  if (disp && disp !== '—') return `${card.setId.toLowerCase()}|${disp.toLowerCase()}`;
  const local = card.localId.trim();
  if (local) return `${card.setId.toLowerCase()}|${local.toLowerCase()}`;
  return card.cardId;
}

export function hasExplicitPrintSuffix(card: CardCatalogEntity): boolean {
  const clean = card.name.trim().replace(TRAILING_NUM_SUFFIX, '').trim();
  return VARIANT_PARENS_SUFFIX.test(clean) || VARIANT_BRACKETS_SUFFIX.test(clean);
}

export function printVariantLabel(card: CardCatalogEntity, baseName?: string): string {
  const withoutNum = card.name.trim().replace(TRAILING_NUM_SUFFIX, '').trim();
  const pm = VARIANT_PARENS_SUFFIX.exec(withoutNum);
  if (pm) return pm[1].trim();
  const bm = VARIANT_BRACKETS_SUFFIX.exec(withoutNum);
  if (bm) return bm[1].trim();
  if (baseName) {
    const cleanBase = baseName.trim().replace(TRAILING_NUM_SUFFIX, '').trim();
    if (
      withoutNum.toLowerCase() !== cleanBase.toLowerCase() &&
      withoutNum.toLowerCase().startsWith(cleanBase.toLowerCase())
    ) {
      const extra = withoutNum.slice(cleanBase.length).replace(/^[\s\-–:()]+|[\s\-–:()]+$/g, '');
      if (extra) return extra;
    }
  }
  return 'Podstawowa';
}

export function sortedPrintVariants(cards: CardCatalogEntity[]): CardCatalogEntity[] {
  if (cards.length <= 1) return cards;
  return [...cards].sort((a, b) => {
    const sa = hasExplicitPrintSuffix(a) ? 1 : 0;
    const sb = hasExplicitPrintSuffix(b) ? 1 : 0;
    if (sa !== sb) return sa - sb;
    if (a.name.length !== b.name.length) return a.name.length - b.name.length;
    return a.name.toLowerCase().localeCompare(b.name.toLowerCase());
  });
}

// Strict Price Source Resolution (1:1 with Android v1.0.6)
export function cardMarketPriceEur(
  card: CardCatalogEntity,
  variant: CardVariant,
  priceType: CardmarketPriceType
): number | null {
  const pos = (v?: number | null) => (v != null && v > 0 ? v : null);
  const holo = isHoloVariant(variant);
  if (priceType === 'LOW') {
    return holo
      ? pos(card.lowHoloEur) ?? pos(card.avgHoloEur) ?? pos(card.lowEur) ?? pos(card.avg7Eur) ?? pos(card.trendEur)
      : pos(card.lowEur) ?? pos(card.avg7Eur) ?? pos(card.trendEur) ?? pos(card.lowHoloEur) ?? pos(card.avgHoloEur);
  }
  return holo
    ? pos(card.avgHoloEur) ?? pos(card.trendHoloEur) ?? pos(card.avg7Eur) ?? pos(card.trendEur) ?? pos(card.lowEur)
    : pos(card.avg7Eur) ?? pos(card.trendEur) ?? pos(card.avgHoloEur) ?? pos(card.trendHoloEur) ?? pos(card.lowEur);
}

export function cardTcgPriceUsd(
  card: CardCatalogEntity,
  variant: CardVariant,
  priceType: CardmarketPriceType
): number | null {
  const pos = (v?: number | null) => (v != null && v > 0 ? v : null);
  const holo = isHoloVariant(variant);
  if (priceType === 'LOW') {
    return holo
      ? pos(card.tcgLowHoloUsd) ?? pos(card.tcgMarketHoloUsd) ?? pos(card.tcgLowUsd) ?? pos(card.tcgMarketUsd)
      : pos(card.tcgLowUsd) ?? pos(card.tcgMarketUsd) ?? pos(card.tcgLowHoloUsd) ?? pos(card.tcgMarketHoloUsd);
  }
  return holo
    ? pos(card.tcgMarketHoloUsd) ?? pos(card.tcgLowHoloUsd) ?? pos(card.tcgMarketUsd) ?? pos(card.tcgLowUsd)
    : pos(card.tcgMarketUsd) ?? pos(card.tcgLowUsd) ?? pos(card.tcgMarketHoloUsd) ?? pos(card.tcgLowHoloUsd);
}

export function sealedMarketPriceEur(
  sealed: SealedProductEntity,
  priceType: CardmarketPriceType
): number | null {
  const pos = (v?: number | null) => (v != null && v > 0 ? v : null);
  return priceType === 'LOW'
    ? pos(sealed.lowEur) ?? pos(sealed.avg7Eur) ?? pos(sealed.trendEur)
    : pos(sealed.avg7Eur) ?? pos(sealed.trendEur) ?? pos(sealed.lowEur);
}

export function sealedTcgPriceUsd(
  sealed: SealedProductEntity,
  priceType: CardmarketPriceType
): number | null {
  const pos = (v?: number | null) => (v != null && v > 0 ? v : null);
  return priceType === 'LOW'
    ? pos(sealed.tcgLowUsd) ?? pos(sealed.tcgMarketUsd)
    : pos(sealed.tcgMarketUsd) ?? pos(sealed.tcgLowUsd);
}

export function resolveCardSource(
  card: CardCatalogEntity,
  globalSource: MarketPriceSource
): MarketPriceSource {
  const pref = card.preferredPriceSource?.toUpperCase();
  if (pref === 'TCGPLAYER' && (card.tcgplayerProductId ?? 0) > 0) return 'TCGPLAYER';
  if (pref === 'CARDMARKET' && (card.cardmarketProductId ?? 0) > 0) return 'CARDMARKET';
  if (globalSource === 'TCGPLAYER' && (card.tcgplayerProductId ?? 0) > 0) return 'TCGPLAYER';
  if (globalSource === 'CARDMARKET' && (card.cardmarketProductId ?? 0) > 0) return 'CARDMARKET';
  if ((card.cardmarketProductId ?? 0) > 0) return 'CARDMARKET';
  if ((card.tcgplayerProductId ?? 0) > 0) return 'TCGPLAYER';
  return globalSource;
}

export function resolveSealedSource(
  sealed: SealedProductEntity,
  globalSource: MarketPriceSource
): MarketPriceSource {
  const pref = sealed.preferredPriceSource?.toUpperCase();
  if (pref === 'TCGPLAYER' && (sealed.tcgplayerProductId ?? 0) > 0) return 'TCGPLAYER';
  if (pref === 'CARDMARKET' && (sealed.cardmarketProductId ?? 0) > 0) return 'CARDMARKET';
  if (globalSource === 'TCGPLAYER' && (sealed.tcgplayerProductId ?? 0) > 0) return 'TCGPLAYER';
  if (globalSource === 'CARDMARKET' && (sealed.cardmarketProductId ?? 0) > 0) return 'CARDMARKET';
  if ((sealed.cardmarketProductId ?? 0) > 0) return 'CARDMARKET';
  if ((sealed.tcgplayerProductId ?? 0) > 0) return 'TCGPLAYER';
  return globalSource;
}

export function hasManualOverride(item: { manualPricePln?: number | null }): boolean {
  return item.manualPricePln != null && item.manualPricePln > 0;
}

export function effectiveCardPricePln(
  card: CardCatalogEntity,
  variant: CardVariant,
  eurPlnRate: number,
  priceType: CardmarketPriceType,
  usdPlnRate: number,
  globalSource: MarketPriceSource
): number | null {
  if (hasManualOverride(card)) return card.manualPricePln!;
  const source = resolveCardSource(card, globalSource);
  if (source === 'TCGPLAYER') {
    const usd = cardTcgPriceUsd(card, variant, priceType);
    if (usd != null) return usd * usdPlnRate;
    const eur = cardMarketPriceEur(card, variant, priceType);
    return eur != null ? eur * eurPlnRate : null;
  }
  const eur = cardMarketPriceEur(card, variant, priceType);
  if (eur != null) return eur * eurPlnRate;
  const usd = cardTcgPriceUsd(card, variant, priceType);
  return usd != null ? usd * usdPlnRate : null;
}

export function effectiveSealedPricePln(
  sealed: SealedProductEntity,
  eurPlnRate: number,
  priceType: CardmarketPriceType,
  usdPlnRate: number,
  globalSource: MarketPriceSource
): number | null {
  if (hasManualOverride(sealed)) return sealed.manualPricePln!;
  const source = resolveSealedSource(sealed, globalSource);
  if (source === 'TCGPLAYER') {
    const usd = sealedTcgPriceUsd(sealed, priceType);
    if (usd != null) return usd * usdPlnRate;
    const eur = sealedMarketPriceEur(sealed, priceType);
    return eur != null ? eur * eurPlnRate : null;
  }
  const eur = sealedMarketPriceEur(sealed, priceType);
  if (eur != null) return eur * eurPlnRate;
  const usd = sealedTcgPriceUsd(sealed, priceType);
  return usd != null ? usd * usdPlnRate : null;
}

const LOCAL_ID_RE = /^([A-Z]*)(\d+)(.*)$/;

export function compareCardsByNumber(a: CardCatalogEntity, b: CardCatalogEntity): number {
  const parse = (raw: string) => {
    const clean = raw.trim().toUpperCase();
    const m = LOCAL_ID_RE.exec(clean);
    if (m) {
      return {
        bucket: m[1] ? 1 : 0,
        prefix: m[1],
        num: Number.parseInt(m[2], 10) || Number.MAX_SAFE_INTEGER,
        suffix: m[3],
        raw: clean,
      };
    }
    return { bucket: 2, prefix: clean, num: Number.MAX_SAFE_INTEGER, suffix: '', raw: clean };
  };
  const ka = parse(a.localId);
  const kb = parse(b.localId);
  if (ka.bucket !== kb.bucket) return ka.bucket - kb.bucket;
  if (ka.prefix !== kb.prefix) return ka.prefix.localeCompare(kb.prefix);
  if (ka.num !== kb.num) return ka.num - kb.num;
  if (ka.suffix !== kb.suffix) return ka.suffix.localeCompare(kb.suffix);
  return ka.raw.localeCompare(kb.raw);
}

export function compareByTrendDesc(
  a: ItemPriceTrend | undefined,
  b: ItemPriceTrend | undefined,
  fallback: () => number = () => 0
): number {
  const norm = (t?: ItemPriceTrend): [number, number] => {
    if (!t || Math.abs(t.deltaPln) < 0.005 || Math.abs(t.deltaPercent) < 0.05) return [0, 0];
    return [t.deltaPercent, t.deltaPln];
  };
  const [ap, ad] = norm(a);
  const [bp, bd] = norm(b);
  if (bp !== ap) return bp - ap;
  if (bd !== ad) return bd - ad;
  return fallback();
}

export function compareByTrendAsc(
  a: ItemPriceTrend | undefined,
  b: ItemPriceTrend | undefined,
  fallback: () => number = () => 0
): number {
  const norm = (t?: ItemPriceTrend): [number, number] => {
    if (!t || Math.abs(t.deltaPln) < 0.005 || Math.abs(t.deltaPercent) < 0.05) return [0, 0];
    return [t.deltaPercent, t.deltaPln];
  };
  const [ap, ad] = norm(a);
  const [bp, bd] = norm(b);
  if (ap !== bp) return ap - bp;
  if (ad !== bd) return ad - bd;
  return fallback();
}

export function trendKey(itemType: 'card' | 'sealed', itemId: string, holo = false): string {
  return holo && itemType === 'card' ? `card_holo|${itemId}` : `${itemType}|${itemId}`;
}

export function todayDateKey(): string {
  const d = new Date();
  const y = d.getFullYear();
  const m = String(d.getMonth() + 1).padStart(2, '0');
  const day = String(d.getDate()).padStart(2, '0');
  return `${y}-${m}-${day}`;
}

export function addDaysToDateKey(dateKey: string, deltaDays: number): string {
  const [y, m, d] = dateKey.split('-').map(Number);
  const dt = new Date(Date.UTC(y, m - 1, d));
  dt.setUTCDate(dt.getUTCDate() + deltaDays);
  const ry = dt.getUTCFullYear();
  const rm = String(dt.getUTCMonth() + 1).padStart(2, '0');
  const rd = String(dt.getUTCDate()).padStart(2, '0');
  return `${ry}-${rm}-${rd}`;
}

function seededRand(seedKey: string): () => number {
  let h = 2166136261;
  for (let i = 0; i < seedKey.length; i++) {
    h ^= seedKey.charCodeAt(i);
    h = Math.imul(h, 16777619);
  }
  return () => {
    h += 0x6d2b79f5;
    let t = Math.imul(h ^ (h >>> 15), 1 | h);
    t ^= t + Math.imul(t ^ (t >>> 7), 61 | t);
    return ((t ^ (t >>> 14)) >>> 0) / 4294967296;
  };
}

export function demoPortfolioPoints(
  baseValuePln: number,
  baseCostPln: number,
  baseCount: number,
  eurPlnRate: number,
  days = 45
): ChartPoint[] {
  const rng = seededRand('portfolio_demo_avg');
  const startBase = baseValuePln > 50 ? baseValuePln : 4800;
  let cur = startBase * (0.92 + rng() * 0.08);
  const today = todayDateKey();
  const rate = eurPlnRate > 2.5 && eurPlnRate < 8 ? eurPlnRate : 4.3;
  const count = baseCount > 0 ? baseCount : 142;
  const cost = baseCostPln > 20 ? baseCostPln : startBase * 0.82;
  const out: ChartPoint[] = [];
  for (let i = days - 1; i >= 0; i--) {
    if (i < days - 1) {
      cur = Math.max(startBase * 0.65, cur * (1 + (rng() * 0.044 - 0.021)));
    }
    out.push({
      dateKey: addDaysToDateKey(today, -i),
      totalCardsCount: count,
      totalValuePln: cur,
      totalValueEur: cur / rate,
      totalCostPln: cost,
    });
  }
  return out;
}

export function demoItemHistory(
  itemType: 'card' | 'sealed',
  itemId: string,
  basePricePln: number,
  eurPlnRate: number,
  days = 60
): ItemPriceSnapshotEntity[] {
  const rng = seededRand(`demo_${itemType}_${itemId}`);
  const arr: number[] = [];
  let cur = 1;
  for (let i = 0; i < days; i++) {
    if (i > 0) cur = Math.min(1.5, Math.max(0.65, cur * (1 + (rng() * 0.032 - 0.016))));
    arr.push(cur);
  }
  const scale = basePricePln / arr[arr.length - 1];
  const today = todayDateKey();
  const now = Date.now();
  return arr.map((v, i) => {
    const p = Math.max(0.05, v * scale);
    return {
      itemType,
      itemId,
      dateKey: addDaysToDateKey(today, -(days - 1 - i)),
      priceSource: 'CARDMARKET',
      pricePln: p,
      avgPricePln: p,
      lowPricePln: p * 0.87,
      avgHoloPricePln: p * 1.15,
      eurPlnRate,
      recordedAt: now,
    };
  });
}

export function filterPointsByRange<T extends { dateKey: string }>(points: T[], range: ChartRange): T[] {
  if (points.length === 0 || range === 'ALL') return points;
  const days = range === 'D7' ? 7 : range === 'D30' ? 30 : 90;
  const cutoff = addDaysToDateKey(todayDateKey(), -days);
  const filtered = points.filter((p) => p.dateKey >= cutoff);
  return filtered.length > 0 ? filtered : points.slice(-1);
}

/**
 * Fritsch-Carlson monotone cubic Hermite spline path generator (1:1 with Android ChartScreen.kt).
 */
export function buildMonotoneCubicPath(coords: Array<{ x: number; y: number }>): string {
  const n = coords.length;
  if (n === 0) return '';
  if (n === 1) return `M ${coords[0].x} ${coords[0].y}`;
  if (n === 2) return `M ${coords[0].x} ${coords[0].y} L ${coords[1].x} ${coords[1].y}`;

  const dx = new Array<number>(n - 1);
  const dy = new Array<number>(n - 1);
  const m = new Array<number>(n - 1);
  for (let i = 0; i < n - 1; i++) {
    dx[i] = coords[i + 1].x - coords[i].x;
    dy[i] = coords[i + 1].y - coords[i].y;
    m[i] = Math.abs(dx[i]) > 1e-6 ? dy[i] / dx[i] : 0;
  }

  const t = new Array<number>(n).fill(0);
  t[0] = m[0];
  t[n - 1] = m[n - 2];
  for (let i = 1; i < n - 1; i++) {
    if (m[i - 1] * m[i] <= 0) {
      t[i] = 0;
    } else {
      t[i] = (m[i - 1] + m[i]) / 2;
    }
  }

  for (let i = 0; i < n - 1; i++) {
    if (Math.abs(m[i]) < 1e-6) {
      t[i] = 0;
      t[i + 1] = 0;
    } else {
      const a = t[i] / m[i];
      const b = t[i + 1] / m[i];
      const s = a * a + b * b;
      if (s > 9) {
        const k = 3 / Math.sqrt(s);
        t[i] = k * a * m[i];
        t[i + 1] = k * b * m[i];
      }
    }
  }

  let d = `M ${coords[0].x.toFixed(2)} ${coords[0].y.toFixed(2)}`;
  for (let i = 0; i < n - 1; i++) {
    const h = dx[i];
    const cp1x = coords[i].x + h / 3;
    const cp1y = coords[i].y + (t[i] * h) / 3;
    const cp2x = coords[i + 1].x - h / 3;
    const cp2y = coords[i + 1].y - (t[i + 1] * h) / 3;
    d += ` C ${cp1x.toFixed(2)} ${cp1y.toFixed(2)}, ${cp2x.toFixed(2)} ${cp2y.toFixed(2)}, ${coords[i + 1].x.toFixed(2)} ${coords[i + 1].y.toFixed(2)}`;
  }
  return d;
}
