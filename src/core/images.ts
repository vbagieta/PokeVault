/**
 * Image storage helpers: images from module zips live as Blobs in IndexedDB (`media` table).
 * Entities reference them by path string (e.g. "modules/sv1/images/001.webp").
 * http(s)/data/blob URLs are passed through untouched.
 *
 * UI: `const url = useImageUrl(card.imageUrl)` → string | null (null while loading / missing).
 */
import { useEffect, useState } from 'preact/hooks';
import { readMediaBlob, readMediaBlobsBatch } from './mediaStorage';
import type { SetEntity } from './types';
import { setIconUrl } from './models';

const PASSTHROUGH = /^(https?:|data:|blob:)/i;
const MAX_CACHED_URLS = 2500;

interface CacheEntry {
  url: string;
  refs: number;
}
const urlCache = new Map<string, CacheEntry>(); // insertion order == LRU
const missingCache = new Set<string>();
const inflight = new Map<string, Promise<string | null>>();

// Microtask coalescing queue so 100+ simultaneous MediaImage mounts become 1 fast bulkGet()
const pendingResolvers = new Map<string, Array<(url: string | null) => void>>();
let flushScheduled = false;

function createObjectUrl(blob: Blob): string | null {
  try {
    return typeof URL !== 'undefined' && URL.createObjectURL ? URL.createObjectURL(blob) : null;
  } catch {
    return null;
  }
}

function touchCache(path: string, entry: CacheEntry): void {
  urlCache.delete(path);
  urlCache.set(path, entry);
}

function evictIfNeeded(): void {
  if (urlCache.size <= MAX_CACHED_URLS) return;
  for (const [key, entry] of urlCache) {
    if (urlCache.size <= MAX_CACHED_URLS) break;
    if (entry.refs <= 0 && !inflight.has(key)) {
      try {
        URL.revokeObjectURL(entry.url);
      } catch {
        /* ignore */
      }
      urlCache.delete(key);
    }
  }
}

async function flushPendingBatch(): Promise<void> {
  flushScheduled = false;
  if (pendingResolvers.size === 0) return;

  const entries = [...pendingResolvers.entries()];
  pendingResolvers.clear();
  const paths = entries.map(([p]) => p);

  try {
    const blobs = await readMediaBlobsBatch(paths);
    for (let i = 0; i < entries.length; i++) {
      const [path, callbacks] = entries[i];
      const blob = blobs[i];
      let url: string | null = null;
      if (blob) {
        url = createObjectUrl(blob);
        if (url) {
          urlCache.set(path, { url, refs: 0 });
          missingCache.delete(path);
        }
      } else {
        missingCache.add(path);
      }
      for (const cb of callbacks) cb(url);
    }
    evictIfNeeded();
  } catch {
    for (const [, callbacks] of entries) {
      for (const cb of callbacks) cb(null);
    }
  }
}

/** Resolve a stored path to a displayable URL (cached + microtask-batched IndexedDB bulkGet). */
export async function resolveImageUrl(path: string | null | undefined): Promise<string | null> {
  if (!path) return null;
  if (PASSTHROUGH.test(path)) return path;
  const cached = urlCache.get(path);
  if (cached) {
    touchCache(path, cached);
    return cached.url;
  }
  if (missingCache.has(path)) return null;
  let p = inflight.get(path);
  if (!p) {
    p = new Promise<string | null>((resolve) => {
      const list = pendingResolvers.get(path);
      if (list) list.push(resolve);
      else pendingResolvers.set(path, [resolve]);
      if (!flushScheduled) {
        flushScheduled = true;
        queueMicrotask(() => {
          void flushPendingBatch();
        });
      }
    }).finally(() => inflight.delete(path));
    inflight.set(path, p);
  }
  return p;
}

/** Pre-warm object URLs for a list of image paths in batched IndexedDB reads. */
export async function prefetchImageUrls(paths: Array<string | null | undefined>): Promise<void> {
  const unique: string[] = [];
  const seen = new Set<string>();
  for (const p of paths) {
    if (!p || PASSTHROUGH.test(p) || seen.has(p) || urlCache.has(p) || missingCache.has(p)) continue;
    seen.add(p);
    unique.push(p);
  }
  if (unique.length === 0) return;
  const BATCH = 120;
  for (let i = 0; i < unique.length; i += BATCH) {
    const slice = unique.slice(i, i + BATCH);
    try {
      const blobs = await readMediaBlobsBatch(slice);
      for (let j = 0; j < slice.length; j++) {
        const path = slice[j];
        if (urlCache.has(path)) continue;
        const blob = blobs[j];
        if (blob) {
          const url = createObjectUrl(blob);
          if (url) urlCache.set(path, { url, refs: 0 });
        } else {
          missingCache.add(path);
        }
      }
    } catch {
      /* ignore individual batch failure */
    }
  }
  evictIfNeeded();
}

/** Raw Blob of a stored image (e.g. for canvas processing). */
export async function getMediaBlob(path: string | null | undefined): Promise<Blob | null> {
  if (!path) return null;
  return readMediaBlob(path);
}

/** Hook: object URL for a stored image path (undefined while loading, null when missing). */
export function useImageUrl(path: string | null | undefined): string | null | undefined {
  const [url, setUrl] = useState<string | null | undefined>(() => {
    if (!path) return null;
    if (PASSTHROUGH.test(path)) return path;
    const cached = urlCache.get(path)?.url;
    if (cached) return cached;
    if (missingCache.has(path)) return null;
    return undefined;
  });
  useEffect(() => {
    let cancelled = false;
    let held: CacheEntry | undefined;
    if (!path) {
      setUrl(null);
      return;
    }
    if (PASSTHROUGH.test(path)) {
      setUrl(path);
      return;
    }
    const syncHit = urlCache.get(path);
    if (syncHit) {
      touchCache(path, syncHit);
      syncHit.refs++;
      held = syncHit;
      setUrl(syncHit.url);
      return () => {
        cancelled = true;
        if (held) held.refs--;
      };
    }
    if (missingCache.has(path)) {
      setUrl(null);
      return;
    }
    setUrl(undefined);
    resolveImageUrl(path).then((u) => {
      if (cancelled) return;
      setUrl(u);
      held = urlCache.get(path);
      if (held) held.refs++;
    });
    return () => {
      cancelled = true;
      if (held) held.refs--;
    };
  }, [path]);
  return url;
}

/** Revoke all cached object URLs (call after deleting modules / database). */
export function clearImageCache(): void {
  for (const e of urlCache.values()) {
    try {
      URL.revokeObjectURL(e.url);
    } catch {
      /* ignore */
    }
  }
  urlCache.clear();
  missingCache.clear();
  inflight.clear();
  pendingResolvers.clear();
}

// ───────────────────────── Dominant accent colour (SetImageColorExtractor.kt) ─────────────────────────

const NO_ACCENT = '';
const colorCache = new Map<string, string>(); // cacheKey -> "#rrggbb" | NO_ACCENT

function rgbToHsv(r: number, g: number, b: number): [number, number, number] {
  const rf = r / 255, gf = g / 255, bf = b / 255;
  const max = Math.max(rf, gf, bf);
  const min = Math.min(rf, gf, bf);
  const d = max - min;
  let h = 0;
  if (d !== 0) {
    if (max === rf) h = ((gf - bf) / d) % 6;
    else if (max === gf) h = (bf - rf) / d + 2;
    else h = (rf - gf) / d + 4;
    h *= 60;
    if (h < 0) h += 360;
  }
  return [h, max === 0 ? 0 : d / max, max];
}

function hsvToRgb(h: number, s: number, v: number): [number, number, number] {
  const c = v * s;
  const hp = (((h % 360) + 360) % 360) / 60;
  const x = c * (1 - Math.abs((hp % 2) - 1));
  let r = 0, g = 0, b = 0;
  if (hp < 1) [r, g, b] = [c, x, 0];
  else if (hp < 2) [r, g, b] = [x, c, 0];
  else if (hp < 3) [r, g, b] = [0, c, x];
  else if (hp < 4) [r, g, b] = [0, x, c];
  else if (hp < 5) [r, g, b] = [x, 0, c];
  else [r, g, b] = [c, 0, x];
  const m = v - c;
  return [Math.round((r + m) * 255), Math.round((g + m) * 255), Math.round((b + m) * 255)];
}

const clamp = (v: number, lo: number, hi: number): number => Math.min(hi, Math.max(lo, v));
const hex2 = (n: number): string => n.toString(16).padStart(2, '0');

/**
 * Port of pickDominantAccentArgb. `rgba` is a flat RGBA array (canvas ImageData order).
 * Returns "#rrggbb" or null.
 */
export function pickDominantAccentColor(rgba: ArrayLike<number>): string | null {
  const bucketCount = 24;
  const weights = new Array<number>(bucketCount).fill(0);
  const bR = new Array<number>(bucketCount).fill(0);
  const bG = new Array<number>(bucketCount).fill(0);
  const bB = new Array<number>(bucketCount).fill(0);
  let total = 0;
  for (let i = 0; i + 3 < rgba.length; i += 4) {
    const r = rgba[i], g = rgba[i + 1], b = rgba[i + 2], a = rgba[i + 3];
    if (a < 100) continue;
    const [h, sat, val] = rgbToHsv(r, g, b);
    if (val < 0.16 || sat < 0.22) continue;
    const bucket = clamp(Math.floor((h / 360) * bucketCount), 0, bucketCount - 1);
    const w = (a / 255) * (0.4 + sat * 1.8) * (0.45 + val * 0.7);
    weights[bucket] += w;
    bR[bucket] += r * w;
    bG[bucket] += g * w;
    bB[bucket] += b * w;
    total += w;
  }
  if (total <= 0) return null;
  let best = 0;
  let bestW = -1;
  for (let i = 0; i < bucketCount; i++) {
    if (weights[i] > bestW) {
      bestW = weights[i];
      best = i;
    }
  }
  if (bestW <= 0) return null;
  const avgR = clamp(Math.round(bR[best] / bestW), 0, 255);
  const avgG = clamp(Math.round(bG[best] / bestW), 0, 255);
  const avgB = clamp(Math.round(bB[best] / bestW), 0, 255);
  const [h, s, v] = rgbToHsv(avgR, avgG, avgB);
  const [r, g, b] = hsvToRgb(h, clamp(s, 0.48, 0.9), clamp(v, 0.58, 0.86));
  return `#${hex2(r)}${hex2(g)}${hex2(b)}`;
}

export function getCachedAccentColor(cacheKey: string): string | null | undefined {
  const c = colorCache.get(cacheKey);
  if (c === undefined) return undefined;
  return c === NO_ACCENT ? null : c;
}

async function sampleImagePixels(blob: Blob, size: number): Promise<Uint8ClampedArray | null> {
  if (typeof document === 'undefined' && typeof OffscreenCanvas === 'undefined') return null;
  let source: CanvasImageSource | null = null;
  let revoke: string | null = null;
  try {
    if (typeof createImageBitmap === 'function') {
      source = await createImageBitmap(blob);
    } else {
      const url = URL.createObjectURL(blob);
      revoke = url;
      const img = new Image();
      img.src = url;
      await img.decode();
      source = img;
    }
    const canvas: HTMLCanvasElement | OffscreenCanvas =
      typeof OffscreenCanvas !== 'undefined' ? new OffscreenCanvas(size, size) : Object.assign(document.createElement('canvas'), { width: size, height: size });
    const ctx = canvas.getContext('2d') as CanvasRenderingContext2D | OffscreenCanvasRenderingContext2D | null;
    if (!ctx) return null;
    ctx.drawImage(source, 0, 0, size, size);
    return ctx.getImageData(0, 0, size, size).data;
  } catch {
    return null;
  } finally {
    if (revoke) URL.revokeObjectURL(revoke);
    if (source && 'close' in source && typeof source.close === 'function') source.close();
  }
}

/**
 * Dominant accent colour ("#rrggbb") of an image path (24×24 canvas sample), cached by `cacheKey`.
 * Resolves null when no accent can be determined (UI should use its neutral fallback).
 */
export async function extractDominantAccentColor(cacheKey: string, imagePath: string | null | undefined): Promise<string | null> {
  const hit = getCachedAccentColor(cacheKey);
  if (hit !== undefined) return hit;
  let result: string | null = null;
  try {
    let blob: Blob | null = null;
    if (imagePath && PASSTHROUGH.test(imagePath)) {
      const res = await fetch(imagePath);
      blob = await res.blob();
    } else {
      blob = await getMediaBlob(imagePath);
    }
    if (blob) {
      const px = await sampleImagePixels(blob, 24);
      if (px) result = pickDominantAccentColor(px);
    }
  } catch {
    result = null;
  }
  colorCache.set(cacheKey, result ?? NO_ACCENT);
  return result;
}

/** Hook: accent colour of a set (from its icon/logo). `undefined` while computing, null if none. */
export function useSetAccentColor(set: SetEntity | null | undefined): string | null | undefined {
  const key = set ? `set:${set.setId}` : '';
  const [color, setColor] = useState<string | null | undefined>(() => (key ? getCachedAccentColor(key) : null));
  useEffect(() => {
    if (!set) {
      setColor(null);
      return;
    }
    let cancelled = false;
    const cached = getCachedAccentColor(key);
    if (cached !== undefined) {
      setColor(cached);
      return;
    }
    setColor(undefined);
    extractDominantAccentColor(key, setIconUrl(set) ?? set.logoUrl).then((c) => {
      if (!cancelled) setColor(c);
    });
    return () => {
      cancelled = true;
    };
  }, [key]);
  return color;
}

export function clearAccentColorCache(): void {
  colorCache.clear();
}
