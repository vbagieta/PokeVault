// 1:1 port of Android RemoteErasScreen (fetching pokevault-assets/manifest.json)

import React, { useCallback, useEffect, useMemo, useState } from 'react';
import { RemoteEraDto } from '../data/remoteCatalog';
import { repository, VaultStateSnapshot } from '../data/repository';
import { formatBytesMb } from '../utils/formatters';
import { LiquidSegmentedControl, VaultDialog } from '../components/Controls';
import { ArrowBackIcon, ClearIcon, RefreshIcon } from '../components/VaultIcons';

export interface RemoteErasScreenProps {
  vault: VaultStateSnapshot;
  onBack: () => void;
  onToast: (msg: string) => void;
}

export const RemoteErasScreen: React.FC<RemoteErasScreenProps> = ({ vault, onBack, onToast }) => {
  const [eras, setEras] = useState<RemoteEraDto[]>([]);
  const [isLoading, setIsLoading] = useState(false);
  const [error, setError] = useState<string | null>(null);
  const [selectedLang, setSelectedLang] = useState<'all' | 'en' | 'jp'>('all');
  const [downloadingEraId, setDownloadingEraId] = useState<string | null>(null);
  const [downloadProgress, setDownloadProgress] = useState(0);
  const [downloadStatus, setDownloadStatus] = useState<string | null>(null);
  const [eraToDelete, setEraToDelete] = useState<RemoteEraDto | null>(null);

  const loadCatalog = useCallback(async (showSuccessToast = false) => {
    setIsLoading(true);
    setError(null);
    try {
      const cat = await repository.remoteCatalogManager.fetchCatalog();
      setEras(cat.eras);
      if (showSuccessToast) {
        onToast(`Odświeżono katalog (${cat.eras.length} er).`);
      }
    } catch (err) {
      const msg = err instanceof Error ? err.message : 'Nie udało się pobrać katalogu er.';
      setError(msg);
      onToast(msg);
    } finally {
      setIsLoading(false);
    }
  }, [onToast]);

  useEffect(() => {
    void loadCatalog(false);
  }, [loadCatalog]);

  useEffect(() => {
    const onKey = (e: KeyboardEvent) => {
      if (e.key === 'Escape' && !eraToDelete) onBack();
    };
    document.addEventListener('keydown', onKey);
    return () => document.removeEventListener('keydown', onKey);
  }, [onBack, eraToDelete]);

  const installedById = useMemo(() => {
    const map = new Map<string, (typeof vault.prefs.installedModules)[number]>();
    for (const m of vault.prefs.installedModules) {
      map.set(m.moduleId.toUpperCase(), m);
    }
    return map;
  }, [vault.prefs.installedModules]);

  const filteredEras = useMemo(() => {
    if (selectedLang === 'en') return eras.filter((e) => e.language.toLowerCase() === 'en');
    if (selectedLang === 'jp') {
      return eras.filter((e) => {
        const l = e.language.toLowerCase();
        return l === 'jp' || l === 'ja';
      });
    }
    return eras;
  }, [eras, selectedLang]);

  const handleDownload = async (era: RemoteEraDto) => {
    if (downloadingEraId) return;
    setDownloadingEraId(era.id);
    setDownloadProgress(0);
    setDownloadStatus('Przygotowywanie…');
    try {
      const res = await repository.installRemoteEra(era, (frac, label) => {
        setDownloadProgress(frac);
        setDownloadStatus(label);
      });
      if (res.installedCount > 0) {
        onToast(`Zainstalowano: ${era.name}`);
      }
    } catch (err) {
      onToast(`Błąd instalacji ${era.name}: ${err instanceof Error ? err.message : String(err)}`);
    } finally {
      setDownloadingEraId(null);
      setDownloadProgress(0);
      setDownloadStatus(null);
    }
  };

  const handleDelete = async (era: RemoteEraDto) => {
    setEraToDelete(null);
    try {
      for (const part of era.parts) {
        await repository.deleteModule(part.id);
      }
      onToast(`Usunięto erę: ${era.name}`);
    } catch (err) {
      onToast(`Błąd usuwania: ${err instanceof Error ? err.message : String(err)}`);
    }
  };

  const langOptions: { id: 'all' | 'en' | 'jp'; label: string }[] = [
    { id: 'all', label: 'Wszystkie' },
    { id: 'en', label: 'EN' },
    { id: 'jp', label: 'JP' },
  ];

  return (
    <>
      <div className="fullscreen-overlay-backdrop" style={{ zIndex: 570 }} />
      <div className="fullscreen-overlay vault-scroll" style={{ zIndex: 580 }}>
        <div
          style={{
            width: '100%',
            maxWidth: 'var(--content-max-w)',
            margin: '0 auto',
            padding: '0 16px',
            paddingBottom: 'calc(32px + var(--safe-bottom))',
            display: 'flex',
            flexDirection: 'column',
            gap: 12,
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
              <h1 className="vault-header-title">Katalogi kart</h1>
              <button
                type="button"
                className="settings-icon-btn"
                disabled={isLoading || downloadingEraId !== null}
                aria-label="Odśwież katalog"
                onClick={() => void loadCatalog(true)}
              >
                {isLoading ? (
                  <span className="vault-spinner" style={{ width: 18, height: 18 }} />
                ) : (
                  <RefreshIcon size={19} />
                )}
              </button>
            </div>
            <LiquidSegmentedControl
              options={langOptions.map((o) => o.label)}
              selectedIndex={Math.max(0, langOptions.findIndex((o) => o.id === selectedLang))}
              onSelect={(idx) => setSelectedLang(langOptions[idx].id)}
              height={38}
            />
          </div>

          {isLoading && eras.length === 0 ? (
            <div
              style={{
                padding: '72px 0',
                display: 'flex',
                flexDirection: 'column',
                alignItems: 'center',
                gap: 10,
              }}
            >
              <span className="vault-spinner" style={{ width: 28, height: 28, color: 'var(--text-primary)' }} />
              <span style={{ fontSize: 12.5, color: 'var(--text-secondary)' }}>Pobieranie katalogu er…</span>
            </div>
          ) : filteredEras.length === 0 ? (
            <div style={{ padding: '72px 16px', textAlign: 'center', fontSize: 14, color: 'var(--text-muted)' }}>
              {error ? error : 'Brak dostępnych er do wyświetlenia.'}
            </div>
          ) : (
            <div style={{ display: 'flex', flexDirection: 'column', gap: 12 }}>
              {filteredEras.map((era) => {
                const totalParts = era.parts.length;
                const installedParts = era.parts.filter((p) => installedById.has(p.id.toUpperCase())).length;
                const isFullyInstalled = totalParts > 0 && installedParts === totalParts;
                const isPartial = installedParts > 0 && installedParts < totalParts;
                const needsUpdate =
                  isFullyInstalled &&
                  era.parts.some((p) => {
                    const local = installedById.get(p.id.toUpperCase());
                    return (
                      Boolean(local?.sha256) &&
                      Boolean(p.sha256) &&
                      local!.sha256.toLowerCase() !== p.sha256.toLowerCase()
                    );
                  });
                const isDownloading = downloadingEraId === era.id;
                const actionsEnabled = downloadingEraId === null;
                const sizeText = formatBytesMb(era.totalSizeBytes);
                const partsHint = era.parts.length > 1 ? ` · ${era.parts.length} części` : '';
                const sealedHint = era.sealedTotal > 0 ? ` · ${era.sealedTotal} produktów` : '';

                return (
                  <div key={era.id} className="remote-era-card">
                    <div style={{ display: 'flex', flexDirection: 'column', gap: 4 }}>
                      <span className="ellipsis-2" style={{ fontSize: 16, fontWeight: 600, color: 'var(--text-primary)' }}>
                        {era.name}
                      </span>
                      <span className="tnum" style={{ fontSize: 12.5, color: 'var(--text-secondary)' }}>
                        {`${era.setsCount} setów · ${era.cardsTotal} kart${sealedHint}`}
                      </span>
                      <span className="tnum" style={{ fontSize: 11, color: 'var(--text-muted)' }}>
                        {`${sizeText}${partsHint}`}
                      </span>
                    </div>

                    {isDownloading ? (
                      <div style={{ display: 'flex', flexDirection: 'column', gap: 6 }}>
                        <div className="linear-progress">
                          <div
                            className="linear-progress-fill"
                            style={{ width: `${Math.max(2, Math.min(100, downloadProgress * 100))}%` }}
                          />
                        </div>
                        {downloadStatus && (
                          <span className="tnum" style={{ fontSize: 11, color: 'var(--text-secondary)' }}>
                            {downloadStatus}
                          </span>
                        )}
                      </div>
                    ) : (
                      <div style={{ display: 'flex', alignItems: 'center', gap: 10 }}>
                        {needsUpdate ? (
                          <>
                            <button
                              type="button"
                              disabled={!actionsEnabled}
                              className="liquid-glass-white-btn"
                              style={{ flex: 1, height: 42 }}
                              onClick={() => void handleDownload(era)}
                            >
                              Aktualizuj
                            </button>
                            <button
                              type="button"
                              disabled={!actionsEnabled}
                              className="liquid-glass-destructive-icon-btn"
                              aria-label="Usuń erę"
                              onClick={() => setEraToDelete(era)}
                            >
                              <ClearIcon size={18} />
                            </button>
                          </>
                        ) : isFullyInstalled ? (
                          <>
                            <button
                              type="button"
                              disabled
                              className="liquid-glass-tinted-btn"
                              style={{ flex: 1, height: 42 }}
                            >
                              Zainstalowano
                            </button>
                            <button
                              type="button"
                              disabled={!actionsEnabled}
                              className="liquid-glass-destructive-icon-btn"
                              aria-label="Usuń erę"
                              onClick={() => setEraToDelete(era)}
                            >
                              <ClearIcon size={18} />
                            </button>
                          </>
                        ) : isPartial ? (
                          <>
                            <button
                              type="button"
                              disabled={!actionsEnabled}
                              className="liquid-glass-white-btn"
                              style={{ flex: 1, height: 42 }}
                              onClick={() => void handleDownload(era)}
                            >
                              Doinstaluj
                            </button>
                            <button
                              type="button"
                              disabled={!actionsEnabled}
                              className="liquid-glass-destructive-icon-btn"
                              aria-label="Usuń erę"
                              onClick={() => setEraToDelete(era)}
                            >
                              <ClearIcon size={18} />
                            </button>
                          </>
                        ) : (
                          <button
                            type="button"
                            disabled={!actionsEnabled}
                            className="liquid-glass-white-btn"
                            style={{ width: '100%', height: 42 }}
                            onClick={() => void handleDownload(era)}
                          >
                            Zainstaluj
                          </button>
                        )}
                      </div>
                    )}
                  </div>
                );
              })}
            </div>
          )}
        </div>
      </div>

      <VaultDialog
        open={Boolean(eraToDelete)}
        title={`Usunąć ${eraToDelete?.name ?? ''}?`}
        onDismiss={() => setEraToDelete(null)}
        actions={
          <>
            <button type="button" className="dialog-btn dialog-btn-cancel" onClick={() => setEraToDelete(null)}>
              Anuluj
            </button>
            <button
              type="button"
              className="dialog-btn dialog-btn-destructive"
              onClick={() => {
                if (eraToDelete) void handleDelete(eraToDelete);
              }}
            >
              Usuń
            </button>
          </>
        }
      >
        {`Usunie sety, karty, produkty oraz zdjęcia z modułu ${eraToDelete?.name ?? ''}. Karty zapisane w Twojej kolekcji zostaną zachowane.`}
      </VaultDialog>
    </>
  );
};
