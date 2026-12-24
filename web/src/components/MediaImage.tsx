import React, { useEffect, useState } from 'react';
import {
  CardCatalogEntity,
  cardHighResUrl,
  cardThumbnailUrl,
  SealedProductEntity,
  SetEntity,
  setLogoImageUrl,
  setSymbolImageUrl,
} from '../domain/models';
import { acquireMediaUrl, isMediaUri, releaseMediaUrl } from '../data/mediaStore';
import { extractDominantColorFromImage, getCachedDominantColor } from '../utils/colorExtractor';

export function useMediaUrl(rawUri: string | null | undefined): string | null {
  const [resolved, setResolved] = useState<string | null>(() => {
    if (!rawUri) return null;
    return isMediaUri(rawUri) ? null : rawUri;
  });

  useEffect(() => {
    if (!rawUri) {
      setResolved(null);
      return;
    }
    if (!isMediaUri(rawUri)) {
      setResolved(rawUri);
      return;
    }
    let cancelled = false;
    acquireMediaUrl(rawUri).then((url) => {
      if (!cancelled) setResolved(url);
    });
    return () => {
      cancelled = true;
      releaseMediaUrl(rawUri);
    };
  }, [rawUri]);

  return resolved;
}

export const CardArtwork: React.FC<{
  card: CardCatalogEntity;
  highRes?: boolean;
  className?: string;
  style?: React.CSSProperties;
  dim?: boolean;
  children?: React.ReactNode;
}> = ({ card, highRes = false, className = '', style, dim = false, children }) => {
  const raw = highRes ? cardHighResUrl(card) : cardThumbnailUrl(card);
  const url = useMediaUrl(raw);
  const [failed, setFailed] = useState(false);

  useEffect(() => {
    setFailed(false);
  }, [url]);

  return (
    <div className={`card-artwork ${className}`} style={style}>
      {url && !failed ? (
        <img
          src={url}
          alt={`${card.name} ${card.displayNumber}`}
          loading="lazy"
          decoding="async"
          style={dim ? { opacity: 0.58 } : undefined}
          onError={() => setFailed(true)}
        />
      ) : (
        <div
          style={{
            width: '100%',
            height: '100%',
            padding: 5,
            display: 'flex',
            flexDirection: 'column',
            justifyContent: 'space-between',
            alignItems: 'flex-start',
            textAlign: 'left',
            opacity: dim ? 0.58 : 1,
          }}
        >
          <span
            className="tnum ellipsis-1"
            style={{ fontSize: 9, lineHeight: '11px', color: 'var(--cyan-accent)', width: '100%' }}
          >
            {card.displayNumber}
          </span>
          <span
            className="ellipsis-2"
            style={{
              fontSize: 10,
              lineHeight: '12px',
              fontWeight: 600,
              color: 'var(--text-primary)',
              width: '100%',
            }}
          >
            {card.name}
          </span>
          <span
            className="ellipsis-1"
            style={{ fontSize: 8, lineHeight: '10px', color: 'var(--text-muted)', width: '100%' }}
          >
            {card.setName}
          </span>
        </div>
      )}
      {children}
    </div>
  );
};

export const SealedArtwork: React.FC<{
  sealed: SealedProductEntity;
  className?: string;
  style?: React.CSSProperties;
  children?: React.ReactNode;
}> = ({ sealed, className = '', style, children }) => {
  const url = useMediaUrl(sealed.imageUrl?.trim() || null);
  const [failed, setFailed] = useState(false);

  useEffect(() => {
    setFailed(false);
  }, [url]);

  const showImg = Boolean(url && !failed);
  return (
    <div className={`sealed-artwork ${showImg ? 'has-image' : ''} ${className}`} style={style}>
      {showImg ? (
        <img
          src={url!}
          alt={sealed.name}
          loading="lazy"
          decoding="async"
          onError={() => setFailed(true)}
        />
      ) : (
        <div
          style={{
            width: '100%',
            height: '100%',
            padding: 8,
            display: 'flex',
            flexDirection: 'column',
            justifyContent: 'center',
            alignItems: 'center',
            textAlign: 'center',
            gap: 2,
          }}
        >
          <span
            className="ellipsis-1"
            style={{ fontSize: 10.5, fontWeight: 500, color: 'var(--cyan-accent)', maxWidth: '100%' }}
          >
            {sealed.setCode}
          </span>
          <span
            className="ellipsis-2"
            style={{ fontSize: 12, lineHeight: '15px', fontWeight: 500, color: 'var(--text-primary)' }}
          >
            {sealed.name}
          </span>
        </div>
      )}
      {children}
    </div>
  );
};

export const SetIconBadge: React.FC<{
  set: SetEntity;
  width?: number;
  height?: number;
  onDominantColor?: (color: string | null) => void;
}> = ({ set, width = 64, height = 38, onDominantColor }) => {
  const logoRaw = setLogoImageUrl(set);
  const symbolRaw = setSymbolImageUrl(set);
  const [logoFailed, setLogoFailed] = useState(false);
  const [symbolFailed, setSymbolFailed] = useState(false);

  useEffect(() => {
    setLogoFailed(false);
  }, [logoRaw]);
  useEffect(() => {
    setSymbolFailed(false);
  }, [symbolRaw]);

  const activeRaw = logoRaw && !logoFailed ? logoRaw : symbolRaw && !symbolFailed ? symbolRaw : null;
  const isSymbol = Boolean(activeRaw && activeRaw === symbolRaw && (!logoRaw || logoFailed));
  const resolvedUrl = useMediaUrl(activeRaw);

  useEffect(() => {
    if (!onDominantColor) return;
    if (!activeRaw || isSymbol) {
      onDominantColor(null);
      return;
    }
    const cached = getCachedDominantColor(activeRaw);
    if (cached) onDominantColor(cached);
  }, [activeRaw, isSymbol, onDominantColor]);

  return (
    <div
      style={{
        width,
        height,
        display: 'flex',
        alignItems: 'center',
        justifyContent: 'center',
        flexShrink: 0,
      }}
    >
      {resolvedUrl ? (
        <img
          src={resolvedUrl}
          alt={`Logo setu ${set.name}`}
          crossOrigin="anonymous"
          loading="lazy"
          decoding="async"
          style={{
            maxWidth: '100%',
            maxHeight: '100%',
            objectFit: 'contain',
            padding: isSymbol ? '5px 8px' : '2px',
            borderRadius: 6,
            filter: isSymbol ? 'brightness(0) invert(0.88)' : undefined,
          }}
          onLoad={(e) => {
            if (!isSymbol && onDominantColor && activeRaw) {
              onDominantColor(extractDominantColorFromImage(activeRaw, e.currentTarget));
            } else if (onDominantColor) {
              onDominantColor(null);
            }
          }}
          onError={() => {
            if (!isSymbol) setLogoFailed(true);
            else {
              setSymbolFailed(true);
              onDominantColor?.(null);
            }
          }}
        />
      ) : (
        <img
          src="./pokemon_tcg_logo_fallback.png"
          alt="Pokémon TCG"
          style={{
            maxWidth: '100%',
            maxHeight: '100%',
            objectFit: 'contain',
            padding: 2,
          }}
        />
      )}
    </div>
  );
};
