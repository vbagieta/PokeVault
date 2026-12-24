// 1:1 port of com.example.data.source.DatabaseZipImporter using streaming fflate Unzip

import { Unzip, UnzipInflate } from 'fflate';
import {
  CardCatalogEntity,
  isDigitalOnlySet,
  SealedProductEntity,
  SetEntity,
} from '../domain/models';
import { getDb } from './db';
import { deleteMediaByPrefix, guessMimeType, makeMediaUri } from './mediaStore';

interface SetInfoJsonDto {
  setName?: string;
  releaseDate?: string | null;
  imagePath?: string | null;
  totalCards?: number | null;
  uniqueCards?: number | null;
}

interface ZipCardDto {
  setCode?: string;
  productName?: string;
  number?: string;
  rarity?: string;
  cardType?: string;
  variants?: string[] | null;
  imagePath?: string;
  language?: string | null;
  productId?: number | null;
}

interface ZipSealedDto {
  setCode?: string;
  productName?: string;
  imagePath?: string;
  productId?: number | null;
}

interface DatabaseDataJsonDto {
  cards?: ZipCardDto[];
  sealed?: ZipSealedDto[];
}

interface ModuleManifestDto {
  moduleId?: string;
  builtAt?: string;
  schemaVersion?: string;
}

interface ModuleSetInfoDto {
  id?: string;
  name?: string;
  era?: string | null;
  language?: string;
  code?: string | null;
  releaseDate?: string | null;
  imagePath?: string | null;
}

interface ModuleCardInfoDto {
  id?: string;
  setId?: string;
  name?: string;
  number?: string | null;
  rarity?: string | null;
  printings?: string[] | null;
  cardmarketId?: number | null;
  imagePath?: string;
}

interface ModuleSealedInfoDto {
  id?: string;
  setId?: string;
  name?: string;
  cardmarketId?: number | null;
  imagePath?: string;
}

export interface ModuleImportStats {
  moduleId: string;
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

export interface ParsedNumberParts {
  localId: string;
  setCardCount: number;
  displayNumber: string;
}

interface ParsedVariants {
  hasNormal: boolean;
  hasHolo: boolean;
  hasReverse: boolean;
  hasFirstEdition: boolean;
}

const MANIFEST_FILE = 'manifest.json';
const SET_INFO_FILE = 'set_info.json';
const CARD_INFO_FILE = 'card_info.json';
const SEALED_INFO_FILE = 'sealed_info.json';
const DATA_FILE = 'data.json';
const DEFAULT_SET_ICON_FILE = 'set_icon.webp';
const ISO_DATE_PREFIX_REGEX = /^(\d{4})[-/](\d{1,2})[-/](\d{1,2})/;
const NON_SLUG_REGEX = /[^a-z0-9._-]+/g;
const WHITESPACE_REGEX = /\s+/;
const NON_ALNUM_REGEX = /[^A-Za-z0-9]/g;
const CHUNK_FEED_SIZE = 512 * 1024;
const MEDIA_BATCH_COUNT = 50;
const MEDIA_BATCH_BYTES = 2 * 1024 * 1024;

export function sanitizeModuleDirName(moduleId: string): string {
  return (
    moduleId
      .trim()
      .toLowerCase()
      .replace(NON_SLUG_REGEX, '_')
      .replace(/^_+|_+$/g, '') || 'module'
  );
}

function sanitizeZipEntryPath(rawName: string): string | null {
  const unified = rawName.replace(/\\/g, '/').trim().replace(/^\/+/, '');
  if (!unified) return null;
  const segments = unified.split('/');
  if (segments.some((s) => s === '..' || s === '.' || s.length === 0)) return null;
  return segments.join('/');
}

function sanitizeRelativeAssetPath(rawPath: string | null | undefined): string | null {
  if (!rawPath) return null;
  const clean = rawPath.replace(/\\/g, '/').trim().replace(/^\/+/, '');
  if (!clean) return null;
  const segments = clean.split('/');
  if (segments.some((s) => s === '..' || s === '.' || s.length === 0)) return null;
  return segments.join('/');
}

function shouldSkipZipEntry(path: string): boolean {
  return path.startsWith('__MACOSX/') || path.includes('/._') || path.startsWith('._');
}

function isExtractableMediaPath(path: string): boolean {
  const lower = path.toLowerCase();
  return lower.endsWith('.webp') || lower.endsWith('.png') || lower.endsWith('.jpg') || lower.endsWith('.jpeg');
}

export function normalizeReleaseDate(rawDate: string | null | undefined): string {
  const clean = (rawDate ?? '').trim();
  if (!clean) return '';
  const match = ISO_DATE_PREFIX_REGEX.exec(clean);
  if (!match) return clean;
  return `${match[1]}-${match[2].padStart(2, '0')}-${match[3].padStart(2, '0')}`;
}

export function parseCardNumber(rawNumber: string, fallbackIndex: number): ParsedNumberParts {
  const clean = (rawNumber ?? '').trim().replace(/^#/, '').trim();
  if (!clean) {
    return {
      localId: String(fallbackIndex).padStart(3, '0'),
      setCardCount: 0,
      displayNumber: '—',
    };
  }
  const slashIdx = clean.indexOf('/');
  if (slashIdx >= 1 && slashIdx < clean.length - 1) {
    const left = clean.slice(0, slashIdx).trim();
    const right = clean.slice(slashIdx + 1).trim();
    const denom = /^\d+$/.test(right) ? parseInt(right, 10) : 0;
    return {
      localId: left,
      setCardCount: Number.isNaN(denom) ? 0 : denom,
      displayNumber: `${left}/${right}`,
    };
  }
  return { localId: clean, setCardCount: 0, displayNumber: clean };
}

function inferVariants(rarity: string, cardType: string): [boolean, boolean, boolean] {
  const r = rarity.trim().toLowerCase();
  const t = cardType.trim().toLowerCase();
  if (t === 'energy' && (!r || r === 'common' || r === 'basic energy' || r === 'unknown')) {
    return [true, false, false];
  }
  if (
    r.includes('special illustration') ||
    r.includes('illustration rare') ||
    r.includes('hyper') ||
    r.includes('secret') ||
    r.includes('ultra') ||
    r.includes('double rare') ||
    r.includes('shiny') ||
    r.includes('radiant') ||
    r.includes('amazing') ||
    r.includes('ace spec') ||
    r.includes('full art') ||
    r.includes('classic') ||
    r.includes('promo') ||
    r.includes('vmax') ||
    r.includes('vstar')
  ) {
    return [false, true, false];
  }
  if (r.includes('holo')) return [false, true, true];
  if (r === 'common' || r === 'uncommon' || r === 'rare') return [true, false, true];
  return [true, false, false];
}

export function resolveCardVariants(
  explicitVariants: string[] | null | undefined,
  rarity: string,
  cardType: string
): ParsedVariants {
  const cleaned = (explicitVariants ?? []).map((v) => v.trim().toLowerCase()).filter(Boolean);
  if (cleaned.length > 0) {
    let hasNormal = false;
    let hasHolo = false;
    let hasReverse = false;
    let hasFirstEdition = false;
    for (const token of cleaned) {
      if (token === 'normal' || token === 'standard') hasNormal = true;
      else if (token.includes('reverse')) hasReverse = true;
      else if (token.includes('1st') || token.includes('first')) hasFirstEdition = true;
      else if (token.includes('holo') || token.includes('foil') || token.includes('stamped') || token.includes('promo')) {
        hasHolo = true;
      } else {
        hasNormal = true;
      }
    }
    if (!hasNormal && !hasHolo && !hasReverse && !hasFirstEdition) hasNormal = true;
    return { hasNormal, hasHolo, hasReverse, hasFirstEdition };
  }
  const [hasNormal, hasHolo, hasReverse] = inferVariants(rarity, cardType);
  return { hasNormal, hasHolo, hasReverse, hasFirstEdition: false };
}

function inferLanguageFromZipPath(setPrefix: string): string | null {
  const segments = setPrefix
    .replace(/\\/g, '/')
    .split('/')
    .map((s) => s.trim().toLowerCase())
    .filter(Boolean);
  for (const seg of segments) {
    if (seg === 'japanese' || seg === 'ja' || seg === 'jp' || seg === 'jpn') return 'ja';
    if (seg === 'english' || seg === 'en' || seg === 'eng') return 'en';
  }
  return null;
}

function inferSetLanguage(
  explicitLang: string | null | undefined,
  setName: string,
  sampleCardNames: string[]
): string | null {
  if (explicitLang && explicitLang.trim()) {
    const lower = explicitLang.trim().toLowerCase();
    if (lower.startsWith('zh')) return null;
    return lower === 'ja' || lower === 'jp' ? 'ja' : 'en';
  }
  const combined = `${setName} ${sampleCardNames.join(' ')}`;
  let hasKana = false;
  let hasHan = false;
  for (let i = 0; i < combined.length; i++) {
    const code = combined.charCodeAt(i);
    if (
      (code >= 0x3040 && code <= 0x309f) ||
      (code >= 0x30a0 && code <= 0x30ff) ||
      (code >= 0xff65 && code <= 0xff9f)
    ) {
      hasKana = true;
    } else if (
      (code >= 0x4e00 && code <= 0x9fff) ||
      (code >= 0x3400 && code <= 0x4dbf)
    ) {
      hasHan = true;
    }
  }
  if (hasKana) return 'ja';
  if (hasHan) return null;
  return 'en';
}

function slugifySetId(rawFolder: string): string {
  const slug = rawFolder
    .trim()
    .toLowerCase()
    .replace(NON_SLUG_REGEX, '-')
    .replace(/^-+|-+$/g, '');
  return slug || 'imported_set';
}

function deriveSetCodeFallback(folderLabel: string): string {
  const first = folderLabel.trim().split(WHITESPACE_REGEX)[0]?.replace(NON_ALNUM_REGEX, '') ?? '';
  return (first.slice(0, 6) || 'SET').toUpperCase();
}

function resolveModuleIdConflicts(
  parsed: {
    moduleId: string;
    eraLabel: string;
    builtAt: string;
    schemaVersion: string;
    sets: SetEntity[];
    cards: CardCatalogEntity[];
    sealedProducts: SealedProductEntity[];
  },
  otherModuleSetIds: Set<string>
) {
  const moduleTag = sanitizeModuleDirName(parsed.moduleId).toUpperCase();
  const setIdRemap = new Map<string, string>();
  const occupied = new Set<string>(otherModuleSetIds);

  const resolvedSets = parsed.sets.map((set) => {
    const isNonEnglish = set.language.toLowerCase() !== 'en';
    const needsNamespace =
      (isNonEnglish && !set.setId.toUpperCase().startsWith(`${moduleTag}_`)) ||
      occupied.has(set.setId);
    if (needsNamespace) {
      let candidate = `${moduleTag}_${set.setId}`;
      let suffix = 2;
      while (occupied.has(candidate)) {
        candidate = `${moduleTag}_${set.setId}_${suffix}`;
        suffix += 1;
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

  return { ...parsed, sets: resolvedSets, cards: resolvedCards, sealedProducts: resolvedSealed };
}

function concatUint8(chunks: Uint8Array[]): Uint8Array {
  if (chunks.length === 1) return chunks[0];
  let total = 0;
  for (const c of chunks) total += c.byteLength;
  const out = new Uint8Array(total);
  let off = 0;
  for (const c of chunks) {
    out.set(c, off);
    off += c.byteLength;
  }
  return out;
}

const textDecoder = new TextDecoder('utf-8');

export class DatabaseZipImporter {
  async deleteModuleData(moduleId: string, moduleSetIds: string[]): Promise<void> {
    const db = await getDb();
    const safePrefixes = new Set<string>([`mod:${sanitizeModuleDirName(moduleId)}/`]);
    if (moduleSetIds.length > 0) {
      const setIdSet = new Set(moduleSetIds);

      // Collect owned card/sealed IDs so we preserve items in user's collection
      const ownedCardIds = new Set<string>(
        (await db.getAll('collection')).map((item) => item.cardId)
      );
      const ownedSealedIds = new Set<string>(
        (await db.getAll('sealedCollection')).map((item) => item.sealedId)
      );

      const tx = db.transaction(['sets', 'cards', 'sealedProducts', 'visualHashes'], 'readwrite');
      for (const setId of setIdSet) {
        const setRec = await tx.objectStore('sets').get(setId);
        if (setRec?.logoUrl?.startsWith('media://mod:')) {
          const rest = setRec.logoUrl.slice('media://'.length);
          const slash = rest.indexOf('/');
          if (slash > 0) safePrefixes.add(rest.slice(0, slash + 1));
        }
        await tx.objectStore('sets').delete(setId);
        const cards = await tx.objectStore('cards').index('by_setId').getAll(setId);
        for (const c of cards) {
          if (c.imageUrl?.startsWith('media://mod:') && !ownedCardIds.has(c.cardId)) {
            const rest = c.imageUrl.slice('media://'.length);
            const slash = rest.indexOf('/');
            if (slash > 0) safePrefixes.add(rest.slice(0, slash + 1));
          }
          if (!ownedCardIds.has(c.cardId)) {
            await tx.objectStore('cards').delete(c.cardId);
            await tx.objectStore('visualHashes').delete(c.cardId);
          }
        }
        const sealed = await tx.objectStore('sealedProducts').index('by_setId').getAll(setId);
        for (const sp of sealed) {
          if (!ownedSealedIds.has(sp.sealedId)) {
            await tx.objectStore('sealedProducts').delete(sp.sealedId);
          }
        }
      }
      await tx.done;
    }

    for (const prefix of safePrefixes) {
      await deleteMediaByPrefix(prefix);
    }
  }

  async importModuleBytes(
    zipBytes: Uint8Array,
    previousSetIdsByModuleId: Map<string, string[]>,
    options?: {
      expectedModuleId?: string;
      onProgress?: (fraction: number, label: string) => void;
    }
  ): Promise<ModuleImportStats> {
    const db = await getDb();
    const stagingToken = options?.expectedModuleId
      ? sanitizeModuleDirName(options.expectedModuleId)
      : `local_${Date.now()}`;
    const mediaPrefix = `mod:${stagingToken}/`;

    const jsonEntries = new Map<string, string>();
    const extractedPaths = new Set<string>();
    let pendingMedia: { key: string; blob: Blob; size: number }[] = [];
    let pendingMediaBytes = 0;
    let streamError: Error | null = null;

    const flushMedia = async () => {
      if (pendingMedia.length === 0) return;
      const batch = pendingMedia;
      pendingMedia = [];
      pendingMediaBytes = 0;
      const tx = db.transaction('media', 'readwrite');
      const store = tx.objectStore('media');
      for (const item of batch) {
        store.put(item.blob, item.key);
      }
      await tx.done;
    };

    const unzipper = new Unzip();
    unzipper.register(UnzipInflate);

    unzipper.onfile = (file) => {
      const normalized = sanitizeZipEntryPath(file.name);
      if (!normalized || normalized.endsWith('/') || shouldSkipZipEntry(normalized)) {
        return;
      }
      const fileName = normalized.split('/').pop() ?? '';
      const isJson =
        fileName === MANIFEST_FILE ||
        fileName === SET_INFO_FILE ||
        fileName === CARD_INFO_FILE ||
        fileName === SEALED_INFO_FILE ||
        fileName === DATA_FILE;
      const isMedia = isExtractableMediaPath(normalized);
      if (!isJson && !isMedia) return;

      const chunks: Uint8Array[] = [];
      file.ondata = (err, data, final) => {
        if (err) {
          streamError = err instanceof Error ? err : new Error(String(err));
          return;
        }
        if (data && data.byteLength > 0) {
          chunks.push(data);
        }
        if (final) {
          if (isJson) {
            const bytes = concatUint8(chunks);
            chunks.length = 0;
            jsonEntries.set(normalized, textDecoder.decode(bytes));
          } else {
            const mime = guessMimeType(normalized);
            const blobParts = chunks.map((c) => new Uint8Array(c.buffer, c.byteOffset, c.byteLength) as BlobPart);
            const blob = new Blob(blobParts, { type: mime });
            chunks.length = 0;
            extractedPaths.add(normalized);
            pendingMedia.push({ key: `${mediaPrefix}${normalized}`, blob, size: blob.size });
            pendingMediaBytes += blob.size;
          }
        }
      };
      file.start();
    };

    try {
      const totalLen = zipBytes.byteLength || 1;
      for (let off = 0; off < zipBytes.byteLength; off += CHUNK_FEED_SIZE) {
        const end = Math.min(zipBytes.byteLength, off + CHUNK_FEED_SIZE);
        const isLast = end >= zipBytes.byteLength;
        unzipper.push(zipBytes.subarray(off, end), isLast);
        if (streamError) throw streamError;
        if (pendingMedia.length >= MEDIA_BATCH_COUNT || pendingMediaBytes >= MEDIA_BATCH_BYTES) {
          await flushMedia();
        }
        options?.onProgress?.(Math.min(0.92, end / totalLen), 'Rozpakowywanie…');
        // Yield to UI loop so Safari/Chrome paint progress smoothly
        await new Promise((r) => setTimeout(r, 0));
      }
      await flushMedia();
    } catch (err) {
      await deleteMediaByPrefix(mediaPrefix).catch(() => undefined);
      const msg = err instanceof Error ? err.message : String(err);
      if (/quota/i.test(msg)) {
        throw new Error('Brak miejsca w pamięci przeglądarki. Usuń nieużywane ery i spróbuj ponownie.');
      }
      throw err;
    }

    options?.onProgress?.(0.94, 'Zapisywanie katalogu…');

    const manifestKey = [...jsonEntries.keys()].find(
      (k) => k === MANIFEST_FILE || k.endsWith(`/${MANIFEST_FILE}`)
    );

    const parsed = manifestKey
      ? this.parseModularCatalog(jsonEntries, manifestKey, extractedPaths, mediaPrefix)
      : this.parseLegacyCatalog(jsonEntries, extractedPaths, mediaPrefix, stagingToken);

    const otherModuleSetIds = new Set<string>();
    for (const [modId, setIds] of previousSetIdsByModuleId.entries()) {
      if (modId.toLowerCase() !== parsed.moduleId.toLowerCase()) {
        for (const sid of setIds) otherModuleSetIds.add(sid);
      }
    }
    const resolved = resolveModuleIdConflicts(parsed, otherModuleSetIds);

    const importedSetIds = new Set(resolved.sets.map((s) => s.setId));
    const importedCardIds = new Set(resolved.cards.map((c) => c.cardId));
    const importedSealedIds = new Set(resolved.sealedProducts.map((sp) => sp.sealedId));

    let prevSetIds: string[] = [];
    for (const [modId, setIds] of previousSetIdsByModuleId.entries()) {
      if (modId.toLowerCase() === resolved.moduleId.toLowerCase()) {
        prevSetIds = setIds;
        break;
      }
    }

    // Preserve existing prices & manual overrides
    const ownedCardIds = new Set((await db.getAll('collection')).map((x) => x.cardId));
    const ownedSealedIds = new Set((await db.getAll('sealedCollection')).map((x) => x.sealedId));

    const tx = db.transaction(['sets', 'cards', 'sealedProducts'], 'readwrite');
    const setsStore = tx.objectStore('sets');
    const cardsStore = tx.objectStore('cards');
    const sealedStore = tx.objectStore('sealedProducts');

    const existingCardsMap = new Map<string, CardCatalogEntity>();
    for (const c of resolved.cards) {
      const old = await cardsStore.get(c.cardId);
      if (old) existingCardsMap.set(c.cardId, old);
    }
    const existingSealedMap = new Map<string, SealedProductEntity>();
    for (const sp of resolved.sealedProducts) {
      const old = await sealedStore.get(sp.sealedId);
      if (old) existingSealedMap.set(sp.sealedId, old);
    }

    // Clean stale entries from previous version of this module only
    if (prevSetIds.length > 0) {
      for (const prevSid of prevSetIds) {
        if (otherModuleSetIds.has(prevSid)) continue;
        if (!importedSetIds.has(prevSid)) {
          await setsStore.delete(prevSid);
        }
        const prevCards = await cardsStore.index('by_setId').getAll(prevSid);
        for (const pc of prevCards) {
          if (!importedCardIds.has(pc.cardId) && !ownedCardIds.has(pc.cardId)) {
            await cardsStore.delete(pc.cardId);
          }
        }
        const prevSealed = await sealedStore.index('by_setId').getAll(prevSid);
        for (const psp of prevSealed) {
          if (!importedSealedIds.has(psp.sealedId) && !ownedSealedIds.has(psp.sealedId)) {
            await sealedStore.delete(psp.sealedId);
          }
        }
      }
    }

    for (const set of resolved.sets) {
      setsStore.put(set);
    }
    for (const fresh of resolved.cards) {
      const old = existingCardsMap.get(fresh.cardId);
      if (old) {
        cardsStore.put({
          ...fresh,
          manualPricePln: old.manualPricePln,
          trendEur: old.trendEur,
          trendHoloEur: old.trendHoloEur,
          avg7Eur: old.avg7Eur,
          lowEur: old.lowEur,
          lowHoloEur: old.lowHoloEur,
          cardmarketUpdated: old.cardmarketUpdated,
          priceUpdatedAt: old.priceUpdatedAt,
        });
      } else {
        cardsStore.put(fresh);
      }
    }
    for (const fresh of resolved.sealedProducts) {
      const old = existingSealedMap.get(fresh.sealedId);
      if (old) {
        sealedStore.put({
          ...fresh,
          manualPricePln: old.manualPricePln,
          trendEur: old.trendEur,
          avg7Eur: old.avg7Eur,
          lowEur: old.lowEur,
          priceUpdatedAt: old.priceUpdatedAt,
        });
      } else {
        sealedStore.put(fresh);
      }
    }

    await tx.done;

    const now = Date.now();
    options?.onProgress?.(1, 'Gotowe');

    return {
      moduleId: resolved.moduleId,
      eraLabel: resolved.eraLabel,
      builtAt: resolved.builtAt,
      schemaVersion: resolved.schemaVersion,
      setsCount: resolved.sets.length,
      cardsCount: resolved.cards.length,
      sealedCount: resolved.sealedProducts.length,
      setIds: resolved.sets.map((s) => s.setId),
      extractedImagesCount: extractedPaths.size,
      importedAtMillis: now,
    };
  }

  private parseModularCatalog(
    jsonEntries: Map<string, string>,
    manifestKey: string,
    extractedPaths: Set<string>,
    mediaPrefix: string
  ) {
    const slashIdx = manifestKey.lastIndexOf('/');
    const rootPrefix = slashIdx >= 0 ? manifestKey.slice(0, slashIdx) : '';
    const resolveKey = (name: string) => (rootPrefix ? `${rootPrefix}/${name}` : name);

    const manifest = JSON.parse(jsonEntries.get(manifestKey)!) as ModuleManifestDto;
    const moduleId = (manifest.moduleId ?? '').trim();
    if (!moduleId) throw new Error('Brak pola moduleId w manifest.json.');

    const setInfoStr = jsonEntries.get(resolveKey(SET_INFO_FILE));
    const cardInfoStr = jsonEntries.get(resolveKey(CARD_INFO_FILE));
    const sealedInfoStr = jsonEntries.get(resolveKey(SEALED_INFO_FILE));
    if (!setInfoStr) throw new Error(`Nie znaleziono pliku set_info.json w module ${moduleId}.`);
    if (!cardInfoStr) throw new Error(`Nie znaleziono pliku card_info.json w module ${moduleId}.`);

    const rawSets = (JSON.parse(setInfoStr) as ModuleSetInfoDto[]) ?? [];
    const rawCards = (JSON.parse(cardInfoStr) as ModuleCardInfoDto[]) ?? [];
    const rawSealed = sealedInfoStr ? ((JSON.parse(sealedInfoStr) as ModuleSealedInfoDto[]) ?? []) : [];

    const resolveImageUri = (rawImagePath: string | null | undefined): string | null => {
      const clean = sanitizeZipEntryPath(rawImagePath ?? '');
      if (!clean) return null;
      const fullRel = rootPrefix ? `${rootPrefix}/${clean}` : clean;
      if (extractedPaths.has(fullRel)) return makeMediaUri(`${mediaPrefix}${fullRel}`);
      if (extractedPaths.has(clean)) return makeMediaUri(`${mediaPrefix}${clean}`);
      return null;
    };

    const now = Date.now();
    const activeRawSets = rawSets.filter((dto) => {
      const lang = (dto.language ?? '').trim().toLowerCase();
      return Boolean(dto.id?.trim()) && !lang.startsWith('zh') && lang !== 'cn' && lang !== 'chinese';
    });

    const cardsBySetId = new Map<string, ModuleCardInfoDto[]>();
    for (const c of rawCards) {
      const sid = (c.setId ?? '').trim();
      const arr = cardsBySetId.get(sid);
      if (arr) arr.push(c);
      else cardsBySetId.set(sid, [c]);
    }

    const setsById = new Map<string, SetEntity>();
    const setCodeById = new Map<string, string>();
    const eraCounts = new Map<string, number>();

    for (const setDto of activeRawSets) {
      const setId = setDto.id!.trim();
      const rawLang = (setDto.language ?? '').trim().toLowerCase();
      const normalizedLang = rawLang === 'jp' || rawLang === 'ja' || rawLang === 'japanese' ? 'ja' : 'en';
      const setName = (setDto.name ?? '').trim() || setId;
      const apiSetId = setDto.code?.trim() || setId;
      const releaseDate = normalizeReleaseDate(setDto.releaseDate);
      const setLogoUrl = setDto.imagePath ? resolveImageUri(setDto.imagePath) : null;
      const setCards = cardsBySetId.get(setId) ?? [];
      const uniqueNums = new Set<string>();
      for (const sc of setCards) {
        const n = sc.number?.trim();
        if (n) uniqueNums.add(n);
      }
      const era = (setDto.era ?? '').trim();
      if (era) eraCounts.set(era, (eraCounts.get(era) ?? 0) + 1);

      setCodeById.set(setId, apiSetId);
      setsById.set(setId, {
        setId,
        name: setName,
        logoUrl: setLogoUrl,
        symbolUrl: null,
        officialCount: uniqueNums.size > 0 ? uniqueNums.size : setCards.length,
        totalCount: setCards.length,
        releaseDate,
        cardsSynced: true,
        updatedAt: now,
        language: normalizedLang,
        apiSetId,
      });
    }

    let eraLabel = moduleId;
    let bestEraCount = -1;
    for (const [era, count] of eraCounts.entries()) {
      if (count > bestEraCount) {
        bestEraCount = count;
        eraLabel = era;
      }
    }

    const parsedCards: CardCatalogEntity[] = [];
    const seenCardIds = new Set<string>();
    for (const cardDto of rawCards) {
      const cardId = (cardDto.id ?? '').trim();
      const setId = (cardDto.setId ?? '').trim();
      if (!cardId || seenCardIds.has(cardId)) continue;
      const setEntity = setsById.get(setId);
      if (!setEntity) continue;
      seenCardIds.add(cardId);

      const rawNumber = (cardDto.number ?? '').trim();
      const numParts = rawNumber
        ? parseCardNumber(rawNumber, setEntity.officialCount)
        : {
            localId: cardId.includes('-') ? cardId.split('-').pop()! : cardId,
            setCardCount: 0,
            displayNumber: cardId.includes('-') ? cardId.split('-').pop()! : cardId,
          };

      const rarity = (cardDto.rarity ?? '').trim();
      const variants = resolveCardVariants(cardDto.printings, rarity, '');

      parsedCards.push({
        cardId,
        setId,
        setName: setEntity.name,
        localId: numParts.localId,
        setCardCount: numParts.setCardCount,
        displayNumber: numParts.displayNumber,
        name: (cardDto.name ?? '').trim() || cardId,
        rarity,
        category: 'Pokemon',
        imageUrl: resolveImageUri(cardDto.imagePath),
        hasNormal: variants.hasNormal,
        hasHolo: variants.hasHolo,
        hasReverse: variants.hasReverse,
        hasFirstEdition: variants.hasFirstEdition,
        trendEur: null,
        trendHoloEur: null,
        avg7Eur: null,
        lowEur: null,
        lowHoloEur: null,
        cardmarketUpdated: null,
        priceUpdatedAt: 0,
        manualPricePln: null,
        language: setEntity.language,
        apiCardId: cardId,
        cardmarketProductId: cardDto.cardmarketId && cardDto.cardmarketId > 0 ? cardDto.cardmarketId : null,
      });
    }

    const parsedSealed: SealedProductEntity[] = [];
    const seenSealedIds = new Set<string>();
    for (const sealedDto of rawSealed) {
      const sealedId = (sealedDto.id ?? '').trim();
      const setId = (sealedDto.setId ?? '').trim();
      if (!sealedId || seenSealedIds.has(sealedId)) continue;
      const setEntity = setsById.get(setId);
      if (!setEntity) continue;
      seenSealedIds.add(sealedId);

      parsedSealed.push({
        sealedId,
        setId,
        setName: setEntity.name,
        setCode: setCodeById.get(setId) ?? setId,
        name: (sealedDto.name ?? '').trim() || sealedId,
        imageUrl: resolveImageUri(sealedDto.imagePath),
        manualPricePln: null,
        language: setEntity.language,
        cardmarketProductId: sealedDto.cardmarketId && sealedDto.cardmarketId > 0 ? sealedDto.cardmarketId : null,
        trendEur: null,
        avg7Eur: null,
        lowEur: null,
        priceUpdatedAt: 0,
      });
    }

    if (setsById.size === 0) {
      throw new Error(`Moduł ${moduleId} nie zawiera żadnych obsługiwanych setów.`);
    }

    return {
      moduleId,
      eraLabel,
      builtAt: manifest.builtAt ?? '',
      schemaVersion: manifest.schemaVersion ?? '1.0.0',
      sets: [...setsById.values()],
      cards: parsedCards,
      sealedProducts: parsedSealed,
    };
  }

  private parseLegacyCatalog(
    jsonEntries: Map<string, string>,
    extractedPaths: Set<string>,
    mediaPrefix: string,
    fallbackModuleId: string
  ) {
    const setInfoPaths = [...jsonEntries.keys()]
      .filter((k) => k === SET_INFO_FILE || k.endsWith(`/${SET_INFO_FILE}`))
      .sort();

    if (setInfoPaths.length === 0) {
      throw new Error('Nie znaleziono pliku manifest.json ani set_info.json w archiwum .zip.');
    }

    const now = Date.now();
    const parsedSets: SetEntity[] = [];
    const parsedCards: CardCatalogEntity[] = [];
    const parsedSealed: SealedProductEntity[] = [];
    const seenSetIds = new Set<string>();

    setInfoPaths.forEach((infoPath, setIndex) => {
      const setPrefix = infoPath.slice(0, infoPath.length - SET_INFO_FILE.length);
      const dataPath = `${setPrefix}${DATA_FILE}`;
      const infoRaw = jsonEntries.get(infoPath);
      const dataRaw = jsonEntries.get(dataPath);
      if (!infoRaw || !dataRaw) {
        throw new Error(`Brak pliku ${DATA_FILE} dla setu "${setPrefix || 'root'}".`);
      }

      const setInfo = JSON.parse(infoRaw) as SetInfoJsonDto;
      const dataJson = JSON.parse(dataRaw) as DatabaseDataJsonDto;
      const cards = dataJson.cards ?? [];
      const sealed = dataJson.sealed ?? [];

      const trimmedPrefix = setPrefix.replace(/\/+$/, '');
      const folderLabel =
        (trimmedPrefix.split('/').pop() ?? '').trim() ||
        setInfo.setName?.trim() ||
        `set_${setIndex + 1}`;
      const setName = setInfo.setName?.trim() || folderLabel;

      const pathLang = inferLanguageFromZipPath(setPrefix);
      const explicitFromCards = cards.find((c) => c.language?.trim())?.language;
      const setLang = inferSetLanguage(
        pathLang ?? explicitFromCards,
        setName,
        cards.length > 0 ? cards.slice(0, 8).map((c) => c.productName ?? '') : sealed.slice(0, 8).map((s) => s.productName ?? '')
      );
      if (!setLang) return;

      const rawBase = slugifySetId(folderLabel);
      const baseSetId = setLang === 'ja' && !rawBase.startsWith('ja_') ? `ja_${rawBase}` : rawBase;
      let uniqueSetId = baseSetId;
      let suffix = 2;
      while (seenSetIds.has(uniqueSetId)) {
        uniqueSetId = `${baseSetId}_${suffix}`;
        suffix += 1;
      }
      seenSetIds.add(uniqueSetId);

      const primarySetCode =
        cards.find((c) => c.setCode?.trim())?.setCode?.trim() ||
        sealed.find((s) => s.setCode?.trim())?.setCode?.trim() ||
        deriveSetCodeFallback(folderLabel);

      const rawIconRel = sanitizeRelativeAssetPath(setInfo.imagePath);
      const iconInSame = rawIconRel && !rawIconRel.includes('/') ? rawIconRel : DEFAULT_SET_ICON_FILE;
      const iconZipPath = `${setPrefix}${iconInSame}`;
      const logoUrl = extractedPaths.has(iconZipPath) ? makeMediaUri(`${mediaPrefix}${iconZipPath}`) : null;

      const parsedNumbers = cards.map((c, idx) => parseCardNumber(c.number ?? '', idx + 1));
      const uniqueNums = new Set(
        parsedNumbers
          .map((n) => (n.displayNumber && n.displayNumber !== '—' ? n.displayNumber.toLowerCase() : n.localId.toLowerCase()))
          .filter(Boolean)
      );

      const setEntity: SetEntity = {
        setId: uniqueSetId,
        name: setName,
        logoUrl,
        symbolUrl: null,
        officialCount: setInfo.uniqueCards && setInfo.uniqueCards > 0 ? setInfo.uniqueCards : uniqueNums.size,
        totalCount: setInfo.totalCards && setInfo.totalCards > 0 ? setInfo.totalCards : cards.length,
        releaseDate: normalizeReleaseDate(setInfo.releaseDate),
        cardsSynced: true,
        updatedAt: now,
        language: setLang,
        apiSetId: primarySetCode.toUpperCase(),
      };
      if (isDigitalOnlySet({ setId: setEntity.apiSetId, setName: setEntity.name, logoUrl: setEntity.logoUrl })) {
        return;
      }
      parsedSets.push(setEntity);

      const seenCards = new Set<string>();
      cards.forEach((dto, idx) => {
        const expLang = dto.language?.trim().toLowerCase();
        if (expLang && expLang.startsWith('zh')) return;
        const cardLang = expLang === 'ja' ? 'ja' : setLang;
        const num = parsedNumbers[idx];
        const cardName = dto.productName?.trim() || `Karta #${idx + 1}`;
        const setCode = (dto.setCode?.trim() || primarySetCode).toUpperCase();
        const rarity = dto.rarity?.trim() || 'Unknown';
        const category = dto.cardType?.trim() || 'Pokemon';
        const rel = sanitizeRelativeAssetPath(dto.imagePath);
        const zipPath = rel ? `${setPrefix}${rel}` : null;
        const imageUrl = zipPath && extractedPaths.has(zipPath) ? makeMediaUri(`${mediaPrefix}${zipPath}`) : null;

        const baseKey = rel || `${num.localId}|${cardName.toLowerCase()}|${idx}`;
        let cardId = `${uniqueSetId}|${baseKey}`;
        let dup = 2;
        while (seenCards.has(cardId)) {
          cardId = `${uniqueSetId}|${baseKey}#${dup}`;
          dup += 1;
        }
        seenCards.add(cardId);

        const variants = resolveCardVariants(dto.variants, rarity, category);
        parsedCards.push({
          cardId,
          setId: uniqueSetId,
          setName,
          localId: num.localId,
          setCardCount: num.setCardCount > 0 ? num.setCardCount : 0,
          displayNumber: num.displayNumber,
          name: cardName,
          rarity,
          category,
          imageUrl,
          hasNormal: variants.hasNormal,
          hasHolo: variants.hasHolo,
          hasReverse: variants.hasReverse,
          hasFirstEdition: variants.hasFirstEdition,
          trendEur: null,
          trendHoloEur: null,
          avg7Eur: null,
          lowEur: null,
          lowHoloEur: null,
          cardmarketUpdated: null,
          priceUpdatedAt: 0,
          manualPricePln: null,
          language: cardLang,
          apiCardId: setCode ? `${setCode}-${num.localId || idx + 1}` : num.localId || String(idx + 1),
          cardmarketProductId: dto.productId && dto.productId > 0 ? dto.productId : null,
        });
      });

      const seenSealed = new Set<string>();
      sealed.forEach((dto, idx) => {
        const name = dto.productName?.trim() || `Produkt Sealed #${idx + 1}`;
        const setCode = (dto.setCode?.trim() || primarySetCode).toUpperCase();
        const rel = sanitizeRelativeAssetPath(dto.imagePath);
        const zipPath = rel ? `${setPrefix}${rel}` : null;
        const imageUrl = zipPath && extractedPaths.has(zipPath) ? makeMediaUri(`${mediaPrefix}${zipPath}`) : null;
        const baseKey = rel || `${name.toLowerCase()}|${idx}`;
        let sealedId = `${uniqueSetId}|sealed|${baseKey}`;
        let dup = 2;
        while (seenSealed.has(sealedId)) {
          sealedId = `${uniqueSetId}|sealed|${baseKey}#${dup}`;
          dup += 1;
        }
        seenSealed.add(sealedId);
        parsedSealed.push({
          sealedId,
          setId: uniqueSetId,
          setName,
          setCode,
          name,
          imageUrl,
          manualPricePln: null,
          language: setLang,
          cardmarketProductId: dto.productId && dto.productId > 0 ? dto.productId : null,
          trendEur: null,
          avg7Eur: null,
          lowEur: null,
          priceUpdatedAt: 0,
        });
      });
    });

    if (parsedSets.length === 0 || (parsedCards.length === 0 && parsedSealed.length === 0)) {
      throw new Error('Archiwum .zip nie zawiera żadnych prawidłowych setów z kartami ani produktami Sealed.');
    }

    return {
      moduleId: fallbackModuleId,
      eraLabel: parsedSets.length === 1 ? parsedSets[0].name : fallbackModuleId,
      builtAt: new Date(now).toISOString(),
      schemaVersion: 'legacy',
      sets: parsedSets,
      cards: parsedCards,
      sealedProducts: parsedSealed,
    };
  }
}
