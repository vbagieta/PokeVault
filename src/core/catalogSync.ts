/**
 * Offline-first remote card catalog installer (GitHub Pages host: pokevault-assets).
 * Features:
 *  - Persistent Storage protection + quota pre-check (`sizeBytes * 1.5`)
 *  - Offline manifest caching in IndexedDB (`remote_cache`)
 *  - Streaming downloads (`response.body.getReader()`) with live progress
 *  - SHA-256 integrity verification via Web Crypto API
 *  - Off-main-thread unzipping & JSON parsing via `fflate` Web Worker
 *  - Independent per-part installation + concurrency lock + safe era deletion
 */
import { createStore, useStore } from './store';
import * as dao from './db';
import {
  baseEraIdFromModuleId,
  buildParsedCatalogFromRaw,
  commitParsedModuleToDb,
  deleteModuleData,
  moduleMediaPrefix,
  type ParsedModuleCatalog,
} from './importer';
import { putMediaBatch } from './mediaStorage';
import { applyInstalledModulesToPrefs } from './prefs';
import type { InstalledModuleMeta, MediaRecord, Result } from './types';
import { fail, ok } from './types';
import type { WorkerMessage, WorkerRequest } from './catalogZipWorker';

/** Retry transient WebKit/iOS IndexedDB cursor or lock errors with short backoff. */
async function withIdbRetry<T>(fn: () => Promise<T>, retries = 2): Promise<T> {
  let lastErr: unknown;
  for (let attempt = 0; attempt <= retries; attempt++) {
    try {
      return await fn();
    } catch (e) {
      lastErr = e;
      const msg = e instanceof Error ? e.message : String(e);
      const isTransient = /cursor|UnknownError|Database|transaction|AbortError/i.test(msg);
      if (!isTransient || attempt === retries) throw e;
      await new Promise((r) => setTimeout(r, 250 * (attempt + 1)));
    }
  }
  throw lastErr;
}

function formatInstallError(err: unknown): string {
  const raw = err instanceof Error ? err.message : String(err);
  if (/unable to open cursor/i.test(raw)) {
    return 'Przeglądarka (iOS Safari) miała chwilowy problem z zapisem danych lokalnych. Spróbuj ponownie — jeśli błąd się powtarza, zamknij i otwórz aplikację.';
  }
  return raw;
}

export const CATALOG_MANIFEST_URL = 'https://vbagieta.github.io/pokevault-assets/manifest.json';
const MANIFEST_CACHE_KEY = 'catalog_manifest';

export interface RemoteCatalogPart {
  id: string;
  file: string;
  url: string;
  sizeBytes: number;
  sha256: string;
  counts?: {
    sets?: number;
    cardsTotal?: number;
    cardsMapped?: number;
    sealedTotal?: number;
    sealedMapped?: number;
  };
  sets?: string[];
}

export interface RemoteCatalogEra {
  id: string;
  name: string;
  language: 'en' | 'jp' | 'zh' | string;
  setsCount: number;
  cardsTotal: number;
  cardsMapped: number;
  sealedTotal: number;
  sealedMapped: number;
  totalSizeBytes: number;
  parts: RemoteCatalogPart[];
}

export interface RemoteCatalogManifest {
  schemaVersion: string;
  generatedAt: string;
  baseUrl: string;
  eras: RemoteCatalogEra[];
}

export type StoragePersistState = 'checking' | 'persisted' | 'not-persisted' | 'unsupported';

export const storagePersistStore = createStore<StoragePersistState>('checking');
export const useStoragePersistState = (): StoragePersistState => useStore(storagePersistStore);

export interface CatalogDownloadState {
  activeEraId: string | null;
  stepLabel: string;
  progress: number; // 0..1
  errorEraId: string | null;
  errorMessage: string | null;
}

export const catalogDownloadStore = createStore<CatalogDownloadState>({
  activeEraId: null,
  stepLabel: '',
  progress: 0,
  errorEraId: null,
  errorMessage: null,
});

export const useCatalogDownloadState = (): CatalogDownloadState => useStore(catalogDownloadStore);

export function formatBytesMb(bytes: number): string {
  const mb = bytes / (1024 * 1024);
  return `${mb.toFixed(mb >= 100 ? 0 : 1).replace('.', ',')} MB`;
}

/** Request persistent browser storage so IndexedDB/Cache API isn't evicted after inactivity. */
export async function ensureStoragePersistence(): Promise<StoragePersistState> {
  if (typeof navigator === 'undefined' || !navigator.storage?.persisted) {
    storagePersistStore.set('unsupported');
    return 'unsupported';
  }
  try {
    const already = await navigator.storage.persisted();
    if (already) {
      storagePersistStore.set('persisted');
      return 'persisted';
    }
    if (typeof navigator.storage.persist === 'function') {
      const granted = await navigator.storage.persist();
      const next: StoragePersistState = granted ? 'persisted' : 'not-persisted';
      storagePersistStore.set(next);
      return next;
    }
    storagePersistStore.set('not-persisted');
    return 'not-persisted';
  } catch {
    storagePersistStore.set('not-persisted');
    return 'not-persisted';
  }
}

export interface StorageQuotaCheck {
  ok: boolean;
  freeBytes?: number;
  neededBytes: number;
}

/** Verify device has at least `requiredBytes * 1.5` free before downloading. */
export async function checkStorageQuota(requiredBytes: number): Promise<StorageQuotaCheck> {
  const neededBytes = Math.ceil(requiredBytes * 1.5);
  if (typeof navigator === 'undefined' || !navigator.storage?.estimate) {
    return { ok: true, neededBytes };
  }
  try {
    const est = await navigator.storage.estimate();
    if (typeof est.quota === 'number' && typeof est.usage === 'number' && est.quota > 0) {
      const freeBytes = Math.max(0, est.quota - est.usage);
      return { ok: freeBytes >= neededBytes, freeBytes, neededBytes };
    }
  } catch {
    /* ignore */
  }
  return { ok: true, neededBytes };
}

/** Read cached manifest from IndexedDB (for offline browsing). */
export async function loadCachedCatalogManifest(): Promise<{ manifest: RemoteCatalogManifest; updatedAt: number } | null> {
  try {
    const rec = await dao.getRemoteCache<RemoteCatalogManifest>(MANIFEST_CACHE_KEY);
    if (rec?.value && Array.isArray(rec.value.eras)) {
      return { manifest: rec.value, updatedAt: rec.updatedAt };
    }
  } catch {
    /* ignore */
  }
  return null;
}

/** Fetch live manifest (`cache: "no-store"`), persist in IndexedDB, and fall back offline. */
export async function fetchCatalogManifest(preferNetwork = true): Promise<Result<{ manifest: RemoteCatalogManifest; fromCache: boolean }>> {
  if (preferNetwork) {
    try {
      const res = await fetch(CATALOG_MANIFEST_URL, { cache: 'no-store' });
      if (!res.ok) throw new Error(`HTTP ${res.status}`);
      const json = (await res.json()) as RemoteCatalogManifest;
      if (!json || !Array.isArray(json.eras)) {
        throw new Error('Nieprawidłowa struktura pliku manifest.json.');
      }
      await dao.setRemoteCache(MANIFEST_CACHE_KEY, json);
      return ok({ manifest: json, fromCache: false });
    } catch {
      const cached = await loadCachedCatalogManifest();
      if (cached) return ok({ manifest: cached.manifest, fromCache: true });
      return fail('Nie udało się pobrać listy katalogów. Sprawdź połączenie z internetem.');
    }
  }
  const cached = await loadCachedCatalogManifest();
  if (cached) return ok({ manifest: cached.manifest, fromCache: true });
  return fetchCatalogManifest(true);
}

/** Compute lowercase SHA-256 hex digest using Web Crypto API. */
async function sha256Hex(buffer: ArrayBuffer): Promise<string> {
  if (typeof crypto === 'undefined' || !crypto.subtle) {
    throw new Error('Ta przeglądarka nie obsługuje weryfikacji SHA-256 (Web Crypto API).');
  }
  const hash = await crypto.subtle.digest('SHA-256', buffer);
  const bytes = new Uint8Array(hash);
  let out = '';
  for (let i = 0; i < bytes.length; i++) {
    out += bytes[i].toString(16).padStart(2, '0');
  }
  return out;
}

async function downloadPartStream(
  url: string,
  expectedBytes: number,
  onBytes: (downloaded: number, total: number) => void,
): Promise<ArrayBuffer> {
  const res = await fetch(url, { cache: 'no-store' });
  if (!res.ok) throw new Error(`Błąd pobierania pliku (HTTP ${res.status}).`);

  const headerLen = Number(res.headers.get('Content-Length') || 0);
  const totalBytes = headerLen > 0 ? headerLen : expectedBytes;

  if (!res.body || typeof res.body.getReader !== 'function') {
    const ab = await res.arrayBuffer();
    onBytes(ab.byteLength, Math.max(totalBytes, ab.byteLength));
    return ab;
  }

  const reader = res.body.getReader();
  const chunks: Uint8Array[] = [];
  let received = 0;

  try {
    while (true) {
      const { done, value } = await reader.read();
      if (done) break;
      if (value && value.byteLength > 0) {
        chunks.push(value);
        received += value.byteLength;
        onBytes(received, Math.max(totalBytes, received));
      }
    }
  } catch {
    chunks.length = 0;
    throw new Error('Połączenie zostało przerwane podczas pobierania katalogu.');
  }

  const merged = new Uint8Array(received);
  let offset = 0;
  for (let i = 0; i < chunks.length; i++) {
    merged.set(chunks[i], offset);
    offset += chunks[i].byteLength;
  }
  chunks.length = 0;
  return merged.buffer;
}

async function extractAndSavePartViaWorker(
  partId: string,
  eraId: string,
  eraName: string,
  zipBuffer: ArrayBuffer,
  sha256: string,
  onProgress: (ratio: number) => void,
): Promise<void> {
  const worker = new Worker(new URL('./catalogZipWorker.ts', import.meta.url), { type: 'module' });
  const mediaPrefix = moduleMediaPrefix(partId);
  let writeChain = Promise.resolve();
  let parsedCatalog: ParsedModuleCatalog | null = null;
  let extractedImagesCount = 0;

  try {
    await new Promise<void>((resolve, reject) => {
      let settled = false;
      const failOnce = (err: unknown) => {
        if (settled) return;
        settled = true;
        reject(err instanceof Error ? err : new Error(String(err)));
      };

      worker.onmessage = (ev: MessageEvent<WorkerMessage>) => {
        const msg = ev.data;
        if (!msg) return;
        if (msg.type === 'images') {
          const recs: MediaRecord[] = msg.items.map((item) => ({
            path: mediaPrefix + item.relPath,
            moduleId: partId,
            blob: new Blob([item.buffer], { type: item.mime }),
          }));
          const progressRatio = msg.total > 0 ? msg.done / msg.total : 1;
          writeChain = writeChain
            .then(async () => {
              await putMediaBatch(recs);
              onProgress(progressRatio * 0.85);
            })
            .catch(failOnce);
        } else if (msg.type === 'parsed') {
          extractedImagesCount = msg.extractedImagesCount;
          try {
            parsedCatalog = buildParsedCatalogFromRaw({
              moduleId: partId,
              builtAt: msg.builtAt,
              schemaVersion: msg.schemaVersion,
              rawSets: msg.rawSets,
              rawCards: msg.rawCards,
              rawSealed: msg.rawSealed,
              mediaRelPaths: msg.mediaRelPaths,
              rootPrefix: msg.rootPrefix,
              eraLabelOverride: eraName,
            });
          } catch (e) {
            failOnce(e);
            return;
          }
          writeChain
            .then(async () => {
              if (!parsedCatalog) return;
              onProgress(0.92);
              await withIdbRetry(() =>
                commitParsedModuleToDb(parsedCatalog!, { eraId, extractedImagesCount, sha256 }),
              );
              onProgress(1);
              if (!settled) {
                settled = true;
                resolve();
              }
            })
            .catch(failOnce);
        } else if (msg.type === 'error') {
          failOnce(msg.error);
        }
      };

      worker.onerror = (err) => {
        failOnce(err.message || 'Błąd Web Workera podczas rozpakowywania.');
      };

      const req: WorkerRequest = { type: 'extract', partId, buffer: zipBuffer };
      worker.postMessage(req, [zipBuffer]);
    });
  } finally {
    parsedCatalog = null;
    worker.terminate();
  }
}

export interface EraInstallCallbacks {
  onAfterChange?: () => Promise<void>;
}

/** True when an installed part's stored hash differs from (or is missing vs.) the manifest hash. */
export function isPartOutdated(part: RemoteCatalogPart, installed: InstalledModuleMeta | undefined): boolean {
  if (!installed) return false;
  const local = (installed.sha256 ?? '').trim().toLowerCase();
  const remote = part.sha256.trim().toLowerCase();
  if (!remote) return false;
  return local !== remote;
}

/**
 * Download, verify SHA-256, unpack in Web Worker, and install all missing or outdated parts of `era`.
 * Only one era may install at a time. Each finished part persists independently.
 */
export async function installCatalogEra(
  era: RemoteCatalogEra,
  callbacks: EraInstallCallbacks = {},
): Promise<Result<{ installedParts: number }>> {
  if (catalogDownloadStore.get().activeEraId != null) {
    return fail('Trwa już pobieranie innego katalogu. Poczekaj na zakończenie.');
  }

  catalogDownloadStore.set({
    activeEraId: era.id,
    stepLabel: 'Sprawdzanie pamięci urządzenia…',
    progress: 0,
    errorEraId: null,
    errorMessage: null,
  });

  let completedParts = 0;
  try {
    // Request persistent storage before first install
    await ensureStoragePersistence();

    const installed = await withIdbRetry(() => dao.queryInstalledModules());
    const installedById = new Map(installed.map((m) => [m.moduleId.toLowerCase(), m]));
    const missingParts = era.parts.filter((p) => {
      const inst = installedById.get(p.id.toLowerCase());
      return !inst || isPartOutdated(p, inst);
    });

    if (missingParts.length === 0) {
      catalogDownloadStore.set({ activeEraId: null, stepLabel: '', progress: 0, errorEraId: null, errorMessage: null });
      return ok({ installedParts: 0 });
    }

    const totalMissingBytes = missingParts.reduce((acc, p) => acc + Math.max(0, p.sizeBytes), 0);
    const quota = await checkStorageQuota(totalMissingBytes);
    if (!quota.ok) {
      const msg =
        quota.freeBytes != null
          ? `Za mało wolnego miejsca (dostępne: ${formatBytesMb(quota.freeBytes)}, wymagane ok. ${formatBytesMb(quota.neededBytes)}).`
          : `Za mało wolnego miejsca do pobrania katalogu (wymagane ok. ${formatBytesMb(quota.neededBytes)}).`;
      catalogDownloadStore.set({ activeEraId: null, stepLabel: '', progress: 0, errorEraId: era.id, errorMessage: msg });
      return fail(msg);
    }

    let downloadedBefore = 0;
    const totalParts = missingParts.length;

    for (let idx = 0; idx < totalParts; idx++) {
      const part = missingParts[idx];
      const partTag = totalParts > 1 ? ` (${idx + 1}/${totalParts})` : '';
      let buffer: ArrayBuffer | null = null;

      try {
        // 1) Stream download
        buffer = await downloadPartStream(part.url, part.sizeBytes, (received, partTotal) => {
          const overall = totalMissingBytes > 0
            ? Math.min(1, (downloadedBefore + received) / totalMissingBytes)
            : (idx + (partTotal > 0 ? received / partTotal : 0)) / totalParts;
          catalogDownloadStore.set({
            activeEraId: era.id,
            stepLabel: `Pobieranie${partTag}…`,
            progress: overall * 0.65,
            errorEraId: null,
            errorMessage: null,
          });
        });
        downloadedBefore += part.sizeBytes || buffer.byteLength;

        // 2) Verify SHA-256
        catalogDownloadStore.set({
          activeEraId: era.id,
          stepLabel: `Weryfikacja SHA-256${partTag}…`,
          progress: 0.65 + (idx / totalParts) * 0.1,
          errorEraId: null,
          errorMessage: null,
        });
        const expectedHash = part.sha256.trim().toLowerCase();
        if (expectedHash) {
          const actualHash = await sha256Hex(buffer);
          if (actualHash !== expectedHash) {
            buffer = null; // Free corrupted buffer immediately
            throw new Error(`Nieprawidłowa suma kontrolna SHA-256 dla części ${part.file}. Spróbuj ponownie.`);
          }
        }

        // 3) Extract & save in Web Worker (transfers ownership of buffer)
        const toTransfer = buffer;
        buffer = null;
        await extractAndSavePartViaWorker(part.id, era.id, era.name, toTransfer, expectedHash, (ratio) => {
          const partBase = 0.72 + (idx / totalParts) * 0.28;
          const partSpan = (1 / totalParts) * 0.28;
          catalogDownloadStore.set({
            activeEraId: era.id,
            stepLabel: `Rozpakowywanie i import${partTag}…`,
            progress: partBase + ratio * partSpan,
            errorEraId: null,
            errorMessage: null,
          });
        });

        completedParts++;
        applyInstalledModulesToPrefs(await withIdbRetry(() => dao.queryInstalledModules()), Date.now());
      } catch (e) {
        buffer = null;
        throw e;
      }
    }

    if (callbacks.onAfterChange) await callbacks.onAfterChange();

    catalogDownloadStore.set({ activeEraId: null, stepLabel: '', progress: 0, errorEraId: null, errorMessage: null });
    return ok({ installedParts: completedParts });
  } catch (e) {
    if (completedParts > 0 && callbacks.onAfterChange) {
      await callbacks.onAfterChange().catch(() => undefined);
    }
    const msg = formatInstallError(e);
    catalogDownloadStore.set({
      activeEraId: null,
      stepLabel: '',
      progress: 0,
      errorEraId: era.id,
      errorMessage: msg,
    });
    return fail(msg);
  }
}

/** Delete all installed parts of an era while keeping owned cards/products in the user's collection. */
export async function deleteInstalledModuleGroup(
  moduleIds: string[],
  opts: { deferMedia?: boolean } = {},
): Promise<void> {
  const targetSet = new Set(moduleIds.map((id) => id.toLowerCase()));
  const all = await dao.queryInstalledModules();
  for (const mod of all) {
    if (targetSet.has(mod.moduleId.toLowerCase())) {
      await deleteModuleData(mod.moduleId, mod.setIds, opts);
    }
  }
  applyInstalledModulesToPrefs(await dao.queryInstalledModules());
}

export interface GroupedInstalledEra {
  key: string;
  eraLabel: string;
  moduleIds: string[];
  setsCount: number;
  cardsCount: number;
  sealedCount: number;
  partsCount: number;
}

/** Group installed parts of the same era (e.g. SV_P1 + SV_P2) into one row for Settings. */
export function groupInstalledModulesByEra(modules: InstalledModuleMeta[]): GroupedInstalledEra[] {
  const map = new Map<string, GroupedInstalledEra>();
  for (const m of modules) {
    const key = (m.eraId?.trim() || baseEraIdFromModuleId(m.moduleId) || m.eraLabel.trim()).toUpperCase();
    const existing = map.get(key);
    if (existing) {
      existing.moduleIds.push(m.moduleId);
      existing.setsCount += m.setsCount;
      existing.cardsCount += m.cardsCount;
      existing.sealedCount += m.sealedCount;
      existing.partsCount += 1;
    } else {
      map.set(key, {
        key,
        eraLabel: m.eraLabel || m.moduleId,
        moduleIds: [m.moduleId],
        setsCount: m.setsCount,
        cardsCount: m.cardsCount,
        sealedCount: m.sealedCount,
        partsCount: 1,
      });
    }
  }
  return [...map.values()].sort((a, b) => a.eraLabel.localeCompare(b.eraLabel));
}
