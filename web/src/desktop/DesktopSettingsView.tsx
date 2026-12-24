// Dedicated Desktop Settings View (clean 2-column layout + drag-and-drop ZIP import)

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
  DeleteOutlinedIcon,
  DownloadIcon,
  ExpandMoreIcon,
  ListIcon,
  RefreshIcon,
  UploadIcon,
} from '../components/VaultIcons';

export const DesktopSettingsView: React.FC<{
  vault: VaultStateSnapshot;
  onNavigateToEras: () => void;
  onToast: (msg: string) => void;
}> = ({ vault, onNavigateToEras, onToast }) => {
  const [isBusy, setIsBusy] = useState(false);
  const [busyStatus, setBusyStatus] = useState<string | null>(null);
  const [showImportChoice, setShowImportChoice] = useState(false);
  const [showClearDialog, setShowClearDialog] = useState(false);
  const [moduleGroupToDelete, setModuleGroupToDelete] = useState<InstalledModuleMeta[] | null>(null);
  const [storageEst, setStorageEst] = useState<{ usage: number; quota: number } | null>(null);
  const [zipDragging, setZipDragging] = useState(false);

  const pendingReplaceRef = useRef(false);
  const zipInputRef = useRef<HTMLInputElement>(null);
  const backupInputRef = useRef<HTMLInputElement>(null);

  useEffect(() => {
    void estimateStorageUsage().then(setStorageEst);
  }, [vault.prefs.installedModules.length, vault.groupedCollection.length]);

  const availableCatalogLanguages = useMemo<CardLanguage[]>(() => {
    const s = new Set<CardLanguage>(vault.sets.map((x) => getSetLanguage(x)));
    return (['ENGLISH', 'JAPANESE', 'CHINESE'] as CardLanguage[]).filter((l) => s.has(l));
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
    const next = cur.includes(lang)
      ? cur.length <= 1
        ? cur
        : cur.filter((l) => l !== lang)
      : [...cur, lang];
    void repository.setEnabledLanguages(next);
  };

  const handleSyncPrices = async () => {
    if (isBusy) return;
    setIsBusy(true);
    try {
      const stats = await repository.syncCollectionPricesAndRecordSnapshot(true);
      onToast(
        `Zsynchronizowano ceny: ${stats.pricedCount}/${stats.checkedCount} (1 EUR = ${stats.eurPlnRate.toFixed(2).replace('.', ',')} zł)`
      );
    } catch (err) {
      onToast(`Błąd synchronizacji cen: ${err instanceof Error ? err.message : String(err)}`);
    } finally {
      setIsBusy(false);
    }
  };

  const handleImportZips = async (files: FileList | File[] | null) => {
    if (!files || files.length === 0 || isBusy) return;
    setIsBusy(true);
    try {
      const arr = Array.from(files);
      let importedSets = 0;
      let importedCards = 0;
      for (let i = 0; i < arr.length; i++) {
        const f = arr[i];
        setBusyStatus(`Importowanie ${i + 1}/${arr.length}: ${f.name}…`);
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

  const handleImportBackup = async (file: File | null) => {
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

  const priceMode = parsePriceType(vault.prefs.priceMetricMode);
  const priceModeIdx = Math.max(0, CARDMARKET_PRICE_TYPES.findIndex((p) => p.id === priceMode));

  return (
    <div className="pvd-container" style={{ maxWidth: 1120 }}>
      {busyStatus && (
        <div className="pvd-panel" style={{ flexDirection: 'row', alignItems: 'center', gap: 10, padding: '12px 16px' }}>
          <span className="vault-spinner" style={{ width: 16, height: 16 }} />
          <span style={{ fontSize: 13, color: 'var(--text-secondary)' }}>{busyStatus}</span>
        </div>
      )}

      <div className="pvd-settings-grid">
        {/* Left column */}
        <div style={{ display: 'flex', flexDirection: 'column', gap: 18 }}>
          <section style={{ display: 'flex', flexDirection: 'column', gap: 8 }}>
            <h2 className="settings-section-header" style={{ paddingTop: 0 }}>Katalog</h2>
            <div className="settings-card">
              {availableCatalogLanguages.length > 1 && (
                <>
                  <div style={{ padding: '14px 16px', display: 'flex', flexDirection: 'column', gap: 8 }}>
                    <span style={{ fontSize: 14, fontWeight: 500 }}>Języki kart</span>
                    <div style={{ display: 'flex', gap: 8 }}>
                      {availableCatalogLanguages.map((lang) => (
                        <SoftPillChip
                          key={lang}
                          label={CARD_LANGUAGE_META[lang].shortBadge}
                          selected={vault.prefs.enabledLanguages.includes(lang)}
                          onClick={() => toggleCatalogLang(lang)}
                          height={34}
                          style={{ flex: 1 }}
                        />
                      ))}
                    </div>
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
                  <span style={{ fontSize: 14, color: 'var(--text-primary)' }}>Ukrywaj karty i produkty bez ceny</span>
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
          </section>

          <section style={{ display: 'flex', flexDirection: 'column', gap: 8 }}>
            <h2 className="settings-section-header" style={{ paddingTop: 0 }}>Domyślne sortowanie</h2>
            <div className="settings-card">
              <SortRow
                title="Karty w kolekcji"
                subtitle="Domyślna kolejność wyświetlania kart w kolekcji."
                value={vault.prefs.defaultCollectionSort}
                options={COLLECTION_CARDS_SORT_OPTIONS}
                onChange={(v) => void repository.preferences.setDefaultCollectionSort(v)}
              />
              <div className="settings-divider" style={{ marginLeft: 48 }} />
              <SortRow
                title="Karty w setach"
                subtitle="Domyślna kolejność wyświetlania kart w secie."
                value={vault.prefs.defaultSetCardsSort}
                options={SET_CARDS_SORT_OPTIONS}
                onChange={(v) => void repository.preferences.setDefaultSetCardsSort(v)}
              />
              <div className="settings-divider" style={{ marginLeft: 48 }} />
              <SortRow
                title="Produkty w kolekcji"
                subtitle="Domyślna kolejność wyświetlania produktów w kolekcji."
                value={vault.prefs.defaultCollectionSealedSort}
                options={COLLECTION_SEALED_SORT_OPTIONS}
                onChange={(v) => void repository.preferences.setDefaultCollectionSealedSort(v)}
              />
              <div className="settings-divider" style={{ marginLeft: 48 }} />
              <SortRow
                title="Produkty w setach"
                subtitle="Domyślna kolejność wyświetlania produktów w secie."
                value={vault.prefs.defaultSetSealedSort}
                options={SET_SEALED_SORT_OPTIONS}
                showFullForDefault
                onChange={(v) => void repository.preferences.setDefaultSetSealedSort(v)}
              />
            </div>
          </section>

          <section style={{ display: 'flex', flexDirection: 'column', gap: 8 }}>
            <h2 className="settings-section-header" style={{ paddingTop: 0 }}>Zarządzanie danymi</h2>
            <div className="settings-card destructive" style={{ borderColor: 'rgba(248,113,113,0.2)' }}>
              <button type="button" disabled={isBusy} className="settings-row" onClick={() => setShowClearDialog(true)}>
                <DeleteOutlinedIcon size={20} style={{ color: 'var(--loss-coral)' }} />
                <div style={{ flex: 1, display: 'flex', flexDirection: 'column', gap: 2 }}>
                  <span style={{ fontSize: 14, fontWeight: 500, color: 'var(--loss-coral)' }}>Wyczyść lokalną kolekcję</span>
                  <span style={{ fontSize: 12, color: 'var(--text-muted)' }}>
                    Usuwa wszystkie dodane karty i produkty z Twojej kolekcji.
                  </span>
                </div>
              </button>
            </div>
          </section>
        </div>

        {/* Right column */}
        <div style={{ display: 'flex', flexDirection: 'column', gap: 18 }}>
          <section style={{ display: 'flex', flexDirection: 'column', gap: 8 }}>
            <h2 className="settings-section-header" style={{ paddingTop: 0 }}>Wycena</h2>
            <div className="settings-card">
              <div style={{ padding: '14px 16px', display: 'flex', alignItems: 'center', gap: 12 }}>
                <div style={{ flex: 1, display: 'flex', flexDirection: 'column', gap: 2 }}>
                  <span style={{ fontSize: 14, fontWeight: 500 }}>Rodzaj ceny rynkowej</span>
                  <span className="tnum" style={{ fontSize: 12, color: 'var(--text-muted)' }}>
                    Kurs EUR / PLN: {vault.prefs.eurPlnRate.toFixed(4).replace('.', ',')} zł
                    {vault.prefs.eurPlnDate ? ` (${vault.prefs.eurPlnDate})` : ''}
                  </span>
                </div>
                <button
                  type="button"
                  disabled={isBusy}
                  className="pvd-top-btn pvd-top-btn-ghost"
                  style={{ height: 34, fontSize: 12 }}
                  onClick={() => void handleSyncPrices()}
                >
                  {isBusy && !busyStatus ? <span className="vault-spinner" style={{ width: 14, height: 14 }} /> : <RefreshIcon size={15} />}
                  <span>Synchronizuj</span>
                </button>
              </div>
              <div className="settings-divider" />
              <div style={{ padding: '12px 16px', display: 'flex', flexDirection: 'column', gap: 10 }}>
                <LiquidSegmentedControl
                  options={CARDMARKET_PRICE_TYPES.map((p) => p.label)}
                  selectedIndex={priceModeIdx}
                  onSelect={(idx) => void repository.preferences.setPriceMetricMode(CARDMARKET_PRICE_TYPES[idx].id)}
                  height={36}
                />
                {vault.prefs.lastPriceSyncAtMillis > 0 && (
                  <span className="tnum" style={{ fontSize: 12, color: 'var(--text-secondary)' }}>
                    Ostatnia synchronizacja: {formatTimestamp(vault.prefs.lastPriceSyncAtMillis)}
                  </span>
                )}
              </div>
            </div>
          </section>

          <section style={{ display: 'flex', flexDirection: 'column', gap: 8 }}>
            <h2 className="settings-section-header" style={{ paddingTop: 0 }}>Katalogi i import (.zip)</h2>
            <div className="settings-card">
              <div style={{ padding: '14px 16px', display: 'flex', flexDirection: 'column', gap: 10 }}>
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
                <div
                  onDragOver={(e) => {
                    e.preventDefault();
                    setZipDragging(true);
                  }}
                  onDragLeave={() => setZipDragging(false)}
                  onDrop={(e) => {
                    e.preventDefault();
                    setZipDragging(false);
                    const zips = Array.from(e.dataTransfer.files).filter((f) => f.name.toLowerCase().endsWith('.zip'));
                    if (zips.length > 0) void handleImportZips(zips);
                  }}
                  style={{
                    borderRadius: 12,
                    border: zipDragging ? '1.5px dashed #FFFFFF' : '1.5px dashed rgba(255,255,255,0.14)',
                    background: zipDragging ? 'var(--vault-surface-elevated)' : 'rgba(255,255,255,0.02)',
                    padding: '18px 14px',
                    textAlign: 'center',
                    fontSize: 12.5,
                    color: 'var(--text-secondary)',
                  }}
                >
                  Przeciągnij pliki .zip z erami tutaj lub użyj przycisków poniżej
                </div>
                <div style={{ display: 'flex', gap: 8 }}>
                  <button type="button" disabled={isBusy} className="pvd-top-btn pvd-top-btn-primary" style={{ flex: 1 }} onClick={onNavigateToEras}>
                    Instaluj katalogi kart
                  </button>
                  <button type="button" disabled={isBusy} className="pvd-top-btn pvd-top-btn-ghost" onClick={() => zipInputRef.current?.click()}>
                    <AddIcon size={16} />
                    <span>Importuj .zip</span>
                  </button>
                </div>
              </div>

              {groupedModules.length > 0 && (
                <>
                  <div className="settings-divider" />
                  <div style={{ padding: '8px 16px 4px', fontSize: 11.5, color: 'var(--text-muted)', fontWeight: 500 }}>
                    Zainstalowane ery ({groupedModules.length})
                  </div>
                  {groupedModules.map((parts, idx) => {
                    const first = parts[0];
                    const totalSets = parts.reduce((s, m) => s + m.setsCount, 0);
                    const totalCards = parts.reduce((s, m) => s + m.cardsCount, 0);
                    const totalSealed = parts.reduce((s, m) => s + m.sealedCount, 0);
                    return (
                      <React.Fragment key={first.moduleId}>
                        <div style={{ padding: '10px 16px', display: 'flex', alignItems: 'center', gap: 10 }}>
                          <div style={{ flex: 1, minWidth: 0 }}>
                            <div style={{ fontSize: 13.5, fontWeight: 600 }}>{first.eraLabel}</div>
                            <div className="tnum" style={{ fontSize: 11.5, color: 'var(--text-secondary)' }}>
                              {`${PolishPlurals.sets(totalSets)} · ${PolishPlurals.cards(totalCards)}${totalSealed > 0 ? ` · ${PolishPlurals.products(totalSealed)}` : ''}`}
                            </div>
                          </div>
                          <button
                            type="button"
                            disabled={isBusy}
                            style={{ fontSize: 12.5, fontWeight: 600, color: 'var(--loss-coral)', padding: '6px 10px' }}
                            onClick={() => setModuleGroupToDelete(parts)}
                          >
                            Usuń
                          </button>
                        </div>
                        {idx < groupedModules.length - 1 && <div className="settings-divider" />}
                      </React.Fragment>
                    );
                  })}
                </>
              )}
            </div>
          </section>

          <section style={{ display: 'flex', flexDirection: 'column', gap: 8 }}>
            <h2 className="settings-section-header" style={{ paddingTop: 0 }}>Kopia zapasowa (JSON v4)</h2>
            <div className="settings-card">
              <div style={{ padding: '14px 16px', display: 'flex', flexDirection: 'column', gap: 10 }}>
                <span style={{ fontSize: 12.5, color: 'var(--text-muted)' }}>
                  Eksportuj lub przywróć kolekcję w formacie zgodnym z aplikacją Android PokéVault.
                </span>
                <input
                  ref={backupInputRef}
                  type="file"
                  accept=".json,application/json,text/plain"
                  style={{ display: 'none' }}
                  onChange={(e) => {
                    void handleImportBackup(e.target.files?.[0] ?? null);
                    e.target.value = '';
                  }}
                />
                <div style={{ display: 'flex', gap: 8 }}>
                  <button type="button" disabled={isBusy} className="pvd-top-btn pvd-top-btn-ghost" style={{ flex: 1 }} onClick={() => void handleExportBackup()}>
                    <UploadIcon size={15} />
                    <span>Eksportuj JSON</span>
                  </button>
                  <button type="button" disabled={isBusy} className="pvd-top-btn pvd-top-btn-ghost" style={{ flex: 1 }} onClick={() => setShowImportChoice(true)}>
                    <DownloadIcon size={15} />
                    <span>Importuj JSON</span>
                  </button>
                </div>
              </div>
            </div>
          </section>
        </div>
      </div>

      <div style={{ display: 'flex', justifyContent: 'space-between', alignItems: 'center', fontSize: 11.5, color: 'var(--text-muted)', paddingTop: 6 }} className="tnum">
        <span>PokéVault 2.0.0 · Desktop UI</span>
        {storageEst && <span>Pamięć przeglądarki: {formatBytesMb(storageEst.usage)} / {formatBytesMb(storageEst.quota)}</span>}
      </div>

      <VaultDialog
        open={Boolean(moduleGroupToDelete)}
        title={`Usunąć ${moduleGroupToDelete?.[0]?.eraLabel ?? ''}?`}
        onDismiss={() => setModuleGroupToDelete(null)}
        actions={
          <>
            <button type="button" className="dialog-btn dialog-btn-cancel" onClick={() => setModuleGroupToDelete(null)}>Anuluj</button>
            <button
              type="button"
              className="dialog-btn dialog-btn-destructive"
              onClick={async () => {
                const parts = moduleGroupToDelete;
                setModuleGroupToDelete(null);
                if (!parts) return;
                setIsBusy(true);
                try {
                  for (const p of parts) await repository.deleteModule(p.moduleId);
                  onToast(`Usunięto moduł ${parts[0]?.eraLabel ?? ''}.`);
                } catch (err) {
                  onToast(`Błąd usuwania: ${err instanceof Error ? err.message : String(err)}`);
                } finally {
                  setIsBusy(false);
                }
              }}
            >
              Usuń
            </button>
          </>
        }
      >
        Usunie sety, karty, produkty oraz zdjęcia z modułu. Karty zapisane w Twojej kolekcji zostaną zachowane.
      </VaultDialog>

      <VaultDialog
        open={showClearDialog}
        title="Wyczyścić kolekcję?"
        onDismiss={() => setShowClearDialog(false)}
        actions={
          <>
            <button type="button" className="dialog-btn dialog-btn-cancel" onClick={() => setShowClearDialog(false)}>Anuluj</button>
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

      <VaultDialog
        open={showImportChoice}
        title="Import backupu"
        onDismiss={() => setShowImportChoice(false)}
        actions={
          <>
            <button type="button" className="dialog-btn dialog-btn-cancel" onClick={() => setShowImportChoice(false)}>Anuluj</button>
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
    </div>
  );
};

function SortRow<T extends string>({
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
  const display = showFullForDefault && current.value === 'DEFAULT' ? current.label : current.shortLabel;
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
            <span style={{ fontSize: 12, color: 'var(--text-secondary)' }}>{display}</span>
            <ExpandMoreIcon size={18} style={{ color: 'var(--text-muted)' }} />
          </div>
        </button>
      )}
    />
  );
}
