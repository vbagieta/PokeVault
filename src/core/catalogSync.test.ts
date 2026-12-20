import 'fake-indexeddb/auto';
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';
import { db } from './db';
import { resetDb } from './testUtils';
import { baseEraIdFromModuleId } from './importer';
import {
  checkStorageQuota,
  deleteInstalledModuleGroup,
  fetchCatalogManifest,
  formatBytesMb,
  groupInstalledModulesByEra,
  isPartOutdated,
  loadCachedCatalogManifest,
  type RemoteCatalogManifest,
} from './catalogSync';
import { makeCard, makeSet } from './models';
import { addCardToCollection } from './repository';

const SAMPLE_MANIFEST: RemoteCatalogManifest = {
  schemaVersion: '1.0.0',
  generatedAt: '2026-12-20T16:36:45Z',
  baseUrl: 'https://vbagieta.github.io/pokevault-assets',
  eras: [
    {
      id: 'SV',
      name: 'Scarlet & Violet',
      language: 'en',
      setsCount: 18,
      cardsTotal: 4213,
      cardsMapped: 4208,
      sealedTotal: 448,
      sealedMapped: 275,
      totalSizeBytes: 165950723,
      parts: [
        { id: 'SV_P1', file: 'SV_P1.zip', url: 'https://example.com/SV_P1.zip', sizeBytes: 80_000_000, sha256: 'aa' },
        { id: 'SV_P2', file: 'SV_P2.zip', url: 'https://example.com/SV_P2.zip', sizeBytes: 85_950_723, sha256: 'bb' },
      ],
    },
  ],
};

beforeEach(resetDb);
afterEach(() => vi.unstubAllGlobals());

describe('catalogSync helpers', () => {
  it('baseEraIdFromModuleId strips _P<n> suffixes', () => {
    expect(baseEraIdFromModuleId('SV_P1')).toBe('SV');
    expect(baseEraIdFromModuleId('SV_JP_P2')).toBe('SV_JP');
    expect(baseEraIdFromModuleId('ME')).toBe('ME');
  });

  it('formatBytesMb formats Polish MB strings', () => {
    expect(formatBytesMb(6_800_000)).toBe('6,5 MB');
    expect(formatBytesMb(165_950_723)).toBe('158 MB');
  });

  it('groupInstalledModulesByEra merges parts of the same era and keeps JP separate', () => {
    const grouped = groupInstalledModulesByEra([
      { moduleId: 'SV_P1', eraId: 'SV', eraLabel: 'Scarlet & Violet', builtAt: '', schemaVersion: '1.0.0', setsCount: 9, cardsCount: 2000, sealedCount: 200, setIds: ['SV01'], importedAtMillis: 1 },
      { moduleId: 'SV_P2', eraId: 'SV', eraLabel: 'Scarlet & Violet', builtAt: '', schemaVersion: '1.0.0', setsCount: 9, cardsCount: 2213, sealedCount: 248, setIds: ['SV10'], importedAtMillis: 2 },
      { moduleId: 'SV_JP_P1', eraId: 'SV_JP', eraLabel: 'Scarlet & Violet (JP)', builtAt: '', schemaVersion: '1.0.0', setsCount: 14, cardsCount: 2300, sealedCount: 30, setIds: ['SV_JP_P1_SV10'], importedAtMillis: 3 },
    ]);
    expect(grouped).toHaveLength(2);
    const en = grouped.find((g) => g.key === 'SV')!;
    expect(en).toMatchObject({ setsCount: 18, cardsCount: 4213, sealedCount: 448, partsCount: 2, moduleIds: ['SV_P1', 'SV_P2'] });
    const jp = grouped.find((g) => g.key === 'SV_JP')!;
    expect(jp).toMatchObject({ setsCount: 14, cardsCount: 2300, sealedCount: 30, partsCount: 1 });
  });

  it('isPartOutdated compares stored sha256 with manifest sha256', () => {
    const part = { id: 'SV_P1', file: 'SV_P1.zip', url: 'u', sizeBytes: 1, sha256: 'ABC123' };
    const base = { moduleId: 'SV_P1', eraLabel: 'SV', builtAt: '', schemaVersion: '1.0.0', setsCount: 1, cardsCount: 1, sealedCount: 0, setIds: [], importedAtMillis: 1 };
    expect(isPartOutdated(part, undefined)).toBe(false);
    expect(isPartOutdated(part, { ...base, sha256: 'abc123' })).toBe(false);
    expect(isPartOutdated(part, { ...base, sha256: 'old' })).toBe(true);
    expect(isPartOutdated(part, { ...base })).toBe(true);
  });

  it('fetchCatalogManifest caches manifest in IndexedDB and falls back offline', async () => {
    vi.stubGlobal('fetch', vi.fn(async () => new Response(JSON.stringify(SAMPLE_MANIFEST), { status: 200 })));
    const online = await fetchCatalogManifest(true);
    expect(online.ok).toBe(true);
    if (online.ok) expect(online.value.fromCache).toBe(false);

    const cached = await loadCachedCatalogManifest();
    expect(cached?.manifest.eras[0].id).toBe('SV');

    vi.stubGlobal('fetch', vi.fn(async () => {
      throw new TypeError('offline');
    }));
    const offline = await fetchCatalogManifest(true);
    expect(offline.ok).toBe(true);
    if (offline.ok) {
      expect(offline.value.fromCache).toBe(true);
      expect(offline.value.manifest.eras[0].parts).toHaveLength(2);
    }
  });

  it('checkStorageQuota enforces 1.5x buffer', async () => {
    const mockEstimate = vi.fn(async () => ({ quota: 200, usage: 80 })); // 120 free
    vi.stubGlobal('navigator', { storage: { estimate: mockEstimate } });
    expect((await checkStorageQuota(100)).ok).toBe(false); // needs 150
    expect((await checkStorageQuota(80)).ok).toBe(true); // needs 120
  });

  it('deleteInstalledModuleGroup removes all era parts & media while keeping owned cards', async () => {
    await db.sets_cache.bulkPut([
      makeSet({ setId: 'SV01', name: 'SV01' }),
      makeSet({ setId: 'SV02', name: 'SV02' }),
    ]);
    const owned = makeCard({ cardId: 'sv1-001', setId: 'SV01', setName: 'SV01', name: 'Sprigatito' });
    const unowned = makeCard({ cardId: 'sv2-001', setId: 'SV02', setName: 'SV02', name: 'Fuecoco' });
    await db.cards_catalog.bulkPut([owned, unowned]);
    await addCardToCollection(owned, 'NORMAL', 'NM', 1);
    await db.media.bulkPut([
      { path: 'modules/sv_p1/a.webp', moduleId: 'SV_P1', blob: new Blob([new Uint8Array([1])]) },
      { path: 'modules/sv_p2/b.webp', moduleId: 'SV_P2', blob: new Blob([new Uint8Array([2])]) },
    ]);
    await db.installed_modules.bulkPut([
      { moduleId: 'SV_P1', eraId: 'SV', eraLabel: 'Scarlet & Violet', builtAt: '', schemaVersion: '1.0.0', setsCount: 1, cardsCount: 1, sealedCount: 0, setIds: ['SV01'], importedAtMillis: 1 },
      { moduleId: 'SV_P2', eraId: 'SV', eraLabel: 'Scarlet & Violet', builtAt: '', schemaVersion: '1.0.0', setsCount: 1, cardsCount: 1, sealedCount: 0, setIds: ['SV02'], importedAtMillis: 2 },
    ]);

    await deleteInstalledModuleGroup(['SV_P1', 'SV_P2']);
    expect(await db.installed_modules.count()).toBe(0);
    expect(await db.sets_cache.count()).toBe(0);
    expect(await db.media.count()).toBe(0);
    expect((await db.cards_catalog.toArray()).map((c) => c.cardId)).toEqual(['sv1-001']);
    expect(await db.collection_items.count()).toBe(1);
  });
});
