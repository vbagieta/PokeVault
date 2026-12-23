/**
 * Repository: all business operations (port of PokeVaultRepository.kt).
 * Plain async functions (no classes) – import what you need:
 *   import { addCardToCollection, importModuleZip } from '../core';
 * Reactive reads live in hooks.ts (`useXxx`) and use the `queryXxx` functions from db.ts / here.
 */
import { createStore } from './store';
import * as dao from './db';
import { chunked, db, withTransaction } from './db';
import {
  pullSyncMetaFromCacheIntoPrefs,
  registerBackgroundPriceSync,
  scheduleOneShotBackgroundSync,
  writeSyncMetaToCache,
} from './backgroundSync';
import { deleteInstalledModuleGroup, ensureStoragePersistence } from './catalogSync';
import {
  buildGroupedCards,
  buildGroupedSealed,
  buildPortfolioSummary,
  cardLanguage,
  cardNumberGroupKey,
  CARD_LANGUAGE_INFO,
  CARD_LANGUAGES,
  effectiveApiCardId,
  isChineseLanguage,
  isCustomCard,
  isCustomSealed,
  isPhysicalSet,
  parseCardmarketPriceType,
  sortedPrintVariants,
  type CardCondition,
  type CardLanguage,
  type CardVariant,
  type ChartPoint,
  type GroupedCollectionCard,
  type GroupedCollectionSealed,
  type PortfolioSummary,
  buildCardSearchQueryParts,
} from './models';
import {
  applyInstalledModulesToPrefs,
  clearDatabaseImportedPrefs,
  orderedEnabledLanguages,
  prefsStore,
  restorePrefsFromBackup,
  updateCustomSetPref,
  updatePriceSyncMeta,
  normalizeCustomLang,
} from './prefs';
import * as importer from './importer';
import type { ImportProgress, ModuleImportStats, ZipInput } from './importer';
import {
  fetchEurPlnRate,
  fetchPriceGuide,
  isPriceSyncDue,
  parsePriceGuide,
  PRICE_SYNC_INTERVAL_MS,
  type CardmarketPriceGuideResult,
  type PriceGuideError,
} from './priceGuide';
import {
  backupFileName,
  backupItemToCatalogEntity,
  backupItemToCollectionEntity,
  backupSealedToCollectionEntity,
  backupSealedToProductEntity,
  backupSnapshotToEntity,
  deserializeBackup,
  downloadTextFile,
  readFileAsText,
  serializeBackup,
  type BackupPayloadDto,
} from './backup';
import { clearImageCache } from './images';
import {
  fail,
  ok,
  type CardCatalogEntity,
  type CollectionItemWithCard,
  type Result,
  type SealedCollectionItemWithProduct,
  type SealedProductEntity,
  type SetEntity,
} from './types';

export type { ImportProgress, ModuleImportStats, ZipInput };

// ───────────────────────── Observable state ─────────────────────────

/** Random card shown on the empty collection screen (null until picked). */
export const spotlightStore = createStore<CardCatalogEntity | null>(null);

export interface PriceSyncState {
  running: boolean;
  /** Last failure, if any (cleared on success). */
  lastError: { message: string; guideError?: PriceGuideError } | null;
  /**
   * true when the automatic download failed (offline / CORS) – the UI should offer a
   * "Wczytaj plik cen" button calling `importPriceGuideFromFile(file)`.
   */
  manualFileSuggested: boolean;
}
export const priceSyncStore = createStore<PriceSyncState>({ running: false, lastError: null, manualFileSuggested: false });

export interface PriceSyncStats {
  checkedCount: number;
  pricedCount: number;
  eurPlnRate: number;
}
export type PriceSyncResult =
  | { ok: true; value: PriceSyncStats }
  | { ok: false; error: string; guideError?: PriceGuideError };

// ───────────────────────── Helpers ─────────────────────────

/** yyyy-MM-dd in local time (LocalDate.now()). */
export function localDateKey(now: Date = new Date()): string {
  const p = (n: number) => String(n).padStart(2, '0');
  return `${now.getFullYear()}-${p(now.getMonth() + 1)}-${p(now.getDate())}`;
}

const notChinese = (language: string): boolean => !isChineseLanguage(language);
const apiLanguagesOf = (language: CardLanguage | null): string[] =>
  language ? CARD_LANGUAGE_INFO[language].apiLanguages : CARD_LANGUAGES.flatMap((l) => CARD_LANGUAGE_INFO[l].apiLanguages);
const pick = <T>(arr: T[]): T => arr[Math.floor(Math.random() * arr.length)];

// ───────────────────────── Queries (usable inside liveQuery) ─────────────────────────

export const querySets = dao.queryPhysicalSets;
export const querySetOwnedCounts = dao.querySetOwnedCounts;
export const queryCardsInSet = dao.queryCardsBySetId;
export const querySealedInSet = dao.querySealedBySetId;
export const queryDistinctRarities = dao.queryDistinctRarities;

export async function searchLocalCatalog(
  query: string,
  setId: string | null = null,
  language: CardLanguage | null = 'ENGLISH',
): Promise<CardCatalogEntity[]> {
  const parts = buildCardSearchQueryParts(query);
  const cards = await dao.searchCards({ ...parts, setId, languages: apiLanguagesOf(language) });
  return cards.filter((c) => notChinese(c.language));
}

export async function searchLocalSealed(
  query: string,
  setId: string | null = null,
  language: CardLanguage | null = 'ENGLISH',
): Promise<SealedProductEntity[]> {
  const items = await dao.searchSealedProducts({ query: query.trim(), setId, languages: apiLanguagesOf(language) });
  return items.filter((s) => notChinese(s.language));
}

export async function getSiblingPrintVariants(card: CardCatalogEntity): Promise<CardCatalogEntity[]> {
  const key = cardNumberGroupKey(card);
  const siblings = sortedPrintVariants((await dao.getCardsBySetIdOnce(card.setId)).filter((c) => cardNumberGroupKey(c) === key));
  return siblings.length > 0 ? siblings : [card];
}

/** Collection rows – preserves custom_ / custom_sealed_ items even in ZH language. */
export async function queryCollectionRows(): Promise<CollectionItemWithCard[]> {
  return (await dao.queryCollectionWithCards()).filter((r) => isCustomCard(r.card) || notChinese(r.card.language));
}
export async function querySealedCollectionRows(): Promise<SealedCollectionItemWithProduct[]> {
  return (await dao.querySealedCollectionWithProducts()).filter(
    (r) => isCustomSealed(r.sealed) || notChinese(r.sealed.language),
  );
}
export async function queryGroupedCollection(): Promise<GroupedCollectionCard[]> {
  return buildGroupedCards(await queryCollectionRows());
}
export async function queryGroupedSealedCollection(): Promise<GroupedCollectionSealed[]> {
  return buildGroupedSealed(await querySealedCollectionRows());
}
export async function queryChartPoints(): Promise<ChartPoint[]> {
  return (await dao.queryAllSnapshots()).map((s) => ({
    dateKey: s.dateKey,
    displayDate: s.dateKey,
    totalCardsCount: s.totalCardsCount,
    totalValuePln: s.totalValuePln,
    totalValueEur: s.totalValueEur,
    totalCostPln: s.totalCostPln,
  }));
}
/** One-shot portfolio summary with current prefs (rate + price metric). */
export async function queryPortfolioSummary(): Promise<PortfolioSummary> {
  const p = prefsStore.get();
  return buildPortfolioSummary(
    await queryCollectionRows(),
    await querySealedCollectionRows(),
    p.eurPlnRate,
    parseCardmarketPriceType(p.priceMetricMode),
  );
}

// ───────────────────────── Spotlight ─────────────────────────

export async function ensureEmptySpotlightCardPicked(): Promise<void> {
  if (spotlightStore.get() != null) return;
  if ((await dao.getOwnedCardIds()).length > 0) return;
  const prefs = prefsStore.get();
  const installed = await dao.queryInstalledModules();
  if (!prefs.databaseImported && installed.length === 0) {
    spotlightStore.set(null);
    return;
  }
  const isOk = (s: SetEntity) => isPhysicalSet(s) && !isChineseLanguage(s.language);
  let pool: CardCatalogEntity[] = [];
  for (const lang of orderedEnabledLanguages(prefs)) {
    const sets: SetEntity[] = [];
    for (const api of CARD_LANGUAGE_INFO[lang].apiLanguages) sets.push(...(await dao.getSetsByApiLanguageOnce(api)));
    const usable = sets.filter(isOk);
    if (usable.length > 0) {
      const picked = pick(usable);
      const cards = (await dao.getCardsBySetIdOnce(picked.setId)).filter((c) => notChinese(c.language));
      if (cards.length > 0) {
        pool = cards;
        break;
      }
    }
  }
  if (pool.length === 0) {
    const anySet = (await dao.getAllSetsOnce()).find(isOk);
    if (anySet) pool = (await dao.getCardsBySetIdOnce(anySet.setId)).filter((c) => notChinese(c.language));
  }
  if (pool.length > 0) {
    const withImages = pool.filter((c) => !!c.imageUrl && c.imageUrl.trim() !== '');
    spotlightStore.set(pick(withImages.length > 0 ? withImages : pool));
  }
}

async function resetSpotlight(): Promise<void> {
  spotlightStore.set(null);
  await ensureEmptySpotlightCardPicked();
}

// ───────────────────────── Module import / delete ─────────────────────────

export interface ImportModuleOptions {
  onProgress?: (p: ImportProgress) => void;
  /** Start a forced price sync in the background after import (Android default). */
  syncPrices?: boolean;
}

/** Import a module .zip chosen via `<input type="file" accept=".zip">`. */
export async function importModuleZip(
  file: ZipInput,
  opts: ImportModuleOptions = {},
): Promise<Result<ModuleImportStats>> {
  const result = await importer.importModuleZip(file, opts.onProgress);
  if (!result.ok) return result;
  const stats = result.value;
  try {
    applyInstalledModulesToPrefs(await dao.queryInstalledModules(), stats.importedAtMillis);
    await resetSpotlight();
    await healOwnedCardsMetadataFromCatalog();
    await ensureTodaySnapshotIfHasCards();
    if (opts.syncPrices !== false) void syncCollectionPricesAndRecordSnapshot(true, { preferCache: true });
  } catch (e) {
    console.warn('[importModuleZip] post-import step failed', e);
  }
  return result;
}

export async function deleteModule(moduleId: string): Promise<void> {
  const mod = (await dao.queryInstalledModules()).find((m) => m.moduleId.toLowerCase() === moduleId.toLowerCase());
  if (!mod) return;
  await importer.deleteModuleData(mod.moduleId, mod.setIds);
  applyInstalledModulesToPrefs(await dao.queryInstalledModules());
  await resetSpotlight();
}

export async function deleteModuleGroup(moduleIds: string[]): Promise<void> {
  await deleteInstalledModuleGroup(moduleIds, { deferMedia: true });
  await resetSpotlight();
}

export async function finalizeCatalogInstall(): Promise<void> {
  applyInstalledModulesToPrefs(await dao.queryInstalledModules(), Date.now());
  await resetSpotlight();
  await healOwnedCardsMetadataFromCatalog();
  await ensureTodaySnapshotIfHasCards();
  void syncCollectionPricesAndRecordSnapshot(true, { preferCache: true });
}

/**
 * Delete the whole imported catalog (all modules, sets, media).
 * Deviation from Android (Room FK cascade would also wipe the collection): cards/sealed that are
 * OWNED stay in the DB so the user's collection survives; re-import restores their images/prices links.
 */
export async function deleteLocalDatabase(): Promise<void> {
  await importer.clearImportedCatalog();
  spotlightStore.set(null);
  clearDatabaseImportedPrefs();
}

// ───────────────────────── Prices ─────────────────────────

export function setManualCardPricePln(cardId: string, manualPricePln: number | null): Promise<void> {
  const v = manualPricePln != null && manualPricePln > 0 ? manualPricePln : null;
  return dao.updateCardManualPricePln(cardId, v).then(() => recordTodaySnapshot());
}
export function setManualSealedPricePln(sealedId: string, manualPricePln: number | null): Promise<void> {
  const v = manualPricePln != null && manualPricePln > 0 ? manualPricePln : null;
  return dao.updateSealedManualPricePln(sealedId, v).then(() => recordTodaySnapshot());
}

const STALE_WINDOW_MS = 12 * 60 * 60 * 1000;

/** Re-fetch the price of a single card (downloads the whole guide; skipped if fresh <12h unless force). */
export async function refreshPriceForCard(card: CardCatalogEntity, force = false): Promise<CardCatalogEntity> {
  const productId = card.cardmarketProductId;
  if (productId == null) return card;
  const now = Date.now();
  if (!force && card.priceUpdatedAt > 0 && now - card.priceUpdatedAt < STALE_WINDOW_MS) return card;
  const res = await fetchPriceGuide(new Set([productId]), { forceDownload: true });
  if (!res.ok) return card;
  const resolved = res.value.pricesByProductId.get(productId);
  if (resolved) {
    await dao.updateCardPricingByProductId(productId, {
      trendEur: resolved.trendEur,
      trendHoloEur: resolved.trendHoloEur,
      avg7Eur: resolved.avg7Eur,
      lowEur: resolved.lowEur,
      lowHoloEur: resolved.lowHoloEur,
      cardmarketUpdated: res.value.createdAt,
      priceUpdatedAt: now,
    });
    if ((await dao.getOwnedCardIds()).includes(card.cardId)) await recordTodaySnapshot();
    return (
      (await dao.getCardById(card.cardId)) ?? {
        ...card,
        trendEur: resolved.trendEur,
        trendHoloEur: resolved.trendHoloEur,
        avg7Eur: resolved.avg7Eur,
        lowEur: resolved.lowEur,
        lowHoloEur: resolved.lowHoloEur,
        cardmarketUpdated: res.value.createdAt,
        priceUpdatedAt: now,
      }
    );
  }
  await dao.updateCardPricing(card.cardId, {
    trendEur: card.trendEur,
    trendHoloEur: card.trendHoloEur,
    avg7Eur: card.avg7Eur,
    lowEur: card.lowEur,
    lowHoloEur: card.lowHoloEur,
    cardmarketUpdated: card.cardmarketUpdated,
    priceUpdatedAt: now,
  });
  return { ...card, priceUpdatedAt: now };
}

export async function refreshPriceForSealed(sealed: SealedProductEntity, force = false): Promise<SealedProductEntity> {
  const productId = sealed.cardmarketProductId;
  if (productId == null) return sealed;
  const now = Date.now();
  if (!force && sealed.priceUpdatedAt > 0 && now - sealed.priceUpdatedAt < STALE_WINDOW_MS) return sealed;
  const res = await fetchPriceGuide(new Set([productId]), { forceDownload: true });
  if (!res.ok) return sealed;
  const resolved = res.value.pricesByProductId.get(productId);
  if (resolved) {
    await dao.updateSealedPricingByProductId(productId, {
      trendEur: resolved.trendEur,
      avg7Eur: resolved.avg7Eur,
      lowEur: resolved.lowEur,
      priceUpdatedAt: now,
    });
    if ((await dao.getOwnedSealedIds()).includes(sealed.sealedId)) await recordTodaySnapshot();
    return { ...sealed, trendEur: resolved.trendEur, avg7Eur: resolved.avg7Eur, lowEur: resolved.lowEur, priceUpdatedAt: now };
  }
  await dao.updateSealedPricingByProductId(productId, {
    trendEur: sealed.trendEur,
    avg7Eur: sealed.avg7Eur,
    lowEur: sealed.lowEur,
    priceUpdatedAt: now,
  });
  return { ...sealed, priceUpdatedAt: now };
}

async function liveRateOrSaved(): Promise<number> {
  const saved = prefsStore.get().eurPlnRate;
  return (await fetchEurPlnRate()) ?? (saved >= 2.5 && saved <= 8.0 ? saved : 4.3);
}

/**
 * Apply a parsed guide to cards + sealed in one atomic transaction.
 * Skips rows whose prices didn't change so IndexedDB fires only 1 liveQuery notification
 * instead of dozens of bursts that can starve Safari/Chrome observers.
 */
export async function applyPriceGuideResult(
  guide: CardmarketPriceGuideResult,
  cardProductIds: Set<number>,
  sealedProductIds: Set<number>,
  now: number,
): Promise<number> {
  if (guide.notModified || guide.pricesByProductId.size === 0) return 0;

  const matchedIds = new Set<number>();

  await db.transaction('rw', [db.cards_catalog, db.sealed_products], async () => {
    const cardsToUpdate: CardCatalogEntity[] = [];
    const sealedToUpdate: SealedProductEntity[] = [];

    if (cardProductIds.size > 0) {
      const cards = await db.cards_catalog.toArray();
      for (const card of cards) {
        const pid = card.cardmarketProductId;
        if (pid == null) continue;
        const entry = guide.pricesByProductId.get(pid);
        if (!entry) continue;
        matchedIds.add(pid);
        const unchanged =
          card.trendEur === entry.trendEur &&
          card.trendHoloEur === entry.trendHoloEur &&
          card.avg7Eur === entry.avg7Eur &&
          card.lowEur === entry.lowEur &&
          card.lowHoloEur === entry.lowHoloEur &&
          card.cardmarketUpdated === guide.createdAt;
        if (unchanged) continue;
        cardsToUpdate.push({
          ...card,
          trendEur: entry.trendEur,
          trendHoloEur: entry.trendHoloEur,
          avg7Eur: entry.avg7Eur,
          lowEur: entry.lowEur,
          lowHoloEur: entry.lowHoloEur,
          cardmarketUpdated: guide.createdAt,
          priceUpdatedAt: now,
        });
      }
    }
    if (sealedProductIds.size > 0) {
      const sealedRows = await db.sealed_products.toArray();
      for (const sealed of sealedRows) {
        const pid = sealed.cardmarketProductId;
        if (pid == null) continue;
        const entry = guide.pricesByProductId.get(pid);
        if (!entry) continue;
        matchedIds.add(pid);
        const unchanged =
          sealed.trendEur === entry.trendEur &&
          sealed.avg7Eur === entry.avg7Eur &&
          sealed.lowEur === entry.lowEur;
        if (unchanged) continue;
        sealedToUpdate.push({
          ...sealed,
          trendEur: entry.trendEur,
          avg7Eur: entry.avg7Eur,
          lowEur: entry.lowEur,
          priceUpdatedAt: now,
        });
      }
    }

    for (const ch of chunked(cardsToUpdate, 500)) {
      await db.cards_catalog.bulkPut(ch);
    }
    for (const ch of chunked(sealedToUpdate, 500)) {
      await db.sealed_products.bulkPut(ch);
    }
  });

  return matchedIds.size;
}

async function allProductIds(): Promise<{ cards: Set<number>; sealed: Set<number>; all: Set<number> }> {
  const cards = new Set(await dao.getAllCardmarketProductIdsOnce());
  const sealed = new Set(await dao.getAllSealedProductIdsOnce());
  return { cards, sealed, all: new Set([...cards, ...sealed]) };
}

let syncInFlight: Promise<PriceSyncResult> | null = null;
let pendingFollowUpSync = false;
let pendingPreferCache = true;

async function hasUnpricedMappedItems(): Promise<boolean> {
  const cards = await db.cards_catalog.toArray();
  for (const c of cards) {
    if (c.cardmarketProductId != null && c.cardmarketProductId > 0 && (c.priceUpdatedAt ?? 0) === 0) {
      return true;
    }
  }
  const sealed = await db.sealed_products.toArray();
  for (const s of sealed) {
    if (s.cardmarketProductId != null && s.cardmarketProductId > 0 && (s.priceUpdatedAt ?? 0) === 0) {
      return true;
    }
  }
  return false;
}

/**
 * Download the Cardmarket price guide + NBP rate, update all catalog prices and record today's snapshot.
 * If called with `forceAll = true` while another sync is in flight (e.g. consecutive module downloads),
 * queues a fast follow-up pass using Cache API so newly installed modules are ALWAYS priced.
 */
export function syncCollectionPricesAndRecordSnapshot(
  forceAll = false,
  opts: { preferCache?: boolean } = {},
): Promise<PriceSyncResult> {
  if (syncInFlight) {
    if (forceAll) {
      pendingFollowUpSync = true;
      pendingPreferCache = Boolean(pendingPreferCache && (opts.preferCache ?? false));
    }
    return syncInFlight;
  }
  priceSyncStore.set((s) => ({ ...s, running: true }));
  const runOnce = async (force: boolean, preferCache: boolean): Promise<PriceSyncResult> => {
    const prefs = prefsStore.get();
    const savedRate = prefs.eurPlnRate >= 2.5 && prefs.eurPlnRate <= 8.0 ? prefs.eurPlnRate : 4.3;
    const ids = await allProductIds();
    const now = Date.now();
    const todayKey = localDateKey();
    if (ids.all.size === 0) {
      const liveRate = (await fetchEurPlnRate()) ?? savedRate;
      updatePriceSyncMeta({ eurPlnRate: liveRate, syncedAtMillis: now, snapshotDateKey: todayKey });
      await recordTodaySnapshot(liveRate);
      return { ok: true, value: { checkedCount: 0, pricedCount: 0, eurPlnRate: liveRate } };
    }
    const res = await fetchPriceGuide(ids.all, {
      lastKnownTag: prefs.lastPriceGuideTag,
      forceDownload: force,
      preferCache,
    });
    if (!res.ok) {
      const message =
        res.error.kind === 'network'
          ? 'Nie udało się pobrać aktualnych cen. Sprawdź połączenie z internetem.'
          : res.error.message;
      priceSyncStore.set({
        running: false,
        lastError: { message, guideError: res.error },
        manualFileSuggested: res.error.kind !== 'parse',
      });
      if (res.error.kind === 'network') void scheduleOneShotBackgroundSync();
      return { ok: false, error: message, guideError: res.error };
    }
    const liveRate = res.value.eurPlnRate ?? (await fetchEurPlnRate()) ?? savedRate;
    const pricedCount = await applyPriceGuideResult(res.value, ids.cards, ids.sealed, now);
    updatePriceSyncMeta({
      eurPlnRate: liveRate,
      syncedAtMillis: now,
      snapshotDateKey: todayKey,
      priceGuideTag: res.value.remoteVersionTag,
    });
    await writeSyncMetaToCache();
    await recordTodaySnapshot(liveRate);
    return { ok: true, value: { checkedCount: ids.all.size, pricedCount, eurPlnRate: liveRate } };
  };

  syncInFlight = (async (): Promise<PriceSyncResult> => {
    try {
      let result = await runOnce(forceAll, Boolean(opts.preferCache));
      while (pendingFollowUpSync) {
        const useCache = pendingPreferCache;
        pendingFollowUpSync = false;
        pendingPreferCache = true;
        result = await runOnce(true, useCache);
      }
      if (result.ok) {
        priceSyncStore.set({ running: false, lastError: null, manualFileSuggested: false });
      }
      return result;
    } catch (e) {
      const message = e instanceof Error ? e.message : String(e);
      priceSyncStore.set({ running: false, lastError: { message }, manualFileSuggested: false });
      return { ok: false, error: message };
    } finally {
      pendingFollowUpSync = false;
      pendingPreferCache = true;
      syncInFlight = null;
    }
  })();
  return syncInFlight;
}

/**
 * Manual fallback: load a downloaded `price_guide_6.json` (user picks the file) and apply it exactly like
 * an automatic sync. EUR/PLN rate is still fetched from NBP (falls back to the saved rate).
 */
export async function importPriceGuideFromFile(file: Blob): Promise<PriceSyncResult> {
  try {
    const text = await readFileAsText(file);
    let json: unknown;
    try {
      json = JSON.parse(text);
    } catch {
      const err: PriceGuideError = { kind: 'parse', message: 'Wybrany plik nie jest poprawnym plikiem JSON.' };
      return { ok: false, error: err.message, guideError: err };
    }
    const ids = await allProductIds();
    const now = Date.now();
    if (ids.all.size === 0) {
      const liveRate = await liveRateOrSaved();
      updatePriceSyncMeta({ eurPlnRate: liveRate, syncedAtMillis: now, snapshotDateKey: localDateKey() });
      await recordTodaySnapshot(liveRate);
      return { ok: true, value: { checkedCount: 0, pricedCount: 0, eurPlnRate: liveRate } };
    }
    let guide: CardmarketPriceGuideResult;
    try {
      guide = parsePriceGuide(json, ids.all);
    } catch (e) {
      const err: PriceGuideError = { kind: 'parse', message: e instanceof Error ? e.message : String(e) };
      return { ok: false, error: err.message, guideError: err };
    }
    const liveRate = guide.eurPlnRate ?? (await liveRateOrSaved());
    const pricedCount = await applyPriceGuideResult(guide, ids.cards, ids.sealed, now);
    updatePriceSyncMeta({
      eurPlnRate: liveRate,
      syncedAtMillis: now,
      snapshotDateKey: localDateKey(),
      priceGuideTag: guide.remoteVersionTag,
    });
    await recordTodaySnapshot(liveRate);
    priceSyncStore.set({ running: false, lastError: null, manualFileSuggested: false });
    return { ok: true, value: { checkedCount: ids.all.size, pricedCount, eurPlnRate: liveRate } };
  } catch (e) {
    return { ok: false, error: e instanceof Error ? e.message : String(e) };
  }
}

/** checkAndSyncCardmarketPricesIfDue – syncs on schedule OR immediately if any mapped items are still unpriced. */
export async function checkAndSyncCardmarketPricesIfDue(now: number = Date.now()): Promise<PriceSyncResult | null> {
  try {
    const prefs = prefsStore.get();
    if (!prefs.databaseImported) return null;
    await healOwnedCardsMetadataFromCatalog();
    if (!isPriceSyncDue(prefs.lastPriceSyncAtMillis, now)) {
      if (await hasUnpricedMappedItems()) {
        return await syncCollectionPricesAndRecordSnapshot(true, { preferCache: true });
      }
      return null;
    }
    return await syncCollectionPricesAndRecordSnapshot(false);
  } catch (e) {
    console.warn('[checkAndSync]', e);
    return null;
  }
}

let autoSyncStop: (() => void) | null = null;
/**
 * Start automatic price checks: immediately, whenever the app becomes visible again, and every 15 min while
 * visible (each check only syncs when `isPriceSyncDue`). Idempotent; returns a stop function.
 */
export function startAutoPriceSync(): () => void {
  if (autoSyncStop) return autoSyncStop;
  const run = () => {
    void pullSyncMetaFromCacheIntoPrefs().then(() => checkAndSyncCardmarketPricesIfDue());
  };
  const onVisible = () => {
    if (typeof document === 'undefined' || document.visibilityState === 'visible') run();
  };
  const onSwMessage = (event: MessageEvent) => {
    const data = event.data as { type?: string; syncedAtMillis?: number; eurPlnRate?: number } | null;
    if (data?.type === 'PRICE_SYNC_COMPLETE') {
      void pullSyncMetaFromCacheIntoPrefs();
    }
  };
  if (typeof document !== 'undefined') document.addEventListener('visibilitychange', onVisible);
  if (typeof navigator !== 'undefined' && 'serviceWorker' in navigator) {
    navigator.serviceWorker.addEventListener('message', onSwMessage);
  }
  const unsubPrefs = prefsStore.subscribe(() => {
    void writeSyncMetaToCache();
  });
  void registerBackgroundPriceSync();
  const timer = setInterval(onVisible, Math.min(15 * 60 * 1000, PRICE_SYNC_INTERVAL_MS));
  run();
  autoSyncStop = () => {
    if (typeof document !== 'undefined') document.removeEventListener('visibilitychange', onVisible);
    if (typeof navigator !== 'undefined' && 'serviceWorker' in navigator) {
      navigator.serviceWorker.removeEventListener('message', onSwMessage);
    }
    unsubPrefs();
    clearInterval(timer);
    autoSyncStop = null;
  };
  return autoSyncStop;
}

/** Call once at app start: persistent storage request, snapshot, spotlight card and prefs healing. */
export async function initCore(): Promise<void> {
  try {
    await ensureStoragePersistence();
    const modules = await dao.queryInstalledModules();
    if (modules.length > 0 && !prefsStore.get().databaseImported) {
      applyInstalledModulesToPrefs(modules);
    }
    await ensureTodaySnapshotIfHasCards();
    await ensureEmptySpotlightCardPicked();
  } catch (e) {
    console.warn('[initCore]', e);
  }
}

// ───────────────────────── Healing ─────────────────────────

/** Re-link owned cards/sealed lacking a cardmarketProductId to catalog entries (by api id/name, set+number...). */
export async function healOwnedCardsMetadataFromCatalog(): Promise<void> {
  const seen = new Set<string>();
  const ownedWithoutProductId = (await dao.queryCollectionWithCards())
    .map((r) => r.card)
    .filter((c) => (seen.has(c.cardId) ? false : (seen.add(c.cardId), true)))
    .filter((c) => c.cardmarketProductId == null);
  const seenS = new Set<string>();
  const sealedWithoutProductId = (await dao.querySealedCollectionWithProducts())
    .map((r) => r.sealed)
    .filter((s) => (seenS.has(s.sealedId) ? false : (seenS.add(s.sealedId), true)))
    .filter((s) => s.cardmarketProductId == null);
  if (ownedWithoutProductId.length === 0 && sealedWithoutProductId.length === 0) return;

  const group = <T>(items: T[], key: (t: T) => string): Map<string, T[]> => {
    const m = new Map<string, T[]>();
    for (const i of items) {
      const k = key(i);
      const a = m.get(k);
      if (a) a.push(i);
      else m.set(k, [i]);
    }
    return m;
  };
  const stripZeros = (s: string) => s.trim().replace(/^0+/, '').toLowerCase();

  const cardMatches: [string, CardCatalogEntity][] = [];
  if (ownedWithoutProductId.length > 0) {
    const catalog = await dao.getAllCardsWithProductIdOnce();
    if (catalog.length > 0) {
      const byApiAndName = group(catalog, (c) => `${c.language.toLowerCase()}|${effectiveApiCardId(c).toLowerCase()}|${c.name.trim().toLowerCase()}`);
      const bySetNameAndNumber = group(catalog, (c) => `${c.language.toLowerCase()}|${c.setName.trim().toLowerCase()}|${stripZeros(c.localId)}|${c.name.trim().toLowerCase()}`);
      const bySetNameAndDisplay = group(catalog, (c) => `${c.language.toLowerCase()}|${c.setName.trim().toLowerCase()}|${c.displayNumber.trim().toLowerCase()}`);
      for (const old of ownedWithoutProductId) {
        const lang = old.language.toLowerCase();
        const nameKey = old.name.trim().toLowerCase();
        const apiKey = `${lang}|${effectiveApiCardId(old).toLowerCase()}|${nameKey}`;
        const setNumKey = `${lang}|${old.setName.trim().toLowerCase()}|${stripZeros(old.localId)}|${nameKey}`;
        const setDispKey = `${lang}|${old.setName.trim().toLowerCase()}|${old.displayNumber.trim().toLowerCase()}`;
        const match = byApiAndName.get(apiKey)?.[0] ?? bySetNameAndNumber.get(setNumKey)?.[0] ?? bySetNameAndDisplay.get(setDispKey)?.[0];
        if (match && match.cardmarketProductId != null) cardMatches.push([old.cardId, match]);
      }
    }
  }

  const sealedMatches: [string, SealedProductEntity][] = [];
  if (sealedWithoutProductId.length > 0) {
    const catalog = await dao.getAllSealedWithProductIdOnce();
    if (catalog.length > 0) {
      const bySetAndName = group(catalog, (s) => `${s.language.toLowerCase()}|${s.setCode.trim().toLowerCase()}|${s.name.trim().toLowerCase()}`);
      const byName = group(catalog, (s) => `${s.language.toLowerCase()}|${s.name.trim().toLowerCase()}`);
      for (const old of sealedWithoutProductId) {
        const lang = old.language.toLowerCase();
        const nameKey = old.name.trim().toLowerCase();
        const match = bySetAndName.get(`${lang}|${old.setCode.trim().toLowerCase()}|${nameKey}`)?.[0] ?? byName.get(`${lang}|${nameKey}`)?.[0];
        if (match && match.cardmarketProductId != null) sealedMatches.push([old.sealedId, match]);
      }
    }
  }
  if (cardMatches.length === 0 && sealedMatches.length === 0) return;

  await withTransaction(async () => {
    for (const [oldId, m] of cardMatches) {
      if (m.cardmarketProductId == null) continue;
      await dao.updateCardProductIdAndPricing(oldId, m.cardmarketProductId, {
        trendEur: m.trendEur,
        trendHoloEur: m.trendHoloEur,
        avg7Eur: m.avg7Eur,
        lowEur: m.lowEur,
        lowHoloEur: m.lowHoloEur,
        cardmarketUpdated: m.cardmarketUpdated,
        priceUpdatedAt: m.priceUpdatedAt,
      });
    }
    for (const [oldId, m] of sealedMatches) {
      if (m.cardmarketProductId == null) continue;
      await dao.updateSealedProductIdAndPricing(oldId, m.cardmarketProductId, {
        trendEur: m.trendEur,
        avg7Eur: m.avg7Eur,
        lowEur: m.lowEur,
        priceUpdatedAt: m.priceUpdatedAt,
      });
    }
  });
}

// ───────────────────────── Collection mutations ─────────────────────────

export async function addCardToCollection(
  card: CardCatalogEntity,
  variant: CardVariant,
  condition: CardCondition,
  quantity: number,
  purchasePricePln = 0,
): Promise<number> {
  await dao.upsertCard(card);
  const id = await dao.insertCollectionItem({
    cardId: card.cardId,
    variant,
    condition,
    quantity: Math.max(1, quantity),
    purchasePricePln: Math.max(0, purchasePricePln),
    addedAt: Date.now(),
  });
  spotlightStore.set(null);
  await recordTodaySnapshot();
  return id;
}

export async function updateCollectionEntry(
  entryId: number,
  variant: CardVariant,
  condition: CardCondition,
  quantity: number,
  purchasePricePln?: number | null,
): Promise<void> {
  const existing = await dao.getCollectionItemById(entryId);
  if (!existing) return;
  await dao.updateCollectionItem({
    ...existing,
    variant,
    condition,
    quantity: Math.max(1, quantity),
    purchasePricePln: Math.max(0, purchasePricePln ?? existing.purchasePricePln),
  });
  await recordTodaySnapshot();
}

export async function deleteCollectionEntry(entryId: number): Promise<void> {
  await dao.deleteCollectionItemById(entryId);
  await recordTodaySnapshot();
  if ((await dao.getOwnedCardIds()).length === 0) await resetSpotlight();
}

export async function addSealedToCollection(
  sealed: SealedProductEntity,
  condition: CardCondition,
  quantity: number,
  purchasePricePln = 0,
): Promise<number> {
  await dao.upsertSealedProduct(sealed);
  const id = await dao.insertSealedCollectionItem({
    sealedId: sealed.sealedId,
    condition,
    quantity: Math.max(1, quantity),
    purchasePricePln: Math.max(0, purchasePricePln),
    addedAt: Date.now(),
  });
  await recordTodaySnapshot();
  return id;
}

export async function updateSealedCollectionEntry(
  entryId: number,
  condition: CardCondition,
  quantity: number,
  purchasePricePln?: number | null,
): Promise<void> {
  const existing = await dao.getSealedCollectionItemById(entryId);
  if (!existing) return;
  await dao.updateSealedCollectionItem({
    ...existing,
    condition,
    quantity: Math.max(1, quantity),
    purchasePricePln: Math.max(0, purchasePricePln ?? existing.purchasePricePln),
  });
  await recordTodaySnapshot();
}

export async function deleteSealedCollectionEntry(entryId: number): Promise<void> {
  await dao.deleteSealedCollectionItemById(entryId);
  await recordTodaySnapshot();
}

/** Remove ALL collection items (cards + sealed) and snapshots. */
export async function clearCollection(): Promise<void> {
  await withTransaction(async () => {
    await dao.clearCollection();
    await dao.clearSealedCollection();
    await dao.clearSnapshots();
  });
  await resetSpotlight();
}

// ───────────────────────── Custom cards, products & sets ─────────────────────────

async function saveCustomImageBlob(id: string, file: Blob): Promise<string> {
  const path = `custom/${id}`;
  await db.media.put({ path, moduleId: '__custom__', blob: file });
  clearImageCache();
  return path;
}

export interface CustomCardInput {
  name: string;
  setName: string;
  number: string;
  imageFile: Blob | null;
  cardmarketId: number | null;
  manualPricePln: number | null;
  purchasePricePln: number | null;
  language: string;
  variant: CardVariant;
  rarity: string;
}

export interface CustomProductInput {
  name: string;
  setName: string;
  imageFile: Blob | null;
  cardmarketId: number | null;
  manualPricePln: number | null;
  purchasePricePln: number | null;
  language: string;
}

export async function addCustomCardToCollection(input: CustomCardInput): Promise<Result<CardCatalogEntity>> {
  try {
    const cleanName = input.name.trim();
    if (!cleanName) return fail('Podaj nazwę karty.');
    const cleanSetName = input.setName.trim() || 'Custom';
    const cleanLang = normalizeCustomLang(input.language);
    const cleanRarity = input.rarity.trim() || 'Custom';
    const cardId = `custom_${Date.now()}_${Math.random().toString(36).slice(2, 8)}`;
    const imageUrl = input.imageFile ? await saveCustomImageBlob(cardId, input.imageFile) : null;
    const parts = importer.parseCardNumber(input.number, 0);

    const entity: CardCatalogEntity = {
      cardId,
      setId: 'CUSTOM',
      setName: cleanSetName,
      localId: parts.localId,
      setCardCount: parts.setCardCount,
      displayNumber: parts.displayNumber,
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
      manualPricePln: input.manualPricePln != null && input.manualPricePln > 0 ? input.manualPricePln : null,
      language: cleanLang,
      apiCardId: cardId,
      cardmarketProductId: input.cardmarketId != null && input.cardmarketId > 0 ? input.cardmarketId : null,
    };

    await dao.upsertCard(entity);
    await dao.insertCollectionItem({
      cardId: entity.cardId,
      variant: input.variant,
      condition: 'NM',
      quantity: 1,
      purchasePricePln: Math.max(0, input.purchasePricePln ?? 0),
      addedAt: Date.now(),
    });
    const finalEntity =
      entity.cardmarketProductId != null ? await refreshPriceForCard(entity, true) : entity;
    await recordTodaySnapshot();
    spotlightStore.set(null);
    return ok(finalEntity);
  } catch (e) {
    return fail(e);
  }
}

export async function updateCustomCard(
  existingCard: CardCatalogEntity,
  input: Omit<CustomCardInput, 'purchasePricePln' | 'variant'>,
): Promise<Result<CardCatalogEntity>> {
  try {
    const cleanName = input.name.trim();
    if (!cleanName) return fail('Podaj nazwę karty.');
    const cleanSetName = input.setName.trim() || 'Custom';
    const cleanLang = normalizeCustomLang(input.language);
    const cleanRarity = input.rarity.trim() || 'Custom';
    const imageUrl = input.imageFile
      ? await saveCustomImageBlob(existingCard.cardId, input.imageFile)
      : existingCard.imageUrl;
    const parts = importer.parseCardNumber(input.number, 0);

    const updated: CardCatalogEntity = {
      ...existingCard,
      name: cleanName,
      setName: cleanSetName,
      localId: parts.localId,
      setCardCount: parts.setCardCount,
      displayNumber: parts.displayNumber,
      rarity: cleanRarity,
      imageUrl,
      language: cleanLang,
      cardmarketProductId: input.cardmarketId != null && input.cardmarketId > 0 ? input.cardmarketId : null,
      manualPricePln: input.manualPricePln != null && input.manualPricePln > 0 ? input.manualPricePln : null,
    };
    await dao.upsertCard(updated);
    const finalEntity =
      updated.cardmarketProductId != null && updated.cardmarketProductId !== existingCard.cardmarketProductId
        ? await refreshPriceForCard(updated, true)
        : updated;
    await recordTodaySnapshot();
    return ok(finalEntity);
  } catch (e) {
    return fail(e);
  }
}

export async function addCustomProductToCollection(
  input: CustomProductInput,
): Promise<Result<SealedProductEntity>> {
  try {
    const cleanName = input.name.trim();
    if (!cleanName) return fail('Podaj nazwę produktu.');
    const cleanSetName = input.setName.trim() || 'Custom';
    const cleanLang = normalizeCustomLang(input.language);
    const sealedId = `custom_sealed_${Date.now()}_${Math.random().toString(36).slice(2, 8)}`;
    const imageUrl = input.imageFile ? await saveCustomImageBlob(sealedId, input.imageFile) : null;

    const entity: SealedProductEntity = {
      sealedId,
      setId: 'CUSTOM',
      setName: cleanSetName,
      setCode: 'CUSTOM',
      name: cleanName,
      imageUrl,
      manualPricePln: input.manualPricePln != null && input.manualPricePln > 0 ? input.manualPricePln : null,
      language: cleanLang,
      cardmarketProductId: input.cardmarketId != null && input.cardmarketId > 0 ? input.cardmarketId : null,
      trendEur: null,
      avg7Eur: null,
      lowEur: null,
      priceUpdatedAt: 0,
    };
    await dao.upsertSealedProduct(entity);
    await dao.insertSealedCollectionItem({
      sealedId: entity.sealedId,
      condition: 'NM',
      quantity: 1,
      purchasePricePln: Math.max(0, input.purchasePricePln ?? 0),
      addedAt: Date.now(),
    });
    const finalEntity =
      entity.cardmarketProductId != null ? await refreshPriceForSealed(entity, true) : entity;
    await recordTodaySnapshot();
    return ok(finalEntity);
  } catch (e) {
    return fail(e);
  }
}

export async function updateCustomProduct(
  existingSealed: SealedProductEntity,
  input: Omit<CustomProductInput, 'purchasePricePln'>,
): Promise<Result<SealedProductEntity>> {
  try {
    const cleanName = input.name.trim();
    if (!cleanName) return fail('Podaj nazwę produktu.');
    const cleanSetName = input.setName.trim() || 'Custom';
    const cleanLang = normalizeCustomLang(input.language);
    const imageUrl = input.imageFile
      ? await saveCustomImageBlob(existingSealed.sealedId, input.imageFile)
      : existingSealed.imageUrl;

    const updated: SealedProductEntity = {
      ...existingSealed,
      name: cleanName,
      setName: cleanSetName,
      imageUrl,
      language: cleanLang,
      cardmarketProductId: input.cardmarketId != null && input.cardmarketId > 0 ? input.cardmarketId : null,
      manualPricePln: input.manualPricePln != null && input.manualPricePln > 0 ? input.manualPricePln : null,
    };
    await dao.upsertSealedProduct(updated);
    const finalEntity =
      updated.cardmarketProductId != null && updated.cardmarketProductId !== existingSealed.cardmarketProductId
        ? await refreshPriceForSealed(updated, true)
        : updated;
    await recordTodaySnapshot();
    return ok(finalEntity);
  } catch (e) {
    return fail(e);
  }
}

export async function updateCustomSet(oldName: string, newName: string, newLanguage: string): Promise<void> {
  const cleanOld = oldName.trim();
  const cleanNew = newName.trim();
  if (!cleanOld || !cleanNew) return;
  const cleanLang = normalizeCustomLang(newLanguage);
  updateCustomSetPref(cleanOld, cleanNew, cleanLang);
  await dao.updateCustomCardsSetMeta(cleanOld, cleanNew, cleanLang);
  await dao.updateCustomSealedSetMeta(cleanOld, cleanNew, cleanLang);
}

// ───────────────────────── Snapshots ─────────────────────────

export async function deleteSnapshot(dateKey: string): Promise<void> {
  if (dateKey === localDateKey()) return;
  await dao.deleteSnapshotByDateKey(dateKey);
}

export async function ensureTodaySnapshotIfHasCards(): Promise<void> {
  if ((await dao.getOwnedCardIds()).length > 0) await recordTodaySnapshot();
}

/** Upsert today's portfolio snapshot using user's configured priceMetricMode. */
export async function recordTodaySnapshot(overrideRate?: number | null): Promise<void> {
  const items = await queryCollectionRows();
  const sealedItems = await querySealedCollectionRows();
  if (items.length === 0 && sealedItems.length === 0 && (await dao.queryAllSnapshots()).length === 0) return;
  const prefs = prefsStore.get();
  const eurPlnRate = overrideRate ?? (prefs.eurPlnRate >= 2.5 && prefs.eurPlnRate <= 8.0 ? prefs.eurPlnRate : 4.3);
  const priceType = parseCardmarketPriceType(prefs.priceMetricMode);
  const summary = buildPortfolioSummary(items, sealedItems, eurPlnRate, priceType);
  await dao.upsertSnapshot({
    dateKey: localDateKey(),
    totalValuePln: summary.totalValuePln,
    totalValueEur: summary.totalValueEur,
    totalCostPln: summary.totalCostPln,
    eurPlnRate,
    totalCardsCount: summary.totalCopies + summary.sealedCopies,
    recordedAt: Date.now(),
  });
}

// ───────────────────────── Backup (schemaVersion 4: no images, includes customSets & prefs) ─────────────────────────

/** Build the backup payload (compatible with Android v1.6.2 schemaVersion 4). */
export async function buildBackupPayload(): Promise<BackupPayloadDto> {
  const prefs = prefsStore.get();
  const items = await queryCollectionRows();
  const sealedItems = await querySealedCollectionRows();
  const snapshots = await dao.queryAllSnapshots();
  return {
    schemaVersion: 4,
    app: 'PokeVault',
    exportedAt: Date.now(),
    eurPlnRate: prefs.eurPlnRate,
    items: items.map(({ item, card }) => ({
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
    sealedItems: sealedItems.map(({ item, sealed }) => ({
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
    snapshots: snapshots.map((s) => ({ ...s })),
    customSets: prefs.customSets.map((cs) => ({ name: cs.name, language: cs.language })),
    preferences: {
      enabledLanguages: [...prefs.enabledLanguages],
      eurPlnRate: prefs.eurPlnRate,
      dailyPriceSnapshotsEnabled: prefs.dailyPriceSnapshotsEnabled,
      hiddenSetIds: [...prefs.hiddenSetIds],
      customRarityOrder: [...prefs.customRarityOrder],
      defaultCollectionSort: prefs.defaultCollectionSort,
      defaultCollectionSealedSort: prefs.defaultCollectionSealedSort,
      defaultSetCardsSort: prefs.defaultSetCardsSort,
      defaultSetSealedSort: prefs.defaultSetSealedSort,
      hideUnmappedSealed: prefs.hideUnmappedSealed,
      priceMetricMode: prefs.priceMetricMode,
    },
  };
}

/** Serialise backup JSON (no download). Returns the text and the number of exported collection rows. */
export async function exportBackupJson(): Promise<{ json: string; count: number; filename: string }> {
  const payload = await buildBackupPayload();
  return {
    json: serializeBackup(payload),
    count: payload.items.length + payload.sealedItems.length,
    filename: backupFileName(),
  };
}

/** Export backup and trigger a browser download. Resolves with the exported item count. */
export async function downloadBackup(): Promise<Result<number>> {
  try {
    const { json, count, filename } = await exportBackupJson();
    downloadTextFile(filename, json);
    return ok(count);
  } catch (e) {
    return fail(e);
  }
}

const isResolvableImage = (p: string | null | undefined): boolean =>
  !!p && (p.startsWith('modules/') || p.startsWith('custom/') || /^https?:/i.test(p));

/** Import backup JSON text. Prevents JP card duplicates, preserves images, restores customSets & prefs. */
export async function importBackupJson(json: string, replaceExisting: boolean): Promise<Result<number>> {
  try {
    const parsed = deserializeBackup(json);
    if (!parsed) return fail('Nieprawidłowy format pliku JSON PokéVault.');
    const validItems = parsed.items.filter((i) => i.cardId.startsWith('custom_') || notChinese(i.language));
    const validSealed = parsed.sealedItems.filter((i) => i.sealedId.startsWith('custom_sealed_') || notChinese(i.language));
    let imported = 0;

    await withTransaction(async () => {
      if (replaceExisting) {
        await dao.clearCollection();
        await dao.clearSealedCollection();
        await dao.clearSnapshots();
      }

      // Build existing lookup indexes to avoid duplicating JP/namespaced cards without images
      const existingCardsById = new Map(
        (await dao.getCardsByIdsOnce([...new Set(validItems.map((i) => i.cardId))])).map((c) => [c.cardId, c]),
      );
      const catalogWithPid = validItems.some((i) => !i.cardId.startsWith('custom_'))
        ? await dao.getAllCardsWithProductIdOnce()
        : [];
      const byPid = new Map<number, CardCatalogEntity[]>();
      const byLangApiName = new Map<string, CardCatalogEntity[]>();
      const byLangSetNumName = new Map<string, CardCatalogEntity[]>();
      const push = <K>(m: Map<K, CardCatalogEntity[]>, k: K, v: CardCatalogEntity) => {
        const a = m.get(k);
        if (a) a.push(v);
        else m.set(k, [v]);
      };
      for (const c of catalogWithPid) {
        if (c.cardmarketProductId != null) push(byPid, c.cardmarketProductId, c);
        const lang = c.language.toLowerCase();
        const nameKey = c.name.trim().toLowerCase();
        push(byLangApiName, `${lang}|${effectiveApiCardId(c).toLowerCase()}|${nameKey}`, c);
        push(
          byLangSetNumName,
          `${lang}|${c.setName.trim().toLowerCase()}|${c.localId.trim().replace(/^0+/, '').toLowerCase()}|${nameKey}`,
          c,
        );
      }

      const resolvedCardIds = new Map<string, string>();
      const cardsToUpsert = new Map<string, CardCatalogEntity>();

      for (const d of validItems) {
        const isCustom = d.cardId.startsWith('custom_');
        const exact = existingCardsById.get(d.cardId);
        let matched: CardCatalogEntity | undefined;
        if (isCustom) {
          matched = exact;
        } else if (exact && isResolvableImage(exact.imageUrl)) {
          matched = exact;
        } else {
          const lang = (d.language || 'en').toLowerCase();
          const apiKey = `${lang}|${(d.apiCardId || d.cardId).toLowerCase()}|${d.name.trim().toLowerCase()}`;
          const numKey = `${lang}|${d.setName.trim().toLowerCase()}|${d.localId.trim().replace(/^0+/, '').toLowerCase()}|${d.name.trim().toLowerCase()}`;
          const pidCandidates = d.cardmarketProductId != null && d.cardmarketProductId > 0 ? byPid.get(d.cardmarketProductId) : undefined;
          matched =
            pidCandidates?.find((c) => c.language.toLowerCase() === lang && isResolvableImage(c.imageUrl)) ??
            pidCandidates?.find((c) => isResolvableImage(c.imageUrl)) ??
            byLangApiName.get(apiKey)?.find((c) => isResolvableImage(c.imageUrl)) ??
            byLangSetNumName.get(numKey)?.find((c) => isResolvableImage(c.imageUrl)) ??
            exact;
        }

        if (matched && !isCustom) {
          resolvedCardIds.set(d.cardId, matched.cardId);
          const backupManual = d.manualPricePln != null && d.manualPricePln > 0 ? d.manualPricePln : null;
          if (backupManual != null && matched.manualPricePln !== backupManual) {
            cardsToUpsert.set(matched.cardId, { ...matched, manualPricePln: backupManual });
          }
        } else {
          const e = backupItemToCatalogEntity(d);
          const keptImg = exact && isResolvableImage(exact.imageUrl) ? exact.imageUrl : isResolvableImage(e.imageUrl) ? e.imageUrl : null;
          cardsToUpsert.set(e.cardId, { ...e, imageUrl: keptImg });
          resolvedCardIds.set(d.cardId, e.cardId);
        }
      }
      if (cardsToUpsert.size > 0) await dao.upsertCards([...cardsToUpsert.values()]);

      const seenCardEntries = new Set<string>();
      const collectionItems = [];
      for (const d of validItems) {
        const mapped = backupItemToCollectionEntity(d);
        mapped.cardId = resolvedCardIds.get(d.cardId) ?? d.cardId;
        const k = `${mapped.cardId}|${mapped.variant}|${mapped.addedAt}`;
        if (seenCardEntries.has(k)) continue;
        seenCardEntries.add(k);
        collectionItems.push(mapped);
      }
      if (collectionItems.length > 0) await dao.insertCollectionItems(collectionItems);

      // Sealed / products dedupe
      const existingSealedById = new Map(
        (await dao.getSealedByIdsOnce([...new Set(validSealed.map((s) => s.sealedId))])).map((s) => [s.sealedId, s]),
      );
      const sealedWithPid = validSealed.some((s) => !s.sealedId.startsWith('custom_sealed_'))
        ? await dao.getAllSealedWithProductIdOnce()
        : [];
      const sealedByPid = new Map<number, SealedProductEntity[]>();
      const sealedByLangSetName = new Map<string, SealedProductEntity[]>();
      for (const s of sealedWithPid) {
        if (s.cardmarketProductId != null) {
          const a = sealedByPid.get(s.cardmarketProductId);
          if (a) a.push(s);
          else sealedByPid.set(s.cardmarketProductId, [s]);
        }
        const k = `${s.language.toLowerCase()}|${s.setName.trim().toLowerCase()}|${s.name.trim().toLowerCase()}`;
        const a2 = sealedByLangSetName.get(k);
        if (a2) a2.push(s);
        else sealedByLangSetName.set(k, [s]);
      }

      const resolvedSealedIds = new Map<string, string>();
      const sealedToUpsert = new Map<string, SealedProductEntity>();
      for (const d of validSealed) {
        const isCustom = d.sealedId.startsWith('custom_sealed_');
        const exact = existingSealedById.get(d.sealedId);
        let matched: SealedProductEntity | undefined;
        if (isCustom) {
          matched = exact;
        } else if (exact && isResolvableImage(exact.imageUrl)) {
          matched = exact;
        } else {
          const lang = (d.language || 'en').toLowerCase();
          const pidCandidates = d.cardmarketProductId != null && d.cardmarketProductId > 0 ? sealedByPid.get(d.cardmarketProductId) : undefined;
          matched =
            pidCandidates?.find((s) => isResolvableImage(s.imageUrl)) ??
            sealedByLangSetName
              .get(`${lang}|${d.setName.trim().toLowerCase()}|${d.name.trim().toLowerCase()}`)
              ?.find((s) => isResolvableImage(s.imageUrl)) ??
            exact;
        }

        if (matched && !isCustom) {
          resolvedSealedIds.set(d.sealedId, matched.sealedId);
          const backupManual = d.manualPricePln != null && d.manualPricePln > 0 ? d.manualPricePln : null;
          if (backupManual != null && matched.manualPricePln !== backupManual) {
            sealedToUpsert.set(matched.sealedId, { ...matched, manualPricePln: backupManual });
          }
        } else {
          const e = backupSealedToProductEntity(d);
          const keptImg = exact && isResolvableImage(exact.imageUrl) ? exact.imageUrl : isResolvableImage(e.imageUrl) ? e.imageUrl : null;
          sealedToUpsert.set(e.sealedId, { ...e, imageUrl: keptImg });
          resolvedSealedIds.set(d.sealedId, e.sealedId);
        }
      }
      if (sealedToUpsert.size > 0) await dao.upsertSealedProducts([...sealedToUpsert.values()]);

      const seenSealedEntries = new Set<string>();
      const sealedCollectionItems = [];
      for (const d of validSealed) {
        const mapped = backupSealedToCollectionEntity(d);
        mapped.sealedId = resolvedSealedIds.get(d.sealedId) ?? d.sealedId;
        const k = `${mapped.sealedId}|${mapped.condition}|${mapped.addedAt}`;
        if (seenSealedEntries.has(k)) continue;
        seenSealedEntries.add(k);
        sealedCollectionItems.push(mapped);
      }
      for (const item of sealedCollectionItems) await dao.insertSealedCollectionItem(item);

      const snaps = parsed.snapshots.map(backupSnapshotToEntity);
      if (snaps.length > 0) await dao.upsertSnapshots(snaps);
      imported = collectionItems.length + sealedCollectionItems.length;
    });

    // Restore preferences & custom sets
    const bp = parsed.preferences;
    const restoredLangs = bp?.enabledLanguages
      ?.filter((x): x is CardLanguage => (CARD_LANGUAGES as string[]).includes(x));
    const restoredCustomSets = (parsed.customSets ?? []).map((cs) => ({
      name: cs.name.trim(),
      language: normalizeCustomLang(cs.language),
    }));
    if (bp || restoredCustomSets.length > 0) {
      restorePrefsFromBackup({
        enabledLanguages: restoredLangs && restoredLangs.length > 0 ? restoredLangs : null,
        eurPlnRate: bp?.eurPlnRate ?? parsed.eurPlnRate,
        dailyPriceSnapshotsEnabled: bp?.dailyPriceSnapshotsEnabled ?? null,
        hiddenSetIds: bp?.hiddenSetIds ?? null,
        customRarityOrder: bp?.customRarityOrder ?? null,
        defaultCollectionSort: bp?.defaultCollectionSort ?? null,
        defaultCollectionSealedSort: bp?.defaultCollectionSealedSort ?? null,
        defaultSetCardsSort: bp?.defaultSetCardsSort ?? null,
        defaultSetSealedSort: bp?.defaultSetSealedSort ?? null,
        hideUnmappedSealed: bp?.hideUnmappedSealed ?? null,
        priceMetricMode: bp?.priceMetricMode ?? null,
        customSets: restoredCustomSets,
        replaceExisting,
      });
    }

    await healOwnedCardsMetadataFromCatalog();
    await recordTodaySnapshot();
    spotlightStore.set(null);
    return ok(imported);
  } catch (e) {
    return fail(e);
  }
}

/** Import from a File chosen with `<input type="file" accept=".json,application/json">`. */
export async function importBackupFromFile(file: Blob, replaceExisting: boolean): Promise<Result<number>> {
  try {
    return await importBackupJson(await readFileAsText(file), replaceExisting);
  } catch {
    return fail('Nie udało się odczytać wybranego pliku.');
  }
}

