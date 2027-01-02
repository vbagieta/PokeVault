import React, { useEffect, useRef, useState } from 'react';
import type {
  CardmarketPriceType,
  ChartRange,
  CollectionCardsSort,
  CollectionSealedSort,
  DisplayCurrency,
  MarketPriceSource,
  RemoteEraDto,
  SetCardsSort,
  SetSealedSort,
  VaultPrefs,
} from '../domain/types';
import { formatBytes, formatInt, formatRate4Pln, formatTimestamp } from '../utils/formatters';
import { fetchRemoteCatalog } from '../services/remoteClients';
import {
  clearCollection,
  deleteModule,
  downloadAndInstallRemoteEra,
  exportBackupJson,
  exportCustomImagesZip,
  importBackupJson,
  importCustomImagesZip,
  importModuleZipBuffer,
  syncCardmarketPrices,
} from '../services/repository';
import { CUSTOM_MODULE_PACK_GUIDE_MD } from '../services/moduleGuide';
import { countAndSizeCustomImages } from '../utils/media';
import {
  IconBack,
  IconChevronDown,
  IconChevronRight,
  IconChevronUp,
  IconCloud,
  IconCode,
  IconDollar,
  IconDownload,
  IconPlus,
  IconRefresh,
  IconSliders,
  IconTrash,
  IconUpload,
} from '../components/Icons';

type SubPage = 'ROOT' | 'SORTING' | 'PRICING' | 'APPEARANCE' | 'DATA' | 'MODULES' | 'DEV';

interface SettingsScreenProps {
  prefs: VaultPrefs;
  setsCount: number;
  cardsCount: number;
  sealedCount: number;
  initialSubPage?: SubPage;
  onUpdatePrefs: (patch: Partial<VaultPrefs>) => Promise<void>;
  onDataChanged: () => Promise<void>;
  onMediaChanged: () => void;
  onToast: (msg: string, isError?: boolean) => void;
  onClose: () => void;
}

export const SettingsScreen: React.FC<SettingsScreenProps> = ({
  prefs,
  setsCount,
  cardsCount,
  sealedCount,
  initialSubPage = 'ROOT',
  onUpdatePrefs,
  onDataChanged,
  onMediaChanged,
  onToast,
  onClose,
}) => {
  const [sub, setSub] = useState<SubPage>(initialSubPage);
  const [busy, setBusy] = useState(false);
  const [statusMsg, setStatusMsg] = useState<string | null>(null);
  const [backupExpanded, setBackupExpanded] = useState(false);
  const [imagesExpanded, setImagesExpanded] = useState(false);
  const [modulesExpanded, setModulesExpanded] = useState(false);
  const [versionTaps, setVersionTaps] = useState(0);
  const [customImgInfo, setCustomImgInfo] = useState<{ count: number; bytes: number }>({ count: 0, bytes: 0 });
  const [showClearConfirm, setShowClearConfirm] = useState(false);

  // Remote modules state
  const [remoteEras, setRemoteEras] = useState<RemoteEraDto[]>([]);
  const [loadingCatalog, setLoadingCatalog] = useState(false);
  const [catalogError, setCatalogError] = useState<string | null>(null);
  const [downloadingEraId, setDownloadingEraId] = useState<string | null>(null);
  const [downloadPct, setDownloadPct] = useState(0);
  const [downloadText, setDownloadText] = useState<string | null>(null);

  const importJsonRef = useRef<HTMLInputElement | null>(null);
  const importZipModuleRef = useRef<HTMLInputElement | null>(null);
  const importImagesZipRef = useRef<HTMLInputElement | null>(null);
  const [importReplaceMode, setImportReplaceMode] = useState(false);
  const [showImportChoice, setShowImportChoice] = useState(false);
  const [isDesktop, setIsDesktop] = useState(() =>
    typeof window !== 'undefined' ? window.innerWidth >= 900 : false
  );
  useEffect(() => {
    const onResize = () => setIsDesktop(window.innerWidth >= 900);
    window.addEventListener('resize', onResize);
    return () => window.removeEventListener('resize', onResize);
  }, []);
  const effectiveSub: SubPage = isDesktop && sub === 'ROOT' ? 'PRICING' : sub;

  useEffect(() => {
    void countAndSizeCustomImages().then(setCustomImgInfo);
  }, [sub, busy]);

  useEffect(() => {
    if (effectiveSub === 'MODULES' && remoteEras.length === 0 && !loadingCatalog) {
      void loadCatalog();
    }
  }, [effectiveSub]);

  const loadCatalog = async () => {
    setLoadingCatalog(true);
    setCatalogError(null);
    try {
      const cat = await fetchRemoteCatalog();
      setRemoteEras(cat.eras ?? []);
    } catch (e) {
      setCatalogError(e instanceof Error ? e.message : 'Nie udało się pobrać manifestu modułów.');
    } finally {
      setLoadingCatalog(false);
    }
  };

  const triggerDownloadFile = (blob: Blob, filename: string) => {
    const url = URL.createObjectURL(blob);
    const a = document.createElement('a');
    a.href = url;
    a.download = filename;
    document.body.appendChild(a);
    a.click();
    a.remove();
    URL.revokeObjectURL(url);
  };

  const dateStamp = () => new Date().toISOString().slice(0, 10).replace(/-/g, '');

  const handleSyncPrices = async () => {
    setBusy(true);
    setStatusMsg('Synchronizacja cen Cardmarket i kursów NBP…');
    try {
      const res = await syncCardmarketPrices((msg) => setStatusMsg(msg));
      await onDataChanged();
      const msg = `Zaktualizowano ceny: ${formatInt(res.updatedCards)} kart, ${formatInt(res.updatedSealed)} produktów (EUR ${formatRate4Pln(res.eurPln)}).`;
      setStatusMsg(msg);
      onToast(msg);
    } catch (e) {
      const err = e instanceof Error ? e.message : 'Błąd aktualizacji cen.';
      setStatusMsg(err);
      onToast(err, true);
    } finally {
      setBusy(false);
    }
  };

  const handleInstallEra = async (era: RemoteEraDto) => {
    if (downloadingEraId) return;
    setDownloadingEraId(era.id);
    setDownloadPct(0);
    setDownloadText(`Przygotowywanie ${era.name}…`);
    try {
      await downloadAndInstallRemoteEra(era.parts, era.name, (pct, text) => {
        setDownloadPct(pct);
        setDownloadText(text);
      });
      await onDataChanged();
      onMediaChanged();
      onToast(`Zainstalowano erę: ${era.name}.`);
    } catch (e) {
      onToast(e instanceof Error ? e.message : 'Błąd instalacji modułu.', true);
    } finally {
      setDownloadingEraId(null);
      setDownloadText(null);
      setDownloadPct(0);
    }
  };

  const handleDeleteEra = async (era: RemoteEraDto) => {
    setBusy(true);
    try {
      for (const p of era.parts) await deleteModule(p.id);
      await onDataChanged();
      onMediaChanged();
      onToast(`Usunięto erę: ${era.name}.`);
    } finally {
      setBusy(false);
    }
  };

  const handleExportJson = async () => {
    setBusy(true);
    try {
      const { json, count } = await exportBackupJson();
      triggerDownloadFile(new Blob([json], { type: 'application/json' }), `pokevault_backup_${dateStamp()}.json`);
      onToast(`Wyeksportowano ${formatInt(count)} pozycji do JSON.`);
    } catch (e) {
      onToast(e instanceof Error ? e.message : 'Błąd eksportu JSON.', true);
    } finally {
      setBusy(false);
    }
  };

  const handleImportJson = async (file: File) => {
    setBusy(true);
    try {
      const text = await file.text();
      const count = await importBackupJson(text, importReplaceMode);
      await onDataChanged();
      onToast(`Zaimportowano ${formatInt(count)} pozycji z kopii JSON.`);
    } catch (e) {
      onToast(e instanceof Error ? e.message : 'Błąd importu backupu JSON.', true);
    } finally {
      setBusy(false);
    }
  };

  const handleExportImagesZip = async () => {
    setBusy(true);
    try {
      const { blob, count } = await exportCustomImagesZip();
      if (count === 0) {
        onToast('Brak własnych obrazków do eksportu.');
      } else {
        triggerDownloadFile(blob, `pokevault_images_${dateStamp()}.zip`);
        onToast(`Wyeksportowano ${formatInt(count)} obrazków do ZIP.`);
      }
    } catch (e) {
      onToast(e instanceof Error ? e.message : 'Błąd eksportu obrazków ZIP.', true);
    } finally {
      setBusy(false);
    }
  };

  const handleImportImagesZip = async (file: File) => {
    setBusy(true);
    try {
      const count = await importCustomImagesZip(await file.arrayBuffer());
      onMediaChanged();
      setCustomImgInfo(await countAndSizeCustomImages());
      onToast(`Zaimportowano ${formatInt(count)} obrazków z archiwum ZIP.`);
    } catch (e) {
      onToast(e instanceof Error ? e.message : 'Błąd importu obrazków ZIP.', true);
    } finally {
      setBusy(false);
    }
  };

  const handleImportLocalModuleZip = async (files: FileList) => {
    setBusy(true);
    let ok = 0;
    for (const file of Array.from(files)) {
      try {
        setStatusMsg(`Importowanie ${file.name}…`);
        await importModuleZipBuffer(await file.arrayBuffer());
        ok++;
      } catch (e) {
        onToast(`Błąd ${file.name}: ${e instanceof Error ? e.message : 'nieznany'}`, true);
      }
    }
    await onDataChanged();
    onMediaChanged();
    setStatusMsg(null);
    if (ok > 0) onToast(`Zaimportowano ${ok} moduł(ów) ZIP.`);
    setBusy(false);
  };

  const subTitles: Record<SubPage, string> = {
    ROOT: 'Ustawienia',
    SORTING: 'Sortowanie',
    PRICING: 'Wycena',
    APPEARANCE: 'Wygląd',
    DATA: 'Dane i backup',
    MODULES: 'Pobierane moduły',
    DEV: 'Ustawienia dewelopera',
  };

  const desktopNavItems: Array<{ id: SubPage; label: string; icon: React.ReactNode }> = [
    { id: 'SORTING', label: 'Sortowanie', icon: <IconSliders size={17} /> },
    { id: 'PRICING', label: 'Wycena', icon: <IconDollar size={17} /> },
    { id: 'APPEARANCE', label: 'Wygląd', icon: <IconRefresh size={17} /> },
    { id: 'DATA', label: 'Dane i backup', icon: <IconCloud size={17} /> },
    { id: 'MODULES', label: 'Pobierane moduły', icon: <IconDownload size={17} /> },
    ...(prefs.developerModeEnabled
      ? [{ id: 'DEV' as SubPage, label: 'Deweloper', icon: <IconCode size={17} /> }]
      : []),
  ];

  return (
    <div className="page-container settings-page-container" style={{ maxWidth: 760 }}>
      <input ref={importJsonRef} type="file" accept="application/json,.json" hidden onChange={(e) => {
        const f = e.target.files?.[0];
        e.target.value = '';
        if (f) void handleImportJson(f);
      }} />
      <input ref={importZipModuleRef} type="file" accept=".zip,application/zip" multiple hidden onChange={(e) => {
        if (e.target.files?.length) void handleImportLocalModuleZip(e.target.files);
        e.target.value = '';
      }} />
      <input ref={importImagesZipRef} type="file" accept=".zip,application/zip" hidden onChange={(e) => {
        const f = e.target.files?.[0];
        e.target.value = '';
        if (f) void handleImportImagesZip(f);
      }} />

      <header className="page-header">
        <div style={{ display: 'flex', alignItems: 'center', gap: 10 }}>
          <button
            className="icon-circle-btn sm"
            onClick={() => (isDesktop || sub === 'ROOT' ? onClose() : sub === 'MODULES' ? setSub('DATA') : setSub('ROOT'))}
            aria-label="Wróć"
          >
            <IconBack size={18} />
          </button>
          <h1 className="page-title" style={{ fontSize: 22 }}>
            {isDesktop ? `Ustawienia — ${subTitles[effectiveSub]}` : subTitles[sub]}
          </h1>
        </div>
      </header>

      {statusMsg && (
        <div className="surface-card" style={{ padding: '12px 16px', marginBottom: 14, fontSize: 13, color: 'var(--text-secondary)' }}>
          {statusMsg}
        </div>
      )}

      <div className="settings-desktop-shell">
        <nav className="settings-desktop-nav" aria-label="Sekcje ustawień">
          {desktopNavItems.map((item) => (
            <button
              key={item.id}
              className={`settings-nav-item ${effectiveSub === item.id ? 'active' : ''}`}
              onClick={() => setSub(item.id)}
            >
              {item.icon}
              <span>{item.label}</span>
            </button>
          ))}
          <button
            className="settings-desktop-version"
            onClick={() => {
              const next = versionTaps + 1;
              if (next >= 7) {
                setVersionTaps(0);
                void onUpdatePrefs({ developerModeEnabled: !prefs.developerModeEnabled });
                onToast(!prefs.developerModeEnabled ? 'Ustawienia dewelopera włączone.' : 'Ustawienia dewelopera wyłączone.');
              } else {
                setVersionTaps(next);
              }
            }}
          >
            PokéVault Web v1.0.6
          </button>
        </nav>

        <div className="settings-desktop-content">
      {/* ROOT (Mobile only) */}
      {effectiveSub === 'ROOT' && (
        <div className="settings-mobile-only" style={{ display: 'flex', flexDirection: 'column', gap: 14 }}>
          <div className="settings-group">
            <button className="settings-row" onClick={() => setSub('SORTING')}>
              <IconSliders size={19} />
              <div className="settings-row-body">
                <div className="settings-row-title">Sortowanie</div>
                <div className="settings-row-sub">Domyślna kolejność kart i produktów.</div>
              </div>
              <IconChevronRight size={18} className="muted-text" />
            </button>
            <div className="settings-divider" />
            <button className="settings-row" onClick={() => setSub('PRICING')}>
              <IconDollar size={19} />
              <div className="settings-row-body">
                <div className="settings-row-title">Wycena</div>
                <div className="settings-row-sub">Cardmarket / TCGplayer, PLN / EUR, kursy NBP.</div>
              </div>
              <IconChevronRight size={18} className="muted-text" />
            </button>
            <div className="settings-divider" />
            <button className="settings-row" onClick={() => setSub('APPEARANCE')}>
              <IconRefresh size={19} />
              <div className="settings-row-body">
                <div className="settings-row-title">Wygląd</div>
                <div className="settings-row-sub">Kolumny siatki, zakres trendu i efekt 3D kart.</div>
              </div>
              <IconChevronRight size={18} className="muted-text" />
            </button>
            <div className="settings-divider" />
            <button className="settings-row" onClick={() => setSub('DATA')}>
              <IconCloud size={19} />
              <div className="settings-row-body">
                <div className="settings-row-title">Dane i backup</div>
                <div className="settings-row-sub">Moduły, kopia zapasowa JSON i własne obrazki (ZIP).</div>
              </div>
              <IconChevronRight size={18} className="muted-text" />
            </button>
          </div>

          {prefs.developerModeEnabled && (
            <div className="settings-group">
              <button className="settings-row" onClick={() => setSub('DEV')}>
                <IconCode size={19} />
                <div className="settings-row-body">
                  <div className="settings-row-title">Ustawienia dewelopera</div>
                  <div className="settings-row-sub">Tryb demo, statystyki bazy i wytyczne paczek (.md).</div>
                </div>
                <IconChevronRight size={18} className="muted-text" />
              </button>
            </div>
          )}

          <button
            onClick={() => {
              const next = versionTaps + 1;
              if (next >= 7) {
                setVersionTaps(0);
                void onUpdatePrefs({ developerModeEnabled: !prefs.developerModeEnabled });
                onToast(!prefs.developerModeEnabled ? 'Ustawienia dewelopera włączone.' : 'Ustawienia dewelopera wyłączone.');
              } else {
                setVersionTaps(next);
              }
            }}
            style={{
              alignSelf: 'center',
              marginTop: 12,
              fontSize: 12,
              color: 'var(--text-muted)',
              padding: '6px 14px',
            }}
          >
            PokéVault Web v1.0.6
          </button>
        </div>
      )}

      {/* SORTING */}
      {effectiveSub === 'SORTING' && (
        <div className="settings-group" style={{ padding: 16, display: 'flex', flexDirection: 'column', gap: 14 }}>
          <div>
            <label className="field-label">Domyślne sortowanie kart w kolekcji</label>
            <select
              className="field-select"
              value={prefs.defaultCollectionSort}
              onChange={(e) => onUpdatePrefs({ defaultCollectionSort: e.target.value as CollectionCardsSort })}
            >
              <option value="DEFAULT">Ostatnio dodane</option>
              <option value="PRICE_DESC">Cena ↓</option>
              <option value="PRICE_ASC">Cena ↑</option>
              <option value="TREND_DESC">Trend ↑</option>
              <option value="TREND_ASC">Trend ↓</option>
              <option value="RARITY_DESC">Rzadkość ↓</option>
              <option value="RARITY_ASC">Rzadkość ↑</option>
              <option value="NUMBER">Numer karty</option>
            </select>
          </div>
          <div>
            <label className="field-label">Domyślne sortowanie produktów w kolekcji</label>
            <select
              className="field-select"
              value={prefs.defaultCollectionSealedSort}
              onChange={(e) => onUpdatePrefs({ defaultCollectionSealedSort: e.target.value as CollectionSealedSort })}
            >
              <option value="DEFAULT">Ostatnio dodane</option>
              <option value="PRICE_DESC">Cena ↓</option>
              <option value="PRICE_ASC">Cena ↑</option>
              <option value="TREND_DESC">Trend ↑</option>
              <option value="TREND_ASC">Trend ↓</option>
            </select>
          </div>
          <div>
            <label className="field-label">Domyślne sortowanie kart w secie</label>
            <select
              className="field-select"
              value={prefs.defaultSetCardsSort}
              onChange={(e) => onUpdatePrefs({ defaultSetCardsSort: e.target.value as SetCardsSort })}
            >
              <option value="NUMBER">Numer karty</option>
              <option value="PRICE_DESC">Cena ↓</option>
              <option value="PRICE_ASC">Cena ↑</option>
              <option value="TREND_DESC">Trend ↑</option>
              <option value="TREND_ASC">Trend ↓</option>
              <option value="RARITY_DESC">Rzadkość ↓</option>
              <option value="RARITY_ASC">Rzadkość ↑</option>
            </select>
          </div>
          <div>
            <label className="field-label">Domyślne sortowanie produktów w secie</label>
            <select
              className="field-select"
              value={prefs.defaultSetSealedSort}
              onChange={(e) => onUpdatePrefs({ defaultSetSealedSort: e.target.value as SetSealedSort })}
            >
              <option value="DEFAULT">Domyślnie</option>
              <option value="PRICE_DESC">Cena ↓</option>
              <option value="PRICE_ASC">Cena ↑</option>
              <option value="TREND_DESC">Trend ↑</option>
              <option value="TREND_ASC">Trend ↓</option>
            </select>
          </div>
        </div>
      )}

      {/* PRICING */}
      {effectiveSub === 'PRICING' && (
        <div style={{ display: 'flex', flexDirection: 'column', gap: 14 }}>
          <div className="settings-group" style={{ padding: 16, display: 'flex', flexDirection: 'column', gap: 14 }}>
            <div>
              <label className="field-label">Waluta wyświetlania</label>
              <div className="segmented">
                {(['PLN', 'EUR'] as DisplayCurrency[]).map((cur) => (
                  <button
                    key={cur}
                    className={`segmented-btn ${prefs.displayCurrency === cur ? 'active' : ''}`}
                    onClick={() => onUpdatePrefs({ displayCurrency: cur })}
                  >
                    {cur === 'PLN' ? 'PLN (zł)' : 'EUR (€)'}
                  </button>
                ))}
              </div>
            </div>

            <div>
              <label className="field-label">Źródło cen</label>
              <div className="segmented">
                {(['CARDMARKET', 'TCGPLAYER'] as MarketPriceSource[]).map((src) => (
                  <button
                    key={src}
                    className={`segmented-btn ${prefs.priceSourceMode === src ? 'active' : ''}`}
                    onClick={() => onUpdatePrefs({ priceSourceMode: src })}
                  >
                    {src === 'CARDMARKET' ? 'Cardmarket' : 'TCGplayer'}
                  </button>
                ))}
              </div>
              {prefs.priceSourceMode === 'TCGPLAYER' && (
                <div style={{ fontSize: 12, color: 'var(--text-muted)', marginTop: 6 }}>
                  Uwaga: w przeglądarce bezpośrednie pobieranie cen z TCGCSV/TCGplayer jest ograniczane przez CORS; wartości już zapisane (np. z backupu) działają bez zmian.
                </div>
              )}
            </div>

            <div>
              <label className="field-label">Tryb ceny</label>
              <div className="segmented">
                {(['AVG', 'LOW'] as CardmarketPriceType[]).map((m) => (
                  <button
                    key={m}
                    className={`segmented-btn ${prefs.priceMetricMode === m ? 'active' : ''}`}
                    onClick={() => onUpdatePrefs({ priceMetricMode: m })}
                  >
                    {m === 'AVG' ? 'Średnia (AVG)' : 'Najniższa (LOW)'}
                  </button>
                ))}
              </div>
            </div>

            <div className="tnum" style={{ fontSize: 12.5, color: 'var(--text-secondary)', display: 'flex', flexDirection: 'column', gap: 4 }}>
              <div>Kurs EUR/PLN: <strong>{formatRate4Pln(prefs.eurPlnRate)}</strong>{prefs.eurPlnRateDate ? ` (${prefs.eurPlnRateDate})` : ''}</div>
              <div>Kurs USD/PLN: <strong>{formatRate4Pln(prefs.usdPlnRate)}</strong>{prefs.usdPlnRateDate ? ` (${prefs.usdPlnRateDate})` : ''}</div>
              <div>Ostatnia synchronizacja: {formatTimestamp(prefs.lastPriceSyncAtMillis)}</div>
            </div>

            <button className="btn-primary" disabled={busy} onClick={handleSyncPrices}>
              <IconRefresh size={16} />
              <span>{busy ? 'Aktualizowanie…' : 'Aktualizuj ceny teraz'}</span>
            </button>
          </div>
        </div>
      )}

      {/* APPEARANCE */}
      {effectiveSub === 'APPEARANCE' && (
        <div className="settings-group" style={{ padding: 16, display: 'flex', flexDirection: 'column', gap: 16 }}>
          <div>
            <label className="field-label">Kolumny siatki na telefonie</label>
            <div className="segmented">
              {[2, 3].map((cols) => (
                <button
                  key={cols}
                  className={`segmented-btn ${prefs.defaultGridColumns === cols ? 'active' : ''}`}
                  onClick={() => onUpdatePrefs({ defaultGridColumns: cols })}
                >
                  {cols} kolumny
                </button>
              ))}
            </div>
          </div>

          <div>
            <label className="field-label">Domyślny zakres trendu na kafelkach</label>
            <div className="segmented">
              {([
                { v: 'D7', l: '7D' },
                { v: 'D30', l: '1M' },
                { v: 'D90', l: '3M' },
                { v: 'ALL', l: 'MAX' },
              ] as Array<{ v: ChartRange; l: string }>).map((r) => (
                <button
                  key={r.v}
                  className={`segmented-btn ${prefs.cardTrendRange === r.v ? 'active' : ''}`}
                  onClick={() => onUpdatePrefs({ cardTrendRange: r.v })}
                >
                  {r.l}
                </button>
              ))}
            </div>
          </div>

          <div style={{ display: 'flex', alignItems: 'center', justifyContent: 'space-between', gap: 12 }}>
            <div>
              <div className="settings-row-title">Efekt 3D kart na podglądzie</div>
              <div className="settings-row-sub">Przechylanie karty myszką lub dotykiem i połysk Holo.</div>
            </div>
            <button
              className={`toggle ${prefs.gyroCardTiltEnabled ? 'on' : ''}`}
              onClick={() => onUpdatePrefs({ gyroCardTiltEnabled: !prefs.gyroCardTiltEnabled })}
              aria-label="Przełącz efekt 3D"
            />
          </div>
        </div>
      )}

      {/* DATA & BACKUP */}
      {effectiveSub === 'DATA' && (
        <div style={{ display: 'flex', flexDirection: 'column', gap: 8 }}>
          <div className="settings-section-title">Katalogi kart</div>
          <div className="settings-group">
            <div className="settings-row" style={{ gap: 10 }}>
              <button className="btn-primary" style={{ flex: 1 }} onClick={() => setSub('MODULES')}>
                <IconDownload size={16} />
                <span>Instaluj katalogi kart</span>
              </button>
              <button
                className="icon-circle-btn"
                title="Importuj lokalny moduł .zip"
                onClick={() => importZipModuleRef.current?.click()}
              >
                <IconPlus size={19} />
              </button>
            </div>

            {prefs.installedModules.length > 0 && (
              <>
                <div className="settings-divider" />
                <button className="settings-row" onClick={() => setModulesExpanded((v) => !v)}>
                  <div className="settings-row-body">
                    <div className="settings-row-title">Zainstalowane moduły ({prefs.installedModules.length})</div>
                    <div className="settings-row-sub tnum">
                      {formatInt(setsCount)} setów · {formatInt(cardsCount)} kart · {formatInt(sealedCount)} produktów
                    </div>
                  </div>
                  {modulesExpanded ? <IconChevronUp size={18} /> : <IconChevronDown size={18} />}
                </button>
                {modulesExpanded &&
                  prefs.installedModules.map((m) => (
                    <div key={m.moduleId} className="settings-row" style={{ paddingTop: 6, paddingBottom: 10 }}>
                      <div className="settings-row-body">
                        <div style={{ fontSize: 13.5, fontWeight: 600 }}>{m.moduleId} ({m.eraLabel})</div>
                        <div style={{ fontSize: 12, color: 'var(--text-muted)' }}>
                          {formatInt(m.setsCount)} setów · {formatInt(m.cardsCount)} kart · {formatInt(m.sealedCount)} sealed
                        </div>
                      </div>
                      <button
                        className="icon-circle-btn sm"
                        style={{ color: 'var(--loss)' }}
                        disabled={busy}
                        onClick={async () => {
                          setBusy(true);
                          await deleteModule(m.moduleId);
                          await onDataChanged();
                          onMediaChanged();
                          onToast(`Usunięto moduł ${m.moduleId}.`);
                          setBusy(false);
                        }}
                      >
                        <IconTrash size={15} />
                      </button>
                    </div>
                  ))}
              </>
            )}
          </div>

          <div className="settings-section-title">Backup</div>
          <div className="settings-group">
            <button className="settings-row" onClick={() => setBackupExpanded((v) => !v)}>
              <IconCloud size={19} />
              <div className="settings-row-body">
                <div className="settings-row-title">Kopia zapasowa (JSON)</div>
                <div className="settings-row-sub">Kompatybilna 1:1 z aplikacją Android PokéVault.</div>
              </div>
              {backupExpanded ? <IconChevronUp size={18} /> : <IconChevronDown size={18} />}
            </button>
            {backupExpanded && (
              <div style={{ display: 'flex', gap: 8, padding: '0 16px 14px' }}>
                <button className="btn-secondary" style={{ flex: 1 }} disabled={busy} onClick={handleExportJson}>
                  <IconUpload size={15} />
                  <span>Eksport</span>
                </button>
                <button className="btn-secondary" style={{ flex: 1 }} disabled={busy} onClick={() => setShowImportChoice(true)}>
                  <IconDownload size={15} />
                  <span>Import</span>
                </button>
              </div>
            )}

            <div className="settings-divider" />

            <button className="settings-row" onClick={() => setImagesExpanded((v) => !v)}>
              <IconCloud size={19} />
              <div className="settings-row-body">
                <div className="settings-row-title">Własne obrazki (ZIP)</div>
                <div className="settings-row-sub tnum">
                  Zapisano lokalnie: {customImgInfo.count} zdjęć ({formatBytes(customImgInfo.bytes)}).
                </div>
              </div>
              {imagesExpanded ? <IconChevronUp size={18} /> : <IconChevronDown size={18} />}
            </button>
            {imagesExpanded && (
              <div style={{ display: 'flex', gap: 8, padding: '0 16px 14px' }}>
                <button
                  className="btn-secondary"
                  style={{ flex: 1 }}
                  disabled={busy || customImgInfo.count === 0}
                  onClick={handleExportImagesZip}
                >
                  <IconUpload size={15} />
                  <span>Eksport</span>
                </button>
                <button
                  className="btn-secondary"
                  style={{ flex: 1 }}
                  disabled={busy}
                  onClick={() => importImagesZipRef.current?.click()}
                >
                  <IconDownload size={15} />
                  <span>Import</span>
                </button>
              </div>
            )}
          </div>

          <div className="settings-section-title">Zarządzanie danymi</div>
          <div className="settings-group danger">
            <button className="settings-row" onClick={() => setShowClearConfirm(true)}>
              <IconTrash size={19} />
              <div className="settings-row-body">
                <div className="settings-row-title" style={{ color: 'var(--loss)' }}>Wyczyść lokalną kolekcję</div>
                <div className="settings-row-sub">Usuwa wszystkie dodane karty i produkty z kolekcji.</div>
              </div>
            </button>
          </div>
        </div>
      )}

      {/* REMOTE MODULES */}
      {effectiveSub === 'MODULES' && (
        <div style={{ display: 'flex', flexDirection: 'column', gap: 12 }}>
          <div style={{ display: 'flex', justifyContent: 'space-between', alignItems: 'center' }}>
            <span style={{ fontSize: 12.5, color: 'var(--text-secondary)' }}>
              Źródło: pokevault-assets (GitHub Pages)
            </span>
            <button className="btn-secondary" style={{ height: 34, fontSize: 12 }} disabled={loadingCatalog} onClick={loadCatalog}>
              <IconRefresh size={14} />
              <span>Odśwież</span>
            </button>
          </div>

          {downloadText && (
            <div className="surface-card" style={{ padding: 14, display: 'flex', flexDirection: 'column', gap: 8 }}>
              <div style={{ fontSize: 13, fontWeight: 600 }}>{downloadText}</div>
              <div className="progress-track">
                <div className="progress-fill" style={{ width: `${downloadPct}%` }} />
              </div>
            </div>
          )}

          {catalogError && (
            <div className="surface-card" style={{ padding: 14, color: 'var(--loss)', fontSize: 13 }}>{catalogError}</div>
          )}

          {loadingCatalog ? (
            <div style={{ textAlign: 'center', padding: 32, color: 'var(--text-muted)' }}>Ładowanie katalogu modułów…</div>
          ) : (
            <div style={{ display: 'flex', flexDirection: 'column', gap: 10 }}>
              {remoteEras.map((era) => {
                const installedIds = new Set(prefs.installedModules.map((m) => m.moduleId.toUpperCase()));
                const isInstalled = era.parts.every((p) => installedIds.has(p.id.toUpperCase()));
                const isDownloading = downloadingEraId === era.id;
                return (
                  <div key={era.id} className="settings-group" style={{ padding: 14, display: 'flex', alignItems: 'center', gap: 12 }}>
                    <div style={{ flex: 1, minWidth: 0 }}>
                      <div style={{ fontSize: 15, fontWeight: 600 }}>{era.name}</div>
                      <div className="tnum" style={{ fontSize: 12, color: 'var(--text-secondary)', marginTop: 2 }}>
                        {era.language.toUpperCase()} · {formatInt(era.setsCount)} setów · {formatInt(era.cardsTotal)} kart · {formatBytes(era.totalSizeBytes)}
                      </div>
                    </div>
                    {isInstalled ? (
                      <button
                        className="btn-danger"
                        style={{ height: 36 }}
                        disabled={busy || !!downloadingEraId}
                        onClick={() => handleDeleteEra(era)}
                      >
                        Usuń
                      </button>
                    ) : (
                      <button
                        className="btn-primary"
                        style={{ height: 36, fontSize: 13 }}
                        disabled={!!downloadingEraId}
                        onClick={() => handleInstallEra(era)}
                      >
                        {isDownloading ? `${downloadPct}%` : 'Pobierz'}
                      </button>
                    )}
                  </div>
                );
              })}
            </div>
          )}
        </div>
      )}

      {/* DEVELOPER SETTINGS */}
      {effectiveSub === 'DEV' && (
        <div style={{ display: 'flex', flexDirection: 'column', gap: 12 }}>
          <div className="settings-group" style={{ padding: 16, display: 'flex', flexDirection: 'column', gap: 14 }}>
            <div style={{ display: 'flex', alignItems: 'center', justifyContent: 'space-between', gap: 12 }}>
              <div>
                <div className="settings-row-title">Tryb demonstracyjny</div>
                <div className="settings-row-sub">Generuje przykładowe wykresy do podglądu UI.</div>
              </div>
              <button
                className={`toggle ${prefs.demoModeEnabled ? 'on' : ''}`}
                onClick={() => onUpdatePrefs({ demoModeEnabled: !prefs.demoModeEnabled })}
              />
            </div>

            <div className="settings-divider" style={{ margin: 0 }} />

            <div className="tnum" style={{ fontSize: 12.5, color: 'var(--text-secondary)', display: 'flex', flexDirection: 'column', gap: 4 }}>
              <div>Sety w IndexedDB: <strong>{formatInt(setsCount)}</strong></div>
              <div>Karty w IndexedDB: <strong>{formatInt(cardsCount)}</strong></div>
              <div>Produkty sealed w IndexedDB: <strong>{formatInt(sealedCount)}</strong></div>
              <div>Zainstalowane moduły: <strong>{prefs.installedModules.length}</strong></div>
            </div>

            <button
              className="btn-secondary"
              onClick={() => {
                triggerDownloadFile(
                  new Blob([CUSTOM_MODULE_PACK_GUIDE_MD], { type: 'text/markdown;charset=utf-8' }),
                  'PokeVault_Wytyczne_Paczek_Kart.md'
                );
                onToast('Zapisano wytyczne tworzenia paczek kart (.md).');
              }}
            >
              <IconDownload size={16} />
              <span>Pobierz wytyczne tworzenia paczek (.md)</span>
            </button>
          </div>
        </div>
      )}

        </div>
      </div>

      {/* Import JSON Choice Modal */}
      {showImportChoice && (
        <div className="modal-backdrop" onClick={() => setShowImportChoice(false)}>
          <div className="dialog-card" onClick={(e) => e.stopPropagation()}>
            <h3 style={{ margin: 0, fontSize: 18 }}>Import backupu</h3>
            <div style={{ fontSize: 13.5, color: 'var(--text-secondary)' }}>Wybierz sposób zaimportowania kolekcji:</div>
            <div style={{ display: 'flex', justifyContent: 'flex-end', gap: 8, flexWrap: 'wrap' }}>
              <button className="btn-secondary" onClick={() => setShowImportChoice(false)}>Anuluj</button>
              <button
                className="btn-secondary"
                onClick={() => {
                  setImportReplaceMode(false);
                  setShowImportChoice(false);
                  importJsonRef.current?.click();
                }}
              >
                Połącz
              </button>
              <button
                className="btn-primary"
                style={{ height: 42 }}
                onClick={() => {
                  setImportReplaceMode(true);
                  setShowImportChoice(false);
                  importJsonRef.current?.click();
                }}
              >
                Zastąp
              </button>
            </div>
          </div>
        </div>
      )}

      {/* Clear Collection Modal */}
      {showClearConfirm && (
        <div className="modal-backdrop" onClick={() => setShowClearConfirm(false)}>
          <div className="dialog-card" onClick={(e) => e.stopPropagation()}>
            <h3 style={{ margin: 0, fontSize: 18 }}>Wyczyścić lokalną kolekcję?</h3>
            <div style={{ fontSize: 13.5, color: 'var(--text-secondary)' }}>
              Usunie wszystkie posiadane karty, produkty i wykres portfela. Zainstalowane katalogi pozostaną.
            </div>
            <div style={{ display: 'flex', justifyContent: 'flex-end', gap: 8 }}>
              <button className="btn-secondary" onClick={() => setShowClearConfirm(false)}>Anuluj</button>
              <button
                className="btn-danger"
                onClick={async () => {
                  setShowClearConfirm(false);
                  await clearCollection();
                  await onDataChanged();
                  onToast('Lokalna kolekcja została wyczyszczona.');
                }}
              >
                Wyczyść
              </button>
            </div>
          </div>
        </div>
      )}
    </div>
  );
};
