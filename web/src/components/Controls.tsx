import React, { useEffect, useLayoutEffect, useRef, useState } from 'react';
import { createPortal } from 'react-dom';
import { CheckIcon, SettingsIcon } from './VaultIcons';

export function triggerHaptic() {
  try {
    if (typeof navigator !== 'undefined' && typeof navigator.vibrate === 'function') {
      navigator.vibrate(8);
    }
  } catch {
    // Safari/PC safe no-op
  }
}

export const SettingsIconButton: React.FC<{
  onClick: () => void;
  ariaLabel?: string;
}> = ({ onClick, ariaLabel = 'Ustawienia' }) => (
  <button
    type="button"
    className="settings-icon-btn"
    aria-label={ariaLabel}
    onClick={onClick}
  >
    <SettingsIcon size={19} />
  </button>
);

export const LiquidSegmentedControl: React.FC<{
  options: string[];
  selectedIndex: number;
  onSelect: (index: number) => void;
  height?: number;
}> = ({ options, selectedIndex, onSelect, height = 38 }) => {
  if (options.length === 0) return null;
  const safeIndex = Math.max(0, Math.min(options.length - 1, selectedIndex));
  const slotPercent = 100 / options.length;

  return (
    <div className="segmented-control" style={{ height }}>
      <div
        className="segmented-thumb"
        style={{
          width: `calc((100% - 6px) / ${options.length})`,
          transform: `translateX(${safeIndex * 100}%)`,
        }}
      />
      {options.map((label, idx) => (
        <button
          key={`${label}_${idx}`}
          type="button"
          className={`segmented-option ${idx === safeIndex ? 'active' : ''}`}
          style={{ width: `${slotPercent}%` }}
          onClick={() => {
            if (idx !== safeIndex) {
              triggerHaptic();
              onSelect(idx);
            }
          }}
        >
          {label}
        </button>
      ))}
    </div>
  );
};

export const PlainSegmentedControl: React.FC<{
  options: string[];
  selectedIndex: number;
  onSelect: (index: number) => void;
  height?: number;
}> = ({ options, selectedIndex, onSelect, height = 38 }) => {
  const safeIndex = Math.max(0, Math.min(options.length - 1, selectedIndex));
  return (
    <div className="plain-segmented-control" style={{ height }}>
      {options.map((label, idx) => (
        <button
          key={`${label}_${idx}`}
          type="button"
          className={`plain-segmented-option ${idx === safeIndex ? 'active' : ''}`}
          onClick={() => onSelect(idx)}
        >
          {label}
        </button>
      ))}
    </div>
  );
};

export const LiquidToggle: React.FC<{
  checked: boolean;
  onChange: (checked: boolean) => void;
  ariaLabel?: string;
}> = ({ checked, onChange, ariaLabel }) => (
  <button
    type="button"
    role="switch"
    aria-checked={checked}
    aria-label={ariaLabel}
    className={`liquid-toggle ${checked ? 'checked' : ''}`}
    onClick={(e) => {
      e.stopPropagation();
      triggerHaptic();
      onChange(!checked);
    }}
  >
    <span className="liquid-toggle-thumb" />
  </button>
);

export const SoftPillChip: React.FC<{
  label: string;
  selected: boolean;
  onClick: () => void;
  height?: number;
  style?: React.CSSProperties;
}> = ({ label, selected, onClick, height = 34, style }) => (
  <button
    type="button"
    className={selected ? 'liquid-glass-white-btn' : 'liquid-glass-tinted-btn'}
    style={{
      height,
      padding: '0 13px',
      fontSize: 12,
      fontWeight: selected ? 600 : 500,
      whiteSpace: 'nowrap',
      ...style,
    }}
    onClick={onClick}
  >
    {label}
  </button>
);

export const ArtworkPillBadge: React.FC<{
  text: string;
  bg?: string;
  color?: string;
  position: 'top-start' | 'top-end' | 'bottom-start';
}> = ({ text, bg = 'rgba(0,0,0,0.68)', color = '#FFFFFF', position }) => (
  <span
    className={`artwork-badge artwork-badge-${position} tnum`}
    style={{ backgroundColor: bg, color }}
  >
    {text}
  </span>
);

export interface DropdownOption<T extends string = string> {
  value: T;
  label: string;
  color?: string;
}

export function LiquidDropdownButton<T extends string>({
  options,
  value,
  onChange,
  align = 'right',
  showCheck = false,
  fullWidth = false,
  trigger,
  disabled = false,
}: {
  options: DropdownOption<T>[];
  value: T;
  onChange: (value: T) => void;
  align?: 'left' | 'right';
  showCheck?: boolean;
  fullWidth?: boolean;
  trigger: (isOpen: boolean, toggle: () => void) => React.ReactNode;
  disabled?: boolean;
}) {
  const [open, setOpen] = useState(false);
  const anchorRef = useRef<HTMLDivElement>(null);
  const menuRef = useRef<HTMLDivElement>(null);
  const [coords, setCoords] = useState<{ top: number; left: number; minWidth: number }>({
    top: 0,
    left: 0,
    minWidth: 180,
  });

  useLayoutEffect(() => {
    if (!open || !anchorRef.current) return;
    const rect = anchorRef.current.getBoundingClientRect();
    const menuW = Math.max(184, rect.width);
    let left = align === 'right' ? rect.right - menuW : rect.left;
    left = Math.max(12, Math.min(window.innerWidth - menuW - 12, left));
    const estimatedH = options.length * 42 + 12;
    let top = rect.bottom + 6;
    if (top + estimatedH > window.innerHeight - 16 && rect.top - estimatedH - 6 > 12) {
      top = rect.top - estimatedH - 6;
    }
    setCoords({ top, left, minWidth: menuW });
  }, [open, align, options.length]);

  useEffect(() => {
    if (!open) return;
    const handlePointerDown = (e: MouseEvent | TouchEvent) => {
      const target = e.target as Node;
      if (anchorRef.current?.contains(target)) return;
      if (menuRef.current?.contains(target)) return;
      setOpen(false);
    };
    const handleKey = (e: KeyboardEvent) => {
      if (e.key === 'Escape') setOpen(false);
    };
    const handleScroll = () => setOpen(false);
    document.addEventListener('mousedown', handlePointerDown);
    document.addEventListener('touchstart', handlePointerDown);
    document.addEventListener('keydown', handleKey);
    window.addEventListener('scroll', handleScroll, true);
    return () => {
      document.removeEventListener('mousedown', handlePointerDown);
      document.removeEventListener('touchstart', handlePointerDown);
      document.removeEventListener('keydown', handleKey);
      window.removeEventListener('scroll', handleScroll, true);
    };
  }, [open]);

  return (
    <div ref={anchorRef} className={`dropdown-anchor${fullWidth ? ' full-width' : ''}`}>
      {trigger(open, () => {
        if (!disabled) setOpen((v) => !v);
      })}
      {open &&
        createPortal(
          <div
            ref={menuRef}
            className="liquid-dropdown-menu"
            style={{ top: coords.top, left: coords.left, minWidth: coords.minWidth }}
            role="menu"
          >
            {options.map((opt, idx) => {
              const selected = opt.value === value;
              return (
                <React.Fragment key={opt.value}>
                  <button
                    type="button"
                    role="menuitem"
                    className={`liquid-dropdown-item ${selected ? 'selected' : ''}`}
                    style={opt.color ? { color: opt.color } : undefined}
                    onClick={() => {
                      setOpen(false);
                      onChange(opt.value);
                    }}
                  >
                    <span>{opt.label}</span>
                    {showCheck && selected && <CheckIcon size={17} style={{ color: '#FAFAFA' }} />}
                  </button>
                  {idx < options.length - 1 && <div className="vault-menu-divider" />}
                </React.Fragment>
              );
            })}
          </div>,
          document.body
        )}
    </div>
  );
}

export const VaultDialog: React.FC<{
  open: boolean;
  title: string;
  children: React.ReactNode;
  actions: React.ReactNode;
  onDismiss: () => void;
}> = ({ open, title, children, actions, onDismiss }) => {
  useEffect(() => {
    if (!open) return;
    const onKey = (e: KeyboardEvent) => {
      if (e.key === 'Escape') onDismiss();
    };
    document.addEventListener('keydown', onKey);
    return () => document.removeEventListener('keydown', onKey);
  }, [open, onDismiss]);

  if (!open) return null;
  return createPortal(
    <div className="dialog-backdrop" onClick={onDismiss}>
      <div className="dialog-card" onClick={(e) => e.stopPropagation()} role="dialog" aria-modal="true">
        <h3 className="dialog-title">{title}</h3>
        <div className="dialog-text">{children}</div>
        <div className="dialog-actions">{actions}</div>
      </div>
    </div>,
    document.body
  );
};

export const VaultToast: React.FC<{ message: string | null }> = ({ message }) => {
  if (!message) return null;
  return createPortal(<div className="vault-toast">{message}</div>, document.body);
};
