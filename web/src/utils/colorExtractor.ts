// 1:1 port of com.example.ui.util.SetImageColorExtractor

const NO_ACCENT = '__NONE__';
const colorCache = new Map<string, string>();
const MAX_CACHE = 160;

export function getCachedDominantColor(cacheKey: string): string | null {
  const val = colorCache.get(cacheKey);
  if (!val || val === NO_ACCENT) return null;
  return val;
}

function rgbToHsv(r: number, g: number, b: number): [number, number, number] {
  const rn = r / 255;
  const gn = g / 255;
  const bn = b / 255;
  const max = Math.max(rn, gn, bn);
  const min = Math.min(rn, gn, bn);
  const d = max - min;
  let h = 0;
  if (d !== 0) {
    if (max === rn) h = ((gn - bn) / d) % 6;
    else if (max === gn) h = (bn - rn) / d + 2;
    else h = (rn - gn) / d + 4;
    h *= 60;
    if (h < 0) h += 360;
  }
  const s = max === 0 ? 0 : d / max;
  return [h, s, max];
}

function hsvToRgb(h: number, s: number, v: number): [number, number, number] {
  const c = v * s;
  const x = c * (1 - Math.abs(((h / 60) % 2) - 1));
  const m = v - c;
  let rn = 0;
  let gn = 0;
  let bn = 0;
  if (h < 60) [rn, gn, bn] = [c, x, 0];
  else if (h < 120) [rn, gn, bn] = [x, c, 0];
  else if (h < 180) [rn, gn, bn] = [0, c, x];
  else if (h < 240) [rn, gn, bn] = [0, x, c];
  else if (h < 300) [rn, gn, bn] = [x, 0, c];
  else [rn, gn, bn] = [c, 0, x];
  return [Math.round((rn + m) * 255), Math.round((gn + m) * 255), Math.round((bn + m) * 255)];
}

export function extractDominantColorFromImage(cacheKey: string, img: HTMLImageElement): string | null {
  const cached = colorCache.get(cacheKey);
  if (cached !== undefined) {
    return cached === NO_ACCENT ? null : cached;
  }
  let result: string | null = null;
  try {
    const sampleSize = 24;
    const canvas = document.createElement('canvas');
    canvas.width = sampleSize;
    canvas.height = sampleSize;
    const ctx = canvas.getContext('2d', { willReadFrequently: true });
    if (ctx) {
      ctx.drawImage(img, 0, 0, sampleSize, sampleSize);
      const data = ctx.getImageData(0, 0, sampleSize, sampleSize).data;
      const bucketCount = 24;
      const bucketWeights = new Float32Array(bucketCount);
      const bucketR = new Float32Array(bucketCount);
      const bucketG = new Float32Array(bucketCount);
      const bucketB = new Float32Array(bucketCount);
      let totalWeight = 0;
      for (let i = 0; i < data.length; i += 4) {
        const r = data[i];
        const g = data[i + 1];
        const b = data[i + 2];
        const a = data[i + 3];
        if (a < 100) continue;
        const [h, s, v] = rgbToHsv(r, g, b);
        if (v < 0.16 || s < 0.22) continue;
        const bucket = Math.min(bucketCount - 1, Math.max(0, Math.floor((h / 360) * bucketCount)));
        const weight = (a / 255) * (0.4 + s * 1.8) * (0.45 + v * 0.7);
        bucketWeights[bucket] += weight;
        bucketR[bucket] += r * weight;
        bucketG[bucket] += g * weight;
        bucketB[bucket] += b * weight;
        totalWeight += weight;
      }
      if (totalWeight > 0) {
        let bestBucket = 0;
        let bestWeight = -1;
        for (let i = 0; i < bucketCount; i++) {
          if (bucketWeights[i] > bestWeight) {
            bestWeight = bucketWeights[i];
            bestBucket = i;
          }
        }
        if (bestWeight > 0) {
          const avgR = Math.min(255, Math.max(0, Math.round(bucketR[bestBucket] / bestWeight)));
          const avgG = Math.min(255, Math.max(0, Math.round(bucketG[bestBucket] / bestWeight)));
          const avgB = Math.min(255, Math.max(0, Math.round(bucketB[bestBucket] / bestWeight)));
          const [fh, fs, fv] = rgbToHsv(avgR, avgG, avgB);
          const cs = Math.min(0.9, Math.max(0.48, fs));
          const cv = Math.min(0.86, Math.max(0.58, fv));
          const [fr, fg, fb] = hsvToRgb(fh, cs, cv);
          result = `rgb(${fr}, ${fg}, ${fb})`;
        }
      }
    }
  } catch {
    result = null;
  }

  if (colorCache.size >= MAX_CACHE) {
    const firstKey = colorCache.keys().next().value;
    if (firstKey !== undefined) colorCache.delete(firstKey);
  }
  colorCache.set(cacheKey, result ?? NO_ACCENT);
  return result;
}
