import { useRef, useState } from 'preact/hooks';
import { ChartIcon, CollectionIcon, SetsIcon } from './Icons';

export type AppTab = 'collection' | 'sets' | 'chart';

interface FloatingNavBarProps {
  current: AppTab;
  onNavigate: (tab: AppTab) => void;
  hidden?: boolean;
  collapsed?: boolean;
  onExpand?: () => void;
}

const ITEMS: Array<{ id: AppTab; label: string; icon: typeof CollectionIcon }> = [
  { id: 'collection', label: 'Kolekcja', icon: CollectionIcon },
  { id: 'sets', label: 'Sety', icon: SetsIcon },
  { id: 'chart', label: 'Wykres', icon: ChartIcon },
];

/**
 * Full-width icon-only Liquid Glass bottom bar with sliding white capsule
 * and collapse-on-scroll pill (matches Android FloatingVaultNavBar v1.11.3).
 */
export function FloatingNavBar({
  current,
  onNavigate,
  hidden = false,
  collapsed = false,
  onExpand,
}: FloatingNavBarProps) {
  const navRef = useRef<HTMLDivElement>(null);
  const scrubbingRef = useRef(false);
  const lastTabRef = useRef<AppTab>(current);
  const [dragFrac, setDragFrac] = useState<number | null>(null);

  if (hidden) return null;

  const activeIndex = Math.max(0, ITEMS.findIndex((i) => i.id === current));
  const indicatorPos = dragFrac ?? activeIndex;

  const fracAtX = (clientX: number): number | null => {
    const el = navRef.current;
    if (!el) return null;
    const rect = el.getBoundingClientRect();
    const innerW = rect.width - 8;
    if (innerW <= 0) return null;
    const slotW = innerW / ITEMS.length;
    const x = clientX - rect.left - 4;
    return Math.max(0, Math.min(ITEMS.length - 1, (x - slotW / 2) / slotW));
  };

  const tabAtFrac = (frac: number): AppTab => {
    const idx = Math.max(0, Math.min(ITEMS.length - 1, Math.round(frac)));
    return ITEMS[idx].id;
  };

  return (
    <nav
      className={`floating-nav-wrap${collapsed ? ' floating-nav-wrap--collapsed' : ''}`}
      aria-label="Nawigacja główna"
    >
      <div
        ref={navRef}
        className={`floating-nav${collapsed ? ' floating-nav--collapsed' : ''}`}
        onPointerDown={(e) => {
          if (collapsed) {
            onExpand?.();
            return;
          }
          scrubbingRef.current = true;
          lastTabRef.current = current;
          (e.currentTarget as HTMLDivElement).setPointerCapture(e.pointerId);
          const f = fracAtX(e.clientX);
          if (f != null) {
            setDragFrac(f);
            const hit = tabAtFrac(f);
            if (hit !== lastTabRef.current) {
              lastTabRef.current = hit;
              onNavigate(hit);
            }
          }
        }}
        onPointerMove={(e) => {
          if (collapsed || !scrubbingRef.current) return;
          const f = fracAtX(e.clientX);
          if (f == null) return;
          setDragFrac(f);
          const hit = tabAtFrac(f);
          if (hit !== lastTabRef.current) {
            lastTabRef.current = hit;
            onNavigate(hit);
          }
        }}
        onPointerUp={(e) => {
          if (!scrubbingRef.current) return;
          scrubbingRef.current = false;
          const f = fracAtX(e.clientX);
          setDragFrac(null);
          if (f != null) {
            const hit = tabAtFrac(f);
            if (hit !== current) onNavigate(hit);
          }
        }}
        onPointerCancel={() => {
          scrubbingRef.current = false;
          setDragFrac(null);
        }}
      >
        {!collapsed && (
          <div className="nav-indicator-track" aria-hidden="true">
            <div
              className={`nav-indicator${dragFrac != null ? ' nav-indicator--dragging' : ''}`}
              style={{
                width: `${100 / ITEMS.length}%`,
                transform: `translateX(${indicatorPos * 100}%)`,
              }}
            />
          </div>
        )}
        {ITEMS.map(({ id, label, icon: Icon }) => {
          const active = current === id;
          return (
            <button
              key={id}
              type="button"
              className={`nav-item${active ? ' active' : ''}`}
              aria-current={active ? 'page' : undefined}
              aria-label={collapsed && active ? `Rozwiń nawigację (${label})` : label}
            >
              <Icon size={23} />
            </button>
          );
        })}
      </div>
    </nav>
  );
}
