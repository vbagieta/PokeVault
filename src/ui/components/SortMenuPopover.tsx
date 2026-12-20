import { useEffect, useLayoutEffect, useRef, useState } from 'preact/hooks';
import type { RefObject } from 'preact';

export interface SortMenuItem<T extends string> {
  value: T;
  label: string;
}

interface SortMenuPopoverProps<T extends string> {
  open: boolean;
  anchorRef: RefObject<HTMLButtonElement | null>;
  items: SortMenuItem<T>[];
  selected: T;
  onSelect: (value: T) => void;
  onClose: () => void;
}

interface MenuCoords {
  top?: number;
  bottom?: number;
  right: number;
  maxHeight: number;
}

/**
 * Viewport-fixed dropdown menu for Sort buttons.
 * Prevents clipping inside `.collapse-inner { overflow: hidden }`, `.fullscreen-scroll`,
 * or overlap under the floating bottom navigation bar.
 */
export function SortMenuPopover<T extends string>({
  open,
  anchorRef,
  items,
  selected,
  onSelect,
  onClose,
}: SortMenuPopoverProps<T>) {
  const menuRef = useRef<HTMLDivElement>(null);
  const [coords, setCoords] = useState<MenuCoords | null>(null);

  const computePosition = () => {
    const anchor = anchorRef.current;
    if (!anchor) return;
    const rect = anchor.getBoundingClientRect();
    const vw = window.innerWidth;
    const vh = window.innerHeight;
    const margin = 10;
    const gap = 6;
    const estimatedHeight = Math.min(items.length * 42 + 14, vh - margin * 2);
    const spaceBelow = vh - rect.bottom - gap - margin;
    const spaceAbove = rect.top - gap - margin;
    const right = Math.max(margin, vw - rect.right);

    if (spaceBelow >= estimatedHeight || spaceBelow >= spaceAbove) {
      setCoords({
        top: Math.max(margin, rect.bottom + gap),
        right,
        maxHeight: Math.max(120, spaceBelow),
      });
    } else {
      setCoords({
        bottom: Math.max(margin, vh - rect.top + gap),
        right,
        maxHeight: Math.max(120, spaceAbove),
      });
    }
  };

  useLayoutEffect(() => {
    if (!open) {
      setCoords(null);
      return;
    }
    computePosition();
  }, [open, items.length]);

  useEffect(() => {
    if (!open) return;
    const onResize = () => computePosition();
    const onScroll = (e: Event) => {
      if (menuRef.current && e.target instanceof Node && menuRef.current.contains(e.target)) return;
      onClose();
    };
    const onKeyDown = (e: KeyboardEvent) => {
      if (e.key === 'Escape') onClose();
    };
    window.addEventListener('resize', onResize);
    window.addEventListener('scroll', onScroll, true);
    window.addEventListener('keydown', onKeyDown);
    return () => {
      window.removeEventListener('resize', onResize);
      window.removeEventListener('scroll', onScroll, true);
      window.removeEventListener('keydown', onKeyDown);
    };
  }, [open, onClose]);

  if (!open || !coords) return null;

  return (
    <>
      <div
        className="sort-menu-backdrop"
        onClick={(e) => {
          e.stopPropagation();
          onClose();
        }}
      />
      <div
        ref={menuRef}
        className="sort-menu"
        role="menu"
        style={{
          top: coords.top != null ? `${coords.top}px` : undefined,
          bottom: coords.bottom != null ? `${coords.bottom}px` : undefined,
          right: `${coords.right}px`,
          maxHeight: `${coords.maxHeight}px`,
        }}
        onClick={(e) => e.stopPropagation()}
      >
        {items.map((item) => (
          <button
            key={item.value}
            type="button"
            role="menuitem"
            className={`sort-menu-item${selected === item.value ? ' selected' : ''}`}
            onClick={() => onSelect(item.value)}
          >
            {item.label}
          </button>
        ))}
      </div>
    </>
  );
}
