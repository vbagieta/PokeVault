import { useMemo, useRef, useState } from 'preact/hooks';
import {
  clearCollection,
  deleteLocalDatabase,
  deleteModule,
  downloadBackup,
  formatTimestamp,
  importBackupFromFile,
  importModuleZip,
  importPriceGuideFromFile,
  orderedEnabledLanguages,
  parseCardmarketPriceType,
  setEnabledLanguages,
  setPriceMetricMode,
  syncCollectionPricesAndRecordSnapshot,
  useInstalledModules,
  usePriceSyncState,
  useSets,
  useVaultPrefs,
  type CardLanguage,
  type CardmarketPriceType,
} from '../../core';
import { ArrowBackIcon } from '../components/Icons';

interface SettingsScreenProps {
  onBack: () => void;
  onToast: (msg: string) => void;
}

const APP_VERSION = '1.0.0';

export function SettingsScreen({ onBack, onToast }: SettingsScreenProps) {
  const prefs = useVaultPrefs();
  const sets = useSets();
  const modules = useInstalledModules();
  const priceSync = usePriceSyncState();

  const [busyMessage, setBusyMessage] = useState<string | null>(null);
  const [statusBanner, setStatusBanner] = useState<string | null>(null);
  const [backupFile, setBackupFile] = useState<File | null>(null);
  const [confirmClear, setConfirmClear] = useState(false);
  const [confirmDeleteDb, setConfirmDeleteDb] = useState(false);
  const [moduleToDelete, setModuleToDelete] = useState<string | null>(null);

  const moduleInputRef = useRef<HTMLInputElement>(null);
  const backupInputRef = useRef<HTMLInputElement>(null);
  const priceGuideInputRef = useRef<HTMLInputElement>(null);

  const availableLanguages = useMemo(() => {
    const langs = new Set<CardLanguage>();
    sets?.forEach((s) => {
      const l = s.language.toLowerCase();
      if (l === 'ja' || l === 'jp') langs.add('JAPANESE');
      else if (!l.startsWith('zh')) langs.add('ENGLISH');
    });
    return langs;
  }, [sets]);

  const enabledLangs = useMemo(() => new Set(orderedEnabledLanguages(prefs)), [prefs]);
  const priceType = parseCardmarketPriceType(prefs.priceMetricMode);

  const toggleLanguage = (lang: CardLanguage) => {
    const next = new Set(enabledLangs);
    if (next.has(lang)) {
      if (next.size <= 1) return;
      next.delete(lang);
    } else {
      next.add(lang);
    }
    setEnabledLanguages(next);
  };

  const handleModuleFiles = async (files: FileList | null) => {
    if (!files || files.length === 0) return;
    for (let i = 0; i < files.length; i++) {
      const file = files[i];
      setBusyMessage(`Importowanie ${file.name}...`);
      const res = await importModuleZip(file, {
        syncPrices: true,
        onProgress: (p) => setBusyMessage(`${file.name}: ${p.phase} (${p.done}/${p.total})`),
      });
      if (res.ok) {
        setStatusBanner(`Zaimportowano moduł ${res.value.moduleId} (${res.value.cardsCount} kart)`);
      } else {
        setStatusBanner(res.error);
      }
    }
    setBusyMessage(null);
    if (moduleInputRef.current) moduleInputRef.current.value = '';
  };

  const handleSyncPrices = async () => {
    setBusyMessage('Aktualizowanie cen...');
    const res = await syncCollectionPricesAndRecordSnapshot(true);
    setBusyMessage(null);
    if (res.ok) {
      setStatusBanner(`Zaktualizowano ceny (${res.value.pricedCount} / ${res.value.checkedCount})`);
    } else {
      setStatusBanner(res.error);
    }
  };

  const handleManualPriceGuide = async (file: File | undefined) => {
    if (!file) return;
    setBusyMessage('Wczytywanie pliku cen...');
    const res = await importPriceGuideFromFile(file);
    setBusyMessage(null);
    if (res.ok) {
      setStatusBanner(`Zaktualizowano ceny z pliku (${res.value.pricedCount} / ${res.value.checkedCount})`);
    } else {
      setStatusBanner(res.error);
    }
    if (priceGuideInputRef.current) priceGuideInputRef.current.value = '';
  };

  const handleExportBackup = async () => {
    const res = await downloadBackup();
    if (res.ok) {
      onToast(`Wyeksportowano ${res.value} pozycji`);
    } else {
      setStatusBanner(res.error);
    }
  };

  const handleImportBackup = async (replaceExisting: boolean) => {
    const f = backupFile;
    setBackupFile(null);
    if (!f) return;
    setBusyMessage('Importowanie backupu...');
    const res = await importBackupFromFile(f, replaceExisting);
    setBusyMessage(null);
    if (res.ok) {
      onToast(`Zaimportowano ${res.value} pozycji`);
    } else {
      setStatusBanner(res.error);
    }
  };

  return (
    <div className="app-shell app-shell--settings">
      <header className="screen-header">
        <div style={{ display: 'flex', alignItems: 'center', gap: '12px' }}>
          <button type="button" className="icon-btn" onClick={onBack} aria-label="Wróć">
            <ArrowBackIcon size={20} />
          </button>
          <h1 className="screen-title">Ustawienia</h1>
        </div>
      </header>

      <div className="container" style={{ flex: 1 }}>
        {(busyMessage || statusBanner) && (
          <div
            className="vault-card"
            style={{
              marginBottom: '12px',
              borderColor: 'rgba(34, 211, 238, 0.45)',
              fontSize: '13px',
            }}
          >
            {busyMessage ?? statusBanner}
          </div>
        )}

        {/* Dynamic Language Section (>1 catalog language) */}
        {availableLanguages.size > 1 && (
          <>
            <div className="settings-section-title">Katalog</div>
            <div className="settings-card">
              <div className="settings-row">
                <span style={{ fontSize: '14px', fontWeight: 600 }}>Języki kart</span>
                <div style={{ display: 'flex', gap: '8px' }}>
                  {(['ENGLISH', 'JAPANESE'] as CardLanguage[]).map((l) => {
                    const active = enabledLangs.has(l);
                    return (
                      <button
                        key={l}
                        type="button"
                        className={`pill-btn${active ? ' active' : ''}`}
                        style={{
                          height: 34,
                          background: active ? '#ffffff' : 'transparent',
                          borderColor: active ? '#ffffff' : 'var(--border-strong)',
                        }}
                        onClick={() => toggleLanguage(l)}
                      >
                        {l === 'ENGLISH' ? 'EN' : 'JP'}
                      </button>
                    );
                  })}
                </div>
              </div>
            </div>
          </>
        )}

        {/* Wycena */}
        <div className="settings-section-title">Wycena</div>
        <div className="settings-card">
          <div className="settings-row">
            <span style={{ fontSize: '14px', fontWeight: 600 }}>Rodzaj ceny</span>
            <div style={{ display: 'flex', gap: '6px' }}>
              {(['TREND', 'AVG', 'LOW'] as CardmarketPriceType[]).map((t) => {
                const active = priceType === t;
                return (
                  <button
                    key={t}
                    type="button"
                    className={`pill-btn${active ? ' active' : ''}`}
                    style={{
                      height: 32,
                      padding: '0 10px',
                      fontSize: 12,
                      background: active ? '#ffffff' : 'transparent',
                      borderColor: active ? '#ffffff' : 'var(--border-strong)',
                    }}
                    onClick={() => setPriceMetricMode(t)}
                  >
                    {t === 'TREND' ? 'Trend' : t === 'AVG' ? 'Avg' : 'Low'}
                  </button>
                );
              })}
            </div>
          </div>

          <div className="settings-divider" />

          <div style={{ padding: '12px 16px', display: 'flex', flexDirection: 'column', gap: '8px' }}>
            <button
              type="button"
              className="pill-btn tonal"
              style={{ width: '100%', height: 42 }}
              disabled={Boolean(busyMessage) || priceSync.running}
              onClick={handleSyncPrices}
            >
              Aktualizuj ceny całej kolekcji
            </button>

            {priceSync.manualFileSuggested && (
              <button
                type="button"
                className="pill-btn"
                style={{ width: '100%', height: 40, background: 'transparent', borderColor: 'var(--border-strong)' }}
                onClick={() => priceGuideInputRef.current?.click()}
              >
                Wczytaj plik cen (price_guide_6.json)
              </button>
            )}

            <div className="tabular" style={{ fontSize: '12px', color: 'var(--text-muted)' }}>
              Ostatnia synchronizacja: {formatTimestamp(prefs.lastPriceSyncAtMillis)}
            </div>
          </div>
        </div>

        {/* Moduły i backup */}
        <div className="settings-section-title">Dane i backup</div>
        <div className="settings-card">
          <div style={{ padding: '14px 16px', display: 'flex', flexDirection: 'column', gap: '10px' }}>
            <button
              type="button"
              className="pill-btn tonal"
              style={{ width: '100%', height: 42 }}
              disabled={Boolean(busyMessage)}
              onClick={() => moduleInputRef.current?.click()}
            >
              Importuj moduł
            </button>

            <div style={{ display: 'flex', gap: '8px' }}>
              <button
                type="button"
                className="pill-btn"
                style={{ flex: 1, height: 40, background: 'transparent', borderColor: 'var(--border-strong)' }}
                onClick={handleExportBackup}
              >
                Eksport
              </button>
              <button
                type="button"
                className="pill-btn"
                style={{ flex: 1, height: 40, background: 'transparent', borderColor: 'var(--border-strong)' }}
                onClick={() => backupInputRef.current?.click()}
              >
                Import
              </button>
            </div>
          </div>

          {modules && modules.length > 0 && (
            <>
              <div className="settings-divider" />
              {modules.map((m, idx) => (
                <div key={m.moduleId}>
                  {idx > 0 && <div className="settings-divider" />}
                  <div className="settings-row">
                    <div>
                      <div style={{ fontSize: '14px', fontWeight: 600 }}>{m.eraLabel || m.moduleId}</div>
                      <div className="tabular" style={{ fontSize: '12px', color: 'var(--text-muted)' }}>
                        {m.setsCount} setów · {m.cardsCount} kart · {m.sealedCount} sealed
                      </div>
                    </div>
                    <button
                      type="button"
                      className="pill-btn danger"
                      style={{ height: 32, padding: '0 10px', fontSize: 12 }}
                      onClick={() => setModuleToDelete(m.moduleId)}
                    >
                      Usuń
                    </button>
                  </div>
                </div>
              ))}
            </>
          )}
        </div>

        {/* Zarządzanie danymi */}
        <div className="settings-section-title">Zarządzanie danymi</div>
        <div className="settings-card settings-card--danger">
          <button
            type="button"
            className="settings-row"
            style={{ color: 'var(--red)', fontSize: '14px', fontWeight: 600 }}
            onClick={() => setConfirmClear(true)}
          >
            Wyczyść lokalną kolekcję
          </button>
          <div className="settings-divider settings-divider--danger" />
          <button
            type="button"
            className="settings-row"
            style={{ color: 'var(--red)', fontSize: '14px', fontWeight: 600 }}
            onClick={() => setConfirmDeleteDb(true)}
          >
            Usuń bazę danych
          </button>
        </div>

        {/* Hidden file inputs */}
        <input
          ref={moduleInputRef}
          type="file"
          accept=".zip,application/zip"
          multiple
          style={{ display: 'none' }}
          onChange={(e) => handleModuleFiles((e.target as HTMLInputElement).files)}
        />
        <input
          ref={backupInputRef}
          type="file"
          accept=".json,application/json"
          style={{ display: 'none' }}
          onChange={(e) => {
            const f = (e.target as HTMLInputElement).files?.[0] ?? null;
            if (f) setBackupFile(f);
            if (backupInputRef.current) backupInputRef.current.value = '';
          }}
        />
        <input
          ref={priceGuideInputRef}
          type="file"
          accept=".json,application/json"
          style={{ display: 'none' }}
          onChange={(e) => handleManualPriceGuide((e.target as HTMLInputElement).files?.[0])}
        />
      </div>

      {/* Version in bottom-left corner */}
      <div
        className="tabular"
        style={{
          padding: '16px 20px 6px',
          fontSize: '12px',
          color: 'var(--text-muted)',
        }}
      >
        v{APP_VERSION}
      </div>

      {/* Black Dialogs */}
      {backupFile && (
        <div className="dialog-backdrop" onClick={() => setBackupFile(null)}>
          <div className="dialog-box" onClick={(e) => e.stopPropagation()}>
            <h3 style={{ margin: '0 0 8px', fontSize: '17px' }}>Import backupu</h3>
            <p style={{ margin: '0 0 16px', fontSize: '13px', color: 'var(--text-secondary)' }}>
              Czy połączyć z obecną kolekcją, czy zastąpić ją zawartością pliku?
            </p>
            <div style={{ display: 'flex', gap: '8px', justifyContent: 'flex-end' }}>
              <button type="button" className="pill-btn" onClick={() => setBackupFile(null)}>
                Anuluj
              </button>
              <button type="button" className="pill-btn danger" onClick={() => handleImportBackup(true)}>
                Zastąp
              </button>
              <button type="button" className="pill-btn tonal" onClick={() => handleImportBackup(false)}>
                Połącz
              </button>
            </div>
          </div>
        </div>
      )}

      {moduleToDelete && (
        <div className="dialog-backdrop" onClick={() => setModuleToDelete(null)}>
          <div className="dialog-box" onClick={(e) => e.stopPropagation()}>
            <h3 style={{ margin: '0 0 8px', fontSize: '17px' }}>Usunąć moduł {moduleToDelete}?</h3>
            <p style={{ margin: '0 0 16px', fontSize: '13px', color: 'var(--text-secondary)' }}>
              Usunie sety, karty, produkty Sealed oraz zdjęcia z tego modułu. Zapisane karty w kolekcji pozostaną.
            </p>
            <div style={{ display: 'flex', gap: '8px', justifyContent: 'flex-end' }}>
              <button type="button" className="pill-btn" onClick={() => setModuleToDelete(null)}>
                Anuluj
              </button>
              <button
                type="button"
                className="pill-btn danger"
                onClick={async () => {
                  const id = moduleToDelete;
                  setModuleToDelete(null);
                  await deleteModule(id);
                  onToast(`Usunięto moduł ${id}`);
                }}
              >
                Usuń
              </button>
            </div>
          </div>
        </div>
      )}

      {confirmClear && (
        <div className="dialog-backdrop" onClick={() => setConfirmClear(false)}>
          <div className="dialog-box" onClick={(e) => e.stopPropagation()}>
            <h3 style={{ margin: '0 0 8px', fontSize: '17px' }}>Wyczyścić kolekcję?</h3>
            <p style={{ margin: '0 0 16px', fontSize: '13px', color: 'var(--text-secondary)' }}>
              Wszystkie zapisane karty, produkty Sealed oraz historia wykresu zostaną usunięte.
            </p>
            <div style={{ display: 'flex', gap: '8px', justifyContent: 'flex-end' }}>
              <button type="button" className="pill-btn" onClick={() => setConfirmClear(false)}>
                Anuluj
              </button>
              <button
                type="button"
                className="pill-btn danger"
                onClick={async () => {
                  setConfirmClear(false);
                  await clearCollection();
                  onToast('Wyczyszczono kolekcję');
                }}
              >
                Wyczyść
              </button>
            </div>
          </div>
        </div>
      )}

      {confirmDeleteDb && (
        <div className="dialog-backdrop" onClick={() => setConfirmDeleteDb(false)}>
          <div className="dialog-box" onClick={(e) => e.stopPropagation()}>
            <h3 style={{ margin: '0 0 8px', fontSize: '17px' }}>Usunąć bazę danych?</h3>
            <p style={{ margin: '0 0 16px', fontSize: '13px', color: 'var(--text-secondary)' }}>
              Usunie wszystkie zaimportowane moduły, zdjęcia oraz kolekcję.
            </p>
            <div style={{ display: 'flex', gap: '8px', justifyContent: 'flex-end' }}>
              <button type="button" className="pill-btn" onClick={() => setConfirmDeleteDb(false)}>
                Anuluj
              </button>
              <button
                type="button"
                className="pill-btn danger"
                onClick={async () => {
                  setConfirmDeleteDb(false);
                  await deleteLocalDatabase();
                  onToast('Usunięto bazę danych');
                }}
              >
                Usuń
              </button>
            </div>
          </div>
        </div>
      )}
    </div>
  );
}
