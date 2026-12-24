// 1:1 port of Android com.example.data.local.Entities & com.example.domain.model.Models

export interface SetEntity {
  setId: string;
  name: string;
  logoUrl: string | null;
  symbolUrl: string | null;
  officialCount: number;
  totalCount: number;
  releaseDate: string | null;
  cardsSynced: boolean;
  updatedAt: number;
  language: string; // 'en' | 'ja' | 'zh'
  apiSetId: string;
}

export interface CardCatalogEntity {
  cardId: string;
  setId: string;
  setName: string;
  localId: string;
  setCardCount: number;
  displayNumber: string;
  name: string;
  rarity: string;
  category: string;
  imageUrl: string | null; // media://key, https://..., or null
  hasNormal: boolean;
  hasHolo: boolean;
  hasReverse: boolean;
  hasFirstEdition: boolean;
  trendEur: number | null;
  trendHoloEur: number | null;
  avg7Eur: number | null;
  lowEur: number | null;
  lowHoloEur: number | null;
  cardmarketUpdated: string | null;
  priceUpdatedAt: number;
  manualPricePln: number | null;
  language: string;
  apiCardId: string;
  cardmarketProductId: number | null;
}

export interface CollectionItemEntity {
  id?: number;
  cardId: string;
  variant: string;
  condition: string;
  quantity: number;
  purchasePricePln: number;
  addedAt: number;
}

export interface PortfolioSnapshotEntity {
  dateKey: string;
  totalValuePln: number;
  totalValueEur: number;
  totalCostPln: number;
  eurPlnRate: number;
  totalCardsCount: number;
  recordedAt: number;
}

export interface SealedProductEntity {
  sealedId: string;
  setId: string;
  setName: string;
  setCode: string;
  name: string;
  imageUrl: string | null;
  manualPricePln: number | null;
  language: string;
  cardmarketProductId: number | null;
  trendEur: number | null;
  avg7Eur: number | null;
  lowEur: number | null;
  priceUpdatedAt: number;
}

export interface SealedCollectionItemEntity {
  id?: number;
  sealedId: string;
  condition: string;
  quantity: number;
  purchasePricePln: number;
  addedAt: number;
}

export interface CardVisualHashEntity {
  cardId: string;
  language: string;
  // Stored as 16-char lowercase hex strings for safe IndexedDB serialization (including Safari)
  artDHashHex: string;
  fullDHashHex: string;
  colorSignatureHex: string;
}

export interface CustomSetEntry {
  name: string;
  language: string;
}

export interface InstalledModuleMeta {
  moduleId: string;
  eraLabel: string;
  builtAt: string;
  schemaVersion: string;
  setsCount: number;
  cardsCount: number;
  sealedCount: number;
  setIds: string[];
  importedAtMillis: number;
  sha256: string;
}

export type CardVariant = 'NORMAL' | 'HOLO' | 'REVERSE_HOLO' | 'FIRST_EDITION';

export const CARD_VARIANTS: readonly CardVariant[] = [
  'NORMAL',
  'HOLO',
  'REVERSE_HOLO',
  'FIRST_EDITION',
];

export const CARD_VARIANT_META: Record<CardVariant, { labelPl: string; shortCode: string }> = {
  NORMAL: { labelPl: 'Normal', shortCode: 'STD' },
  HOLO: { labelPl: 'Holo', shortCode: 'HOLO' },
  REVERSE_HOLO: { labelPl: 'Reverse Holo', shortCode: 'REV' },
  FIRST_EDITION: { labelPl: '1st Edition', shortCode: '1ST' },
};

export function parseCardVariant(raw: string): CardVariant {
  if (raw === 'HOLO' || raw === 'REVERSE_HOLO' || raw === 'FIRST_EDITION' || raw === 'NORMAL') {
    return raw;
  }
  return 'NORMAL';
}

export type CardCondition = 'NM' | 'LP' | 'MP' | 'HP' | 'DMG';

export const CARD_CONDITIONS: readonly CardCondition[] = ['NM', 'LP', 'MP', 'HP', 'DMG'];

export const CARD_CONDITION_META: Record<CardCondition, { label: string; fullNamePl: string }> = {
  NM: { label: 'NM', fullNamePl: 'Near Mint' },
  LP: { label: 'LP', fullNamePl: 'Lightly Played' },
  MP: { label: 'MP', fullNamePl: 'Moderately Played' },
  HP: { label: 'HP', fullNamePl: 'Heavily Played' },
  DMG: { label: 'DMG', fullNamePl: 'Damaged' },
};

export function parseCardCondition(raw: string): CardCondition {
  if (raw === 'NM' || raw === 'LP' || raw === 'MP' || raw === 'HP' || raw === 'DMG') {
    return raw;
  }
  return 'NM';
}

export type ChartRange = 'D7' | 'D30' | 'D90' | 'ALL';

export const CHART_RANGES: readonly { id: ChartRange; label: string; days: number | null }[] = [
  { id: 'D7', label: '7D', days: 7 },
  { id: 'D30', label: '1M', days: 30 },
  { id: 'D90', label: '3M', days: 90 },
  { id: 'ALL', label: 'MAX', days: null },
];

export type CardLanguage = 'ENGLISH' | 'JAPANESE' | 'CHINESE';

export const CARD_LANGUAGES: readonly CardLanguage[] = ['ENGLISH', 'JAPANESE', 'CHINESE'];

export const CARD_LANGUAGE_META: Record<
  CardLanguage,
  { labelPl: string; shortBadge: string; apiLanguages: string[] }
> = {
  ENGLISH: { labelPl: 'Angielskie', shortBadge: 'EN', apiLanguages: ['en'] },
  JAPANESE: { labelPl: 'Japońskie', shortBadge: 'JP', apiLanguages: ['ja'] },
  CHINESE: { labelPl: 'Chińskie', shortBadge: 'ZH', apiLanguages: ['zh'] },
};

export function cardLanguageFromApi(lang: string | null | undefined): CardLanguage {
  const clean = (lang ?? '').trim().toLowerCase();
  if (clean === 'ja' || clean === 'jp') return 'JAPANESE';
  if (clean.startsWith('zh') || clean === 'cn') return 'CHINESE';
  return 'ENGLISH';
}

export type CardmarketPriceType = 'AVG' | 'LOW';

export const CARDMARKET_PRICE_TYPES: readonly { id: CardmarketPriceType; label: string }[] = [
  { id: 'AVG', label: 'Avg' },
  { id: 'LOW', label: 'Low' },
];

export function parsePriceType(raw: string | null | undefined): CardmarketPriceType {
  if (!raw || raw.toUpperCase() === 'TREND' || raw.trim() === '') return 'AVG';
  return raw.toUpperCase() === 'LOW' ? 'LOW' : 'AVG';
}

export function effectiveApiSetId(set: SetEntity): string {
  return set.apiSetId?.trim() ? set.apiSetId : set.setId.includes(':') ? set.setId.split(':').slice(1).join(':') : set.setId;
}

export function effectiveApiCardId(card: CardCatalogEntity): string {
  return card.apiCardId?.trim() ? card.apiCardId : card.cardId.includes(':') ? card.cardId.split(':').slice(1).join(':') : card.cardId;
}

export function getSetLanguage(set: SetEntity): CardLanguage {
  return cardLanguageFromApi(set.language);
}

export function getCardLanguage(card: CardCatalogEntity): CardLanguage {
  return cardLanguageFromApi(card.language);
}

export function getSealedLanguage(sealed: SealedProductEntity): CardLanguage {
  return cardLanguageFromApi(sealed.language);
}

export function cardLanguageBadgeLabel(card: CardCatalogEntity): string | null {
  const l = (card.language ?? '').toLowerCase();
  if (l === 'ja' || l === 'jp') return 'JP';
  if (l === 'zh' || l === 'cn') return 'ZH';
  return null;
}

export function sealedLanguageBadgeLabel(sealed: SealedProductEntity): string | null {
  const l = (sealed.language ?? '').toLowerCase();
  if (l === 'ja' || l === 'jp') return 'JP';
  return null;
}

const VARIANT_PARENS_SUFFIX_REGEX = /\s*\(([^()]+)\)\s*$/;
const VARIANT_BRACKETS_SUFFIX_REGEX = /\s*\[([^\[\]]+)\]\s*$/;
const TRAILING_NUM_SUFFIX_REGEX = /\s*[-–]\s*[A-Za-z]{0,4}\d{1,4}(?:\/[A-Za-z0-9-]+)?\s*$/;

export function cardNumberGroupKey(card: CardCatalogEntity): string {
  const disp = (card.displayNumber ?? '').trim();
  if (disp.length > 0 && disp !== '—') {
    return `${card.setId.toLowerCase()}|${disp.toLowerCase()}`;
  }
  const local = (card.localId ?? '').trim();
  if (local.length > 0) {
    return `${card.setId.toLowerCase()}|${local.toLowerCase()}`;
  }
  return card.cardId;
}

export function printVariantLabel(card: CardCatalogEntity, baseCardName?: string | null): string {
  const withoutNum = card.name.trim().replace(TRAILING_NUM_SUFFIX_REGEX, '').trim();
  const parensMatch = VARIANT_PARENS_SUFFIX_REGEX.exec(withoutNum);
  if (parensMatch) {
    return parensMatch[1].trim();
  }
  const bracketMatch = VARIANT_BRACKETS_SUFFIX_REGEX.exec(withoutNum);
  if (bracketMatch) {
    return bracketMatch[1].trim();
  }
  if (baseCardName && baseCardName.trim().length > 0) {
    const cleanBase = baseCardName.trim().replace(TRAILING_NUM_SUFFIX_REGEX, '').trim();
    if (
      withoutNum.toLowerCase() !== cleanBase.toLowerCase() &&
      withoutNum.toLowerCase().startsWith(cleanBase.toLowerCase())
    ) {
      const extra = withoutNum.slice(cleanBase.length).replace(/^[\s\-–:()]+|[\s\-–:()]+$/g, '');
      if (extra.length > 0) return extra;
    }
  }
  return 'Podstawowa';
}

export function hasExplicitPrintSuffix(card: CardCatalogEntity): boolean {
  const withoutNum = card.name.trim().replace(TRAILING_NUM_SUFFIX_REGEX, '').trim();
  return VARIANT_PARENS_SUFFIX_REGEX.test(withoutNum) || VARIANT_BRACKETS_SUFFIX_REGEX.test(withoutNum);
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

export interface CardSearchQueryParts {
  query: string;
  altQuery: string;
  localOnly: string;
  altLocalOnly: string;
}

const SLASH_QUERY_REGEX = /^([A-Za-z0-9-]+)\/([A-Za-z0-9-]+)$/;

export function buildCardSearchQueryParts(rawQuery: string): CardSearchQueryParts {
  const clean = rawQuery.trim();
  if (!clean) return { query: '', altQuery: '', localOnly: '', altLocalOnly: '' };

  const slashMatch = SLASH_QUERY_REGEX.exec(clean);
  if (slashMatch) {
    const num = slashMatch[1];
    const denom = slashMatch[2];
    const stripped = num.replace(/^0+/, '') || '0';
    const isAllDigits = /^\d+$/.test(num);
    const padded = isAllDigits && num.length < 3 ? num.padStart(3, '0') : num;
    const altNum = stripped !== num ? stripped : padded !== num ? padded : '';
    const altFull = altNum ? `${altNum}/${denom}` : '';
    return {
      query: clean,
      altQuery: altFull,
      localOnly: num,
      altLocalOnly: altNum,
    };
  }

  if (!clean.includes(' ') && /\d/.test(clean)) {
    const stripped = clean.replace(/^0+/, '') || '0';
    const isAllDigits = /^\d+$/.test(clean);
    const padded = isAllDigits && clean.length < 3 ? clean.padStart(3, '0') : clean;
    const alt = stripped !== clean ? stripped : padded !== clean ? padded : '';
    return { query: clean, altQuery: alt, localOnly: '', altLocalOnly: '' };
  }

  return { query: clean, altQuery: '', localOnly: '', altLocalOnly: '' };
}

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

export function emptyPortfolioSummary(eurPlnRate = 4.3): PortfolioSummary {
  return {
    totalCopies: 0,
    uniqueCards: 0,
    sealedCopies: 0,
    uniqueSealed: 0,
    totalValuePln: 0,
    totalValueEur: 0,
    totalCostPln: 0,
    eurPlnRate,
    rarityBreakdown: [],
    finishBreakdown: [],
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

function pos(v: number | null | undefined): number | null {
  return typeof v === 'number' && Number.isFinite(v) && v > 0 ? v : null;
}

export function effectiveMarketPriceEur(
  card: CardCatalogEntity,
  variant: CardVariant = 'NORMAL',
  priceType: CardmarketPriceType = 'AVG'
): number | null {
  const isHolo = variant === 'HOLO' || variant === 'FIRST_EDITION' || variant === 'REVERSE_HOLO';
  if (priceType === 'AVG') {
    if (isHolo) {
      return (
        pos(card.avg7Eur) ??
        pos(card.trendHoloEur) ??
        pos(card.trendEur) ??
        pos(card.lowHoloEur) ??
        pos(card.lowEur)
      );
    }
    return (
      pos(card.avg7Eur) ??
      pos(card.trendEur) ??
      pos(card.lowEur) ??
      pos(card.trendHoloEur)
    );
  }
  if (isHolo) {
    return (
      pos(card.lowHoloEur) ??
      pos(card.lowEur) ??
      pos(card.trendHoloEur) ??
      pos(card.trendEur) ??
      pos(card.avg7Eur)
    );
  }
  return (
    pos(card.lowEur) ??
    pos(card.trendEur) ??
    pos(card.avg7Eur) ??
    pos(card.lowHoloEur)
  );
}

export function effectiveUnitPricePln(
  card: CardCatalogEntity,
  variant: CardVariant = 'NORMAL',
  eurPlnRate = 4.3,
  priceType: CardmarketPriceType = 'AVG'
): number | null {
  const manual = pos(card.manualPricePln);
  if (manual !== null) return manual;
  const eur = effectiveMarketPriceEur(card, variant, priceType);
  if (eur === null) return null;
  return eur * eurPlnRate;
}

export function effectiveUnitPricePlnWithFallback(
  card: CardCatalogEntity,
  variant: CardVariant = 'NORMAL',
  eurPlnRate = 4.3,
  siblingVariants: CardCatalogEntity[] = [],
  priceType: CardmarketPriceType = 'AVG'
): { pricePln: number | null; isFallback: boolean } {
  const own = effectiveUnitPricePln(card, variant, eurPlnRate, priceType);
  if (own !== null) return { pricePln: own, isFallback: false };
  const orderedSiblings = sortedPrintVariants(siblingVariants.filter((s) => s.cardId !== card.cardId));
  for (const sibling of orderedSiblings) {
    const sp =
      effectiveUnitPricePln(sibling, variant, eurPlnRate, priceType) ??
      effectiveUnitPricePln(sibling, 'NORMAL', eurPlnRate, priceType);
    if (sp !== null && sp > 0) return { pricePln: sp, isFallback: true };
  }
  return { pricePln: null, isFallback: false };
}

export function cardHasManualPriceOverride(card: CardCatalogEntity): boolean {
  return (card.manualPricePln ?? 0) > 0;
}

export function sealedEffectiveMarketPriceEur(
  sealed: SealedProductEntity,
  priceType: CardmarketPriceType = 'AVG'
): number | null {
  if (priceType === 'AVG') {
    return pos(sealed.avg7Eur) ?? pos(sealed.trendEur) ?? pos(sealed.lowEur);
  }
  return pos(sealed.lowEur) ?? pos(sealed.trendEur) ?? pos(sealed.avg7Eur);
}

export function sealedEffectiveUnitPricePln(
  sealed: SealedProductEntity,
  eurPlnRate = 4.3,
  priceType: CardmarketPriceType = 'AVG'
): number | null {
  const manual = pos(sealed.manualPricePln);
  if (manual !== null) return manual;
  const eur = sealedEffectiveMarketPriceEur(sealed, priceType);
  if (eur === null) return null;
  return eur * eurPlnRate;
}

export function sealedHasManualPriceOverride(sealed: SealedProductEntity): boolean {
  return (sealed.manualPricePln ?? 0) > 0;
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

function appendWebpIfNeeded(raw: string | null | undefined): string | null {
  if (!raw || !raw.trim()) return null;
  const clean = raw.trim();
  if (
    clean.startsWith('media://') ||
    clean.startsWith('data:') ||
    clean.startsWith('blob:') ||
    clean.endsWith('.webp') ||
    clean.endsWith('.png') ||
    clean.endsWith('.jpg') ||
    clean.endsWith('.jpeg')
  ) {
    return clean;
  }
  return `${clean}.webp`;
}

export function setLogoImageUrl(set: SetEntity): string | null {
  return appendWebpIfNeeded(set.logoUrl);
}

export function setSymbolImageUrl(set: SetEntity): string | null {
  return appendWebpIfNeeded(set.symbolUrl);
}

export function cardThumbnailUrl(card: CardCatalogEntity): string | null {
  const base = card.imageUrl?.trim();
  if (!base) return null;
  if (
    base.startsWith('media://') ||
    base.startsWith('data:') ||
    base.startsWith('blob:') ||
    base.endsWith('.webp') ||
    base.endsWith('.png') ||
    base.endsWith('.jpg') ||
    base.endsWith('.jpeg')
  ) {
    return base;
  }
  return `${base}/low.webp`;
}

export function cardHighResUrl(card: CardCatalogEntity): string | null {
  const base = card.imageUrl?.trim();
  if (!base) return null;
  if (
    base.startsWith('media://') ||
    base.startsWith('data:') ||
    base.startsWith('blob:') ||
    base.endsWith('.webp') ||
    base.endsWith('.png') ||
    base.endsWith('.jpg') ||
    base.endsWith('.jpeg')
  ) {
    return base;
  }
  return `${base}/high.webp`;
}

export function normalizedRarityBucket(card: CardCatalogEntity): string {
  const r = (card.rarity ?? '').trim();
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

export function isSpecialRarityBucket(bucket: string): boolean {
  return defaultRarityPriority(bucket) <= 11;
}

const digitalSeriesRegex = /^(tcgp|tcgl|live)$/i;
const pocketSetIdRegexA = /^A\d+[a-z]?$/i;
const pocketSetIdRegexB = /^B\d+[a-z]?$/i;
const pocketPromoIdRegex = /^P-[A-Z]$/i;
const digitalAssetPathRegex = /\/(tcgp|tcgl|live)\//i;

export function isDigitalOnlySet(params: {
  setId: string;
  setName?: string | null;
  serieId?: string | null;
  serieName?: string | null;
  logoUrl?: string | null;
  symbolUrl?: string | null;
}): boolean {
  const cleanId = params.setId.trim();
  const idLower = cleanId.toLowerCase();
  const serieIdLower = (params.serieId ?? '').trim().toLowerCase();
  const serieNameLower = (params.serieName ?? '').trim().toLowerCase();
  const nameLower = (params.setName ?? '').trim().toLowerCase();

  if (
    serieIdLower &&
    (digitalSeriesRegex.test(serieIdLower) ||
      serieIdLower.includes('tcgp') ||
      serieIdLower.includes('tcgl') ||
      serieIdLower.includes('live'))
  ) {
    return true;
  }

  if (serieNameLower.includes('tcg pocket') || serieNameLower.includes('tcg live')) {
    return true;
  }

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
    (params.logoUrl && digitalAssetPathRegex.test(params.logoUrl)) ||
    (params.symbolUrl && digitalAssetPathRegex.test(params.symbolUrl))
  ) {
    return true;
  }

  return false;
}

export function isPhysicalSetEntity(set: SetEntity): boolean {
  return !isDigitalOnlySet({
    setId: effectiveApiSetId(set),
    setName: set.name,
    logoUrl: set.logoUrl,
    symbolUrl: set.symbolUrl,
  });
}

export function normalizeLangCode(raw: string | null | undefined): 'en' | 'ja' | 'zh' {
  const clean = (raw ?? '').trim().toLowerCase();
  if (clean.startsWith('j')) return 'ja';
  if (clean.startsWith('z') || clean === 'cn') return 'zh';
  return 'en';
}

export function todayIsoDateKey(d = new Date()): string {
  const y = d.getFullYear();
  const m = String(d.getMonth() + 1).padStart(2, '0');
  const day = String(d.getDate()).padStart(2, '0');
  return `${y}-${m}-${day}`;
}

export function daysAgoIsoDateKey(days: number, now = new Date()): string {
  const copy = new Date(now.getFullYear(), now.getMonth(), now.getDate() - days);
  return todayIsoDateKey(copy);
}
