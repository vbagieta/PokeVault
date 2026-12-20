import 'fake-indexeddb/auto';
import { beforeEach, describe, expect, it } from 'vitest';
import { db } from './db';
import { resetDb } from './testUtils';
import { makeCard, makeSealed } from './models';
import { prefsStore } from './prefs';
import {
  addCardToCollection,
  addSealedToCollection,
  buildBackupPayload,
  clearCollection,
  deleteSnapshot,
  exportBackupJson,
  importBackupJson,
  queryChartPoints,
  queryGroupedCollection,
  queryPortfolioSummary,
  querySetOwnedCounts,
} from './repository';
import { deserializeBackup } from './backup';

beforeEach(resetDb);

const ANDROID_BACKUP = JSON.stringify(
  {
    schemaVersion: 3,
    app: 'PokeVault',
    exportedAt: 1700000000000,
    eurPlnRate: 4.25,
    items: [
      {
        cardId: 'sv1-001', setId: 'sv1', setName: 'Scarlet & Violet', localId: '001', setCardCount: 198,
        displayNumber: '001/198', name: 'Sprigatito', rarity: 'Common', category: 'Pokemon',
        imageUrl: '/data/user/0/com.example/files/catalog_media/modules/sv/images/001.webp',
        hasNormal: true, hasHolo: true, hasReverse: true, hasFirstEdition: false,
        trendEur: 1.2, avg7Eur: 1.1, variant: 'REVERSE_HOLO', condition: 'LP', quantity: 3,
        purchasePricePln: 2.5, addedAt: 1690000000000, language: 'en', apiCardId: 'sv1-001',
      },
    ],
    sealedItems: [
      { sealedId: 'etb', setId: 'sv1', setName: 'Scarlet & Violet', setCode: 'SVI', name: 'ETB', imageUrl: null, trendEur: 40, condition: 'NM', quantity: 1, purchasePricePln: 150, addedAt: 1690000000001, language: 'en' },
    ],
    snapshots: [
      { dateKey: '2026-01-01', totalValuePln: 10, totalValueEur: 2.3, totalCostPln: 5, eurPlnRate: 4.3, totalCardsCount: 3, recordedAt: 1 },
    ],
  },
  null,
  2,
);

describe('backup', () => {
  it('imports an Android-style backup (missing optional fields, zh filtered)', async () => {
    const withZh = JSON.parse(ANDROID_BACKUP);
    withZh.items.push({ ...withZh.items[0], cardId: 'zh-1', language: 'zh-cn' });
    const res = await importBackupJson(JSON.stringify(withZh), true);
    expect(res).toEqual({ ok: true, value: 2 });
    const card = (await db.cards_catalog.get('sv1-001'))!;
    expect(card).toMatchObject({ trendHoloEur: null, lowEur: null, manualPricePln: null, cardmarketProductId: null, language: 'en' });
    expect(await db.cards_catalog.get('zh-1')).toBeUndefined();
    const item = (await db.collection_items.toArray())[0];
    expect(item).toMatchObject({ variant: 'REVERSE_HOLO', condition: 'LP', quantity: 3, purchasePricePln: 2.5, addedAt: 1690000000000 });
    expect(await db.sealed_collection_items.count()).toBe(1);
    expect((await db.portfolio_snapshots.get('2026-01-01'))!.totalCardsCount).toBe(3);
    expect(await db.portfolio_snapshots.count()).toBe(2); // + today's
    expect((await querySetOwnedCounts())[0]).toEqual({ setId: 'sv1', uniqueOwnedCount: 1, totalCopies: 3 });
  });

  it('rejects invalid JSON', async () => {
    expect((await importBackupJson('nope', false)).ok).toBe(false);
    expect((await importBackupJson('{"items":[{"cardId":1}]}', false)).ok).toBe(false);
    expect(deserializeBackup('[]')).toBeNull();
  });

  it('round-trips export → import with the exact schema', async () => {
    const c1 = makeCard({
      cardId: 'sv1-001', setId: 'sv1', setName: 'S', name: 'Spri', localId: '001', displayNumber: '001/198', setCardCount: 198,
      rarity: 'Rare', trendEur: 2, trendHoloEur: 4, avg7Eur: 1.8, lowEur: 1, lowHoloEur: 3, cardmarketProductId: 111,
      apiCardId: 'sv1-001', imageUrl: 'modules/x/1.webp',
    });
    const c2 = makeCard({ cardId: 'ja:1', setId: 'ja:s', setName: 'JP', name: 'ピカ', language: 'ja', manualPricePln: 20 });
    const sealed = makeSealed({ sealedId: 'etb', setId: 'sv1', setName: 'S', setCode: 'SVI', name: 'ETB', trendEur: 40, cardmarketProductId: 900 });
    await addCardToCollection(c1, 'HOLO', 'NM', 2, 3);
    await addCardToCollection(c1, 'NORMAL', 'MP', 1, 0);
    await addCardToCollection(c2, 'NORMAL', 'NM', 1, 10);
    await addSealedToCollection(sealed, 'NM', 2, 100);
    prefsStore.set((p) => ({ ...p, eurPlnRate: 4.5 }));

    const before = await queryPortfolioSummary();
    const { json, count, filename } = await exportBackupJson();
    expect(count).toBe(4);
    expect(filename).toMatch(/^pokevault_backup_\d{4}-\d{2}-\d{2}\.json$/);

    // schema check (v4: no images, includes customSets & preferences)
    const parsed = JSON.parse(json);
    expect(Object.keys(parsed)).toEqual([
      'schemaVersion',
      'app',
      'exportedAt',
      'eurPlnRate',
      'items',
      'sealedItems',
      'snapshots',
      'customSets',
      'preferences',
    ]);
    expect(parsed.schemaVersion).toBe(4);
    expect(parsed.app).toBe('PokeVault');
    expect(parsed.eurPlnRate).toBe(4.5);
    expect(parsed.preferences).toMatchObject({ eurPlnRate: 4.5, hideUnmappedSealed: true });
    expect(Array.isArray(parsed.customSets)).toBe(true);
    const item0 = parsed.items.find((i: { cardId: string }) => i.cardId === 'ja:1');
    expect(item0.apiCardId).toBe('1'); // effectiveApiCardId strips the "ja:" scope
    expect('imageUrl' in item0).toBe(false); // imageUrl: null omitted like Moshi
    expect('imageUrl' in parsed.items.find((i: { cardId: string }) => i.cardId === 'sv1-001')).toBe(false);
    expect(json).toContain('\n  "items": [');
    expect(Object.keys(parsed.items[0])).toEqual([
      'cardId', 'setId', 'setName', 'localId', 'setCardCount', 'displayNumber', 'name', 'rarity', 'category', 'imageUrl',
      'hasNormal', 'hasHolo', 'hasReverse', 'hasFirstEdition', 'trendEur', 'trendHoloEur', 'avg7Eur', 'lowEur', 'lowHoloEur',
      'manualPricePln', 'cardmarketProductId', 'variant', 'condition', 'quantity', 'purchasePricePln', 'addedAt', 'language', 'apiCardId',
    ].filter((k) => k in parsed.items[0]));

    // wipe and re-import (backup omits images; existing local catalog images are preserved when not wiped)
    await clearCollection();
    await Promise.all([db.cards_catalog.clear(), db.sealed_products.clear()]);
    const res = await importBackupJson(json, true);
    expect(res).toEqual({ ok: true, value: 4 });

    const grouped = await queryGroupedCollection();
    expect(grouped.map((g) => g.card.cardId).sort()).toEqual(['ja:1', 'sv1-001']);
    const sv = grouped.find((g) => g.card.cardId === 'sv1-001')!;
    expect(sv.totalQuantity).toBe(3);
    expect(sv.entries.map((e) => e.item.variant).sort()).toEqual(['HOLO', 'NORMAL']);
    expect(sv.card).toMatchObject({ trendEur: 2, trendHoloEur: 4, avg7Eur: 1.8, lowEur: 1, lowHoloEur: 3, cardmarketProductId: 111, imageUrl: null });
    expect(grouped.find((g) => g.card.cardId === 'ja:1')!.card.manualPricePln).toBe(20);
    const after = await queryPortfolioSummary();
    expect(after.totalValuePln).toBeCloseTo(before.totalValuePln);
    expect(after.totalCostPln).toBeCloseTo(before.totalCostPln);
    expect(after.totalCopies).toBe(before.totalCopies);
    expect(after.sealedCopies).toBe(2);
    expect((await queryChartPoints()).length).toBe(1);

    // payload object is re-serialisable & equal
    const again = await buildBackupPayload();
    expect(again.items.length).toBe(3);
    expect(again.sealedItems[0]).toMatchObject({ sealedId: 'etb', quantity: 2, purchasePricePln: 100, cardmarketProductId: 900 });
  });

  it('merge mode keeps existing collection; replace clears it; keeps local images of known cards', async () => {
    const own = makeCard({ cardId: 'sv1-001', setId: 'sv1', name: 'Local', imageUrl: 'modules/sv/images/001.webp' });
    await addCardToCollection(own, 'NORMAL', 'NM', 1);
    await importBackupJson(ANDROID_BACKUP, false);
    expect(await db.collection_items.count()).toBe(2);
    // Android absolute path must not overwrite our resolvable image
    expect((await db.cards_catalog.get('sv1-001'))!.imageUrl).toBe('modules/sv/images/001.webp');
    await importBackupJson(ANDROID_BACKUP, true);
    expect(await db.collection_items.count()).toBe(1);
  });

  it('deleteSnapshot keeps today snapshot and removes older snapshots', async () => {
    const todayKey = new Date();
    const p = (n: number) => String(n).padStart(2, '0');
    const today = `${todayKey.getFullYear()}-${p(todayKey.getMonth() + 1)}-${p(todayKey.getDate())}`;
    await db.portfolio_snapshots.bulkPut([
      { dateKey: '2025-01-01', totalValuePln: 10, totalValueEur: 2.3, totalCostPln: 5, eurPlnRate: 4.3, totalCardsCount: 1, recordedAt: 1 },
      { dateKey: today, totalValuePln: 20, totalValueEur: 4.6, totalCostPln: 10, eurPlnRate: 4.3, totalCardsCount: 2, recordedAt: 2 },
    ]);
    await deleteSnapshot(today);
    expect(await db.portfolio_snapshots.get(today)).toBeTruthy();
    await deleteSnapshot('2025-01-01');
    expect(await db.portfolio_snapshots.get('2025-01-01')).toBeUndefined();
  });
});
