import { useEffect, useMemo, useRef, useState } from 'preact/hooks';
import {
  deleteModuleGroup,
  ensureStoragePersistence,
  fetchCatalogManifest,
  finalizeCatalogInstall,
  formatBytesMb,
  installCatalogEra,
  isPartOutdated,
  loadCachedCatalogManifest,
  useCatalogDownloadState,
  useInstalledModules,
  useStoragePersistState,
  type RemoteCatalogEra,
  type InstalledModuleMeta,
  type RemoteCatalogManifest,
} from '../../core';
import { ArrowBackIcon, RefreshIcon } from '../components/Icons';
import { useBodyScrollLock } from '../hooks/useBodyScrollLock';
import { useSwipeBack } from '../hooks/useSwipeBack';

interface CatalogBrowserScreenProps {
  onBack: () => void;
  onToast: (msg: string) => void;
}

type LangFilter = 'ALL' | 'en' | 'jp';

const LANG_LABEL = (lang: string): string => {
  const l = lang.toLowerCase();
  if (l === 'jp' || l === 'ja') return 'JP';
  if (l.startsWith('zh') || l === 'cn') return 'ZH';
  return 'EN';
};

export function CatalogBrowserScreen({ onBack, onToast }: CatalogBrowserScreenProps) {
  const installedModules = useInstalledModules();
  const downloadState = useCatalogDownloadState();
  const persistState = useStoragePersistState();

  const [exiting, setExiting] = useState(false);
  const overlayRef = useRef<HTMLDivElement>(null);
  useBodyScrollLock(true);
  const [manifest, setManifest] = useState<RemoteCatalogManifest | null>(null);
  const [loading, setLoading] = useState(true);
  const [refreshing, setRefreshing] = useState(false);
  const [loadError, setLoadError] = useState<string | null>(null);
  const [offlineNotice, setOfflineNotice] = useState(false);
  const [langFilter, setLangFilter] = useState<LangFilter>('ALL');
  const [eraToDelete, setEraToDelete] = useState<{ era: RemoteCatalogEra; moduleIds: string[] } | null>(null);

  const handleClose = () => {
    setExiting(true);
    window.setTimeout(onBack, 220);
  };

  const swipeBack = useSwipeBack(overlayRef, !exiting, handleClose);

  const loadManifest = async (isManualRefresh: boolean) => {
    if (isManualRefresh) setRefreshing(true);
    else setLoading(true);
    setLoadError(null);

    const res = await fetchCatalogManifest(true);
    if (res.ok) {
      setManifest(res.value.manifest);
      setOfflineNotice(res.value.fromCache);
      if (isManualRefresh) {
        onToast(
          res.value.fromCache
            ? 'Brak sieci — pokazuję zapisaną kopię katalogu'
            : 'Lista katalogów została odświeżona',
        );
      }
    } else {
      setLoadError(res.error);
      if (isManualRefresh) onToast(res.error);
    }

    setLoading(false);
    setRefreshing(false);
  };

  useEffect(() => {
    let active = true;
    void ensureStoragePersistence();
    void loadCachedCatalogManifest().then((cached) => {
      if (active && cached) {
        setManifest(cached.manifest);
        setLoading(false);
      }
    });
    void loadManifest(false);
    return () => {
      active = false;
    };
  }, []);

  const installedIdSet = useMemo(() => {
    const s = new Set<string>();
    for (const m of installedModules ?? []) s.add(m.moduleId.toLowerCase());
    return s;
  }, [installedModules]);

  const installedById = useMemo(() => {
    const m = new Map<string, InstalledModuleMeta>();
    for (const x of installedModules ?? []) m.set(x.moduleId.toLowerCase(), x);
    return m;
  }, [installedModules]);

  const filteredEras = useMemo(() => {
    const list = manifest?.eras ?? [];
    if (langFilter === 'ALL') return list;
    return list.filter((e) => {
      const l = e.language.toLowerCase();
      if (langFilter === 'jp') return l === 'jp' || l === 'ja';
      return l === 'en';
    });
  }, [manifest, langFilter]);

  const isAnyDownloading = downloadState.activeEraId != null;

  const handleInstall = async (era: RemoteCatalogEra, mode: 'install' | 'resume' | 'update') => {
    const res = await installCatalogEra(era, {
      onAfterChange: finalizeCatalogInstall,
    });
    if (res.ok) {
      onToast(
        res.value.installedParts > 0
          ? mode === 'update'
            ? `Zaktualizowano: ${era.name}`
            : mode === 'resume'
              ? `Doinstalowano: ${era.name}`
              : `Zainstalowano: ${era.name}`
          : `${era.name} jest już aktualne`,
      );
    } else {
      onToast(res.error);
    }
  };

  const handleConfirmDelete = async () => {
    if (!eraToDelete) return;
    const { era, moduleIds } = eraToDelete;
    setEraToDelete(null);
    await deleteModuleGroup(moduleIds);
    onToast(`Usunięto katalog: ${era.name}`);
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
        style={{
          zIndex: 55,
          ...(swipeBack.dragging
            ? { transform: `translateX(${swipeBack.dragOffsetPx}px)`, borderRadius: '24px 0 0 24px' }
            : {}),
        }}
      >
        <div className="fullscreen-header-wrap">
          <header className="screen-header screen-header--overlay">
            <div style={{ display: 'flex', alignItems: 'center', gap: '10px', minWidth: 0, flex: 1 }}>
              <button type="button" className="icon-btn round" onClick={handleClose} aria-label="Wróć">
                <ArrowBackIcon size={20} />
              </button>
              <div style={{ minWidth: 0 }}>
                <h1 className="screen-title" style={{ fontSize: '20px' }}>Katalogi kart</h1>
                <div className="screen-subtitle">
                  {manifest ? `Dostępne ery: ${manifest.eras.length}` : 'Pobieranie z GitHub Pages'}
                </div>
              </div>
            </div>
            <button
              type="button"
              className="icon-btn round"
              disabled={refreshing || isAnyDownloading}
              onClick={() => void loadManifest(true)}
              aria-label="Odśwież listę katalogów"
            >
              <span className={refreshing ? 'icon-spin' : undefined} style={{ display: 'inline-flex' }}>
                <RefreshIcon size={19} />
              </span>
            </button>
          </header>
        </div>

        <div className="fullscreen-scroll">
          <div style={{ display: 'flex', flexDirection: 'column', gap: '12px', paddingTop: '4px' }}>
            {/* Persistent Storage advisory (especially iOS Safari before installing as PWA) */}
            {persistState === 'not-persisted' && (
              <div className="vault-card catalog-notice">
                <div className="catalog-notice-title">Chroń swoje zapisane karty i bazy</div>
                <div className="catalog-notice-sub">
                  Przeglądarka może usunąć dane lokalne po dłuższym czasie nieaktywności. Dodaj PokéVault do ekranu głównego (PWA), aby zabezpieczyć pamięć aplikacji.
                </div>
              </div>
            )}

            {offlineNotice && (
              <div className="vault-card" style={{ padding: '10px 14px', fontSize: '12px', color: 'var(--text-secondary)' }}>
                Tryb offline — wyświetlam ostatnią zapisaną wersję listy katalogów.
              </div>
            )}

            {/* Language filter */}
            <div className="chip-wrap">
              {(['ALL', 'en', 'jp'] as LangFilter[]).map((l) => (
                <button
                  key={l}
                  type="button"
                  className={`option-chip${langFilter === l ? ' active' : ''}`}
                  onClick={() => setLangFilter(l)}
                >
                  {l === 'ALL' ? 'Wszystkie' : l.toUpperCase()}
                </button>
              ))}
            </div>

            {loading && !manifest ? (
              <div className="vault-card" style={{ textAlign: 'center', padding: '32px 16px', color: 'var(--text-secondary)', fontSize: '13px' }}>
                <div className="splash-spinner" style={{ margin: '0 auto 12px' }} />
                Ładowanie listy katalogów…
              </div>
            ) : loadError && !manifest ? (
              <div className="vault-card" style={{ textAlign: 'center', padding: '24px 16px' }}>
                <div style={{ fontSize: '14px', fontWeight: 600, marginBottom: '6px' }}>Nie udało się pobrać listy</div>
                <div style={{ fontSize: '13px', color: 'var(--text-secondary)', marginBottom: '14px' }}>{loadError}</div>
                <button type="button" className="pill-btn solid-white" onClick={() => void loadManifest(true)}>
                  Spróbuj ponownie
                </button>
              </div>
            ) : (
              <div className="catalog-grid">
                {filteredEras.map((era) => {
                  const installedParts = era.parts.filter((p) => installedIdSet.has(p.id.toLowerCase()));
                  const installedCount = installedParts.length;
                  const totalParts = era.parts.length;
                  const isFull = totalParts > 0 && installedCount === totalParts;
                  const isPartial = installedCount > 0 && installedCount < totalParts;
                  const isThisActive = downloadState.activeEraId === era.id;
                  const hasError = downloadState.errorEraId === era.id && Boolean(downloadState.errorMessage);
                  const remainingBytes = era.parts
                    .filter((p) => {
                      const inst = installedById.get(p.id.toLowerCase());
                      return !inst || isPartOutdated(p, inst);
                    })
                    .reduce((acc, p) => acc + Math.max(0, p.sizeBytes), 0);
                  const hasUpdate = installedParts.some((p) =>
                    isPartOutdated(p, installedById.get(p.id.toLowerCase())),
                  );

                  return (
                    <div key={era.id} className="vault-card catalog-era-card">
                      <div className="catalog-era-top">
                        <div style={{ minWidth: 0, flex: 1 }}>
                          <div className="catalog-era-name">{era.name}</div>
                          <div className="catalog-era-meta tabular">
                            {era.setsCount} setów · {era.cardsTotal} kart
                            {era.sealedTotal > 0 ? ` · ${era.sealedTotal} produktów` : ''}
                          </div>
                        </div>
                        <span className="catalog-lang-badge">{LANG_LABEL(era.language)}</span>
                      </div>

                      <div className="catalog-era-specs tabular">
                        <span>{formatBytesMb(era.totalSizeBytes)}</span>
                        {totalParts > 1 && <span>· {totalParts} części</span>}
                      </div>

                      {isThisActive && (
                        <div className="catalog-progress-wrap">
                          <div className="catalog-progress-row">
                            <span className="catalog-progress-label">{downloadState.stepLabel}</span>
                            <span className="tabular catalog-progress-pct">
                              {Math.round(downloadState.progress * 100)}%
                            </span>
                          </div>
                          <div className="progress-track" style={{ height: '6px' }}>
                            <div
                              className="progress-fill"
                              style={{
                                width: `${Math.max(2, Math.min(100, Math.round(downloadState.progress * 100)))}%`,
                                background: 'var(--text-primary)',
                              }}
                            />
                          </div>
                        </div>
                      )}

                      {hasError && (
                        <div className="catalog-error-box">{downloadState.errorMessage}</div>
                      )}

                      <div className="catalog-era-actions">
                        {isFull && hasUpdate ? (
                          <>
                            <button
                              type="button"
                              className="pill-btn solid-white"
                              style={{ flex: 1, height: '38px' }}
                              disabled={isAnyDownloading}
                              onClick={() => void handleInstall(era, 'update')}
                            >
                              {isThisActive ? 'Aktualizowanie…' : `Aktualizuj (${formatBytesMb(remainingBytes)})`}
                            </button>
                            <button
                              type="button"
                              className="pill-btn danger"
                              style={{ height: '38px', padding: '0 14px' }}
                              disabled={isAnyDownloading}
                              onClick={() =>
                                setEraToDelete({ era, moduleIds: installedParts.map((p) => p.id) })
                              }
                            >
                              Usuń
                            </button>
                          </>
                        ) : isFull ? (
                          <>
                            <span className="pill-btn outline" style={{ flex: 1, height: '38px', opacity: 0.65, cursor: 'default' }}>
                              Zainstalowano
                            </span>
                            <button
                              type="button"
                              className="pill-btn danger"
                              style={{ height: '38px', padding: '0 14px' }}
                              disabled={isAnyDownloading}
                              onClick={() =>
                                setEraToDelete({ era, moduleIds: installedParts.map((p) => p.id) })
                              }
                            >
                              Usuń
                            </button>
                          </>
                        ) : isPartial ? (
                          <>
                            <button
                              type="button"
                              className="pill-btn solid-white"
                              style={{ flex: 1, height: '38px' }}
                              disabled={isAnyDownloading}
                              onClick={() => void handleInstall(era, hasUpdate ? 'update' : 'resume')}
                            >
                              {remainingBytes > 0 ? `${hasUpdate ? 'Aktualizuj' : 'Doinstaluj'} (${formatBytesMb(remainingBytes)})` : 'Doinstaluj'}
                            </button>
                            <button
                              type="button"
                              className="pill-btn danger"
                              style={{ height: '38px', padding: '0 14px' }}
                              disabled={isAnyDownloading}
                              onClick={() =>
                                setEraToDelete({ era, moduleIds: installedParts.map((p) => p.id) })
                              }
                            >
                              Usuń
                            </button>
                          </>
                        ) : (
                          <button
                            type="button"
                            className="pill-btn solid-white"
                            style={{ width: '100%', height: '38px' }}
                            disabled={isAnyDownloading}
                            onClick={() => void handleInstall(era, 'install')}
                          >
                            {isThisActive ? 'Instalowanie…' : 'Pobierz'}
                          </button>
                        )}
                      </div>
                    </div>
                  );
                })}
              </div>
            )}
          </div>
        </div>
      </div>

      {/* Delete confirmation dialog */}
      {eraToDelete && (
        <div className="dialog-backdrop" style={{ zIndex: 90 }} onClick={() => setEraToDelete(null)}>
          <div className="dialog-box" onClick={(e) => e.stopPropagation()}>
            <h3 style={{ margin: '0 0 8px', fontSize: '18px' }}>Usunąć katalog {eraToDelete.era.name}?</h3>
            <p style={{ margin: '0 0 18px', fontSize: '14px', color: 'var(--text-secondary)' }}>
              Wszystkie części i grafiki tej ery zostaną usunięte z urządzenia. Karty i produkty dodane do Twojej kolekcji pozostaną zachowane.
            </p>
            <div style={{ display: 'flex', gap: '8px', justifyContent: 'flex-end' }}>
              <button
                type="button"
                className="pill-btn outline"
                style={{ color: 'var(--text-secondary)', borderColor: 'transparent' }}
                onClick={() => setEraToDelete(null)}
              >
                Anuluj
              </button>
              <button type="button" className="pill-btn danger" onClick={() => void handleConfirmDelete()}>
                Usuń
              </button>
            </div>
          </div>
        </div>
      )}
    </>
  );
}
