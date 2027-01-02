import { openDB, type DBSchema, type IDBPDatabase } from 'idb';
import type {
  CardCatalogEntity,
  CollectionItemEntity,
  ItemPriceSnapshotEntity,
  PortfolioSnapshotEntity,
  SealedCollectionItemEntity,
  SealedProductEntity,
  SetEntity,
  VaultPrefs,
} from '../domain/types';
import { DEFAULT_PREFS } from '../domain/types';

interface PokeVaultDB extends DBSchema {
  sets: {
    key: string;
    value: SetEntity;
    indexes: { by_language: string; by_module: string };
  };
  cards: {
    key: string;
    value: CardCatalogEntity;
    indexes: { by_set: string; by_cm: number; by_tcg: number };
  };
  sealedProducts: {
    key: string;
    value: SealedProductEntity;
    indexes: { by_set: string; by_cm: number; by_tcg: number };
  };
  collectionItems: {
    key: number;
    value: CollectionItemEntity;
    indexes: { by_card: string };
  };
  sealedCollectionItems: {
    key: number;
    value: SealedCollectionItemEntity;
    indexes: { by_sealed: string };
  };
  portfolioSnapshots: {
    key: [string, string]; // [dateKey, priceSource]
    value: PortfolioSnapshotEntity;
    indexes: { by_source: string };
  };
  itemPriceSnapshots: {
    key: [string, string, string, string]; // [itemType, itemId, dateKey, priceSource]
    value: ItemPriceSnapshotEntity;
    indexes: { by_item: [string, string]; by_date_source: [string, string] };
  };
  moduleImages: {
    key: string; // e.g. "modimg://ME/images/ME01_card_001.webp"
    value: Blob;
  };
  customImages: {
    key: string; // e.g. "card|cardId" or "sealed|sealedId"
    value: Blob;
  };
  meta: {
    key: string;
    value: unknown;
  };
}

let dbPromise: Promise<IDBPDatabase<PokeVaultDB>> | null = null;

export function getDb(): Promise<IDBPDatabase<PokeVaultDB>> {
  if (!dbPromise) {
    dbPromise = openDB<PokeVaultDB>('pokevault_web_v1', 1, {
      upgrade(db) {
        const sets = db.createObjectStore('sets', { keyPath: 'setId' });
        sets.createIndex('by_language', 'language');
        sets.createIndex('by_module', 'moduleId');

        const cards = db.createObjectStore('cards', { keyPath: 'cardId' });
        cards.createIndex('by_set', 'setId');
        cards.createIndex('by_cm', 'cardmarketProductId');
        cards.createIndex('by_tcg', 'tcgplayerProductId');

        const sealed = db.createObjectStore('sealedProducts', { keyPath: 'sealedId' });
        sealed.createIndex('by_set', 'setId');
        sealed.createIndex('by_cm', 'cardmarketProductId');
        sealed.createIndex('by_tcg', 'tcgplayerProductId');

        const col = db.createObjectStore('collectionItems', { keyPath: 'id', autoIncrement: true });
        col.createIndex('by_card', 'cardId');

        const sealedCol = db.createObjectStore('sealedCollectionItems', { keyPath: 'id', autoIncrement: true });
        sealedCol.createIndex('by_sealed', 'sealedId');

        const pSnaps = db.createObjectStore('portfolioSnapshots', { keyPath: ['dateKey', 'priceSource'] });
        pSnaps.createIndex('by_source', 'priceSource');

        const iSnaps = db.createObjectStore('itemPriceSnapshots', {
          keyPath: ['itemType', 'itemId', 'dateKey', 'priceSource'],
        });
        iSnaps.createIndex('by_item', ['itemType', 'itemId']);
        iSnaps.createIndex('by_date_source', ['dateKey', 'priceSource']);

        db.createObjectStore('moduleImages');
        db.createObjectStore('customImages');
        db.createObjectStore('meta');
      },
    });
  }
  return dbPromise;
}

const PREFS_KEY = 'vault_prefs_v1';

export async function loadPrefs(): Promise<VaultPrefs> {
  const db = await getDb();
  const raw = (await db.get('meta', PREFS_KEY)) as Partial<VaultPrefs> | undefined;
  return { ...DEFAULT_PREFS, ...(raw ?? {}) };
}

export async function savePrefs(prefs: VaultPrefs): Promise<void> {
  const db = await getDb();
  await db.put('meta', prefs, PREFS_KEY);
}
