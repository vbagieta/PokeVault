// Dedicated Desktop Remote Eras Catalog View (multi-column responsive grid)

import React, { useCallback, useEffect, useMemo, useState } from 'react';
import { RemoteEraDto } from '../data/remoteCatalog';
import { repository, VaultStateSnapshot } from '../data/repository';
import { formatBytesMb } from '../utils/formatters';
import { LiquidSegmentedControl, VaultDialog } from '../components/Controls';
import { ClearIcon, RefreshIcon } from '../components/VaultIcons';

export const DesktopRemoteErasView: React.FC<{
  vault: VaultStateSnapshot;
  onToast: (msg: string) => void;
}> = ({ vault, onToast }) => {
  const [eras, setEras] = useState<RemoteEraDto[]>([]);
  const [isLoading, setIsLoading] = useState(false);
  const [error, setError] = useState<string | null>(null);
  const [selectedLang, setSelectedLang] = useState<'all' | 'en' | 'jp'>('all');
  const [downloadingEraId, setDownloadingEraId] = useState<string | null>(null);
  const [downloadProgress, setDownloadProgress] = useState(0);
  const [downloadStatus, setDownloadStatus] = useState<string | null>(null);
  const [eraToDelete, setEraToDelete] = useState<RemoteEraDto | null>(null);

  const loadCatalog = useCallback(async (showToast = false) => {
    setIsLoading(true);
    setError(null);
    try {
      const cat = await repository.remoteCatalogManager.fetchCatalog();
      setEras(cat.eras);
      if (showToast) onToast(`Odświeżono katalog (${cat.eras.length} er).`);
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

  const installedById = useMemo(() => {
    const map = new Map<string, (typeof vault.prefs.installedModules)[number]>();
    for (const m of vault.prefs.installedModules) map.set(m.moduleId.toUpperCase(), m);
    return map;
  }, [vault.prefs.installedModules]);

  const filtered = useMemo(() => {
    if (selectedLang === 'en') return eras.filter((e) => e.language.toLowerCase() === 'en');
    if (selectedLang === 'jp') return eras.filter((e) => ['jp', 'ja'].includes(e.language.toLowerCase()));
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
      if (res.installedCount > 0) onToast(`Zainstalowano: ${era.name}`);
    } catch (err) {
      onToast(`Błąd instalacji ${era.name}: ${err instanceof Error ? err.message : String(err)}`);
    } finally {
      setDownloadingEraId(null);
      setDownloadProgress(0);
      setDownloadStatus(null);
    }
  };

  const langOptions: { id: 'all' | 'en' | 'jp'; label: string }[] = [
    { id: 'all', label: 'Wszystkie' },
    { id: 'en', label: 'EN' },
    { id: 'jp', label: 'JP' },
  ];

  return (
    <div className="pvd-container">
      <div className="pvd-toolbar">
        <div style={{ width: 260 }}>
          <LiquidSegmentedControl
            options={langOptions.map((o) => o.label)}
            selectedIndex={Math.max(0, langOptions.findIndex((o) => o.id === selectedLang))}
            onSelect={(idx) => setSelectedLang(langOptions[idx].id)}
            height={36}
          />
        </div>
        <button
          type="button"
          className="pvd-top-btn pvd-top-btn-ghost"
          style={{ marginLeft: 'auto' }}
          disabled={isLoading || downloadingEraId !== null}
          onClick={() => void loadCatalog(true)}
        >
          {isLoading ? <span className="vault-spinner" style={{ width: 14, height: 14 }} /> : <RefreshIcon size={15} />}
          <span>Odśwież katalog</span>
        </button>
      </div>

      {isLoading && eras.length === 0 ? (
        <div style={{ padding: '72px 0', display: 'flex', flexDirection: 'column', alignItems: 'center', gap: 10 }}>
          <span className="vault-spinner" style={{ width: 26, height: 26 }} />
          <span style={{ fontSize: 13, color: 'var(--text-secondary)' }}>Pobieranie katalogu er…</span>
        </div>
      ) : filtered.length === 0 ? (
        <div style={{ padding: '72px 0', textAlign: 'center', color: 'var(--text-muted)' }}>
          {error ?? 'Brak dostępnych er do wyświetlenia.'}
        </div>
      ) : (
        <div className="pvd-eras-grid">
          {filtered.map((era) => {
            const totalParts = era.parts.length;
            const installedParts = era.parts.filter((p) => installedById.has(p.id.toUpperCase())).length;
            const isFull = totalParts > 0 && installedParts === totalParts;
            const isPartial = installedParts > 0 && installedParts < totalParts;
            const needsUpdate =
              isFull &&
              era.parts.some((p) => {
                const local = installedById.get(p.id.toUpperCase());
                return Boolean(local?.sha256) && Boolean(p.sha256) && local!.sha256.toLowerCase() !== p.sha256.toLowerCase();
              });
            const isDl = downloadingEraId === era.id;
            const enabled = downloadingEraId === null;

            return (
              <div key={era.id} className="pvd-panel" style={{ padding: 18, justifyContent: 'space-between', minHeight: 158 }}>
                <div style={{ display: 'flex', flexDirection: 'column', gap: 6 }}>
                  <div style={{ display: 'flex', justifyContent: 'space-between', alignItems: 'flex-start', gap: 8 }}>
                    <span className="ellipsis-2" style={{ fontSize: 16, fontWeight: 600 }}>{era.name}</span>
                    <span style={{ fontSize: 10.5, fontWeight: 600, padding: '2px 7px', borderRadius: 'var(--r-pill)', background: 'rgba(255,255,255,0.08)', color: 'var(--text-secondary)', flexShrink: 0 }}>
                      {era.language.toUpperCase() === 'JA' ? 'JP' : era.language.toUpperCase()}
                    </span>
                  </div>
                  <span className="tnum" style={{ fontSize: 12.5, color: 'var(--text-secondary)' }}>
                    {`${era.setsCount} setów · ${era.cardsTotal} kart${era.sealedTotal > 0 ? ` · ${era.sealedTotal} produktów` : ''}`}
                  </span>
                  <span className="tnum" style={{ fontSize: 11.5, color: 'var(--text-muted)' }}>
                    {`${formatBytesMb(era.totalSizeBytes)}${era.parts.length > 1 ? ` · ${era.parts.length} części` : ''}`}
                  </span>
                </div>

                {isDl ? (
                  <div style={{ display: 'flex', flexDirection: 'column', gap: 6 }}>
                    <div className="linear-progress">
                      <div className="linear-progress-fill" style={{ width: `${Math.max(2, Math.min(100, downloadProgress * 100))}%` }} />
                    </div>
                    {downloadStatus && <span className="tnum" style={{ fontSize: 11.5, color: 'var(--text-secondary)' }}>{downloadStatus}</span>}
                  </div>
                ) : (
                  <div style={{ display: 'flex', alignItems: 'center', gap: 8 }}>
                    {needsUpdate ? (
                      <button type="button" disabled={!enabled} className="pvd-top-btn pvd-top-btn-primary" style={{ flex: 1 }} onClick={() => void handleDownload(era)}>
                        Aktualizuj
                      </button>
                    ) : isFull ? (
                      <button type="button" disabled className="pvd-top-btn pvd-top-btn-ghost" style={{ flex: 1, opacity: 0.72 }}>
                        Zainstalowano
                      </button>
                    ) : isPartial ? (
                      <button type="button" disabled={!enabled} className="pvd-top-btn pvd-top-btn-primary" style={{ flex: 1 }} onClick={() => void handleDownload(era)}>
                        Doinstaluj
                      </button>
                    ) : (
                      <button type="button" disabled={!enabled} className="pvd-top-btn pvd-top-btn-primary" style={{ flex: 1 }} onClick={() => void handleDownload(era)}>
                        Zainstaluj
                      </button>
                    )}
                    {(isFull || isPartial) && (
                      <button
                        type="button"
                        disabled={!enabled}
                        className="liquid-glass-destructive-icon-btn"
                        style={{ width: 36, height: 36, borderRadius: 10 }}
                        aria-label="Usuń erę"
                        onClick={() => setEraToDelete(era)}
                      >
                        <ClearIcon size={16} />
                      </button>
                    )}
                  </div>
                )}
              </div>
            );
          })}
        </div>
      )}

      <VaultDialog
        open={Boolean(eraToDelete)}
        title={`Usunąć ${eraToDelete?.name ?? ''}?`}
        onDismiss={() => setEraToDelete(null)}
        actions={
          <>
            <button type="button" className="dialog-btn dialog-btn-cancel" onClick={() => setEraToDelete(null)}>Anuluj</button>
            <button
              type="button"
              className="dialog-btn dialog-btn-destructive"
              onClick={async () => {
                const target = eraToDelete;
                setEraToDelete(null);
                if (!target) return;
                try {
                  for (const part of target.parts) await repository.deleteModule(part.id);
                  onToast(`Usunięto erę: ${target.name}`);
                } catch (err) {
                  onToast(`Błąd usuwania: ${err instanceof Error ? err.message : String(err)}`);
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
    </div>
  );
};
