import { openDB, DBSchema, IDBPDatabase } from 'idb';
import type {
  CardCatalogEntity,
  CardVisualHashEntity,
  CollectionItemEntity,
  PortfolioSnapshotEntity,
  SealedCollectionItemEntity,
  SealedProductEntity,
  SetEntity,
} from '../domain/models';

export interface PokeVaultDBSchema extends DBSchema {
  sets: {
    key: string;
    value: SetEntity;
    indexes: {
      by_language: string;
    };
  };
  cards: {
    key: string;
    value: CardCatalogEntity;
    indexes: {
      by_setId: string;
      by_language: string;
      by_cardmarketProductId: number;
    };
  };
  collection: {
    key: number;
    value: CollectionItemEntity;
    indexes: {
      by_cardId: string;
    };
  };
  snapshots: {
    key: string;
    value: PortfolioSnapshotEntity;
  };
  sealedProducts: {
    key: string;
    value: SealedProductEntity;
    indexes: {
      by_setId: string;
      by_cardmarketProductId: number;
    };
  };
  sealedCollection: {
    key: number;
    value: SealedCollectionItemEntity;
    indexes: {
      by_sealedId: string;
    };
  };
  visualHashes: {
    key: string;
    value: CardVisualHashEntity;
    indexes: {
      by_language: string;
    };
  };
  media: {
    key: string; // e.g. "module:ME/path/to/img.webp" or "custom:custom_123"
    value: Blob;
  };
  kv: {
    key: string;
    value: unknown;
  };
}

export const DB_NAME = 'pokevault_local_db';
export const DB_VERSION = 1;

let dbPromise: Promise<IDBPDatabase<PokeVaultDBSchema>> | null = null;

export function getDb(): Promise<IDBPDatabase<PokeVaultDBSchema>> {
  if (!dbPromise) {
    dbPromise = openDB<PokeVaultDBSchema>(DB_NAME, DB_VERSION, {
      upgrade(db) {
        if (!db.objectStoreNames.contains('sets')) {
          const s = db.createObjectStore('sets', { keyPath: 'setId' });
          s.createIndex('by_language', 'language');
        }
        if (!db.objectStoreNames.contains('cards')) {
          const c = db.createObjectStore('cards', { keyPath: 'cardId' });
          c.createIndex('by_setId', 'setId');
          c.createIndex('by_language', 'language');
          c.createIndex('by_cardmarketProductId', 'cardmarketProductId');
        }
        if (!db.objectStoreNames.contains('collection')) {
          const ci = db.createObjectStore('collection', { keyPath: 'id', autoIncrement: true });
          ci.createIndex('by_cardId', 'cardId');
        }
        if (!db.objectStoreNames.contains('snapshots')) {
          db.createObjectStore('snapshots', { keyPath: 'dateKey' });
        }
        if (!db.objectStoreNames.contains('sealedProducts')) {
          const sp = db.createObjectStore('sealedProducts', { keyPath: 'sealedId' });
          sp.createIndex('by_setId', 'setId');
          sp.createIndex('by_cardmarketProductId', 'cardmarketProductId');
        }
        if (!db.objectStoreNames.contains('sealedCollection')) {
          const sci = db.createObjectStore('sealedCollection', { keyPath: 'id', autoIncrement: true });
          sci.createIndex('by_sealedId', 'sealedId');
        }
        if (!db.objectStoreNames.contains('visualHashes')) {
          const vh = db.createObjectStore('visualHashes', { keyPath: 'cardId' });
          vh.createIndex('by_language', 'language');
        }
        if (!db.objectStoreNames.contains('media')) {
          db.createObjectStore('media');
        }
        if (!db.objectStoreNames.contains('kv')) {
          db.createObjectStore('kv');
        }
      },
    });
  }
  return dbPromise;
}
