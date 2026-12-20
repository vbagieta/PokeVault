/**
 * Module .zip importer (port of DatabaseZipImporter.importModuleFromUri / parseModuleArchiveStream).
 *
 * Zip layout (optionally nested under one root folder):
 *   manifest.json, set_info.json, card_info.json, sealed_info.json (optional), images/*.webp
 * Images are stored as Blobs in IndexedDB (`media` table) under the key
 *   "modules/<sanitizedModuleId>/<path in zip>"  and entities reference that key.
 */
import JSZip from 'jszip';
import { BATCH_SIZE, chunked, db, withTransaction } from './db';
import * as dao from './db';
import { makeCard, makeSealed, makeSet, trimChars } from './models';
import { clearImageCache } from './images';
import type {
  CardCatalogEntity,
  MediaRecord,
  Result,
  SealedProductEntity,
  SetEntity,
} from './types';
import { fail, ok } from './types';

export type ZipInput = Blob | ArrayBuffer | Uint8Array;

export interface ModuleImportStats {
  moduleId: string;
  eraId?: string;
  eraLabel: string;
  builtAt: string;
  schemaVersion: string;
  setsCount: number;
  cardsCount: number;
  sealedCount: number;
  setIds: string[];
  extractedImagesCount: number;
  importedAtMillis: number;
}

export interface ImportProgress {
  phase: 'reading' | 'images' | 'database' | 'done';
  done: number;
  total: number;
}

export interface ParsedModuleCatalog {
  moduleId: string;
  eraLabel: string;
  builtAt: string;
  schemaVersion: string;
  sets: SetEntity[];
  cards: CardCatalogEntity[];
  sealedProducts: SealedProductEntity[];
  /** relative-in-zip path -> media key */
  mediaPaths: Map<string, string>;
}

const MANIFEST_FILE = 'manifest.json';
const SET_INFO_FILE = 'set_info.json';
const CARD_INFO_FILE = 'card_info.json';
const SEALED_INFO_FILE = 'sealed_info.json';
const MAX_JSON_ENTRY_BYTES = 32 * 1024 * 1024;
const IMAGE_WRITE_BATCH = 24;

export function sanitizeModuleDirName(moduleId: string): string {
  const s = trimChars(
    moduleId.trim().toLowerCase().replace(/[^a-z0-9._-]+/g, '_'),
    '_',
  );
  return s || 'module';
}

/** Storage key prefix of a module's media. */
export const moduleMediaPrefix = (moduleId: string): string => `modules/${sanitizeModuleDirName(moduleId)}/`;

function sanitizeZipEntryPath(rawName: string): string | null {
  let unified = rawName.replace(/\\/g, '/').trim();
  unified = unified.replace(/^\/+/, '');
  if (unified.length === 0) return null;
  const segments = unified.split('/');
  if (segments.some((s) => s === '..' || s === '.' || s === '')) return null;
  return segments.join('/');
}

const shouldSkipZipEntry = (p: string): boolean => p.startsWith('__MACOSX/') || p.includes('/._') || p.startsWith('._');

function mediaMime(path: string): string {
  const l = path.toLowerCase();
  if (l.endsWith('.png')) return 'image/png';
  if (l.endsWith('.jpg') || l.endsWith('.jpeg')) return 'image/jpeg';
  return 'image/webp';
}
const isExtractableMediaPath = (p: string): boolean => /\.(webp|png|jpg|jpeg)$/i.test(p);

export function normalizeReleaseDate(raw: string | null | undefined): string {
  const clean = (raw ?? '').trim();
  if (!clean) return '';
  const m = /^(\d{4})[-/](\d{1,2})[-/](\d{1,2})/.exec(clean);
  if (!m) return clean;
  return `${m[1]}-${m[2].padStart(2, '0')}-${m[3].padStart(2, '0')}`;
}

export interface ParsedNumberParts {
  localId: string;
  setCardCount: number;
  displayNumber: string;
}

export function parseCardNumber(rawNumber: string, fallbackIndex: number): ParsedNumberParts {
  let clean = rawNumber.trim();
  if (clean.startsWith('#')) clean = clean.substring(1);
  clean = clean.trim();
  if (clean.length === 0) {
    return { localId: String(fallbackIndex).padStart(3, '0'), setCardCount: 0, displayNumber: '—' };
  }
  const slash = clean.indexOf('/');
  if (slash >= 1 && slash < clean.length - 1) {
    const left = clean.substring(0, slash).trim();
    const right = clean.substring(slash + 1).trim();
    const denom = /^[+-]?\d+$/.test(right) ? parseInt(right, 10) : 0;
    return { localId: left, setCardCount: denom, displayNumber: `${left}/${right}` };
  }
  return { localId: clean, setCardCount: 0, displayNumber: clean };
}

const str = (v: unknown, d = ''): string => (typeof v === 'string' ? v : v == null ? d : String(v));
const optStr = (v: unknown): string | null => (typeof v === 'string' ? v : null);
const optLong = (v: unknown): number | null => {
  if (v == null || v === '') return null;
  const n = typeof v === 'number' ? v : Number(v);
  return Number.isFinite(n) ? Math.trunc(n) : null;
};
const asArray = (v: unknown): Record<string, unknown>[] =>
  Array.isArray(v) ? (v.filter((x) => x && typeof x === 'object') as Record<string, unknown>[]) : [];

async function toJSZip(input: ZipInput): Promise<JSZip> {
  try {
    return await JSZip.loadAsync(input as Blob);
  } catch {
    throw new Error('Nie udało się otworzyć wybranego pliku modułu (to nie jest poprawne archiwum ZIP).');
  }
}

async function readJsonEntry(zip: JSZip, path: string): Promise<unknown> {
  const entry = zip.file(path);
  if (!entry) throw new Error(`Brak pliku ${path}`);
  const text = await entry.async('string');
  if (text.length > MAX_JSON_ENTRY_BYTES) throw new Error('Plik JSON w archiwum przekracza dozwolony rozmiar.');
  return JSON.parse(text.charCodeAt(0) === 0xfeff ? text.slice(1) : text);
}

/** Derive a logical base era ID from a part/module ID (e.g. "SV_JP_P1" -> "SV_JP", "ME" -> "ME"). */
export function baseEraIdFromModuleId(moduleId: string): string {
  return moduleId.trim().replace(/_P\d+$/i, '').toUpperCase();
}

/** Shared raw JSON -> ParsedModuleCatalog builder used by both JSZip local import and Web Worker fflate import. */
export function buildParsedCatalogFromRaw(input: {
  moduleId: string;
  builtAt: string;
  schemaVersion: string;
  rawSets: Record<string, unknown>[];
  rawCards: Record<string, unknown>[];
  rawSealed: Record<string, unknown>[];
  mediaRelPaths: Iterable<string>;
  rootPrefix: string;
  eraLabelOverride?: string;
}): ParsedModuleCatalog {
  const { moduleId, builtAt, schemaVersion, rawSets, rawCards, rawSealed, mediaRelPaths, rootPrefix, eraLabelOverride } = input;
  const mediaPrefix = moduleMediaPrefix(moduleId);
  const mediaPaths = new Map<string, string>();
  for (const rel of mediaRelPaths) mediaPaths.set(rel, mediaPrefix + rel);
  const now = Date.now();

  const activeRawSets = rawSets.filter((dto) => {
    const lang = str(dto.language, 'en').trim().toLowerCase();
    return str(dto.id).trim() !== '' && !lang.startsWith('zh') && lang !== 'cn' && lang !== 'chinese';
  });

  const resolveImageFile = (rawImagePath: unknown): string | null => {
    const clean = sanitizeZipEntryPath(str(rawImagePath));
    if (clean == null) return null;
    const fullRel = rootPrefix ? `${rootPrefix}/${clean}` : clean;
    return mediaPaths.get(fullRel) ?? mediaPaths.get(clean) ?? null;
  };

  const cardsBySetId = new Map<string, Record<string, unknown>[]>();
  for (const c of rawCards) {
    const k = str(c.setId).trim();
    const arr = cardsBySetId.get(k);
    if (arr) arr.push(c);
    else cardsBySetId.set(k, [c]);
  }

  const setsById = new Map<string, SetEntity>();
  const setCodeById = new Map<string, string>();
  const eraCounts = new Map<string, number>();

  for (const dto of activeRawSets) {
    const setId = str(dto.id).trim();
    const rawLang = str(dto.language, 'en').trim().toLowerCase();
    const lang = rawLang === 'jp' || rawLang === 'ja' || rawLang === 'japanese' ? 'ja' : 'en';
    const name = str(dto.name).trim() || setId;
    const code = optStr(dto.code)?.trim();
    const apiSetId = code ? code : setId;
    const releaseDate = normalizeReleaseDate(optStr(dto.releaseDate));
    const logoUrl = dto.imagePath != null ? resolveImageFile(dto.imagePath) : null;
    const setCards = cardsBySetId.get(setId) ?? [];
    const totalCount = setCards.length;
    const uniqueNumbers = new Set<string>();
    for (const c of setCards) {
      const n = optStr(c.number)?.trim();
      if (n) uniqueNumbers.add(n);
    }
    const uniqueCount = uniqueNumbers.size > 0 ? uniqueNumbers.size : totalCount;
    const era = (optStr(dto.era) ?? '').trim();
    if (era) eraCounts.set(era, (eraCounts.get(era) ?? 0) + 1);
    setCodeById.set(setId, apiSetId);
    setsById.set(
      setId,
      makeSet({
        setId,
        name,
        logoUrl,
        symbolUrl: null,
        officialCount: uniqueCount,
        totalCount,
        releaseDate,
        cardsSynced: true,
        updatedAt: now,
        language: lang,
        apiSetId,
      }),
    );
  }

  let eraLabel = eraLabelOverride?.trim() || moduleId;
  if (!eraLabelOverride?.trim()) {
    let bestEra = -1;
    for (const [era, n] of eraCounts) {
      if (n > bestEra) {
        bestEra = n;
        eraLabel = era;
      }
    }
  }

  const cards: CardCatalogEntity[] = [];
  const seenCardIds = new Set<string>();
  for (const dto of rawCards) {
    const cardId = str(dto.id).trim();
    const setId = str(dto.setId).trim();
    if (!cardId || seenCardIds.has(cardId)) continue;
    seenCardIds.add(cardId);
    const setEntity = setsById.get(setId);
    if (!setEntity) continue;
    const rawNumber = (optStr(dto.number) ?? '').trim();
    let parts: ParsedNumberParts;
    if (rawNumber) {
      parts = parseCardNumber(rawNumber, setEntity.officialCount);
    } else {
      const i = cardId.lastIndexOf('-');
      const fallbackLocal = (i >= 0 ? cardId.substring(i + 1) : cardId) || cardId;
      parts = { localId: fallbackLocal, setCardCount: 0, displayNumber: fallbackLocal };
    }
    const pid = optLong(dto.cardmarketId);
    const rawPrintings = Array.isArray(dto.printings)
      ? dto.printings.map((p) => String(p).trim().toLowerCase()).filter(Boolean)
      : [];
    const hasNormal =
      rawPrintings.length === 0 ||
      rawPrintings.some((p) => p === 'normal' || p === 'non-holo' || p === 'nonholo');
    const hasHolo =
      rawPrintings.length === 0 ||
      rawPrintings.some((p) => p.includes('holo') && !p.includes('reverse'));
    const hasReverse =
      rawPrintings.length === 0 ||
      rawPrintings.some((p) => p.includes('reverse'));
    cards.push(
      makeCard({
        cardId,
        setId,
        setName: setEntity.name,
        localId: parts.localId,
        setCardCount: parts.setCardCount,
        displayNumber: parts.displayNumber,
        name: str(dto.name).trim() || cardId,
        rarity: (optStr(dto.rarity) ?? '').trim(),
        category: 'Pokemon',
        imageUrl: resolveImageFile(dto.imagePath),
        hasNormal,
        hasHolo,
        hasReverse,
        hasFirstEdition: rawPrintings.some((p) => p.includes('1st') || p.includes('first')),
        language: setEntity.language,
        apiCardId: cardId,
        cardmarketProductId: pid != null && pid > 0 ? pid : null,
      }),
    );
  }

  const sealed: SealedProductEntity[] = [];
  const seenSealed = new Set<string>();
  for (const dto of rawSealed) {
    const sealedId = str(dto.id).trim();
    const setId = str(dto.setId).trim();
    if (!sealedId || seenSealed.has(sealedId)) continue;
    seenSealed.add(sealedId);
    const setEntity = setsById.get(setId);
    if (!setEntity) continue;
    const pid = optLong(dto.cardmarketId);
    sealed.push(
      makeSealed({
        sealedId,
        setId,
        setName: setEntity.name,
        setCode: setCodeById.get(setId) ?? setId,
        name: str(dto.name).trim() || sealedId,
        imageUrl: resolveImageFile(dto.imagePath),
        language: setEntity.language,
        cardmarketProductId: pid != null && pid > 0 ? pid : null,
      }),
    );
  }

  if (setsById.size === 0) throw new Error(`Moduł ${moduleId} nie zawiera żadnych obsługiwanych setów.`);

  return {
    moduleId,
    eraLabel,
    builtAt,
    schemaVersion,
    sets: [...setsById.values()],
    cards,
    sealedProducts: sealed,
    mediaPaths,
  };
}

/** Save a parsed module catalog into IndexedDB (shared by local ZIP & remote catalog worker import). */
export async function commitParsedModuleToDb(
  rawParsed: ParsedModuleCatalog,
  opts: { eraId?: string; extractedImagesCount?: number; sha256?: string } = {},
): Promise<ModuleImportStats> {
  const allModules = await dao.queryInstalledModules();
  const prev = allModules.find((m) => m.moduleId.toLowerCase() === rawParsed.moduleId.toLowerCase());
  const otherModuleSetIds = new Set<string>();
  for (const m of allModules) {
    if (m.moduleId.toLowerCase() === rawParsed.moduleId.toLowerCase()) continue;
    for (const sid of m.setIds) otherModuleSetIds.add(sid);
  }
  const parsed = resolveModuleIdConflicts(rawParsed, otherModuleSetIds);

  const now = Date.now();
  const importedSetIds = new Set(parsed.sets.map((s) => s.setId));
  const importedCardIds = new Set(parsed.cards.map((c) => c.cardId));
  const importedSealedIds = new Set(parsed.sealedProducts.map((s) => s.sealedId));
  const prevSetIds = prev?.setIds ?? [];
  const eraId = opts.eraId ?? baseEraIdFromModuleId(parsed.moduleId);

  const stats: ModuleImportStats = {
    moduleId: parsed.moduleId,
    eraId,
    eraLabel: parsed.eraLabel,
    builtAt: parsed.builtAt,
    schemaVersion: parsed.schemaVersion,
    setsCount: parsed.sets.length,
    cardsCount: parsed.cards.length,
    sealedCount: parsed.sealedProducts.length,
    setIds: parsed.sets.map((s) => s.setId),
    extractedImagesCount: opts.extractedImagesCount ?? parsed.mediaPaths.size,
    importedAtMillis: now,
  };

  await withTransaction(async () => {
    const existingCards = new Map<string, CardCatalogEntity>();
    for (const ch of chunked(parsed.cards.map((c) => c.cardId))) {
      for (const c of await dao.getCardsByIdsOnce(ch)) existingCards.set(c.cardId, c);
    }
    const existingSealed = new Map<string, SealedProductEntity>();
    for (const ch of chunked(parsed.sealedProducts.map((s) => s.sealedId))) {
      for (const s of await dao.getSealedByIdsOnce(ch)) existingSealed.set(s.sealedId, s);
    }

    const mergedCards = parsed.cards.map((fresh) => {
      const old = existingCards.get(fresh.cardId);
      return old
        ? {
            ...fresh,
            manualPricePln: old.manualPricePln,
            trendEur: old.trendEur,
            trendHoloEur: old.trendHoloEur,
            avg7Eur: old.avg7Eur,
            lowEur: old.lowEur,
            lowHoloEur: old.lowHoloEur,
            cardmarketUpdated: old.cardmarketUpdated,
            priceUpdatedAt: old.priceUpdatedAt,
          }
        : fresh;
    });
    const mergedSealed = parsed.sealedProducts.map((fresh) => {
      const old = existingSealed.get(fresh.sealedId);
      return old
        ? {
            ...fresh,
            manualPricePln: old.manualPricePln,
            trendEur: old.trendEur,
            avg7Eur: old.avg7Eur,
            lowEur: old.lowEur,
            priceUpdatedAt: old.priceUpdatedAt,
          }
        : fresh;
    });

    if (prevSetIds.length > 0) {
      const staleSetIds = prevSetIds.filter((id) => !importedSetIds.has(id));
      for (const ch of chunked(staleSetIds)) await dao.deleteSetsByIds(ch);
      const prevCardIds: string[] = [];
      for (const ch of chunked(prevSetIds)) prevCardIds.push(...(await dao.getCardIdsBySetIdsOnce(ch)));
      for (const ch of chunked(prevCardIds.filter((id) => !importedCardIds.has(id)))) {
        await dao.deleteUnownedCardsByIds(ch);
      }
      const prevSealedIds: string[] = [];
      for (const ch of chunked(prevSetIds)) prevSealedIds.push(...(await dao.getSealedIdsBySetIdsOnce(ch)));
      for (const ch of chunked(prevSealedIds.filter((id) => !importedSealedIds.has(id)))) {
        await dao.deleteSealedByIds(ch);
      }
    }

    for (const ch of chunked(parsed.sets, BATCH_SIZE)) await dao.upsertSets(ch);
    for (const ch of chunked(mergedCards, BATCH_SIZE)) await dao.upsertCards(ch);
    for (const ch of chunked(mergedSealed, BATCH_SIZE)) await dao.upsertSealedProducts(ch);

    await db.installed_modules.put({
      moduleId: stats.moduleId,
      eraId: stats.eraId,
      eraLabel: stats.eraLabel,
      builtAt: stats.builtAt,
      schemaVersion: stats.schemaVersion,
      setsCount: stats.setsCount,
      cardsCount: stats.cardsCount,
      sealedCount: stats.sealedCount,
      setIds: stats.setIds,
      importedAtMillis: stats.importedAtMillis,
      sha256: opts.sha256 ?? '',
    });
  });

  // Remove media of older version of this module that is no longer referenced
  const keep = new Set(parsed.mediaPaths.values());
  const existingKeys = (await db.media.where('moduleId').equals(parsed.moduleId).primaryKeys()) as string[];
  const stale = existingKeys.filter((k) => !keep.has(k));
  if (stale.length > 0) await db.media.bulkDelete(stale);
  clearImageCache();

  return stats;
}

/** Parse the zip into entities (no DB / media writes). Exposed for tests. */
export async function parseModuleArchive(
  zip: JSZip,
): Promise<ParsedModuleCatalog> {
  const jsonKeys = new Set<string>();
  const mediaRel = new Set<string>();
  zip.forEach((relPath, entry) => {
    if (entry.dir) return;
    const norm = sanitizeZipEntryPath(relPath);
    if (norm == null || shouldSkipZipEntry(norm)) return;
    const fileName = norm.substring(norm.lastIndexOf('/') + 1);
    if (fileName === MANIFEST_FILE || fileName === SET_INFO_FILE || fileName === CARD_INFO_FILE || fileName === SEALED_INFO_FILE) {
      jsonKeys.add(norm);
    } else if (isExtractableMediaPath(norm)) {
      mediaRel.add(norm);
    }
  });

  const manifestKey = [...jsonKeys].find((k) => k === MANIFEST_FILE || k.endsWith(`/${MANIFEST_FILE}`));
  if (!manifestKey) throw new Error('Nie znaleziono pliku manifest.json w archiwum modułu.');
  const slash = manifestKey.lastIndexOf('/');
  const rootPrefix = slash < 0 ? '' : manifestKey.substring(0, slash);
  const rootKey = (f: string) => (rootPrefix ? `${rootPrefix}/${f}` : f);

  const manifestRaw = (await readJsonEntry(zip, manifestKey)) as Record<string, unknown> | null;
  if (!manifestRaw || typeof manifestRaw !== 'object') throw new Error('Nieprawidłowy plik manifest.json.');
  const moduleId = str(manifestRaw.moduleId).trim();
  if (!moduleId) throw new Error('Brak pola moduleId w manifest.json.');
  const builtAt = str(manifestRaw.builtAt);
  const schemaVersion = str(manifestRaw.schemaVersion, '1.0.0') || '1.0.0';

  if (!jsonKeys.has(rootKey(SET_INFO_FILE))) throw new Error(`Nie znaleziono pliku set_info.json w module ${moduleId}.`);
  if (!jsonKeys.has(rootKey(CARD_INFO_FILE))) throw new Error(`Nie znaleziono pliku card_info.json w module ${moduleId}.`);

  const rawSets = asArray(await readJsonEntry(zip, rootKey(SET_INFO_FILE)));
  const rawCards = asArray(await readJsonEntry(zip, rootKey(CARD_INFO_FILE)));
  const rawSealed = jsonKeys.has(rootKey(SEALED_INFO_FILE))
    ? asArray(await readJsonEntry(zip, rootKey(SEALED_INFO_FILE)))
    : [];

  return buildParsedCatalogFromRaw({
    moduleId,
    builtAt,
    schemaVersion,
    rawSets,
    rawCards,
    rawSealed,
    mediaRelPaths: mediaRel,
    rootPrefix,
  });
}

/**
 * Resolve primary-key collisions across modules (e.g. SV.zip SV10 vs SV_JP.zip SV10).
 * Keeps display set code (apiSetId) & apiCardId intact while namespacing setId/cardId/sealedId.
 */
export function resolveModuleIdConflicts(
  parsed: ParsedModuleCatalog,
  otherModuleSetIds: ReadonlySet<string>,
): ParsedModuleCatalog {
  const moduleTag = sanitizeModuleDirName(parsed.moduleId).toUpperCase();
  const setIdRemap = new Map<string, string>();
  const occupied = new Set<string>(otherModuleSetIds);

  const resolvedSets = parsed.sets.map((set) => {
    const isNonEnglish = set.language.toLowerCase() !== 'en';
    const needsNamespace =
      (isNonEnglish && !set.setId.toUpperCase().startsWith(`${moduleTag}_`)) || occupied.has(set.setId);
    if (needsNamespace) {
      let candidate = `${moduleTag}_${set.setId}`;
      let suffix = 2;
      while (occupied.has(candidate)) {
        candidate = `${moduleTag}_${set.setId}_${suffix}`;
        suffix++;
      }
      setIdRemap.set(set.setId, candidate);
      occupied.add(candidate);
      return { ...set, setId: candidate };
    }
    occupied.add(set.setId);
    return set;
  });

  if (setIdRemap.size === 0) return parsed;

  const resolvedCards = parsed.cards.map((card) => {
    const newSetId = setIdRemap.get(card.setId);
    if (!newSetId) return card;
    return {
      ...card,
      cardId: `${newSetId}__${card.cardId}`,
      setId: newSetId,
      apiCardId: card.apiCardId || card.cardId,
    };
  });

  const resolvedSealed = parsed.sealedProducts.map((sealed) => {
    const newSetId = setIdRemap.get(sealed.setId);
    if (!newSetId) return sealed;
    return {
      ...sealed,
      sealedId: `${newSetId}__${sealed.sealedId}`,
      setId: newSetId,
    };
  });

  return {
    ...parsed,
    sets: resolvedSets,
    cards: resolvedCards,
    sealedProducts: resolvedSealed,
  };
}

/**
 * Import a module zip: stores images + sets/cards/sealed, preserves existing prices/manual overrides,
 * resolves cross-module ID conflicts, removes stale entries of the previous version of THIS module,
 * records `installed_modules` row. Never throws – returns Result.
 */
export async function importModuleZip(
  input: ZipInput,
  onProgress?: (p: ImportProgress) => void,
): Promise<Result<ModuleImportStats>> {
  try {
    onProgress?.({ phase: 'reading', done: 0, total: 1 });
    const zip = await toJSZip(input);
    const rawParsed = await parseModuleArchive(zip);

    const allModules = await dao.queryInstalledModules();
    const prev = allModules.find((m) => m.moduleId.toLowerCase() === rawParsed.moduleId.toLowerCase());
    const otherModuleSetIds = new Set<string>();
    for (const m of allModules) {
      if (m.moduleId.toLowerCase() === rawParsed.moduleId.toLowerCase()) continue;
      for (const sid of m.setIds) otherModuleSetIds.add(sid);
    }
    const parsed = resolveModuleIdConflicts(rawParsed, otherModuleSetIds);

    // 1) media (before DB so that DB never points to missing images)
    const relPaths = [...parsed.mediaPaths.keys()];
    let done = 0;
    for (const batch of chunked(relPaths, IMAGE_WRITE_BATCH)) {
      const recs: MediaRecord[] = [];
      for (const rel of batch) {
        const entry = zip.file(rel) ?? zip.file(rel.replace(/\//g, '\\'));
        if (!entry) continue;
        const raw = await entry.async('blob');
        recs.push({
          path: parsed.mediaPaths.get(rel)!,
          moduleId: parsed.moduleId,
          blob: new Blob([raw], { type: mediaMime(rel) }),
        });
      }
      await db.media.bulkPut(recs);
      done += batch.length;
      onProgress?.({ phase: 'images', done, total: relPaths.length });
    }

    // 2) DB
    onProgress?.({ phase: 'database', done: 0, total: 1 });
    const now = Date.now();
    const importedSetIds = new Set(parsed.sets.map((s) => s.setId));
    const importedCardIds = new Set(parsed.cards.map((c) => c.cardId));
    const importedSealedIds = new Set(parsed.sealedProducts.map((s) => s.sealedId));

    const prevSetIds = prev?.setIds ?? [];

    const stats: ModuleImportStats = {
      moduleId: parsed.moduleId,
      eraId: baseEraIdFromModuleId(parsed.moduleId),
      eraLabel: parsed.eraLabel,
      builtAt: parsed.builtAt,
      schemaVersion: parsed.schemaVersion,
      setsCount: parsed.sets.length,
      cardsCount: parsed.cards.length,
      sealedCount: parsed.sealedProducts.length,
      setIds: parsed.sets.map((s) => s.setId),
      extractedImagesCount: parsed.mediaPaths.size,
      importedAtMillis: now,
    };

    await withTransaction(async () => {
      const existingCards = new Map<string, CardCatalogEntity>();
      for (const ch of chunked(parsed.cards.map((c) => c.cardId))) {
        for (const c of await dao.getCardsByIdsOnce(ch)) existingCards.set(c.cardId, c);
      }
      const existingSealed = new Map<string, SealedProductEntity>();
      for (const ch of chunked(parsed.sealedProducts.map((s) => s.sealedId))) {
        for (const s of await dao.getSealedByIdsOnce(ch)) existingSealed.set(s.sealedId, s);
      }

      const mergedCards = parsed.cards.map((fresh) => {
        const old = existingCards.get(fresh.cardId);
        return old
          ? {
              ...fresh,
              manualPricePln: old.manualPricePln,
              trendEur: old.trendEur,
              trendHoloEur: old.trendHoloEur,
              avg7Eur: old.avg7Eur,
              lowEur: old.lowEur,
              lowHoloEur: old.lowHoloEur,
              cardmarketUpdated: old.cardmarketUpdated,
              priceUpdatedAt: old.priceUpdatedAt,
            }
          : fresh;
      });
      const mergedSealed = parsed.sealedProducts.map((fresh) => {
        const old = existingSealed.get(fresh.sealedId);
        return old
          ? {
              ...fresh,
              manualPricePln: old.manualPricePln,
              trendEur: old.trendEur,
              avg7Eur: old.avg7Eur,
              lowEur: old.lowEur,
              priceUpdatedAt: old.priceUpdatedAt,
            }
          : fresh;
      });

      if (prevSetIds.length > 0) {
        const staleSetIds = prevSetIds.filter((id) => !importedSetIds.has(id));
        for (const ch of chunked(staleSetIds)) await dao.deleteSetsByIds(ch);
        const prevCardIds: string[] = [];
        for (const ch of chunked(prevSetIds)) prevCardIds.push(...(await dao.getCardIdsBySetIdsOnce(ch)));
        for (const ch of chunked(prevCardIds.filter((id) => !importedCardIds.has(id)))) {
          await dao.deleteUnownedCardsByIds(ch);
        }
        const prevSealedIds: string[] = [];
        for (const ch of chunked(prevSetIds)) prevSealedIds.push(...(await dao.getSealedIdsBySetIdsOnce(ch)));
        for (const ch of chunked(prevSealedIds.filter((id) => !importedSealedIds.has(id)))) {
          await dao.deleteSealedByIds(ch);
        }
      }

      for (const ch of chunked(parsed.sets, BATCH_SIZE)) await dao.upsertSets(ch);
      for (const ch of chunked(mergedCards, BATCH_SIZE)) await dao.upsertCards(ch);
      for (const ch of chunked(mergedSealed, BATCH_SIZE)) await dao.upsertSealedProducts(ch);

      await db.installed_modules.put({
        moduleId: stats.moduleId,
        eraId: stats.eraId,
        eraLabel: stats.eraLabel,
        builtAt: stats.builtAt,
        schemaVersion: stats.schemaVersion,
        setsCount: stats.setsCount,
        cardsCount: stats.cardsCount,
        sealedCount: stats.sealedCount,
        setIds: stats.setIds,
        importedAtMillis: stats.importedAtMillis,
      });
    });

    // 3) remove media of older version of this module that is no longer referenced
    const keep = new Set(parsed.mediaPaths.values());
    const existingKeys = (await db.media.where('moduleId').equals(parsed.moduleId).primaryKeys()) as string[];
    const stale = existingKeys.filter((k) => !keep.has(k));
    if (stale.length > 0) await db.media.bulkDelete(stale);
    clearImageCache();

    onProgress?.({ phase: 'done', done: 1, total: 1 });
    return ok(stats);
  } catch (e) {
    return fail(e);
  }
}

/** Fast chunked deletion of a module's media blobs from IndexedDB (never locks other tables). */
async function deleteMediaForModule(moduleId: string): Promise<void> {
  const keys = (await db.media.where('moduleId').equals(moduleId).primaryKeys()) as string[];
  for (const ch of chunked(keys, 300)) {
    await db.media.bulkDelete(ch);
  }
}

/**
 * Removes a module's sets, unowned cards/sealed, meta row and media blobs.
 * Computes owned IDs once and keeps media deletion outside the metadata transaction
 * so uninstalling large eras feels instant on both iOS Safari and Android Chrome.
 */
export async function deleteModuleData(
  moduleId: string,
  moduleSetIds: string[],
  opts: { deferMedia?: boolean } = {},
): Promise<void> {
  await db.transaction(
    'rw',
    [db.sets_cache, db.cards_catalog, db.sealed_products, db.collection_items, db.sealed_collection_items, db.installed_modules],
    async () => {
      if (moduleSetIds.length > 0) {
        const ownedCards = new Set((await db.collection_items.orderBy('cardId').uniqueKeys()) as string[]);
        const ownedSealed = new Set((await db.sealed_collection_items.orderBy('sealedId').uniqueKeys()) as string[]);

        const cardIds = (await db.cards_catalog.where('setId').anyOf(moduleSetIds).primaryKeys()) as string[];
        const unownedCards = cardIds.filter((id) => !ownedCards.has(id));
        for (const ch of chunked(unownedCards, 500)) await db.cards_catalog.bulkDelete(ch);

        const sealedIds = (await db.sealed_products.where('setId').anyOf(moduleSetIds).primaryKeys()) as string[];
        const unownedSealed = sealedIds.filter((id) => !ownedSealed.has(id));
        for (const ch of chunked(unownedSealed, 500)) await db.sealed_products.bulkDelete(ch);

        await db.sets_cache.bulkDelete(moduleSetIds);
      }
      await db.installed_modules.delete(moduleId);
    },
  );
  clearImageCache();

  if (opts.deferMedia) {
    void deleteMediaForModule(moduleId).catch(() => undefined);
  } else {
    await deleteMediaForModule(moduleId);
  }
}

/** Remove all imported catalog data (sets, unowned cards/sealed, media, module list). Owned items are kept. */
export async function clearImportedCatalog(): Promise<void> {
  await withTransaction(async () => {
    await dao.clearSets();
    const cardIds = await dao.getAllCardIdsOnce();
    for (const ch of chunked(cardIds)) await dao.deleteUnownedCardsByIds(ch);
    const sealedIds = await dao.getAllSealedIdsOnce();
    for (const ch of chunked(sealedIds)) await dao.deleteSealedByIds(ch);
    await db.media.clear();
    await db.installed_modules.clear();
  });
  clearImageCache();
}
