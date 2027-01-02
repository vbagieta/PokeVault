export type CardVariant = 'NORMAL' | 'HOLO' | 'REVERSE_HOLO' | 'FIRST_EDITION';
export type CardCondition = 'NM' | 'LP' | 'MP' | 'HP' | 'DMG';
export type CardmarketPriceType = 'AVG' | 'LOW';
export type MarketPriceSource = 'CARDMARKET' | 'TCGPLAYER';
export type ChartRange = 'D7' | 'D30' | 'D90' | 'ALL';
export type DisplayCurrency = 'PLN' | 'EUR';

export type CollectionCardsSort =
  | 'DEFAULT'
  | 'PRICE_DESC'
  | 'PRICE_ASC'
  | 'TREND_DESC'
  | 'TREND_ASC'
  | 'RARITY_DESC'
  | 'RARITY_ASC'
  | 'NUMBER';

export type CollectionSealedSort =
  | 'DEFAULT'
  | 'PRICE_DESC'
  | 'PRICE_ASC'
  | 'TREND_DESC'
  | 'TREND_ASC';

export type SetCardsSort =
  | 'NUMBER'
  | 'PRICE_DESC'
  | 'PRICE_ASC'
  | 'TREND_DESC'
  | 'TREND_ASC'
  | 'RARITY_DESC'
  | 'RARITY_ASC';

export type SetSealedSort =
  | 'DEFAULT'
  | 'PRICE_DESC'
  | 'PRICE_ASC'
  | 'TREND_DESC'
  | 'TREND_ASC';

export interface SetEntity {
  setId: string;
  name: string;
  logoUrl?: string | null;
  symbolUrl?: string | null;
  officialCount: number;
  totalCount: number;
  releaseDate?: string | null;
  cardsSynced: boolean;
  updatedAt: number;
  language: string;
  apiSetId: string;
  moduleId?: string | null;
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
  imageUrl?: string | null;
  hasNormal: boolean;
  hasHolo: boolean;
  hasReverse: boolean;
  hasFirstEdition: boolean;
  trendEur?: number | null;
  trendHoloEur?: number | null;
  avg7Eur?: number | null;
  avgHoloEur?: number | null;
  lowEur?: number | null;
  lowHoloEur?: number | null;
  cardmarketUpdated?: string | null;
  priceUpdatedAt: number;
  manualPricePln?: number | null;
  language: string;
  apiCardId: string;
  cardmarketProductId?: number | null;
  tcgplayerProductId?: number | null;
  tcgMarketUsd?: number | null;
  tcgLowUsd?: number | null;
  tcgMarketHoloUsd?: number | null;
  tcgLowHoloUsd?: number | null;
  preferredPriceSource?: string | null;
}

export interface SealedProductEntity {
  sealedId: string;
  setId: string;
  setName: string;
  setCode: string;
  name: string;
  imageUrl?: string | null;
  trendEur?: number | null;
  avg7Eur?: number | null;
  lowEur?: number | null;
  cardmarketUpdated?: string | null;
  priceUpdatedAt: number;
  manualPricePln?: number | null;
  language: string;
  cardmarketProductId?: number | null;
  tcgplayerProductId?: number | null;
  tcgMarketUsd?: number | null;
  tcgLowUsd?: number | null;
  preferredPriceSource?: string | null;
}

export interface CollectionItemEntity {
  id?: number;
  cardId: string;
  variant: CardVariant;
  condition: CardCondition;
  quantity: number;
  purchasePricePln: number;
  addedAt: number;
}

export interface SealedCollectionItemEntity {
  id?: number;
  sealedId: string;
  condition: CardCondition;
  quantity: number;
  purchasePricePln: number;
  addedAt: number;
}

export interface PortfolioSnapshotEntity {
  dateKey: string;
  priceSource: string;
  totalValuePln: number;
  totalValueEur: number;
  totalCostPln: number;
  eurPlnRate: number;
  totalCardsCount: number;
  recordedAt: number;
  totalValueLowPln?: number | null;
  totalValueLowEur?: number | null;
}

export interface ItemPriceSnapshotEntity {
  itemType: 'card' | 'sealed';
  itemId: string;
  dateKey: string;
  priceSource: string;
  pricePln: number;
  eurPlnRate: number;
  recordedAt: number;
  avgPricePln?: number | null;
  lowPricePln?: number | null;
  avgHoloPricePln?: number | null;
  lowHoloPricePln?: number | null;
  manualPricePln?: number | null;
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
  sha256: string;
  importedAtMillis: number;
}

export interface CustomSetEntry {
  name: string;
  language: string;
}

export interface VaultPrefs {
  eurPlnRate: number;
  usdPlnRate: number;
  eurPlnRateDate: string;
  usdPlnRateDate: string;
  lastPriceSyncAtMillis: number;
  lastCmPriceTag: string;
  priceMetricMode: CardmarketPriceType;
  priceSourceMode: MarketPriceSource;
  displayCurrency: DisplayCurrency;
  defaultCollectionSort: CollectionCardsSort;
  defaultCollectionSealedSort: CollectionSealedSort;
  defaultSetCardsSort: SetCardsSort;
  defaultSetSealedSort: SetSealedSort;
  defaultGridColumns: number;
  cardTrendRange: ChartRange;
  gyroCardTiltEnabled: boolean;
  developerModeEnabled: boolean;
  demoModeEnabled: boolean;
  customRarityOrder: string[];
  customSets: CustomSetEntry[];
  hiddenSetIds: string[];
  installedModules: InstalledModuleMeta[];
  whiteboxColors: Record<string, string>; // sealedId -> #RRGGBB
  itemHistorySources: Record<string, 'CARDMARKET' | 'MANUAL'>;
}

export const DEFAULT_PREFS: VaultPrefs = {
  eurPlnRate: 4.30,
  usdPlnRate: 4.10,
  eurPlnRateDate: '',
  usdPlnRateDate: '',
  lastPriceSyncAtMillis: 0,
  lastCmPriceTag: '',
  priceMetricMode: 'AVG',
  priceSourceMode: 'CARDMARKET',
  displayCurrency: 'PLN',
  defaultCollectionSort: 'DEFAULT',
  defaultCollectionSealedSort: 'DEFAULT',
  defaultSetCardsSort: 'NUMBER',
  defaultSetSealedSort: 'DEFAULT',
  defaultGridColumns: 3,
  cardTrendRange: 'D7',
  gyroCardTiltEnabled: true,
  developerModeEnabled: false,
  demoModeEnabled: false,
  customRarityOrder: [],
  customSets: [],
  hiddenSetIds: [],
  installedModules: [],
  whiteboxColors: {},
  itemHistorySources: {},
};

export interface GroupedCollectionCard {
  card: CardCatalogEntity;
  entries: CollectionItemEntity[];
  totalQuantity: number;
  latestAddedAt: number;
}

export interface GroupedCollectionSealed {
  sealed: SealedProductEntity;
  entries: SealedCollectionItemEntity[];
  totalQuantity: number;
  latestAddedAt: number;
}

export interface ItemPriceTrend {
  deltaPln: number;
  deltaPercent: number;
}

export interface ChartPoint {
  dateKey: string;
  totalCardsCount: number;
  totalValuePln: number;
  totalValueEur: number;
  totalCostPln: number;
}

export interface RemoteEraPartDto {
  id: string;
  file: string;
  url: string;
  sizeBytes: number;
  sha256: string;
  counts?: {
    sets: number;
    cardsTotal: number;
    cardsMapped: number;
    sealedTotal: number;
    sealedMapped: number;
  };
  sets?: string[];
}

export interface RemoteEraDto {
  id: string;
  name: string;
  language: string;
  setsCount: number;
  cardsTotal: number;
  cardsMapped: number;
  sealedTotal: number;
  sealedMapped: number;
  totalSizeBytes: number;
  parts: RemoteEraPartDto[];
}

export interface RemoteEraCatalogDto {
  schemaVersion: string;
  generatedAt: string;
  baseUrl: string;
  eras: RemoteEraDto[];
}
