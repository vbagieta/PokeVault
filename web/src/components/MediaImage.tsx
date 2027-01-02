import React, { useEffect, useState } from 'react';
import { resolveImageUrl } from '../utils/media';

interface MediaImageProps {
  rawUrl?: string | null;
  customKey?: string | null;
  tcgplayerId?: number | null;
  preferHiRes?: boolean;
  alt: string;
  className?: string;
  style?: React.CSSProperties;
  fallbackLabel?: string;
  mediaVersion?: number;
  onResolvedUrl?: (url: string | null) => void;
}

export const MediaImage: React.FC<MediaImageProps> = ({
  rawUrl,
  customKey,
  tcgplayerId,
  preferHiRes = false,
  alt,
  className,
  style,
  fallbackLabel,
  mediaVersion = 0,
  onResolvedUrl,
}) => {
  const [url, setUrl] = useState<string | null>(null);
  const [error, setError] = useState(false);

  useEffect(() => {
    let active = true;
    setError(false);
    void resolveImageUrl(rawUrl, customKey, tcgplayerId, preferHiRes).then((resolved) => {
      if (!active) return;
      setUrl(resolved);
      onResolvedUrl?.(resolved);
    });
    return () => {
      active = false;
    };
  }, [rawUrl, customKey, tcgplayerId, preferHiRes, mediaVersion]);

  if (!url || error) {
    return (
      <div
        className={className}
        style={{
          display: 'flex',
          alignItems: 'center',
          justifyContent: 'center',
          color: '#666',
          fontSize: 11,
          fontWeight: 600,
          textAlign: 'center',
          padding: 8,
          width: '100%',
          height: '100%',
          ...style,
        }}
      >
        {fallbackLabel || 'Brak grafiki'}
      </div>
    );
  }

  return (
    <img
      src={url}
      alt={alt}
      loading="lazy"
      decoding="async"
      className={className}
      style={style}
      onError={() => setError(true)}
    />
  );
};
