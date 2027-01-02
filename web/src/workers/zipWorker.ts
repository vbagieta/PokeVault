import { unzipSync } from 'fflate';

export interface WorkerRequest {
  id: number;
  buffer: ArrayBuffer;
}

export interface ParsedImageEntry {
  path: string;
  mime: string;
  bytes: ArrayBuffer;
}

export interface WorkerResponse {
  id: number;
  ok: boolean;
  error?: string;
  manifest?: Record<string, unknown>;
  sets?: Record<string, unknown>[];
  cards?: Record<string, unknown>[];
  sealed?: Record<string, unknown>[];
  images?: ParsedImageEntry[];
}

function guessMime(path: string): string {
  const lower = path.toLowerCase();
  if (lower.endsWith('.webp')) return 'image/webp';
  if (lower.endsWith('.png')) return 'image/png';
  if (lower.endsWith('.jpg') || lower.endsWith('.jpeg')) return 'image/jpeg';
  if (lower.endsWith('.svg')) return 'image/svg+xml';
  return 'application/octet-stream';
}

const decoder = new TextDecoder('utf-8');

self.onmessage = (event: MessageEvent<WorkerRequest>) => {
  const { id, buffer } = event.data;
  try {
    const entries = unzipSync(new Uint8Array(buffer));
    let manifest: Record<string, unknown> | undefined;
    let sets: Record<string, unknown>[] = [];
    let cards: Record<string, unknown>[] = [];
    let sealed: Record<string, unknown>[] = [];
    const images: ParsedImageEntry[] = [];
    const transferables: Transferable[] = [];

    for (const [rawName, data] of Object.entries(entries)) {
      const cleanName = rawName.replace(/\\/g, '/').replace(/^\/+/, '');
      if (!cleanName || cleanName.includes('..') || cleanName.endsWith('/')) continue;
      const lower = cleanName.toLowerCase();

      if (lower === 'manifest.json') {
        manifest = JSON.parse(decoder.decode(data));
      } else if (lower === 'set_info.json') {
        const parsed = JSON.parse(decoder.decode(data));
        sets = Array.isArray(parsed) ? parsed : [];
      } else if (lower === 'card_info.json') {
        const parsed = JSON.parse(decoder.decode(data));
        cards = Array.isArray(parsed) ? parsed : [];
      } else if (lower === 'sealed_info.json') {
        const parsed = JSON.parse(decoder.decode(data));
        sealed = Array.isArray(parsed) ? parsed : [];
      } else if (
        lower.startsWith('images/') &&
        (lower.endsWith('.webp') || lower.endsWith('.png') || lower.endsWith('.jpg') || lower.endsWith('.jpeg'))
      ) {
        const copy = data.slice().buffer;
        transferables.push(copy);
        images.push({
          path: cleanName,
          mime: guessMime(cleanName),
          bytes: copy,
        });
      }
    }

    const msg: WorkerResponse = {
      id,
      ok: true,
      manifest,
      sets,
      cards,
      sealed,
      images,
    };
    (self as unknown as DedicatedWorkerGlobalScope).postMessage(msg, transferables);
  } catch (err) {
    const msg: WorkerResponse = {
      id,
      ok: false,
      error: err instanceof Error ? err.message : String(err),
    };
    (self as unknown as DedicatedWorkerGlobalScope).postMessage(msg);
  }
};
