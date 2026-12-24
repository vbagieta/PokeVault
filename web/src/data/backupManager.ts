// 1:1 port of com.example.data.repository.BackupManager (schemaVersion 4 — compatible with Android!)

import type {
  CardCatalogEntity,
  CollectionItemEntity,
  PortfolioSnapshotEntity,
  SealedCollectionItemEntity,
  SealedProductEntity,
} from '../domain/models';

export interface BackupCustomSetDto {
  name: string;
  language?: string;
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

export interface BackupCollectionItemDto {
  cardId: string;
  setId: string;
  setName: string;
  localId: string;
  setCardCount: number;
  displayNumber: string;
  name: string;
  rarity: string;
  category?: string;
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
  language?: string;
  apiCardId?: string;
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
  condition?: string;
  quantity?: number;
  purchasePricePln?: number;
  addedAt?: number;
  language?: string;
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

export interface BackupPayloadDto {
  schemaVersion: number;
  app: string;
  exportedAt: number;
  eurPlnRate: number;
  items: BackupCollectionItemDto[];
  sealedItems?: BackupSealedItemDto[];
  snapshots?: BackupSnapshotDto[];
  customSets?: BackupCustomSetDto[];
  preferences?: BackupPreferencesDto | null;
}

export function serializeBackup(payload: BackupPayloadDto): string {
  return JSON.stringify(payload, null, 2);
}

export function deserializeBackup(json: string): BackupPayloadDto | null {
  try {
    const parsed = JSON.parse(json) as BackupPayloadDto;
    if (!parsed || typeof parsed !== 'object' || !Array.isArray(parsed.items)) {
      return null;
    }
    return parsed;
  } catch {
    return null;
  }
}

export function backupCardToCatalogEntity(dto: BackupCollectionItemDto): CardCatalogEntity {
  return {
    cardId: dto.cardId,
    setId: dto.setId,
    setName: dto.setName,
    localId: dto.localId,
    setCardCount: dto.setCardCount ?? 0,
    displayNumber: dto.displayNumber,
    name: dto.name,
    rarity: dto.rarity,
    category: dto.category?.trim() || 'Pokemon',
    imageUrl: dto.imageUrl ?? null,
    hasNormal: Boolean(dto.hasNormal),
    hasHolo: Boolean(dto.hasHolo),
    hasReverse: Boolean(dto.hasReverse),
    hasFirstEdition: Boolean(dto.hasFirstEdition),
    trendEur: dto.trendEur ?? null,
    trendHoloEur: dto.trendHoloEur ?? null,
    avg7Eur: dto.avg7Eur ?? null,
    lowEur: dto.lowEur ?? null,
    lowHoloEur: dto.lowHoloEur ?? null,
    cardmarketUpdated: null,
    priceUpdatedAt: Date.now(),
    manualPricePln: dto.manualPricePln && dto.manualPricePln > 0 ? dto.manualPricePln : null,
    language: dto.language?.trim() || 'en',
    apiCardId: dto.apiCardId ?? '',
    cardmarketProductId: dto.cardmarketProductId && dto.cardmarketProductId > 0 ? dto.cardmarketProductId : null,
  };
}

export function backupCardToCollectionEntity(dto: BackupCollectionItemDto): CollectionItemEntity {
  return {
    cardId: dto.cardId,
    variant: dto.variant,
    condition: dto.condition,
    quantity: Math.max(1, dto.quantity || 1),
    purchasePricePln: Math.max(0, dto.purchasePricePln || 0),
    addedAt: dto.addedAt || Date.now(),
  };
}

export function backupSealedToProductEntity(dto: BackupSealedItemDto): SealedProductEntity {
  return {
    sealedId: dto.sealedId,
    setId: dto.setId,
    setName: dto.setName,
    setCode: dto.setCode,
    name: dto.name,
    imageUrl: dto.imageUrl ?? null,
    manualPricePln: dto.manualPricePln && dto.manualPricePln > 0 ? dto.manualPricePln : null,
    language: dto.language?.trim() || 'en',
    cardmarketProductId: dto.cardmarketProductId && dto.cardmarketProductId > 0 ? dto.cardmarketProductId : null,
    trendEur: dto.trendEur ?? null,
    avg7Eur: dto.avg7Eur ?? null,
    lowEur: dto.lowEur ?? null,
    priceUpdatedAt: Date.now(),
  };
}

export function backupSealedToCollectionEntity(dto: BackupSealedItemDto): SealedCollectionItemEntity {
  return {
    sealedId: dto.sealedId,
    condition: dto.condition || 'NM',
    quantity: Math.max(1, dto.quantity || 1),
    purchasePricePln: Math.max(0, dto.purchasePricePln || 0),
    addedAt: dto.addedAt || Date.now(),
  };
}

export function backupSnapshotToEntity(dto: BackupSnapshotDto): PortfolioSnapshotEntity {
  return {
    dateKey: dto.dateKey,
    totalValuePln: dto.totalValuePln,
    totalValueEur: dto.totalValueEur,
    totalCostPln: dto.totalCostPln,
    eurPlnRate: dto.eurPlnRate,
    totalCardsCount: dto.totalCardsCount,
    recordedAt: dto.recordedAt,
  };
}

export function downloadJsonFile(filename: string, content: string): void {
  const blob = new Blob([content], { type: 'application/json;charset=utf-8' });
  const url = URL.createObjectURL(blob);
  const a = document.createElement('a');
  a.href = url;
  a.download = filename;
  document.body.appendChild(a);
  a.click();
  document.body.removeChild(a);
  setTimeout(() => URL.revokeObjectURL(url), 1000);
}
