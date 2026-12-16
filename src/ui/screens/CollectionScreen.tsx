import { useEffect, useMemo, useState } from 'preact/hooks';
import {
  buildGroupedCards,
  cardLanguage,
  compareByRarityDesc,
  effectiveUnitPricePln,
  ensureEmptySpotlightCardPicked,
  formatPln,
  languageBadgeLabel,
  parseCardmarketPriceType,
  sealedEffectiveUnitPricePln,
  useDistinctRarities,
  useEmptySpotlightCard,
  useGroupedCollection,
  useGroupedSealedCollection,
  useIsDatabaseReady,
  usePortfolioSummary,
  useVaultPrefs,
  type CardLanguage,
  type CardVariant,
  type GroupedCollectionCard,
  type GroupedCollectionSealed,
} from '../../core';
import type { DetailTarget } from '../components/CardDetailSheet';
import { ChevronDownIcon, ChevronUpIcon, CloseIcon, FilterIcon, SearchIcon, SettingsIcon } from '../components/Icons';
import { MediaImage } from '../components/MediaImage';

interface CollectionScreenProps {
  onOpenSettings: () => void;
  onOpenSets: () => void;
  onSelectTarget: (target: DetailTarget) => void;
}

type CategoryTab = 'CARDS' | 'SEALED';
type LangFilter = 'ALL' | CardLanguage;
type CollectionSort = 'RECENT' | 'PRICE_DESC' | 'PRICE_ASC' | 'RARITY';

const SORT_LABELS: Record<CollectionSort, string> = {
  RECENT: 'Ostatnio dodane',
  PRICE_DESC: 'Cena malejąco',
  PRICE_ASC: 'Cena rosnąco',
  RARITY: 'Rzadkość',
};

export function CollectionScreen({ onOpenSettings, onOpenSets, onSelectTarget }: CollectionScreenProps) {
  const isDbReady = useIsDatabaseReady();
  const prefs = useVaultPrefs();
  const priceType = parseCardmarketPriceType(prefs.priceMetricMode);
  const summary = usePortfolioSummary();
  const groupedCards = useGroupedCollection();
  const groupedSealed = useGroupedSealedCollection();
  const rarities = useDistinctRarities();
  const spotlight = useEmptySpotlightCard();

  const [summaryExpanded, setSummaryExpanded] = useState(false);
  const [filtersOpen, setFiltersOpen] = useState(false);
  const [sortOpen, setSortOpen] = useState(false);

  const [category, setCategory] = useState<CategoryTab>('CARDS');
  const [langFilter, setLangFilter] = useState<LangFilter>('ALL');
  const [rarityFilter, setRarityFilter] = useState<string>('ALL');
  const [sort, setSort] = useState<CollectionSort>('RECENT');
  const [query, setQuery] = useState('');

  useEffect(() => {
    if (isDbReady && groupedCards && groupedCards.length === 0 && groupedSealed && groupedSealed.length === 0) {
      ensureEmptySpotlightCardPicked();
    }
  }, [isDbReady, groupedCards?.length, groupedSealed?.length]);

  const cardPrice = (g: GroupedCollectionCard): number | null => {
    const firstVar = (g.entries[0]?.item.variant as CardVariant) ?? 'NORMAL';
    return effectiveUnitPricePln(g.card, firstVar, prefs.eurPlnRate, priceType);
  };

  const sealedPrice = (g: GroupedCollectionSealed): number | null =>
    sealedEffectiveUnitPricePln(g.sealed, prefs.eurPlnRate, priceType);

  const filteredCards = useMemo(() => {
    if (!groupedCards) return [];
    const q = query.trim().toLowerCase();
    const list = groupedCards.filter((g) => {
      if (langFilter !== 'ALL' && cardLanguage(g.card) !== langFilter) return false;
      if (rarityFilter !== 'ALL' && g.card.rarity !== rarityFilter) return false;
      if (q) {
        const hit =
          g.card.name.toLowerCase().includes(q) ||
          g.card.setName.toLowerCase().includes(q) ||
          g.card.displayNumber.toLowerCase().includes(q);
        if (!hit) return false;
      }
      return true;
    });

    const sorted = [...list];
    if (sort === 'RECENT') {
      sorted.sort((a, b) => b.latestAddedAt - a.latestAddedAt);
    } else if (sort === 'RARITY') {
      sorted.sort((a, b) => compareByRarityDesc(a.card, b.card, prefs.customRarityOrder));
    } else if (sort === 'PRICE_DESC' || sort === 'PRICE_ASC') {
      sorted.sort((a, b) => {
        const pa = cardPrice(a);
        const pb = cardPrice(b);
        if (pa == null && pb == null) return b.latestAddedAt - a.latestAddedAt;
        if (pa == null) return 1;
        if (pb == null) return -1;
        return sort === 'PRICE_DESC' ? pb - pa : pa - pb;
      });
    }
    return sorted;
  }, [groupedCards, langFilter, rarityFilter, query, sort, prefs.eurPlnRate, priceType, prefs.customRarityOrder]);

  const filteredSealed = useMemo(() => {
    if (!groupedSealed) return [];
    const q = query.trim().toLowerCase();
    const list = groupedSealed.filter((g) => {
      if (langFilter !== 'ALL' && cardLanguage(g.sealed) !== langFilter) return false;
      if (q) {
        const hit = g.sealed.name.toLowerCase().includes(q) || g.sealed.setName.toLowerCase().includes(q);
        if (!hit) return false;
      }
      return true;
    });

    const sorted = [...list];
    if (sort === 'RECENT' || sort === 'RARITY') {
      sorted.sort((a, b) => b.latestAddedAt - a.latestAddedAt);
    } else {
      sorted.sort((a, b) => {
        const pa = sealedPrice(a);
        const pb = sealedPrice(b);
        if (pa == null && pb == null) return b.latestAddedAt - a.latestAddedAt;
        if (pa == null) return 1;
        if (pb == null) return -1;
        return sort === 'PRICE_DESC' ? pb - pa : pa - pb;
      });
    }
    return sorted;
  }, [groupedSealed, langFilter, query, sort, prefs.eurPlnRate, priceType]);

  const isEmptyCollection =
    groupedCards !== undefined &&
    groupedSealed !== undefined &&
    groupedCards.length === 0 &&
    groupedSealed.length === 0;

  const profit = (summary?.totalValuePln ?? 0) - (summary?.totalCostPln ?? 0);
  const isProfit = profit >= 0;

  return (
    <div className="app-shell">
      <header className="screen-header">
        <h1 className="screen-title">Kolekcja</h1>
        <button type="button" className="icon-btn" onClick={onOpenSettings} aria-label="Ustawienia">
          <SettingsIcon size={20} />
        </button>
      </header>

      <div className="container">
        {isDbReady === false ? (
          <div className="vault-card" style={{ textAlign: 'center', padding: '32px 20px', marginTop: '20px' }}>
            <div style={{ fontSize: '18px', fontWeight: 700, marginBottom: '8px' }}>Pobierz moduły kart</div>
            <div style={{ fontSize: '13px', color: 'var(--text-secondary)', marginBottom: '18px' }}>
              Zaimportuj paczki .zip z setami w ustawieniach, aby przeglądać katalog i budować kolekcję.
            </div>
            <button type="button" className="pill-btn active" style={{ height: 42, padding: '0 20px' }} onClick={onOpenSettings}>
              Przejdź do ustawień
            </button>
          </div>
        ) : (
          <>
            {/* Portfolio summary */}
            <div
              className="vault-card"
              style={{ marginBottom: '12px', padding: '14px 16px', cursor: 'pointer' }}
              onClick={() => setSummaryExpanded((v) => !v)}
            >
              <div style={{ display: 'flex', alignItems: 'center', justifyContent: 'space-between', gap: '8px' }}>
                <div>
                  <div style={{ fontSize: '12px', color: 'var(--text-muted)', fontWeight: 600 }}>Twoja kolekcja</div>
                  <div
                    className="tabular"
                    style={{
                      fontSize: '22px',
                      fontWeight: 800,
                      color: isProfit ? 'var(--green)' : 'var(--red)',
                      marginTop: '2px',
                    }}
                  >
                    {formatPln(summary?.totalValuePln ?? 0)}
                  </div>
                </div>
                <span style={{ color: 'var(--text-secondary)' }}>
                  {summaryExpanded ? <ChevronUpIcon size={20} /> : <ChevronDownIcon size={20} />}
                </span>
              </div>

              {summaryExpanded && (
                <div
                  style={{
                    marginTop: '12px',
                    paddingTop: '12px',
                    borderTop: '1px solid var(--border)',
                    display: 'grid',
                    gridTemplateColumns: 'repeat(3, minmax(0, 1fr))',
                    gap: '8px',
                  }}
                >
                  <div>
                    <div style={{ fontSize: '11px', color: 'var(--text-muted)' }}>Wartość</div>
                    <div className="tabular" style={{ fontSize: '14px', fontWeight: 700, marginTop: '2px' }}>
                      {formatPln(summary?.totalValuePln ?? 0)}
                    </div>
                  </div>
                  <div>
                    <div style={{ fontSize: '11px', color: 'var(--text-muted)' }}>
                      {isProfit ? 'Zysk' : 'Strata'}
                    </div>
                    <div
                      className="tabular"
                      style={{
                        fontSize: '14px',
                        fontWeight: 700,
                        marginTop: '2px',
                        color: isProfit ? 'var(--green)' : 'var(--red)',
                      }}
                    >
                      {formatPln(Math.abs(profit))}
                    </div>
                  </div>
                  <div>
                    <div style={{ fontSize: '11px', color: 'var(--text-muted)' }}>Liczba sztuk</div>
                    <div className="tabular" style={{ fontSize: '14px', fontWeight: 700, marginTop: '2px' }}>
                      {(summary?.totalCopies ?? 0) + (summary?.sealedCopies ?? 0)}
                    </div>
                  </div>
                </div>
              )}
            </div>

            {isEmptyCollection ? (
              <div className="vault-card" style={{ textAlign: 'center', padding: '24px 16px' }}>
                {spotlight && (
                  <div
                    style={{ width: '120px', margin: '0 auto 14px', cursor: 'pointer' }}
                    onClick={() => onSelectTarget({ kind: 'card', card: spotlight })}
                  >
                    <div className="item-thumb">
                      <MediaImage path={spotlight.imageUrl} alt={spotlight.name} />
                    </div>
                    <div style={{ fontSize: '13px', fontWeight: 600 }}>{spotlight.name}</div>
                    <div style={{ fontSize: '11px', color: 'var(--text-muted)' }}>{spotlight.setName}</div>
                  </div>
                )}
                <div style={{ fontSize: '16px', fontWeight: 700, marginBottom: '6px' }}>Kolekcja jest pusta</div>
                <div style={{ fontSize: '13px', color: 'var(--text-secondary)', marginBottom: '14px' }}>
                  Dodaj pierwsze karty lub produkty Sealed z zakładki Sety.
                </div>
                <button type="button" className="pill-btn active" onClick={onOpenSets}>
                  Przeglądaj sety
                </button>
              </div>
            ) : (
              <>
                {/* Search */}
                <div className="search-box">
                  <SearchIcon size={17} className="muted" />
                  <input
                    type="search"
                    value={query}
                    onInput={(e) => setQuery((e.target as HTMLInputElement).value)}
                    placeholder={category === 'CARDS' ? 'Szukaj w swoich kartach...' : 'Szukaj w produktach Sealed...'}
                  />
                  {query && (
                    <button type="button" onClick={() => setQuery('')} aria-label="Wyczyść">
                      <CloseIcon size={16} />
                    </button>
                  )}
                </div>

                {/* Filter + Sort bar */}
                <div className="filter-bar">
                  <button
                    type="button"
                    className={`pill-btn${filtersOpen ? ' active' : ''}`}
                    onClick={() => {
                      setFiltersOpen((v) => !v);
                      setSortOpen(false);
                    }}
                  >
                    <FilterIcon size={15} />
                    <span>Filtry</span>
                  </button>

                  <button
                    type="button"
                    className="pill-btn"
                    style={{ color: '#ffffff' }}
                    onClick={() => {
                      setSortOpen((v) => !v);
                      setFiltersOpen(false);
                    }}
                  >
                    <span>{sort === 'RECENT' ? 'Sortuj' : SORT_LABELS[sort]}</span>
                  </button>
                </div>

                {filtersOpen && (
                  <div className="dropdown-panel">
                    <div style={{ marginBottom: '12px' }}>
                      <div className="filter-section-label">Kategoria</div>
                      <div className="chip-wrap">
                        <button
                          type="button"
                          className={`pill-btn${category === 'CARDS' ? ' active' : ''}`}
                          onClick={() => setCategory('CARDS')}
                        >
                          Karty
                        </button>
                        <button
                          type="button"
                          className={`pill-btn${category === 'SEALED' ? ' active' : ''}`}
                          onClick={() => {
                            setCategory('SEALED');
                            if (sort === 'RARITY') setSort('RECENT');
                          }}
                        >
                          Sealed
                        </button>
                      </div>
                    </div>

                    <div style={{ marginBottom: category === 'CARDS' && rarities && rarities.length > 0 ? '12px' : 0 }}>
                      <div className="filter-section-label">Język</div>
                      <div className="chip-wrap">
                        {(['ALL', 'ENGLISH', 'JAPANESE'] as const).map((l) => (
                          <button
                            key={l}
                            type="button"
                            className={`pill-btn${langFilter === l ? ' active' : ''}`}
                            onClick={() => setLangFilter(l)}
                          >
                            {l === 'ALL' ? 'Wszystkie' : l === 'ENGLISH' ? 'EN' : 'JP'}
                          </button>
                        ))}
                      </div>
                    </div>

                    {category === 'CARDS' && rarities && rarities.length > 0 && (
                      <div>
                        <div className="filter-section-label">Rzadkość</div>
                        <div className="chip-wrap">
                          <button
                            type="button"
                            className={`pill-btn${rarityFilter === 'ALL' ? ' active' : ''}`}
                            onClick={() => setRarityFilter('ALL')}
                          >
                            Wszystkie
                          </button>
                          {rarities.map((r) => (
                            <button
                              key={r}
                              type="button"
                              className={`pill-btn${rarityFilter === r ? ' active' : ''}`}
                              onClick={() => setRarityFilter(r)}
                            >
                              {r}
                            </button>
                          ))}
                        </div>
                      </div>
                    )}
                  </div>
                )}

                {sortOpen && (
                  <div className="dropdown-panel">
                    <div className="filter-section-label">Sortowanie</div>
                    <div className="chip-wrap">
                      {(['RECENT', 'PRICE_DESC', 'PRICE_ASC', ...(category === 'CARDS' ? ['RARITY'] : [])] as CollectionSort[]).map(
                        (s) => (
                          <button
                            key={s}
                            type="button"
                            className={`pill-btn${sort === s ? ' active' : ''}`}
                            onClick={() => {
                              setSort(s);
                              setSortOpen(false);
                            }}
                          >
                            {SORT_LABELS[s]}
                          </button>
                        ),
                      )}
                    </div>
                  </div>
                )}

                {/* Items grid */}
                {category === 'CARDS' ? (
                  <div className="grid-2">
                    {filteredCards.map((g) => {
                      const price = cardPrice(g);
                      const badge = languageBadgeLabel(g.card);
                      return (
                        <button
                          key={g.card.cardId}
                          type="button"
                          className="item-tile"
                          onClick={() => onSelectTarget({ kind: 'card', card: g.card })}
                        >
                          <div className="item-thumb">
                            <MediaImage path={g.card.imageUrl} alt={g.card.name} />
                            {badge && <span className="badge-lang">{badge}</span>}
                            <span className="badge-qty tabular">{g.totalQuantity}x</span>
                          </div>
                          <div className="item-name">{g.card.name}</div>
                          {price != null && <div className="item-price tabular">{formatPln(price)}</div>}
                        </button>
                      );
                    })}
                  </div>
                ) : (
                  <div className="grid-2">
                    {filteredSealed.map((g) => {
                      const price = sealedPrice(g);
                      const badge = languageBadgeLabel(g.sealed);
                      return (
                        <button
                          key={g.sealed.sealedId}
                          type="button"
                          className="item-tile"
                          onClick={() => onSelectTarget({ kind: 'sealed', sealed: g.sealed })}
                        >
                          <div className="item-thumb item-thumb--sealed">
                            <MediaImage path={g.sealed.imageUrl} alt={g.sealed.name} />
                            {badge && <span className="badge-lang">{badge}</span>}
                            <span className="badge-qty tabular">{g.totalQuantity}x</span>
                          </div>
                          <div className="item-name">{g.sealed.name}</div>
                          {price != null && <div className="item-price tabular">{formatPln(price)}</div>}
                        </button>
                      );
                    })}
                  </div>
                )}
              </>
            )}
          </>
        )}
      </div>
    </div>
  );
}
