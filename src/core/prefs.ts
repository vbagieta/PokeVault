/**
 * Preferences (port of VaultPreferences.kt v1.6.2) backed by localStorage.
 */
import { createStore, useStore } from './store';
import { CARD_LANGUAGES, CARD_LANGUAGE_INFO, DEFAULT_EUR_PLN_RATE, type CardLanguage } from './models';
import type { InstalledModuleMeta } from './types';

export interface CustomSetEntry {
  name: string;
  language: 'en' | 'ja' | 'zh';
}

export const customSetBadge = (entry: CustomSetEntry): string => {
  const l = entry.language.toLowerCase();
  if (l === 'ja' || l === 'jp') return 'JP';
  if (l === 'zh' || l === 'cn') return 'ZH';
  return 'EN';
};

export const normalizeCustomLang = (raw: string): 'en' | 'ja' | 'zh' => {
  const l = raw.trim().toLowerCase();
  if (l === 'ja' || l === 'jp' || l === 'japanese') return 'ja';
  if (l === 'zh' || l === 'cn' || l === 'chinese') return 'zh';
  return 'en';
};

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
  defaultCollectionSort: string;
  defaultCollectionSealedSort: string;
  defaultSetCardsSort: string;
  defaultSetSealedSort: string;
  hideUnmappedSealed: boolean;
  customSets: CustomSetEntry[];
  /** CardmarketPriceType name: "AVG" | "LOW" */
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
  defaultCollectionSealedSort: 'DEFAULT',
  defaultSetCardsSort: 'NUMBER',
  defaultSetSealedSort: 'DEFAULT',
  hideUnmappedSealed: true,
  customSets: [],
  priceMetricMode: 'AVG',
};

const STORAGE_KEY = 'pokevault_prefs';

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

function sanitizeCustomSets(raw: unknown): CustomSetEntry[] {
  if (!Array.isArray(raw)) return [];
  const seen = new Set<string>();
  const out: CustomSetEntry[] = [];
  for (const item of raw) {
    if (!item || typeof item !== 'object') continue;
    const rec = item as Record<string, unknown>;
    const name = typeof rec.name === 'string' ? rec.name.trim() : '';
    if (!name) continue;
    const key = name.toLowerCase();
    if (seen.has(key)) continue;
    seen.add(key);
    out.push({
      name,
      language: normalizeCustomLang(typeof rec.language === 'string' ? rec.language : 'en'),
    });
  }
  return out;
}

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
    defaultCollectionSealedSort: str(r.defaultCollectionSealedSort, 'DEFAULT') || 'DEFAULT',
    defaultSetCardsSort: str(r.defaultSetCardsSort, 'NUMBER') || 'NUMBER',
    defaultSetSealedSort: str(r.defaultSetSealedSort, 'DEFAULT') || 'DEFAULT',
    hideUnmappedSealed: bool(r.hideUnmappedSealed, true),
    customSets: sanitizeCustomSets(r.customSets),
    priceMetricMode: str(r.priceMetricMode, 'AVG').toUpperCase() === 'LOW' ? 'LOW' : 'AVG',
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

export function resetPrefsForTests(): void {
  storage.removeItem(STORAGE_KEY);
  prefsStore.set({ ...DEFAULT_PREFS });
}

export const getPrefs = (): VaultPrefs => prefsStore.get();

export function useVaultPrefs(): VaultPrefs;
export function useVaultPrefs<S>(selector: (p: VaultPrefs) => S): S;
export function useVaultPrefs<S>(selector?: (p: VaultPrefs) => S): VaultPrefs | S {
  return selector ? useStore(prefsStore, selector) : useStore(prefsStore);
}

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

export const setDefaultCollectionSealedSort = (sortName: string): void =>
  update(() => ({ defaultCollectionSealedSort: sortName.trim() || 'DEFAULT' }));

export const setDefaultSetCardsSort = (sortName: string): void =>
  update(() => ({ defaultSetCardsSort: sortName.trim() || 'NUMBER' }));

export const setDefaultSetSealedSort = (sortName: string): void =>
  update(() => ({ defaultSetSealedSort: sortName.trim() || 'DEFAULT' }));

export const setHideUnmappedSealed = (hide: boolean): void =>
  update(() => ({ hideUnmappedSealed: hide }));

export const setPriceMetricMode = (modeName: string): void => {
  const clean = modeName.trim().toUpperCase();
  update(() => ({ priceMetricMode: clean === 'LOW' ? 'LOW' : 'AVG' }));
};

export function addCustomSetPref(name: string, language: string): void {
  const cleanName = name.trim();
  if (!cleanName) return;
  const lang = normalizeCustomLang(language);
  update((p) => {
    if (p.customSets.some((e) => e.name.toLowerCase() === cleanName.toLowerCase())) return {};
    return { customSets: [...p.customSets, { name: cleanName, language: lang }] };
  });
}

export function removeCustomSetPref(name: string): void {
  const clean = name.trim().toLowerCase();
  update((p) => ({
    customSets: p.customSets.filter((e) => e.name.toLowerCase() !== clean),
  }));
}

export function updateCustomSetPref(oldName: string, newName: string, newLanguage: string): void {
  const cleanOld = oldName.trim().toLowerCase();
  const cleanNew = newName.trim();
  if (!cleanNew) return;
  const lang = normalizeCustomLang(newLanguage);
  update((p) => ({
    customSets: p.customSets.map((e) =>
      e.name.toLowerCase() === cleanOld ? { name: cleanNew, language: lang } : e,
    ),
  }));
}

export function restorePrefsFromBackup(opts: {
  enabledLanguages?: CardLanguage[] | null;
  eurPlnRate?: number | null;
  dailyPriceSnapshotsEnabled?: boolean | null;
  hiddenSetIds?: string[] | null;
  customRarityOrder?: string[] | null;
  defaultCollectionSort?: string | null;
  defaultCollectionSealedSort?: string | null;
  defaultSetCardsSort?: string | null;
  defaultSetSealedSort?: string | null;
  hideUnmappedSealed?: boolean | null;
  priceMetricMode?: string | null;
  customSets: CustomSetEntry[];
  replaceExisting: boolean;
}): void {
  update((p) => {
    const patch: Partial<VaultPrefs> = {};
    if (opts.enabledLanguages && opts.enabledLanguages.length > 0) {
      patch.enabledLanguages = CARD_LANGUAGES.filter((l) => opts.enabledLanguages!.includes(l));
    }
    if (opts.eurPlnRate != null && opts.eurPlnRate >= 2.5 && opts.eurPlnRate <= 8.0) {
      patch.eurPlnRate = opts.eurPlnRate;
    }
    if (opts.dailyPriceSnapshotsEnabled != null) {
      patch.dailyPriceSnapshotsEnabled = opts.dailyPriceSnapshotsEnabled;
    }
    if (opts.hiddenSetIds != null) {
      patch.hiddenSetIds = opts.hiddenSetIds;
    }
    if (opts.customRarityOrder != null) {
      patch.customRarityOrder = opts.customRarityOrder;
    }
    if (opts.defaultCollectionSort && opts.defaultCollectionSort.trim()) {
      patch.defaultCollectionSort = opts.defaultCollectionSort.trim();
    }
    if (opts.defaultCollectionSealedSort && opts.defaultCollectionSealedSort.trim()) {
      patch.defaultCollectionSealedSort = opts.defaultCollectionSealedSort.trim();
    }
    if (opts.defaultSetCardsSort && opts.defaultSetCardsSort.trim()) {
      patch.defaultSetCardsSort = opts.defaultSetCardsSort.trim();
    }
    if (opts.defaultSetSealedSort && opts.defaultSetSealedSort.trim()) {
      patch.defaultSetSealedSort = opts.defaultSetSealedSort.trim();
    }
    if (opts.hideUnmappedSealed != null) {
      patch.hideUnmappedSealed = opts.hideUnmappedSealed;
    }
    if (opts.priceMetricMode && opts.priceMetricMode.trim()) {
      patch.priceMetricMode = opts.priceMetricMode.trim().toUpperCase() === 'LOW' ? 'LOW' : 'AVG';
    }
    if (opts.customSets.length > 0 || opts.replaceExisting) {
      const merged = opts.replaceExisting
        ? sanitizeCustomSets(opts.customSets)
        : sanitizeCustomSets([...p.customSets, ...opts.customSets]);
      patch.customSets = merged;
    }
    return patch;
  });
}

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
