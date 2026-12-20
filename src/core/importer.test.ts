import 'fake-indexeddb/auto';
import JSZip from 'jszip';
import { beforeEach, describe, expect, it } from 'vitest';
import { db } from './db';
import { buildModuleZip, PNG, resetDb } from './testUtils';
import { deleteModule, deleteLocalDatabase, importModuleZip, searchLocalCatalog, addCardToCollection, spotlightStore, ensureEmptySpotlightCardPicked } from './repository';
import { parseCardNumber, normalizeReleaseDate, sanitizeModuleDirName, resolveModuleIdConflicts } from './importer';
import { prefsStore, resetPrefsForTests } from './prefs';

beforeEach(resetDb);

describe('importer helpers', () => {
  it('parseCardNumber', () => {
    expect(parseCardNumber('#025/165', 0)).toEqual({ localId: '025', setCardCount: 165, displayNumber: '025/165' });
    expect(parseCardNumber('TG01', 0)).toEqual({ localId: 'TG01', setCardCount: 0, displayNumber: 'TG01' });
    expect(parseCardNumber('', 7)).toEqual({ localId: '007', setCardCount: 0, displayNumber: '—' });
    expect(parseCardNumber('12/SV', 0)).toEqual({ localId: '12', setCardCount: 0, displayNumber: '12/SV' });
  });
  it('dates and dir names', () => {
    expect(normalizeReleaseDate('2023/3/1T00')).toBe('2023-03-01');
    expect(normalizeReleaseDate(' ')).toBe('');
    expect(sanitizeModuleDirName(' SV Era/1 ')).toBe('sv_era_1');
    expect(sanitizeModuleDirName('***')).toBe('module');
  });
});

describe('module zip import', () => {
  it('imports sets, cards, sealed, images and module meta', async () => {
    const res = await importModuleZip(await buildModuleZip(), { syncPrices: false });
    expect(res.ok).toBe(true);
    if (!res.ok) return;
    expect(res.value).toMatchObject({ moduleId: 'sv-era', eraLabel: 'Scarlet & Violet', setsCount: 2, cardsCount: 4, sealedCount: 1, schemaVersion: '1.2.0' });
    expect(res.value.extractedImagesCount).toBe(4);

    const sets = await db.sets_cache.toArray();
    expect(sets.map((s) => s.setId).sort()).toEqual(['SV-ERA_sv1-jp', 'sv1']);
    const sv1 = sets.find((s) => s.setId === 'sv1')!;
    expect(sv1).toMatchObject({ apiSetId: 'SVI', releaseDate: '2023-03-31', language: 'en', officialCount: 3, totalCount: 4, cardsSynced: true });
    expect(sv1.logoUrl).toBe('modules/sv-era/images/sv1/logo.webp');
    expect(sets.find((s) => s.setId === 'SV-ERA_sv1-jp')).toMatchObject({ language: 'ja', apiSetId: 'sv1-jp' });

    const c1 = (await db.cards_catalog.get('sv1-001'))!;
    expect(c1).toMatchObject({
      name: 'Sprigatito', localId: '001', setCardCount: 198, displayNumber: '001/198', rarity: 'Common',
      cardmarketProductId: 111, hasNormal: true, hasHolo: true, hasReverse: true, hasFirstEdition: false, setName: 'Scarlet & Violet',
    });
    expect(c1.imageUrl).toBe('modules/sv-era/images/sv1/001.webp');
    expect((await db.cards_catalog.get('sv1-TG01'))!.imageUrl).toBeNull(); // missing image
    expect((await db.cards_catalog.get('SV-ERA_sv1-jp__jp-1'))!).toMatchObject({ language: 'ja', apiCardId: 'jp-1', setId: 'SV-ERA_sv1-jp' });
    expect(await db.cards_catalog.get('cn-1')).toBeUndefined();
    expect(await db.cards_catalog.get('orphan')).toBeUndefined();

    const sealed = (await db.sealed_products.get('sv1-etb'))!;
    expect(sealed).toMatchObject({ setCode: 'SVI', cardmarketProductId: 900, language: 'en' });
    expect(await db.media.count()).toBe(4);
    const rec = (await db.media.get('modules/sv-era/images/sv1/001.webp'))!;
    expect(rec.blob.size).toBe(PNG.length);
    expect((await db.installed_modules.get('sv-era'))!.setIds).toEqual(['sv1', 'SV-ERA_sv1-jp']);
    expect(prefsStore.get()).toMatchObject({ databaseImported: true, databaseSetsCount: 2, databaseCardsCount: 4, databaseSealedCount: 1 });

    // search works over imported data
    const found = await searchLocalCatalog('sprig', null, 'ENGLISH');
    expect(found.map((c) => c.cardId)).toEqual(['sv1-001']);
    expect((await searchLocalCatalog('', null, 'JAPANESE')).map((c) => c.cardId)).toEqual(['SV-ERA_sv1-jp__jp-1']);
    expect((await searchLocalCatalog('1/198', 'sv1', 'ENGLISH')).map((c) => c.cardId)).toEqual(['sv1-001']);
  });

  it('supports a single root folder inside the zip', async () => {
    const res = await importModuleZip(await buildModuleZip({ root: 'module_x' }), { syncPrices: false });
    expect(res.ok).toBe(true);
    expect((await db.cards_catalog.get('sv1-002'))!.imageUrl).toBe('modules/sv-era/module_x/images/sv1/002.webp');
    expect(await db.media.get('modules/sv-era/module_x/images/sv1/002.webp')).toBeTruthy();
  });

  it('re-import keeps prices/manual overrides, drops stale unowned cards, keeps owned ones', async () => {
    await importModuleZip(await buildModuleZip({ extraCard: true }), { syncPrices: false });
    await db.cards_catalog.update('sv1-001', { trendEur: 1.5, manualPricePln: 9, priceUpdatedAt: 5 });
    const owned = (await db.cards_catalog.get('sv1-003'))!;
    await addCardToCollection(owned, 'NORMAL', 'NM', 1);
    await db.cards_catalog.update('sv1-002', { trendEur: 2 });

    // v2 drops sv1-003 (owned) and sv1-TG01 etc. but keeps 001/002 – rebuild without extra card
    const res = await importModuleZip(await buildModuleZip(), { syncPrices: false });
    expect(res.ok).toBe(true);
    const c1 = (await db.cards_catalog.get('sv1-001'))!;
    expect(c1).toMatchObject({ trendEur: 1.5, manualPricePln: 9, priceUpdatedAt: 5 });
    expect((await db.cards_catalog.get('sv1-002'))!.trendEur).toBe(2);
    expect(await db.cards_catalog.get('sv1-003')).toBeTruthy(); // owned card survives
    expect(await db.media.count()).toBe(4); // no duplicates
    expect(await db.installed_modules.count()).toBe(1);
  });

  it('delete module removes unowned data + media; owned cards stay', async () => {
    await importModuleZip(await buildModuleZip(), { syncPrices: false });
    await addCardToCollection((await db.cards_catalog.get('sv1-002'))!, 'HOLO', 'LP', 2, 5);
    await deleteModule('SV-ERA');
    expect(await db.sets_cache.count()).toBe(0);
    expect(await db.sealed_products.count()).toBe(0);
    expect((await db.cards_catalog.toArray()).map((c) => c.cardId)).toEqual(['sv1-002']);
    expect(await db.media.count()).toBe(0);
    expect(await db.installed_modules.count()).toBe(0);
    expect(prefsStore.get().databaseImported).toBe(false);
    expect(await db.collection_items.count()).toBe(1);
  });

  it('delete database clears catalog but keeps owned items', async () => {
    await importModuleZip(await buildModuleZip(), { syncPrices: false });
    await addCardToCollection((await db.cards_catalog.get('sv1-001'))!, 'NORMAL', 'NM', 1);
    await deleteLocalDatabase();
    expect(await db.sets_cache.count()).toBe(0);
    expect(await db.cards_catalog.count()).toBe(1);
    expect(await db.media.count()).toBe(0);
    expect(prefsStore.get().databaseImported).toBe(false);
  });

  it('rejects invalid archives with a Polish error', async () => {
    const bad = await importModuleZip(new Uint8Array([1, 2, 3]), { syncPrices: false });
    expect(bad.ok).toBe(false);
    const empty = new JSZip();
    empty.file('x.txt', 'hi');
    const noManifest = await importModuleZip(await empty.generateAsync({ type: 'uint8array' }), { syncPrices: false });
    expect(noManifest).toEqual({ ok: false, error: 'Nie znaleziono pliku manifest.json w archiwum modułu.' });
    expect(await db.sets_cache.count()).toBe(0);
  });

  it('spotlight card is picked from imported catalog when collection is empty', async () => {
    await importModuleZip(await buildModuleZip(), { syncPrices: false });
    await ensureEmptySpotlightCardPicked();
    expect(spotlightStore.get()).not.toBeNull();
  });

  it('resolveModuleIdConflicts namespaces colliding setIds (e.g. SV10 EN vs JP)', () => {
    const parsed = {
      moduleId: 'SV_JP',
      eraLabel: 'Scarlet & Violet (JP)',
      builtAt: '',
      schemaVersion: '1.0.0',
      sets: [{
        setId: 'SV10',
        name: 'The Glory of Team Rocket',
        logoUrl: null,
        symbolUrl: null,
        officialCount: 98,
        totalCount: 98,
        releaseDate: '2025-04-18',
        cardsSynced: true,
        updatedAt: 1,
        language: 'ja',
        apiSetId: 'sv10',
      }],
      cards: [],
      sealedProducts: [],
      mediaPaths: new Map<string, string>(),
    };
    const resolved = resolveModuleIdConflicts(parsed, new Set(['SV10']));
    expect(resolved.sets[0].setId).toBe('SV_JP_SV10');
    expect(resolved.sets[0].apiSetId).toBe('sv10');
  });
});


