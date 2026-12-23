/**
 * Offline media storage with Cache API primary backend (immune to iOS Safari WebKit's
 * IndexedDB Blob + "Unable to open cursor" SQLite bugs) and IndexedDB (`db.media`) fallback
 * for legacy already-installed blobs, custom photos, and Node/Vitest environments.
 */
import { db, chunked } from './db';
import type { MediaRecord } from './types';

export const MEDIA_CACHE_NAME = 'pokevault-media-v1';
const MEDIA_URL_PREFIX = '/PokeVault/__media__/';

export function hasMediaCacheApi(): boolean {
  return typeof caches !== 'undefined' && typeof Response !== 'undefined';
}

function cacheOrigin(): string {
  if (typeof globalThis.location?.origin === 'string' && /^https?:\/\//i.test(globalThis.location.origin)) {
    return globalThis.location.origin;
  }
  return 'https://pokevault.local';
}

export function mediaCacheUrl(path: string): string {
  const clean = path.replace(/^\/+/, '');
  return `${cacheOrigin()}${MEDIA_URL_PREFIX}${encodeURI(clean)}`;
}

function mediaPathFromCacheUrl(url: string): string | null {
  const idx = url.indexOf(MEDIA_URL_PREFIX);
  if (idx < 0) return null;
  try {
    return decodeURI(url.substring(idx + MEDIA_URL_PREFIX.length));
  } catch {
    return url.substring(idx + MEDIA_URL_PREFIX.length);
  }
}

/** Store a batch of media entries (Cache API in browsers, IndexedDB fallback in Node/legacy). */
export async function putMediaBatch(records: MediaRecord[]): Promise<void> {
  if (records.length === 0) return;
  if (!hasMediaCacheApi()) {
    await db.media.bulkPut(records);
    return;
  }
  const cache = await caches.open(MEDIA_CACHE_NAME);
  await Promise.all(
    records.map((rec) =>
      cache.put(
        mediaCacheUrl(rec.path),
        new Response(rec.blob, {
          headers: {
            'Content-Type': rec.blob.type || 'image/webp',
            'X-PokeVault-Module': rec.moduleId,
          },
        }),
      ),
    ),
  );
}

/** Read a single media Blob (Cache API first, then IndexedDB fallback). */
export async function readMediaBlob(path: string): Promise<Blob | null> {
  if (hasMediaCacheApi()) {
    try {
      const cache = await caches.open(MEDIA_CACHE_NAME);
      const res = await cache.match(mediaCacheUrl(path));
      if (res) return await res.blob();
    } catch {
      /* fall through to IDB */
    }
  }
  try {
    const rec = await db.media.get(path);
    return rec?.blob ?? null;
  } catch {
    return null;
  }
}

/** Read a batch of media Blobs (Cache API first, single IDB bulkGet for any misses). */
export async function readMediaBlobsBatch(paths: string[]): Promise<Array<Blob | null>> {
  const results: Array<Blob | null> = new Array(paths.length).fill(null);
  if (paths.length === 0) return results;

  const missingIndices: number[] = [];
  const missingPaths: string[] = [];

  if (hasMediaCacheApi()) {
    try {
      const cache = await caches.open(MEDIA_CACHE_NAME);
      const matches = await Promise.all(paths.map((p) => cache.match(mediaCacheUrl(p))));
      for (let i = 0; i < paths.length; i++) {
        const res = matches[i];
        if (res) {
          try {
            results[i] = await res.blob();
          } catch {
            missingIndices.push(i);
            missingPaths.push(paths[i]);
          }
        } else {
          missingIndices.push(i);
          missingPaths.push(paths[i]);
        }
      }
    } catch {
      for (let i = 0; i < paths.length; i++) {
        missingIndices.push(i);
        missingPaths.push(paths[i]);
      }
    }
  } else {
    for (let i = 0; i < paths.length; i++) {
      missingIndices.push(i);
      missingPaths.push(paths[i]);
    }
  }

  if (missingPaths.length > 0) {
    try {
      const recs = await db.media.bulkGet(missingPaths);
      for (let j = 0; j < missingIndices.length; j++) {
        const rec = recs[j];
        if (rec?.blob) results[missingIndices[j]] = rec.blob;
      }
    } catch {
      /* ignore */
    }
  }

  return results;
}

/** Delete all media entries belonging to `moduleId` from both Cache API and legacy IndexedDB. */
export async function deleteMediaForModuleSafe(moduleId: string, prefixPath: string): Promise<void> {
  if (hasMediaCacheApi()) {
    try {
      const cache = await caches.open(MEDIA_CACHE_NAME);
      const reqs = await cache.keys();
      const targetPrefix = `${cacheOrigin()}${MEDIA_URL_PREFIX}${encodeURI(prefixPath)}`;
      const toDelete = reqs.filter((r) => r.url.startsWith(targetPrefix));
      for (const ch of chunked(toDelete, 60)) {
        await Promise.all(ch.map((r) => cache.delete(r)));
      }
    } catch {
      /* ignore */
    }
  }
  try {
    // Avoid cursor issues on iOS Safari: delete via safe getAll + bulkDelete if any legacy IDB rows exist
    const count = await db.media.count();
    if (count > 0) {
      const keys = (await db.media.where('moduleId').equals(moduleId).primaryKeys()) as string[];
      for (const ch of chunked(keys, 300)) {
        await db.media.bulkDelete(ch);
      }
    }
  } catch {
    /* Never fail module delete due to iOS IDB cursor quirk */
  }
}

/** Remove obsolete media files for an updated module (no-op on fresh installs). */
export async function pruneStaleMediaForModule(
  moduleId: string,
  prefixPath: string,
  keepPaths: ReadonlySet<string>,
): Promise<void> {
  if (hasMediaCacheApi()) {
    try {
      const cache = await caches.open(MEDIA_CACHE_NAME);
      const reqs = await cache.keys();
      const targetPrefix = `${cacheOrigin()}${MEDIA_URL_PREFIX}${encodeURI(prefixPath)}`;
      const stale = reqs.filter((r) => {
        if (!r.url.startsWith(targetPrefix)) return false;
        const p = mediaPathFromCacheUrl(r.url);
        return p != null && !keepPaths.has(p);
      });
      for (const ch of chunked(stale, 60)) {
        await Promise.all(ch.map((r) => cache.delete(r)));
      }
    } catch {
      /* ignore */
    }
  }
  try {
    const count = await db.media.count();
    if (count > 0) {
      const existingKeys = (await db.media.where('moduleId').equals(moduleId).primaryKeys()) as string[];
      const stale = existingKeys.filter((k) => !keepPaths.has(k));
      for (const ch of chunked(stale, 300)) {
        await db.media.bulkDelete(ch);
      }
    }
  } catch {
    /* Never fail install on iOS Safari cursor quirk */
  }
}

/** Clear all stored media from both Cache API and IndexedDB. */
export async function clearAllMediaStorage(): Promise<void> {
  if (hasMediaCacheApi()) {
    try {
      await caches.delete(MEDIA_CACHE_NAME);
    } catch {
      /* ignore */
    }
  }
  try {
    await db.media.clear();
  } catch {
    /* ignore */
  }
}
