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
      loading="lazy"
      decoding="async"
    />
  );
}
