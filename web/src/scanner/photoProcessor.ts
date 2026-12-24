// 1:1 port of Android com.example.scanner.ScannerPhotoProcessor
// Uses Sobel edge detection + prefix-sum 63:88 crop, 64-bit dHash, and lazy-loaded tesseract.js OCR

import { CardCatalogEntity, CardVisualHashEntity } from '../domain/models';
import { extractNameCandidate, extractNumberCandidates, matchScannedCard, ScanMatchResult } from './cardMatcher';
import { computeFingerprintFromCanvas } from './visualHasher';

export const CARD_ASPECT_RATIO = 63 / 88;
export const FRAME_WIDTH_FRACTION = 0.74;

export interface NormalizedRect {
  left: number;
  top: number;
  right: number;
  bottom: number;
}

function cropCanvas(
  src: HTMLCanvasElement,
  sx: number,
  sy: number,
  sw: number,
  sh: number,
  outW = sw,
  outH = sh
): HTMLCanvasElement {
  const c = document.createElement('canvas');
  c.width = Math.max(1, Math.round(outW));
  c.height = Math.max(1, Math.round(outH));
  const ctx = c.getContext('2d');
  if (ctx) {
    ctx.imageSmoothingEnabled = true;
    ctx.imageSmoothingQuality = 'high';
    ctx.drawImage(src, sx, sy, sw, sh, 0, 0, c.width, c.height);
  }
  return c;
}

function findBestCardRectInSearchCanvas(searchCanvas: HTMLCanvasElement): NormalizedRect | null {
  const targetW = 160;
  const targetH = Math.max(
    80,
    Math.min(320, Math.round((searchCanvas.height / Math.max(1, searchCanvas.width)) * targetW))
  );
  const small = cropCanvas(searchCanvas, 0, 0, searchCanvas.width, searchCanvas.height, targetW, targetH);
  const ctx = small.getContext('2d', { willReadFrequently: true });
  if (!ctx) return null;

  const data = ctx.getImageData(0, 0, targetW, targetH).data;
  const luma = new Int32Array(targetW * targetH);
  for (let i = 0; i < luma.length; i++) {
    const p = i * 4;
    luma[i] = Math.floor((data[p] * 299 + data[p + 1] * 587 + data[p + 2] * 114) / 1000);
  }

  const gx = new Float32Array(targetW * targetH);
  const gy = new Float32Array(targetW * targetH);
  for (let y = 1; y < targetH - 1; y++) {
    const rowOff = y * targetW;
    const prevOff = (y - 1) * targetW;
    const nextOff = (y + 1) * targetW;
    for (let x = 1; x < targetW - 1; x++) {
      const dx =
        -luma[prevOff + x - 1] +
        luma[prevOff + x + 1] -
        2 * luma[rowOff + x - 1] +
        2 * luma[rowOff + x + 1] -
        luma[nextOff + x - 1] +
        luma[nextOff + x + 1];
      const dy =
        -luma[prevOff + x - 1] -
        2 * luma[prevOff + x] -
        luma[prevOff + x + 1] +
        luma[nextOff + x - 1] +
        2 * luma[nextOff + x] +
        luma[nextOff + x + 1];
      gx[rowOff + x] = Math.abs(dx);
      gy[rowOff + x] = Math.abs(dy);
    }
  }

  // Prefix sums for O(1) edge integrals
  const colPrefix: Float32Array[] = new Array(targetW);
  for (let x = 0; x < targetW; x++) {
    const col = new Float32Array(targetH + 1);
    let acc = 0;
    for (let y = 0; y < targetH; y++) {
      acc += gx[y * targetW + x];
      col[y + 1] = acc;
    }
    colPrefix[x] = col;
  }

  const rowPrefix: Float32Array[] = new Array(targetH);
  for (let y = 0; y < targetH; y++) {
    const row = new Float32Array(targetW + 1);
    let acc = 0;
    const rowOff = y * targetW;
    for (let x = 0; x < targetW; x++) {
      acc += gy[rowOff + x];
      row[x + 1] = acc;
    }
    rowPrefix[y] = row;
  }

  const minCardW = Math.floor(targetW * 0.68);
  const maxCardW = Math.floor(targetW * 0.97);
  const step = 4;
  let bestScore = 0;
  let bestRect: NormalizedRect | null = null;
  const centerX = targetW / 2;
  const centerY = targetH / 2;

  for (let candW = minCardW; candW <= maxCardW; candW += 6) {
    const candH = Math.floor(candW / CARD_ASPECT_RATIO);
    if (candH < Math.floor(targetH * 0.48) || candH > Math.floor(targetH * 0.96)) continue;
    const maxX = targetW - candW - 2;
    const maxY = targetH - candH - 2;
    for (let x1 = 2; x1 <= maxX; x1 += step) {
      const x2 = x1 + candW;
      const x1Next = Math.min(targetW - 1, x1 + 1);
      const x2Prev = Math.max(0, x2 - 1);
      for (let y1 = 2; y1 <= maxY; y1 += step) {
        const y2 = y1 + candH;
        const y1Next = Math.min(targetH - 1, y1 + 1);
        const y2Prev = Math.max(0, y2 - 1);

        const leftEdge =
          (colPrefix[x1][y2] - colPrefix[x1][y1] + (colPrefix[x1Next][y2] - colPrefix[x1Next][y1])) /
          (2 * candH);
        const rightEdge =
          (colPrefix[x2][y2] - colPrefix[x2][y1] + (colPrefix[x2Prev][y2] - colPrefix[x2Prev][y1])) /
          (2 * candH);
        const topEdge =
          (rowPrefix[y1][x2] - rowPrefix[y1][x1] + (rowPrefix[y1Next][x2] - rowPrefix[y1Next][x1])) /
          (2 * candW);
        const bottomEdge =
          (rowPrefix[y2][x2] - rowPrefix[y2][x1] + (rowPrefix[y2Prev][x2] - rowPrefix[y2Prev][x1])) /
          (2 * candW);

        const minEdge = Math.min(leftEdge, rightEdge, topEdge, bottomEdge);
        const avgEdge = (leftEdge + rightEdge + topEdge + bottomEdge) / 4;
        const cx = (x1 + x2) / 2;
        const cy = (y1 + y2) / 2;
        const distNorm = Math.abs(cx - centerX) / targetW + Math.abs(cy - centerY) / targetH;
        const centerWeight = Math.max(0.65, 1 - distNorm * 0.35);
        const score = (avgEdge + minEdge * 0.5) * centerWeight;
        if (score > bestScore) {
          bestScore = score;
          bestRect = {
            left: x1 / targetW,
            top: y1 / targetH,
            right: x2 / targetW,
            bottom: y2 / targetH,
          };
        }
      }
    }
  }

  if (bestScore >= 46 && bestRect) {
    const padW = (bestRect.right - bestRect.left) * 0.025;
    const padH = (bestRect.bottom - bestRect.top) * 0.025;
    return {
      left: Math.max(0, Math.min(0.95, bestRect.left - padW)),
      top: Math.max(0, Math.min(0.95, bestRect.top - padH)),
      right: Math.max(0.05, Math.min(1, bestRect.right + padW)),
      bottom: Math.max(0.05, Math.min(1, bestRect.bottom + padH)),
    };
  }
  return null;
}

export function detectAndCropCard(
  viewportCanvas: HTMLCanvasElement,
  frameNormalized: NormalizedRect | null = null
): HTMLCanvasElement {
  const w = viewportCanvas.width;
  const h = viewportCanvas.height;
  if (w < 64 || h < 64) return viewportCanvas;

  const baseFrame: NormalizedRect = frameNormalized ?? (() => {
    const fw = FRAME_WIDTH_FRACTION;
    const fh = Math.min((fw * w) / CARD_ASPECT_RATIO / h, 0.66);
    const adjFw = (fh * h * CARD_ASPECT_RATIO) / w;
    return {
      left: (1 - adjFw) / 2,
      top: (1 - fh) / 2,
      right: (1 + adjFw) / 2,
      bottom: (1 + fh) / 2,
    };
  })();

  const padX = (baseFrame.right - baseFrame.left) * 0.16;
  const padY = (baseFrame.bottom - baseFrame.top) * 0.16;
  const searchLeft = Math.max(0, Math.min(w - 1, Math.floor((baseFrame.left - padX) * w)));
  const searchTop = Math.max(0, Math.min(h - 1, Math.floor((baseFrame.top - padY) * h)));
  const searchRight = Math.max(searchLeft + 1, Math.min(w, Math.floor((baseFrame.right + padX) * w)));
  const searchBottom = Math.max(searchTop + 1, Math.min(h, Math.floor((baseFrame.bottom + padY) * h)));
  const searchW = searchRight - searchLeft;
  const searchH = searchBottom - searchTop;

  const searchCanvas = cropCanvas(viewportCanvas, searchLeft, searchTop, searchW, searchH);
  const detected = findBestCardRectInSearchCanvas(searchCanvas);

  let finalLeft: number;
  let finalTop: number;
  let finalRight: number;
  let finalBottom: number;

  if (detected) {
    finalLeft = Math.max(0, Math.min(w - 2, Math.floor(searchLeft + detected.left * searchW)));
    finalTop = Math.max(0, Math.min(h - 2, Math.floor(searchTop + detected.top * searchH)));
    finalRight = Math.max(finalLeft + 1, Math.min(w, Math.floor(searchLeft + detected.right * searchW)));
    finalBottom = Math.max(finalTop + 1, Math.min(h, Math.floor(searchTop + detected.bottom * searchH)));
  } else {
    finalLeft = Math.max(0, Math.min(w - 2, Math.floor(baseFrame.left * w)));
    finalTop = Math.max(0, Math.min(h - 2, Math.floor(baseFrame.top * h)));
    finalRight = Math.max(finalLeft + 1, Math.min(w, Math.floor(baseFrame.right * w)));
    finalBottom = Math.max(finalTop + 1, Math.min(h, Math.floor(baseFrame.bottom * h)));
  }

  return cropCanvas(
    viewportCanvas,
    finalLeft,
    finalTop,
    Math.max(1, finalRight - finalLeft),
    Math.max(1, finalBottom - finalTop)
  );
}

type TesseractWorker = Awaited<ReturnType<(typeof import('tesseract.js'))['createWorker']>>;

let latinWorkerPromise: Promise<TesseractWorker | null> | null = null;
let jpWorkerPromise: Promise<TesseractWorker | null> | null = null;

function getLatinWorker(): Promise<TesseractWorker | null> {
  if (!latinWorkerPromise) {
    latinWorkerPromise = import('tesseract.js')
      .then((m) => m.createWorker('eng'))
      .catch(() => {
        latinWorkerPromise = null;
        return null;
      });
  }
  return latinWorkerPromise;
}

function getJpWorker(): Promise<TesseractWorker | null> {
  if (!jpWorkerPromise) {
    jpWorkerPromise = import('tesseract.js')
      .then((m) => m.createWorker('jpn'))
      .catch(() => {
        jpWorkerPromise = null;
        return null;
      });
  }
  return jpWorkerPromise;
}

async function runOcrWithTimeout(
  workerPromise: Promise<TesseractWorker | null>,
  canvas: HTMLCanvasElement,
  timeoutMs = 12000
): Promise<string> {
  try {
    const worker = await Promise.race([
      workerPromise,
      new Promise<null>((resolve) => setTimeout(() => resolve(null), timeoutMs)),
    ]);
    if (!worker) return '';
    const result = await Promise.race([
      worker.recognize(canvas),
      new Promise<null>((resolve) => setTimeout(() => resolve(null), timeoutMs)),
    ]);
    return result?.data?.text ?? '';
  } catch {
    return '';
  }
}

function upscaleStripIfSmall(strip: HTMLCanvasElement, minHeight = 260): HTMLCanvasElement {
  if (strip.height >= minHeight || strip.height <= 0) return strip;
  const scale = Math.min(2.5, minHeight / strip.height);
  return cropCanvas(
    strip,
    0,
    0,
    strip.width,
    strip.height,
    Math.max(1, Math.round(strip.width * scale)),
    Math.max(1, Math.round(strip.height * scale))
  );
}

export async function analyzeCardCanvas(params: {
  cardCanvas: HTMLCanvasElement;
  catalogCards: CardCatalogEntity[];
  visualHashes: CardVisualHashEntity[];
  enableOcr?: boolean;
}): Promise<ScanMatchResult> {
  const { cardCanvas, catalogCards, visualHashes, enableOcr = true } = params;
  const fingerprint = computeFingerprintFromCanvas(cardCanvas);

  let bottomText = '';
  let topLatinText = '';
  let topJpText = '';

  if (enableOcr) {
    const h = cardCanvas.height;
    const w = cardCanvas.width;
    const bottomStrip = upscaleStripIfSmall(
      cropCanvas(cardCanvas, 0, Math.floor(h * 0.76), w, Math.max(1, Math.ceil(h * 0.24)))
    );
    const topStrip = upscaleStripIfSmall(
      cropCanvas(cardCanvas, 0, 0, w, Math.max(1, Math.ceil(h * 0.3)))
    );

    const hasJpCatalog = catalogCards.some((c) => {
      const l = c.language.toLowerCase();
      return l === 'ja' || l === 'jp';
    });

    // Sequential on same eng worker to avoid race conditions, parallel with JP worker if needed
    const latinPromise = (async () => {
      const b = await runOcrWithTimeout(getLatinWorker(), bottomStrip);
      const t = await runOcrWithTimeout(getLatinWorker(), topStrip);
      return [b, t] as const;
    })();

    const jpPromise = hasJpCatalog
      ? runOcrWithTimeout(getJpWorker(), topStrip)
      : Promise.resolve('');

    const [[bText, tText], jText] = await Promise.all([latinPromise, jpPromise]);
    bottomText = bText;
    topLatinText = tText;
    topJpText = jText;

    // Positional fallback on full card if either number or name was missed
    const initialNums = extractNumberCandidates(bottomText);
    const initialName = extractNameCandidate(topLatinText);
    if ((initialNums.length === 0 || !initialName) && (bText || tText)) {
      const worker = await getLatinWorker();
      if (worker) {
        try {
          const fullRes = await Promise.race([
            worker.recognize(cardCanvas),
            new Promise<null>((resolve) => setTimeout(() => resolve(null), 10000)),
          ]);
          const lines = (fullRes?.data as { lines?: { text: string; bbox: { y0: number; y1: number } }[] } | undefined)?.lines;
          if (lines && lines.length > 0) {
            const topFallback: string[] = [];
            const botFallback: string[] = [];
            for (const line of lines) {
              const cy = (line.bbox.y0 + line.bbox.y1) / 2 / Math.max(1, h);
              if (cy <= 0.28) topFallback.push(line.text);
              else if (cy >= 0.72) botFallback.push(line.text);
            }
            if (initialNums.length === 0 && botFallback.length > 0) {
              bottomText = `${bottomText}\n${botFallback.join('\n')}`.trim();
            }
            if (!initialName && topFallback.length > 0) {
              topLatinText = `${topLatinText}\n${topFallback.join('\n')}`.trim();
            }
          }
        } catch {
          // Visual + initial OCR still valid
        }
      }
    }
  }

  const combinedTop =
    topJpText.trim() && topLatinText.trim().length < 3
      ? topJpText
      : `${topLatinText}\n${topJpText}`.trim();

  return matchScannedCard({
    rawBottomText: bottomText,
    rawTopText: combinedTop,
    fingerprint,
    catalogCards,
    visualHashes,
  });
}

export async function fileToCanvas(file: File | Blob): Promise<HTMLCanvasElement> {
  const bitmap = await createImageBitmap(file);
  try {
    const maxDim = 1600;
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
    if (ctx) ctx.drawImage(bitmap, 0, 0, w, h);
    return canvas;
  } finally {
    bitmap.close?.();
  }
}
