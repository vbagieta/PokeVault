// Exact SVG vector paths from Android com.example.ui.theme.VaultIcons + Material core icons

import React from 'react';

interface IconProps {
  size?: number;
  className?: string;
  style?: React.CSSProperties;
}

const BaseIcon: React.FC<IconProps & { children: React.ReactNode }> = ({
  size = 24,
  className,
  style,
  children,
}) => (
  <svg
    width={size}
    height={size}
    viewBox="0 0 24 24"
    fill="currentColor"
    className={className}
    style={{ flexShrink: 0, display: 'block', ...style }}
    aria-hidden="true"
  >
    {children}
  </svg>
);

export const CollectionsIcon: React.FC<IconProps> = (p) => (
  <BaseIcon {...p}>
    <path d="M20 2H8C6.9 2 6 2.9 6 4v12c0 1.1.9 2 2 2h12c1.1 0 2-.9 2-2V4c0-1.1-.9-2-2-2zm0 10l-2.5-1.5L15 12V4h5v8zM4 6H2v14c0 1.1.9 2 2 2h14v-2H4V6z" />
  </BaseIcon>
);

export const GridViewIcon: React.FC<IconProps> = (p) => (
  <BaseIcon {...p}>
    <path d="M3 3v8h8V3H3zm6 6H5V5h4v4zm-6 4v8h8v-8H3zm6 6H5v-4h4v4zm4-16v8h8V3h-8zm6 6h-4V5h4v4zm-6 4v8h8v-8h-8zm6 6h-4v-4h4v4z" />
  </BaseIcon>
);

export const ShowChartIcon: React.FC<IconProps> = (p) => (
  <BaseIcon {...p}>
    <path d="M3.5 18.49l6-6.01 4 4L22 6.92l-1.41-1.41-7.09 7.97-4-4L2 16.99z" />
  </BaseIcon>
);

export const ScannerIcon: React.FC<IconProps> = (p) => (
  <BaseIcon {...p}>
    <path d="M7 3H4c-.55 0-1 .45-1 1v3h2V5h2V3zm10 0v2h2v2h2V4c0-.55-.45-1-1-1h-3zM5 17H3v3c0 .55.45 1 1 1h3v-2H5v-2zm14 2h-2v2h3c.55 0 1-.45 1-1v-3h-2v2zM7 7h10v10H7V7zm2 2v6h6V9H9z" />
  </BaseIcon>
);

export const SettingsIcon: React.FC<IconProps> = (p) => (
  <BaseIcon {...p}>
    <path d="M19.14 12.94c.04-.3.06-.61.06-.94 0-.32-.02-.64-.07-.94l2.03-1.58c.18-.14.23-.41.12-.61l-1.92-3.32c-.12-.22-.37-.29-.59-.22l-2.39.96c-.5-.38-1.03-.7-1.62-.94l-.36-2.54c-.04-.24-.24-.41-.48-.41h-3.84c-.24 0-.43.17-.47.41l-.36 2.54c-.59.24-1.13.57-1.62.94l-2.39-.96c-.22-.08-.47 0-.59.22L2.74 8.87c-.12.21-.08.47.12.61l2.03 1.58c-.05.3-.09.63-.09.94s.02.64.07.94l-2.03 1.58c-.18.14-.23.41-.12.61l1.92 3.32c.12.22.37.29.59.22l2.39-.96c.5.38 1.03.7 1.62.94l.36 2.54c.05.24.24.41.48.41h3.84c.24 0 .44-.17.47-.41l.36-2.54c.59-.24 1.13-.56 1.62-.94l2.39.96c.22.08.47 0 .59-.22l1.92-3.32c.12-.22.07-.47-.12-.61l-2.01-1.58zM12 15.6c-1.98 0-3.6-1.62-3.6-3.6s1.62-3.6 3.6-3.6 3.6 1.62 3.6 3.6-1.62 3.6-3.6 3.6z" />
  </BaseIcon>
);

export const AddIcon: React.FC<IconProps> = (p) => (
  <BaseIcon {...p}>
    <path d="M19 13h-6v6h-2v-6H5v-2h6V5h2v6h6v2z" />
  </BaseIcon>
);

export const SearchIcon: React.FC<IconProps> = (p) => (
  <BaseIcon {...p}>
    <path d="M15.5 14h-.79l-.28-.27A6.471 6.471 0 0016 9.5 6.5 6.5 0 109.5 16c1.61 0 3.09-.59 4.23-1.57l.27.28v.79l5 4.99L20.49 19l-4.99-5zm-6 0C7.01 14 5 11.99 5 9.5S7.01 5 9.5 5 14 7.01 14 9.5 11.99 14 9.5 14z" />
  </BaseIcon>
);

export const ClearIcon: React.FC<IconProps> = (p) => (
  <BaseIcon {...p}>
    <path d="M19 6.41L17.59 5 12 10.59 6.41 5 5 6.41 10.59 12 5 17.59 6.41 19 12 13.41 17.59 19 19 17.59 13.41 12z" />
  </BaseIcon>
);

export const ArrowBackIcon: React.FC<IconProps> = (p) => (
  <BaseIcon {...p}>
    <path d="M20 11H7.83l5.59-5.59L12 4l-8 8 8 8 1.41-1.41L7.83 13H20v-2z" />
  </BaseIcon>
);

export const ExpandMoreIcon: React.FC<IconProps> = (p) => (
  <BaseIcon {...p}>
    <path d="M16.59 8.59L12 13.17 7.41 8.59 6 10l6 6 6-6z" />
  </BaseIcon>
);

export const ExpandLessIcon: React.FC<IconProps> = (p) => (
  <BaseIcon {...p}>
    <path d="M12 8l-6 6 1.41 1.41L12 10.83l4.59 4.58L18 14z" />
  </BaseIcon>
);

export const CheckIcon: React.FC<IconProps> = (p) => (
  <BaseIcon {...p}>
    <path d="M9 16.17L4.83 12l-1.42 1.41L9 19 21 7l-1.41-1.41z" />
  </BaseIcon>
);

export const ListIcon: React.FC<IconProps> = (p) => (
  <BaseIcon {...p}>
    <path d="M3 13h2v-2H3v2zm0 4h2v-2H3v2zm0-8h2V7H3v2zm4 4h14v-2H7v2zm0 4h14v-2H7v2zM7 7v2h14V7H7z" />
  </BaseIcon>
);

export const RefreshIcon: React.FC<IconProps> = (p) => (
  <BaseIcon {...p}>
    <path d="M17.65 6.35A7.958 7.958 0 0012 4c-4.42 0-7.99 3.58-7.99 8s3.57 8 7.99 8c3.73 0 6.84-2.55 7.73-6h-2.08A5.99 5.99 0 0112 18c-3.31 0-6-2.69-6-6s2.69-6 6-6c1.66 0 3.14.69 4.22 1.78L13 11h7V4l-2.35 2.35z" />
  </BaseIcon>
);

export const EditIcon: React.FC<IconProps> = (p) => (
  <BaseIcon {...p}>
    <path d="M3 17.25V21h3.75L17.81 9.94l-3.75-3.75L3 17.25zM20.71 7.04a1 1 0 000-1.41l-2.34-2.34a1 1 0 00-1.41 0l-1.83 1.83 3.75 3.75 1.83-1.83z" />
  </BaseIcon>
);

export const DownloadIcon: React.FC<IconProps> = (p) => (
  <BaseIcon {...p}>
    <path d="M19 9h-4V3H9v6H5l7 7 7-7zM5 18v2h14v-2H5z" />
  </BaseIcon>
);

export const CloudBackupIcon: React.FC<IconProps> = (p) => (
  <BaseIcon {...p}>
    <path d="M19.35 10.04C18.67 6.59 15.64 4 12 4 9.11 4 6.6 5.64 5.35 8.04 2.34 8.36 0 10.91 0 14c0 3.31 2.69 6 6 6h13c2.76 0 5-2.24 5-5 0-2.64-2.05-4.78-4.65-4.96zM19 18H6c-2.21 0-4-1.79-4-4 0-2.05 1.53-3.76 3.56-3.97l1.07-.11.5-.95C8.08 7.14 9.94 6 12 6c2.62 0 4.88 1.86 5.39 4.43l.3 1.5 1.53.11c1.56.1 2.78 1.41 2.78 2.96 0 1.65-1.35 3-3 3zM8 13h2.55v3h2.9v-3H16l-4-4-4 4z" />
  </BaseIcon>
);

export const DeleteOutlinedIcon: React.FC<IconProps> = (p) => (
  <BaseIcon {...p}>
    <path
      fillRule="evenodd"
      d="M7 21c-.825 0-1.531-.294-2.119-.881C4.294 19.531 4 18.825 4 18V6H3V4h5V3h8v1h5v2h-1v12c0 .825-.294 1.531-.881 2.119C18.531 20.706 17.825 21 17 21H7zM17 6H7v12h10V6zm-8 11h2V8H9v9zm4 0h2V8h-2v9z"
    />
  </BaseIcon>
);

export const FlashOnIcon: React.FC<IconProps> = (p) => (
  <BaseIcon {...p}>
    <path d="M7 2v11h3v9l7-12h-4l4-8z" />
  </BaseIcon>
);

export const FlashOffIcon: React.FC<IconProps> = (p) => (
  <BaseIcon {...p}>
    <path d="M3.27 3L2 4.27l5 5V13h3v9l3.58-6.14L17.73 20 19 18.73 3.27 3zM17 10h-4l4-8H7v2.18l8.46 8.46L17 10z" />
  </BaseIcon>
);

export const UploadIcon: React.FC<IconProps> = (p) => (
  <BaseIcon {...p}>
    <path d="M9 16h6v-6h4l-7-7-7 7h4zm-4 2h14v2H5z" />
  </BaseIcon>
);
