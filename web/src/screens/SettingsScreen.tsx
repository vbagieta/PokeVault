// 1:1 port of Android SettingsScreen (plus ArrowBack button for Web/PC & storage usage estimate)

import React, { useEffect, useMemo, useRef, useState } from 'react';
import {
  CARD_LANGUAGE_META,
  CardLanguage,
  CARDMARKET_PRICE_TYPES,
  getSetLanguage,
  InstalledModuleMeta,
  parsePriceType,
  todayIsoDateKey,
} from '../domain/models';
import { estimateStorageUsage } from '../data/mediaStore';
import { repository, VaultStateSnapshot } from '../data/repository';
import {
  COLLECTION_CARDS_SORT_OPTIONS,
  COLLECTION_SEALED_SORT_OPTIONS,
  SET_CARDS_SORT_OPTIONS,
  SET_SEALED_SORT_OPTIONS,
} from '../types/sortOptions';
import { formatBytesMb, formatTimestamp, PolishPlurals } from '../utils/formatters';
import {
  LiquidDropdownButton,
  LiquidSegmentedControl,
  LiquidToggle,
  SoftPillChip,
  VaultDialog,
} from '../components/Controls';
import {
  AddIcon,
  ArrowBackIcon,
  CloudBackupIcon,
  DeleteOutlinedIcon,
  DownloadIcon,
  ExpandLessIcon,
  ExpandMoreIcon,
  ListIcon,
  RefreshIcon,
  UploadIcon,
} from '../components/VaultIcons';

export interface SettingsScreenProps {
  vault: VaultStateSnapshot;
  onBack: () => void;
  onOpenRemoteEras: () => void;
  onToast: (msg: string) => void;
  pushedBack?: boolean;
}

export const SettingsScreen: React.FC<SettingsScreenProps> = ({
  vault,
  onBack,
  onOpenRemoteEras,
  onToast,
  pushedBack = false,
}) => {
  const [isBusy, setIsBusy] = useState(false);
  const [busyStatus, setBusyStatus] = useState<string | null>(null);
  const [modulesExpanded, setModulesExpanded] = useState(false);
  const [backupExpanded, setBackupExpanded] = useState(false);
  const [showImportChoice, setShowImportChoice] = useState(false);
  const [showClearDialog, setShowClearDialog] = useState(false);
  const [moduleGroupToDelete, setModuleGroupToDelete] = useState<InstalledModuleMeta[] | null>(null);
  const [storageEst, setStorageEst] = useState<{ usage: number; quota: number } | null>(null);

  const pendingReplaceRef = useRef(false);
  const zipInputRef = useRef<HTMLInputElement>(null);
  const backupInputRef = useRef<HTMLInputElement>(null);

  useEffect(() => {
    void estimateStorageUsage().then(setStorageEst);
  }, [vault.prefs.installedModules.length, vault.groupedCollection.length]);

  useEffect(() => {
    const onKey = (e: KeyboardEvent) => {
      if (e.key === 'Escape' && !pushedBack && !showImportChoice && !showClearDialog && !moduleGroupToDelete) {
        onBack();
      }
    };
    document.addEventListener('keydown', onKey);
    return () => document.removeEventListener('keydown', onKey);
  }, [onBack, pushedBack, showImportChoice, showClearDialog, moduleGroupToDelete]);

  const availableCatalogLanguages = useMemo<CardLanguage[]>(() => {
    const set = new Set<CardLanguage>(vault.sets.map((s) => getSetLanguage(s)));
    return (['ENGLISH', 'JAPANESE', 'CHINESE'] as CardLanguage[]).filter((l) => set.has(l));
  }, [vault.sets]);

  const groupedModules = useMemo(() => {
    const map = new Map<string, InstalledModuleMeta[]>();
    for (const m of vault.prefs.installedModules) {
      const k = m.eraLabel.trim().toLowerCase() || m.moduleId.toLowerCase();
      const arr = map.get(k);
      if (arr) arr.push(m);
      else map.set(k, [m]);
    }
    return [...map.values()];
  }, [vault.prefs.installedModules]);

  const toggleCatalogLang = (lang: CardLanguage) => {
    const cur = vault.prefs.enabledLanguages;
    let next: CardLanguage[];
    if (cur.includes(lang)) {
      if (cur.length <= 1) return; // Keep at least one enabled
      next = cur.filter((l) => l !== lang);
    } else {
      next = [...cur, lang];
    }
    void repository.setEnabledLanguages(next);
  };

  const handleSyncPrices = async () => {
    if (isBusy) return;
    setIsBusy(true);
    try {
      const stats = await repository.syncCollectionPricesAndRecordSnapshot(true);
      onToast(
        `Zsynchronizowano ceny: ${stats.pricedCount}/${stats.checkedCount} (1 EUR = ${stats.eurPlnRate
          .toFixed(2)
          .replace('.', ',')} zł)`
      );
    } catch (err) {
      onToast(`Błąd synchronizacji cen: ${err instanceof Error ? err.message : String(err)}`);
    } finally {
      setIsBusy(false);
    }
  };

  const handleImportZips = async (files: FileList | null) => {
    if (!files || files.length === 0 || isBusy) return;
    setIsBusy(true);
    try {
      const arr = Array.from(files);
      let importedSets = 0;
      let importedCards = 0;
      for (let i = 0; i < arr.length; i++) {
        const f = arr[i];
        setBusyStatus(`Importowanie modułu ${i + 1}/${arr.length}: ${f.name}…`);
        const bytes = new Uint8Array(await f.arrayBuffer());
        const stats = await repository.importModuleBytes(bytes, {
          onProgress: (frac, label) => {
            setBusyStatus(`Moduł ${i + 1}/${arr.length}: ${label} (${Math.round(frac * 100)}%)`);
          },
        });
        importedSets += stats.setsCount;
        importedCards += stats.cardsCount;
      }
      onToast(`Zaimportowano ${PolishPlurals.sets(importedSets)} · ${PolishPlurals.cards(importedCards)}`);
    } catch (err) {
      onToast(`Błąd importu ZIP: ${err instanceof Error ? err.message : String(err)}`);
    } finally {
      setBusyStatus(null);
      setIsBusy(false);
    }
  };

  const handleExportBackup = async () => {
    if (isBusy) return;
    setIsBusy(true);
    try {
      const { json, count } = await repository.exportBackupJson();
      const blob = new Blob([json], { type: 'application/json' });
      const url = URL.createObjectURL(blob);
      const a = document.createElement('a');
      a.href = url;
      a.download = `pokevault_backup_${todayIsoDateKey().replace(/-/g, '')}.json`;
      document.body.appendChild(a);
      a.click();
      a.remove();
      setTimeout(() => URL.revokeObjectURL(url), 1000);
      onToast(`Wyeksportowano kopię zapasową (${count} poz.)`);
    } catch (err) {
      onToast(`Błąd eksportu: ${err instanceof Error ? err.message : String(err)}`);
    } finally {
      setIsBusy(false);
    }
  };

  const handleImportBackupFile = async (file: File | null) => {
    if (!file || isBusy) return;
    setIsBusy(true);
    try {
      const text = await file.text();
      const count = await repository.importBackupJson(text, pendingReplaceRef.current);
      onToast(`Zaimportowano kopię zapasową (${count} poz.)`);
    } catch (err) {
      onToast(`Błąd importu backupu: ${err instanceof Error ? err.message : String(err)}`);
    } finally {
      setIsBusy(false);
    }
  };

  const handleDeleteModuleGroup = async (parts: InstalledModuleMeta[]) => {
    setModuleGroupToDelete(null);
    if (isBusy) return;
    setIsBusy(true);
    try {
      for (const p of parts) {
        await repository.deleteModule(p.moduleId);
      }
      onToast(`Usunięto moduł ${parts[0]?.eraLabel ?? ''}.`);
    } catch (err) {
      onToast(`Błąd usuwania: ${err instanceof Error ? err.message : String(err)}`);
    } finally {
      setIsBusy(false);
    }
  };

  const priceMode = parsePriceType(vault.prefs.priceMetricMode);
  const priceModeIdx = Math.max(0, CARDMARKET_PRICE_TYPES.findIndex((p) => p.id === priceMode));

  return (
    <>
      <div className="fullscreen-overlay-backdrop" style={{ zIndex: 550 }} />
      <div
        className="fullscreen-overlay vault-scroll"
        style={{
          zIndex: 560,
          transform: pushedBack ? 'translateX(-28px) scale(0.96)' : undefined,
          transition: 'transform 240ms var(--ease-ios)',
        }}
      >
        <div
          style={{
            width: '100%',
            maxWidth: 'var(--content-max-w)',
            margin: '0 auto',
            padding: '0 16px',
            paddingBottom: 'calc(28px + var(--safe-bottom))',
            display: 'flex',
            flexDirection: 'column',
          }}
        >
          <div className="vault-header">
            <div className="vault-header-row">
              <button
                type="button"
                className="liquid-glass-icon-btn"
                style={{ width: 40, height: 40 }}
                aria-label="Wróć"
                onClick={onBack}
              >
                <ArrowBackIcon size={19} />
              </button>
              <h1 className="vault-header-title">Ustawienia</h1>
            </div>
          </div>

          {busyStatus && (
            <div
              style={{
                marginTop: 10,
                padding: '10px 14px',
                borderRadius: 14,
                background: 'var(--vault-surface-elevated)',
                fontSize: 12.5,
                color: 'var(--text-secondary)',
                display: 'flex',
                alignItems: 'center',
                gap: 10,
              }}
            >
              <span className="vault-spinner" style={{ width: 15, height: 15 }} />
              <span className="ellipsis-1">{busyStatus}</span>
            </div>
          )}

          {/* 1. Katalog */}
          <h2 className="settings-section-header" style={{ paddingTop: 12 }}>
            Katalog
          </h2>
          <div className="settings-card">
            {availableCatalogLanguages.length > 1 && (
              <>
                <div style={{ padding: '14px 16px', display: 'flex', flexDirection: 'column', gap: 2 }}>
                  <span style={{ fontSize: 14, fontWeight: 500, color: 'var(--text-primary)' }}>Języki kart</span>
                  <span style={{ fontSize: 12, color: 'var(--text-muted)' }}>
                    Wybierz języki kart widoczne w katalogu i wyszukiwarce.
                  </span>
                </div>
                <div className="settings-divider" />
                <div style={{ padding: '12px 16px', display: 'flex', gap: 8 }}>
                  {availableCatalogLanguages.map((lang) => (
                    <SoftPillChip
                      key={lang}
                      label={CARD_LANGUAGE_META[lang].shortBadge}
                      selected={vault.prefs.enabledLanguages.includes(lang)}
                      onClick={() => toggleCatalogLang(lang)}
                      height={38}
                      style={{ flex: 1 }}
                    />
                  ))}
                </div>
                <div className="settings-divider" />
              </>
            )}
            <button
              type="button"
              className="settings-row"
              onClick={() => void repository.preferences.setHideUnmappedSealed(!vault.prefs.hideUnmappedSealed)}
            >
              <div style={{ flex: 1, display: 'flex', flexDirection: 'column', gap: 2 }}>
                <span style={{ fontSize: 14, color: 'var(--text-primary)' }}>
                  Ukrywaj karty i produkty bez ceny
                </span>
                <span style={{ fontSize: 12, color: 'var(--text-muted)' }}>
                  Ukrywa karty i produkty bez przypisanego identyfikatora Cardmarket.
                </span>
              </div>
              <LiquidToggle
                checked={vault.prefs.hideUnmappedSealed}
                ariaLabel="Ukrywaj karty i produkty bez ceny"
                onChange={(v) => void repository.preferences.setHideUnmappedSealed(v)}
              />
            </button>
          </div>

          {/* 2. Domyślne sortowanie */}
          <h2 className="settings-section-header">Domyślne sortowanie</h2>
          <div className="settings-card">
            <SortSettingRow
              title="Karty w kolekcji"
              subtitle="Domyślna kolejność wyświetlania kart w Twojej kolekcji."
              value={vault.prefs.defaultCollectionSort}
              options={COLLECTION_CARDS_SORT_OPTIONS}
              onChange={(v) => void repository.preferences.setDefaultCollectionSort(v)}
            />
            <div className="settings-divider" style={{ marginLeft: 48 }} />
            <SortSettingRow
              title="Karty w setach"
              subtitle="Domyślna kolejność wyświetlania kart wewnątrz wybranego setu."
              value={vault.prefs.defaultSetCardsSort}
              options={SET_CARDS_SORT_OPTIONS}
              onChange={(v) => void repository.preferences.setDefaultSetCardsSort(v)}
            />
            <div className="settings-divider" style={{ marginLeft: 48 }} />
            <SortSettingRow
              title="Produkty w kolekcji"
              subtitle="Domyślna kolejność wyświetlania produktów w Twojej kolekcji."
              value={vault.prefs.defaultCollectionSealedSort}
              options={COLLECTION_SEALED_SORT_OPTIONS}
              onChange={(v) => void repository.preferences.setDefaultCollectionSealedSort(v)}
            />
            <div className="settings-divider" style={{ marginLeft: 48 }} />
            <SortSettingRow
              title="Produkty w setach"
              subtitle="Domyślna kolejność wyświetlania produktów wewnątrz wybranego setu."
              value={vault.prefs.defaultSetSealedSort}
              options={SET_SEALED_SORT_OPTIONS}
              showFullForDefault
              onChange={(v) => void repository.preferences.setDefaultSetSealedSort(v)}
            />
          </div>

          {/* 3. Wycena */}
          <h2 className="settings-section-header">Wycena</h2>
          <div className="settings-card">
            <div style={{ padding: '14px 16px', display: 'flex', alignItems: 'center', gap: 12 }}>
              <div style={{ flex: 1, display: 'flex', flexDirection: 'column', gap: 2 }}>
                <span style={{ fontSize: 14, fontWeight: 500, color: 'var(--text-primary)' }}>
                  Rodzaj ceny rynkowej
                </span>
                <span style={{ fontSize: 12, color: 'var(--text-muted)' }}>
                  Określa, która cena z Cardmarket jest używana do wyceny.
                </span>
              </div>
              <button
                type="button"
                className="liquid-glass-icon-btn"
                style={{ width: 44, height: 44 }}
                disabled={isBusy}
                aria-label="Aktualizuj ceny całej kolekcji"
                onClick={() => void handleSyncPrices()}
              >
                {isBusy && !busyStatus ? (
                  <span className="vault-spinner" style={{ width: 18, height: 18 }} />
                ) : (
                  <RefreshIcon size={20} />
                )}
              </button>
            </div>
            <div className="settings-divider" />
            <div style={{ padding: '12px 16px', display: 'flex', flexDirection: 'column', gap: 10 }}>
              <LiquidSegmentedControl
                options={CARDMARKET_PRICE_TYPES.map((p) => p.label)}
                selectedIndex={priceModeIdx}
                onSelect={(idx) => void repository.preferences.setPriceMetricMode(CARDMARKET_PRICE_TYPES[idx].id)}
                height={38}
              />
              {vault.prefs.lastPriceSyncAtMillis > 0 && (
                <span className="tnum" style={{ fontSize: 12, color: 'var(--text-secondary)' }}>
                  Ostatnia synchronizacja: {formatTimestamp(vault.prefs.lastPriceSyncAtMillis)}
                </span>
              )}
            </div>
          </div>

          {/* 4. Dane */}
          <h2 className="settings-section-header">Dane</h2>
          <div className="settings-card">
            {groupedModules.length > 0 && (
              <>
                <button
                  type="button"
                  className="settings-row"
                  onClick={() => setModulesExpanded((v) => !v)}
                >
                  <DownloadIcon size={20} style={{ color: 'var(--text-secondary)' }} />
                  <div style={{ flex: 1, display: 'flex', flexDirection: 'column', gap: 2 }}>
                    <span style={{ fontSize: 14, fontWeight: 500, color: 'var(--text-primary)' }}>
                      Zainstalowane ery
                    </span>
                    <span className="tnum" style={{ fontSize: 12, color: 'var(--text-muted)' }}>
                      Zainstalowane ery: {groupedModules.length}
                    </span>
                  </div>
                  {modulesExpanded ? (
                    <ExpandLessIcon size={20} style={{ color: 'var(--text-muted)' }} />
                  ) : (
                    <ExpandMoreIcon size={20} style={{ color: 'var(--text-muted)' }} />
                  )}
                </button>
                <div className={`filter-panel-collapse ${modulesExpanded ? 'open' : ''}`}>
                  <div className="filter-panel-inner">
                    <div className="settings-divider" />
                    {groupedModules.map((parts, idx) => {
                      const first = parts[0];
                      const totalSets = parts.reduce((s, m) => s + m.setsCount, 0);
                      const totalCards = parts.reduce((s, m) => s + m.cardsCount, 0);
                      const totalSealed = parts.reduce((s, m) => s + m.sealedCount, 0);
                      return (
                        <React.Fragment key={first.moduleId}>
                          <div style={{ padding: '12px 16px', display: 'flex', alignItems: 'center', gap: 12 }}>
                            <div style={{ flex: 1, minWidth: 0, display: 'flex', flexDirection: 'column', gap: 2 }}>
                              <span style={{ fontSize: 14, fontWeight: 600, color: 'var(--text-primary)' }}>
                                {first.eraLabel}
                              </span>
                              <span className="tnum" style={{ fontSize: 11.5, color: 'var(--text-secondary)' }}>
                                {`${PolishPlurals.sets(totalSets)} · ${PolishPlurals.cards(totalCards)}${
                                  totalSealed > 0 ? ` · ${PolishPlurals.products(totalSealed)}` : ''
                                }`}
                              </span>
                            </div>
                            <button
                              type="button"
                              disabled={isBusy}
                              onClick={() => setModuleGroupToDelete(parts)}
                              style={{
                                padding: '6px 10px',
                                fontSize: 12.5,
                                fontWeight: 600,
                                color: 'var(--loss-coral)',
                                opacity: isBusy ? 0.45 : 1,
                              }}
                            >
                              Usuń
                            </button>
                          </div>
                          {idx < groupedModules.length - 1 && <div className="settings-divider" />}
                        </React.Fragment>
                      );
                    })}
                  </div>
                </div>
                <div className="settings-divider" />
              </>
            )}

            <div style={{ padding: '14px 16px', display: 'flex', flexDirection: 'column', gap: 2 }}>
              <span style={{ fontSize: 14, fontWeight: 500, color: 'var(--text-primary)' }}>
                Katalogi i import
              </span>
              <span style={{ fontSize: 12, color: 'var(--text-muted)' }}>
                Dodaje jedną lub wiele er kart i produktów z katalogu online lub plików .zip.
              </span>
            </div>
            <div className="settings-divider" />
            <input
              ref={zipInputRef}
              type="file"
              accept=".zip,application/zip"
              multiple
              style={{ display: 'none' }}
              onChange={(e) => {
                void handleImportZips(e.target.files);
                e.target.value = '';
              }}
            />
            <div style={{ padding: '12px 16px', display: 'flex', alignItems: 'center', gap: 8 }}>
              <button
                type="button"
                disabled={isBusy}
                className="liquid-glass-white-btn"
                style={{ flex: 1, height: 44 }}
                onClick={onOpenRemoteEras}
              >
                Instaluj katalogi kart
              </button>
              <button
                type="button"
                disabled={isBusy}
                className="liquid-glass-white-btn"
                style={{ width: 44, height: 44, padding: 0, flexShrink: 0 }}
                aria-label="Importuj moduły z pliku"
                onClick={() => zipInputRef.current?.click()}
              >
                <AddIcon size={22} />
              </button>
            </div>
          </div>

          {/* 5. Backup */}
          <h2 className="settings-section-header">Backup</h2>
          <div className="settings-card">
            <button
              type="button"
              className="settings-row"
              onClick={() => setBackupExpanded((v) => !v)}
            >
              <CloudBackupIcon size={20} style={{ color: 'var(--text-secondary)' }} />
              <div style={{ flex: 1, display: 'flex', flexDirection: 'column', gap: 2 }}>
                <span style={{ fontSize: 14, fontWeight: 500, color: 'var(--text-primary)' }}>
                  Kopia zapasowa
                </span>
                <span style={{ fontSize: 12, color: 'var(--text-muted)' }}>
                  Eksportuj kolekcję do pliku JSON lub przywróć ją z kopii zapasowej.
                </span>
              </div>
              {backupExpanded ? (
                <ExpandLessIcon size={20} style={{ color: 'var(--text-muted)' }} />
              ) : (
                <ExpandMoreIcon size={20} style={{ color: 'var(--text-muted)' }} />
              )}
            </button>
            <input
              ref={backupInputRef}
              type="file"
              accept=".json,application/json,text/plain"
              style={{ display: 'none' }}
              onChange={(e) => {
                void handleImportBackupFile(e.target.files?.[0] ?? null);
                e.target.value = '';
              }}
            />
            <div className={`filter-panel-collapse ${backupExpanded ? 'open' : ''}`}>
              <div className="filter-panel-inner">
                <div className="settings-divider" />
                <div style={{ padding: '12px 16px', display: 'flex', gap: 8 }}>
                  <button
                    type="button"
                    disabled={isBusy}
                    className="liquid-glass-tinted-btn"
                    style={{ flex: 1, height: 44 }}
                    onClick={() => void handleExportBackup()}
                  >
                    <UploadIcon size={16} />
                    <span>Eksport</span>
                  </button>
                  <button
                    type="button"
                    disabled={isBusy}
                    className="liquid-glass-tinted-btn"
                    style={{ flex: 1, height: 44 }}
                    onClick={() => setShowImportChoice(true)}
                  >
                    <DownloadIcon size={16} />
                    <span>Import</span>
                  </button>
                </div>
              </div>
            </div>
          </div>

          {/* 6. Zarządzanie danymi */}
          <h2 className="settings-section-header">Zarządzanie danymi</h2>
          <div className="settings-card destructive">
            <button
              type="button"
              disabled={isBusy}
              className="settings-row"
              onClick={() => setShowClearDialog(true)}
            >
              <DeleteOutlinedIcon size={20} style={{ color: 'var(--loss-coral)' }} />
              <div style={{ flex: 1, display: 'flex', flexDirection: 'column', gap: 2 }}>
                <span style={{ fontSize: 14, fontWeight: 500, color: 'var(--loss-coral)' }}>
                  Wyczyść lokalną kolekcję
                </span>
                <span style={{ fontSize: 12, color: 'var(--text-muted)' }}>
                  Usuwa wszystkie dodane karty i produkty z Twojej kolekcji.
                </span>
              </div>
            </button>
          </div>

          {/* Footer */}
          <div
            style={{
              marginTop: 24,
              paddingBottom: 16,
              display: 'flex',
              flexDirection: 'column',
              alignItems: 'center',
              gap: 4,
            }}
          >
            <span className="tnum" style={{ fontSize: 11.5, color: 'var(--text-muted)' }}>
              PokéVault 2.0.0
            </span>
            {storageEst && (
              <span className="tnum" style={{ fontSize: 10.5, color: 'rgba(115, 115, 115, 0.72)' }}>
                Pamięć przeglądarki: {formatBytesMb(storageEst.usage)} / {formatBytesMb(storageEst.quota)}
              </span>
            )}
          </div>
        </div>
      </div>

      {/* Delete Era Dialog */}
      <VaultDialog
        open={Boolean(moduleGroupToDelete)}
        title={`Usunąć ${moduleGroupToDelete?.[0]?.eraLabel ?? ''}?`}
        onDismiss={() => setModuleGroupToDelete(null)}
        actions={
          <>
            <button type="button" className="dialog-btn dialog-btn-cancel" onClick={() => setModuleGroupToDelete(null)}>
              Anuluj
            </button>
            <button
              type="button"
              className="dialog-btn dialog-btn-destructive"
              onClick={() => {
                if (moduleGroupToDelete) void handleDeleteModuleGroup(moduleGroupToDelete);
              }}
            >
              Usuń
            </button>
          </>
        }
      >
        {`Usunie sety, karty, produkty oraz zdjęcia z modułu ${
          moduleGroupToDelete?.[0]?.eraLabel ?? ''
        }. Karty zapisane w Twojej kolekcji zostaną zachowane.`}
      </VaultDialog>

      {/* Clear Collection Dialog */}
      <VaultDialog
        open={showClearDialog}
        title="Wyczyścić kolekcję?"
        onDismiss={() => setShowClearDialog(false)}
        actions={
          <>
            <button type="button" className="dialog-btn dialog-btn-cancel" onClick={() => setShowClearDialog(false)}>
              Anuluj
            </button>
            <button
              type="button"
              className="dialog-btn dialog-btn-destructive"
              onClick={() => {
                setShowClearDialog(false);
                void repository.clearCollection().then(() => onToast('Kolekcja została wyczyszczona.'));
              }}
            >
              Wyczyść
            </button>
          </>
        }
      >
        Usunie wszystkie zapisane karty, produkty oraz historię wykresu. Baza kart pozostanie na urządzeniu.
      </VaultDialog>

      {/* Import Choice Dialog */}
      <VaultDialog
        open={showImportChoice}
        title="Import backupu"
        onDismiss={() => setShowImportChoice(false)}
        actions={
          <>
            <button type="button" className="dialog-btn dialog-btn-cancel" onClick={() => setShowImportChoice(false)}>
              Anuluj
            </button>
            <button
              type="button"
              className="dialog-btn dialog-btn-destructive"
              onClick={() => {
                setShowImportChoice(false);
                pendingReplaceRef.current = true;
                backupInputRef.current?.click();
              }}
            >
              Zastąp
            </button>
            <button
              type="button"
              className="dialog-btn dialog-btn-primary"
              onClick={() => {
                setShowImportChoice(false);
                pendingReplaceRef.current = false;
                backupInputRef.current?.click();
              }}
            >
              Połącz
            </button>
          </>
        }
      >
        Wybierz sposób zaimportowania kolekcji:
      </VaultDialog>
    </>
  );
};

function SortSettingRow<T extends string>({
  title,
  subtitle,
  value,
  options,
  onChange,
  showFullForDefault = false,
}: {
  title: string;
  subtitle: string;
  value: string;
  options: readonly { value: T; label: string; shortLabel: string }[];
  onChange: (val: T) => void;
  showFullForDefault?: boolean;
}) {
  const current = options.find((o) => o.value === value) ?? options[0];
  const displayLabel = showFullForDefault && current.value === 'DEFAULT' ? current.label : current.shortLabel;

  return (
    <LiquidDropdownButton<T>
      value={current.value}
      options={options.map((o) => ({ value: o.value, label: o.label }))}
      showCheck
      fullWidth
      onChange={onChange}
      trigger={(_, toggle) => (
        <button type="button" className="settings-row" onClick={toggle}>
          <ListIcon size={20} style={{ color: 'var(--text-secondary)' }} />
          <div style={{ flex: 1, minWidth: 0, display: 'flex', flexDirection: 'column', gap: 2 }}>
            <span style={{ fontSize: 14, fontWeight: 500, color: 'var(--text-primary)' }}>{title}</span>
            <span style={{ fontSize: 12, color: 'var(--text-muted)' }}>{subtitle}</span>
          </div>
          <div style={{ display: 'flex', alignItems: 'center', gap: 4, flexShrink: 0 }}>
            <span style={{ fontSize: 12, color: 'var(--text-secondary)' }}>{displayLabel}</span>
            <ExpandMoreIcon size={18} style={{ color: 'var(--text-muted)' }} />
          </div>
        </button>
      )}
    />
  );
}
