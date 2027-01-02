import { getDb } from '../db/database';

const objectUrlCache = new Map<string, string>();
const inflightLoads = new Map<string, Promise<string | null>>();

export function invalidateMediaCache(key?: string) {
  if (key) {
    const prev = objectUrlCache.get(key);
    if (prev) {
      URL.revokeObjectURL(prev);
      objectUrlCache.delete(key);
    }
    return;
  }
  for (const url of objectUrlCache.values()) {
    URL.revokeObjectURL(url);
  }
  objectUrlCache.clear();
}

export async function resolveImageUrl(
  rawUrl?: string | null,
  customKey?: string | null,
  tcgplayerIdForHiRes?: number | null,
  preferHiRes = false
): Promise<string | null> {
  // 1. Custom / uploaded local image always wins
  if (customKey) {
    const cCacheKey = `custom:${customKey}`;
    if (objectUrlCache.has(cCacheKey)) return objectUrlCache.get(cCacheKey)!;
    if (!inflightLoads.has(cCacheKey)) {
      inflightLoads.set(
        cCacheKey,
        (async () => {
          try {
            const db = await getDb();
            const blob = await db.get('customImages', customKey);
            if (!blob) return null;
            const objUrl = URL.createObjectURL(blob);
            objectUrlCache.set(cCacheKey, objUrl);
            return objUrl;
          } finally {
            inflightLoads.delete(cCacheKey);
          }
        })()
      );
    }
    const found = await inflightLoads.get(cCacheKey)!;
    if (found) return found;
  }

  // 2. Module image stored as Blob in IndexedDB (`modimg://...`)
  if (rawUrl && rawUrl.startsWith('modimg://')) {
    if (objectUrlCache.has(rawUrl)) return objectUrlCache.get(rawUrl)!;
    if (!inflightLoads.has(rawUrl)) {
      inflightLoads.set(
        rawUrl,
        (async () => {
          try {
            const db = await getDb();
            const blob = await db.get('moduleImages', rawUrl);
            if (!blob) return null;
            const objUrl = URL.createObjectURL(blob);
            objectUrlCache.set(rawUrl, objUrl);
            return objUrl;
          } finally {
            inflightLoads.delete(rawUrl);
          }
        })()
      );
    }
    const modUrl = await inflightLoads.get(rawUrl)!;
    if (modUrl) return modUrl;
    if (preferHiRes && tcgplayerIdForHiRes && tcgplayerIdForHiRes > 0) {
      return `https://tcgplayer-cdn.tcgplayer.com/product/${tcgplayerIdForHiRes}_in_1000x1000.jpg`;
    }
    return null;
  }

  // 3. Hi-Res TCGplayer fallback when requested
  if (preferHiRes && tcgplayerIdForHiRes && tcgplayerIdForHiRes > 0 && !rawUrl) {
    return `https://tcgplayer-cdn.tcgplayer.com/product/${tcgplayerIdForHiRes}_in_1000x1000.jpg`;
  }

  return rawUrl && rawUrl.trim().length > 0 ? rawUrl : null;
}

export async function saveCustomImageBlob(
  itemType: 'card' | 'sealed',
  itemId: string,
  blob: Blob
): Promise<string> {
  const key = `${itemType}|${itemId}`;
  const db = await getDb();
  await db.put('customImages', blob, key);
  invalidateMediaCache(`custom:${key}`);
  const objUrl = URL.createObjectURL(blob);
  objectUrlCache.set(`custom:${key}`, objUrl);
  return objUrl;
}

export async function deleteCustomImageBlob(itemType: 'card' | 'sealed', itemId: string): Promise<void> {
  const key = `${itemType}|${itemId}`;
  const db = await getDb();
  await db.delete('customImages', key);
  invalidateMediaCache(`custom:${key}`);
}

export async function hasCustomImageBlob(itemType: 'card' | 'sealed', itemId: string): Promise<boolean> {
  const key = `${itemType}|${itemId}`;
  const db = await getDb();
  const blob = await db.get('customImages', key);
  return !!blob;
}

export async function countAndSizeCustomImages(): Promise<{ count: number; bytes: number }> {
  const db = await getDb();
  let count = 0;
  let bytes = 0;
  let cursor = await db.transaction('customImages', 'readonly').store.openCursor();
  while (cursor) {
    count++;
    bytes += cursor.value.size;
    cursor = await cursor.continue();
  }
  return { count, bytes };
}

/**
 * Extracts up to `maxColors` (default 3) visually distinct quantized hex colors
 * weighted toward the image edges for the sealed product whitebox color picker.
 */
export async function suggestColorsFromImage(imgUrl: string, maxColors = 3): Promise<string[]> {
  return new Promise((resolve) => {
    const img = new Image();
    img.crossOrigin = 'anonymous';
    img.onload = () => {
      try {
        const size = 64;
        const canvas = document.createElement('canvas');
        canvas.width = size;
        canvas.height = size;
        const ctx = canvas.getContext('2d');
        if (!ctx) return resolve(['#FFFFFF', '#1C1C1E', '#E8E8ED'].slice(0, maxColors));
        ctx.drawImage(img, 0, 0, size, size);
        const { data } = ctx.getImageData(0, 0, size, size);
        const buckets = new Map<string, { r: number; g: number; b: number; weight: number }>();

        for (let y = 0; y < size; y++) {
          for (let x = 0; x < size; x++) {
            const idx = (y * size + x) * 4;
            const a = data[idx + 3];
            if (a < 180) continue;
            const r = data[idx];
            const g = data[idx + 1];
            const b = data[idx + 2];
            const isBorder = x < 8 || y < 8 || x >= size - 8 || y >= size - 8;
            const qr = Math.round(r / 24) * 24;
            const qg = Math.round(g / 24) * 24;
            const qb = Math.round(b / 24) * 24;
            const key = `${qr},${qg},${qb}`;
            const cur = buckets.get(key) ?? { r: 0, g: 0, b: 0, weight: 0 };
            const w = isBorder ? 3 : 1;
            cur.r += r * w;
            cur.g += g * w;
            cur.b += b * w;
            cur.weight += w;
            buckets.set(key, cur);
          }
        }

        const sorted = [...buckets.values()]
          .sort((a, b) => b.weight - a.weight)
          .map((b) => ({
            r: Math.min(255, Math.round(b.r / b.weight)),
            g: Math.min(255, Math.round(b.g / b.weight)),
            b: Math.min(255, Math.round(b.b / b.weight)),
          }));

        const chosen: Array<{ r: number; g: number; b: number }> = [];
        for (const c of sorted) {
          if (chosen.length >= maxColors) break;
          const tooClose = chosen.some(
            (e) => Math.hypot(e.r - c.r, e.g - c.g, e.b - c.b) < 42
          );
          if (!tooClose) chosen.push(c);
        }

        const toHex = (c: { r: number; g: number; b: number }) =>
          `#${[c.r, c.g, c.b].map((n) => n.toString(16).padStart(2, '0')).join('').toUpperCase()}`;

        const result = chosen.map(toHex);
        if (result.length === 0) return resolve(['#FFFFFF', '#E8E8ED', '#1C1C1E'].slice(0, maxColors));
        resolve(result);
      } catch {
        resolve(['#FFFFFF', '#E8E8ED', '#1C1C1E'].slice(0, maxColors));
      }
    };
    img.onerror = () => resolve(['#FFFFFF', '#E8E8ED', '#1C1C1E'].slice(0, maxColors));
    img.src = imgUrl;
  });
}

/**
 * Extracts a single vibrant accent color for the subtle hero glow behind card/sealed details.
 */
export async function extractGlowColor(imgUrl: string): Promise<string> {
  const colors = await suggestColorsFromImage(imgUrl, 4);
  for (const hex of colors) {
    const r = parseInt(hex.slice(1, 3), 16);
    const g = parseInt(hex.slice(3, 5), 16);
    const b = parseInt(hex.slice(5, 7), 16);
    const max = Math.max(r, g, b);
    const min = Math.min(r, g, b);
    const sat = max === 0 ? 0 : (max - min) / max;
    const lum = (0.299 * r + 0.587 * g + 0.114 * b) / 255;
    if (sat > 0.22 && lum > 0.18 && lum < 0.85) return hex;
  }
  return '#4A5568';
}
