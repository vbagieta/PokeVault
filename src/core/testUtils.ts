import 'fake-indexeddb/auto';
import JSZip from 'jszip';
import { db } from './db';
import { clearImageCache } from './images';
import { resetPrefsForTests } from './prefs';
import { spotlightStore } from './repository';

export async function resetDb(): Promise<void> {
  await Promise.all(db.tables.map((t) => t.clear()));
  resetPrefsForTests();
  spotlightStore.set(null);
  clearImageCache();
}

export const PNG = new Uint8Array([137, 80, 78, 71, 13, 10, 26, 10]);

/** Build a small module zip, optionally nested under a root folder. */
export async function buildModuleZip(opts: { root?: string; moduleId?: string; extraCard?: boolean; version?: number } = {}): Promise<Uint8Array> {
  const zip = new JSZip();
  const root = opts.root ? `${opts.root}/` : '';
  const moduleId = opts.moduleId ?? 'sv-era';
  zip.file(`${root}manifest.json`, JSON.stringify({ moduleId, builtAt: '2026-01-01T00:00:00Z', schemaVersion: '1.2.0' }));
  zip.file(
    `${root}set_info.json`,
    JSON.stringify([
      { id: 'sv1', name: 'Scarlet & Violet', era: 'Scarlet & Violet', language: 'en', code: 'SVI', releaseDate: '2023/3/31', imagePath: 'images/sv1/logo.webp' },
      { id: 'sv1-jp', name: 'Sword JP', era: 'Scarlet & Violet', language: 'jp', releaseDate: '2024-01-05T00:00:00Z' },
      { id: 'cn1', name: 'Chinese', language: 'zh-cn' },
    ]),
  );
  const cards: unknown[] = [
    { id: 'sv1-001', setId: 'sv1', name: 'Sprigatito', number: '001/198', rarity: 'Common', cardmarketId: 111, imagePath: 'images/sv1/001.webp' },
    { id: 'sv1-002', setId: 'sv1', name: 'Floragato', number: '002/198', rarity: 'Uncommon', cardmarketId: 112, imagePath: 'images/sv1/002.webp' },
    { id: 'sv1-TG01', setId: 'sv1', name: 'Pikachu (Ball)', number: 'TG01', rarity: 'Rare', imagePath: 'images/missing.webp' },
    { id: 'sv1-001', setId: 'sv1', name: 'Duplicate', number: '001/198' },
    { id: 'jp-1', setId: 'sv1-jp', name: 'ピカチュウ', rarity: 'Rare', imagePath: '' },
    { id: 'cn-1', setId: 'cn1', name: 'Zhong' },
    { id: 'orphan', setId: 'nope', name: 'Orphan' },
  ];
  if (opts.extraCard) cards.push({ id: 'sv1-003', setId: 'sv1', name: 'Meowscarada', number: '003/198', rarity: 'Double Rare' });
  zip.file(`${root}card_info.json`, JSON.stringify(cards));
  zip.file(`${root}sealed_info.json`, JSON.stringify([{ id: 'sv1-etb', setId: 'sv1', name: 'Elite Trainer Box', cardmarketId: 900, imagePath: 'images/sv1/etb.webp' }]));
  for (const f of ['images/sv1/logo.webp', 'images/sv1/001.webp', 'images/sv1/002.webp', 'images/sv1/etb.webp']) zip.file(`${root}${f}`, PNG);
  zip.file('__MACOSX/._manifest.json', 'junk');
  return zip.generateAsync({ type: 'uint8array' });
}


