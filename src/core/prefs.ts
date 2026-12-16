/**
 * Preferences (port of VaultPreferences.kt) backed by localStorage.
 * Use `prefsStore` + `useVaultPrefs()` in UI, `setXxx` functions to mutate.
 */
import { createStore, useStore } from './store';
import { CARD_LANGUAGES, CARD_LANGUAGE_INFO, DEFAULT_EUR_PLN_RATE, type CardLanguage } from './models';
import type { InstalledModuleMeta } from './types';

export interface VaultPrefs {
  enabledLanguages: CardLanguage[];
  databaseImported: boolean;
  databaseImportedAtMillis: number;
  databaseSetsCount: number;
  databaseCardsCount: number;
  databaseSealedCount: number;
  eurPlnRate: number;
  lastPriceSyncAtMillis: number;
  lastPriceGuideTag: string;
  dailyPriceSnapshotsEnabled: boolean;
  lastSnapshotDateKey: string;
  hiddenSetIds: string[];
  customRarityOrder: string[];
  /** CardSortMode name chosen by the UI (free string, default "DEFAULT") */
  defaultCollectionSort: string;
  /** CardmarketPriceType name: "TREND" | "AVG" | "LOW" */
  priceMetricMode: string;
}

export const DEFAULT_PREFS: VaultPrefs = {
  enabledLanguages: [...CARD_LANGUAGES],
  databaseImported: false,
  databaseImportedAtMillis: 0,
  databaseSetsCount: 0,
  databaseCardsCount: 0,
  databaseSealedCount: 0,
  eurPlnRate: DEFAULT_EUR_PLN_RATE,
  lastPriceSyncAtMillis: 0,
  lastPriceGuideTag: '',
  dailyPriceSnapshotsEnabled: true,
  lastSnapshotDateKey: '',
  hiddenSetIds: [],
  customRarityOrder: [],
  defaultCollectionSort: 'DEFAULT',
  priceMetricMode: 'TREND',
};

const STORAGE_KEY = 'pokevault_prefs';

// localStorage with in-memory fallback (tests / private mode)
const memoryStorage = new Map<string, string>();
const storage = {
  getItem(k: string): string | null {
    try {
      if (typeof localStorage !== 'undefined') return localStorage.getItem(k);
    } catch {
      /* fall through */
    }
    return memoryStorage.get(k) ?? null;
  },
  setItem(k: string, v: string): void {
    try {
      if (typeof localStorage !== 'undefined') {
        localStorage.setItem(k, v);
        return;
      }
    } catch {
      /* fall through */
    }
    memoryStorage.set(k, v);
  },
  removeItem(k: string): void {
    try {
      if (typeof localStorage !== 'undefined') localStorage.removeItem(k);
    } catch {
      /* ignore */
    }
    memoryStorage.delete(k);
  },
};

function sanitize(raw: Partial<VaultPrefs> | null | undefined): VaultPrefs {
  const r = raw ?? {};
  const langs = Array.isArray(r.enabledLanguages)
    ? CARD_LANGUAGES.filter((l) => r.enabledLanguages!.includes(l))
    : [];
  const str = (v: unknown, d: string) => (typeof v === 'string' ? v : d);
  const num = (v: unknown, d: number) => (typeof v === 'number' && Number.isFinite(v) ? v : d);
  const bool = (v: unknown, d: boolean) => (typeof v === 'boolean' ? v : d);
  const strArr = (v: unknown) => (Array.isArray(v) ? v.filter((x): x is string => typeof x === 'string') : []);
  return {
    enabledLanguages: langs.length > 0 ? langs : [...CARD_LANGUAGES],
    databaseImported: bool(r.databaseImported, false),
    databaseImportedAtMillis: num(r.databaseImportedAtMillis, 0),
    databaseSetsCount: num(r.databaseSetsCount, 0),
    databaseCardsCount: num(r.databaseCardsCount, 0),
    databaseSealedCount: num(r.databaseSealedCount, 0),
    eurPlnRate: num(r.eurPlnRate, DEFAULT_EUR_PLN_RATE),
    lastPriceSyncAtMillis: num(r.lastPriceSyncAtMillis, 0),
    lastPriceGuideTag: str(r.lastPriceGuideTag, ''),
    dailyPriceSnapshotsEnabled: bool(r.dailyPriceSnapshotsEnabled, true),
    lastSnapshotDateKey: str(r.lastSnapshotDateKey, ''),
    hiddenSetIds: strArr(r.hiddenSetIds),
    customRarityOrder: strArr(r.customRarityOrder),
    defaultCollectionSort: str(r.defaultCollectionSort, 'DEFAULT') || 'DEFAULT',
    priceMetricMode: str(r.priceMetricMode, 'TREND') || 'TREND',
  };
}

function load(): VaultPrefs {
  try {
    const raw = storage.getItem(STORAGE_KEY);
    return sanitize(raw ? (JSON.parse(raw) as Partial<VaultPrefs>) : null);
  } catch {
    return sanitize(null);
  }
}

export const prefsStore = createStore<VaultPrefs>(load());

function update(patch: (p: VaultPrefs) => Partial<VaultPrefs>): void {
  prefsStore.set((prev) => {
    const next = { ...prev, ...patch(prev) };
    storage.setItem(STORAGE_KEY, JSON.stringify(next));
    return next;
  });
}

/** Test helper: reset prefs to defaults (also clears persisted copy). */
export function resetPrefsForTests(): void {
  storage.removeItem(STORAGE_KEY);
  prefsStore.set({ ...DEFAULT_PREFS });
}

export const getPrefs = (): VaultPrefs => prefsStore.get();

/** Hook: current preferences (re-renders on change). Optional selector for fine-grained updates. */
export function useVaultPrefs(): VaultPrefs;
export function useVaultPrefs<S>(selector: (p: VaultPrefs) => S): S;
export function useVaultPrefs<S>(selector?: (p: VaultPrefs) => S): VaultPrefs | S {
  return selector ? useStore(prefsStore, selector) : useStore(prefsStore);
}

// Derived helpers (VaultPrefsSnapshot members)
export function orderedEnabledLanguages(p: VaultPrefs = prefsStore.get()): CardLanguage[] {
  const l = CARD_LANGUAGES.filter((x) => p.enabledLanguages.includes(x));
  return l.length > 0 ? l : ['ENGLISH'];
}
export const singleEnabledLanguage = (p: VaultPrefs = prefsStore.get()): CardLanguage | null => {
  const l = orderedEnabledLanguages(p);
  return l.length === 1 ? l[0] : null;
};
export const enabledApiLanguages = (p: VaultPrefs = prefsStore.get()): string[] =>
  orderedEnabledLanguages(p).flatMap((l) => CARD_LANGUAGE_INFO[l].apiLanguages);

// Mutations
export function setEnabledLanguages(languages: Iterable<CardLanguage>): void {
  const set = new Set(languages);
  const sanitized = CARD_LANGUAGES.filter((l) => set.has(l));
  update(() => ({ enabledLanguages: sanitized.length > 0 ? sanitized : ['ENGLISH'] }));
}

export function updatePriceSyncMeta(opts: {
  eurPlnRate: number;
  syncedAtMillis: number;
  snapshotDateKey?: string | null;
  priceGuideTag?: string | null;
}): void {
  update(() => {
    const patch: Partial<VaultPrefs> = {};
    if (opts.eurPlnRate >= 2.5 && opts.eurPlnRate <= 8.0) patch.eurPlnRate = opts.eurPlnRate;
    if (opts.syncedAtMillis > 0) patch.lastPriceSyncAtMillis = opts.syncedAtMillis;
    if (opts.snapshotDateKey && opts.snapshotDateKey.trim()) patch.lastSnapshotDateKey = opts.snapshotDateKey;
    if (opts.priceGuideTag && opts.priceGuideTag.trim()) patch.lastPriceGuideTag = opts.priceGuideTag;
    return patch;
  });
}

export const setDailyPriceSnapshotsEnabled = (enabled: boolean): void =>
  update(() => ({ dailyPriceSnapshotsEnabled: enabled }));

export function setHiddenSetIds(setIds: Iterable<string>): void {
  update(() => ({
    hiddenSetIds: [...new Set([...setIds].map((s) => s.trim()).filter((s) => s.length > 0))].sort(),
  }));
}

export function setCustomRarityOrder(order: string[]): void {
  const seen = new Set<string>();
  const cleaned: string[] = [];
  for (const o of order.map((x) => x.trim()).filter((x) => x.length > 0)) {
    const k = o.toLowerCase();
    if (!seen.has(k)) {
      seen.add(k);
      cleaned.push(o);
    }
  }
  update(() => ({ customRarityOrder: cleaned }));
}

export const setDefaultCollectionSort = (sortName: string): void =>
  update(() => ({ defaultCollectionSort: sortName.trim() || 'DEFAULT' }));

export const setPriceMetricMode = (modeName: string): void =>
  update(() => ({ priceMetricMode: modeName.trim() || 'TREND' }));

/** Recompute database counters from the full installed-module list (used by importer / delete). */
export function applyInstalledModulesToPrefs(modules: InstalledModuleMeta[], lastImportedAtMillis?: number): void {
  update((p) => ({
    databaseImported: modules.length > 0,
    databaseImportedAtMillis:
      modules.length === 0 ? 0 : lastImportedAtMillis != null ? lastImportedAtMillis : p.databaseImportedAtMillis,
    databaseSetsCount: modules.reduce((s, m) => s + m.setsCount, 0),
    databaseCardsCount: modules.reduce((s, m) => s + m.cardsCount, 0),
    databaseSealedCount: modules.reduce((s, m) => s + m.sealedCount, 0),
  }));
}

export function clearDatabaseImportedPrefs(): void {
  update(() => ({
    databaseImported: false,
    databaseImportedAtMillis: 0,
    databaseSetsCount: 0,
    databaseCardsCount: 0,
    databaseSealedCount: 0,
  }));
}
