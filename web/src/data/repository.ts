// 1:1 port of com.example.data.repository.PokeVaultRepository for IndexedDB + prices.json

import {
  buildCardSearchQueryParts,
  CARD_LANGUAGES,
  CARD_LANGUAGE_META,
  CardCatalogEntity,
  CardCondition,
  CardLanguage,
  CardmarketPriceType,
  CardVariant,
  CardVisualHashEntity,
  ChartPoint,
  CollectionItemEntity,
  effectiveApiCardId,
  effectiveUnitPricePln,
  getCardLanguage,
  GroupedCollectionCard,
  GroupedCollectionSealed,
  isPhysicalSetEntity,
  normalizeLangCode,
  normalizedRarityBucket,
  parseCardVariant,
  parsePriceType,
  PortfolioSnapshotEntity,
  PortfolioSummary,
  rarityDisplayPriority,
  sealedEffectiveUnitPricePln,
  SealedCollectionItemEntity,
  SealedProductEntity,
  SetEntity,
  todayIsoDateKey,
  cardNumberGroupKey,
  sortedPrintVariants,
} from '../domain/models';
import {
  backupCardToCatalogEntity,
  backupCardToCollectionEntity,
  BackupPayloadDto,
  backupSealedToCollectionEntity,
  backupSealedToProductEntity,
  backupSnapshotToEntity,
  deserializeBackup,
  serializeBackup,
} from './backupManager';
import { getDb } from './db';
import { compressImageFileToJpeg, makeMediaUri, putMediaBlob, requestPersistentStorage } from './mediaStore';
import { getEnabledApiLanguages, getOrderedEnabledLanguages, VaultPreferences, VaultPrefsSnapshot } from './preferences';
import { CardmarketPriceClient, entryHasAnyPrice } from './priceClient';
import { RemoteCatalogManager, RemoteEraDto } from './remoteCatalog';
import { DatabaseZipImporter, ModuleImportStats, parseCardNumber } from './zipImporter';

export interface SetCatalogCount {
  setId: string;
  totalCount: number;
}

export interface SetOwnedCount {
  setId: string;
  uniqueOwnedCount: number;
  totalCopies: number;
}

export interface PriceSyncStats {
  checkedCount: number;
  pricedCount: number;
  eurPlnRate: number;
}

export interface VaultStateSnapshot {
  ready: boolean;
  prefs: VaultPrefsSnapshot;
  sets: SetEntity[];
  distinctRarities: string[];
  setCatalogCounts: SetCatalogCount[];
  setOwnedCounts: SetOwnedCount[];
  groupedCollection: GroupedCollectionCard[];
  groupedSealedCollection: GroupedCollectionSealed[];
  portfolioSummary: PortfolioSummary;
  chartPoints: ChartPoint[];
  emptySpotlightCard: CardCatalogEntity | null;
}

export function buildPortfolioSummary(params: {
  items: { item: CollectionItemEntity; card: CardCatalogEntity }[];
  sealedItems: { item: SealedCollectionItemEntity; sealed: SealedProductEntity }[];
  eurPlnRate: number;
  priceType: CardmarketPriceType;
}): PortfolioSummary {
  let totalCopies = 0;
  let totalValuePln = 0;
  let totalCostPln = 0;
  const rarityMap = new Map<string, number>();
  const finishMap = new Map<CardVariant, number>();
  const uniqueIds = new Set<string>();

  for (const row of params.items) {
    const qty = Math.max(1, row.item.quantity || 1);
    const variant = parseCardVariant(row.item.variant);
    totalCopies += qty;
    uniqueIds.add(row.card.cardId);

    const unitPln = effectiveUnitPricePln(row.card, variant, params.eurPlnRate, params.priceType);
    if (unitPln !== null && unitPln > 0) totalValuePln += unitPln * qty;
    if (row.item.purchasePricePln > 0) totalCostPln += row.item.purchasePricePln * qty;

    const bucket = normalizedRarityBucket(row.card);
    rarityMap.set(bucket, (rarityMap.get(bucket) ?? 0) + qty);
    finishMap.set(variant, (finishMap.get(variant) ?? 0) + qty);
  }

  let sealedCopies = 0;
  const uniqueSealedIds = new Set<string>();
  for (const row of params.sealedItems) {
    const qty = Math.max(1, row.item.quantity || 1);
    sealedCopies += qty;
    uniqueSealedIds.add(row.sealed.sealedId);
    const unitPln = sealedEffectiveUnitPricePln(row.sealed, params.eurPlnRate, params.priceType);
    if (unitPln !== null && unitPln > 0) totalValuePln += unitPln * qty;
    if (row.item.purchasePricePln > 0) totalCostPln += row.item.purchasePricePln * qty;
  }

  const totalValueEur = params.eurPlnRate > 0 ? totalValuePln / params.eurPlnRate : 0;

  const rarityBreakdown = [...rarityMap.entries()]
    .map(([rarity, count]) => ({ rarity, count }))
    .sort((a, b) => {
      const p = rarityDisplayPriority(a.rarity) - rarityDisplayPriority(b.rarity);
      return p !== 0 ? p : b.count - a.count;
    });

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
    eurPlnRate: params.eurPlnRate,
    rarityBreakdown,
    finishBreakdown,
  };
}

function isHiddenChineseCard(card: CardCatalogEntity): boolean {
  return !card.cardId.startsWith('custom_') && card.language.toLowerCase().startsWith('zh');
}

function isHiddenChineseSealed(sealed: SealedProductEntity): boolean {
  return !sealed.sealedId.startsWith('custom_sealed_') && sealed.language.toLowerCase().startsWith('zh');
}

function cardGroupToken(c: CardCatalogEntity): string {
  const disp = (c.displayNumber ?? '').trim();
  if (disp && disp !== '—') return disp.toLowerCase();
  const loc = (c.localId ?? '').trim();
  if (loc) return loc.toLowerCase();
  return c.cardId;
}

export class PokeVaultRepository {
  readonly preferences = new VaultPreferences();
  readonly priceClient = new CardmarketPriceClient();
  readonly remoteCatalogManager = new RemoteCatalogManager();
  readonly zipImporter = new DatabaseZipImporter();

  private listeners = new Set<() => void>();
  private emptySpotlightCard: CardCatalogEntity | null = null;
  private spotlightInFlight = false;
  private initialized = false;
  private stateVersion = 0;

  private setsCache: SetEntity[] = [];
  private cardsSummaryCache: {
    rarities: string[];
    catalogCountsAll: SetCatalogCount[];
    catalogCountsMapped: SetCatalogCount[];
  } = { rarities: [], catalogCountsAll: [], catalogCountsMapped: [] };
  private collectionPairsCache: { item: CollectionItemEntity; card: CardCatalogEntity }[] = [];
  private sealedPairsCache: { item: SealedCollectionItemEntity; sealed: SealedProductEntity }[] = [];
  private snapshotsCache: PortfolioSnapshotEntity[] = [];

  private snapshot: VaultStateSnapshot | null = null;

  subscribe(listener: () => void): () => void {
    this.listeners.add(listener);
    return () => {
      this.listeners.delete(listener);
    };
  }

  getVersion(): number {
    return this.stateVersion;
  }

  getSnapshot(): VaultStateSnapshot {
    if (!this.snapshot) {
      const prefs = this.preferences.getCached();
      this.snapshot = this.computeSnapshot(prefs);
    }
    return this.snapshot;
  }

  private emit() {
    this.stateVersion += 1;
    const prefs = this.preferences.getCached();
    this.snapshot = this.computeSnapshot(prefs);
    for (const fn of this.listeners) fn();
  }

  private computeSnapshot(prefs: VaultPrefsSnapshot): VaultStateSnapshot {
    const visibleSets = this.setsCache
      .filter((s) => isPhysicalSetEntity(s) && !s.language.toLowerCase().startsWith('zh'))
      .sort((a, b) => {
        const ra = a.releaseDate?.trim() || '';
        const rb = b.releaseDate?.trim() || '';
        if (Boolean(ra) !== Boolean(rb)) return ra ? -1 : 1;
        if (ra !== rb) return rb.localeCompare(ra);
        return a.name.localeCompare(b.name);
      });

    const filteredCards = this.collectionPairsCache.filter((p) => !isHiddenChineseCard(p.card));
    const filteredSealed = this.sealedPairsCache.filter((p) => !isHiddenChineseSealed(p.sealed));

    // Group cards
    const cardGroupMap = new Map<string, { item: CollectionItemEntity; card: CardCatalogEntity }[]>();
    for (const pair of filteredCards) {
      const arr = cardGroupMap.get(pair.card.cardId);
      if (arr) arr.push(pair);
      else cardGroupMap.set(pair.card.cardId, [pair]);
    }
    const groupedCollection: GroupedCollectionCard[] = [...cardGroupMap.values()]
      .map((group) => {
        const sortedEntries = [...group].sort((a, b) => b.item.addedAt - a.item.addedAt);
        const totalQuantity = sortedEntries.reduce((s, r) => s + Math.max(1, r.item.quantity || 1), 0);
        const latestAddedAt = sortedEntries.reduce((m, r) => Math.max(m, r.item.addedAt || 0), 0);
        return {
          card: sortedEntries[0].card,
          entries: sortedEntries.map((r) => ({ item: r.item })),
          totalQuantity,
          latestAddedAt,
        };
      })
      .sort((a, b) => b.latestAddedAt - a.latestAddedAt);

    // Group sealed
    const sealedGroupMap = new Map<string, { item: SealedCollectionItemEntity; sealed: SealedProductEntity }[]>();
    for (const pair of filteredSealed) {
      const arr = sealedGroupMap.get(pair.sealed.sealedId);
      if (arr) arr.push(pair);
      else sealedGroupMap.set(pair.sealed.sealedId, [pair]);
    }
    const groupedSealedCollection: GroupedCollectionSealed[] = [...sealedGroupMap.values()]
      .map((group) => {
        const entries = group.map((g) => g.item).sort((a, b) => b.addedAt - a.addedAt);
        const totalQuantity = entries.reduce((s, e) => s + Math.max(1, e.quantity || 1), 0);
        const latestAddedAt = entries.reduce((m, e) => Math.max(m, e.addedAt || 0), 0);
        return {
          sealed: group[0].sealed,
          entries,
          totalQuantity,
          latestAddedAt,
        };
      })
      .sort((a, b) => b.latestAddedAt - a.latestAddedAt);

    // Set owned counts
    const ownedSetsMap = new Map<string, { keys: Set<string>; totalCopies: number }>();
    for (const pair of filteredCards) {
      if (prefs.hideUnmappedSealed && !(pair.card.cardmarketProductId && pair.card.cardmarketProductId > 0)) {
        continue;
      }
      let bucket = ownedSetsMap.get(pair.card.setId);
      if (!bucket) {
        bucket = { keys: new Set(), totalCopies: 0 };
        ownedSetsMap.set(pair.card.setId, bucket);
      }
      bucket.keys.add(cardGroupToken(pair.card));
      bucket.totalCopies += Math.max(1, pair.item.quantity || 1);
    }
    const setOwnedCounts: SetOwnedCount[] = [...ownedSetsMap.entries()].map(([setId, v]) => ({
      setId,
      uniqueOwnedCount: v.keys.size,
      totalCopies: v.totalCopies,
    }));

    const priceType = parsePriceType(prefs.priceMetricMode);
    const portfolioSummary = buildPortfolioSummary({
      items: filteredCards,
      sealedItems: filteredSealed,
      eurPlnRate: prefs.eurPlnRate,
      priceType,
    });

    const chartPoints: ChartPoint[] = this.snapshotsCache
      .sort((a, b) => a.dateKey.localeCompare(b.dateKey))
      .map((s) => ({
        dateKey: s.dateKey,
        displayDate: s.dateKey,
        totalCardsCount: s.totalCardsCount,
        totalValuePln: s.totalValuePln,
        totalValueEur: s.totalValueEur,
        totalCostPln: s.totalCostPln,
      }));

    return {
      ready: this.initialized,
      prefs,
      sets: visibleSets,
      distinctRarities: this.cardsSummaryCache.rarities,
      setCatalogCounts: prefs.hideUnmappedSealed
        ? this.cardsSummaryCache.catalogCountsMapped
        : this.cardsSummaryCache.catalogCountsAll,
      setOwnedCounts,
      groupedCollection,
      groupedSealedCollection,
      portfolioSummary,
      chartPoints,
      emptySpotlightCard: this.emptySpotlightCard,
    };
  }

  async init(): Promise<void> {
    if (this.initialized) return;
    this.preferences.subscribe(() => this.emit());
    await this.preferences.load();
    await this.reloadAllCaches();
    this.initialized = true;
    await this.ensureTodaySnapshotIfHasCards();
    await this.ensureEmptySpotlightCardPicked();
    this.emit();

    // Background price sync check (non-blocking)
    void this.checkAndSyncCardmarketPricesIfDue();

    // Re-check prices when returning to tab
    document.addEventListener('visibilitychange', () => {
      if (document.visibilityState === 'visible') {
        void this.checkAndSyncCardmarketPricesIfDue();
      }
    });
  }

  private async reloadSetsAndCatalogSummary() {
    const db = await getDb();
    this.setsCache = await db.getAll('sets');

    const raritySet = new Set<string>();
    const allCounts = new Map<string, Set<string>>();
    const mappedCounts = new Map<string, Set<string>>();

    const tx = db.transaction('cards', 'readonly');
    let cursor = await tx.store.openCursor();
    while (cursor) {
      const c = cursor.value;
      if (c.rarity) raritySet.add(c.rarity);
      const token = cardGroupToken(c);
      let sAll = allCounts.get(c.setId);
      if (!sAll) {
        sAll = new Set();
        allCounts.set(c.setId, sAll);
      }
      sAll.add(token);
      if (c.cardmarketProductId && c.cardmarketProductId > 0) {
        let sMap = mappedCounts.get(c.setId);
        if (!sMap) {
          sMap = new Set();
          mappedCounts.set(c.setId, sMap);
        }
        sMap.add(token);
      }
      cursor = await cursor.continue();
    }
    await tx.done;

    this.cardsSummaryCache = {
      rarities: [...raritySet],
      catalogCountsAll: [...allCounts.entries()].map(([setId, s]) => ({ setId, totalCount: s.size })),
      catalogCountsMapped: [...mappedCounts.entries()].map(([setId, s]) => ({ setId, totalCount: s.size })),
    };
  }

  private async reloadCollectionAndSnapshots() {
    const db = await getDb();
    const [colItems, sealedColItems, snaps] = await Promise.all([
      db.getAll('collection'),
      db.getAll('sealedCollection'),
      db.getAll('snapshots'),
    ]);

    const cardPairs: { item: CollectionItemEntity; card: CardCatalogEntity }[] = [];
    if (colItems.length > 0) {
      const tx = db.transaction('cards', 'readonly');
      const cardCache = new Map<string, CardCatalogEntity | undefined>();
      for (const item of colItems) {
        let card = cardCache.get(item.cardId);
        if (!cardCache.has(item.cardId)) {
          card = await tx.store.get(item.cardId);
          cardCache.set(item.cardId, card);
        }
        if (card) cardPairs.push({ item, card });
      }
      await tx.done;
    }

    const sealedPairs: { item: SealedCollectionItemEntity; sealed: SealedProductEntity }[] = [];
    if (sealedColItems.length > 0) {
      const tx = db.transaction('sealedProducts', 'readonly');
      const sealedCache = new Map<string, SealedProductEntity | undefined>();
      for (const item of sealedColItems) {
        let sp = sealedCache.get(item.sealedId);
        if (!sealedCache.has(item.sealedId)) {
          sp = await tx.store.get(item.sealedId);
          sealedCache.set(item.sealedId, sp);
        }
        if (sp) sealedPairs.push({ item, sealed: sp });
      }
      await tx.done;
    }

    this.collectionPairsCache = cardPairs;
    this.sealedPairsCache = sealedPairs;
    this.snapshotsCache = snaps;
  }

  private async reloadAllCaches() {
    await Promise.all([this.reloadSetsAndCatalogSummary(), this.reloadCollectionAndSnapshots()]);
  }

  async ensureEmptySpotlightCardPicked(): Promise<void> {
    if (this.emptySpotlightCard) return;
    if (this.collectionPairsCache.length > 0) return;
    if (this.spotlightInFlight) return;
    this.spotlightInFlight = true;
    try {
      const prefs = await this.preferences.load();
      if (!prefs.databaseImported && prefs.installedModules.length === 0) {
        this.emptySpotlightCard = null;
        return;
      }
      const db = await getDb();
      const enabledLangs = getOrderedEnabledLanguages(prefs);
      let pool: CardCatalogEntity[] = [];

      for (const lang of enabledLangs) {
        const apiLangs = CARD_LANGUAGE_META[lang].apiLanguages;
        const candidateSets = this.setsCache.filter(
          (s) =>
            apiLangs.includes(s.language.toLowerCase()) &&
            isPhysicalSetEntity(s) &&
            !s.language.toLowerCase().startsWith('zh')
        );
        if (candidateSets.length > 0) {
          const picked = candidateSets[Math.floor(Math.random() * candidateSets.length)];
          const cards = (await db.getAllFromIndex('cards', 'by_setId', picked.setId)).filter(
            (c) => !c.language.toLowerCase().startsWith('zh')
          );
          if (cards.length > 0) {
            pool = cards;
            break;
          }
        }
      }
      if (pool.length === 0) {
        const anySet = this.setsCache.find(
          (s) => isPhysicalSetEntity(s) && !s.language.toLowerCase().startsWith('zh')
        );
        if (anySet) {
          pool = (await db.getAllFromIndex('cards', 'by_setId', anySet.setId)).filter(
            (c) => !c.language.toLowerCase().startsWith('zh')
          );
        }
      }
      if (pool.length > 0) {
        const withImg = pool.filter((c) => Boolean(c.imageUrl?.trim()));
        const src = withImg.length > 0 ? withImg : pool;
        this.emptySpotlightCard = src[Math.floor(Math.random() * src.length)];
        this.emit();
      }
    } finally {
      this.spotlightInFlight = false;
    }
  }

  async getCardsInSet(setId: string): Promise<CardCatalogEntity[]> {
    const db = await getDb();
    return db.getAllFromIndex('cards', 'by_setId', setId);
  }

  async getSealedInSet(setId: string): Promise<SealedProductEntity[]> {
    const db = await getDb();
    const list = await db.getAllFromIndex('sealedProducts', 'by_setId', setId);
    return list.sort((a, b) => a.name.localeCompare(b.name));
  }

  async getSiblingPrintVariants(card: CardCatalogEntity): Promise<CardCatalogEntity[]> {
    const targetKey = cardNumberGroupKey(card);
    const inSet = await this.getCardsInSet(card.setId);
    const siblings = sortedPrintVariants(inSet.filter((c) => cardNumberGroupKey(c) === targetKey));
    return siblings.length > 0 ? siblings : [card];
  }

  async searchLocalCatalog(query: string, language: CardLanguage | null): Promise<CardCatalogEntity[]> {
    const parts = buildCardSearchQueryParts(query);
    if (!parts.query) return [];
    const qLower = parts.query.toLowerCase();
    const altLower = parts.altQuery.toLowerCase();
    const localOnlyLower = parts.localOnly.toLowerCase();
    const altLocalLower = parts.altLocalOnly.toLowerCase();

    const allowedLangs = new Set(
      (language ? CARD_LANGUAGE_META[language].apiLanguages : CARD_LANGUAGES.flatMap((l) => CARD_LANGUAGE_META[l].apiLanguages))
    );
    const validSetIds = new Set(this.setsCache.map((s) => s.setId));

    const db = await getDb();
    const results: CardCatalogEntity[] = [];
    const tx = db.transaction('cards', 'readonly');
    let cursor = await tx.store.openCursor();
    while (cursor) {
      const c = cursor.value;
      if (
        allowedLangs.has(c.language.toLowerCase()) &&
        !c.language.toLowerCase().startsWith('zh') &&
        validSetIds.has(c.setId)
      ) {
        const nameL = c.name.toLowerCase();
        const dispL = c.displayNumber.toLowerCase();
        const locL = c.localId.toLowerCase();
        const apiL = c.apiCardId.toLowerCase();
        const matches =
          nameL.includes(qLower) ||
          dispL.includes(qLower) ||
          locL.includes(qLower) ||
          apiL.includes(qLower) ||
          (altLower && (dispL.includes(altLower) || locL === altLower)) ||
          (localOnlyLower &&
            c.setCardCount === 0 &&
            (locL === localOnlyLower || (altLocalLower && locL === altLocalLower)));
        if (matches) results.push(c);
      }
      cursor = await cursor.continue();
    }
    await tx.done;

    const rank = (c: CardCatalogEntity): number => {
      const dispL = c.displayNumber.toLowerCase();
      const locL = c.localId.toLowerCase();
      const nameL = c.name.toLowerCase();
      if (dispL === qLower || (altLower && dispL === altLower)) return 0;
      if (locL === qLower || (altLower && locL === altLower) || nameL === qLower) return 1;
      if (nameL.startsWith(qLower)) return 2;
      return 3;
    };

    results.sort((a, b) => {
      const ra = rank(a);
      const rb = rank(b);
      if (ra !== rb) return ra - rb;
      if (a.setName !== b.setName) return a.setName.localeCompare(b.setName);
      if (a.localId.length !== b.localId.length) return a.localId.length - b.localId.length;
      return a.localId.localeCompare(b.localId);
    });

    return results.slice(0, 600);
  }

  async searchLocalSealed(query: string, language: CardLanguage | null): Promise<SealedProductEntity[]> {
    const qLower = query.trim().toLowerCase();
    if (!qLower) return [];
    const allowedLangs = new Set(
      (language ? CARD_LANGUAGE_META[language].apiLanguages : CARD_LANGUAGES.flatMap((l) => CARD_LANGUAGE_META[l].apiLanguages))
    );
    const validSetIds = new Set(this.setsCache.map((s) => s.setId));

    const db = await getDb();
    const all = await db.getAll('sealedProducts');
    const results = all.filter((sp) => {
      if (
        !allowedLangs.has(sp.language.toLowerCase()) ||
        sp.language.toLowerCase().startsWith('zh') ||
        !validSetIds.has(sp.setId)
      ) {
        return false;
      }
      return (
        sp.name.toLowerCase().includes(qLower) ||
        sp.setName.toLowerCase().includes(qLower) ||
        sp.setCode.toLowerCase().includes(qLower) ||
        sp.sealedId.toLowerCase().includes(qLower)
      );
    });

    const rank = (sp: SealedProductEntity): number => {
      const n = sp.name.toLowerCase();
      if (n === qLower) return 0;
      if (n.startsWith(qLower) || sp.setCode.toLowerCase() === qLower) return 1;
      return 2;
    };

    results.sort((a, b) => {
      const ra = rank(a);
      const rb = rank(b);
      if (ra !== rb) return ra - rb;
      if (a.setName !== b.setName) return a.setName.localeCompare(b.setName);
      return a.name.localeCompare(b.name);
    });

    return results.slice(0, 200);
  }

  // --- Module Import / Delete ---
  async importModuleBytes(
    zipBytes: Uint8Array,
    options?: {
      expectedModuleId?: string;
      sha256?: string;
      onProgress?: (fraction: number, label: string) => void;
    }
  ): Promise<ModuleImportStats> {
    await requestPersistentStorage();
    const prefs = await this.preferences.load();
    const prevMap = new Map<string, string[]>();
    for (const m of prefs.installedModules) {
      prevMap.set(m.moduleId, m.setIds);
    }

    const stats = await this.zipImporter.importModuleBytes(zipBytes, prevMap, {
      expectedModuleId: options?.expectedModuleId,
      onProgress: options?.onProgress,
    });

    await this.preferences.upsertInstalledModule({
      moduleId: stats.moduleId,
      eraLabel: stats.eraLabel,
      builtAt: stats.builtAt,
      schemaVersion: stats.schemaVersion,
      setsCount: stats.setsCount,
      cardsCount: stats.cardsCount,
      sealedCount: stats.sealedCount,
      setIds: stats.setIds,
      importedAtMillis: stats.importedAtMillis,
      sha256: options?.sha256 ?? '',
    });

    await this.reloadAllCaches();
    this.emptySpotlightCard = null;
    await this.ensureEmptySpotlightCardPicked();
    await this.healOwnedCardsMetadataFromCatalog();
    await this.ensureTodaySnapshotIfHasCards();
    this.emit();

    // Apply prices immediately from cached/live prices.json to newly imported cards
    void this.syncCollectionPricesAndRecordSnapshot(false, true);
    return stats;
  }

  async deleteModule(moduleId: string): Promise<void> {
    const prefs = await this.preferences.load();
    const mod = prefs.installedModules.find((m) => m.moduleId.toLowerCase() === moduleId.toLowerCase());
    if (!mod) return;
    await this.zipImporter.deleteModuleData(mod.moduleId, mod.setIds);
    await this.preferences.removeInstalledModule(mod.moduleId);
    await this.reloadAllCaches();
    this.emptySpotlightCard = null;
    await this.ensureEmptySpotlightCardPicked();
    this.emit();
  }

  async installRemoteEra(
    era: RemoteEraDto,
    onProgress: (fraction: number, statusText: string) => void
  ): Promise<{ installedCount: number; totalPending: number }> {
    const prefs = await this.preferences.load();
    const installedById = new Map(prefs.installedModules.map((m) => [m.moduleId.toUpperCase(), m]));
    const pendingParts = era.parts.filter((part) => {
      const local = installedById.get(part.id.toUpperCase());
      if (!local) return true;
      return (
        Boolean(local.sha256) &&
        Boolean(part.sha256) &&
        local.sha256.toLowerCase() !== part.sha256.toLowerCase()
      );
    });
    if (pendingParts.length === 0) return { installedCount: 0, totalPending: 0 };

    const totalBytes = Math.max(
      1,
      pendingParts.reduce((s, p) => s + (p.sizeBytes || 0), 0)
    );
    let completedBytes = 0;
    let installedCount = 0;

    for (let i = 0; i < pendingParts.length; i++) {
      const part = pendingParts[i];
      const partLabel = pendingParts.length > 1 ? ` (${i + 1}/${pendingParts.length})` : '';
      onProgress(completedBytes / totalBytes, `Pobieranie${partLabel}…`);

      const bytes = await this.remoteCatalogManager.downloadPartBytes(part, (dl) => {
        const partFrac = Math.min(0.98, (completedBytes + dl) / totalBytes);
        const pct = Math.floor(partFrac * 100);
        onProgress(partFrac * 0.72, `Pobieranie${partLabel}… ${pct}%`);
      });

      const baseImportFrac = (completedBytes + (part.sizeBytes || 0) * 0.72) / totalBytes;
      const partSpan = ((part.sizeBytes || 0) * 0.28) / totalBytes;

      await this.importModuleBytes(bytes, {
        expectedModuleId: part.id,
        sha256: part.sha256,
        onProgress: (frac, label) => {
          onProgress(
            Math.min(0.99, baseImportFrac + frac * Math.max(0.05, partSpan)),
            `${label.replace('…', '')}${partLabel}…`
          );
        },
      });

      completedBytes += part.sizeBytes || 0;
      installedCount += 1;
    }

    return { installedCount, totalPending: pendingParts.length };
  }

  // --- Prices ---
  async syncCollectionPricesAndRecordSnapshot(forceAll = true, ignoreLastTag = false): Promise<PriceSyncStats> {
    const db = await getDb();
    const prefs = await this.preferences.load();

    const cardProductIds = new Set<number>();
    const sealedProductIds = new Set<number>();

    const txRead = db.transaction(['cards', 'sealedProducts'], 'readonly');
    let cc = await txRead.objectStore('cards').openCursor();
    while (cc) {
      const pid = cc.value.cardmarketProductId;
      if (pid && pid > 0) cardProductIds.add(pid);
      cc = await cc.continue();
    }
    let sc = await txRead.objectStore('sealedProducts').openCursor();
    while (sc) {
      const pid = sc.value.cardmarketProductId;
      if (pid && pid > 0) sealedProductIds.add(pid);
      sc = await sc.continue();
    }
    await txRead.done;

    const allProductIds = new Set<number>([...cardProductIds, ...sealedProductIds]);
    const now = Date.now();
    const todayKey = todayIsoDateKey();

    const guide = await this.priceClient.fetchPriceGuide({
      targetProductIds: allProductIds,
      lastKnownTag: forceAll ? null : prefs.lastPriceGuideTag,
      forceDownload: forceAll,
      ignoreLastTag,
    });

    if (!guide) {
      throw new Error('Nie udało się pobrać pliku cen z cradmarket-prices.');
    }

    const liveRate =
      guide.eurPlnRate && guide.eurPlnRate >= 2.5 && guide.eurPlnRate <= 8.0
        ? guide.eurPlnRate
        : prefs.eurPlnRate >= 2.5 && prefs.eurPlnRate <= 8.0
        ? prefs.eurPlnRate
        : 4.3;

    let pricedCount = 0;

    if (!guide.notModified && guide.pricesByProductId.size > 0) {
      const tx = db.transaction(['cards', 'sealedProducts'], 'readwrite');
      const cardsStore = tx.objectStore('cards');
      const cardsByPid = cardsStore.index('by_cardmarketProductId');
      const sealedStore = tx.objectStore('sealedProducts');
      const sealedByPid = sealedStore.index('by_cardmarketProductId');

      for (const [productId, entry] of guide.pricesByProductId.entries()) {
        if (!entryHasAnyPrice(entry)) continue;
        let matched = false;
        if (cardProductIds.has(productId)) {
          const cards = await cardsByPid.getAll(productId);
          for (const c of cards) {
            cardsStore.put({
              ...c,
              trendEur: entry.trendEur,
              trendHoloEur: entry.trendHoloEur,
              avg7Eur: entry.avg7Eur,
              lowEur: entry.lowEur,
              lowHoloEur: entry.lowHoloEur,
              cardmarketUpdated: guide.createdAt,
              priceUpdatedAt: now,
            });
          }
          if (cards.length > 0) matched = true;
        }
        if (sealedProductIds.has(productId)) {
          const sealedList = await sealedByPid.getAll(productId);
          for (const sp of sealedList) {
            sealedStore.put({
              ...sp,
              trendEur: entry.trendEur,
              avg7Eur: entry.avg7Eur,
              lowEur: entry.lowEur,
              priceUpdatedAt: now,
            });
          }
          if (sealedList.length > 0) matched = true;
        }
        if (matched) pricedCount += 1;
      }
      await tx.done;
    }

    await this.preferences.updatePriceSyncMeta({
      eurPlnRate: liveRate,
      syncedAtMillis: now,
      snapshotDateKey: todayKey,
      priceGuideTag: guide.remoteVersionTag,
      eurPlnDate: guide.eurPlnDate,
    });

    await this.reloadCollectionAndSnapshots();
    await this.recordTodaySnapshot(liveRate);
    this.emit();

    return {
      checkedCount: allProductIds.size,
      pricedCount,
      eurPlnRate: liveRate,
    };
  }

  async checkAndSyncCardmarketPricesIfDue(): Promise<void> {
    try {
      const prefs = await this.preferences.load();
      if (!prefs.databaseImported && prefs.installedModules.length === 0 && this.collectionPairsCache.length === 0) {
        return;
      }
      await this.healOwnedCardsMetadataFromCatalog();

      const now = new Date();
      const hour = now.getHours();
      const isEvening = hour >= 18 || hour < 6;
      const winDate = new Date(now.getFullYear(), now.getMonth(), now.getDate() - (hour < 6 ? 1 : 0));
      const windowStart = new Date(
        winDate.getFullYear(),
        winDate.getMonth(),
        winDate.getDate(),
        isEvening ? 18 : 6,
        0,
        0,
        0
      ).getTime();

      if (prefs.lastPriceSyncAtMillis >= windowStart) return;
      await this.syncCollectionPricesAndRecordSnapshot(false);
    } catch {
      // Silent background failure
    }
  }

  async refreshPriceForCard(card: CardCatalogEntity, force = false): Promise<CardCatalogEntity> {
    const pid = card.cardmarketProductId;
    if (!pid || pid <= 0) return card;
    const now = Date.now();
    const staleWindowMs = 12 * 60 * 60 * 1000;
    if (!force && card.priceUpdatedAt > 0 && now - card.priceUpdatedAt < staleWindowMs) {
      return card;
    }

    const result = await this.priceClient.fetchPriceGuide({
      targetProductIds: new Set([pid]),
      lastKnownTag: null,
      forceDownload: force,
    });
    if (!result) return card;

    const resolved = result.pricesByProductId.get(pid);
    const db = await getDb();

    if (resolved && entryHasAnyPrice(resolved)) {
      const tx = db.transaction('cards', 'readwrite');
      const cards = await tx.store.index('by_cardmarketProductId').getAll(pid);
      for (const c of cards) {
        tx.store.put({
          ...c,
          trendEur: resolved.trendEur,
          trendHoloEur: resolved.trendHoloEur,
          avg7Eur: resolved.avg7Eur,
          lowEur: resolved.lowEur,
          lowHoloEur: resolved.lowHoloEur,
          cardmarketUpdated: result.createdAt,
          priceUpdatedAt: now,
        });
      }
      await tx.done;

      if (result.eurPlnRate) {
        await this.preferences.updatePriceSyncMeta({
          eurPlnRate: result.eurPlnRate,
          syncedAtMillis: 0,
          eurPlnDate: result.eurPlnDate,
        });
      }

      const fresh = await db.get('cards', card.cardId);
      await this.reloadCollectionAndSnapshots();
      if (this.collectionPairsCache.some((p) => p.card.cardId === card.cardId)) {
        await this.recordTodaySnapshot();
      }
      this.emit();
      return fresh ?? { ...card, ...resolved, cardmarketUpdated: result.createdAt, priceUpdatedAt: now };
    }
    return card;
  }

  async refreshPriceForSealed(sealed: SealedProductEntity, force = false): Promise<SealedProductEntity> {
    const pid = sealed.cardmarketProductId;
    if (!pid || pid <= 0) return sealed;
    const now = Date.now();
    const staleWindowMs = 12 * 60 * 60 * 1000;
    if (!force && sealed.priceUpdatedAt > 0 && now - sealed.priceUpdatedAt < staleWindowMs) {
      return sealed;
    }

    const result = await this.priceClient.fetchPriceGuide({
      targetProductIds: new Set([pid]),
      lastKnownTag: null,
      forceDownload: force,
    });
    if (!result) return sealed;

    const resolved = result.pricesByProductId.get(pid);
    const db = await getDb();
    if (resolved && entryHasAnyPrice(resolved)) {
      const tx = db.transaction('sealedProducts', 'readwrite');
      const items = await tx.store.index('by_cardmarketProductId').getAll(pid);
      for (const sp of items) {
        tx.store.put({
          ...sp,
          trendEur: resolved.trendEur,
          avg7Eur: resolved.avg7Eur,
          lowEur: resolved.lowEur,
          priceUpdatedAt: now,
        });
      }
      await tx.done;
      const fresh = await db.get('sealedProducts', sealed.sealedId);
      await this.reloadCollectionAndSnapshots();
      if (this.sealedPairsCache.some((p) => p.sealed.sealedId === sealed.sealedId)) {
        await this.recordTodaySnapshot();
      }
      this.emit();
      return fresh ?? { ...sealed, trendEur: resolved.trendEur, avg7Eur: resolved.avg7Eur, lowEur: resolved.lowEur, priceUpdatedAt: now };
    }
    return sealed;
  }

  async setManualCardPricePln(cardId: string, manualPricePln: number | null): Promise<void> {
    const db = await getDb();
    const card = await db.get('cards', cardId);
    if (!card) return;
    const sanitized = manualPricePln && manualPricePln > 0 ? manualPricePln : null;
    await db.put('cards', { ...card, manualPricePln: sanitized });
    await this.reloadCollectionAndSnapshots();
    await this.recordTodaySnapshot();
    this.emit();
  }

  async setManualSealedPricePln(sealedId: string, manualPricePln: number | null): Promise<void> {
    const db = await getDb();
    const sp = await db.get('sealedProducts', sealedId);
    if (!sp) return;
    const sanitized = manualPricePln && manualPricePln > 0 ? manualPricePln : null;
    await db.put('sealedProducts', { ...sp, manualPricePln: sanitized });
    await this.reloadCollectionAndSnapshots();
    await this.recordTodaySnapshot();
    this.emit();
  }

  // --- Collection CRUD ---
  async addCardToCollection(params: {
    card: CardCatalogEntity;
    variant: CardVariant;
    condition: CardCondition;
    quantity: number;
    purchasePricePln?: number;
  }): Promise<number> {
    const db = await getDb();
    await db.put('cards', params.card);
    const id = await db.add('collection', {
      cardId: params.card.cardId,
      variant: params.variant,
      condition: params.condition,
      quantity: Math.max(1, params.quantity || 1),
      purchasePricePln: Math.max(0, params.purchasePricePln ?? 0),
      addedAt: Date.now(),
    });
    this.emptySpotlightCard = null;
    await this.reloadCollectionAndSnapshots();
    await this.recordTodaySnapshot();
    this.emit();
    return Number(id);
  }

  async updateCollectionEntry(params: {
    entryId: number;
    variant: CardVariant;
    condition: CardCondition;
    quantity: number;
    purchasePricePln?: number;
  }): Promise<void> {
    const db = await getDb();
    const existing = await db.get('collection', params.entryId);
    if (!existing) return;
    await db.put('collection', {
      ...existing,
      variant: params.variant,
      condition: params.condition,
      quantity: Math.max(1, params.quantity || 1),
      purchasePricePln: Math.max(0, params.purchasePricePln ?? existing.purchasePricePln),
    });
    await this.reloadCollectionAndSnapshots();
    await this.recordTodaySnapshot();
    this.emit();
  }

  async deleteCollectionEntry(entryId: number): Promise<void> {
    const db = await getDb();
    await db.delete('collection', entryId);
    await this.reloadCollectionAndSnapshots();
    await this.recordTodaySnapshot();
    if (this.collectionPairsCache.length === 0) {
      this.emptySpotlightCard = null;
      await this.ensureEmptySpotlightCardPicked();
    }
    this.emit();
  }

  async addSealedToCollection(params: {
    sealed: SealedProductEntity;
    condition: CardCondition;
    quantity: number;
    purchasePricePln?: number;
  }): Promise<number> {
    const db = await getDb();
    await db.put('sealedProducts', params.sealed);
    const id = await db.add('sealedCollection', {
      sealedId: params.sealed.sealedId,
      condition: params.condition,
      quantity: Math.max(1, params.quantity || 1),
      purchasePricePln: Math.max(0, params.purchasePricePln ?? 0),
      addedAt: Date.now(),
    });
    await this.reloadCollectionAndSnapshots();
    await this.recordTodaySnapshot();
    this.emit();
    return Number(id);
  }

  async updateSealedCollectionEntry(params: {
    entryId: number;
    condition: CardCondition;
    quantity: number;
    purchasePricePln?: number;
  }): Promise<void> {
    const db = await getDb();
    const existing = await db.get('sealedCollection', params.entryId);
    if (!existing) return;
    await db.put('sealedCollection', {
      ...existing,
      condition: params.condition,
      quantity: Math.max(1, params.quantity || 1),
      purchasePricePln: Math.max(0, params.purchasePricePln ?? existing.purchasePricePln),
    });
    await this.reloadCollectionAndSnapshots();
    await this.recordTodaySnapshot();
    this.emit();
  }

  async deleteSealedCollectionEntry(entryId: number): Promise<void> {
    const db = await getDb();
    await db.delete('sealedCollection', entryId);
    await this.reloadCollectionAndSnapshots();
    await this.recordTodaySnapshot();
    this.emit();
  }

  // --- Custom Items ---
  async addCustomCardToCollection(params: {
    name: string;
    setName: string;
    number: string;
    imageFile: File | null;
    cardmarketId: number | null;
    manualPricePln: number | null;
    purchasePricePln: number | null;
    language: string;
    variant: CardVariant;
    rarity: string;
  }): Promise<CardCatalogEntity> {
    const cleanName = params.name.trim();
    if (!cleanName) throw new Error('Podaj nazwę karty.');
    const cleanSetName = params.setName.trim() || 'Custom';
    const cleanLang = normalizeLangCode(params.language);
    const cleanRarity = params.rarity.trim() || 'Custom';
    const cardId = `custom_${Date.now()}_${Math.random().toString(36).slice(2, 8)}`;

    let imageUrl: string | null = null;
    if (params.imageFile) {
      const blob = await compressImageFileToJpeg(params.imageFile);
      const key = `custom:${cardId}`;
      await putMediaBlob(key, blob);
      imageUrl = makeMediaUri(key);
    }

    const numParts = parseCardNumber(params.number.trim(), 0);
    const entity: CardCatalogEntity = {
      cardId,
      setId: 'CUSTOM',
      setName: cleanSetName,
      localId: numParts.localId,
      setCardCount: numParts.setCardCount,
      displayNumber: numParts.displayNumber,
      name: cleanName,
      rarity: cleanRarity,
      category: 'Pokemon',
      imageUrl,
      hasNormal: true,
      hasHolo: true,
      hasReverse: true,
      hasFirstEdition: false,
      trendEur: null,
      trendHoloEur: null,
      avg7Eur: null,
      lowEur: null,
      lowHoloEur: null,
      cardmarketUpdated: null,
      priceUpdatedAt: 0,
      manualPricePln: params.manualPricePln && params.manualPricePln > 0 ? params.manualPricePln : null,
      language: cleanLang,
      apiCardId: cardId,
      cardmarketProductId: params.cardmarketId && params.cardmarketId > 0 ? params.cardmarketId : null,
    };

    await this.addCardToCollection({
      card: entity,
      variant: params.variant,
      condition: 'NM',
      quantity: 1,
      purchasePricePln: params.purchasePricePln ?? 0,
    });

    if (entity.cardmarketProductId) {
      return this.refreshPriceForCard(entity, true).catch(() => entity);
    }
    return entity;
  }

  async updateCustomCard(params: {
    existingCard: CardCatalogEntity;
    name: string;
    setName: string;
    number: string;
    imageFile: File | null;
    cardmarketId: number | null;
    manualPricePln: number | null;
    language: string;
    rarity: string;
  }): Promise<CardCatalogEntity> {
    const cleanName = params.name.trim();
    if (!cleanName) throw new Error('Podaj nazwę karty.');
    let imageUrl = params.existingCard.imageUrl;
    if (params.imageFile) {
      const blob = await compressImageFileToJpeg(params.imageFile);
      const key = `custom:${params.existingCard.cardId}`;
      await putMediaBlob(key, blob);
      imageUrl = makeMediaUri(key);
    }
    const numParts = parseCardNumber(params.number.trim(), 0);
    const updated: CardCatalogEntity = {
      ...params.existingCard,
      name: cleanName,
      setName: params.setName.trim() || 'Custom',
      localId: numParts.localId,
      setCardCount: numParts.setCardCount,
      displayNumber: numParts.displayNumber,
      rarity: params.rarity.trim() || 'Custom',
      imageUrl,
      language: normalizeLangCode(params.language),
      cardmarketProductId: params.cardmarketId && params.cardmarketId > 0 ? params.cardmarketId : null,
      manualPricePln: params.manualPricePln && params.manualPricePln > 0 ? params.manualPricePln : null,
    };
    const db = await getDb();
    await db.put('cards', updated);
    await this.reloadCollectionAndSnapshots();
    if (updated.cardmarketProductId && updated.cardmarketProductId !== params.existingCard.cardmarketProductId) {
      await this.refreshPriceForCard(updated, true).catch(() => undefined);
    }
    await this.recordTodaySnapshot();
    this.emit();
    return updated;
  }

  async addCustomProductToCollection(params: {
    name: string;
    setName: string;
    imageFile: File | null;
    cardmarketId: number | null;
    manualPricePln: number | null;
    purchasePricePln: number | null;
    language: string;
  }): Promise<SealedProductEntity> {
    const cleanName = params.name.trim();
    if (!cleanName) throw new Error('Podaj nazwę produktu.');
    const sealedId = `custom_sealed_${Date.now()}_${Math.random().toString(36).slice(2, 8)}`;
    let imageUrl: string | null = null;
    if (params.imageFile) {
      const blob = await compressImageFileToJpeg(params.imageFile);
      const key = `custom:${sealedId}`;
      await putMediaBlob(key, blob);
      imageUrl = makeMediaUri(key);
    }
    const entity: SealedProductEntity = {
      sealedId,
      setId: 'CUSTOM',
      setName: params.setName.trim() || 'Custom',
      setCode: 'CUSTOM',
      name: cleanName,
      imageUrl,
      manualPricePln: params.manualPricePln && params.manualPricePln > 0 ? params.manualPricePln : null,
      language: normalizeLangCode(params.language),
      cardmarketProductId: params.cardmarketId && params.cardmarketId > 0 ? params.cardmarketId : null,
      trendEur: null,
      avg7Eur: null,
      lowEur: null,
      priceUpdatedAt: 0,
    };
    await this.addSealedToCollection({
      sealed: entity,
      condition: 'NM',
      quantity: 1,
      purchasePricePln: params.purchasePricePln ?? 0,
    });
    if (entity.cardmarketProductId) {
      return this.refreshPriceForSealed(entity, true).catch(() => entity);
    }
    return entity;
  }

  async updateCustomProduct(params: {
    existingSealed: SealedProductEntity;
    name: string;
    setName: string;
    imageFile: File | null;
    cardmarketId: number | null;
    manualPricePln: number | null;
    language: string;
  }): Promise<SealedProductEntity> {
    const cleanName = params.name.trim();
    if (!cleanName) throw new Error('Podaj nazwę produktu.');
    let imageUrl = params.existingSealed.imageUrl;
    if (params.imageFile) {
      const blob = await compressImageFileToJpeg(params.imageFile);
      const key = `custom:${params.existingSealed.sealedId}`;
      await putMediaBlob(key, blob);
      imageUrl = makeMediaUri(key);
    }
    const updated: SealedProductEntity = {
      ...params.existingSealed,
      name: cleanName,
      setName: params.setName.trim() || 'Custom',
      imageUrl,
      language: normalizeLangCode(params.language),
      cardmarketProductId: params.cardmarketId && params.cardmarketId > 0 ? params.cardmarketId : null,
      manualPricePln: params.manualPricePln && params.manualPricePln > 0 ? params.manualPricePln : null,
    };
    const db = await getDb();
    await db.put('sealedProducts', updated);
    await this.reloadCollectionAndSnapshots();
    if (
      updated.cardmarketProductId &&
      updated.cardmarketProductId !== params.existingSealed.cardmarketProductId
    ) {
      await this.refreshPriceForSealed(updated, true).catch(() => undefined);
    }
    await this.recordTodaySnapshot();
    this.emit();
    return updated;
  }

  async clearCollection(): Promise<void> {
    const db = await getDb();
    const tx = db.transaction(['collection', 'sealedCollection', 'snapshots'], 'readwrite');
    await tx.objectStore('collection').clear();
    await tx.objectStore('sealedCollection').clear();
    await tx.objectStore('snapshots').clear();
    await tx.done;
    await this.reloadCollectionAndSnapshots();
    this.emptySpotlightCard = null;
    await this.ensureEmptySpotlightCardPicked();
    this.emit();
  }

  // --- Backup JSON v4 ---
  async exportBackupJson(): Promise<{ json: string; count: number }> {
    const prefs = await this.preferences.load();
    const items = this.collectionPairsCache.filter((p) => !isHiddenChineseCard(p.card));
    const sealedItems = this.sealedPairsCache.filter((p) => !isHiddenChineseSealed(p.sealed));

    const payload: BackupPayloadDto = {
      schemaVersion: 4,
      app: 'PokeVault',
      exportedAt: Date.now(),
      eurPlnRate: prefs.eurPlnRate,
      items: items.map(({ card, item }) => ({
        cardId: card.cardId,
        setId: card.setId,
        setName: card.setName,
        localId: card.localId,
        setCardCount: card.setCardCount,
        displayNumber: card.displayNumber,
        name: card.name,
        rarity: card.rarity,
        category: card.category,
        imageUrl: null,
        hasNormal: card.hasNormal,
        hasHolo: card.hasHolo,
        hasReverse: card.hasReverse,
        hasFirstEdition: card.hasFirstEdition,
        trendEur: card.trendEur,
        trendHoloEur: card.trendHoloEur,
        avg7Eur: card.avg7Eur,
        lowEur: card.lowEur,
        lowHoloEur: card.lowHoloEur,
        manualPricePln: card.manualPricePln,
        cardmarketProductId: card.cardmarketProductId,
        variant: item.variant,
        condition: item.condition,
        quantity: item.quantity,
        purchasePricePln: item.purchasePricePln,
        addedAt: item.addedAt,
        language: card.language,
        apiCardId: effectiveApiCardId(card),
      })),
      sealedItems: sealedItems.map(({ sealed, item }) => ({
        sealedId: sealed.sealedId,
        setId: sealed.setId,
        setName: sealed.setName,
        setCode: sealed.setCode,
        name: sealed.name,
        imageUrl: null,
        trendEur: sealed.trendEur,
        avg7Eur: sealed.avg7Eur,
        lowEur: sealed.lowEur,
        manualPricePln: sealed.manualPricePln,
        cardmarketProductId: sealed.cardmarketProductId,
        condition: item.condition,
        quantity: item.quantity,
        purchasePricePln: item.purchasePricePln,
        addedAt: item.addedAt,
        language: sealed.language,
      })),
      snapshots: this.snapshotsCache.map((s) => ({
        dateKey: s.dateKey,
        totalValuePln: s.totalValuePln,
        totalValueEur: s.totalValueEur,
        totalCostPln: s.totalCostPln,
        eurPlnRate: s.eurPlnRate,
        totalCardsCount: s.totalCardsCount,
        recordedAt: s.recordedAt,
      })),
      customSets: prefs.customSets.map((cs) => ({ name: cs.name, language: cs.language })),
      preferences: {
        enabledLanguages: prefs.enabledLanguages,
        eurPlnRate: prefs.eurPlnRate,
        dailyPriceSnapshotsEnabled: prefs.dailyPriceSnapshotsEnabled,
        hiddenSetIds: prefs.hiddenSetIds,
        customRarityOrder: prefs.customRarityOrder,
        defaultCollectionSort: prefs.defaultCollectionSort,
        defaultCollectionSealedSort: prefs.defaultCollectionSealedSort,
        defaultSetCardsSort: prefs.defaultSetCardsSort,
        defaultSetSealedSort: prefs.defaultSetSealedSort,
        hideUnmappedSealed: prefs.hideUnmappedSealed,
        priceMetricMode: prefs.priceMetricMode,
      },
    };
    return {
      json: serializeBackup(payload),
      count: items.length + sealedItems.length,
    };
  }

  async importBackupJson(json: string, replaceExisting: boolean): Promise<number> {
    const parsed = deserializeBackup(json);
    if (!parsed) throw new Error('Nieprawidłowy format pliku JSON PokéVault.');

    const db = await getDb();
    if (replaceExisting) {
      const txClear = db.transaction(['collection', 'sealedCollection', 'snapshots'], 'readwrite');
      await txClear.objectStore('collection').clear();
      await txClear.objectStore('sealedCollection').clear();
      await txClear.objectStore('snapshots').clear();
      await txClear.done;
    }

    const validItems = parsed.items.filter(
      (dto) => dto.cardId.startsWith('custom_') || !(dto.language ?? 'en').toLowerCase().startsWith('zh')
    );

    const existingCardsById = new Map<string, CardCatalogEntity>();
    const allCatalogCardsWithPid: CardCatalogEntity[] = [];
    {
      const txR = db.transaction('cards', 'readonly');
      for (const dto of validItems) {
        if (!existingCardsById.has(dto.cardId)) {
          const found = await txR.store.get(dto.cardId);
          if (found) existingCardsById.set(dto.cardId, found);
        }
      }
      if (validItems.some((i) => !i.cardId.startsWith('custom_'))) {
        let cur = await txR.store.openCursor();
        while (cur) {
          if (cur.value.cardmarketProductId && cur.value.cardmarketProductId > 0) {
            allCatalogCardsWithPid.push(cur.value);
          }
          cur = await cur.continue();
        }
      }
      await txR.done;
    }

    const byPid = new Map<number, CardCatalogEntity[]>();
    const byLangApiName = new Map<string, CardCatalogEntity[]>();
    const byLangSetNumName = new Map<string, CardCatalogEntity[]>();
    for (const c of allCatalogCardsWithPid) {
      if (c.cardmarketProductId) {
        const arr = byPid.get(c.cardmarketProductId) ?? [];
        arr.push(c);
        byPid.set(c.cardmarketProductId, arr);
      }
      const k1 = `${c.language.toLowerCase()}|${effectiveApiCardId(c).toLowerCase()}|${c.name.trim().toLowerCase()}`;
      byLangApiName.set(k1, [...(byLangApiName.get(k1) ?? []), c]);
      const k2 = `${c.language.toLowerCase()}|${c.setName.trim().toLowerCase()}|${c.localId.trim().replace(/^0+/, '').toLowerCase()}|${c.name.trim().toLowerCase()}`;
      byLangSetNumName.set(k2, [...(byLangSetNumName.get(k2) ?? []), c]);
    }

    const resolvedCardIds = new Map<string, string>();
    const cardsToUpsert = new Map<string, CardCatalogEntity>();

    for (const dto of validItems) {
      const isCustom = dto.cardId.startsWith('custom_');
      const exact = existingCardsById.get(dto.cardId);
      let matched: CardCatalogEntity | undefined;
      if (isCustom) {
        matched = exact;
      } else if (exact && exact.imageUrl) {
        matched = exact;
      } else {
        const lang = (dto.language || 'en').toLowerCase();
        const apiId = (dto.apiCardId || dto.cardId).toLowerCase();
        const nameKey = dto.name.trim().toLowerCase();
        const setKey = dto.setName.trim().toLowerCase();
        const numKey = dto.localId.trim().replace(/^0+/, '').toLowerCase();
        const pidCandidates = dto.cardmarketProductId ? byPid.get(dto.cardmarketProductId) : undefined;
        matched =
          pidCandidates?.find((c) => c.language.toLowerCase() === lang && Boolean(c.imageUrl)) ??
          pidCandidates?.find((c) => Boolean(c.imageUrl)) ??
          byLangApiName.get(`${lang}|${apiId}|${nameKey}`)?.find((c) => Boolean(c.imageUrl)) ??
          byLangSetNumName.get(`${lang}|${setKey}|${numKey}|${nameKey}`)?.find((c) => Boolean(c.imageUrl)) ??
          exact;
      }

      if (matched && !isCustom) {
        resolvedCardIds.set(dto.cardId, matched.cardId);
        const backupManual = dto.manualPricePln && dto.manualPricePln > 0 ? dto.manualPricePln : null;
        if (backupManual && matched.manualPricePln !== backupManual) {
          cardsToUpsert.set(matched.cardId, { ...matched, manualPricePln: backupManual });
        }
      } else {
        const entity = backupCardToCatalogEntity(dto);
        const keptImage = exact?.imageUrl || entity.imageUrl;
        cardsToUpsert.set(entity.cardId, { ...entity, imageUrl: keptImage });
        resolvedCardIds.set(dto.cardId, entity.cardId);
      }
    }

    const seenCol = new Set<string>();
    const colToInsert: CollectionItemEntity[] = [];
    for (const dto of validItems) {
      const targetId = resolvedCardIds.get(dto.cardId) ?? dto.cardId;
      const item = { ...backupCardToCollectionEntity(dto), cardId: targetId };
      const dk = `${item.cardId}|${item.variant}|${item.addedAt}`;
      if (!seenCol.has(dk)) {
        seenCol.add(dk);
        colToInsert.push(item);
      }
    }

    const validSealed = (parsed.sealedItems ?? []).filter(
      (dto) => dto.sealedId.startsWith('custom_sealed_') || !(dto.language ?? 'en').toLowerCase().startsWith('zh')
    );

    const existingSealedById = new Map<string, SealedProductEntity>();
    const allCatalogSealedWithPid: SealedProductEntity[] = [];
    {
      const txR = db.transaction('sealedProducts', 'readonly');
      for (const dto of validSealed) {
        if (!existingSealedById.has(dto.sealedId)) {
          const found = await txR.store.get(dto.sealedId);
          if (found) existingSealedById.set(dto.sealedId, found);
        }
      }
      if (validSealed.some((s) => !s.sealedId.startsWith('custom_sealed_'))) {
        const all = await txR.store.getAll();
        for (const sp of all) {
          if (sp.cardmarketProductId && sp.cardmarketProductId > 0) allCatalogSealedWithPid.push(sp);
        }
      }
      await txR.done;
    }

    const sByPid = new Map<number, SealedProductEntity[]>();
    const sByLangSetName = new Map<string, SealedProductEntity[]>();
    for (const sp of allCatalogSealedWithPid) {
      if (sp.cardmarketProductId) {
        sByPid.set(sp.cardmarketProductId, [...(sByPid.get(sp.cardmarketProductId) ?? []), sp]);
      }
      const k = `${sp.language.toLowerCase()}|${sp.setName.trim().toLowerCase()}|${sp.name.trim().toLowerCase()}`;
      sByLangSetName.set(k, [...(sByLangSetName.get(k) ?? []), sp]);
    }

    const resolvedSealedIds = new Map<string, string>();
    const sealedToUpsert = new Map<string, SealedProductEntity>();
    for (const dto of validSealed) {
      const isCustom = dto.sealedId.startsWith('custom_sealed_');
      const exact = existingSealedById.get(dto.sealedId);
      let matched: SealedProductEntity | undefined;
      if (isCustom) {
        matched = exact;
      } else if (exact && exact.imageUrl) {
        matched = exact;
      } else {
        const lang = (dto.language || 'en').toLowerCase();
        matched =
          (dto.cardmarketProductId ? sByPid.get(dto.cardmarketProductId)?.find((s) => Boolean(s.imageUrl)) : undefined) ??
          sByLangSetName.get(`${lang}|${dto.setName.trim().toLowerCase()}|${dto.name.trim().toLowerCase()}`)?.find((s) => Boolean(s.imageUrl)) ??
          exact;
      }
      if (matched && !isCustom) {
        resolvedSealedIds.set(dto.sealedId, matched.sealedId);
        const backupManual = dto.manualPricePln && dto.manualPricePln > 0 ? dto.manualPricePln : null;
        if (backupManual && matched.manualPricePln !== backupManual) {
          sealedToUpsert.set(matched.sealedId, { ...matched, manualPricePln: backupManual });
        }
      } else {
        const entity = backupSealedToProductEntity(dto);
        sealedToUpsert.set(entity.sealedId, { ...entity, imageUrl: exact?.imageUrl || entity.imageUrl });
        resolvedSealedIds.set(dto.sealedId, entity.sealedId);
      }
    }

    const seenSealedCol = new Set<string>();
    const sealedColToInsert: SealedCollectionItemEntity[] = [];
    for (const dto of validSealed) {
      const targetId = resolvedSealedIds.get(dto.sealedId) ?? dto.sealedId;
      const item = { ...backupSealedToCollectionEntity(dto), sealedId: targetId };
      const dk = `${item.sealedId}|${item.condition}|${item.addedAt}`;
      if (!seenSealedCol.has(dk)) {
        seenSealedCol.add(dk);
        sealedColToInsert.push(item);
      }
    }

    const txW = db.transaction(['cards', 'collection', 'sealedProducts', 'sealedCollection', 'snapshots'], 'readwrite');
    for (const c of cardsToUpsert.values()) txW.objectStore('cards').put(c);
    for (const item of colToInsert) txW.objectStore('collection').add(item);
    for (const sp of sealedToUpsert.values()) txW.objectStore('sealedProducts').put(sp);
    for (const item of sealedColToInsert) txW.objectStore('sealedCollection').add(item);
    for (const snap of parsed.snapshots ?? []) {
      txW.objectStore('snapshots').put(backupSnapshotToEntity(snap));
    }
    await txW.done;

    const backupPrefs = parsed.preferences;
    const restoredLangs = backupPrefs?.enabledLanguages
      ?.map((t) => t.trim() as CardLanguage)
      .filter((t): t is CardLanguage => CARD_LANGUAGES.includes(t));
    const restoredCustomSets = (parsed.customSets ?? [])
      .map((cs) => ({ name: (cs.name ?? '').trim(), language: cs.language || 'en' }))
      .filter((cs) => cs.name.length > 0);

    if (backupPrefs || restoredCustomSets.length > 0) {
      await this.preferences.restoreFromBackup({
        enabledLanguages: restoredLangs && restoredLangs.length > 0 ? restoredLangs : null,
        eurPlnRate: backupPrefs?.eurPlnRate ?? parsed.eurPlnRate,
        dailyPriceSnapshotsEnabled: backupPrefs?.dailyPriceSnapshotsEnabled,
        hiddenSetIds: backupPrefs?.hiddenSetIds,
        customRarityOrder: backupPrefs?.customRarityOrder,
        defaultCollectionSort: backupPrefs?.defaultCollectionSort,
        defaultCollectionSealedSort: backupPrefs?.defaultCollectionSealedSort,
        defaultSetCardsSort: backupPrefs?.defaultSetCardsSort,
        defaultSetSealedSort: backupPrefs?.defaultSetSealedSort,
        hideUnmappedSealed: backupPrefs?.hideUnmappedSealed,
        priceMetricMode: backupPrefs?.priceMetricMode,
        customSets: restoredCustomSets,
        replaceExisting,
      });
    }

    await this.reloadAllCaches();
    await this.healOwnedCardsMetadataFromCatalog();
    await this.recordTodaySnapshot();
    this.emit();
    return colToInsert.length + sealedColToInsert.length;
  }

  private async healOwnedCardsMetadataFromCatalog(): Promise<void> {
    const ownedNoPid = this.collectionPairsCache
      .map((p) => p.card)
      .filter((c) => !c.cardmarketProductId && !c.cardId.startsWith('custom_'));
    const sealedNoPid = this.sealedPairsCache
      .map((p) => p.sealed)
      .filter((s) => !s.cardmarketProductId && !s.sealedId.startsWith('custom_sealed_'));

    if (ownedNoPid.length === 0 && sealedNoPid.length === 0) return;

    const db = await getDb();
    let healed = false;

    if (ownedNoPid.length > 0) {
      const txR = db.transaction('cards', 'readonly');
      const catalog: CardCatalogEntity[] = [];
      let cur = await txR.store.openCursor();
      while (cur) {
        if (cur.value.cardmarketProductId) catalog.push(cur.value);
        cur = await cur.continue();
      }
      await txR.done;

      const byApiName = new Map<string, CardCatalogEntity>();
      const bySetNumName = new Map<string, CardCatalogEntity>();
      const bySetDisp = new Map<string, CardCatalogEntity>();
      for (const c of catalog) {
        const l = c.language.toLowerCase();
        const n = c.name.trim().toLowerCase();
        const k1 = `${l}|${effectiveApiCardId(c).toLowerCase()}|${n}`;
        const k2 = `${l}|${c.setName.trim().toLowerCase()}|${c.localId.trim().replace(/^0+/, '').toLowerCase()}|${n}`;
        const k3 = `${l}|${c.setName.trim().toLowerCase()}|${c.displayNumber.trim().toLowerCase()}`;
        if (!byApiName.has(k1)) byApiName.set(k1, c);
        if (!bySetNumName.has(k2)) bySetNumName.set(k2, c);
        if (!bySetDisp.has(k3)) bySetDisp.set(k3, c);
      }

      const txW = db.transaction('cards', 'readwrite');
      for (const old of ownedNoPid) {
        const l = old.language.toLowerCase();
        const n = old.name.trim().toLowerCase();
        const m =
          byApiName.get(`${l}|${effectiveApiCardId(old).toLowerCase()}|${n}`) ??
          bySetNumName.get(`${l}|${old.setName.trim().toLowerCase()}|${old.localId.trim().replace(/^0+/, '').toLowerCase()}|${n}`) ??
          bySetDisp.get(`${l}|${old.setName.trim().toLowerCase()}|${old.displayNumber.trim().toLowerCase()}`);
        if (m?.cardmarketProductId) {
          await txW.store.put({
            ...old,
            cardmarketProductId: m.cardmarketProductId,
            trendEur: m.trendEur ?? old.trendEur,
            trendHoloEur: m.trendHoloEur ?? old.trendHoloEur,
            avg7Eur: m.avg7Eur ?? old.avg7Eur,
            lowEur: m.lowEur ?? old.lowEur,
            lowHoloEur: m.lowHoloEur ?? old.lowHoloEur,
            cardmarketUpdated: m.cardmarketUpdated ?? old.cardmarketUpdated,
            priceUpdatedAt: Math.max(m.priceUpdatedAt, old.priceUpdatedAt),
          });
          healed = true;
        }
      }
      await txW.done;
    }

    if (sealedNoPid.length > 0) {
      const allSealed = (await db.getAll('sealedProducts')).filter((s) => Boolean(s.cardmarketProductId));
      const bySetName = new Map<string, SealedProductEntity>();
      const byName = new Map<string, SealedProductEntity>();
      for (const s of allSealed) {
        const l = s.language.toLowerCase();
        const n = s.name.trim().toLowerCase();
        const k1 = `${l}|${s.setCode.trim().toLowerCase()}|${n}`;
        const k2 = `${l}|${n}`;
        if (!bySetName.has(k1)) bySetName.set(k1, s);
        if (!byName.has(k2)) byName.set(k2, s);
      }
      const txW = db.transaction('sealedProducts', 'readwrite');
      for (const old of sealedNoPid) {
        const l = old.language.toLowerCase();
        const n = old.name.trim().toLowerCase();
        const m = bySetName.get(`${l}|${old.setCode.trim().toLowerCase()}|${n}`) ?? byName.get(`${l}|${n}`);
        if (m?.cardmarketProductId) {
          await txW.store.put({
            ...old,
            cardmarketProductId: m.cardmarketProductId,
            trendEur: m.trendEur ?? old.trendEur,
            avg7Eur: m.avg7Eur ?? old.avg7Eur,
            lowEur: m.lowEur ?? old.lowEur,
            priceUpdatedAt: Math.max(m.priceUpdatedAt, old.priceUpdatedAt),
          });
          healed = true;
        }
      }
      await txW.done;
    }

    if (healed) {
      await this.reloadCollectionAndSnapshots();
    }
  }

  async ensureTodaySnapshotIfHasCards(): Promise<void> {
    if (this.collectionPairsCache.length > 0) {
      await this.recordTodaySnapshot();
    }
  }

  async recordTodaySnapshot(overrideRate?: number): Promise<void> {
    const items = this.collectionPairsCache.filter((p) => !isHiddenChineseCard(p.card));
    const sealedItems = this.sealedPairsCache.filter((p) => !isHiddenChineseSealed(p.sealed));
    if (items.length === 0 && sealedItems.length === 0 && this.snapshotsCache.length === 0) return;

    const prefs = await this.preferences.load();
    const rate =
      overrideRate && overrideRate >= 2.5 && overrideRate <= 8.0
        ? overrideRate
        : prefs.eurPlnRate >= 2.5 && prefs.eurPlnRate <= 8.0
        ? prefs.eurPlnRate
        : 4.3;
    const priceType = parsePriceType(prefs.priceMetricMode);
    const summary = buildPortfolioSummary({ items, sealedItems, eurPlnRate: rate, priceType });
    const todayKey = todayIsoDateKey();

    const snap: PortfolioSnapshotEntity = {
      dateKey: todayKey,
      totalValuePln: summary.totalValuePln,
      totalValueEur: summary.totalValueEur,
      totalCostPln: summary.totalCostPln,
      eurPlnRate: rate,
      totalCardsCount: summary.totalCopies + summary.sealedCopies,
      recordedAt: Date.now(),
    };
    const db = await getDb();
    await db.put('snapshots', snap);
    const idx = this.snapshotsCache.findIndex((s) => s.dateKey === todayKey);
    if (idx >= 0) this.snapshotsCache[idx] = snap;
    else this.snapshotsCache.push(snap);
  }

  // --- Scanner Helpers ---
  async getCardsForScanner(): Promise<CardCatalogEntity[]> {
    const prefs = await this.preferences.load();
    const allowed = new Set(getEnabledApiLanguages(prefs));
    const db = await getDb();
    const out: CardCatalogEntity[] = [];
    const tx = db.transaction('cards', 'readonly');
    let cur = await tx.store.openCursor();
    while (cur) {
      const c = cur.value;
      if (
        allowed.has(c.language.toLowerCase()) &&
        (!prefs.hideUnmappedSealed || (c.cardmarketProductId && c.cardmarketProductId > 0))
      ) {
        out.push(c);
      }
      cur = await cur.continue();
    }
    await tx.done;
    return out;
  }

  async getVisualHashesForScanner(): Promise<CardVisualHashEntity[]> {
    const prefs = await this.preferences.load();
    const allowed = new Set(getEnabledApiLanguages(prefs));
    const db = await getDb();
    const all = await db.getAll('visualHashes');
    return all.filter((h) => allowed.has(h.language.toLowerCase()));
  }

  async saveVisualHashes(hashes: CardVisualHashEntity[]): Promise<void> {
    if (hashes.length === 0) return;
    const db = await getDb();
    const tx = db.transaction('visualHashes', 'readwrite');
    for (const h of hashes) tx.store.put(h);
    await tx.done;
  }

  async getCardsMissingVisualHashes(): Promise<CardCatalogEntity[]> {
    const db = await getDb();
    const existingKeys = new Set((await db.getAllKeys('visualHashes')).map(String));
    const missing: CardCatalogEntity[] = [];
    const tx = db.transaction('cards', 'readonly');
    let cur = await tx.store.openCursor();
    while (cur) {
      const c = cur.value;
      if (c.imageUrl && !existingKeys.has(c.cardId)) {
        missing.push(c);
      }
      cur = await cur.continue();
    }
    await tx.done;
    return missing;
  }

  // Convenience pass-throughs for Settings
  async setEnabledLanguages(langs: CardLanguage[]) {
    await this.preferences.setEnabledLanguages(langs);
    const enabled = getOrderedEnabledLanguages(this.preferences.getCached());
    if (
      this.emptySpotlightCard &&
      !enabled.includes(getCardLanguage(this.emptySpotlightCard)) &&
      this.collectionPairsCache.length === 0
    ) {
      this.emptySpotlightCard = null;
      await this.ensureEmptySpotlightCardPicked();
      this.emit();
    }
  }
}

export const repository = new PokeVaultRepository();
