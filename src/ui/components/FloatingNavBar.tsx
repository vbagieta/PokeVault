import { ChartIcon, CollectionIcon, SetsIcon } from './Icons';

export type AppTab = 'collection' | 'sets' | 'chart' | 'settings';

interface FloatingNavBarProps {
  current: AppTab;
  onNavigate: (tab: AppTab) => void;
}

export function FloatingNavBar({ current, onNavigate }: FloatingNavBarProps) {
  if (current === 'settings') return null;

  const items: Array<{ id: AppTab; label: string; icon: typeof CollectionIcon }> = [
    { id: 'collection', label: 'Kolekcja', icon: CollectionIcon },
    { id: 'sets', label: 'Sety', icon: SetsIcon },
    { id: 'chart', label: 'Wykres', icon: ChartIcon },
  ];

  return (
    <nav className="floating-nav-wrap" aria-label="Nawigacja główna">
      <div className="floating-nav">
        {items.map(({ id, label, icon: Icon }) => {
          const active = current === id;
          return (
            <button
              key={id}
              type="button"
              className={`nav-item${active ? ' active' : ''}`}
              onClick={() => onNavigate(id)}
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
