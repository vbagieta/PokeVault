import { useImageUrl } from '../../core';

interface MediaImageProps {
  path: string | null | undefined;
  alt: string;
  className?: string;
  fallbackSrc?: string;
}

export function MediaImage({ path, alt, className, fallbackSrc }: MediaImageProps) {
  const url = useImageUrl(path);
  const src = url ?? fallbackSrc ?? null;

  if (!src) {
    return (
      <div
        className={className}
        style={{
          display: 'flex',
          alignItems: 'center',
          justifyContent: 'center',
          color: 'var(--text-muted)',
          fontSize: '11px',
          padding: '8px',
          textAlign: 'center',
        }}
      >
        Brak zdjęcia
      </div>
    );
  }

  return <img src={src} alt={alt} className={className} loading="lazy" decoding="async" />;
}
