import {
  CARD_LANGUAGES,
  CARD_LANGUAGE_META,
  CardLanguage,
  CustomSetEntry,
  InstalledModuleMeta,
  parsePriceType,
} from '../domain/models';
import { getDb } from './db';

const PREFS_KEY = 'vault_prefs_v1';

export interface VaultPrefsSnapshot {
  enabledLanguages: CardLanguage[];
  databaseImported: boolean;
  databaseImportedAtMillis: number;
  databaseSetsCount: number;
  databaseCardsCount: number;
  databaseSealedCount: number;
  eurPlnRate: number;
  lastPriceSyncAtMillis: number;
  lastPriceGuideTag: string;
  eurPlnDate: string;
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
  priceMetricMode: 'AVG' | 'LOW';
  installedModules: InstalledModuleMeta[];
}

export function defaultVaultPrefs(): VaultPrefsSnapshot {
  return {
    enabledLanguages: [...CARD_LANGUAGES],
    databaseImported: false,
    databaseImportedAtMillis: 0,
    databaseSetsCount: 0,
    databaseCardsCount: 0,
    databaseSealedCount: 0,
    eurPlnRate: 4.3,
    lastPriceSyncAtMillis: 0,
    lastPriceGuideTag: '',
    eurPlnDate: '',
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
    installedModules: [],
  };
}

export function getOrderedEnabledLanguages(prefs: VaultPrefsSnapshot): CardLanguage[] {
  const ordered = CARD_LANGUAGES.filter((l) => prefs.enabledLanguages.includes(l));
  return ordered.length > 0 ? ordered : ['ENGLISH'];
}

export function getEnabledApiLanguages(prefs: VaultPrefsSnapshot): string[] {
  return getOrderedEnabledLanguages(prefs).flatMap((l) => CARD_LANGUAGE_META[l].apiLanguages);
}

function sanitizeLang(raw: string): 'en' | 'ja' | 'zh' {
  const l = raw.trim().toLowerCase();
  if (l === 'jp' || l === 'ja' || l === 'japanese') return 'ja';
  if (l === 'zh' || l === 'cn' || l === 'chinese') return 'zh';
  return 'en';
}

export class VaultPreferences {
  private cached: VaultPrefsSnapshot | null = null;
  private listeners = new Set<() => void>();

  subscribe(fn: () => void): () => void {
    this.listeners.add(fn);
    return () => {
      this.listeners.delete(fn);
    };
  }

  private emit() {
    for (const fn of this.listeners) fn();
  }

  async load(): Promise<VaultPrefsSnapshot> {
    if (this.cached) return this.cached;
    const db = await getDb();
    const raw = (await db.get('kv', PREFS_KEY)) as Partial<VaultPrefsSnapshot> | undefined;
    const base = defaultVaultPrefs();
    const merged: VaultPrefsSnapshot = {
      ...base,
      ...(raw ?? {}),
      enabledLanguages:
        raw?.enabledLanguages && raw.enabledLanguages.length > 0
          ? CARD_LANGUAGES.filter((l) => raw.enabledLanguages!.includes(l))
          : [...CARD_LANGUAGES],
      priceMetricMode: parsePriceType(raw?.priceMetricMode),
      installedModules: Array.isArray(raw?.installedModules) ? raw!.installedModules : [],
      customSets: Array.isArray(raw?.customSets) ? raw!.customSets : [],
      hiddenSetIds: Array.isArray(raw?.hiddenSetIds) ? raw!.hiddenSetIds : [],
      customRarityOrder: Array.isArray(raw?.customRarityOrder) ? raw!.customRarityOrder : [],
    };
    if (merged.enabledLanguages.length === 0) merged.enabledLanguages = ['ENGLISH'];
    this.cached = merged;
    return merged;
  }

  getCached(): VaultPrefsSnapshot {
    return this.cached ?? defaultVaultPrefs();
  }

  private async update(fn: (prev: VaultPrefsSnapshot) => VaultPrefsSnapshot): Promise<VaultPrefsSnapshot> {
    const prev = await this.load();
    const next = fn(prev);
    this.cached = next;
    const db = await getDb();
    await db.put('kv', next, PREFS_KEY);
    this.emit();
    return next;
  }

  async markDatabaseImported(
    importedAtMillis: number,
    setsCount: number,
    cardsCount: number,
    sealedCount: number
  ) {
    await this.update((p) => ({
      ...p,
      databaseImported: true,
      databaseImportedAtMillis: importedAtMillis,
      databaseSetsCount: setsCount,
      databaseCardsCount: cardsCount,
      databaseSealedCount: sealedCount,
    }));
  }

  async upsertInstalledModule(mod: InstalledModuleMeta) {
    await this.update((p) => {
      const rest = p.installedModules.filter((m) => m.moduleId.toLowerCase() !== mod.moduleId.toLowerCase());
      const updated = [...rest, mod].sort((a, b) => a.moduleId.toLowerCase().localeCompare(b.moduleId.toLowerCase()));
      return {
        ...p,
        installedModules: updated,
        databaseImported: updated.length > 0,
        databaseImportedAtMillis: mod.importedAtMillis,
        databaseSetsCount: updated.reduce((s, m) => s + m.setsCount, 0),
        databaseCardsCount: updated.reduce((s, m) => s + m.cardsCount, 0),
        databaseSealedCount: updated.reduce((s, m) => s + m.sealedCount, 0),
      };
    });
  }

  async removeInstalledModule(moduleId: string) {
    await this.update((p) => {
      const updated = p.installedModules.filter((m) => m.moduleId.toLowerCase() !== moduleId.toLowerCase());
      return {
        ...p,
        installedModules: updated,
        databaseImported: updated.length > 0,
        databaseImportedAtMillis: updated.length === 0 ? 0 : p.databaseImportedAtMillis,
        databaseSetsCount: updated.reduce((s, m) => s + m.setsCount, 0),
        databaseCardsCount: updated.reduce((s, m) => s + m.cardsCount, 0),
        databaseSealedCount: updated.reduce((s, m) => s + m.sealedCount, 0),
      };
    });
  }

  async setEnabledLanguages(languages: CardLanguage[]) {
    const sanitized = CARD_LANGUAGES.filter((l) => languages.includes(l));
    await this.update((p) => ({
      ...p,
      enabledLanguages: sanitized.length > 0 ? sanitized : ['ENGLISH'],
    }));
  }

  async updatePriceSyncMeta(params: {
    eurPlnRate: number;
    syncedAtMillis: number;
    snapshotDateKey?: string | null;
    priceGuideTag?: string | null;
    eurPlnDate?: string | null;
  }) {
    await this.update((p) => ({
      ...p,
      eurPlnRate: params.eurPlnRate >= 2.5 && params.eurPlnRate <= 8.0 ? params.eurPlnRate : p.eurPlnRate,
      lastPriceSyncAtMillis: params.syncedAtMillis > 0 ? params.syncedAtMillis : p.lastPriceSyncAtMillis,
      lastSnapshotDateKey: params.snapshotDateKey?.trim() || p.lastSnapshotDateKey,
      lastPriceGuideTag: params.priceGuideTag?.trim() || p.lastPriceGuideTag,
      eurPlnDate: params.eurPlnDate?.trim() || p.eurPlnDate,
    }));
  }

  async setDailyPriceSnapshotsEnabled(enabled: boolean) {
    await this.update((p) => ({ ...p, dailyPriceSnapshotsEnabled: enabled }));
  }

  async setHiddenSetIds(setIds: string[]) {
    await this.update((p) => ({
      ...p,
      hiddenSetIds: [...new Set(setIds.map((s) => s.trim()).filter(Boolean))].sort(),
    }));
  }

  async setCustomRarityOrder(order: string[]) {
    const seen = new Set<string>();
    const clean: string[] = [];
    for (const item of order) {
      const t = item.trim();
      const k = t.toLowerCase();
      if (t && !seen.has(k)) {
        seen.add(k);
        clean.push(t);
      }
    }
    await this.update((p) => ({ ...p, customRarityOrder: clean }));
  }

  async setDefaultCollectionSort(sortName: string) {
    await this.update((p) => ({ ...p, defaultCollectionSort: sortName.trim() || 'DEFAULT' }));
  }

  async setDefaultCollectionSealedSort(sortName: string) {
    await this.update((p) => ({ ...p, defaultCollectionSealedSort: sortName.trim() || 'DEFAULT' }));
  }

  async setDefaultSetCardsSort(sortName: string) {
    await this.update((p) => ({ ...p, defaultSetCardsSort: sortName.trim() || 'NUMBER' }));
  }

  async setDefaultSetSealedSort(sortName: string) {
    await this.update((p) => ({ ...p, defaultSetSealedSort: sortName.trim() || 'DEFAULT' }));
  }

  async setHideUnmappedSealed(hide: boolean) {
    await this.update((p) => ({ ...p, hideUnmappedSealed: hide }));
  }

  async setPriceMetricMode(modeName: string) {
    await this.update((p) => ({ ...p, priceMetricMode: parsePriceType(modeName) }));
  }

  async addCustomSet(name: string, language = 'en') {
    const clean = name.trim().replace(/\|/g, ' ').replace(/::/g, ' ');
    if (!clean) return;
    const lang = sanitizeLang(language);
    await this.update((p) => {
      if (p.customSets.some((cs) => cs.name.toLowerCase() === clean.toLowerCase())) return p;
      return { ...p, customSets: [...p.customSets, { name: clean, language: lang }] };
    });
  }

  async removeCustomSet(name: string) {
    const clean = name.trim().toLowerCase();
    await this.update((p) => ({
      ...p,
      customSets: p.customSets.filter((cs) => cs.name.toLowerCase() !== clean),
    }));
  }

  async updateCustomSet(oldName: string, newName: string, newLanguage: string) {
    const cleanOld = oldName.trim().toLowerCase();
    const cleanNew = newName.trim().replace(/\|/g, ' ').replace(/::/g, ' ');
    if (!cleanNew) return;
    const lang = sanitizeLang(newLanguage);
    await this.update((p) => ({
      ...p,
      customSets: p.customSets.map((cs) =>
        cs.name.toLowerCase() === cleanOld ? { name: cleanNew, language: lang } : cs
      ),
    }));
  }

  async restoreFromBackup(params: {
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
  }) {
    await this.update((p) => {
      const next = { ...p };
      if (params.enabledLanguages && params.enabledLanguages.length > 0) {
        next.enabledLanguages = CARD_LANGUAGES.filter((l) => params.enabledLanguages!.includes(l));
        if (next.enabledLanguages.length === 0) next.enabledLanguages = ['ENGLISH'];
      }
      if (typeof params.eurPlnRate === 'number' && params.eurPlnRate >= 2.5 && params.eurPlnRate <= 8.0) {
        next.eurPlnRate = params.eurPlnRate;
      }
      if (typeof params.dailyPriceSnapshotsEnabled === 'boolean') {
        next.dailyPriceSnapshotsEnabled = params.dailyPriceSnapshotsEnabled;
      }
      if (params.hiddenSetIds) next.hiddenSetIds = params.hiddenSetIds;
      if (params.customRarityOrder) next.customRarityOrder = params.customRarityOrder;
      if (params.defaultCollectionSort) next.defaultCollectionSort = params.defaultCollectionSort;
      if (params.defaultCollectionSealedSort) next.defaultCollectionSealedSort = params.defaultCollectionSealedSort;
      if (params.defaultSetCardsSort) next.defaultSetCardsSort = params.defaultSetCardsSort;
      if (params.defaultSetSealedSort) next.defaultSetSealedSort = params.defaultSetSealedSort;
      if (typeof params.hideUnmappedSealed === 'boolean') next.hideUnmappedSealed = params.hideUnmappedSealed;
      if (params.priceMetricMode) next.priceMetricMode = parsePriceType(params.priceMetricMode);
      if (params.customSets.length > 0 || params.replaceExisting) {
        if (params.replaceExisting) {
          next.customSets = params.customSets;
        } else {
          const seen = new Set<string>();
          const merged: CustomSetEntry[] = [];
          for (const cs of [...p.customSets, ...params.customSets]) {
            const k = cs.name.toLowerCase();
            if (!seen.has(k)) {
              seen.add(k);
              merged.push({ name: cs.name.trim(), language: sanitizeLang(cs.language) });
            }
          }
          next.customSets = merged;
        }
      }
      return next;
    });
  }
}
