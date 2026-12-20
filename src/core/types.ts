/**
 * Entity types (1:1 port of Room entities from data/local/Entities.kt).
 * Nullable Kotlin fields are `T | null` here.
 */

export interface SetEntity {
  setId: string;
  name: string;
  /** Media path inside IndexedDB `media` table (e.g. "modules/sv1/images/sv1.webp") or http(s) URL. */
  logoUrl: string | null;
  symbolUrl: string | null;
  officialCount: number;
  totalCount: number;
  releaseDate: string | null;
  cardsSynced: boolean;
  updatedAt: number;
  /** API language: "en" | "ja" */
  language: string;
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
  imageUrl: string | null;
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
  /** Auto-increment; undefined for not-yet-inserted items. */
  id?: number;
  cardId: string;
  /** CardVariant name, e.g. "NORMAL" */
  variant: string;
  /** CardCondition name, e.g. "NM" */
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

export interface CollectionItemWithCard {
  item: CollectionItemEntity;
  card: CardCatalogEntity;
}

export interface SealedCollectionItemWithProduct {
  item: SealedCollectionItemEntity;
  sealed: SealedProductEntity;
}

export interface SetOwnedCountTuple {
  setId: string;
  uniqueOwnedCount: number;
  totalCopies: number;
}

/** Meta of an imported module (was InstalledModuleMeta in VaultPreferences.kt). */
export interface InstalledModuleMeta {
  moduleId: string;
  eraId?: string;
  eraLabel: string;
  builtAt: string;
  schemaVersion: string;
  setsCount: number;
  cardsCount: number;
  sealedCount: number;
  setIds: string[];
  importedAtMillis: number;
  /** SHA-256 of the remote part zip this module was installed from (empty for manual imports). */
  sha256?: string;
}

/** Generic key-value cache stored in IndexedDB (e.g. remote catalog manifest). */
export interface RemoteCacheRecord {
  key: string;
  value: unknown;
  updatedAt: number;
}

/** Binary media stored in IndexedDB (images extracted from module zips). */
export interface MediaRecord {
  path: string;
  moduleId: string;
  blob: Blob;
}

/** Result type used by repository operations that returned kotlin.Result. */
export type Result<T> = { ok: true; value: T } | { ok: false; error: string };

export const ok = <T>(value: T): Result<T> => ({ ok: true, value });
export const fail = <T = never>(error: unknown): Result<T> => ({
  ok: false,
  error: error instanceof Error ? error.message : String(error),
});
