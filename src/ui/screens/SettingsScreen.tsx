import { useEffect, useMemo, useRef, useState } from 'preact/hooks';
import {
  addCustomSetPref,
  clearCollection,
  customSetBadge,
  deleteModuleGroup,
  downloadBackup,
  formatTimestamp,
  getBackgroundSyncStatus,
  groupInstalledModulesByEra,
  importBackupFromFile,
  importModuleZip,
  orderedEnabledLanguages,
  parseCardmarketPriceType,
  removeCustomSetPref,
  setDefaultCollectionSealedSort,
  setDefaultCollectionSort,
  setDefaultSetCardsSort,
  setDefaultSetSealedSort,
  setEnabledLanguages,
  setHideUnmappedSealed,
  setPriceMetricMode,
  syncCollectionPricesAndRecordSnapshot,
  updateCustomSet,
  useInstalledModules,
  usePriceSyncState,
  useSets,
  useStoragePersistState,
  useVaultPrefs,
  type BackgroundSyncStatus,
  type CardLanguage,
  type CardmarketPriceType,
  type CustomSetEntry,
  type GroupedInstalledEra,
} from '../../core';
import {
  ArrowBackIcon,
  ChevronDownIcon,
  ChevronUpIcon,
  DownloadIcon,
  ListIcon,
  PlusIcon,
  TrashIcon,
} from '../components/Icons';
import { CatalogBrowserScreen } from './CatalogBrowserScreen';
import { SortMenuPopover } from '../components/SortMenuPopover';
import { useBodyScrollLock } from '../hooks/useBodyScrollLock';
import { useSwipeBack } from '../hooks/useSwipeBack';

interface SettingsScreenProps {
  onBack: () => void;
  onToast: (msg: string) => void;
  closeCatalogSignal?: number;
  onCatalogOpenChange?: (open: boolean) => void;
}

const APP_VERSION = '1.11.3';

const COLLECTION_CARD_SORTS = [
  { value: 'DEFAULT', label: 'Ostatnio dodane' },
  { value: 'PRICE_DESC', label: 'Cena malejąco' },
  { value: 'PRICE_ASC', label: 'Cena rosnąco' },
  { value: 'RARITY_DESC', label: 'Rzadkość malejąco' },
  { value: 'RARITY_ASC', label: 'Rzadkość rosnąco' },
  { value: 'NUMBER', label: 'Numer karty' },
];

const COLLECTION_SEALED_SORTS = [
  { value: 'DEFAULT', label: 'Ostatnio dodane' },
  { value: 'PRICE_DESC', label: 'Cena malejąco' },
  { value: 'PRICE_ASC', label: 'Cena rosnąco' },
];

const SET_CARD_SORTS = [
  { value: 'NUMBER', label: 'Numer karty' },
  { value: 'PRICE_DESC', label: 'Cena malejąco' },
  { value: 'PRICE_ASC', label: 'Cena rosnąco' },
  { value: 'RARITY_DESC', label: 'Rzadkość malejąco' },
  { value: 'RARITY_ASC', label: 'Rzadkość rosnąco' },
];

const SET_SEALED_SORTS = [
  { value: 'DEFAULT', label: 'Domyślnie' },
  { value: 'PRICE_DESC', label: 'Cena malejąco' },
  { value: 'PRICE_ASC', label: 'Cena rosnąco' },
];

const CUSTOM_LANG_OPTIONS: Array<{ label: string; code: 'en' | 'ja' | 'zh' }> = [
  { label: 'EN', code: 'en' },
  { label: 'JP', code: 'ja' },
  { label: 'ZH', code: 'zh' },
];

type SortMenuKey = 'COLLECTION_CARDS' | 'SET_CARDS' | 'COLLECTION_SEALED' | 'SET_SEALED';

function SettingsSortButton({
  open,
  value,
  options,
  onToggle,
  onSelect,
  onClose,
}: {
  open: boolean;
  value: string;
  options: Array<{ value: string; label: string }>;
  onToggle: () => void;
  onSelect: (next: string) => void;
  onClose: () => void;
}) {
  const btnRef = useRef<HTMLButtonElement>(null);
  const currentLabel = options.find((o) => o.value === value)?.label ?? options[0]?.label ?? '';

  return (
    <>
      <button
        ref={btnRef}
        type="button"
        className={`pill-btn sort-btn${open ? ' has-active' : ''}`}
        style={{
          width: '156px',
          flexShrink: 0,
          justifyContent: 'space-between',
          padding: '0 11px',
        }}
        onClick={onToggle}
      >
        <span style={{ overflow: 'hidden', textOverflow: 'ellipsis', whiteSpace: 'nowrap' }}>
          {currentLabel}
        </span>
        <ChevronDownIcon size={16} />
      </button>
      <SortMenuPopover
        open={open}
        anchorRef={btnRef}
        items={options}
        selected={value}
        onSelect={(val) => {
          onSelect(val);
          onClose();
        }}
        onClose={onClose}
      />
    </>
  );
}

export function SettingsScreen({
  onBack,
  onToast,
  closeCatalogSignal = 0,
  onCatalogOpenChange,
}: SettingsScreenProps) {
  const prefs = useVaultPrefs();
  const sets = useSets();
  const modules = useInstalledModules();
  const groupedModules = useMemo(() => groupInstalledModulesByEra(modules ?? []), [modules]);
  const priceSync = usePriceSyncState();
  const persistState = useStoragePersistState();

  const [exiting, setExiting] = useState(false);
  const [catalogOpen, setCatalogOpen] = useState(false);
  const overlayRef = useRef<HTMLDivElement>(null);

  useBodyScrollLock(true);

  useEffect(() => {
    onCatalogOpenChange?.(catalogOpen);
    return () => {
      onCatalogOpenChange?.(false);
    };
  }, [catalogOpen, onCatalogOpenChange]);

  const prevCloseCatalogRef = useRef(closeCatalogSignal);
  useEffect(() => {
    if (closeCatalogSignal !== prevCloseCatalogRef.current) {
      prevCloseCatalogRef.current = closeCatalogSignal;
      if (catalogOpen) setCatalogOpen(false);
    }
  }, [closeCatalogSignal, catalogOpen]);
  const [busyMessage, setBusyMessage] = useState<string | null>(null);
  const [statusBanner, setStatusBanner] = useState<string | null>(null);
  const [backupFile, setBackupFile] = useState<File | null>(null);
  const [confirmClear, setConfirmClear] = useState(false);
  const [eraToDelete, setEraToDelete] = useState<GroupedInstalledEra | null>(null);
  const [bgSyncStatus, setBgSyncStatus] = useState<BackgroundSyncStatus | null>(null);

  useEffect(() => {
    let active = true;
    void getBackgroundSyncStatus().then((st) => {
      if (active) setBgSyncStatus(st);
    });
    return () => {
      active = false;
    };
  }, []);

  // Collapsible accordions (Android v1.11.3)
  const [defaultSortExpanded, setDefaultSortExpanded] = useState(false);
  const [openSortMenu, setOpenSortMenu] = useState<SortMenuKey | null>(null);
  const [modulesExpanded, setModulesExpanded] = useState(false);
  const [backupExpanded, setBackupExpanded] = useState(false);
  const [customSetsExpanded, setCustomSetsExpanded] = useState(false);
  const [newCustomSetName, setNewCustomSetName] = useState('');
  const [newCustomSetLang, setNewCustomSetLang] = useState<'en' | 'ja' | 'zh'>('en');
  const [editingSet, setEditingSet] = useState<CustomSetEntry | null>(null);
  const [editSetName, setEditSetName] = useState('');
  const [editSetLang, setEditSetLang] = useState<'en' | 'ja' | 'zh'>('en');

  const scrollRef = useRef<HTMLDivElement>(null);
  const daneCardRef = useRef<HTMLDivElement>(null);
  const backupCardRef = useRef<HTMLDivElement>(null);
  const moduleInputRef = useRef<HTMLInputElement>(null);
  const backupInputRef = useRef<HTMLInputElement>(null);

  const handleClose = () => {
    setStatusBanner(null);
    setExiting(true);
    window.setTimeout(onBack, 220);
  };

  const swipeBack = useSwipeBack(overlayRef, !exiting && !catalogOpen, handleClose);

  // Clear status banner on unmount
  useEffect(() => () => setStatusBanner(null), []);

  // Frame-synced scroll for Załadowane moduły: align Dane card bottom with viewport bottom
  useEffect(() => {
    if (!modulesExpanded) return;
    let rafId = 0;
    const start = performance.now();
    const tick = () => {
      const scroller = scrollRef.current;
      const card = daneCardRef.current;
      if (scroller && card) {
        const sRect = scroller.getBoundingClientRect();
        const cRect = card.getBoundingClientRect();
        const overflow = cRect.bottom + 16 - sRect.bottom;
        if (overflow > 0) scroller.scrollTop += overflow;
      }
      if (performance.now() - start < 340) rafId = requestAnimationFrame(tick);
    };
    rafId = requestAnimationFrame(tick);
    return () => cancelAnimationFrame(rafId);
  }, [modulesExpanded]);

  // Frame-synced scroll for Backup accordion
  useEffect(() => {
    if (!backupExpanded) return;
    let rafId = 0;
    const start = performance.now();
    const tick = () => {
      const scroller = scrollRef.current;
      const card = backupCardRef.current;
      if (scroller && card) {
        const sRect = scroller.getBoundingClientRect();
        const cRect = card.getBoundingClientRect();
        const overflow = cRect.bottom + 16 - sRect.bottom;
        if (overflow > 0) scroller.scrollTop += overflow;
      }
      if (performance.now() - start < 340) rafId = requestAnimationFrame(tick);
    };
    rafId = requestAnimationFrame(tick);
    return () => cancelAnimationFrame(rafId);
  }, [backupExpanded]);

  // Frame-synced scroll for Custom sety: scroll to bottom of settings
  useEffect(() => {
    if (!customSetsExpanded) return;
    let rafId = 0;
    const start = performance.now();
    const tick = () => {
      const scroller = scrollRef.current;
      if (scroller) scroller.scrollTop = scroller.scrollHeight;
      if (performance.now() - start < 340) rafId = requestAnimationFrame(tick);
    };
    rafId = requestAnimationFrame(tick);
    return () => cancelAnimationFrame(rafId);
  }, [customSetsExpanded, prefs.customSets.length]);

  const availableLanguages = useMemo(() => {
    const langs = new Set<CardLanguage>();
    sets?.forEach((s) => {
      const l = s.language.toLowerCase();
      if (l === 'ja' || l === 'jp') langs.add('JAPANESE');
      else if (l.startsWith('zh')) langs.add('CHINESE');
      else langs.add('ENGLISH');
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
    let okCount = 0;
    let errCount = 0;
    let totalCards = 0;
    for (let i = 0; i < files.length; i++) {
      const file = files[i];
      setBusyMessage(`Importowanie ${i + 1}/${files.length}: ${file.name}…`);
      const res = await importModuleZip(file, {
        syncPrices: false,
        onProgress: (p) => setBusyMessage(`${file.name}: ${p.phase} (${p.done}/${p.total})`),
      });
      if (res.ok) {
        okCount++;
        totalCards += res.value.cardsCount;
      } else {
        errCount++;
        setStatusBanner(res.error);
      }
    }
    setBusyMessage(null);
    if (okCount > 0) {
      setStatusBanner(
        errCount === 0
          ? `Zaimportowano modułów: ${okCount} (${totalCards} kart)`
          : `Zaimportowano ${okCount}/${files.length} modułów (błędów: ${errCount})`,
      );
      void syncCollectionPricesAndRecordSnapshot(true);
    }
    if (moduleInputRef.current) moduleInputRef.current.value = '';
  };

  const handleSyncPrices = async () => {
    setBusyMessage('Aktualizowanie cen…');
    const res = await syncCollectionPricesAndRecordSnapshot(true);
    setBusyMessage(null);
    if (res.ok) {
      const msg = `Zaktualizowano ceny (${res.value.pricedCount} / ${res.value.checkedCount})`;
      setStatusBanner(msg);
      onToast(msg);
    } else {
      setStatusBanner(res.error);
      onToast(res.error);
    }
  };

  const handleExportBackup = async () => {
    const res = await downloadBackup();
    if (res.ok) onToast(`Wyeksportowano ${res.value} pozycji`);
    else setStatusBanner(res.error);
  };

  const handleImportBackup = async (replaceExisting: boolean) => {
    const f = backupFile;
    setBackupFile(null);
    if (!f) return;
    setBusyMessage('Importowanie backupu…');
    const res = await importBackupFromFile(f, replaceExisting);
    setBusyMessage(null);
    if (res.ok) {
      onToast(`Zaimportowano ${res.value} pozycji`);
    } else {
      setStatusBanner(res.error);
    }
  };

  return (
    <>
      <div
        className={`overlay-scrim${exiting ? ' exiting' : ''}${swipeBack.dragging ? ' overlay-dragging' : ''}`}
        style={swipeBack.dragging ? { opacity: 0.35 * (1 - swipeBack.progress) } : undefined}
      />
      <div
        ref={overlayRef}
        className={`app-shell--fullscreen entering${exiting ? ' exiting' : ''}${swipeBack.dragging ? ' overlay-dragging' : ''}`}
        style={
          swipeBack.dragging
            ? { transform: `translateX(${swipeBack.dragOffsetPx}px)`, borderRadius: '24px 0 0 24px' }
            : undefined
        }
      >
        <div className="fullscreen-header-wrap">
          <header className="screen-header screen-header--overlay">
            <div style={{ display: 'flex', alignItems: 'center', gap: '12px' }}>
              <button type="button" className="icon-btn round" onClick={handleClose} aria-label="Wróć">
                <ArrowBackIcon size={20} />
              </button>
              <h1 className="screen-title">Ustawienia</h1>
            </div>
          </header>
        </div>

        <div ref={scrollRef} className="fullscreen-scroll">
          {(busyMessage || statusBanner) && (
            <div
              className="vault-card"
              style={{
                marginTop: '4px',
                marginBottom: '6px',
                background: 'var(--surface-elevated)',
                borderColor: 'rgba(250, 250, 250, 0.45)',
                fontSize: '13px',
              }}
            >
              {busyMessage ?? statusBanner}
            </div>
          )}

          <div className="settings-desktop-grid">
            <div className="settings-col">
              {/* 1. Katalog i sortowanie */}
              <div className="settings-section-title">Katalog</div>
          <div className="settings-card">
            {availableLanguages.size > 1 && (
              <>
                <div className="settings-row">
                  <div className="settings-row-left">
                    <div>
                      <div className="settings-row-title">Języki kart</div>
                      <div className="settings-row-sub">Wybierz języki widoczne w katalogu.</div>
                    </div>
                  </div>
                  <div style={{ display: 'flex', gap: '6px' }}>
                    {(['ENGLISH', 'JAPANESE', 'CHINESE'] as CardLanguage[])
                      .filter((l) => availableLanguages.has(l))
                      .map((l) => {
                        const active = enabledLangs.has(l);
                        return (
                          <button
                            key={l}
                            type="button"
                            className={`option-chip${active ? ' active' : ''}`}
                            style={{ height: 32, padding: '0 10px', fontSize: 12 }}
                            onClick={() => toggleLanguage(l)}
                          >
                            {l === 'ENGLISH' ? 'EN' : l === 'JAPANESE' ? 'JP' : 'ZH'}
                          </button>
                        );
                      })}
                  </div>
                </div>
                <div className="settings-divider" />
              </>
            )}

            {/* Ukrywaj karty i produkty bez ceny — normal weight (NOT bold), default true, no trailing dot */}
            <div className="settings-row">
              <div style={{ flex: 1, minWidth: 0 }}>
                <div className="settings-row-title regular">Ukrywaj karty i produkty bez ceny</div>
                <div className="settings-row-sub">
                  Ukrywa karty i produkty bez przypisanego identyfikatora Cardmarket.
                </div>
              </div>
              <button
                type="button"
                role="switch"
                aria-checked={prefs.hideUnmappedSealed}
                className={`vault-switch${prefs.hideUnmappedSealed ? ' checked' : ''}`}
                onClick={() => setHideUnmappedSealed(!prefs.hideUnmappedSealed)}
              >
                <span className="vault-switch-thumb" />
              </button>
            </div>

            <div className="settings-divider" />

            <button
              type="button"
              className="settings-row"
              onClick={() => setDefaultSortExpanded((v) => !v)}
            >
              <div className="settings-row-left">
                <ListIcon size={18} className="muted" />
                <div>
                  <div className="settings-row-title">Domyślne sortowanie</div>
                  <div className="settings-row-sub">Kolejność kart i produktów w kolekcji oraz setach.</div>
                </div>
              </div>
              {defaultSortExpanded ? <ChevronUpIcon size={20} /> : <ChevronDownIcon size={20} />}
            </button>

            <div className={`collapse-grid${defaultSortExpanded ? ' open' : ''}`}>
              <div className="collapse-inner">
                <div className="settings-divider" />
                <div className="settings-row">
                  <div className="settings-row-left">
                    <div>
                      <div className="settings-row-title">Karty w kolekcji</div>
                      <div className="settings-row-sub">Domyślne sortowanie kart.</div>
                    </div>
                  </div>
                  <SettingsSortButton
                    open={openSortMenu === 'COLLECTION_CARDS'}
                    value={prefs.defaultCollectionSort}
                    options={COLLECTION_CARD_SORTS}
                    onToggle={() => setOpenSortMenu((k) => (k === 'COLLECTION_CARDS' ? null : 'COLLECTION_CARDS'))}
                    onSelect={setDefaultCollectionSort}
                    onClose={() => setOpenSortMenu(null)}
                  />
                </div>

                <div className="settings-divider" />

                <div className="settings-row">
                  <div className="settings-row-left">
                    <div>
                      <div className="settings-row-title">Karty w setach</div>
                      <div className="settings-row-sub">Domyślne sortowanie wewnątrz seta.</div>
                    </div>
                  </div>
                  <SettingsSortButton
                    open={openSortMenu === 'SET_CARDS'}
                    value={prefs.defaultSetCardsSort}
                    options={SET_CARD_SORTS}
                    onToggle={() => setOpenSortMenu((k) => (k === 'SET_CARDS' ? null : 'SET_CARDS'))}
                    onSelect={setDefaultSetCardsSort}
                    onClose={() => setOpenSortMenu(null)}
                  />
                </div>

                <div className="settings-divider" />

                <div className="settings-row">
                  <div className="settings-row-left">
                    <div>
                      <div className="settings-row-title">Produkty w kolekcji</div>
                      <div className="settings-row-sub">Domyślne sortowanie produktów.</div>
                    </div>
                  </div>
                  <SettingsSortButton
                    open={openSortMenu === 'COLLECTION_SEALED'}
                    value={prefs.defaultCollectionSealedSort}
                    options={COLLECTION_SEALED_SORTS}
                    onToggle={() => setOpenSortMenu((k) => (k === 'COLLECTION_SEALED' ? null : 'COLLECTION_SEALED'))}
                    onSelect={setDefaultCollectionSealedSort}
                    onClose={() => setOpenSortMenu(null)}
                  />
                </div>

                <div className="settings-divider" />

                <div className="settings-row">
                  <div className="settings-row-left">
                    <div>
                      <div className="settings-row-title">Produkty w setach</div>
                      <div className="settings-row-sub">Domyślne sortowanie produktów w secie.</div>
                    </div>
                  </div>
                  <SettingsSortButton
                    open={openSortMenu === 'SET_SEALED'}
                    value={prefs.defaultSetSealedSort}
                    options={SET_SEALED_SORTS}
                    onToggle={() => setOpenSortMenu((k) => (k === 'SET_SEALED' ? null : 'SET_SEALED'))}
                    onSelect={setDefaultSetSealedSort}
                    onClose={() => setOpenSortMenu(null)}
                  />
                </div>
              </div>
            </div>
          </div>

          {/* 2. Wycena */}
          <div className="settings-section-title">Wycena</div>
          <div className="settings-card">
            <div className="settings-row">
              <div>
                <div className="settings-row-title">Rodzaj ceny</div>
                <div className="settings-row-sub">Wartość z Cardmarket (przeliczana po kursie NBP).</div>
              </div>
              <div style={{ display: 'flex', gap: '6px' }}>
                {(['AVG', 'LOW'] as CardmarketPriceType[]).map((t) => {
                  const active = priceType === t;
                  return (
                    <button
                      key={t}
                      type="button"
                      className={`option-chip${active ? ' active' : ''}`}
                      style={{ height: 32, padding: '0 12px', fontSize: 12 }}
                      onClick={() => setPriceMetricMode(t)}
                    >
                      {t === 'AVG' ? 'Avg' : 'Low'}
                    </button>
                  );
                })}
              </div>
            </div>

            <div className="settings-divider" />

            <div style={{ padding: '12px 16px', display: 'flex', flexDirection: 'column', gap: '8px' }}>
              <button
                type="button"
                className="pill-btn outline"
                style={{ width: '100%', height: 42 }}
                disabled={Boolean(busyMessage) || priceSync.running}
                onClick={handleSyncPrices}
              >
                {priceSync.running ? 'Aktualizowanie cen…' : 'Aktualizuj ceny całej kolekcji'}
              </button>

              {prefs.lastPriceSyncAtMillis > 0 && (
                <div className="tabular" style={{ fontSize: '12px', color: 'var(--text-muted)' }}>
                  Ostatnia synchronizacja: {formatTimestamp(prefs.lastPriceSyncAtMillis)}
                </div>
              )}

              {bgSyncStatus && (
                <div style={{ fontSize: '12px', color: 'var(--text-muted)' }}>
                  Synchronizacja w tle:{' '}
                  {bgSyncStatus === 'active'
                    ? 'aktywna (Android / Chrome)'
                    : bgSyncStatus === 'denied'
                      ? 'zablokowana w ustawieniach przeglądarki'
                      : 'tylko przy otwartej aplikacji (np. iOS Safari)'}
                </div>
              )}
            </div>
          </div>

          </div>

          <div className="settings-col">
            {/* 3. Dane (Zainstalowane ery + Katalogi i import — Android v1.11.3) */}
            <div className="settings-section-title">Dane</div>
          <div ref={daneCardRef} className="settings-card">
            {groupedModules.length > 0 && (
              <>
                <button
                  type="button"
                  className="settings-row"
                  onClick={() => setModulesExpanded((v) => !v)}
                >
                  <div className="settings-row-left">
                    <ListIcon size={18} className="muted" />
                    <div>
                      <div className="settings-row-title">Zainstalowane ery</div>
                      <div className="settings-row-sub">Zainstalowane ery: {groupedModules.length}</div>
                    </div>
                  </div>
                  {modulesExpanded ? <ChevronUpIcon size={20} /> : <ChevronDownIcon size={20} />}
                </button>

                <div className={`collapse-grid${modulesExpanded ? ' open' : ''}`}>
                  <div className="collapse-inner">
                    {groupedModules.map((g) => (
                      <div key={g.key}>
                        <div className="settings-divider" />
                        <div className="settings-row">
                          <div style={{ minWidth: 0, flex: 1 }}>
                            <div style={{ fontSize: '14px', fontWeight: 600 }}>{g.eraLabel}</div>
                            <div className="tabular" style={{ fontSize: '12px', color: 'var(--text-muted)' }}>
                              {g.setsCount} setów · {g.cardsCount} kart
                              {g.sealedCount > 0 ? ` · ${g.sealedCount} produktów` : ''}
                              {g.partsCount > 1 ? ` · ${g.partsCount} części` : ''}
                            </div>
                          </div>
                          <button
                            type="button"
                            className="pill-btn danger"
                            style={{ height: 32, padding: '0 10px', fontSize: 12 }}
                            onClick={() => setEraToDelete(g)}
                          >
                            Usuń
                          </button>
                        </div>
                      </div>
                    ))}
                  </div>
                </div>
                <div className="settings-divider" />
              </>
            )}

            <div style={{ padding: '14px 16px', display: 'flex', flexDirection: 'column', gap: '8px' }}>
              <div style={{ fontSize: '12px', fontWeight: 600, color: 'var(--text-secondary)', marginBottom: '2px' }}>
                Katalogi i import
              </div>
              <button
                type="button"
                className="pill-btn solid-white"
                style={{ width: '100%', height: 42 }}
                disabled={Boolean(busyMessage)}
                onClick={() => setCatalogOpen(true)}
              >
                <DownloadIcon size={16} />
                <span>Instaluj katalogi kart</span>
              </button>
              <button
                type="button"
                className="pill-btn outline"
                style={{ width: '100%', height: 42 }}
                disabled={Boolean(busyMessage)}
                onClick={() => moduleInputRef.current?.click()}
              >
                Importuj moduły (.zip)
              </button>
              {persistState === 'not-persisted' && (
                <div style={{ fontSize: '11.5px', color: 'var(--text-secondary)', lineHeight: 1.4 }}>
                  Wskazówka: zainstaluj aplikację na ekranie głównym (PWA), aby przeglądarka nie usunęła zapisanych kart i baz po nieaktywności.
                </div>
              )}
            </div>
          </div>

          {/* 4. Backup (rozwijana sekcja — Android v1.11.3) */}
          <div className="settings-section-title">Backup</div>
          <div ref={backupCardRef} className="settings-card">
            <button
              type="button"
              className="settings-row"
              onClick={() => setBackupExpanded((v) => !v)}
            >
              <div className="settings-row-left">
                <DownloadIcon size={18} className="muted" />
                <div>
                  <div className="settings-row-title">Kopia zapasowa</div>
                  <div className="settings-row-sub">
                    Eksport i import kolekcji, snapshotów oraz ustawień.
                  </div>
                </div>
              </div>
              {backupExpanded ? <ChevronUpIcon size={20} /> : <ChevronDownIcon size={20} />}
            </button>

            <div className={`collapse-grid${backupExpanded ? ' open' : ''}`}>
              <div className="collapse-inner">
                <div className="settings-divider" />
                <div style={{ padding: '12px 16px 14px', display: 'flex', flexDirection: 'column', gap: '8px' }}>
                  <div style={{ fontSize: '12px', color: 'var(--text-muted)' }}>
                    Zapisuje kolekcję, snapshoty, custom sety i preferencje (bez zdjęć).
                  </div>
                  <div style={{ display: 'flex', gap: '8px' }}>
                    <button
                      type="button"
                      className="pill-btn outline"
                      style={{ flex: 1, height: 40 }}
                      onClick={handleExportBackup}
                    >
                      Eksportuj
                    </button>
                    <button
                      type="button"
                      className="pill-btn outline"
                      style={{ flex: 1, height: 40 }}
                      onClick={() => backupInputRef.current?.click()}
                    >
                      Importuj
                    </button>
                  </div>
                </div>
              </div>
            </div>
          </div>

          {/* 5. Custom sety */}
          <div className="settings-section-title">Custom sety</div>
          <div className="settings-card">
            <button
              type="button"
              className="settings-row"
              onClick={() => setCustomSetsExpanded((v) => !v)}
            >
              <div className="settings-row-left">
                <ListIcon size={18} className="muted" />
                <div>
                  <div className="settings-row-title">Twoje custom sety</div>
                  <div className="settings-row-sub">
                    {prefs.customSets.length === 0
                      ? 'Rozwiń, aby dodać sety do własnych kart.'
                      : `Zapisane sety: ${prefs.customSets.length}`}
                  </div>
                </div>
              </div>
              {customSetsExpanded ? <ChevronUpIcon size={20} /> : <ChevronDownIcon size={20} />}
            </button>

            <div className={`collapse-grid${customSetsExpanded ? ' open' : ''}`}>
              <div className="collapse-inner">
                <div style={{ padding: '0 16px 16px', display: 'flex', flexDirection: 'column', gap: '10px' }}>
                  <div style={{ display: 'flex', gap: '8px' }}>
                    <input
                      type="text"
                      className="vault-input"
                      style={{ flex: 1 }}
                      value={newCustomSetName}
                      onInput={(e) => setNewCustomSetName((e.target as HTMLInputElement).value)}
                      placeholder="Nazwa setu"
                    />
                    <button
                      type="button"
                      className="pill-btn solid-white"
                      style={{ height: '48px', borderRadius: '12px', padding: '0 14px' }}
                      onClick={() => {
                        const clean = newCustomSetName.trim();
                        if (!clean) return;
                        addCustomSetPref(clean, newCustomSetLang);
                        setNewCustomSetName('');
                      }}
                    >
                      <PlusIcon size={16} />
                      <span>Dodaj</span>
                    </button>
                  </div>

                  <div style={{ display: 'flex', gap: '8px' }}>
                    {CUSTOM_LANG_OPTIONS.map((opt) => (
                      <button
                        key={opt.code}
                        type="button"
                        className={`option-chip${newCustomSetLang === opt.code ? ' active' : ''}`}
                        style={{ flex: 1 }}
                        onClick={() => setNewCustomSetLang(opt.code)}
                      >
                        {opt.label}
                      </button>
                    ))}
                  </div>

                  {prefs.customSets.length > 0 && (
                    <div style={{ borderTop: '1px solid var(--border)', paddingTop: '6px' }}>
                      {prefs.customSets.map((entry, idx) => (
                        <div key={entry.name}>
                          {idx > 0 && <div className="settings-divider" style={{ margin: 0 }} />}
                          <div style={{ display: 'flex', alignItems: 'center', gap: '6px', minHeight: '42px', padding: '4px 0' }}>
                            <span style={{ flex: 1, fontSize: '14px', fontWeight: 500, overflow: 'hidden', textOverflow: 'ellipsis' }}>
                              {entry.name}
                            </span>
                            <span
                              style={{
                                fontSize: '11px',
                                fontWeight: 600,
                                color: 'var(--text-secondary)',
                                border: '1px solid var(--border-strong)',
                                borderRadius: '6px',
                                padding: '2px 6px',
                              }}
                            >
                              {customSetBadge(entry)}
                            </span>
                            <button
                              type="button"
                              style={{ fontSize: '12px', fontWeight: 600, color: 'var(--text-primary)', padding: '6px 8px' }}
                              onClick={() => {
                                setEditingSet(entry);
                                setEditSetName(entry.name);
                                setEditSetLang(entry.language);
                              }}
                            >
                              Edytuj
                            </button>
                            <button
                              type="button"
                              style={{ fontSize: '12px', fontWeight: 600, color: 'var(--red)', padding: '6px 8px' }}
                              onClick={() => removeCustomSetPref(entry.name)}
                            >
                              Usuń
                            </button>
                          </div>
                        </div>
                      ))}
                    </div>
                  )}
                </div>
              </div>
            </div>
          </div>

          {/* 6. Zarządzanie danymi (na samym końcu ustawień) */}
          <div className="settings-section-title">Zarządzanie danymi</div>
          <div className="settings-card settings-card--danger">
            <button
              type="button"
              className="settings-row"
              onClick={() => setConfirmClear(true)}
            >
              <div className="settings-row-left">
                <TrashIcon size={19} className="danger-icon" />
                <div>
                  <div className="settings-row-title" style={{ color: 'var(--red)' }}>
                    Wyczyść lokalną kolekcję
                  </div>
                  <div className="settings-row-sub">
                    Usuwa wszystkie dodane karty i produkty z Twojej kolekcji.
                  </div>
                </div>
              </div>
            </button>
          </div>

            </div>
          </div>

          {/* Centered version & build timestamp at bottom of scrollable settings */}
          <div
            className="tabular"
            style={{
              textAlign: 'center',
              fontSize: '12px',
              color: 'var(--text-muted)',
              padding: '24px 0 12px',
            }}
          >
            PokéVault {APP_VERSION} · {typeof __BUILD_TIMESTAMP__ !== 'undefined' ? __BUILD_TIMESTAMP__ : ''}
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
            accept=".json,application/json,text/plain"
            style={{ display: 'none' }}
            onChange={(e) => {
              const f = (e.target as HTMLInputElement).files?.[0] ?? null;
              if (f) setBackupFile(f);
              (e.target as HTMLInputElement).value = '';
            }}
          />
        </div>
      </div>

      {/* Edit Custom Set Dialog */}
      {editingSet && (
        <div className="dialog-backdrop" onClick={() => setEditingSet(null)}>
          <div className="dialog-box" onClick={(e) => e.stopPropagation()}>
            <h3 style={{ margin: '0 0 12px', fontSize: '18px' }}>Edytuj custom set</h3>
            <input
              type="text"
              className="vault-input"
              value={editSetName}
              onInput={(e) => setEditSetName((e.target as HTMLInputElement).value)}
              placeholder="Nazwa setu"
              style={{ marginBottom: '10px' }}
            />
            <div style={{ display: 'flex', gap: '8px', marginBottom: '18px' }}>
              {CUSTOM_LANG_OPTIONS.map((opt) => (
                <button
                  key={opt.code}
                  type="button"
                  className={`option-chip${editSetLang === opt.code ? ' active' : ''}`}
                  style={{ flex: 1 }}
                  onClick={() => setEditSetLang(opt.code)}
                >
                  {opt.label}
                </button>
              ))}
            </div>
            <div style={{ display: 'flex', gap: '8px', justifyContent: 'flex-end' }}>
              <button
                type="button"
                className="pill-btn outline"
                style={{ borderColor: 'transparent', color: 'var(--text-secondary)' }}
                onClick={() => setEditingSet(null)}
              >
                Anuluj
              </button>
              <button
                type="button"
                className="pill-btn solid-white"
                disabled={!editSetName.trim()}
                onClick={async () => {
                  const target = editingSet;
                  setEditingSet(null);
                  await updateCustomSet(target.name, editSetName.trim(), editSetLang);
                }}
              >
                Zapisz
              </button>
            </div>
          </div>
        </div>
      )}

      {/* Backup Import Choice Dialog */}
      {backupFile && (
        <div className="dialog-backdrop" onClick={() => setBackupFile(null)}>
          <div className="dialog-box" onClick={(e) => e.stopPropagation()}>
            <h3 style={{ margin: '0 0 8px', fontSize: '18px' }}>Import backupu</h3>
            <p style={{ margin: '0 0 18px', fontSize: '13px', color: 'var(--text-secondary)' }}>
              Wybierz sposób zaimportowania kolekcji:
            </p>
            <div style={{ display: 'flex', gap: '8px', justifyContent: 'flex-end', flexWrap: 'wrap' }}>
              <button
                type="button"
                className="pill-btn outline"
                style={{ borderColor: 'transparent', color: 'var(--text-muted)' }}
                onClick={() => setBackupFile(null)}
              >
                Anuluj
              </button>
              <button
                type="button"
                className="pill-btn danger"
                onClick={() => handleImportBackup(true)}
              >
                Zastąp
              </button>
              <button
                type="button"
                className="pill-btn cyan"
                onClick={() => handleImportBackup(false)}
              >
                Połącz
              </button>
            </div>
          </div>
        </div>
      )}

      {/* Confirm Clear Collection Dialog */}
      {confirmClear && (
        <div className="dialog-backdrop" onClick={() => setConfirmClear(false)}>
          <div className="dialog-box" onClick={(e) => e.stopPropagation()}>
            <h3 style={{ margin: '0 0 8px', fontSize: '18px' }}>Wyczyścić kolekcję?</h3>
            <p style={{ margin: '0 0 18px', fontSize: '13px', color: 'var(--text-secondary)' }}>
              Usunie wszystkie zapisane karty, produkty oraz historię wykresu. Baza kart pozostanie na urządzeniu.
            </p>
            <div style={{ display: 'flex', gap: '8px', justifyContent: 'flex-end' }}>
              <button
                type="button"
                className="pill-btn outline"
                style={{ borderColor: 'transparent', color: 'var(--text-secondary)' }}
                onClick={() => setConfirmClear(false)}
              >
                Anuluj
              </button>
              <button
                type="button"
                className="pill-btn danger"
                onClick={async () => {
                  setConfirmClear(false);
                  await clearCollection();
                  setStatusBanner('Lokalna kolekcja została wyczyszczona.');
                }}
              >
                Wyczyść
              </button>
            </div>
          </div>
        </div>
      )}

      {/* Confirm Delete Era / Module Group Dialog */}
      {eraToDelete && (
        <div className="dialog-backdrop" onClick={() => setEraToDelete(null)}>
          <div className="dialog-box" onClick={(e) => e.stopPropagation()}>
            <h3 style={{ margin: '0 0 8px', fontSize: '18px' }}>Usunąć {eraToDelete.eraLabel}?</h3>
            <p style={{ margin: '0 0 18px', fontSize: '13px', color: 'var(--text-secondary)' }}>
              Usunie wszystkie części ({eraToDelete.partsCount}), sety, karty, produkty oraz zdjęcia z tej ery. Karty zapisane w Twojej kolekcji zostaną zachowane.
            </p>
            <div style={{ display: 'flex', gap: '8px', justifyContent: 'flex-end' }}>
              <button
                type="button"
                className="pill-btn outline"
                style={{ borderColor: 'transparent', color: 'var(--text-secondary)' }}
                onClick={() => setEraToDelete(null)}
              >
                Anuluj
              </button>
              <button
                type="button"
                className="pill-btn danger"
                onClick={async () => {
                  const target = eraToDelete;
                  setEraToDelete(null);
                  await deleteModuleGroup(target.moduleIds);
                  setStatusBanner(`Usunięto katalog ${target.eraLabel}.`);
                }}
              >
                Usuń
              </button>
            </div>
          </div>
        </div>
      )}

      {catalogOpen && (
        <CatalogBrowserScreen
          onBack={() => setCatalogOpen(false)}
          onToast={onToast}
        />
      )}
    </>
  );
}
