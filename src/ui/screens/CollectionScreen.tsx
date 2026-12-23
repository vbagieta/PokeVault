import { useEffect, useMemo, useRef, useState } from 'preact/hooks';
import {
  cardLanguage,
  compareByNumber,
  compareByRarityAsc,
  compareByRarityDesc,
  effectiveUnitPricePln,
  ensureEmptySpotlightCardPicked,
  formatPln,
  languageBadgeLabel,
  parseCardmarketPriceType,
  sealedEffectiveUnitPricePln,
  useEmptySpotlightCard,
  useGroupedCollection,
  useGroupedSealedCollection,
  useIsDatabaseReady,
  useVaultPrefs,
  type CardLanguage,
  type CardVariant,
  type GroupedCollectionCard,
  type GroupedCollectionSealed,
} from '../../core';
import type { DetailTarget } from '../components/CardDetailSheet';
import {
  ChevronDownIcon,
  ChevronUpIcon,
  CloseIcon,
  PlusIcon,
  SearchIcon,
  SettingsIcon,
} from '../components/Icons';
import { MediaImage } from '../components/MediaImage';
import { SortMenuPopover } from '../components/SortMenuPopover';

interface CollectionScreenProps {
  resetTrigger: number;
  onOpenSettings: () => void;
  onOpenSets: () => void;
  onOpenCustomAdd: (mode: 'CARD' | 'PRODUCT') => void;
  onSelectTarget: (target: DetailTarget) => void;
  onScrollCollapsedChanged?: (collapsed: boolean) => void;
}

type CategoryTab = 'CARDS' | 'SEALED';
type LangFilter = 'ALL' | CardLanguage;
type CardsSort = 'DEFAULT' | 'PRICE_DESC' | 'PRICE_ASC' | 'RARITY_DESC' | 'RARITY_ASC' | 'NUMBER';
type SealedSort = 'DEFAULT' | 'PRICE_DESC' | 'PRICE_ASC';

const CARDS_SORT_LABELS: Record<CardsSort, { label: string; short: string }> = {
  DEFAULT: { label: 'Ostatnio dodane', short: 'Ostatnie' },
  PRICE_DESC: { label: 'Cena malejąco', short: 'Cena ↓' },
  PRICE_ASC: { label: 'Cena rosnąco', short: 'Cena ↑' },
  RARITY_DESC: { label: 'Rzadkość malejąco', short: 'Rzadkość ↓' },
  RARITY_ASC: { label: 'Rzadkość rosnąco', short: 'Rzadkość ↑' },
  NUMBER: { label: 'Numer karty', short: 'Numer' },
};

const SEALED_SORT_LABELS: Record<SealedSort, { label: string; short: string }> = {
  DEFAULT: { label: 'Ostatnio dodane', short: 'Ostatnie' },
  PRICE_DESC: { label: 'Cena malejąco', short: 'Cena ↓' },
  PRICE_ASC: { label: 'Cena rosnąco', short: 'Cena ↑' },
};

const LANG_ORDER: CardLanguage[] = ['ENGLISH', 'JAPANESE', 'CHINESE'];
const LANG_SHORT: Record<CardLanguage, string> = {
  ENGLISH: 'EN',
  JAPANESE: 'JP',
  CHINESE: 'ZH',
};

export function CollectionScreen({
  resetTrigger,
  onOpenSettings,
  onOpenSets,
  onOpenCustomAdd,
  onSelectTarget,
  onScrollCollapsedChanged,
}: CollectionScreenProps) {
  const isDbReady = useIsDatabaseReady();
  const prefs = useVaultPrefs();
  const priceType = parseCardmarketPriceType(prefs.priceMetricMode);
  const groupedCards = useGroupedCollection();
  const groupedSealed = useGroupedSealedCollection();
  const spotlight = useEmptySpotlightCard();

  const defaultCardsSort = (
    prefs.defaultCollectionSort in CARDS_SORT_LABELS ? prefs.defaultCollectionSort : 'DEFAULT'
  ) as CardsSort;
  const defaultSealedSort = (
    prefs.defaultCollectionSealedSort in SEALED_SORT_LABELS ? prefs.defaultCollectionSealedSort : 'DEFAULT'
  ) as SealedSort;

  const [filtersOpen, setFiltersOpen] = useState(false);
  const [sortOpen, setSortOpen] = useState(false);
  const sortBtnRef = useRef<HTMLButtonElement>(null);
  const [searchOpen, setSearchOpen] = useState(false);
  const [category, setCategory] = useState<CategoryTab>('CARDS');
  const [langFilter, setLangFilter] = useState<LangFilter>('ALL');
  const [rarityFilter, setRarityFilter] = useState<string>('ALL');
  const [manualCardsSort, setManualCardsSort] = useState<CardsSort | null>(null);
  const [manualSealedSort, setManualSealedSort] = useState<SealedSort | null>(null);
  const [query, setQuery] = useState('');

  const cardsSort = manualCardsSort ?? defaultCardsSort;
  const sealedSort = manualSealedSort ?? defaultSealedSort;

  // Re-tapping Kolekcja resets filters, search, sort and scrolls to top
  useEffect(() => {
    if (resetTrigger > 0) {
      setFiltersOpen(false);
      setSortOpen(false);
      setSearchOpen(false);
      setQuery('');
      setLangFilter('ALL');
      setRarityFilter('ALL');
      setManualCardsSort(null);
      setManualSealedSort(null);
      window.scrollTo({ top: 0, behavior: 'auto' });
    }
  }, [resetTrigger]);

  // Collapse FloatingNavBar on scroll down, expand on scroll up (Android v1.11.3)
  useEffect(() => {
    if (!onScrollCollapsedChanged) return;
    let lastY = window.scrollY;
    let collapsed = false;
    onScrollCollapsedChanged(false);
    const onScroll = () => {
      const y = window.scrollY;
      const dy = y - lastY;
      if (y < 24) {
        if (collapsed) {
          collapsed = false;
          onScrollCollapsedChanged(false);
        }
      } else if (dy > 14 && !collapsed) {
        collapsed = true;
        onScrollCollapsedChanged(true);
      } else if (dy < -14 && collapsed) {
        collapsed = false;
        onScrollCollapsedChanged(false);
      }
      lastY = y;
    };
    window.addEventListener('scroll', onScroll, { passive: true });
    return () => {
      window.removeEventListener('scroll', onScroll);
      onScrollCollapsedChanged(false);
    };
  }, [onScrollCollapsedChanged]);

  useEffect(() => {
    if (isDbReady && groupedCards?.length === 0 && groupedSealed?.length === 0) {
      ensureEmptySpotlightCardPicked();
    }
  }, [isDbReady, groupedCards?.length, groupedSealed?.length]);

  const cardPrice = (g: GroupedCollectionCard): number | null => {
    const firstVar = (g.entries[0]?.item.variant as CardVariant) ?? 'NORMAL';
    return effectiveUnitPricePln(g.card, firstVar, prefs.eurPlnRate, priceType);
  };

  const sealedPrice = (g: GroupedCollectionSealed): number | null =>
    sealedEffectiveUnitPricePln(g.sealed, prefs.eurPlnRate, priceType);

  // Dynamic language filter: show only languages actually present in the current tab's collection
  const availableLanguages = useMemo(() => {
    const present = new Set<CardLanguage>();
    if (category === 'SEALED') {
      groupedSealed?.forEach((g) => present.add(cardLanguage(g.sealed)));
    } else {
      groupedCards?.forEach((g) => present.add(cardLanguage(g.card)));
    }
    return LANG_ORDER.filter((l) => present.has(l));
  }, [category, groupedCards, groupedSealed]);

  const effectiveLangFilter: LangFilter =
    availableLanguages.length <= 1 || (langFilter !== 'ALL' && !availableLanguages.includes(langFilter))
      ? 'ALL'
      : langFilter;

  const availableRarities = useMemo(() => {
    const set = new Set<string>();
    groupedCards?.forEach((g) => {
      if (effectiveLangFilter !== 'ALL' && cardLanguage(g.card) !== effectiveLangFilter) return;
      if (g.card.rarity.trim()) set.add(g.card.rarity.trim());
    });
    return [...set].sort((a, b) => a.localeCompare(b));
  }, [groupedCards, effectiveLangFilter]);

  const hasDuplicates = useMemo(
    () =>
      (groupedCards ?? []).some(
        (g) =>
          (effectiveLangFilter === 'ALL' || cardLanguage(g.card) === effectiveLangFilter) &&
          g.totalQuantity > 1,
      ),
    [groupedCards, effectiveLangFilter],
  );

  const filteredCards = useMemo(() => {
    if (!groupedCards) return [];
    const q = query.trim().toLowerCase();
    const list = groupedCards.filter((g) => {
      if (effectiveLangFilter !== 'ALL' && cardLanguage(g.card) !== effectiveLangFilter) return false;
      if (rarityFilter === 'DUPLICATES' && g.totalQuantity <= 1) return false;
      if (rarityFilter !== 'ALL' && rarityFilter !== 'DUPLICATES' && g.card.rarity.trim() !== rarityFilter) {
        return false;
      }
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
    if (cardsSort === 'DEFAULT') {
      sorted.sort((a, b) => b.latestAddedAt - a.latestAddedAt);
    } else if (cardsSort === 'NUMBER') {
      sorted.sort((a, b) => compareByNumber(a.card, b.card));
    } else if (cardsSort === 'RARITY_DESC') {
      sorted.sort((a, b) => compareByRarityDesc(a.card, b.card, prefs.customRarityOrder));
    } else if (cardsSort === 'RARITY_ASC') {
      sorted.sort((a, b) => compareByRarityAsc(a.card, b.card, prefs.customRarityOrder));
    } else if (cardsSort === 'PRICE_DESC' || cardsSort === 'PRICE_ASC') {
      sorted.sort((a, b) => {
        const pa = cardPrice(a);
        const pb = cardPrice(b);
        if (pa == null && pb == null) return b.latestAddedAt - a.latestAddedAt;
        if (pa == null) return 1;
        if (pb == null) return -1;
        return cardsSort === 'PRICE_DESC' ? pb - pa : pa - pb;
      });
    }
    return sorted;
  }, [groupedCards, effectiveLangFilter, rarityFilter, query, cardsSort, prefs.eurPlnRate, priceType, prefs.customRarityOrder]);

  const filteredSealed = useMemo(() => {
    if (!groupedSealed) return [];
    const q = query.trim().toLowerCase();
    const list = groupedSealed.filter((g) => {
      if (effectiveLangFilter !== 'ALL' && cardLanguage(g.sealed) !== effectiveLangFilter) return false;
      if (q) {
        const hit = g.sealed.name.toLowerCase().includes(q) || g.sealed.setName.toLowerCase().includes(q);
        if (!hit) return false;
      }
      return true;
    });

    const sorted = [...list];
    sorted.sort((a, b) => {
      const pa = sealedPrice(a);
      const pb = sealedPrice(b);
      if (pa == null && pb == null) return b.latestAddedAt - a.latestAddedAt;
      if (pa == null) return 1;
      if (pb == null) return -1;
      if (sealedSort === 'PRICE_DESC') return pb - pa;
      if (sealedSort === 'PRICE_ASC') return pa - pb;
      return b.latestAddedAt - a.latestAddedAt;
    });
    return sorted;
  }, [groupedSealed, effectiveLangFilter, query, sealedSort, prefs.eurPlnRate, priceType]);

  const cardsCount = groupedCards?.length ?? 0;
  const sealedCount = groupedSealed?.length ?? 0;
  const hasBoth = cardsCount > 0 && sealedCount > 0;
  const isSealedTab = hasBoth ? category === 'SEALED' : sealedCount > 0 && cardsCount === 0;
  const isEmptyCollection =
    groupedCards !== undefined && groupedSealed !== undefined && cardsCount === 0 && sealedCount === 0;

  const hasActiveFilter =
    (availableLanguages.length > 1 && effectiveLangFilter !== 'ALL') ||
    (!isSealedTab && rarityFilter !== 'ALL');
  const isCustomSort = isSealedTab ? sealedSort !== defaultSealedSort : cardsSort !== defaultCardsSort;

  const sortButtonLabel = !isCustomSort
    ? 'Sortuj'
    : isSealedTab
      ? SEALED_SORT_LABELS[sealedSort].short
      : CARDS_SORT_LABELS[cardsSort].short;

  return (
    <div className="app-shell">
      <header className="screen-header">
        <div style={{ minWidth: 0, flex: 1 }}>
          <h1 className="screen-title">
            <span className="mobile-only">PokéVault</span>
            <span className="desktop-only">Kolekcja</span>
          </h1>
          <div className="screen-subtitle">
            <span className="mobile-only">Kolekcja kart Pokémon</span>
            <span className="desktop-only">Twoja kolekcja kart Pokémon</span>
          </div>
        </div>
        <div className="header-actions">
          {!isEmptyCollection && (
            <button
              type="button"
              className={`icon-btn${searchOpen || query ? ' active' : ''}`}
              onClick={() => {
                setSearchOpen((v) => {
                  if (v) setQuery('');
                  return !v;
                });
              }}
              aria-label="Szukaj"
            >
              <SearchIcon size={19} />
            </button>
          )}
          <button
            type="button"
            className="icon-btn"
            onClick={() => onOpenCustomAdd(isSealedTab ? 'PRODUCT' : 'CARD')}
            aria-label="Dodaj własną kartę lub produkt"
          >
            <PlusIcon size={20} />
          </button>
          <button type="button" className="icon-btn mobile-only" onClick={onOpenSettings} aria-label="Ustawienia">
            <SettingsIcon size={20} />
          </button>
        </div>
      </header>

      <div className="container">
        {isEmptyCollection ? (
          <div className="vault-card" style={{ textAlign: 'center', padding: '28px 20px', marginTop: '16px' }}>
            {!isDbReady ? (
              <>
                <div style={{ fontSize: '18px', fontWeight: 700, marginBottom: '8px' }}>Pobierz moduły kart</div>
                <div style={{ fontSize: '13px', color: 'var(--text-secondary)', marginBottom: '18px' }}>
                  Zaimportuj paczki z setami w ustawieniach, aby przeglądać katalog i budować kolekcję.
                </div>
                <button type="button" className="pill-btn solid-white" style={{ height: 42, padding: '0 20px' }} onClick={onOpenSettings}>
                  Przejdź do ustawień
                </button>
              </>
            ) : (
              <>
                {spotlight && (
                  <div
                    style={{ width: '120px', margin: '0 auto 14px', cursor: 'pointer' }}
                    onClick={() => onSelectTarget({ kind: 'card', card: spotlight })}
                  >
                    <div className="item-thumb">
                      <MediaImage path={spotlight.imageUrl} alt={spotlight.name} />
                    </div>
                  </div>
                )}
                <div style={{ fontSize: '15px', fontWeight: 600, marginBottom: '14px' }}>
                  Dodaj pierwszą kartę Pokémon w zakładce sety.
                </div>
                <button type="button" className="pill-btn solid-white" style={{ height: 40, padding: '0 18px' }} onClick={onOpenSets}>
                  Przeglądaj sety
                </button>
              </>
            )}
          </div>
        ) : (
          <>
            {/* Search bar (toggled from header icon) */}
            {searchOpen && (
              <div className="search-box">
                <SearchIcon size={17} className="muted" />
                <input
                  type="search"
                  autoFocus
                  value={query}
                  onInput={(e) => setQuery((e.target as HTMLInputElement).value)}
                  placeholder={isSealedTab ? 'Szukaj produktu...' : 'Szukaj karty...'}
                />
                {query && (
                  <button type="button" onClick={() => setQuery('')} aria-label="Wyczyść">
                    <CloseIcon size={16} />
                  </button>
                )}
              </div>
            )}

            {/* Filter + Sort group (zero double gap when dropdown is collapsed) */}
            <div className="filter-group">
            <div className="filter-bar">
              <button
                type="button"
                disabled={isSealedTab}
                className={`filter-toggle-btn${!isSealedTab && (hasActiveFilter || filtersOpen) ? ' has-active' : ''}`}
                onClick={() => {
                  if (isSealedTab) return;
                  setFiltersOpen((v) => !v);
                  setSortOpen(false);
                }}
              >
                <span style={{ overflow: 'hidden', textOverflow: 'ellipsis', whiteSpace: 'nowrap' }}>
                  {!isSealedTab && hasActiveFilter
                    ? `Filtry · ${[
                        effectiveLangFilter !== 'ALL' ? LANG_SHORT[effectiveLangFilter] : null,
                        rarityFilter !== 'ALL'
                          ? rarityFilter === 'DUPLICATES'
                            ? 'Duplikaty'
                            : rarityFilter
                          : null,
                      ]
                        .filter(Boolean)
                        .join(', ')}`
                    : 'Filtry'}
                </span>
                {!isSealedTab && filtersOpen ? <ChevronUpIcon size={18} /> : <ChevronDownIcon size={18} />}
              </button>

              <button
                ref={sortBtnRef}
                type="button"
                className={`pill-btn sort-btn${isCustomSort ? ' has-active' : ''}`}
                onClick={() => {
                  setSortOpen((v) => !v);
                  setFiltersOpen(false);
                }}
              >
                {sortButtonLabel}
              </button>

              {isSealedTab ? (
                <SortMenuPopover
                  open={sortOpen}
                  anchorRef={sortBtnRef}
                  selected={sealedSort}
                  items={(Object.keys(SEALED_SORT_LABELS) as SealedSort[]).map((opt) => ({
                    value: opt,
                    label: SEALED_SORT_LABELS[opt].label,
                  }))}
                  onSelect={(opt) => {
                    setManualSealedSort(opt);
                    setSortOpen(false);
                    window.scrollTo(0, 0);
                  }}
                  onClose={() => setSortOpen(false)}
                />
              ) : (
                <SortMenuPopover
                  open={sortOpen}
                  anchorRef={sortBtnRef}
                  selected={cardsSort}
                  items={(Object.keys(CARDS_SORT_LABELS) as CardsSort[]).map((opt) => ({
                    value: opt,
                    label: CARDS_SORT_LABELS[opt].label,
                  }))}
                  onSelect={(opt) => {
                    setManualCardsSort(opt);
                    setSortOpen(false);
                    window.scrollTo(0, 0);
                  }}
                  onClose={() => setSortOpen(false)}
                />
              )}
            </div>

            {/* Expandable Filters Dropdown */}
            <div className={`collapse-grid${filtersOpen ? ' open' : ''}`}>
              <div className="collapse-inner">
                <div className="dropdown-panel" style={{ display: 'flex', flexDirection: 'column', gap: '12px' }}>
                  {availableLanguages.length > 1 && (
                    <div>
                      <div className="filter-section-label">Język</div>
                      <div className="chip-wrap">
                        <button
                          type="button"
                          className={`option-chip${effectiveLangFilter === 'ALL' ? ' active' : ''}`}
                          onClick={() => setLangFilter('ALL')}
                        >
                          Wszystkie
                        </button>
                        {availableLanguages.map((lang) => (
                          <button
                            key={lang}
                            type="button"
                            className={`option-chip${effectiveLangFilter === lang ? ' active' : ''}`}
                            onClick={() => setLangFilter(lang)}
                          >
                            {LANG_SHORT[lang]}
                          </button>
                        ))}
                      </div>
                    </div>
                  )}

                  {!isSealedTab && (availableRarities.length > 0 || hasDuplicates) && (
                    <div>
                      <div className="filter-section-label">Rzadkość</div>
                      <div className="chip-wrap">
                        <button
                          type="button"
                          className={`option-chip${rarityFilter === 'ALL' ? ' active' : ''}`}
                          onClick={() => setRarityFilter('ALL')}
                        >
                          Wszystkie
                        </button>
                        {hasDuplicates && (
                          <button
                            type="button"
                            className={`option-chip${rarityFilter === 'DUPLICATES' ? ' active' : ''}`}
                            onClick={() => setRarityFilter('DUPLICATES')}
                          >
                            Duplikaty
                          </button>
                        )}
                        {availableRarities.map((r) => (
                          <button
                            key={r}
                            type="button"
                            className={`option-chip${rarityFilter === r ? ' active' : ''}`}
                            onClick={() => setRarityFilter(r)}
                          >
                            {r}
                          </button>
                        ))}
                      </div>
                    </div>
                  )}
                </div>
              </div>
            </div>
            </div>

            {/* Karty / Produkty switcher (unified CustomOptionChip style) */}
            {hasBoth && (
              <div style={{ display: 'flex', gap: '8px' }}>
                <button
                  type="button"
                  className={`option-chip${!isSealedTab ? ' active' : ''}`}
                  style={{ flex: 1 }}
                  onClick={() => {
                    setCategory('CARDS');
                    setFiltersOpen(false);
                    setSortOpen(false);
                  }}
                >
                  Karty ({cardsCount})
                </button>
                <button
                  type="button"
                  className={`option-chip${isSealedTab ? ' active' : ''}`}
                  style={{ flex: 1 }}
                  onClick={() => {
                    setCategory('SEALED');
                    setFiltersOpen(false);
                    setSortOpen(false);
                  }}
                >
                  Produkty ({sealedCount})
                </button>
              </div>
            )}

            {/* Grid */}
            {!isSealedTab ? (
              <div className="grid-3">
                {filteredCards.map((g) => {
                  const p = cardPrice(g);
                  const badge = availableLanguages.length > 1 ? languageBadgeLabel(g.card) : null;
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
                        {g.totalQuantity > 1 && <span className="badge-qty">×{g.totalQuantity}</span>}
                      </div>
                      <div className="item-name">{g.card.name}</div>
                      <div className="item-price tabular" style={{ color: p != null ? 'var(--green)' : 'var(--text-muted)' }}>
                        {p != null ? formatPln(p) : '—'}
                      </div>
                    </button>
                  );
                })}
              </div>
            ) : (
              <div className="grid-2">
                {filteredSealed.map((g) => {
                  const p = sealedPrice(g);
                  const badge = availableLanguages.length > 1 ? languageBadgeLabel(g.sealed) : null;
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
                        {g.totalQuantity > 1 && <span className="badge-qty">×{g.totalQuantity}</span>}
                      </div>
                      <div className="item-name">{g.sealed.name}</div>
                      <div className="item-price tabular" style={{ color: p != null ? 'var(--green)' : 'var(--text-muted)' }}>
                        {p != null ? formatPln(p) : '—'}
                      </div>
                    </button>
                  );
                })}
              </div>
            )}
          </>
        )}
      </div>
    </div>
  );
}
