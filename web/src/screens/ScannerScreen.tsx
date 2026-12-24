// 1:1 port of Android ScannerScreen (WebRTC getUserMedia + photo upload fallback + Sobel + dHash + Tesseract)

import React, { useCallback, useEffect, useLayoutEffect, useMemo, useRef, useState } from 'react';
import { createPortal } from 'react-dom';
import { CardCatalogEntity, getCardLanguage, parsePriceType } from '../domain/models';
import { getMediaBlob, isMediaUri, mediaKeyFromUri } from '../data/mediaStore';
import { repository, VaultStateSnapshot } from '../data/repository';
import { ScoredCardMatch } from '../scanner/cardMatcher';
import {
  analyzeCardCanvas,
  CARD_ASPECT_RATIO,
  detectAndCropCard,
  fileToCanvas,
  FRAME_WIDTH_FRACTION,
  NormalizedRect,
} from '../scanner/photoProcessor';
import { hashImageBlob, serializeFingerprint } from '../scanner/visualHasher';
import { SetCardDetailSheet } from '../components/CardDetailSheet';
import { SettingsIconButton } from '../components/Controls';
import { CardArtwork } from '../components/MediaImage';
import { ArrowBackIcon, FlashOffIcon, FlashOnIcon, ScannerIcon, UploadIcon } from '../components/VaultIcons';

export interface ScannerScreenProps {
  vault: VaultStateSnapshot;
  onBack: () => void;
  onNavigateToSettings: () => void;
  onToast: (msg: string) => void;
}

export const ScannerScreen: React.FC<ScannerScreenProps> = ({
  vault,
  onBack,
  onNavigateToSettings,
  onToast,
}) => {
  const videoRef = useRef<HTMLVideoElement>(null);
  const streamRef = useRef<MediaStream | null>(null);
  const containerRef = useRef<HTMLDivElement>(null);
  const uploadInputRef = useRef<HTMLInputElement>(null);
  const indexingCancelledRef = useRef(false);

  const [cameraState, setCameraState] = useState<'loading' | 'ready' | 'denied' | 'unavailable'>('loading');
  const [torchSupported, setTorchSupported] = useState(false);
  const [torchEnabled, setTorchEnabled] = useState(false);
  const [frozenDataUrl, setFrozenDataUrl] = useState<string | null>(null);
  const [isAnalyzing, setIsAnalyzing] = useState(false);
  const [indexingProgress, setIndexingProgress] = useState<[number, number] | null>(null);
  const [topMatches, setTopMatches] = useState<ScoredCardMatch[]>([]);
  const [inspectedCard, setInspectedCard] = useState<CardCatalogEntity | null>(null);
  const [inspectedVariants, setInspectedVariants] = useState<CardCatalogEntity[]>([]);
  const [focusDot, setFocusDot] = useState<{ x: number; y: number } | null>(null);
  const [viewportSize, setViewportSize] = useState({ w: 390, h: 844 });

  const isCameraPaused = Boolean(frozenDataUrl) || topMatches.length > 0 || Boolean(inspectedCard);

  useLayoutEffect(() => {
    const el = containerRef.current;
    if (!el) return;
    const update = () => setViewportSize({ w: el.clientWidth || 390, h: el.clientHeight || 844 });
    update();
    const ro = new ResizeObserver(update);
    ro.observe(el);
    return () => ro.disconnect();
  }, []);

  // Compute exact 63:88 card guide frame matching Android ScannerViewfinderOverlay
  const frameRectPx = useMemo(() => {
    const bottomReserved = 184;
    const topReserved = 104;
    const availableH = Math.max(100, viewportSize.h - bottomReserved - topReserved);
    const desiredW = Math.min(viewportSize.w * FRAME_WIDTH_FRACTION, 420);
    const rawH = desiredW / CARD_ASPECT_RATIO;
    const frameH = Math.min(rawH, availableH * 0.92);
    const frameW = frameH * CARD_ASPECT_RATIO;
    const left = (viewportSize.w - frameW) / 2;
    const top = topReserved + (availableH - frameH) / 2;
    return { left, top, width: frameW, height: frameH };
  }, [viewportSize]);

  const frameNormalized: NormalizedRect = useMemo(
    () => ({
      left: frameRectPx.left / Math.max(1, viewportSize.w),
      top: frameRectPx.top / Math.max(1, viewportSize.h),
      right: (frameRectPx.left + frameRectPx.width) / Math.max(1, viewportSize.w),
      bottom: (frameRectPx.top + frameRectPx.height) / Math.max(1, viewportSize.h),
    }),
    [frameRectPx, viewportSize]
  );

  // Stop camera helper
  const stopCamera = useCallback(() => {
    if (streamRef.current) {
      for (const track of streamRef.current.getTracks()) {
        track.stop();
      }
      streamRef.current = null;
    }
    if (videoRef.current) {
      videoRef.current.srcObject = null;
    }
    setTorchSupported(false);
    setTorchEnabled(false);
  }, []);

  const startCamera = useCallback(async () => {
    if (!navigator.mediaDevices || !navigator.mediaDevices.getUserMedia) {
      setCameraState('unavailable');
      return;
    }
    setCameraState('loading');
    try {
      const stream = await navigator.mediaDevices.getUserMedia({
        video: {
          facingMode: { ideal: 'environment' },
          width: { ideal: 1280 },
          height: { ideal: 720 },
        },
        audio: false,
      });
      streamRef.current = stream;
      const track = stream.getVideoTracks()[0];
      if (track && typeof track.getCapabilities === 'function') {
        const caps = track.getCapabilities() as { torch?: boolean };
        setTorchSupported(Boolean(caps.torch));
      }
      if (videoRef.current) {
        videoRef.current.srcObject = stream;
        await videoRef.current.play().catch(() => undefined);
      }
      setCameraState('ready');
    } catch (err) {
      const name = err instanceof Error ? err.name : '';
      if (name === 'NotAllowedError' || name === 'PermissionDeniedError') {
        setCameraState('denied');
      } else {
        setCameraState('unavailable');
      }
    }
  }, []);

  // Manage camera lifecycle
  useEffect(() => {
    if (isCameraPaused) {
      stopCamera();
      return;
    }
    void startCamera();
    return () => stopCamera();
  }, [isCameraPaused, startCamera, stopCamera]);

  // Background visual dHash indexer for locally stored media
  useEffect(() => {
    indexingCancelledRef.current = false;
    void (async () => {
      const missing = await repository.getCardsMissingVisualHashes();
      const localMissing = missing.filter((c) => isMediaUri(c.imageUrl));
      if (localMissing.length === 0 || indexingCancelledRef.current) return;

      const total = localMissing.length;
      setIndexingProgress([0, total]);
      const batchSize = 20;
      let done = 0;

      for (let i = 0; i < localMissing.length; i += batchSize) {
        if (indexingCancelledRef.current) break;
        const slice = localMissing.slice(i, i + batchSize);
        const hashes = [];
        for (const card of slice) {
          if (indexingCancelledRef.current) break;
          if (!isMediaUri(card.imageUrl)) continue;
          const blob = await getMediaBlob(mediaKeyFromUri(card.imageUrl));
          if (blob) {
            const fp = await hashImageBlob(blob);
            if (fp) {
              const ser = serializeFingerprint(fp);
              hashes.push({
                cardId: card.cardId,
                language: card.language,
                ...ser,
              });
            }
          }
          done += 1;
        }
        if (hashes.length > 0) {
          await repository.saveVisualHashes(hashes);
        }
        if (!indexingCancelledRef.current) {
          setIndexingProgress([done, total]);
        }
        await new Promise((r) => setTimeout(r, 10));
      }
      if (!indexingCancelledRef.current) {
        setIndexingProgress(null);
      }
    })();

    return () => {
      indexingCancelledRef.current = true;
    };
  }, []);

  useEffect(() => {
    const onKey = (e: KeyboardEvent) => {
      if (e.key === 'Escape' && !inspectedCard && topMatches.length === 0) onBack();
    };
    document.addEventListener('keydown', onKey);
    return () => document.removeEventListener('keydown', onKey);
  }, [onBack, inspectedCard, topMatches.length]);

  const toggleTorch = async () => {
    const track = streamRef.current?.getVideoTracks()[0];
    if (!track || !torchSupported) return;
    const next = !torchEnabled;
    try {
      await track.applyConstraints({ advanced: [{ torch: next } as MediaTrackConstraintSet] });
      setTorchEnabled(next);
    } catch {
      setTorchSupported(false);
    }
  };

  const runAnalysisOnCanvas = async (viewportCanvas: HTMLCanvasElement, useFrameCrop: boolean) => {
    setIsAnalyzing(true);
    setFrozenDataUrl(viewportCanvas.toDataURL('image/jpeg', 0.85));
    try {
      const catalogCards = await repository.getCardsForScanner();
      if (catalogCards.length === 0) {
        onToast('Brak kart w lokalnej bazie. Zainstaluj katalog w Ustawieniach.');
        setFrozenDataUrl(null);
        return;
      }
      const visualHashes = await repository.getVisualHashesForScanner();
      const cropped = useFrameCrop
        ? detectAndCropCard(viewportCanvas, frameNormalized)
        : detectAndCropCard(viewportCanvas, { left: 0.04, top: 0.04, right: 0.96, bottom: 0.96 });

      const result = await analyzeCardCanvas({
        cardCanvas: cropped,
        catalogCards,
        visualHashes,
        enableOcr: true,
      });

      if (result.topMatches.length === 0) {
        onToast('Nie rozpoznano karty. Zbliż kartę, popraw światło i spróbuj ponownie.');
        setFrozenDataUrl(null);
      } else if (result.isConfidentSingleMatch && result.topMatches[0]) {
        const picked = result.topMatches[0].card;
        const sibs = await repository.getSiblingPrintVariants(picked);
        setInspectedVariants(sibs);
        setInspectedCard(picked);
      } else {
        setTopMatches(result.topMatches);
      }
    } catch (err) {
      onToast(`Błąd analizy: ${err instanceof Error ? err.message : String(err)}`);
      setFrozenDataUrl(null);
    } finally {
      setIsAnalyzing(false);
    }
  };

  const handleCapture = () => {
    if (isAnalyzing || cameraState !== 'ready' || !videoRef.current) return;
    const video = videoRef.current;
    const vw = video.videoWidth;
    const vh = video.videoHeight;
    if (!vw || !vh) return;

    // Match CSS object-fit: cover crop into viewport aspect ratio
    const canvas = document.createElement('canvas');
    const outW = Math.min(1080, viewportSize.w * 2);
    const outH = Math.round((outW * viewportSize.h) / Math.max(1, viewportSize.w));
    canvas.width = outW;
    canvas.height = outH;
    const ctx = canvas.getContext('2d');
    if (!ctx) return;

    const videoAspect = vw / vh;
    const viewAspect = outW / outH;
    let sx = 0;
    let sy = 0;
    let sw = vw;
    let sh = vh;
    if (videoAspect > viewAspect) {
      sw = vh * viewAspect;
      sx = (vw - sw) / 2;
    } else {
      sh = vw / viewAspect;
      sy = (vh - sh) / 2;
    }
    ctx.drawImage(video, sx, sy, sw, sh, 0, 0, outW, outH);
    void runAnalysisOnCanvas(canvas, true);
  };

  const handlePhotoUpload = async (file: File | null) => {
    if (!file || isAnalyzing) return;
    try {
      const canvas = await fileToCanvas(file);
      await runAnalysisOnCanvas(canvas, false);
    } catch {
      onToast('Nie udało się odczytać wybranego zdjęcia.');
    }
  };

  const resumeCamera = () => {
    setFrozenDataUrl(null);
    setTopMatches([]);
    setInspectedCard(null);
  };

  const eurPlnRate = vault.portfolioSummary.eurPlnRate;
  const priceType = parsePriceType(vault.prefs.priceMetricMode);

  const inspectedOwnedGroup = useMemo(() => {
    if (!inspectedCard) return null;
    const map = new Map(vault.groupedCollection.map((g) => [g.card.cardId, g]));
    const cards = inspectedVariants.length > 0 ? inspectedVariants : [inspectedCard];
    const entries: NonNullable<VaultStateSnapshot['groupedCollection'][number]>['entries'] = [];
    let qty = 0;
    let latest = 0;
    for (const c of cards) {
      const g = map.get(c.cardId);
      if (g) {
        entries.push(...g.entries);
        qty += g.totalQuantity;
        latest = Math.max(latest, g.latestAddedAt);
      }
    }
    return entries.length > 0 ? { card: inspectedCard, entries, totalQuantity: qty, latestAddedAt: latest } : null;
  }, [inspectedCard, inspectedVariants, vault.groupedCollection]);

  return (
    <>
      <div className="fullscreen-overlay-backdrop" style={{ zIndex: 520 }} />
      <div
        ref={containerRef}
        className="fullscreen-overlay"
        style={{ zIndex: 530, background: '#000000' }}
      >
        <input
          ref={uploadInputRef}
          type="file"
          accept="image/*"
          style={{ display: 'none' }}
          onChange={(e) => {
            void handlePhotoUpload(e.target.files?.[0] ?? null);
            e.target.value = '';
          }}
        />

        {/* Camera Video Feed or Frozen Snapshot */}
        {cameraState === 'ready' || cameraState === 'loading' || frozenDataUrl ? (
          <div
            style={{ position: 'relative', width: '100%', height: '100%', overflow: 'hidden', background: '#000000' }}
            onClick={(e) => {
              if (cameraState !== 'ready' || isCameraPaused) return;
              const rect = e.currentTarget.getBoundingClientRect();
              const dot = { x: e.clientX - rect.left, y: e.clientY - rect.top };
              setFocusDot(dot);
              setTimeout(() => setFocusDot(null), 900);
            }}
          >
            <video
              ref={videoRef}
              autoPlay
              playsInline
              muted
              style={{
                width: '100%',
                height: '100%',
                objectFit: 'cover',
                display: frozenDataUrl ? 'none' : 'block',
              }}
            />

            {frozenDataUrl && (
              <img
                src={frozenDataUrl}
                alt="Zdjęcie karty"
                style={{ width: '100%', height: '100%', objectFit: 'cover', display: 'block' }}
              />
            )}

            {/* Dark scrim cutout using box-shadow trick (super smooth on Safari & Chrome!) */}
            <div
              style={{
                position: 'absolute',
                left: frameRectPx.left,
                top: frameRectPx.top,
                width: frameRectPx.width,
                height: frameRectPx.height,
                borderRadius: 18,
                boxShadow: '0 0 0 9999px rgba(0, 0, 0, 0.72)',
                border: isAnalyzing ? '2px solid rgba(255,255,255,0.55)' : '1.5px solid rgba(255,255,255,0.35)',
                overflow: 'hidden',
                pointerEvents: 'none',
              }}
            >
              {isAnalyzing && (
                <div className="scanner-aurora-layer">
                  <div className="scanner-aurora-blob-1" />
                  <div className="scanner-aurora-blob-2" />
                  <div className="scanner-aurora-silk" />
                </div>
              )}
            </div>

            {focusDot && (
              <div
                style={{
                  position: 'absolute',
                  left: focusDot.x - 28,
                  top: focusDot.y - 28,
                  width: 56,
                  height: 56,
                  borderRadius: '50%',
                  border: '1.6px solid rgba(255, 255, 255, 0.88)',
                  pointerEvents: 'none',
                }}
              />
            )}

            {/* Indexing progress pill */}
            {indexingProgress && (
              <div
                style={{
                  position: 'absolute',
                  top: `calc(${68}px + var(--safe-top))`,
                  left: '50%',
                  transform: 'translateX(-50%)',
                  background: 'rgba(0,0,0,0.55)',
                  borderRadius: 'var(--r-pill)',
                  padding: '6px 13px',
                  display: 'flex',
                  alignItems: 'center',
                  gap: 8,
                }}
              >
                <span className="vault-spinner" style={{ width: 12, height: 12, borderWidth: 1.5 }} />
                <span className="tnum" style={{ fontSize: 11, fontWeight: 500, color: 'var(--text-primary)' }}>
                  Indeksowanie {indexingProgress[0]}/{indexingProgress[1]}
                </span>
              </div>
            )}

            {/* Plain hint text directly below frame */}
            <div
              style={{
                position: 'absolute',
                top: frameRectPx.top + frameRectPx.height + 14,
                left: 0,
                right: 0,
                textAlign: 'center',
                fontSize: 12.5,
                fontWeight: 500,
                color: 'rgba(255, 255, 255, 0.88)',
                pointerEvents: 'none',
              }}
            >
              {isAnalyzing ? 'Analizowanie karty…' : 'Wyrównaj kartę w ramce'}
            </div>

            {/* Bottom white 74px shutter button */}
            <div
              style={{
                position: 'absolute',
                left: 0,
                right: 0,
                bottom: 'calc(24px + var(--safe-bottom))',
                display: 'flex',
                alignItems: 'center',
                justifyContent: 'center',
              }}
            >
              <button
                type="button"
                className="scanner-shutter-btn"
                disabled={isAnalyzing || cameraState !== 'ready'}
                aria-label="Zrób zdjęcie karty"
                onClick={handleCapture}
              >
                {isAnalyzing && (
                  <span
                    className="vault-spinner"
                    style={{ width: 28, height: 28, borderWidth: 2.5, color: 'var(--obsidian-bg)', borderColor: 'rgba(0,0,0,0.2)', borderTopColor: '#000000' }}
                  />
                )}
              </button>
            </div>
          </div>
        ) : (
          /* Permission denied or no camera (e.g. desktop PC) -> clean iOS card + file upload! */
          <div
            style={{
              width: '100%',
              height: '100%',
              display: 'flex',
              alignItems: 'center',
              justifyContent: 'center',
              padding: 24,
              background: 'var(--obsidian-bg)',
            }}
          >
            <div
              style={{
                width: '100%',
                maxWidth: 400,
                borderRadius: 26,
                background: 'var(--vault-surface)',
                border: '0.5px solid rgba(255,255,255,0.12)',
                padding: '28px 24px',
                display: 'flex',
                flexDirection: 'column',
                alignItems: 'center',
                gap: 12,
                textAlign: 'center',
              }}
            >
              <div
                style={{
                  width: 64,
                  height: 64,
                  borderRadius: '50%',
                  background: 'rgba(255,255,255,0.08)',
                  display: 'flex',
                  alignItems: 'center',
                  justifyContent: 'center',
                }}
              >
                <ScannerIcon size={28} />
              </div>
              <h2 style={{ margin: 0, fontSize: 19, fontWeight: 600, color: 'var(--text-primary)' }}>
                {cameraState === 'denied' ? 'Wymagany dostęp do aparatu' : 'Aparat niedostępny'}
              </h2>
              <p style={{ margin: 0, fontSize: 14, color: 'var(--text-secondary)' }}>
                {cameraState === 'denied'
                  ? 'Zezwól na dostęp do aparatu w ustawieniach przeglądarki lub wybierz zdjęcie karty z dysku.'
                  : 'To urządzenie nie udostępnia kamery. Możesz przesłać zdjęcie karty z komputera lub galerii.'}
              </p>
              <div style={{ width: '100%', display: 'flex', flexDirection: 'column', gap: 8, marginTop: 6 }}>
                <button
                  type="button"
                  className="liquid-glass-white-btn"
                  style={{ width: '100%', height: 46 }}
                  onClick={() => uploadInputRef.current?.click()}
                >
                  <UploadIcon size={18} />
                  <span>Wybierz zdjęcie karty</span>
                </button>
                {cameraState === 'denied' && (
                  <button
                    type="button"
                    className="liquid-glass-tinted-btn"
                    style={{ width: '100%', height: 42 }}
                    onClick={() => void startCamera()}
                  >
                    Spróbuj ponownie
                  </button>
                )}
              </div>
            </div>
          </div>
        )}

        {/* Top floating HUD */}
        <div
          style={{
            position: 'absolute',
            top: 0,
            left: 0,
            right: 0,
            padding: 'calc(10px + var(--safe-top)) 16px 10px',
            display: 'flex',
            alignItems: 'center',
            justifyContent: 'space-between',
            gap: 10,
            zIndex: 5,
          }}
        >
          <div style={{ display: 'flex', alignItems: 'center', gap: 10 }}>
            <button
              type="button"
              className="liquid-glass-icon-btn"
              style={{ width: 40, height: 40 }}
              aria-label="Wróć"
              onClick={onBack}
            >
              <ArrowBackIcon size={19} />
            </button>
            <h1 style={{ margin: 0, fontSize: 20, fontWeight: 600, color: '#FFFFFF' }}>Skaner</h1>
          </div>

          <div style={{ display: 'flex', alignItems: 'center', gap: 8 }}>
            <button
              type="button"
              className="settings-icon-btn"
              aria-label="Wybierz zdjęcie z galerii"
              onClick={() => uploadInputRef.current?.click()}
            >
              <UploadIcon size={19} />
            </button>
            {torchSupported && (
              <button
                type="button"
                className="settings-icon-btn"
                style={{
                  background: torchEnabled ? 'rgba(255,255,255,0.22)' : 'rgba(255,255,255,0.09)',
                }}
                aria-label={torchEnabled ? 'Wyłącz latarkę' : 'Włącz latarkę'}
                onClick={() => void toggleTorch()}
              >
                {torchEnabled ? <FlashOnIcon size={19} /> : <FlashOffIcon size={19} />}
              </button>
            )}
            <SettingsIconButton onClick={onNavigateToSettings} />
          </div>
        </div>
      </div>

      {/* Top 3 Candidates Sheet */}
      {topMatches.length > 0 && !inspectedCard &&
        createPortal(
          <div className="sheet-backdrop" onClick={resumeCamera}>
            <div className="sheet-container" onClick={(e) => e.stopPropagation()} role="dialog" aria-modal="true">
              <div className="sheet-drag-handle"><span /></div>
              <div className="vault-scroll sheet-body" style={{ gap: 12 }}>
                <h2 style={{ margin: 0, fontSize: 20, fontWeight: 600, color: 'var(--text-primary)' }}>
                  Najlepsze dopasowania
                </h2>
                {topMatches.map((m, idx) => (
                  <button
                    key={m.card.cardId}
                    type="button"
                    onClick={async () => {
                      const sibs = await repository.getSiblingPrintVariants(m.card);
                      setInspectedVariants(sibs);
                      setInspectedCard(m.card);
                    }}
                    style={{
                      width: '100%',
                      borderRadius: 18,
                      padding: 10,
                      background: idx === 0 ? 'rgba(255, 255, 255, 0.12)' : 'var(--vault-surface)',
                      border: idx === 0 ? '0.5px solid rgba(255, 255, 255, 0.34)' : '0.5px solid rgba(255, 255, 255, 0.08)',
                      display: 'flex',
                      alignItems: 'center',
                      gap: 12,
                      textAlign: 'left',
                    }}
                  >
                    <div style={{ width: 54, flexShrink: 0 }}>
                      <CardArtwork card={m.card} />
                    </div>
                    <div style={{ flex: 1, minWidth: 0, display: 'flex', flexDirection: 'column', gap: 3 }}>
                      <span className="ellipsis-2" style={{ fontSize: 14, fontWeight: 600, color: 'var(--text-primary)' }}>
                        {m.card.name}
                      </span>
                      <span className="ellipsis-1" style={{ fontSize: 12, color: 'var(--text-secondary)' }}>
                        {m.card.setName}
                      </span>
                      <span className="tnum" style={{ fontSize: 11, color: 'var(--text-muted)' }}>
                        {m.card.displayNumber || m.card.localId}
                      </span>
                    </div>
                  </button>
                ))}
              </div>
            </div>
          </div>,
          document.body
        )}

      {/* Detail Sheet */}
      {inspectedCard && (
        <SetCardDetailSheet
          card={inspectedCard}
          variantCards={inspectedVariants}
          ownedGroup={inspectedOwnedGroup}
          eurPlnRate={eurPlnRate}
          priceType={priceType}
          showLanguageRow={getCardLanguage(inspectedCard) === 'JAPANESE'}
          onDismiss={resumeCamera}
          onConfirmAdd={(c, v, cond, qty, price) => {
            void repository.addCardToCollection({ card: c, variant: v, condition: cond, quantity: qty, purchasePricePln: price });
          }}
          onConfirmEdit={(entryId, v, cond, qty, price) => {
            void repository.updateCollectionEntry({ entryId, variant: v, condition: cond, quantity: qty, purchasePricePln: price });
          }}
          onSetManualPrice={(cardId, p) => {
            void repository.setManualCardPricePln(cardId, p);
          }}
          onDeleteEntry={(entryId) => {
            void repository.deleteCollectionEntry(entryId);
          }}
          onToast={onToast}
        />
      )}
    </>
  );
};
