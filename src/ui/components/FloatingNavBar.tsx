import { useRef } from 'preact/hooks';
import { ChartIcon, CollectionIcon, SetsIcon } from './Icons';

export type AppTab = 'collection' | 'sets' | 'chart';

interface FloatingNavBarProps {
  current: AppTab;
  onNavigate: (tab: AppTab) => void;
  hidden?: boolean;
}

const ITEMS: Array<{ id: AppTab; label: string; icon: typeof CollectionIcon }> = [
  { id: 'collection', label: 'Kolekcja', icon: CollectionIcon },
  { id: 'sets', label: 'Sety', icon: SetsIcon },
  { id: 'chart', label: 'Wykres', icon: ChartIcon },
];

/**
 * Opaque floating bottom bar with iOS-style press-and-slide tab scrubbing
 * (matches Android FloatingVaultNavBar v1.6.2).
 */
export function FloatingNavBar({ current, onNavigate, hidden = false }: FloatingNavBarProps) {
  const navRef = useRef<HTMLDivElement>(null);
  const scrubbingRef = useRef(false);
  const lastTabRef = useRef<AppTab>(current);

  if (hidden) return null;

  const pickTabAtX = (clientX: number): AppTab | null => {
    const el = navRef.current;
    if (!el) return null;
    const rect = el.getBoundingClientRect();
    if (rect.width <= 0) return null;
    const rel = Math.max(0, Math.min(0.999, (clientX - rect.left) / rect.width));
    const idx = Math.floor(rel * ITEMS.length);
    return ITEMS[idx]?.id ?? null;
  };

  return (
    <nav className="floating-nav-wrap" aria-label="Nawigacja główna">
      <div
        ref={navRef}
        className="floating-nav"
        onPointerDown={(e) => {
          scrubbingRef.current = true;
          lastTabRef.current = current;
          (e.currentTarget as HTMLDivElement).setPointerCapture(e.pointerId);
          const hit = pickTabAtX(e.clientX);
          if (hit) {
            onNavigate(hit);
            lastTabRef.current = hit;
          }
        }}
        onPointerMove={(e) => {
          if (!scrubbingRef.current) return;
          const hit = pickTabAtX(e.clientX);
          if (hit && hit !== lastTabRef.current) {
            lastTabRef.current = hit;
            onNavigate(hit);
          }
        }}
        onPointerUp={() => {
          scrubbingRef.current = false;
        }}
        onPointerCancel={() => {
          scrubbingRef.current = false;
        }}
      >
        {ITEMS.map(({ id, label, icon: Icon }) => {
          const active = current === id;
          return (
            <button
              key={id}
              type="button"
              className={`nav-item${active ? ' active' : ''}`}
              aria-current={active ? 'page' : undefined}
            >
              <Icon size={18} />
              <span>{label}</span>
            </button>
          );
        })}
      </div>
    </nav>
  );
}
