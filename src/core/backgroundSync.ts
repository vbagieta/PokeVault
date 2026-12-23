/**
 * Android PWA background price sync helpers (Periodic Background Sync API + Cache metadata bridge).
 * Gracefully degrades to a no-op on iOS Safari where Periodic Background Sync is unsupported.
 */
import { prefsStore, updatePriceSyncMeta } from './prefs';

export const SYNC_META_CACHE = 'pokevault-sync-meta';
export const SYNC_META_URL = '/PokeVault/__pokevault_sync_meta__';
export const PERIODIC_SYNC_TAG = 'pokevault-price-sync';
export const ONE_SHOT_SYNC_TAG = 'pokevault-price-sync-once';
export const PERIODIC_SYNC_MIN_INTERVAL_MS = 12 * 60 * 60 * 1000;

export interface SyncMetaRecord {
  databaseImported: boolean;
  eurPlnRate: number;
  priceMetricMode: string;
  lastPriceSyncAtMillis: number;
  lastPriceGuideTag: string;
}

export type BackgroundSyncStatus = 'active' | 'unsupported' | 'denied';

interface PeriodicSyncManagerLike {
  register(tag: string, options?: { minInterval: number }): Promise<void>;
  getTags(): Promise<string[]>;
}

interface SyncManagerLike {
  register(tag: string): Promise<void>;
}

interface ExtendedServiceWorkerRegistration extends ServiceWorkerRegistration {
  periodicSync?: PeriodicSyncManagerLike;
  sync?: SyncManagerLike;
}

export async function writeSyncMetaToCache(): Promise<void> {
  if (typeof caches === 'undefined') return;
  try {
    const p = prefsStore.get();
    const record: SyncMetaRecord = {
      databaseImported: p.databaseImported,
      eurPlnRate: p.eurPlnRate,
      priceMetricMode: p.priceMetricMode,
      lastPriceSyncAtMillis: p.lastPriceSyncAtMillis,
      lastPriceGuideTag: p.lastPriceGuideTag,
    };
    const cache = await caches.open(SYNC_META_CACHE);
    await cache.put(
      SYNC_META_URL,
      new Response(JSON.stringify(record), {
        headers: { 'Content-Type': 'application/json' },
      }),
    );
  } catch {
    /* ignore storage/cache quota errors */
  }
}

export async function readSyncMetaFromCache(): Promise<SyncMetaRecord | null> {
  if (typeof caches === 'undefined') return null;
  try {
    const cache = await caches.open(SYNC_META_CACHE);
    const res = await cache.match(SYNC_META_URL);
    if (!res) return null;
    const data = (await res.json()) as Partial<SyncMetaRecord>;
    if (typeof data.lastPriceSyncAtMillis !== 'number') return null;
    return {
      databaseImported: Boolean(data.databaseImported),
      eurPlnRate: typeof data.eurPlnRate === 'number' ? data.eurPlnRate : 4.3,
      priceMetricMode: typeof data.priceMetricMode === 'string' && data.priceMetricMode === 'LOW' ? 'LOW' : 'AVG',
      lastPriceSyncAtMillis: data.lastPriceSyncAtMillis,
      lastPriceGuideTag: typeof data.lastPriceGuideTag === 'string' ? data.lastPriceGuideTag : '',
    };
  } catch {
    return null;
  }
}

/** Pull newer sync metadata produced by the Service Worker back into prefsStore. */
export async function pullSyncMetaFromCacheIntoPrefs(): Promise<boolean> {
  const remote = await readSyncMetaFromCache();
  if (!remote) return false;
  const local = prefsStore.get();
  if (remote.lastPriceSyncAtMillis > local.lastPriceSyncAtMillis) {
    const d = new Date(remote.lastPriceSyncAtMillis);
    const p2 = (n: number) => String(n).padStart(2, '0');
    const dateKey = `${d.getFullYear()}-${p2(d.getMonth() + 1)}-${p2(d.getDate())}`;
    updatePriceSyncMeta({
      eurPlnRate: remote.eurPlnRate >= 2.5 && remote.eurPlnRate <= 8.0 ? remote.eurPlnRate : local.eurPlnRate,
      syncedAtMillis: remote.lastPriceSyncAtMillis,
      snapshotDateKey: dateKey,
      priceGuideTag: remote.lastPriceGuideTag || local.lastPriceGuideTag,
    });
    return true;
  }
  return false;
}

/**
 * Register Android Periodic Background Sync when available (Chrome/Edge installed PWA).
 * Returns status so Settings can accurately inform the user without errors on iOS Safari.
 */
export async function registerBackgroundPriceSync(): Promise<BackgroundSyncStatus> {
  await writeSyncMetaToCache();
  if (typeof navigator === 'undefined' || !('serviceWorker' in navigator)) {
    return 'unsupported';
  }
  try {
    const reg = (await navigator.serviceWorker.ready) as ExtendedServiceWorkerRegistration;
    if (!reg.periodicSync) {
      return 'unsupported';
    }
    if (navigator.permissions?.query) {
      try {
        const status = await navigator.permissions.query({
          name: 'periodic-background-sync' as PermissionName,
        });
        if (status.state === 'denied') return 'denied';
      } catch {
        /* permission descriptor not supported on this engine */
      }
    }
    await reg.periodicSync.register(PERIODIC_SYNC_TAG, {
      minInterval: PERIODIC_SYNC_MIN_INTERVAL_MS,
    });
    return 'active';
  } catch {
    return 'denied';
  }
}

export async function getBackgroundSyncStatus(): Promise<BackgroundSyncStatus> {
  if (typeof navigator === 'undefined' || !('serviceWorker' in navigator)) {
    return 'unsupported';
  }
  try {
    const reg = (await navigator.serviceWorker.ready) as ExtendedServiceWorkerRegistration;
    if (!reg.periodicSync) return 'unsupported';
    const tags = await reg.periodicSync.getTags();
    if (tags.includes(PERIODIC_SYNC_TAG)) return 'active';
    if (navigator.permissions?.query) {
      try {
        const status = await navigator.permissions.query({
          name: 'periodic-background-sync' as PermissionName,
        });
        if (status.state === 'denied') return 'denied';
      } catch {
        /* ignore */
      }
    }
    return 'unsupported';
  } catch {
    return 'unsupported';
  }
}

export async function scheduleOneShotBackgroundSync(): Promise<void> {
  if (typeof navigator === 'undefined' || !('serviceWorker' in navigator)) return;
  try {
    const reg = (await navigator.serviceWorker.ready) as ExtendedServiceWorkerRegistration;
    if (reg.sync) {
      await reg.sync.register(ONE_SHOT_SYNC_TAG);
    }
  } catch {
    /* ignore */
  }
}
