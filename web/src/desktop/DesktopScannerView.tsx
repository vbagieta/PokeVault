// Dedicated Desktop Scanner View (Drag-and-drop photo zone + optional webcam + Top 3 matches panel)

import React, { useCallback, useEffect, useRef, useState } from 'react';
import { CardCatalogEntity } from '../domain/models';
import { getMediaBlob, isMediaUri, mediaKeyFromUri } from '../data/mediaStore';
import { repository } from '../data/repository';
import { ScoredCardMatch } from '../scanner/cardMatcher';
import { analyzeCardCanvas, detectAndCropCard, fileToCanvas } from '../scanner/photoProcessor';
import { hashImageBlob, serializeFingerprint } from '../scanner/visualHasher';
import { CardArtwork } from '../components/MediaImage';
import { ScannerIcon, UploadIcon } from '../components/VaultIcons';

export const DesktopScannerView: React.FC<{
  onSelectCard: (card: CardCatalogEntity) => void;
  onToast: (msg: string) => void;
}> = ({ onSelectCard, onToast }) => {
  const fileRef = useRef<HTMLInputElement>(null);
  const videoRef = useRef<HTMLVideoElement>(null);
  const streamRef = useRef<MediaStream | null>(null);
  const cancelledRef = useRef(false);

  const [dragging, setDragging] = useState(false);
  const [webcamActive, setWebcamActive] = useState(false);
  const [previewUrl, setPreviewUrl] = useState<string | null>(null);
  const [isAnalyzing, setIsAnalyzing] = useState(false);
  const [matches, setMatches] = useState<ScoredCardMatch[]>([]);
  const [detectedInfo, setDetectedInfo] = useState<{ number: string | null; name: string | null } | null>(null);
  const [indexing, setIndexing] = useState<[number, number] | null>(null);

  const stopWebcam = useCallback(() => {
    if (streamRef.current) {
      streamRef.current.getTracks().forEach((t) => t.stop());
      streamRef.current = null;
    }
    if (videoRef.current) videoRef.current.srcObject = null;
    setWebcamActive(false);
  }, []);

  useEffect(() => {
    cancelledRef.current = false;
    void (async () => {
      const missing = (await repository.getCardsMissingVisualHashes()).filter((c) => isMediaUri(c.imageUrl));
      if (missing.length === 0 || cancelledRef.current) return;
      setIndexing([0, missing.length]);
      let done = 0;
      for (let i = 0; i < missing.length; i += 20) {
        if (cancelledRef.current) break;
        const batch = [];
        for (const card of missing.slice(i, i + 20)) {
          if (!isMediaUri(card.imageUrl)) continue;
          const blob = await getMediaBlob(mediaKeyFromUri(card.imageUrl));
          if (blob) {
            const fp = await hashImageBlob(blob);
            if (fp) batch.push({ cardId: card.cardId, language: card.language, ...serializeFingerprint(fp) });
          }
          done += 1;
        }
        if (batch.length > 0) await repository.saveVisualHashes(batch);
        if (!cancelledRef.current) setIndexing([done, missing.length]);
        await new Promise((r) => setTimeout(r, 10));
      }
      if (!cancelledRef.current) setIndexing(null);
    })();
    return () => {
      cancelledRef.current = true;
      stopWebcam();
    };
  }, [stopWebcam]);

  const runAnalysis = async (canvas: HTMLCanvasElement, cropFrame: boolean) => {
    setIsAnalyzing(true);
    setMatches([]);
    setDetectedInfo(null);
    setPreviewUrl(canvas.toDataURL('image/jpeg', 0.85));
    try {
      const catalogCards = await repository.getCardsForScanner();
      if (catalogCards.length === 0) {
        onToast('Brak kart w lokalnej bazie. Zainstaluj katalog w zakładce Katalogi kart.');
        return;
      }
      const visualHashes = await repository.getVisualHashesForScanner();
      const cropped = cropFrame
        ? detectAndCropCard(canvas)
        : detectAndCropCard(canvas, { left: 0.04, top: 0.04, right: 0.96, bottom: 0.96 });
      const res = await analyzeCardCanvas({ cardCanvas: cropped, catalogCards, visualHashes, enableOcr: true });
      setDetectedInfo({ number: res.detectedNumber, name: res.detectedName });
      setMatches(res.topMatches);
      if (res.topMatches.length === 0) {
        onToast('Nie rozpoznano karty. Spróbuj wyraźniejszego zdjęcia przy dobrym świetle.');
      } else if (res.isConfidentSingleMatch && res.topMatches[0]) {
        onSelectCard(res.topMatches[0].card);
      }
    } catch (err) {
      onToast(`Błąd skanowania: ${err instanceof Error ? err.message : String(err)}`);
    } finally {
      setIsAnalyzing(false);
    }
  };

  const handleFile = async (file: File | null) => {
    if (!file || isAnalyzing) return;
    stopWebcam();
    try {
      const canvas = await fileToCanvas(file);
      await runAnalysis(canvas, false);
    } catch {
      onToast('Nie udało się odczytać wybranego pliku obrazu.');
    }
  };

  const startWebcam = async () => {
    if (!navigator.mediaDevices?.getUserMedia) {
      onToast('Brak dostępu do kamery w tej przeglądarce.');
      return;
    }
    try {
      const stream = await navigator.mediaDevices.getUserMedia({ video: { facingMode: 'environment' }, audio: false });
      streamRef.current = stream;
      setWebcamActive(true);
      setPreviewUrl(null);
      requestAnimationFrame(() => {
        if (videoRef.current) {
          videoRef.current.srcObject = stream;
          void videoRef.current.play().catch(() => undefined);
        }
      });
    } catch {
      onToast('Nie udało się uruchomić kamery.');
    }
  };

  const captureWebcam = () => {
    const v = videoRef.current;
    if (!v || !v.videoWidth || !v.videoHeight) return;
    const c = document.createElement('canvas');
    c.width = v.videoWidth;
    c.height = v.videoHeight;
    c.getContext('2d')?.drawImage(v, 0, 0);
    stopWebcam();
    void runAnalysis(c, true);
  };

  return (
    <div className="pvd-container" style={{ maxWidth: 1120 }}>
      <input
        ref={fileRef}
        type="file"
        accept="image/*"
        style={{ display: 'none' }}
        onChange={(e) => {
          void handleFile(e.target.files?.[0] ?? null);
          e.target.value = '';
        }}
      />

      {indexing && (
        <div className="pvd-panel" style={{ flexDirection: 'row', alignItems: 'center', gap: 10, padding: '10px 16px' }}>
          <span className="vault-spinner" style={{ width: 15, height: 15 }} />
          <span className="tnum" style={{ fontSize: 12.5, color: 'var(--text-secondary)' }}>
            Indeksowanie wizualne lokalnych kart: {indexing[0]} / {indexing[1]}
          </span>
        </div>
      )}

      <div className="pvd-scanner-grid">
        {/* Left: Dropzone or Webcam */}
        <div
          className={`pvd-dropzone ${dragging ? 'dragging' : ''}`}
          onDragOver={(e) => {
            e.preventDefault();
            setDragging(true);
          }}
          onDragLeave={() => setDragging(false)}
          onDrop={(e) => {
            e.preventDefault();
            setDragging(false);
            const f = e.dataTransfer.files[0];
            if (f && f.type.startsWith('image/')) void handleFile(f);
          }}
        >
          {webcamActive ? (
            <div style={{ width: '100%', display: 'flex', flexDirection: 'column', gap: 12, alignItems: 'center' }}>
              <video ref={videoRef} autoPlay playsInline muted style={{ width: '100%', maxHeight: 380, borderRadius: 14, objectFit: 'cover', background: '#000' }} />
              <div style={{ display: 'flex', gap: 8 }}>
                <button type="button" className="pvd-top-btn pvd-top-btn-primary" onClick={captureWebcam}>
                  Zrób zdjęcie i skanuj
                </button>
                <button type="button" className="pvd-top-btn pvd-top-btn-ghost" onClick={stopWebcam}>
                  Wyłącz kamerę
                </button>
              </div>
            </div>
          ) : previewUrl ? (
            <div style={{ width: '100%', display: 'flex', flexDirection: 'column', gap: 14, alignItems: 'center' }}>
              <div style={{ position: 'relative', borderRadius: 14, overflow: 'hidden', maxHeight: 360 }}>
                <img src={previewUrl} alt="Skanowana karta" style={{ maxHeight: 360, maxWidth: '100%', display: 'block', borderRadius: 14 }} />
                {isAnalyzing && (
                  <div className="scanner-aurora-layer">
                    <div className="scanner-aurora-blob-1" />
                    <div className="scanner-aurora-blob-2" />
                    <div className="scanner-aurora-silk" />
                  </div>
                )}
              </div>
              <div style={{ display: 'flex', gap: 8 }}>
                <button type="button" disabled={isAnalyzing} className="pvd-top-btn pvd-top-btn-primary" onClick={() => fileRef.current?.click()}>
                  <UploadIcon size={16} />
                  <span>Wybierz inne zdjęcie</span>
                </button>
                <button type="button" disabled={isAnalyzing} className="pvd-top-btn pvd-top-btn-ghost" onClick={() => void startWebcam()}>
                  <ScannerIcon size={16} />
                  <span>Użyj kamery</span>
                </button>
              </div>
            </div>
          ) : (
            <>
              <div style={{ width: 64, height: 64, borderRadius: '50%', background: 'rgba(255,255,255,0.08)', display: 'flex', alignItems: 'center', justifyContent: 'center' }}>
                <ScannerIcon size={28} />
              </div>
              <div style={{ display: 'flex', flexDirection: 'column', gap: 4 }}>
                <h2 style={{ margin: 0, fontSize: 18, fontWeight: 600 }}>Przeciągnij zdjęcie karty tutaj</h2>
                <span style={{ fontSize: 13.5, color: 'var(--text-secondary)' }}>
                  Analiza lokalna: wykrywanie krawędzi 63:88, dHash + OCR (EN / JP)
                </span>
              </div>
              <div style={{ display: 'flex', gap: 10, marginTop: 6 }}>
                <button type="button" className="pvd-top-btn pvd-top-btn-primary" onClick={() => fileRef.current?.click()}>
                  <UploadIcon size={16} />
                  <span>Wybierz plik</span>
                </button>
                <button type="button" className="pvd-top-btn pvd-top-btn-ghost" onClick={() => void startWebcam()}>
                  <ScannerIcon size={16} />
                  <span>Otwórz kamerę</span>
                </button>
              </div>
            </>
          )}
        </div>

        {/* Right: Results */}
        <div className="pvd-panel" style={{ minHeight: 280 }}>
          <h3 style={{ margin: 0, fontSize: 15, fontWeight: 600 }}>
            {isAnalyzing ? 'Analizowanie karty…' : 'Wyniki dopasowania'}
          </h3>
          {detectedInfo && (detectedInfo.name || detectedInfo.number) && (
            <div style={{ fontSize: 12, color: 'var(--text-muted)' }}>
              {detectedInfo.name ? `Nazwa OCR: ${detectedInfo.name}` : ''}
              {detectedInfo.name && detectedInfo.number ? ' · ' : ''}
              {detectedInfo.number ? `Numer OCR: ${detectedInfo.number}` : ''}
            </div>
          )}

          {isAnalyzing ? (
            <div style={{ padding: '48px 0', display: 'flex', flexDirection: 'column', alignItems: 'center', gap: 10 }}>
              <span className="vault-spinner" style={{ width: 24, height: 24 }} />
              <span style={{ fontSize: 12.5, color: 'var(--text-secondary)' }}>Dopasowywanie do lokalnej bazy…</span>
            </div>
          ) : matches.length === 0 ? (
            <div style={{ padding: '48px 0', textAlign: 'center', fontSize: 13, color: 'var(--text-muted)' }}>
              Prześlij zdjęcie karty lub zrób ujęcie z kamery, aby zobaczyć 3 najlepsze dopasowania.
            </div>
          ) : (
            <div style={{ display: 'flex', flexDirection: 'column', gap: 10 }}>
              {matches.map((m, idx) => (
                <button
                  key={m.card.cardId}
                  type="button"
                  onClick={() => onSelectCard(m.card)}
                  style={{
                    width: '100%',
                    borderRadius: 14,
                    padding: 10,
                    background: idx === 0 ? 'rgba(255,255,255,0.1)' : 'rgba(255,255,255,0.03)',
                    border: idx === 0 ? '1px solid rgba(255,255,255,0.28)' : '1px solid rgba(255,255,255,0.07)',
                    display: 'flex',
                    alignItems: 'center',
                    gap: 12,
                    textAlign: 'left',
                  }}
                >
                  <div style={{ width: 52, flexShrink: 0 }}>
                    <CardArtwork card={m.card} />
                  </div>
                  <div style={{ flex: 1, minWidth: 0, display: 'flex', flexDirection: 'column', gap: 3 }}>
                    <span className="ellipsis-2" style={{ fontSize: 13.5, fontWeight: 600 }}>{m.card.name}</span>
                    <span className="ellipsis-1" style={{ fontSize: 12, color: 'var(--text-secondary)' }}>{m.card.setName}</span>
                    <span className="tnum" style={{ fontSize: 11, color: 'var(--text-muted)' }}>
                      {m.card.displayNumber} · dopasowanie ~{m.confidencePercent}%
                    </span>
                  </div>
                </button>
              ))}
            </div>
          )}
        </div>
      </div>
    </div>
  );
};
