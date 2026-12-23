/**
 * Dexie database + DAO functions (port of PokeVaultDatabase.kt / Daos.kt).
 * Tables keep the Room names. `card_visual_hashes` is intentionally omitted (scanner removed).
 * Plus: `installed_modules` (module meta) and `media` (image Blobs).
 *
 * Note: Room had ON DELETE CASCADE FKs; here cascade is done manually where needed.
 */
import Dexie, { type Table } from 'dexie';
import type {
  CardCatalogEntity,
  CollectionItemEntity,
  CollectionItemWithCard,
  InstalledModuleMeta,
  MediaRecord,
  PortfolioSnapshotEntity,
  RemoteCacheRecord,
  SealedCollectionItemEntity,
  SealedCollectionItemWithProduct,
  SealedProductEntity,
  SetEntity,
  SetOwnedCountTuple,
} from './types';
import { buildCardSearchQueryParts, cmpStr, isChineseLanguage, isPhysicalSet } from './models';

export class PokeVaultDatabase extends Dexie {
  sets_cache!: Table<SetEntity, string>;
  cards_catalog!: Table<CardCatalogEntity, string>;
  collection_items!: Table<CollectionItemEntity, number>;
  portfolio_snapshots!: Table<PortfolioSnapshotEntity, string>;
  sealed_products!: Table<SealedProductEntity, string>;
  sealed_collection_items!: Table<SealedCollectionItemEntity, number>;
  installed_modules!: Table<InstalledModuleMeta, string>;
  media!: Table<MediaRecord, string>;
  remote_cache!: Table<RemoteCacheRecord, string>;

  constructor(name = 'pokevault') {
    super(name);
    this.version(1).stores({
      sets_cache: 'setId, language',
      cards_catalog: 'cardId, setId, name, localId, displayNumber, language, cardmarketProductId',
      collection_items: '++id, cardId',
      portfolio_snapshots: 'dateKey',
      sealed_products: 'sealedId, setId, name, setCode, cardmarketProductId',
      sealed_collection_items: '++id, sealedId',
      installed_modules: 'moduleId',
      media: 'path, moduleId',
    });
    this.version(2).stores({
      sets_cache: 'setId, language',
      cards_catalog: 'cardId, setId, name, localId, displayNumber, language, cardmarketProductId',
      collection_items: '++id, cardId',
      portfolio_snapshots: 'dateKey',
      sealed_products: 'sealedId, setId, name, setCode, cardmarketProductId',
      sealed_collection_items: '++id, sealedId',
      installed_modules: 'moduleId',
      media: 'path, moduleId',
      remote_cache: 'key',
    });
  }
}

export const db = new PokeVaultDatabase();

/** Items per bulk operation (Android used 450 for SQLite variable limits; here just keeps tx small). */
export const BATCH_SIZE = 450;
export function chunked<T>(arr: T[], size = BATCH_SIZE): T[][] {
  const out: T[][] = [];
  for (let i = 0; i < arr.length; i += size) out.push(arr.slice(i, i + size));
  return out;
}

const ALL_TABLES = () => [
  db.sets_cache,
  db.cards_catalog,
  db.collection_items,
  db.portfolio_snapshots,
  db.sealed_products,
  db.sealed_collection_items,
  db.installed_modules,
  db.media,
];
/** Run `fn` inside one read/write transaction over every table (Room `withTransaction`). */
export function withTransaction<T>(fn: () => Promise<T>): Promise<T> {
  return db.transaction('rw', ALL_TABLES(), fn);
}

// ───────────────────────── Sets ─────────────────────────

/** SetDao.observeAllSets (all, ordered). */
export async function queryAllSets(): Promise<SetEntity[]> {
  const all = await db.sets_cache.toArray();
  const emptyDate = (s: SetEntity) => (s.releaseDate == null || s.releaseDate === '' ? 1 : 0);
  return all.sort(
    (a, b) =>
      emptyDate(a) - emptyDate(b) ||
      cmpStr(b.releaseDate ?? '', a.releaseDate ?? '') ||
      cmpStr(a.name, b.name),
  );
}
/** Repository.observeSets: physical sets only, no Chinese. */
export async function queryPhysicalSets(): Promise<SetEntity[]> {
  return (await queryAllSets()).filter((s) => isPhysicalSet(s) && !isChineseLanguage(s.language));
}
export const querySetCount = (): Promise<number> => db.sets_cache.count();
export const getAllSetsOnce = (): Promise<SetEntity[]> => db.sets_cache.toArray();
export const getAllSetIdsOnce = async (): Promise<string[]> =>
  (await db.sets_cache.toArray()).map((s) => s.setId);
export const getSetsByApiLanguageOnce = (language: string): Promise<SetEntity[]> =>
  db.sets_cache.where('language').equals(language).toArray();
export const upsertSets = (sets: SetEntity[]): Promise<unknown> => db.sets_cache.bulkPut(sets);
export const deleteSetsByIds = (ids: string[]): Promise<void> => db.sets_cache.bulkDelete(ids);
export const clearSets = (): Promise<void> => db.sets_cache.clear();

// ───────────────────────── Cards ─────────────────────────

const lc = (s: string): string => s.toLowerCase();

/** CardCatalogDao.searchCards (LIMIT 600, same ranking). `query` etc. come from buildCardSearchQueryParts. */
export async function searchCards(p: {
  query: string;
  setId?: string | null;
  languages?: string[];
  altQuery?: string;
  localOnly?: string;
  altLocalOnly?: string;
}): Promise<CardCatalogEntity[]> {
  const languages = p.languages ?? ['en'];
  const setId = p.setId ?? null;
  const q = lc(p.query);
  const alt = lc(p.altQuery ?? '');
  const localOnly = lc(p.localOnly ?? '');
  const altLocalOnly = lc(p.altLocalOnly ?? '');
  const rows = await db.cards_catalog.where('language').anyOf(languages).toArray();
  const matches: CardCatalogEntity[] = [];
  for (const c of rows) {
    if (setId != null && c.setId !== setId) continue;
    const name = lc(c.name);
    const disp = lc(c.displayNumber);
    const local = lc(c.localId);
    let ok =
      q === '' ||
      name.includes(q) ||
      disp.includes(q) ||
      local.includes(q) ||
      lc(c.apiCardId).includes(q) ||
      (alt !== '' && (disp.includes(alt) || local === alt)) ||
      (localOnly !== '' &&
        c.setCardCount === 0 &&
        (local === localOnly || (altLocalOnly !== '' && local === altLocalOnly)));
    if (!ok) continue;
    matches.push(c);
  }
  const rank = (c: CardCatalogEntity): number => {
    const name = lc(c.name);
    const disp = lc(c.displayNumber);
    const local = lc(c.localId);
    if (disp === q) return 0;
    if (alt !== '' && disp === alt) return 0;
    if (local === q) return 1;
    if (alt !== '' && local === alt) return 1;
    if (name === q) return 1;
    if (name.startsWith(q)) return 2;
    return 3;
  };
  const ranked = matches.map((c) => ({ c, r: rank(c) }));
  ranked.sort(
    (a, b) =>
      a.r - b.r ||
      cmpStr(a.c.setName, b.c.setName) ||
      a.c.localId.length - b.c.localId.length ||
      cmpStr(a.c.localId, b.c.localId),
  );
  return ranked.slice(0, 600).map((x) => x.c);
}

export function searchCardsRaw(rawQuery: string, setId: string | null, languages: string[]): Promise<CardCatalogEntity[]> {
  const parts = buildCardSearchQueryParts(rawQuery);
  return searchCards({ ...parts, setId, languages });
}

export const getAllCardIdsOnce = async (): Promise<string[]> =>
  (await db.cards_catalog.toArray()).map((c) => c.cardId);
export const getCardsByIdsOnce = async (ids: string[]): Promise<CardCatalogEntity[]> =>
  (await db.cards_catalog.bulkGet(ids)).filter((c): c is CardCatalogEntity => !!c);
export const getCardById = (id: string): Promise<CardCatalogEntity | undefined> => db.cards_catalog.get(id);
export const getCardsBySetIdOnce = (setId: string): Promise<CardCatalogEntity[]> =>
  db.cards_catalog.where('setId').equals(setId).toArray();
export async function getCardIdsBySetIdsOnce(setIds: string[]): Promise<string[]> {
  const out: string[] = [];
  for (const sid of setIds) {
    const rows = await db.cards_catalog.where('setId').equals(sid).toArray();
    for (const r of rows) out.push(r.cardId);
  }
  return out;
}
/** CardCatalogDao.observeCardsBySetId ordering: LENGTH(localId), localId */
export async function queryCardsBySetId(setId: string): Promise<CardCatalogEntity[]> {
  const rows = await getCardsBySetIdOnce(setId);
  return rows.sort((a, b) => a.localId.length - b.localId.length || cmpStr(a.localId, b.localId));
}
export const upsertCards = (cards: CardCatalogEntity[]): Promise<unknown> => db.cards_catalog.bulkPut(cards);
export const upsertCard = (card: CardCatalogEntity): Promise<unknown> => db.cards_catalog.put(card);

export type PricingFields = Pick<
  CardCatalogEntity,
  'trendEur' | 'trendHoloEur' | 'avg7Eur' | 'lowEur' | 'lowHoloEur' | 'cardmarketUpdated' | 'priceUpdatedAt'
>;

export const updateCardPricing = (cardId: string, p: PricingFields): Promise<number> =>
  db.cards_catalog.where('cardId').equals(cardId).modify({ ...p });
export const updateCardManualPricePln = (cardId: string, manualPricePln: number | null): Promise<number> =>
  db.cards_catalog.where('cardId').equals(cardId).modify({ manualPricePln });

export async function updateCustomCardsSetMeta(
  oldSetName: string,
  newSetName: string,
  newLanguage: string,
): Promise<number> {
  const oldLower = oldSetName.trim().toLowerCase();
  return db.cards_catalog
    .filter((c) => c.cardId.startsWith('custom_') && c.setName.trim().toLowerCase() === oldLower)
    .modify({ setName: newSetName.trim(), language: newLanguage });
}

async function ownedCardIdSet(): Promise<Set<string>> {
  return new Set((await db.collection_items.toArray()).map((i) => i.cardId));
}
async function ownedSealedIdSet(): Promise<Set<string>> {
  return new Set((await db.sealed_collection_items.toArray()).map((i) => i.sealedId));
}
/** DELETE ... WHERE cardId IN (...) AND cardId NOT IN (owned) */
export async function deleteUnownedCardsByIds(ids: string[]): Promise<void> {
  const owned = await ownedCardIdSet();
  await db.cards_catalog.bulkDelete(ids.filter((id) => !owned.has(id)));
}
export const clearCatalog = (): Promise<void> => db.cards_catalog.clear();
export async function queryDistinctRarities(): Promise<string[]> {
  const set = new Set<string>();
  const rows = await db.cards_catalog.toArray();
  for (const c of rows) {
    if (c.rarity !== '') set.add(c.rarity);
  }
  return [...set];
}
export async function getAllCardmarketProductIdsOnce(): Promise<number[]> {
  const set = new Set<number>();
  const rows = await db.cards_catalog.toArray();
  for (const c of rows) {
    if (c.cardmarketProductId != null) set.add(c.cardmarketProductId);
  }
  return [...set];
}
export const getAllCardsWithProductIdOnce = (): Promise<CardCatalogEntity[]> =>
  db.cards_catalog.filter((c) => c.cardmarketProductId != null).toArray();

/** updateCardProductIdAndPricing: COALESCE semantics, priceUpdatedAt only grows. */
export async function updateCardProductIdAndPricing(
  cardId: string,
  productId: number,
  p: PricingFields,
): Promise<void> {
  await db.cards_catalog.where('cardId').equals(cardId).modify((c) => {
    c.cardmarketProductId = productId;
    c.trendEur = p.trendEur ?? c.trendEur;
    c.trendHoloEur = p.trendHoloEur ?? c.trendHoloEur;
    c.avg7Eur = p.avg7Eur ?? c.avg7Eur;
    c.lowEur = p.lowEur ?? c.lowEur;
    c.lowHoloEur = p.lowHoloEur ?? c.lowHoloEur;
    c.cardmarketUpdated = p.cardmarketUpdated ?? c.cardmarketUpdated;
    c.priceUpdatedAt = p.priceUpdatedAt > c.priceUpdatedAt ? p.priceUpdatedAt : c.priceUpdatedAt;
  });
}
/** updateCardPricingByProductId: plain overwrite of all pricing fields. */
export const updateCardPricingByProductId = (productId: number, p: PricingFields): Promise<number> =>
  db.cards_catalog.where('cardmarketProductId').equals(productId).modify({ ...p });

// ───────────────────────── Collection ─────────────────────────

export async function queryCollectionWithCards(): Promise<CollectionItemWithCard[]> {
  const items = await db.collection_items.toArray();
  const cards = await db.cards_catalog.bulkGet([...new Set(items.map((i) => i.cardId))]);
  const byId = new Map<string, CardCatalogEntity>();
  for (const c of cards) if (c) byId.set(c.cardId, c);
  const rows: CollectionItemWithCard[] = [];
  for (const item of items) {
    const card = byId.get(item.cardId);
    if (card) rows.push({ item, card });
  }
  return rows.sort((a, b) => b.item.addedAt - a.item.addedAt);
}
export const getCollectionWithCardsOnce = queryCollectionWithCards;

function uniqueKeyOf(c: CardCatalogEntity): string {
  const d = c.displayNumber;
  if (d !== '' && d !== '—') return d.trim().toLowerCase();
  const l = c.localId.trim().toLowerCase();
  return l !== '' ? l : c.cardId;
}

const isMappedOrManualCard = (c: CardCatalogEntity): boolean =>
  (c.cardmarketProductId != null && c.cardmarketProductId > 0) || (c.manualPricePln != null && c.manualPricePln > 0);

/** Distinct catalog card counts per set (aligned with Set detail & hideUnmapped toggle). */
export async function querySetCatalogCounts(hideUnmapped = false): Promise<Array<{ setId: string; totalCount: number }>> {
  const map = new Map<string, Set<string>>();
  const rows = await db.cards_catalog.toArray();
  for (const c of rows) {
    if (hideUnmapped && !isMappedOrManualCard(c)) continue;
    let keys = map.get(c.setId);
    if (!keys) map.set(c.setId, (keys = new Set()));
    keys.add(uniqueKeyOf(c));
  }
  return [...map.entries()].map(([setId, keys]) => ({ setId, totalCount: keys.size }));
}

export async function querySetOwnedCounts(hideUnmapped = false): Promise<SetOwnedCountTuple[]> {
  const rows = await queryCollectionWithCards();
  const map = new Map<string, { keys: Set<string>; copies: number }>();
  for (const { item, card } of rows) {
    if (hideUnmapped && !isMappedOrManualCard(card)) continue;
    let e = map.get(card.setId);
    if (!e) map.set(card.setId, (e = { keys: new Set(), copies: 0 }));
    e.keys.add(uniqueKeyOf(card));
    e.copies += item.quantity;
  }
  return [...map.entries()].map(([setId, e]) => ({ setId, uniqueOwnedCount: e.keys.size, totalCopies: e.copies }));
}
export const getOwnedCardIds = async (): Promise<string[]> => [...(await ownedCardIdSet())];
export const getCollectionItemById = (id: number): Promise<CollectionItemEntity | undefined> =>
  db.collection_items.get(id);
export const insertCollectionItem = (item: CollectionItemEntity): Promise<number> => db.collection_items.add(item);
export const insertCollectionItems = (items: CollectionItemEntity[]): Promise<unknown> =>
  db.collection_items.bulkAdd(items);
export const updateCollectionItem = (item: CollectionItemEntity): Promise<unknown> => db.collection_items.put(item);
export const deleteCollectionItemById = (id: number): Promise<void> => db.collection_items.delete(id);
export const clearCollection = (): Promise<void> => db.collection_items.clear();

// ───────────────────────── Snapshots ─────────────────────────

export const queryAllSnapshots = (): Promise<PortfolioSnapshotEntity[]> =>
  db.portfolio_snapshots.orderBy('dateKey').toArray();
export const upsertSnapshot = (s: PortfolioSnapshotEntity): Promise<unknown> => db.portfolio_snapshots.put(s);
export const upsertSnapshots = (s: PortfolioSnapshotEntity[]): Promise<unknown> => db.portfolio_snapshots.bulkPut(s);
export const deleteSnapshotByDateKey = (dateKey: string): Promise<void> => db.portfolio_snapshots.delete(dateKey);
export const clearSnapshots = (): Promise<void> => db.portfolio_snapshots.clear();

// ───────────────────────── Sealed ─────────────────────────

export async function querySealedBySetId(setId: string): Promise<SealedProductEntity[]> {
  const rows = await db.sealed_products.where('setId').equals(setId).toArray();
  return rows.sort((a, b) => cmpStr(a.name, b.name));
}

export async function searchSealedProducts(p: {
  query: string;
  setId?: string | null;
  languages?: string[];
}): Promise<SealedProductEntity[]> {
  const languages = p.languages ?? ['en'];
  const q = lc(p.query);
  const rows = (await db.sealed_products.toArray()).filter((s) => {
    if (!languages.includes(s.language)) return false;
    if (p.setId != null && s.setId !== p.setId) return false;
    return (
      q === '' ||
      lc(s.name).includes(q) ||
      lc(s.setName).includes(q) ||
      lc(s.setCode).includes(q) ||
      lc(s.sealedId).includes(q)
    );
  });
  const rank = (s: SealedProductEntity): number => {
    const n = lc(s.name);
    if (n === q) return 0;
    if (n.startsWith(q)) return 1;
    if (lc(s.setCode) === q) return 1;
    return 2;
  };
  return rows
    .map((s) => ({ s, r: rank(s) }))
    .sort((a, b) => a.r - b.r || cmpStr(a.s.setName, b.s.setName) || cmpStr(a.s.name, b.s.name))
    .slice(0, 200)
    .map((x) => x.s);
}

export const getAllSealedIdsOnce = async (): Promise<string[]> =>
  (await db.sealed_products.toArray()).map((s) => s.sealedId);
export const upsertSealedProducts = (items: SealedProductEntity[]): Promise<unknown> =>
  db.sealed_products.bulkPut(items);
export const upsertSealedProduct = (item: SealedProductEntity): Promise<unknown> => db.sealed_products.put(item);
export const updateSealedManualPricePln = (sealedId: string, manualPricePln: number | null): Promise<number> =>
  db.sealed_products.where('sealedId').equals(sealedId).modify({ manualPricePln });

export async function updateCustomSealedSetMeta(
  oldSetName: string,
  newSetName: string,
  newLanguage: string,
): Promise<number> {
  const oldLower = oldSetName.trim().toLowerCase();
  return db.sealed_products
    .filter((s) => s.sealedId.startsWith('custom_sealed_') && s.setName.trim().toLowerCase() === oldLower)
    .modify({ setName: newSetName.trim(), language: newLanguage });
}
export async function deleteSealedByIds(ids: string[]): Promise<void> {
  const owned = await ownedSealedIdSet();
  await db.sealed_products.bulkDelete(ids.filter((id) => !owned.has(id)));
}
export async function getSealedIdsBySetIdsOnce(setIds: string[]): Promise<string[]> {
  const out: string[] = [];
  for (const sid of setIds) {
    const rows = await db.sealed_products.where('setId').equals(sid).toArray();
    for (const r of rows) out.push(r.sealedId);
  }
  return out;
}
export const getSealedByIdsOnce = async (ids: string[]): Promise<SealedProductEntity[]> =>
  (await db.sealed_products.bulkGet(ids)).filter((s): s is SealedProductEntity => !!s);
export const clearSealedProducts = (): Promise<void> => db.sealed_products.clear();
export async function getAllSealedProductIdsOnce(): Promise<number[]> {
  const set = new Set<number>();
  const rows = await db.sealed_products.toArray();
  for (const s of rows) {
    if (s.cardmarketProductId != null) set.add(s.cardmarketProductId);
  }
  return [...set];
}
export const getAllSealedWithProductIdOnce = (): Promise<SealedProductEntity[]> =>
  db.sealed_products.filter((s) => s.cardmarketProductId != null).toArray();

export type SealedPricingFields = Pick<SealedProductEntity, 'trendEur' | 'avg7Eur' | 'lowEur' | 'priceUpdatedAt'>;
export async function updateSealedProductIdAndPricing(
  sealedId: string,
  productId: number,
  p: SealedPricingFields,
): Promise<void> {
  await db.sealed_products.where('sealedId').equals(sealedId).modify((s) => {
    s.cardmarketProductId = productId;
    s.trendEur = p.trendEur ?? s.trendEur;
    s.avg7Eur = p.avg7Eur ?? s.avg7Eur;
    s.lowEur = p.lowEur ?? s.lowEur;
    s.priceUpdatedAt = p.priceUpdatedAt > s.priceUpdatedAt ? p.priceUpdatedAt : s.priceUpdatedAt;
  });
}
export const updateSealedPricingByProductId = (productId: number, p: SealedPricingFields): Promise<number> =>
  db.sealed_products.where('cardmarketProductId').equals(productId).modify({ ...p });

export async function querySealedCollectionWithProducts(): Promise<SealedCollectionItemWithProduct[]> {
  const items = await db.sealed_collection_items.toArray();
  const prods = await db.sealed_products.bulkGet([...new Set(items.map((i) => i.sealedId))]);
  const byId = new Map<string, SealedProductEntity>();
  for (const p of prods) if (p) byId.set(p.sealedId, p);
  const rows: SealedCollectionItemWithProduct[] = [];
  for (const item of items) {
    const sealed = byId.get(item.sealedId);
    if (sealed) rows.push({ item, sealed });
  }
  return rows.sort((a, b) => b.item.addedAt - a.item.addedAt);
}
export const getOwnedSealedIds = async (): Promise<string[]> => [...(await ownedSealedIdSet())];
export const getSealedCollectionItemById = (id: number): Promise<SealedCollectionItemEntity | undefined> =>
  db.sealed_collection_items.get(id);
export const insertSealedCollectionItem = (item: SealedCollectionItemEntity): Promise<number> =>
  db.sealed_collection_items.add(item);
export const updateSealedCollectionItem = (item: SealedCollectionItemEntity): Promise<unknown> =>
  db.sealed_collection_items.put(item);
export const deleteSealedCollectionItemById = (id: number): Promise<void> => db.sealed_collection_items.delete(id);
export const clearSealedCollection = (): Promise<void> => db.sealed_collection_items.clear();

// ───────────────────────── Modules / media ─────────────────────────

export const queryInstalledModules = async (): Promise<InstalledModuleMeta[]> =>
  (await db.installed_modules.toArray()).sort((a, b) => cmpStr(a.moduleId.toLowerCase(), b.moduleId.toLowerCase()));

export async function getRemoteCache<T>(key: string): Promise<RemoteCacheRecord & { value: T } | null> {
  const rec = await db.remote_cache.get(key);
  return rec ? (rec as RemoteCacheRecord & { value: T }) : null;
}

export async function setRemoteCache(key: string, value: unknown): Promise<void> {
  await db.remote_cache.put({ key, value, updatedAt: Date.now() });
}
