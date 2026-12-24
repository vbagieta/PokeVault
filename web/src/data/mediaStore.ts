import { getDb } from './db';

export const MEDIA_SCHEME = 'media://';

interface UrlCacheEntry {
  url: string;
  refs: number;
  lastUsed: number;
}

const urlCache = new Map<string, UrlCacheEntry>();
const pendingLoads = new Map<string, Promise<string | null>>();
const MAX_ZERO_REF_ENTRIES = 260;

export function isMediaUri(uri: string | null | undefined): uri is string {
  return typeof uri === 'string' && uri.startsWith(MEDIA_SCHEME);
}

export function mediaKeyFromUri(uri: string): string {
  return uri.slice(MEDIA_SCHEME.length);
}

export function makeMediaUri(key: string): string {
  return `${MEDIA_SCHEME}${key}`;
}

export async function getMediaBlob(key: string): Promise<Blob | undefined> {
  const db = await getDb();
  return db.get('media', key);
}

export async function putMediaBlob(key: string, blob: Blob): Promise<void> {
  const db = await getDb();
  await db.put('media', blob, key);
  // Invalidate cached object URL if overwritten (e.g. edited custom card image)
  const existing = urlCache.get(key);
  if (existing) {
    URL.revokeObjectURL(existing.url);
    urlCache.delete(key);
  }
}

export async function deleteMediaByPrefix(prefix: string): Promise<void> {
  const db = await getDb();
  const tx = db.transaction('media', 'readwrite');
  const range = IDBKeyRange.bound(prefix, `${prefix}\uffff`);
  let cursor = await tx.store.openCursor(range);
  while (cursor) {
    const key = String(cursor.key);
    const cached = urlCache.get(key);
    if (cached) {
      URL.revokeObjectURL(cached.url);
      urlCache.delete(key);
    }
    await cursor.delete();
    cursor = await cursor.continue();
  }
  await tx.done;
}

export function acquireMediaUrl(uri: string): Promise<string | null> {
  if (!isMediaUri(uri)) {
    return Promise.resolve(uri);
  }
  const key = mediaKeyFromUri(uri);
  const existing = urlCache.get(key);
  if (existing) {
    existing.refs += 1;
    existing.lastUsed = Date.now();
    return Promise.resolve(existing.url);
  }
  const inflight = pendingLoads.get(key);
  if (inflight) {
    return inflight.then((url) => {
      const entry = urlCache.get(key);
      if (entry) {
        entry.refs += 1;
        entry.lastUsed = Date.now();
      }
      return url;
    });
  }
  const loadPromise = getMediaBlob(key)
    .then((blob) => {
      pendingLoads.delete(key);
      if (!blob) return null;
      const url = URL.createObjectURL(blob);
      urlCache.set(key, { url, refs: 1, lastUsed: Date.now() });
      pruneCache();
      return url;
    })
    .catch(() => {
      pendingLoads.delete(key);
      return null;
    });
  pendingLoads.set(key, loadPromise);
  return loadPromise;
}

export function releaseMediaUrl(uri: string): void {
  if (!isMediaUri(uri)) return;
  const key = mediaKeyFromUri(uri);
  const entry = urlCache.get(key);
  if (!entry) return;
  entry.refs = Math.max(0, entry.refs - 1);
  entry.lastUsed = Date.now();
  pruneCache();
}

function pruneCache(): void {
  const zeroRefs: [string, UrlCacheEntry][] = [];
  for (const [k, v] of urlCache.entries()) {
    if (v.refs <= 0) zeroRefs.push([k, v]);
  }
  if (zeroRefs.length <= MAX_ZERO_REF_ENTRIES) return;
  zeroRefs.sort((a, b) => a[1].lastUsed - b[1].lastUsed);
  const toEvict = zeroRefs.length - MAX_ZERO_REF_ENTRIES;
  for (let i = 0; i < toEvict; i++) {
    const [k, v] = zeroRefs[i];
    URL.revokeObjectURL(v.url);
    urlCache.delete(k);
  }
}

export function guessMimeType(path: string): string {
  const lower = path.toLowerCase();
  if (lower.endsWith('.webp')) return 'image/webp';
  if (lower.endsWith('.png')) return 'image/png';
  if (lower.endsWith('.jpg') || lower.endsWith('.jpeg')) return 'image/jpeg';
  return 'application/octet-stream';
}

/**
 * Matches Android Repository.saveCustomCardImage: resize max dimension to 1200px, JPEG q=0.90.
 */
export async function compressImageFileToJpeg(file: File | Blob, maxDim = 1200): Promise<Blob> {
  const bitmap = await createImageBitmap(file);
  try {
    let w = bitmap.width;
    let h = bitmap.height;
    if (w > maxDim || h > maxDim) {
      const ratio = Math.min(maxDim / w, maxDim / h);
      w = Math.max(1, Math.round(w * ratio));
      h = Math.max(1, Math.round(h * ratio));
    }
    const canvas = document.createElement('canvas');
    canvas.width = w;
    canvas.height = h;
    const ctx = canvas.getContext('2d');
    if (!ctx) throw new Error('Brak wsparcia Canvas 2D.');
    ctx.drawImage(bitmap, 0, 0, w, h);
    const out = await new Promise<Blob | null>((resolve) =>
      canvas.toBlob((b) => resolve(b), 'image/jpeg', 0.9)
    );
    if (!out) throw new Error('Nie udało się skompresować obrazu.');
    return out;
  } finally {
    bitmap.close?.();
  }
}

export async function requestPersistentStorage(): Promise<boolean> {
  try {
    if (navigator.storage && typeof navigator.storage.persist === 'function') {
      return await navigator.storage.persist();
    }
  } catch {
    // Ignore on browsers where persist throws
  }
  return false;
}

export async function estimateStorageUsage(): Promise<{ usage: number; quota: number } | null> {
  try {
    if (navigator.storage && typeof navigator.storage.estimate === 'function') {
      const est = await navigator.storage.estimate();
      if (typeof est.usage === 'number' && typeof est.quota === 'number') {
        return { usage: est.usage, quota: est.quota };
      }
    }
  } catch {
    // ignore
  }
  return null;
}
