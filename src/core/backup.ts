/**
 * Backup JSON (port of BackupManager.kt). Schema is byte-compatible with Android backups:
 *   { schemaVersion: 3, app: "PokeVault", exportedAt, eurPlnRate, items[], sealedItems[], snapshots[] }
 * Null fields are omitted when serialising (Moshi default), indent = 2 spaces.
 */
import type {
  CardCatalogEntity,
  CollectionItemEntity,
  PortfolioSnapshotEntity,
  SealedCollectionItemEntity,
  SealedProductEntity,
} from './types';
import { makeCard, makeSealed } from './models';

export interface BackupCollectionItemDto {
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
  lowEur?: number | null;
  lowHoloEur?: number | null;
  manualPricePln?: number | null;
  cardmarketProductId?: number | null;
  variant: string;
  condition: string;
  quantity: number;
  purchasePricePln: number;
  addedAt: number;
  language: string;
  apiCardId: string;
}

export interface BackupSealedItemDto {
  sealedId: string;
  setId: string;
  setName: string;
  setCode: string;
  name: string;
  imageUrl?: string | null;
  trendEur?: number | null;
  avg7Eur?: number | null;
  lowEur?: number | null;
  manualPricePln?: number | null;
  cardmarketProductId?: number | null;
  condition: string;
  quantity: number;
  purchasePricePln: number;
  addedAt: number;
  language: string;
}

export interface BackupSnapshotDto {
  dateKey: string;
  totalValuePln: number;
  totalValueEur: number;
  totalCostPln: number;
  eurPlnRate: number;
  totalCardsCount: number;
  recordedAt: number;
}

export interface BackupCustomSetDto {
  name: string;
  language: string;
}

export interface BackupPreferencesDto {
  enabledLanguages?: string[];
  eurPlnRate?: number;
  dailyPriceSnapshotsEnabled?: boolean;
  hiddenSetIds?: string[];
  customRarityOrder?: string[];
  defaultCollectionSort?: string;
  defaultCollectionSealedSort?: string;
  defaultSetCardsSort?: string;
  defaultSetSealedSort?: string;
  hideUnmappedSealed?: boolean;
  priceMetricMode?: string;
}

export interface BackupPayloadDto {
  schemaVersion: number;
  app: string;
  exportedAt: number;
  eurPlnRate: number;
  items: BackupCollectionItemDto[];
  sealedItems: BackupSealedItemDto[];
  snapshots: BackupSnapshotDto[];
  customSets?: BackupCustomSetDto[];
  preferences?: BackupPreferencesDto | null;
}

/** Moshi-like serialisation: nulls omitted, 2-space indent. */
export function serializeBackup(payload: BackupPayloadDto): string {
  return JSON.stringify(payload, (_k, v) => (v === null ? undefined : v), 2);
}

const isObj = (v: unknown): v is Record<string, unknown> => !!v && typeof v === 'object' && !Array.isArray(v);
const reqStr = (o: Record<string, unknown>, k: string): string => {
  const v = o[k];
  if (typeof v !== 'string') throw new Error(`Brak pola "${k}"`);
  return v;
};
const optStr = (o: Record<string, unknown>, k: string, d = ''): string => (typeof o[k] === 'string' ? (o[k] as string) : d);
const nullStr = (o: Record<string, unknown>, k: string): string | null => (typeof o[k] === 'string' ? (o[k] as string) : null);
const nullNum = (o: Record<string, unknown>, k: string): number | null => {
  const v = o[k];
  return typeof v === 'number' && Number.isFinite(v) ? v : null;
};
const reqNum = (o: Record<string, unknown>, k: string): number => {
  const v = o[k];
  if (typeof v !== 'number' || !Number.isFinite(v)) throw new Error(`Brak pola "${k}"`);
  return v;
};
const optNum = (o: Record<string, unknown>, k: string, d: number): number => nullNum(o, k) ?? d;
const optBool = (o: Record<string, unknown>, k: string, d: boolean): boolean => (typeof o[k] === 'boolean' ? (o[k] as boolean) : d);
const arr = (v: unknown): unknown[] => (Array.isArray(v) ? v : []);

/** Returns null for invalid JSON / schema (like `deserialize` returning null in Kotlin). */
export function deserializeBackup(json: string): BackupPayloadDto | null {
  try {
    const root = JSON.parse(json.charCodeAt(0) === 0xfeff ? json.slice(1) : json);
    if (!isObj(root)) return null;
    const items = arr(root.items).map((x): BackupCollectionItemDto => {
      if (!isObj(x)) throw new Error('item');
      return {
        cardId: reqStr(x, 'cardId'),
        setId: reqStr(x, 'setId'),
        setName: reqStr(x, 'setName'),
        localId: reqStr(x, 'localId'),
        setCardCount: reqNum(x, 'setCardCount'),
        displayNumber: reqStr(x, 'displayNumber'),
        name: reqStr(x, 'name'),
        rarity: reqStr(x, 'rarity'),
        category: optStr(x, 'category', 'Pokemon'),
        imageUrl: nullStr(x, 'imageUrl'),
        hasNormal: optBool(x, 'hasNormal', true),
        hasHolo: optBool(x, 'hasHolo', false),
        hasReverse: optBool(x, 'hasReverse', false),
        hasFirstEdition: optBool(x, 'hasFirstEdition', false),
        trendEur: nullNum(x, 'trendEur'),
        trendHoloEur: nullNum(x, 'trendHoloEur'),
        avg7Eur: nullNum(x, 'avg7Eur'),
        lowEur: nullNum(x, 'lowEur'),
        lowHoloEur: nullNum(x, 'lowHoloEur'),
        manualPricePln: nullNum(x, 'manualPricePln'),
        cardmarketProductId: nullNum(x, 'cardmarketProductId'),
        variant: reqStr(x, 'variant'),
        condition: reqStr(x, 'condition'),
        quantity: reqNum(x, 'quantity'),
        purchasePricePln: reqNum(x, 'purchasePricePln'),
        addedAt: reqNum(x, 'addedAt'),
        language: optStr(x, 'language', 'en'),
        apiCardId: optStr(x, 'apiCardId', ''),
      };
    });
    const sealedItems = arr(root.sealedItems).map((x): BackupSealedItemDto => {
      if (!isObj(x)) throw new Error('sealed');
      return {
        sealedId: reqStr(x, 'sealedId'),
        setId: reqStr(x, 'setId'),
        setName: reqStr(x, 'setName'),
        setCode: reqStr(x, 'setCode'),
        name: reqStr(x, 'name'),
        imageUrl: nullStr(x, 'imageUrl'),
        trendEur: nullNum(x, 'trendEur'),
        avg7Eur: nullNum(x, 'avg7Eur'),
        lowEur: nullNum(x, 'lowEur'),
        manualPricePln: nullNum(x, 'manualPricePln'),
        cardmarketProductId: nullNum(x, 'cardmarketProductId'),
        condition: optStr(x, 'condition', 'NM'),
        quantity: optNum(x, 'quantity', 1),
        purchasePricePln: optNum(x, 'purchasePricePln', 0),
        addedAt: optNum(x, 'addedAt', Date.now()),
        language: optStr(x, 'language', 'en'),
      };
    });
    const snapshots = arr(root.snapshots).map((x): BackupSnapshotDto => {
      if (!isObj(x)) throw new Error('snapshot');
      return {
        dateKey: reqStr(x, 'dateKey'),
        totalValuePln: reqNum(x, 'totalValuePln'),
        totalValueEur: reqNum(x, 'totalValueEur'),
        totalCostPln: reqNum(x, 'totalCostPln'),
        eurPlnRate: reqNum(x, 'eurPlnRate'),
        totalCardsCount: reqNum(x, 'totalCardsCount'),
        recordedAt: reqNum(x, 'recordedAt'),
      };
    });
    const customSets = arr(root.customSets)
      .filter(isObj)
      .map((x) => ({
        name: optStr(x, 'name', '').trim(),
        language: optStr(x, 'language', 'en'),
      }))
      .filter((x) => x.name.length > 0);
    const rawPrefs = isObj(root.preferences) ? root.preferences : null;
    const preferences: BackupPreferencesDto | null = rawPrefs
      ? {
          enabledLanguages: arr(rawPrefs.enabledLanguages).filter((v): v is string => typeof v === 'string'),
          eurPlnRate: nullNum(rawPrefs, 'eurPlnRate') ?? undefined,
          dailyPriceSnapshotsEnabled:
            typeof rawPrefs.dailyPriceSnapshotsEnabled === 'boolean'
              ? rawPrefs.dailyPriceSnapshotsEnabled
              : undefined,
          hiddenSetIds: arr(rawPrefs.hiddenSetIds).filter((v): v is string => typeof v === 'string'),
          customRarityOrder: arr(rawPrefs.customRarityOrder).filter((v): v is string => typeof v === 'string'),
          defaultCollectionSort: optStr(rawPrefs, 'defaultCollectionSort', '') || undefined,
          defaultCollectionSealedSort: optStr(rawPrefs, 'defaultCollectionSealedSort', '') || undefined,
          defaultSetCardsSort: optStr(rawPrefs, 'defaultSetCardsSort', '') || undefined,
          defaultSetSealedSort: optStr(rawPrefs, 'defaultSetSealedSort', '') || undefined,
          hideUnmappedSealed:
            typeof rawPrefs.hideUnmappedSealed === 'boolean' ? rawPrefs.hideUnmappedSealed : undefined,
          priceMetricMode: optStr(rawPrefs, 'priceMetricMode', '') || undefined,
        }
      : null;
    return {
      schemaVersion: optNum(root, 'schemaVersion', 4),
      app: optStr(root, 'app', 'PokeVault'),
      exportedAt: optNum(root, 'exportedAt', Date.now()),
      eurPlnRate: optNum(root, 'eurPlnRate', 4.3),
      items,
      sealedItems,
      snapshots,
      customSets,
      preferences,
    };
  } catch {
    return null;
  }
}

// DTO -> entity mappers
export function backupItemToCatalogEntity(d: BackupCollectionItemDto): CardCatalogEntity {
  return makeCard({
    cardId: d.cardId,
    setId: d.setId,
    setName: d.setName,
    localId: d.localId,
    setCardCount: d.setCardCount,
    displayNumber: d.displayNumber,
    name: d.name,
    rarity: d.rarity,
    category: d.category.trim() ? d.category : 'Pokemon',
    imageUrl: d.imageUrl ?? null,
    hasNormal: d.hasNormal,
    hasHolo: d.hasHolo,
    hasReverse: d.hasReverse,
    hasFirstEdition: d.hasFirstEdition,
    trendEur: d.trendEur ?? null,
    trendHoloEur: d.trendHoloEur ?? null,
    avg7Eur: d.avg7Eur ?? null,
    lowEur: d.lowEur ?? null,
    lowHoloEur: d.lowHoloEur ?? null,
    manualPricePln: d.manualPricePln != null && d.manualPricePln > 0 ? d.manualPricePln : null,
    priceUpdatedAt: Date.now(),
    language: d.language.trim() ? d.language : 'en',
    apiCardId: d.apiCardId,
    cardmarketProductId: d.cardmarketProductId != null && d.cardmarketProductId > 0 ? d.cardmarketProductId : null,
  });
}
export const backupItemToCollectionEntity = (d: BackupCollectionItemDto): CollectionItemEntity => ({
  cardId: d.cardId,
  variant: d.variant,
  condition: d.condition,
  quantity: d.quantity,
  purchasePricePln: d.purchasePricePln,
  addedAt: d.addedAt,
});
export const backupSealedToProductEntity = (d: BackupSealedItemDto): SealedProductEntity =>
  makeSealed({
    sealedId: d.sealedId,
    setId: d.setId,
    setName: d.setName,
    setCode: d.setCode,
    name: d.name,
    imageUrl: d.imageUrl ?? null,
    manualPricePln: d.manualPricePln != null && d.manualPricePln > 0 ? d.manualPricePln : null,
    language: d.language.trim() ? d.language : 'en',
    cardmarketProductId: d.cardmarketProductId != null && d.cardmarketProductId > 0 ? d.cardmarketProductId : null,
    trendEur: d.trendEur ?? null,
    avg7Eur: d.avg7Eur ?? null,
    lowEur: d.lowEur ?? null,
    priceUpdatedAt: Date.now(),
  });
export const backupSealedToCollectionEntity = (d: BackupSealedItemDto): SealedCollectionItemEntity => ({
  sealedId: d.sealedId,
  condition: d.condition,
  quantity: d.quantity,
  purchasePricePln: d.purchasePricePln,
  addedAt: d.addedAt,
});
export const backupSnapshotToEntity = (d: BackupSnapshotDto): PortfolioSnapshotEntity => ({ ...d });

// ───────────────────────── Browser file I/O ─────────────────────────

/** Trigger a browser download of `json` (Blob + temporary anchor). Works in iOS Safari (opens share/save sheet). */
export function downloadTextFile(filename: string, text: string, mime = 'application/json'): void {
  const blob = new Blob([text], { type: mime });
  const url = URL.createObjectURL(blob);
  const a = document.createElement('a');
  a.href = url;
  a.download = filename;
  a.style.display = 'none';
  document.body.appendChild(a);
  a.click();
  setTimeout(() => {
    a.remove();
    URL.revokeObjectURL(url);
  }, 2000);
}

export async function readFileAsText(file: Blob): Promise<string> {
  if (typeof file.text === 'function') return file.text();
  return new Promise((resolve, reject) => {
    const r = new FileReader();
    r.onload = () => resolve(String(r.result));
    r.onerror = () => reject(r.error);
    r.readAsText(file);
  });
}

/** Default backup filename, e.g. "pokevault_backup_2026-12-16.json". */
export function backupFileName(now: Date = new Date()): string {
  const p = (n: number) => String(n).padStart(2, '0');
  return `pokevault_backup_${now.getFullYear()}-${p(now.getMonth() + 1)}-${p(now.getDate())}.json`;
}
