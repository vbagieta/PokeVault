// 1:1 port of Android com.example.scanner.CardVisualHasher using BigInt 64-bit hashes

export interface VisualFingerprint {
  artDHash: bigint;
  fullDHash: bigint;
  colorSignature: bigint;
}

export interface SerializedVisualFingerprint {
  artDHashHex: string;
  fullDHashHex: string;
  colorSignatureHex: string;
}

const MASK_64 = 0xffffffffffffffffn;
const MASK_32 = 0xffffffffn;

// Standard Pokémon card artwork region (normalized 0..1)
const ART_LEFT = 0.08;
const ART_TOP = 0.12;
const ART_RIGHT = 0.92;
const ART_BOTTOM = 0.56;

// Inner full card region (trimmed borders to resist framing jitter)
const FULL_LEFT = 0.05;
const FULL_TOP = 0.05;
const FULL_RIGHT = 0.95;
const FULL_BOTTOM = 0.95;

function popcount32(x: number): number {
  let v = x >>> 0;
  v = v - ((v >>> 1) & 0x55555555);
  v = (v & 0x33333333) + ((v >>> 2) & 0x33333333);
  return (((v + (v >>> 4)) & 0x0f0f0f0f) * 0x01010101) >>> 24;
}

export function bitCount64(val: bigint): number {
  const unsigned = val & MASK_64;
  return popcount32(Number(unsigned & MASK_32)) + popcount32(Number((unsigned >> 32n) & MASK_32));
}

export function hexToHash64(hex: string): bigint {
  const clean = (hex || '').trim();
  if (!clean) return 0n;
  try {
    return BigInt(`0x${clean}`) & MASK_64;
  } catch {
    return 0n;
  }
}

export function hash64ToHex(val: bigint): string {
  return (val & MASK_64).toString(16).padStart(16, '0');
}

export function hammingDistance(a: bigint, b: bigint): number {
  return bitCount64(a ^ b);
}

export function colorDistance(a: bigint, b: bigint): number {
  // Each nibble encodes 4 binary color tests; Hamming distance across all 16 nibbles equals total bit diff
  return bitCount64(a ^ b);
}

export function serializeFingerprint(fp: VisualFingerprint): SerializedVisualFingerprint {
  return {
    artDHashHex: hash64ToHex(fp.artDHash),
    fullDHashHex: hash64ToHex(fp.fullDHash),
    colorSignatureHex: hash64ToHex(fp.colorSignature),
  };
}

function luma(r: number, g: number, b: number): number {
  return Math.floor((r * 299 + g * 587 + b * 114) / 1000);
}

function createOffscreenCanvas(w: number, h: number): HTMLCanvasElement {
  const canvas = document.createElement('canvas');
  canvas.width = Math.max(1, Math.round(w));
  canvas.height = Math.max(1, Math.round(h));
  return canvas;
}

function getNormalizedCropRect(
  w: number,
  h: number,
  leftFrac: number,
  topFrac: number,
  rightFrac: number,
  bottomFrac: number
): { sx: number; sy: number; sw: number; sh: number } {
  const left = Math.max(0, Math.min(Math.max(0, w - 1), Math.floor(w * leftFrac)));
  const top = Math.max(0, Math.min(Math.max(0, h - 1), Math.floor(h * topFrac)));
  const right = Math.max(left + 1, Math.min(w, Math.floor(w * rightFrac)));
  const bottom = Math.max(top + 1, Math.min(h, Math.floor(h * bottomFrac)));
  return { sx: left, sy: top, sw: Math.max(1, right - left), sh: Math.max(1, bottom - top) };
}

export function computeDHashFromSource(
  source: CanvasImageSource,
  sx: number,
  sy: number,
  sw: number,
  sh: number
): bigint {
  const canvas = createOffscreenCanvas(9, 8);
  const ctx = canvas.getContext('2d', { willReadFrequently: true });
  if (!ctx) return 0n;
  ctx.imageSmoothingEnabled = true;
  ctx.imageSmoothingQuality = 'medium';
  ctx.drawImage(source, sx, sy, sw, sh, 0, 0, 9, 8);
  const data = ctx.getImageData(0, 0, 9, 8).data;

  let hash = 0n;
  let bit = 0n;
  for (let y = 0; y < 8; y++) {
    const rowOff = y * 9 * 4;
    let prevLuma = luma(data[rowOff], data[rowOff + 1], data[rowOff + 2]);
    for (let x = 1; x < 9; x++) {
      const idx = rowOff + x * 4;
      const curLuma = luma(data[idx], data[idx + 1], data[idx + 2]);
      if (curLuma > prevLuma) {
        hash |= 1n << bit;
      }
      prevLuma = curLuma;
      bit += 1n;
    }
  }
  return hash;
}

export function computeColorSignatureFromSource(
  source: CanvasImageSource,
  sx: number,
  sy: number,
  sw: number,
  sh: number
): bigint {
  const canvas = createOffscreenCanvas(4, 4);
  const ctx = canvas.getContext('2d', { willReadFrequently: true });
  if (!ctx) return 0n;
  ctx.imageSmoothingEnabled = true;
  ctx.imageSmoothingQuality = 'medium';
  ctx.drawImage(source, sx, sy, sw, sh, 0, 0, 4, 4);
  const data = ctx.getImageData(0, 0, 4, 4).data;

  let sig = 0n;
  let shift = 0n;
  for (let i = 0; i < 16; i++) {
    const off = i * 4;
    const r = data[off];
    const g = data[off + 1];
    const b = data[off + 2];
    const l = luma(r, g, b);
    let nibble = 0n;
    if (l >= 128) nibble |= 1n;
    if (r >= g) nibble |= 2n;
    if (g >= b) nibble |= 4n;
    if (r >= b) nibble |= 8n;
    sig |= nibble << shift;
    shift += 4n;
  }
  return sig;
}

export function computeFingerprintFromCanvas(canvas: HTMLCanvasElement): VisualFingerprint {
  const w = canvas.width;
  const h = canvas.height;
  const art = getNormalizedCropRect(w, h, ART_LEFT, ART_TOP, ART_RIGHT, ART_BOTTOM);
  const full = getNormalizedCropRect(w, h, FULL_LEFT, FULL_TOP, FULL_RIGHT, FULL_BOTTOM);
  return {
    artDHash: computeDHashFromSource(canvas, art.sx, art.sy, art.sw, art.sh),
    fullDHash: computeDHashFromSource(canvas, full.sx, full.sy, full.sw, full.sh),
    colorSignature: computeColorSignatureFromSource(canvas, art.sx, art.sy, art.sw, art.sh),
  };
}

export async function hashImageBlob(blob: Blob): Promise<VisualFingerprint | null> {
  if (typeof createImageBitmap !== 'function') return null;
  let bitmap: ImageBitmap | null = null;
  try {
    bitmap = await createImageBitmap(blob);
    const w = bitmap.width;
    const h = bitmap.height;
    if (w <= 0 || h <= 0) return null;
    const art = getNormalizedCropRect(w, h, ART_LEFT, ART_TOP, ART_RIGHT, ART_BOTTOM);
    const full = getNormalizedCropRect(w, h, FULL_LEFT, FULL_TOP, FULL_RIGHT, FULL_BOTTOM);
    return {
      artDHash: computeDHashFromSource(bitmap, art.sx, art.sy, art.sw, art.sh),
      fullDHash: computeDHashFromSource(bitmap, full.sx, full.sy, full.sw, full.sh),
      colorSignature: computeColorSignatureFromSource(bitmap, art.sx, art.sy, art.sw, art.sh),
    };
  } catch {
    return null;
  } finally {
    bitmap?.close?.();
  }
}
