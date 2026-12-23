import type { AppTab } from './FloatingNavBar';
import { ChartIcon, CollectionIcon, SetsIcon, SettingsIcon } from './Icons';

interface DesktopSidebarProps {
  current: AppTab;
  settingsOpen: boolean;
  onNavigate: (tab: AppTab) => void;
  onOpenSettings: () => void;
}

const ITEMS: Array<{ id: AppTab; label: string; icon: typeof CollectionIcon }> = [
  { id: 'collection', label: 'Kolekcja', icon: CollectionIcon },
  { id: 'sets', label: 'Sety', icon: SetsIcon },
  { id: 'chart', label: 'Wykres', icon: ChartIcon },
];

/**
 * Left navigation sidebar shown only on laptop/desktop viewports (>= 900px).
 * On phones (< 900px) CSS hides this component so the mobile FloatingNavBar experience stays untouched.
 */
export function DesktopSidebar({ current, settingsOpen, onNavigate, onOpenSettings }: DesktopSidebarProps) {
  return (
    <aside className="desktop-sidebar" aria-label="Nawigacja główna">
      <div className="sidebar-brand">
        <div className="sidebar-brand-title">PokéVault</div>
        <div className="sidebar-brand-sub">Kolekcja kart Pokémon</div>
      </div>

      <nav className="sidebar-nav">
        {ITEMS.map(({ id, label, icon: Icon }) => {
          const active = !settingsOpen && current === id;
          return (
            <button
              key={id}
              type="button"
              className={`sidebar-item${active ? ' active' : ''}`}
              aria-current={active ? 'page' : undefined}
              onClick={() => onNavigate(id)}
            >
              <Icon size={18} />
              <span>{label}</span>
            </button>
          );
        })}
      </nav>

      <div className="sidebar-footer">
        <button
          type="button"
          className={`sidebar-item${settingsOpen ? ' active' : ''}`}
          onClick={onOpenSettings}
        >
          <SettingsIcon size={18} />
          <span>Ustawienia</span>
        </button>
        <div className="sidebar-version">PokéVault 1.11.3</div>
      </div>
    </aside>
  );
}
