import { useImageUrl } from '../../core';

interface MediaImageProps {
  path: string | null | undefined;
  alt: string;
  className?: string;
  fallbackSrc?: string;
  eager?: boolean;
}

export function MediaImage({ path, alt, className, fallbackSrc, eager = false }: MediaImageProps) {
  const url = useImageUrl(path);
  const src = url ?? fallbackSrc ?? null;

  if (url === undefined && !fallbackSrc) {
    return <div className={className ? `media-loading ${className}` : 'media-loading'} aria-hidden="true" />;
  }

  if (!src) {
    return (
      <div className={className ? `media-placeholder ${className}` : 'media-placeholder'}>
        Brak zdjęcia
      </div>
    );
  }

  return (
    <img
      src={src}
      alt={alt}
      className={className ? `media-img ${className}` : 'media-img'}
      loading={eager ? 'eager' : 'lazy'}
      decoding="async"
    />
  );
}
