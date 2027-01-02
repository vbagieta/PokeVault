import React from 'react';
import type { DisplayCurrency } from '../domain/types';
import { formatInt, formatPrice } from '../utils/formatters';
import {
  IconCamera,
  IconChart,
  IconCollection,
  IconPlus,
  IconSearch,
  IconSets,
  IconSettings,
} from './Icons';

export type NavTab = 'collection' | 'sets' | 'chart';

interface NavigationProps {
  activeTab: NavTab;
  showSettings: boolean;
  onSelectTab: (tab: NavTab) => void;
  onOpenSearch: () => void;
  onOpenScanner: () => void;
  onOpenAddCustom: () => void;
  onOpenSettings: () => void;
  portfolioValuePln: number;
  totalCount: number;
  displayCurrency: DisplayCurrency;
  onToggleCurrency: (currency: DisplayCurrency) => void;
}

export const DesktopSidebar: React.FC<NavigationProps> = ({
  activeTab,
  showSettings,
  onSelectTab,
  onOpenSearch,
  onOpenScanner,
  onOpenAddCustom,
  onOpenSettings,
  portfolioValuePln,
  totalCount,
  displayCurrency,
  onToggleCurrency,
}) => (
  <aside className="desktop-sidebar">
    <div className="sidebar-brand">
      <span className="sidebar-brand-dot" />
      <span>PokéVault</span>
    </div>

    <button
      className={`sidebar-nav-btn ${!showSettings && activeTab === 'collection' ? 'active' : ''}`}
      onClick={() => onSelectTab('collection')}
    >
      <IconCollection size={18} />
      <span>Kolekcja</span>
    </button>
    <button
      className={`sidebar-nav-btn ${!showSettings && activeTab === 'sets' ? 'active' : ''}`}
      onClick={() => onSelectTab('sets')}
    >
      <IconSets size={18} />
      <span>Sety</span>
    </button>
    <button
      className={`sidebar-nav-btn ${!showSettings && activeTab === 'chart' ? 'active' : ''}`}
      onClick={() => onSelectTab('chart')}
    >
      <IconChart size={18} />
      <span>Wykres</span>
    </button>

    <div style={{ height: 1, background: 'var(--border-subtle)', margin: '10px 6px' }} />

    <button className="sidebar-nav-btn" onClick={onOpenSearch}>
      <IconSearch size={18} />
      <span>Szukaj</span>
    </button>
    <button className="sidebar-nav-btn" onClick={onOpenScanner}>
      <IconCamera size={18} />
      <span>Skaner kart</span>
    </button>
    <button className="sidebar-nav-btn" onClick={onOpenAddCustom}>
      <IconPlus size={18} />
      <span>Dodaj własną</span>
    </button>

    <div style={{ height: 1, background: 'var(--border-subtle)', margin: '10px 6px' }} />

    <button
      className={`sidebar-nav-btn ${showSettings ? 'active' : ''}`}
      onClick={onOpenSettings}
    >
      <IconSettings size={18} />
      <span>Ustawienia</span>
    </button>

    <div className="sidebar-summary">
      <div style={{ display: 'flex', justifyContent: 'space-between', alignItems: 'center' }}>
        <span className="sidebar-summary-label">Wartość kolekcji</span>
        <button
          onClick={() => onToggleCurrency(displayCurrency === 'PLN' ? 'EUR' : 'PLN')}
          style={{
            fontSize: 10.5,
            fontWeight: 700,
            padding: '2px 7px',
            borderRadius: 999,
            background: 'var(--surface-highest)',
            color: 'var(--text-primary)',
            border: '1px solid var(--border)',
          }}
        >
          {displayCurrency}
        </button>
      </div>
      <div className="sidebar-summary-value tnum">{formatPrice(portfolioValuePln)}</div>
      <div className="sidebar-summary-sub tnum">{formatInt(totalCount)} szt. w skarbcu</div>
    </div>
  </aside>
);

export const MobileBottomNav: React.FC<{
  activeTab: NavTab;
  onSelectTab: (tab: NavTab) => void;
  onOpenSearch: () => void;
}> = ({ activeTab, onSelectTab, onOpenSearch }) => (
  <>
    <div className="edge-scrim-top" />
    <div className="edge-scrim-bottom" />
    <nav className="mobile-bottom-nav" aria-label="Nawigacja główna">
      <div className="mobile-nav-pill">
        <button
          className={`mobile-nav-item ${activeTab === 'collection' ? 'active' : ''}`}
          onClick={() => onSelectTab('collection')}
        >
          <IconCollection size={19} />
          <span>Kolekcja</span>
        </button>
        <button
          className={`mobile-nav-item ${activeTab === 'sets' ? 'active' : ''}`}
          onClick={() => onSelectTab('sets')}
        >
          <IconSets size={19} />
          <span>Sety</span>
        </button>
        <button
          className={`mobile-nav-item ${activeTab === 'chart' ? 'active' : ''}`}
          onClick={() => onSelectTab('chart')}
        >
          <IconChart size={19} />
          <span>Wykres</span>
        </button>
      </div>
      <button className="mobile-nav-search-btn" onClick={onOpenSearch} aria-label="Szukaj">
        <IconSearch size={21} />
      </button>
    </nav>
  </>
);
