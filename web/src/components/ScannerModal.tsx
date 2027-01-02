import React, { useRef, useState } from 'react';
import { createWorker } from 'tesseract.js';
import type { CardCatalogEntity } from '../domain/types';
import { MediaImage } from './MediaImage';
import { IconCamera, IconClose, IconUpload } from './Icons';

interface ScannerModalProps {
  allCards: CardCatalogEntity[];
  mediaVersion: number;
  onSelectCard: (card: CardCatalogEntity) => void;
  onDismiss: () => void;
}

export const ScannerModal: React.FC<ScannerModalProps> = ({
  allCards,
  mediaVersion,
  onSelectCard,
  onDismiss,
}) => {
  const [status, setStatus] = useState<string>('Wybierz zdjęcie karty lub zrób zdjęcie aparatem.');
  const [busy, setBusy] = useState(false);
  const [matches, setMatches] = useState<CardCatalogEntity[]>([]);
  const [previewSrc, setPreviewSrc] = useState<string | null>(null);
  const fileRef = useRef<HTMLInputElement | null>(null);

  const runOcr = async (file: File) => {
    setBusy(true);
    setMatches([]);
    setPreviewSrc(URL.createObjectURL(file));
    setStatus('Rozpoznawanie tekstu lokalnie (Tesseract OCR)…');
    try {
      const worker = await createWorker('eng');
      const { data } = await worker.recognize(file);
      await worker.terminate();
      const rawText = (data.text || '').toLowerCase();
      const tokens = rawText
        .replace(/[^a-z0-9/\s-]/g, ' ')
        .split(/\s+/)
        .filter((t) => t.length >= 2);
      const numMatch = rawText.match(/\b(\d{1,3})\s*\/\s*(\d{1,3})\b/);

      const scored: Array<{ card: CardCatalogEntity; score: number }> = [];
      for (const c of allCards) {
        let score = 0;
        const cname = c.name.toLowerCase();
        if (numMatch && c.displayNumber.toLowerCase().includes(`${numMatch[1]}/${numMatch[2]}`)) {
          score += 50;
        } else if (numMatch && c.localId.replace(/^0+/, '') === numMatch[1].replace(/^0+/, '')) {
          score += 20;
        }
        if (cname.length >= 3 && rawText.includes(cname)) {
          score += 35;
        } else {
          const words = cname.split(/\s+/).filter((w) => w.length >= 3);
          for (const w of words) {
            if (tokens.includes(w)) score += 10;
          }
        }
        if (score >= 20) scored.push({ card: c, score });
      }
      scored.sort((a, b) => b.score - a.score);
      const top = scored.slice(0, 12).map((s) => s.card);
      setMatches(top);
      setStatus(top.length > 0 ? `Znaleziono ${top.length} dopasowań.` : 'Nie znaleziono pasującej karty. Spróbuj wyraźniejszego zdjęcia.');
    } catch {
      setStatus('Błąd podczas lokalnego skanowania OCR.');
    } finally {
      setBusy(false);
    }
  };

  return (
    <div className="modal-backdrop" onClick={onDismiss}>
      <div className="dialog-card" style={{ maxWidth: 540 }} onClick={(e) => e.stopPropagation()}>
        <div style={{ display: 'flex', justifyContent: 'space-between', alignItems: 'center' }}>
          <h3 style={{ margin: 0, fontSize: 18 }}>Lokalny skaner kart</h3>
          <button className="icon-circle-btn sm" onClick={onDismiss}>
            <IconClose size={16} />
          </button>
        </div>

        <input
          ref={fileRef}
          type="file"
          accept="image/*"
          capture="environment"
          hidden
          onChange={(e) => {
            const f = e.target.files?.[0];
            e.target.value = '';
            if (f) void runOcr(f);
          }}
        />

        {previewSrc && (
          <img
            src={previewSrc}
            alt="Podgląd skanu"
            style={{ width: '100%', maxHeight: 190, objectFit: 'contain', borderRadius: 12, background: '#0a0a0a' }}
          />
        )}

        <div style={{ fontSize: 13, color: 'var(--text-secondary)', textAlign: 'center' }}>{status}</div>

        <button className="btn-primary" disabled={busy} onClick={() => fileRef.current?.click()}>
          {busy ? <IconCamera size={17} /> : <IconUpload size={17} />}
          <span>{busy ? 'Skanowanie…' : 'Zrób zdjęcie / Wybierz z pliku'}</span>
        </button>

        {matches.length > 0 && (
          <div className="cards-grid" style={{ '--cols': 3, '--cols-lg': 3, '--cols-xl': 3, marginTop: 6 } as React.CSSProperties}>
            {matches.map((c) => (
              <button
                key={c.cardId}
                className="item-tile"
                onClick={() => {
                  onSelectCard(c);
                  onDismiss();
                }}
              >
                <div className="card-artwork-box">
                  <MediaImage rawUrl={c.imageUrl} customKey={`card|${c.cardId}`} alt={c.name} mediaVersion={mediaVersion} />
                </div>
                <div className="tile-name">{c.name}</div>
                <div className="tile-meta">{c.setName} · {c.displayNumber}</div>
              </button>
            ))}
          </div>
        )}
      </div>
    </div>
  );
};
