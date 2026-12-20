/**
 * Domain model & pure business logic (port of domain/model/Models.kt).
 * No I/O here – everything is a pure function so it is trivially unit-testable.
 */
import type {
  CardCatalogEntity,
  CollectionItemEntity,
  CollectionItemWithCard,
  SealedCollectionItemEntity,
  SealedCollectionItemWithProduct,
  SealedProductEntity,
  SetEntity,
} from './types';

// ───────────────────────── Enums ─────────────────────────

export type CardVariant = 'NORMAL' | 'HOLO' | 'REVERSE_HOLO' | 'FIRST_EDITION';
export const CARD_VARIANTS: CardVariant[] = ['NORMAL', 'HOLO', 'REVERSE_HOLO', 'FIRST_EDITION'];
export const CARD_VARIANT_INFO: Record<CardVariant, { labelPl: string; shortCode: string }> = {
  NORMAL: { labelPl: 'Normal', shortCode: 'STD' },
  HOLO: { labelPl: 'Holo', shortCode: 'HOLO' },
  REVERSE_HOLO: { labelPl: 'Reverse Holo', shortCode: 'REV' },
  FIRST_EDITION: { labelPl: '1st Edition', shortCode: '1ST' },
};
export function parseCardVariant(name: string | null | undefined): CardVariant {
  return CARD_VARIANTS.includes(name as CardVariant) ? (name as CardVariant) : 'NORMAL';
}

export type CardCondition = 'NM' | 'LP' | 'MP' | 'HP' | 'DMG';
export const CARD_CONDITIONS: CardCondition[] = ['NM', 'LP', 'MP', 'HP', 'DMG'];
export const CARD_CONDITION_INFO: Record<CardCondition, { label: string; fullNamePl: string }> = {
  NM: { label: 'NM', fullNamePl: 'Near Mint' },
  LP: { label: 'LP', fullNamePl: 'Lightly Played' },
  MP: { label: 'MP', fullNamePl: 'Moderately Played' },
  HP: { label: 'HP', fullNamePl: 'Heavily Played' },
  DMG: { label: 'DMG', fullNamePl: 'Damaged' },
};
export function parseCardCondition(name: string | null | undefined): CardCondition {
  return CARD_CONDITIONS.includes(name as CardCondition) ? (name as CardCondition) : 'NM';
}

export type ChartRange = 'D7' | 'D30' | 'D90' | 'ALL';
export const CHART_RANGES: ChartRange[] = ['D7', 'D30', 'D90', 'ALL'];
export const CHART_RANGE_INFO: Record<ChartRange, { label: string; days: number | null }> = {
  D7: { label: '7d', days: 7 },
  D30: { label: '1m', days: 30 },
  D90: { label: '3m', days: 90 },
  ALL: { label: 'Od początku', days: null },
};

export type CardLanguage = 'ENGLISH' | 'JAPANESE' | 'CHINESE';
export const CARD_LANGUAGES: CardLanguage[] = ['ENGLISH', 'JAPANESE', 'CHINESE'];
export const CARD_LANGUAGE_INFO: Record<CardLanguage, { labelPl: string; shortBadge: string; apiLanguages: string[] }> = {
  ENGLISH: { labelPl: 'Angielskie', shortBadge: 'EN', apiLanguages: ['en'] },
  JAPANESE: { labelPl: 'Japońskie', shortBadge: 'JP', apiLanguages: ['ja'] },
  CHINESE: { labelPl: 'Chińskie', shortBadge: 'ZH', apiLanguages: ['zh'] },
};
export function cardLanguageFromApi(lang: string | null | undefined): CardLanguage {
  const l = (lang ?? '').trim().toLowerCase();
  if (l === 'ja' || l === 'jp' || l === 'japanese') return 'JAPANESE';
  if (l.startsWith('zh') || l === 'cn' || l === 'chinese') return 'CHINESE';
  return 'ENGLISH';
}

export type CardmarketPriceType = 'TREND' | 'AVG' | 'LOW';
export const CARDMARKET_PRICE_TYPES: CardmarketPriceType[] = ['TREND', 'AVG', 'LOW'];
export const CARDMARKET_PRICE_TYPE_LABEL: Record<CardmarketPriceType, string> = {
  TREND: 'Trend',
  AVG: 'Avg',
  LOW: 'Low',
};
export function parseCardmarketPriceType(name: string | null | undefined): CardmarketPriceType {
  return CARDMARKET_PRICE_TYPES.includes(name as CardmarketPriceType) ? (name as CardmarketPriceType) : 'TREND';
}

export const DEFAULT_EUR_PLN_RATE = 4.3;

// ───────────────────────── Entity factories (Kotlin default args) ─────────────────────────

export function makeSet(p: Partial<SetEntity> & Pick<SetEntity, 'setId' | 'name'>): SetEntity {
  return {
    logoUrl: null,
    symbolUrl: null,
    officialCount: 0,
    totalCount: 0,
    releaseDate: null,
    cardsSynced: false,
    updatedAt: Date.now(),
    language: 'en',
    apiSetId: '',
    ...p,
  };
}

export function makeCard(
  p: Partial<CardCatalogEntity> & Pick<CardCatalogEntity, 'cardId' | 'setId' | 'name'>,
): CardCatalogEntity {
  return {
    setName: '',
    localId: '',
    setCardCount: 0,
    displayNumber: '',
    rarity: '',
    category: 'Pokemon',
    imageUrl: null,
    hasNormal: true,
    hasHolo: false,
    hasReverse: false,
    hasFirstEdition: false,
    trendEur: null,
    trendHoloEur: null,
    avg7Eur: null,
    lowEur: null,
    lowHoloEur: null,
    cardmarketUpdated: null,
    priceUpdatedAt: 0,
    manualPricePln: null,
    language: 'en',
    apiCardId: '',
    cardmarketProductId: null,
    ...p,
  };
}

export function makeSealed(
  p: Partial<SealedProductEntity> & Pick<SealedProductEntity, 'sealedId' | 'setId' | 'name'>,
): SealedProductEntity {
  return {
    setName: '',
    setCode: '',
    imageUrl: null,
    manualPricePln: null,
    language: 'en',
    cardmarketProductId: null,
    trendEur: null,
    avg7Eur: null,
    lowEur: null,
    priceUpdatedAt: 0,
    ...p,
  };
}

// ───────────────────────── Scoped ids ─────────────────────────

export const scopedSetId = (apiLang: string, rawSetId: string): string =>
  apiLang === 'en' ? rawSetId : `${apiLang}:${rawSetId}`;
export const scopedCardId = (apiLang: string, rawCardId: string): string =>
  apiLang === 'en' ? rawCardId : `${apiLang}:${rawCardId}`;
export function inferApiLanguageFromScopedId(scopedId: string): string {
  const idx = scopedId.indexOf(':');
  const prefix = idx >= 0 ? scopedId.substring(0, idx) : '';
  return prefix.toLowerCase() === 'ja' ? 'ja' : 'en';
}

const substringAfter = (s: string, delim: string): string => {
  const i = s.indexOf(delim);
  return i < 0 ? s : s.substring(i + delim.length);
};

/** Kotlin String.trim(chars...) / trimStart helpers */
const trimStartChar = (s: string, ch: string): string => {
  let i = 0;
  while (i < s.length && s[i] === ch) i++;
  return s.substring(i);
};
const trimChars = (s: string, chars: string): string => {
  let a = 0;
  let b = s.length;
  while (a < b && chars.includes(s[a])) a++;
  while (b > a && chars.includes(s[b - 1])) b--;
  return s.substring(a, b);
};

export const effectiveApiSetId = (set: SetEntity): string =>
  set.apiSetId.trim() ? set.apiSetId : substringAfter(set.setId, ':');
export const displaySetCode = (set: SetEntity): string => effectiveApiSetId(set).toUpperCase();
export const setLanguage = (set: SetEntity): CardLanguage => cardLanguageFromApi(set.language);

export const effectiveApiCardId = (card: CardCatalogEntity): string =>
  card.apiCardId.trim() ? card.apiCardId : substringAfter(card.cardId, ':');
export const cardEffectiveApiSetId = (card: CardCatalogEntity): string => substringAfter(card.setId, ':');
export const cardLanguage = (card: { language: string }): CardLanguage => cardLanguageFromApi(card.language);
/** "JP" for Japanese, "ZH" for Chinese, null for English. */
export const languageBadgeLabel = (item: { language: string }): string | null => {
  const l = item.language.toLowerCase();
  if (l === 'ja' || l === 'jp') return 'JP';
  if (l.startsWith('zh') || l === 'cn') return 'ZH';
  return null;
};

export const isCustomCard = (card: { cardId: string }): boolean => card.cardId.startsWith('custom_');
export const isCustomSealed = (sealed: { sealedId: string }): boolean => sealed.sealedId.startsWith('custom_sealed_');

export const isChineseLanguage = (language: string): boolean => language.toLowerCase().startsWith('zh');

// ───────────────────────── Print variants / grouping ─────────────────────────

const VARIANT_PARENS_SUFFIX_REGEX = /\s*\(([^()]+)\)\s*$/;
const VARIANT_BRACKETS_SUFFIX_REGEX = /\s*\[([^[\]]+)\]\s*$/;
const TRAILING_NUM_SUFFIX_REGEX = /\s*[-–]\s*[A-Za-z]{0,4}\d{1,4}(?:\/[A-Za-z0-9-]+)?\s*$/;

/** Grouping key for merging prints/patterns of the same card number within a set. */
export function cardNumberGroupKey(card: CardCatalogEntity): string {
  const disp = card.displayNumber.trim();
  if (disp.length > 0 && disp !== '—') return `${card.setId.toLowerCase()}|${disp.toLowerCase()}`;
  const local = card.localId.trim();
  if (local.length > 0) return `${card.setId.toLowerCase()}|${local.toLowerCase()}`;
  return card.cardId;
}

/** e.g. "Rayquaza (Friend Ball)" -> "Friend Ball", "Rayquaza" -> "Podstawowa". */
export function printVariantLabel(card: CardCatalogEntity, baseCardName?: string | null): string {
  const withoutNum = card.name.trim().replace(TRAILING_NUM_SUFFIX_REGEX, '').trim();
  const parens = VARIANT_PARENS_SUFFIX_REGEX.exec(withoutNum);
  if (parens) return parens[1].trim();
  const brackets = VARIANT_BRACKETS_SUFFIX_REGEX.exec(withoutNum);
  if (brackets) return brackets[1].trim();
  if (baseCardName && baseCardName.trim()) {
    const cleanBase = baseCardName.trim().replace(TRAILING_NUM_SUFFIX_REGEX, '').trim();
    if (
      withoutNum.toLowerCase() !== cleanBase.toLowerCase() &&
      withoutNum.toLowerCase().startsWith(cleanBase.toLowerCase())
    ) {
      const extra = trimChars(withoutNum.substring(cleanBase.length).trim(), " -–:()");
      if (extra.length > 0) return extra;
    }
  }
  return 'Podstawowa';
}

export function hasExplicitPrintSuffix(card: CardCatalogEntity): boolean {
  const withoutNum = card.name.trim().replace(TRAILING_NUM_SUFFIX_REGEX, '').trim();
  return VARIANT_PARENS_SUFFIX_REGEX.test(withoutNum) || VARIANT_BRACKETS_SUFFIX_REGEX.test(withoutNum);
}

const cmpStr = (a: string, b: string): number => (a < b ? -1 : a > b ? 1 : 0);

/** Base (non-suffixed) card first, then pattern/ball prints. */
export function sortedPrintVariants(cards: CardCatalogEntity[]): CardCatalogEntity[] {
  if (cards.length <= 1) return cards;
  return [...cards].sort((a, b) => {
    const sa = hasExplicitPrintSuffix(a) ? 1 : 0;
    const sb = hasExplicitPrintSuffix(b) ? 1 : 0;
    if (sa !== sb) return sa - sb;
    if (a.name.length !== b.name.length) return a.name.length - b.name.length;
    return cmpStr(a.name.toLowerCase(), b.name.toLowerCase());
  });
}

/** Index cards by cardNumberGroupKey – use it to get siblings for `effectiveUnitPricePlnWithFallback`. */
export function buildSiblingIndex(cards: CardCatalogEntity[]): Map<string, CardCatalogEntity[]> {
  const map = new Map<string, CardCatalogEntity[]>();
  for (const c of cards) {
    const k = cardNumberGroupKey(c);
    const arr = map.get(k);
    if (arr) arr.push(c);
    else map.set(k, [c]);
  }
  return map;
}
export const siblingsOf = (card: CardCatalogEntity, index: Map<string, CardCatalogEntity[]>): CardCatalogEntity[] =>
  index.get(cardNumberGroupKey(card)) ?? [];

// ───────────────────────── Search query parsing ─────────────────────────

export interface CardSearchQueryParts {
  query: string;
  altQuery: string;
  localOnly: string;
  altLocalOnly: string;
}

const SLASH_QUERY_REGEX = /^([A-Za-z0-9-]+)\/([A-Za-z0-9-]+)$/;
const WHITESPACE_COLLAPSE_REGEX = /\s+/g;
const isAllDigits = (s: string): boolean => s.length > 0 && /^\d+$/.test(s);
const hasDigit = (s: string): boolean => /\d/.test(s);

export function buildCardSearchQueryParts(rawQuery: string): CardSearchQueryParts {
  const clean = rawQuery.trim();
  if (clean.length === 0) return { query: '', altQuery: '', localOnly: '', altLocalOnly: '' };
  const slash = SLASH_QUERY_REGEX.exec(clean);
  if (slash) {
    const num = slash[1];
    const denom = slash[2];
    const stripped = trimStartChar(num, '0') || '0';
    const padded = isAllDigits(num) && num.length < 3 ? num.padStart(3, '0') : num;
    const altNum = stripped !== num ? stripped : padded !== num ? padded : '';
    return {
      query: clean,
      altQuery: altNum ? `${altNum}/${denom}` : '',
      localOnly: num,
      altLocalOnly: altNum,
    };
  }
  if (!clean.includes(' ') && hasDigit(clean)) {
    const stripped = trimStartChar(clean, '0') || '0';
    const padded = isAllDigits(clean) && clean.length < 3 ? clean.padStart(3, '0') : clean;
    const alt = stripped !== clean ? stripped : padded !== clean ? padded : '';
    return { query: clean, altQuery: alt, localOnly: '', altLocalOnly: '' };
  }
  return { query: clean, altQuery: '', localOnly: '', altLocalOnly: '' };
}

// ───────────────────────── Collection grouping & summary ─────────────────────────

export interface CollectionEntryDetail {
  item: CollectionItemEntity;
}
export interface GroupedCollectionCard {
  card: CardCatalogEntity;
  entries: CollectionEntryDetail[];
  totalQuantity: number;
  latestAddedAt: number;
}
export interface GroupedCollectionSealed {
  sealed: SealedProductEntity;
  entries: SealedCollectionItemEntity[];
  totalQuantity: number;
  latestAddedAt: number;
}
export interface RarityBreakdownItem {
  rarity: string;
  count: number;
}
export interface FinishBreakdownItem {
  variant: CardVariant;
  count: number;
}

export interface PortfolioSummary {
  totalCopies: number;
  uniqueCards: number;
  sealedCopies: number;
  uniqueSealed: number;
  totalValuePln: number;
  totalValueEur: number;
  totalCostPln: number;
  eurPlnRate: number;
  rarityBreakdown: RarityBreakdownItem[];
  finishBreakdown: FinishBreakdownItem[];
}

export const emptyPortfolioSummary = (): PortfolioSummary => ({
  totalCopies: 0,
  uniqueCards: 0,
  sealedCopies: 0,
  uniqueSealed: 0,
  totalValuePln: 0,
  totalValueEur: 0,
  totalCostPln: 0,
  eurPlnRate: DEFAULT_EUR_PLN_RATE,
  rarityBreakdown: [],
  finishBreakdown: [],
});

/** Derived P/L helpers shared by PortfolioSummary and ChartPoint. */
export function profitMetrics(v: { totalValuePln: number; totalCostPln: number }) {
  const hasCostBasis = v.totalCostPln > 0;
  const profitLossPln = v.totalValuePln > 0 || v.totalCostPln > 0 ? v.totalValuePln - v.totalCostPln : 0;
  const profitLossPercent = v.totalCostPln > 0 ? ((v.totalValuePln - v.totalCostPln) / v.totalCostPln) * 100 : null;
  return {
    hasCostBasis,
    profitLossPln,
    profitLossPercent,
    isProfit: profitLossPln > 0.005,
    isLoss: v.totalCostPln > 0 && profitLossPln < -0.005,
  };
}

export interface ChartPoint {
  dateKey: string;
  displayDate: string;
  totalCardsCount: number;
  totalValuePln: number;
  totalValueEur: number;
  totalCostPln: number;
}

export function buildGroupedCards(items: CollectionItemWithCard[]): GroupedCollectionCard[] {
  const groups = new Map<string, CollectionItemWithCard[]>();
  for (const row of items) {
    const arr = groups.get(row.card.cardId);
    if (arr) arr.push(row);
    else groups.set(row.card.cardId, [row]);
  }
  const out: GroupedCollectionCard[] = [];
  for (const group of groups.values()) {
    const entries = group.map((r) => ({ item: r.item }));
    out.push({
      card: group[0].card,
      entries,
      totalQuantity: entries.reduce((s, e) => s + Math.max(1, e.item.quantity), 0),
      latestAddedAt: entries.reduce((m, e) => Math.max(m, e.item.addedAt), 0),
    });
  }
  return out.sort((a, b) => b.latestAddedAt - a.latestAddedAt);
}

export function buildGroupedSealed(items: SealedCollectionItemWithProduct[]): GroupedCollectionSealed[] {
  const groups = new Map<string, SealedCollectionItemWithProduct[]>();
  for (const row of items) {
    const arr = groups.get(row.sealed.sealedId);
    if (arr) arr.push(row);
    else groups.set(row.sealed.sealedId, [row]);
  }
  const out: GroupedCollectionSealed[] = [];
  for (const group of groups.values()) {
    const entries = group.map((r) => r.item).sort((a, b) => b.addedAt - a.addedAt);
    out.push({
      sealed: group[0].sealed,
      entries,
      totalQuantity: entries.reduce((s, e) => s + Math.max(1, e.quantity), 0),
      latestAddedAt: entries.reduce((m, e) => Math.max(m, e.addedAt), 0),
    });
  }
  return out.sort((a, b) => b.latestAddedAt - a.latestAddedAt);
}

export function buildPortfolioSummary(
  items: CollectionItemWithCard[],
  sealedItems: SealedCollectionItemWithProduct[] = [],
  eurPlnRate: number = DEFAULT_EUR_PLN_RATE,
  priceType: CardmarketPriceType = 'TREND',
): PortfolioSummary {
  let totalCopies = 0;
  let totalValuePln = 0;
  let totalCostPln = 0;
  const rarityMap = new Map<string, number>();
  const finishMap = new Map<CardVariant, number>();
  const uniqueIds = new Set<string>();

  for (const row of items) {
    const qty = Math.max(1, row.item.quantity);
    const variant = parseCardVariant(row.item.variant);
    totalCopies += qty;
    uniqueIds.add(row.card.cardId);
    const unitPln = effectiveUnitPricePln(row.card, variant, eurPlnRate, priceType);
    if (unitPln != null && unitPln > 0) totalValuePln += unitPln * qty;
    if (row.item.purchasePricePln > 0) totalCostPln += row.item.purchasePricePln * qty;
    const bucket = normalizedRarityBucket(row.card);
    rarityMap.set(bucket, (rarityMap.get(bucket) ?? 0) + qty);
    finishMap.set(variant, (finishMap.get(variant) ?? 0) + qty);
  }

  let sealedCopies = 0;
  const uniqueSealedIds = new Set<string>();
  for (const row of sealedItems) {
    const qty = Math.max(1, row.item.quantity);
    sealedCopies += qty;
    uniqueSealedIds.add(row.sealed.sealedId);
    const unitPln = sealedEffectiveUnitPricePln(row.sealed, eurPlnRate, priceType);
    if (unitPln != null) totalValuePln += unitPln * qty;
    if (row.item.purchasePricePln > 0) totalCostPln += row.item.purchasePricePln * qty;
  }

  const totalValueEur = eurPlnRate > 0 ? totalValuePln / eurPlnRate : 0;

  const rarityBreakdown = [...rarityMap.entries()]
    .map(([rarity, count]) => ({ rarity, count }))
    .sort((a, b) => rarityDisplayPriority(a.rarity) - rarityDisplayPriority(b.rarity) || b.count - a.count);
  const finishBreakdown = [...finishMap.entries()]
    .map(([variant, count]) => ({ variant, count }))
    .sort((a, b) => b.count - a.count);

  return {
    totalCopies,
    uniqueCards: uniqueIds.size,
    sealedCopies,
    uniqueSealed: uniqueSealedIds.size,
    totalValuePln,
    totalValueEur,
    totalCostPln,
    eurPlnRate,
    rarityBreakdown,
    finishBreakdown,
  };
}

// ───────────────────────── Pricing ─────────────────────────

/** Kotlin `x?.takeIf { it > 0.0 }` */
const pos = (v: number | null | undefined): number | null => (v != null && v > 0 ? v : null);
const firstPos = (...vals: (number | null | undefined)[]): number | null => {
  for (const v of vals) {
    const p = pos(v);
    if (p != null) return p;
  }
  return null;
};

export function effectiveMarketPriceEur(
  card: CardCatalogEntity,
  variant: CardVariant = 'NORMAL',
  priceType: CardmarketPriceType = 'TREND',
): number | null {
  const isHolo = variant === 'HOLO' || variant === 'FIRST_EDITION' || variant === 'REVERSE_HOLO';
  const { trendEur, trendHoloEur, avg7Eur, lowEur, lowHoloEur } = card;
  switch (priceType) {
    case 'TREND':
      return isHolo
        ? firstPos(trendHoloEur, trendEur, avg7Eur, lowHoloEur, lowEur)
        : firstPos(trendEur, avg7Eur, lowEur, trendHoloEur);
    case 'AVG':
      return isHolo
        ? firstPos(avg7Eur, trendHoloEur, trendEur, lowHoloEur, lowEur)
        : firstPos(avg7Eur, trendEur, lowEur, trendHoloEur);
    case 'LOW':
      return isHolo
        ? firstPos(lowHoloEur, lowEur, trendHoloEur, trendEur, avg7Eur)
        : firstPos(lowEur, trendEur, avg7Eur, lowHoloEur);
  }
}

export function effectiveUnitPricePln(
  card: CardCatalogEntity,
  variant: CardVariant = 'NORMAL',
  eurPlnRate: number = DEFAULT_EUR_PLN_RATE,
  priceType: CardmarketPriceType = 'TREND',
): number | null {
  const manual = pos(card.manualPricePln);
  if (manual != null) return manual;
  const eur = effectiveMarketPriceEur(card, variant, priceType);
  if (eur == null) return null;
  return eur * eurPlnRate;
}

export interface PriceWithFallback {
  price: number | null;
  /** true when price came from a sibling print variant (UI label: "Wycena (z wersji podstawowej)") */
  isFallback: boolean;
}

export function effectiveUnitPricePlnWithFallback(
  card: CardCatalogEntity,
  variant: CardVariant = 'NORMAL',
  eurPlnRate: number = DEFAULT_EUR_PLN_RATE,
  siblingVariants: CardCatalogEntity[] = [],
  priceType: CardmarketPriceType = 'TREND',
): PriceWithFallback {
  const own = effectiveUnitPricePln(card, variant, eurPlnRate, priceType);
  if (own != null) return { price: own, isFallback: false };
  const ordered = sortedPrintVariants(siblingVariants.filter((s) => s.cardId !== card.cardId));
  for (const sibling of ordered) {
    const p =
      effectiveUnitPricePln(sibling, variant, eurPlnRate, priceType) ??
      effectiveUnitPricePln(sibling, 'NORMAL', eurPlnRate, priceType);
    if (p != null && p > 0) return { price: p, isFallback: true };
  }
  return { price: null, isFallback: false };
}

export const hasManualPriceOverride = (item: { manualPricePln: number | null }): boolean =>
  (item.manualPricePln ?? 0) > 0;

export function sealedEffectiveMarketPriceEur(
  s: SealedProductEntity,
  priceType: CardmarketPriceType = 'TREND',
): number | null {
  switch (priceType) {
    case 'TREND':
      return firstPos(s.trendEur, s.avg7Eur, s.lowEur);
    case 'AVG':
      return firstPos(s.avg7Eur, s.trendEur, s.lowEur);
    case 'LOW':
      return firstPos(s.lowEur, s.trendEur, s.avg7Eur);
  }
}

export function sealedEffectiveUnitPricePln(
  s: SealedProductEntity,
  eurPlnRate: number = DEFAULT_EUR_PLN_RATE,
  priceType: CardmarketPriceType = 'TREND',
): number | null {
  const manual = pos(s.manualPricePln);
  if (manual != null) return manual;
  const eur = sealedEffectiveMarketPriceEur(s, priceType);
  if (eur == null) return null;
  return eur * eurPlnRate;
}

// ───────────────────────── Misc card helpers ─────────────────────────

export function availableVariants(card: CardCatalogEntity): CardVariant[] {
  const list: CardVariant[] = [];
  if (card.hasNormal) list.push('NORMAL');
  if (card.hasHolo) list.push('HOLO');
  if (card.hasReverse) list.push('REVERSE_HOLO');
  if (card.hasFirstEdition) list.push('FIRST_EDITION');
  if (list.length === 0) list.push('NORMAL');
  return list;
}

const IMG_EXT_REGEX = /\.(webp|png|jpg|jpeg)$/;
const withWebp = (raw: string): string => (IMG_EXT_REGEX.test(raw) ? raw : `${raw}.webp`);

/** Symbol (preferred) or logo path of a set; null => show fallback emblem. */
export function setIconUrl(set: SetEntity): string | null {
  const raw = set.symbolUrl?.trim() ? set.symbolUrl : set.logoUrl?.trim() ? set.logoUrl : null;
  return raw ? withWebp(raw) : null;
}
export const setLogoImageUrl = (set: SetEntity): string | null =>
  set.logoUrl?.trim() ? withWebp(set.logoUrl) : null;
export const setSymbolImageUrl = (set: SetEntity): string | null =>
  set.symbolUrl?.trim() ? withWebp(set.symbolUrl) : null;

export const cardThumbnailImageUrl = (card: CardCatalogEntity): string | null =>
  card.imageUrl?.trim() ? (IMG_EXT_REGEX.test(card.imageUrl) ? card.imageUrl : `${card.imageUrl}/low.webp`) : null;
export const cardHighResImageUrl = (card: CardCatalogEntity): string | null =>
  card.imageUrl?.trim() ? (IMG_EXT_REGEX.test(card.imageUrl) ? card.imageUrl : `${card.imageUrl}/high.webp`) : null;

export function isPromoCard(card: CardCatalogEntity): boolean {
  const idLower = card.setId.toLowerCase();
  const nameLower = card.setName.toLowerCase();
  const rarityLower = card.rarity.toLowerCase();
  return (
    rarityLower.includes('promo') || nameLower.includes('promo') || idLower.endsWith('p') || idLower === 'p-a'
  );
}

/** Preserves the exact rarity string from the DB; empty/unknown/none => "Other". */
export function normalizedRarityBucket(card: CardCatalogEntity): string {
  const r = card.rarity.trim();
  const lower = r.toLowerCase();
  return r.length === 0 || lower === 'unknown' || lower === 'none' ? 'Other' : r;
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
    const b = bucket.trim().toLowerCase();
    const idx = customOrder.findIndex((o) => o.toLowerCase() === b);
    if (idx >= 0) return idx;
    return customOrder.length + defaultRarityPriority(bucket);
  }
  return defaultRarityPriority(bucket);
}

export const isSpecialRarityBucket = (bucket: string): boolean => defaultRarityPriority(bucket) <= 11;

// ───────────────────────── Physical set filter ─────────────────────────

const digitalSeriesRegex = /^(tcgp|tcgl|live)$/i;
const pocketSetIdRegexA = /^A\d+[a-z]?$/i;
const pocketSetIdRegexB = /^B\d+[a-z]?$/i;
const pocketPromoIdRegex = /^P-[A-Z]$/i;
const digitalAssetPathRegex = /\/(tcgp|tcgl|live)\//i;

export interface SetFilterInput {
  setId: string;
  setName?: string | null;
  serieId?: string | null;
  serieName?: string | null;
  logoUrl?: string | null;
  symbolUrl?: string | null;
}

export function isDigitalOnlySet(i: SetFilterInput): boolean {
  const cleanId = i.setId.trim();
  const idLower = cleanId.toLowerCase();
  const serieIdLower = (i.serieId ?? '').trim().toLowerCase();
  const serieNameLower = (i.serieName ?? '').trim().toLowerCase();
  const nameLower = (i.setName ?? '').trim().toLowerCase();

  if (
    serieIdLower &&
    (digitalSeriesRegex.test(serieIdLower) ||
      serieIdLower.includes('tcgp') ||
      serieIdLower.includes('tcgl') ||
      serieIdLower.includes('live'))
  ) {
    return true;
  }
  if (serieNameLower.includes('tcg pocket') || serieNameLower.includes('tcg live')) return true;
  if (
    cleanId &&
    (pocketSetIdRegexA.test(cleanId) ||
      pocketSetIdRegexB.test(cleanId) ||
      pocketPromoIdRegex.test(cleanId) ||
      idLower.includes('tcgp') ||
      idLower.includes('tcgl') ||
      idLower.includes('live'))
  ) {
    return true;
  }
  if (
    nameLower.includes('tcg pocket') ||
    nameLower.includes('tcg live') ||
    nameLower === 'promo-a' ||
    nameLower === 'promo-b'
  ) {
    return true;
  }
  if (
    (i.logoUrl && digitalAssetPathRegex.test(i.logoUrl)) ||
    (i.symbolUrl && digitalAssetPathRegex.test(i.symbolUrl))
  ) {
    return true;
  }
  return false;
}

export const isPhysicalSetInput = (i: SetFilterInput): boolean => !isDigitalOnlySet(i);

/** Physical (non-TCG Pocket/Live) set check for a stored set. */
export function isPhysicalSet(set: SetEntity): boolean {
  return isPhysicalSetInput({
    setId: effectiveApiSetId(set),
    setName: set.name,
    logoUrl: set.logoUrl,
    symbolUrl: set.symbolUrl,
  });
}

// ───────────────────────── Energy detection (kept for completeness; used by UI filters) ─────────────────────────

const BASIC_ENERGY_ELEMENT_NAMES = new Set([
  'grass', 'fire', 'water', 'lightning', 'electric', 'psychic', 'fighting', 'darkness', 'dark', 'metal', 'steel', 'fairy',
]);
const COLLECTIBLE_ENERGY_RARITY_TOKENS = [
  'hyper', 'secret', 'ultra', 'special illustration', 'illustration rare', 'gold', 'textured', 'ur', 'sr', 'sar',
];

export function isBasicEnergy(card: CardCatalogEntity): boolean {
  const normalizedRarity = card.rarity.trim().toLowerCase();
  if (normalizedRarity === 'basic energy') return true;
  if (COLLECTIBLE_ENERGY_RARITY_TOKENS.some((t) => normalizedRarity.includes(t))) return false;
  const digits = card.localId.trim().replace(/\D/g, '');
  const localInt = digits ? Number(digits) : null;
  if (card.setCardCount > 15 && localInt != null && localInt > card.setCardCount) return false;
  const normalizedName = card.name.trim().toLowerCase().replace(WHITESPACE_COLLAPSE_REGEX, ' ');
  if (normalizedName.startsWith('basic ') && normalizedName.includes('energy')) return true;
  const compact = normalizedName.replace(/ /g, '');
  if (compact.startsWith('基本') && compact.endsWith('エネルギー')) return true;
  if (card.category.toLowerCase() === 'energy') {
    for (const el of BASIC_ENERGY_ELEMENT_NAMES) {
      if (normalizedName === `${el} energy` || normalizedName === `basic ${el} energy`) return true;
    }
  }
  return false;
}

// helper re-exports used by other core modules
export { trimChars, trimStartChar, substringAfter, cmpStr, pos, firstPos };
export type { CollectionItemWithCard, SealedCollectionItemWithProduct };
