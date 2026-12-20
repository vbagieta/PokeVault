/**
 * Web Worker: extracts a module .zip off the main thread using lightweight `fflate`,
 * parses JSON metadata, and transfers extracted image buffers back in small batches
 * so mobile browsers (especially iOS Safari) never hit peak RAM limits.
 */
import { strFromU8, unzip, type Unzipped } from 'fflate';

export interface WorkerRequest {
  type: 'extract';
  partId: string;
  buffer: ArrayBuffer;
}

export interface WorkerImageBatchItem {
  relPath: string;
  mime: string;
  buffer: ArrayBuffer;
}

export type WorkerMessage =
  | { type: 'images'; items: WorkerImageBatchItem[]; done: number; total: number }
  | {
      type: 'parsed';
      moduleId: string;
      builtAt: string;
      schemaVersion: string;
      rootPrefix: string;
      rawSets: Record<string, unknown>[];
      rawCards: Record<string, unknown>[];
      rawSealed: Record<string, unknown>[];
      mediaRelPaths: string[];
      extractedImagesCount: number;
    }
  | { type: 'error'; error: string };

const MANIFEST_FILE = 'manifest.json';
const SET_INFO_FILE = 'set_info.json';
const CARD_INFO_FILE = 'card_info.json';
const SEALED_INFO_FILE = 'sealed_info.json';
const IMAGE_BATCH_SIZE = 24;
const MAX_JSON_BYTES = 32 * 1024 * 1024;

function sanitizeEntryPath(rawName: string): string | null {
  let unified = rawName.replace(/\\/g, '/').trim().replace(/^\/+/, '');
  if (!unified) return null;
  const parts = unified.split('/');
  if (parts.some((s) => s === '..' || s === '.' || s === '')) return null;
  return parts.join('/');
}

function shouldSkip(p: string): boolean {
  return p.startsWith('__MACOSX/') || p.includes('/._') || p.startsWith('._');
}

function isImagePath(p: string): boolean {
  return /\.(webp|png|jpg|jpeg)$/i.test(p);
}

function mediaMime(p: string): string {
  const l = p.toLowerCase();
  if (l.endsWith('.png')) return 'image/png';
  if (l.endsWith('.jpg') || l.endsWith('.jpeg')) return 'image/jpeg';
  return 'image/webp';
}

function parseJsonBytes(bytes: Uint8Array | undefined, label: string): unknown {
  if (!bytes) throw new Error(`Brak pliku ${label} w archiwum modułu.`);
  if (bytes.byteLength > MAX_JSON_BYTES) throw new Error(`Plik ${label} przekracza dozwolony rozmiar.`);
  const text = strFromU8(bytes);
  return JSON.parse(text.charCodeAt(0) === 0xfeff ? text.slice(1) : text);
}

function asObjArray(v: unknown): Record<string, unknown>[] {
  return Array.isArray(v) ? (v.filter((x) => x && typeof x === 'object') as Record<string, unknown>[]) : [];
}

function unzipAsync(bytes: Uint8Array): Promise<Unzipped> {
  return new Promise((resolve, reject) => {
    unzip(bytes, (err, files) => {
      if (err) reject(new Error('Nie udało się rozpakować archiwum ZIP.'));
      else resolve(files);
    });
  });
}

function toStandaloneArrayBuffer(u8: Uint8Array): ArrayBuffer {
  if (u8.byteOffset === 0 && u8.byteLength === u8.buffer.byteLength && u8.buffer instanceof ArrayBuffer) {
    return u8.buffer;
  }
  const copy = new Uint8Array(u8.byteLength);
  copy.set(u8);
  return copy.buffer;
}

interface WorkerCtx {
  postMessage(message: WorkerMessage, transfer?: Transferable[]): void;
  addEventListener(type: 'message', listener: (ev: MessageEvent<WorkerRequest>) => void): void;
}

const ctx = self as unknown as WorkerCtx;

ctx.addEventListener('message', (ev) => {
  const msg = ev.data;
  if (!msg || msg.type !== 'extract') return;

  void (async () => {
    let zipBytes: Uint8Array | null = new Uint8Array(msg.buffer);
    let files: Unzipped | null = null;
    try {
      files = await unzipAsync(zipBytes);
      zipBytes = null; // Free compressed buffer immediately after unzip

      const normalized = new Map<string, string>(); // normalizedPath -> rawKey
      const jsonKeys = new Set<string>();
      const imageEntries: Array<{ norm: string; rawKey: string }> = [];

      for (const rawKey of Object.keys(files)) {
        if (rawKey.endsWith('/')) continue;
        const norm = sanitizeEntryPath(rawKey);
        if (!norm || shouldSkip(norm)) continue;
        normalized.set(norm, rawKey);
        const fileName = norm.substring(norm.lastIndexOf('/') + 1);
        if (
          fileName === MANIFEST_FILE ||
          fileName === SET_INFO_FILE ||
          fileName === CARD_INFO_FILE ||
          fileName === SEALED_INFO_FILE
        ) {
          jsonKeys.add(norm);
        } else if (isImagePath(norm)) {
          imageEntries.push({ norm, rawKey });
        }
      }

      const manifestNorm = [...jsonKeys].find((k) => k === MANIFEST_FILE || k.endsWith(`/${MANIFEST_FILE}`));
      if (!manifestNorm) throw new Error('Nie znaleziono pliku manifest.json w archiwum modułu.');

      const slash = manifestNorm.lastIndexOf('/');
      const rootPrefix = slash < 0 ? '' : manifestNorm.substring(0, slash);
      const keyOf = (f: string) => (rootPrefix ? `${rootPrefix}/${f}` : f);

      const manifestKey = normalized.get(manifestNorm);
      const setKey = normalized.get(keyOf(SET_INFO_FILE));
      const cardKey = normalized.get(keyOf(CARD_INFO_FILE));
      const sealedKey = normalized.get(keyOf(SEALED_INFO_FILE));

      if (!setKey) throw new Error(`Nie znaleziono pliku set_info.json w module ${msg.partId}.`);
      if (!cardKey) throw new Error(`Nie znaleziono pliku card_info.json w module ${msg.partId}.`);

      const manifestRaw = parseJsonBytes(manifestKey ? files[manifestKey] : undefined, MANIFEST_FILE) as Record<string, unknown> | null;
      if (!manifestRaw || typeof manifestRaw !== 'object') throw new Error('Nieprawidłowy plik manifest.json.');

      const builtAt = typeof manifestRaw.builtAt === 'string' ? manifestRaw.builtAt : '';
      const schemaVersion = typeof manifestRaw.schemaVersion === 'string' && manifestRaw.schemaVersion
        ? manifestRaw.schemaVersion
        : '1.0.0';
      const moduleId = msg.partId.trim() || (typeof manifestRaw.moduleId === 'string' ? manifestRaw.moduleId.trim() : '');
      if (!moduleId) throw new Error('Brak pola moduleId w manifest.json.');

      const rawSets = asObjArray(parseJsonBytes(files[setKey], SET_INFO_FILE));
      const rawCards = asObjArray(parseJsonBytes(files[cardKey], CARD_INFO_FILE));
      const rawSealed = sealedKey ? asObjArray(parseJsonBytes(files[sealedKey], SEALED_INFO_FILE)) : [];

      // Free JSON byte arrays right after parsing
      if (manifestKey) delete files[manifestKey];
      delete files[setKey];
      delete files[cardKey];
      if (sealedKey) delete files[sealedKey];

      const totalImages = imageEntries.length;
      const mediaRelPaths = imageEntries.map((e) => e.norm);
      let done = 0;

      for (let i = 0; i < totalImages; i += IMAGE_BATCH_SIZE) {
        const slice = imageEntries.slice(i, i + IMAGE_BATCH_SIZE);
        const batch: WorkerImageBatchItem[] = [];
        const transfers: Transferable[] = [];
        for (const item of slice) {
          const data = files[item.rawKey];
          delete files[item.rawKey]; // Release immediately
          if (!data) continue;
          const ab = toStandaloneArrayBuffer(data);
          batch.push({ relPath: item.norm, mime: mediaMime(item.norm), buffer: ab });
          transfers.push(ab);
        }
        done += slice.length;
        ctx.postMessage({ type: 'images', items: batch, done, total: totalImages }, transfers);
      }

      files = null;

      ctx.postMessage({
        type: 'parsed',
        moduleId,
        builtAt,
        schemaVersion,
        rootPrefix,
        rawSets,
        rawCards,
        rawSealed,
        mediaRelPaths,
        extractedImagesCount: totalImages,
      });
    } catch (e) {
      zipBytes = null;
      files = null;
      ctx.postMessage({
        type: 'error',
        error: e instanceof Error ? e.message : 'Nie udało się przetworzyć archiwum modułu.',
      });
    }
  })();
});
