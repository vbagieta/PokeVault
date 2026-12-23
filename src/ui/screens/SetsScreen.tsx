import { useEffect, useMemo, useRef, useState } from 'preact/hooks';
import {
  cardLanguage,
  compareByNumber,
  compareByPriceAsc,
  compareByPriceDesc,
  compareByRarityAsc,
  compareByRarityDesc,
  displaySetCode,
  effectiveUnitPricePln,
  formatPln,
  languageBadgeLabel,
  parseCardmarketPriceType,
  prefetchImageUrls,
  sealedEffectiveUnitPricePln,
  setIconUrl,
  useCardSearch,
  useCardsInSet,
  useGroupedCollection,
  useGroupedSealedCollection,
  useSealedInSet,
  useSealedSearch,
  useSetCatalogCountMap,
  useSetOwnedCountMap,
  useSets,
  useVaultPrefs,
  type CardCatalogEntity,
  type CardLanguage,
  type SealedProductEntity,
  type SetEntity,
} from '../../core';
import type { DetailTarget } from '../components/CardDetailSheet';
import {
  ArrowBackIcon,
  ChevronDownIcon,
  ChevronUpIcon,
  CloseIcon,
  SearchIcon,
  SettingsIcon,
} from '../components/Icons';
import { MediaImage } from '../components/MediaImage';
import { SortMenuPopover } from '../components/SortMenuPopover';
import { useBodyScrollLock } from '../hooks/useBodyScrollLock';
import { useSwipeBack } from '../hooks/useSwipeBack';

interface SetsScreenProps {
  resetTrigger: number;
  closeSetSignal?: number;
  onSetOpenChanged?: (open: boolean) => void;
  onOpenSettings: () => void;
  onSelectTarget: (target: DetailTarget) => void;
  onScrollCollapsedChanged?: (collapsed: boolean) => void;
}

type SetLangFilter = 'ALL' | 'ENGLISH' | 'JAPANESE';
type SetStatusFilter = 'ALL' | 'STARTED' | 'COMPLETED';
type SetSortOrder = 'NEWEST' | 'OLDEST';
type CardSearchSort = 'DEFAULT' | 'PRICE_DESC' | 'PRICE_ASC' | 'RARITY_DESC' | 'RARITY_ASC';
type InsideTab = 'CARDS' | 'SEALED';
type InsideOwnedFilter = 'ALL' | 'UNOWNED' | 'OWNED';
type InsideSort = 'NUMBER' | 'PRICE_DESC' | 'PRICE_ASC' | 'RARITY_DESC' | 'RARITY_ASC';
type InsideSealedSort = 'DEFAULT' | 'PRICE_DESC' | 'PRICE_ASC';

const SET_SORT_LABELS: Record<SetSortOrder, { label: string; short: string }> = {
  NEWEST: { label: 'Najnowsze', short: 'Najnowsze' },
  OLDEST: { label: 'Najstarsze', short: 'Najstarsze' },
};

const SEARCH_CARD_SORT_LABELS: Record<CardSearchSort, { label: string; short: string }> = {
  DEFAULT: { label: 'Domyślnie', short: 'Sortuj' },
  PRICE_DESC: { label: 'Cena malejąco', short: 'Cena ↓' },
  PRICE_ASC: { label: 'Cena rosnąco', short: 'Cena ↑' },
  RARITY_DESC: { label: 'Rzadkość malejąco', short: 'Rzadkość ↓' },
  RARITY_ASC: { label: 'Rzadkość rosnąco', short: 'Rzadkość ↑' },
};

const INSIDE_SORT_LABELS: Record<InsideSort, { label: string; short: string }> = {
  NUMBER: { label: 'Numer karty', short: 'Numer' },
  PRICE_DESC: { label: 'Cena malejąco', short: 'Cena ↓' },
  PRICE_ASC: { label: 'Cena rosnąco', short: 'Cena ↑' },
  RARITY_DESC: { label: 'Rzadkość malejąco', short: 'Rzadkość ↓' },
  RARITY_ASC: { label: 'Rzadkość rosnąco', short: 'Rzadkość ↑' },
};

const INSIDE_SEALED_SORT_LABELS: Record<InsideSealedSort, { label: string; short: string }> = {
  DEFAULT: { label: 'Domyślnie', short: 'Domyślnie' },
  PRICE_DESC: { label: 'Cena malejąco', short: 'Cena ↓' },
  PRICE_ASC: { label: 'Cena rosnąco', short: 'Cena ↑' },
};

const OWNED_LABELS: Record<InsideOwnedFilter, string> = {
  ALL: 'Wszystkie',
  UNOWNED: 'Niezebrane',
  OWNED: 'Zebrane',
};

function SetGridTile({
  set,
  owned,
  total,
  onClick,
}: {
  set: SetEntity;
  owned: number;
  total: number;
  onClick: () => void;
}) {
  const pct = total > 0 ? Math.min(100, Math.round((owned / total) * 100)) : 0;

  return (
    <button type="button" className="set-tile" onClick={onClick}>
      <div className="set-logo-wrap">
        <MediaImage
          path={setIconUrl(set) ?? set.logoUrl}
          alt={set.name}
          fallbackSrc="/PokeVault/fallback-logo.png"
          className="set-logo-img"
        />
      </div>
      <div className="set-name">{set.name}</div>
      <div className="set-progress-row">
        <div className="progress-track">
          <div className="progress-fill" style={{ width: `${pct}%` }} />
        </div>
        <span className="progress-pct tabular">{pct}%</span>
      </div>
    </button>
  );
}

export function SetsScreen({
  resetTrigger,
  closeSetSignal = 0,
  onSetOpenChanged,
  onOpenSettings,
  onSelectTarget,
  onScrollCollapsedChanged,
}: SetsScreenProps) {
  const sets = useSets();
  const prefs = useVaultPrefs();
  const ownedMap = useSetOwnedCountMap(prefs.hideUnmappedSealed);
  const catalogCountMap = useSetCatalogCountMap(prefs.hideUnmappedSealed);
  const priceType = parseCardmarketPriceType(prefs.priceMetricMode);

  const defaultSetCardsSort = (
    prefs.defaultSetCardsSort in INSIDE_SORT_LABELS ? prefs.defaultSetCardsSort : 'NUMBER'
  ) as InsideSort;
  const defaultSetSealedSort = (
    prefs.defaultSetSealedSort in INSIDE_SEALED_SORT_LABELS ? prefs.defaultSetSealedSort : 'DEFAULT'
  ) as InsideSealedSort;

  const groupedCards = useGroupedCollection();
  const groupedSealed = useGroupedSealedCollection();

  const [selectedSet, setSelectedSet] = useState<SetEntity | null>(null);
  const [setExiting, setSetExiting] = useState(false);
  const setOverlayRef = useRef<HTMLDivElement>(null);
  const setScrollRef = useRef<HTMLDivElement>(null);

  useBodyScrollLock(Boolean(selectedSet));

  useEffect(() => {
    onSetOpenChanged?.(Boolean(selectedSet));
    return () => {
      onSetOpenChanged?.(false);
    };
  }, [Boolean(selectedSet), onSetOpenChanged]);

  // Outer sets list controls
  const [query, setQuery] = useState('');
  const [filtersOpen, setFiltersOpen] = useState(false);
  const [sortOpen, setSortOpen] = useState(false);
  const [searchSortOpen, setSearchSortOpen] = useState(false);
  const [langFilter, setLangFilter] = useState<SetLangFilter>('ALL');
  const [statusFilter, setStatusFilter] = useState<SetStatusFilter>('ALL');
  const [setSort, setSetSort] = useState<SetSortOrder>('NEWEST');
  const [cardSearchSort, setCardSearchSort] = useState<CardSearchSort>('DEFAULT');
  const [scrolledPastSets, setScrolledPastSets] = useState(false);
  const cardsSectionRef = useRef<HTMLDivElement>(null);
  const outerSortBtnRef = useRef<HTMLButtonElement>(null);
  const searchSortBtnRef = useRef<HTMLButtonElement>(null);
  const insideSortBtnRef = useRef<HTMLButtonElement>(null);

  // Inside-set controls
  const [insideTab, setInsideTab] = useState<InsideTab>('CARDS');
  const [insideFilter, setInsideFilter] = useState<InsideOwnedFilter>('ALL');
  const [insideFiltersOpen, setInsideFiltersOpen] = useState(false);
  const [manualInsideSort, setManualInsideSort] = useState<InsideSort | null>(null);
  const [manualInsideSealedSort, setManualInsideSealedSort] = useState<InsideSealedSort | null>(null);
  const [insideSortOpen, setInsideSortOpen] = useState(false);

  const insideSort = manualInsideSort ?? defaultSetCardsSort;
  const insideSealedSort = manualInsideSealedSort ?? defaultSetSealedSort;

  const setCards = useCardsInSet(selectedSet?.setId ?? null);
  const setSealed = useSealedInSet(selectedSet?.setId ?? null);

  // Batch-prefetch images when opening a set so cards appear instantly
  useEffect(() => {
    if (!selectedSet) return;
    const paths = [
      ...(setCards ?? []).slice(0, 60).map((c) => c.imageUrl),
      ...(setSealed ?? []).slice(0, 30).map((s) => s.imageUrl),
    ];
    if (paths.length > 0) void prefetchImageUrls(paths);
  }, [selectedSet?.setId, setCards, setSealed]);

  const hasSearchQuery = query.trim().length > 0;
  const searchLang: CardLanguage | null = langFilter === 'ALL' ? null : langFilter;
  // Critical perf fix: skip scanning 20k+ catalog rows when query is empty or inside a set
  const searchEnabled = !selectedSet && hasSearchQuery;
  const searchedCards = useCardSearch(query, null, searchLang, searchEnabled);
  const searchedSealed = useSealedSearch(query, null, searchLang, searchEnabled);

  // Navbar Sety tap resets query, filters, sort, closes open set and scrolls to top
  useEffect(() => {
    if (resetTrigger > 0) {
      setSelectedSet(null);
      setSetExiting(false);
      setQuery('');
      setFiltersOpen(false);
      setSortOpen(false);
      setSearchSortOpen(false);
      setLangFilter('ALL');
      setStatusFilter('ALL');
      setSetSort('NEWEST');
      setCardSearchSort('DEFAULT');
      window.scrollTo({ top: 0, behavior: 'auto' });
    }
  }, [resetTrigger]);

  // Hide "Filtry / Sortuj" when user has scrolled past the sets section during search
  useEffect(() => {
    if (!hasSearchQuery || selectedSet) {
      setScrolledPastSets(false);
      return;
    }
    const onScroll = () => {
      const el = cardsSectionRef.current;
      if (!el) {
        setScrolledPastSets(false);
        return;
      }
      const rect = el.getBoundingClientRect();
      const past = rect.top < 110;
      setScrolledPastSets(past);
      if (past) setSortOpen(false);
    };
    window.addEventListener('scroll', onScroll, { passive: true });
    onScroll();
    return () => window.removeEventListener('scroll', onScroll);
  }, [hasSearchQuery, selectedSet]);

  const ownedCardQtyMap = useMemo(() => {
    const m = new Map<string, number>();
    groupedCards?.forEach((g) => m.set(g.card.cardId, g.totalQuantity));
    return m;
  }, [groupedCards]);

  const ownedSealedQtyMap = useMemo(() => {
    const m = new Map<string, number>();
    groupedSealed?.forEach((g) => m.set(g.sealed.sealedId, g.totalQuantity));
    return m;
  }, [groupedSealed]);

  const openSet = (s: SetEntity) => {
    setSelectedSet(s);
    setSetExiting(false);
    setInsideTab('CARDS');
    setInsideFilter('ALL');
    setInsideFiltersOpen(false);
    setManualInsideSort(null);
    setManualInsideSealedSort(null);
    setInsideSortOpen(false);
  };

  const closeSet = () => {
    if (!selectedSet) return;
    setSetExiting(true);
    window.setTimeout(() => {
      setSelectedSet(null);
      setSetExiting(false);
    }, 220);
  };

  // Triggered by hardware/browser back button via App history stack
  const prevCloseSignalRef = useRef(closeSetSignal);
  useEffect(() => {
    if (closeSetSignal !== prevCloseSignalRef.current) {
      prevCloseSignalRef.current = closeSetSignal;
      if (selectedSet && !setExiting) closeSet();
    }
  }, [closeSetSignal, selectedSet, setExiting]);

  const swipeBack = useSwipeBack(setOverlayRef, Boolean(selectedSet) && !setExiting, closeSet);

  // Collapse FloatingNavBar on scroll down, expand on scroll up (both outer sets list & inside-set view)
  useEffect(() => {
    if (!onScrollCollapsedChanged) return;
    const scroller = selectedSet ? setScrollRef.current : null;
    let lastY = scroller ? scroller.scrollTop : window.scrollY;
    let collapsed = false;
    onScrollCollapsedChanged(false);
    const onScroll = () => {
      const y = scroller ? scroller.scrollTop : window.scrollY;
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
    const target: EventTarget = scroller ?? window;
    target.addEventListener('scroll', onScroll, { passive: true });
    return () => {
      target.removeEventListener('scroll', onScroll);
      onScrollCollapsedChanged(false);
    };
  }, [onScrollCollapsedChanged, selectedSet?.setId]);

  const setTotalCards = (s: SetEntity): number =>
    catalogCountMap?.get(s.setId) ?? (s.totalCount || s.officialCount);

  // Dynamic catalog languages
  const availableLanguages = useMemo(() => {
    const langs = new Set<SetLangFilter>();
    sets?.forEach((s) => {
      if (cardLanguage(s) === 'JAPANESE') langs.add('JAPANESE');
      else langs.add('ENGLISH');
    });
    return langs;
  }, [sets]);

  const hasPriceOrCmIdCard = (c: CardCatalogEntity) =>
    !prefs.hideUnmappedSealed ||
    (c.cardmarketProductId != null && c.cardmarketProductId > 0) ||
    (c.manualPricePln != null && c.manualPricePln > 0);

  const hasPriceOrCmIdSealed = (s: SealedProductEntity) =>
    !prefs.hideUnmappedSealed ||
    (s.cardmarketProductId != null && s.cardmarketProductId > 0) ||
    (s.manualPricePln != null && s.manualPricePln > 0);

  const { filteredSets, startedCount, completedCount } = useMemo(() => {
    if (!sets) return { filteredSets: [] as SetEntity[], startedCount: 0, completedCount: 0 };
    let started = 0;
    let completed = 0;
    for (const s of sets) {
      if (prefs.hiddenSetIds.includes(s.setId)) continue;
      if (langFilter !== 'ALL' && cardLanguage(s) !== langFilter) continue;
      const owned = ownedMap?.get(s.setId)?.uniqueOwnedCount ?? 0;
      const total = setTotalCards(s);
      if (owned > 0) started++;
      if (total > 0 && owned >= total) completed++;
    }

    const q = query.trim().toLowerCase();
    const list = sets.filter((s) => {
      if (prefs.hiddenSetIds.includes(s.setId)) return false;
      if (langFilter !== 'ALL' && cardLanguage(s) !== langFilter) return false;
      if (q) {
        return s.name.toLowerCase().includes(q) || displaySetCode(s).toLowerCase().includes(q);
      }
      if (statusFilter !== 'ALL') {
        const owned = ownedMap?.get(s.setId)?.uniqueOwnedCount ?? 0;
        const total = setTotalCards(s);
        if (statusFilter === 'STARTED' && owned === 0) return false;
        if (statusFilter === 'COMPLETED' && !(total > 0 && owned >= total)) return false;
      }
      return true;
    });

    const sorted = [...list];
    if (setSort === 'OLDEST') {
      sorted.sort((a, b) => (a.releaseDate || '').localeCompare(b.releaseDate || ''));
    } else {
      sorted.sort((a, b) => (b.releaseDate || '').localeCompare(a.releaseDate || ''));
    }
    return { filteredSets: sorted, startedCount: started, completedCount: completed };
  }, [sets, prefs.hiddenSetIds, query, langFilter, statusFilter, setSort, ownedMap, catalogCountMap]);

  const sortedSearchedCards = useMemo(() => {
    const base = (searchedCards ?? []).filter(hasPriceOrCmIdCard);
    if (cardSearchSort === 'DEFAULT') return base;
    const copy = [...base];
    if (cardSearchSort === 'PRICE_DESC') {
      copy.sort((a, b) => compareByPriceDesc(a, b, prefs.eurPlnRate, [], [], priceType));
    } else if (cardSearchSort === 'PRICE_ASC') {
      copy.sort((a, b) => compareByPriceAsc(a, b, prefs.eurPlnRate, [], [], priceType));
    } else if (cardSearchSort === 'RARITY_DESC') {
      copy.sort((a, b) => compareByRarityDesc(a, b, prefs.customRarityOrder));
    } else if (cardSearchSort === 'RARITY_ASC') {
      copy.sort((a, b) => compareByRarityAsc(a, b, prefs.customRarityOrder));
    }
    return copy;
  }, [searchedCards, cardSearchSort, prefs.eurPlnRate, prefs.customRarityOrder, prefs.hideUnmappedSealed, priceType]);

  const filteredSearchedSealed = useMemo(
    () => (searchedSealed ?? []).filter(hasPriceOrCmIdSealed),
    [searchedSealed, prefs.hideUnmappedSealed],
  );

  const visibleInsideCards = useMemo(() => {
    if (!setCards) return [];
    const list = setCards.filter((c) => {
      if (!hasPriceOrCmIdCard(c)) return false;
      const qty = ownedCardQtyMap.get(c.cardId) ?? 0;
      if (insideFilter === 'OWNED') return qty > 0;
      if (insideFilter === 'UNOWNED') return qty === 0;
      return true;
    });
    const sorted = [...list];
    if (insideSort === 'NUMBER') sorted.sort(compareByNumber);
    else if (insideSort === 'RARITY_DESC') sorted.sort((a, b) => compareByRarityDesc(a, b, prefs.customRarityOrder));
    else if (insideSort === 'RARITY_ASC') sorted.sort((a, b) => compareByRarityAsc(a, b, prefs.customRarityOrder));
    else if (insideSort === 'PRICE_DESC') sorted.sort((a, b) => compareByPriceDesc(a, b, prefs.eurPlnRate, [], [], priceType));
    else if (insideSort === 'PRICE_ASC') sorted.sort((a, b) => compareByPriceAsc(a, b, prefs.eurPlnRate, [], [], priceType));
    return sorted;
  }, [setCards, ownedCardQtyMap, insideFilter, insideSort, prefs.eurPlnRate, prefs.hideUnmappedSealed, priceType, prefs.customRarityOrder]);

  const visibleInsideSealed = useMemo(() => {
    if (!setSealed) return [];
    const list = setSealed.filter((s) => {
      if (!hasPriceOrCmIdSealed(s)) return false;
      const qty = ownedSealedQtyMap.get(s.sealedId) ?? 0;
      if (insideFilter === 'OWNED') return qty > 0;
      if (insideFilter === 'UNOWNED') return qty === 0;
      return true;
    });
    const sorted = [...list];
    sorted.sort((a, b) => {
      const pa = sealedEffectiveUnitPricePln(a, prefs.eurPlnRate, priceType);
      const pb = sealedEffectiveUnitPricePln(b, prefs.eurPlnRate, priceType);
      if (pa == null && pb == null) return a.name.localeCompare(b.name);
      if (pa == null) return 1;
      if (pb == null) return -1;
      if (insideSealedSort === 'PRICE_DESC') return pb - pa;
      if (insideSealedSort === 'PRICE_ASC') return pa - pb;
      return a.name.localeCompare(b.name);
    });
    return sorted;
  }, [setSealed, ownedSealedQtyMap, insideFilter, insideSealedSort, prefs.eurPlnRate, prefs.hideUnmappedSealed, priceType]);

  const hasActiveOuterFilter = statusFilter !== 'ALL' || (availableLanguages.size > 1 && langFilter !== 'ALL');
  const isCustomOuterSort = setSort !== 'NEWEST';
  const isCustomSearchSort = cardSearchSort !== 'DEFAULT';

  const insideTotalSealed = (setSealed ?? []).filter(hasPriceOrCmIdSealed).length;
  const insideTotalCards = (setCards ?? []).filter(hasPriceOrCmIdCard).length;
  const insideHasActiveFilter = insideFilter !== 'ALL';
  const insideIsCustomSort =
    insideTab === 'CARDS' ? insideSort !== defaultSetCardsSort : insideSealedSort !== defaultSetSealedSort;

  return (
    <div className="app-shell">
      <header className="screen-header">
        <div style={{ minWidth: 0, flex: 1 }}>
          <h1 className="screen-title">Sety</h1>
          <div className="screen-subtitle">
            {startedCount} rozpoczętych · {completedCount} kompletnych
          </div>
        </div>
        <button type="button" className="icon-btn mobile-only" onClick={onOpenSettings} aria-label="Ustawienia">
          <SettingsIcon size={20} />
        </button>
      </header>

      <div className="container">
        {/* Search bar (no ellipsis in placeholder!) */}
        <div className="search-box">
          <SearchIcon size={17} className="muted" />
          <input
            type="search"
            value={query}
            onInput={(e) => setQuery((e.target as HTMLInputElement).value)}
            placeholder="Szukaj setu, karty lub produktu"
          />
          {query && (
            <button type="button" onClick={() => setQuery('')} aria-label="Wyczyść">
              <CloseIcon size={16} />
            </button>
          )}
        </div>

        {/* Hide "Filtry / Sortuj" once user scrolls past sets during search */}
        <div className={`collapse-grid${!(hasSearchQuery && scrolledPastSets && filteredSets.length > 0 && sortedSearchedCards.length > 0) ? ' open' : ''}`}>
          <div className="collapse-inner">
            <div className="filter-group" style={{ paddingBottom: '2px' }}>
              <div className="filter-bar">
                <button
                  type="button"
                  className={`filter-toggle-btn${hasActiveOuterFilter || filtersOpen ? ' has-active' : ''}`}
                  onClick={() => {
                    setFiltersOpen((v) => !v);
                    setSortOpen(false);
                  }}
                >
                  <span style={{ overflow: 'hidden', textOverflow: 'ellipsis', whiteSpace: 'nowrap' }}>
                    {hasActiveOuterFilter
                      ? `Filtry · ${[
                          langFilter === 'ENGLISH' ? 'EN' : langFilter === 'JAPANESE' ? 'JP' : null,
                          statusFilter === 'STARTED' ? 'Rozpoczęte' : statusFilter === 'COMPLETED' ? 'Kompletne' : null,
                        ]
                          .filter(Boolean)
                          .join(', ')}`
                      : 'Filtry'}
                  </span>
                  {filtersOpen ? <ChevronUpIcon size={18} /> : <ChevronDownIcon size={18} />}
                </button>

                <button
                  ref={outerSortBtnRef}
                  type="button"
                  className={`pill-btn sort-btn${isCustomOuterSort ? ' has-active' : ''}`}
                  onClick={() => {
                    setSortOpen((v) => !v);
                    setFiltersOpen(false);
                  }}
                >
                  {isCustomOuterSort ? SET_SORT_LABELS[setSort].short : 'Sortuj'}
                </button>

                <SortMenuPopover
                  open={sortOpen}
                  anchorRef={outerSortBtnRef}
                  selected={setSort}
                  items={(['NEWEST', 'OLDEST'] as SetSortOrder[]).map((opt) => ({
                    value: opt,
                    label: SET_SORT_LABELS[opt].label,
                  }))}
                  onSelect={(opt) => {
                    setSetSort(opt);
                    setSortOpen(false);
                    window.scrollTo(0, 0);
                  }}
                  onClose={() => setSortOpen(false)}
                />
              </div>

              <div className={`collapse-grid${filtersOpen ? ' open' : ''}`}>
                <div className="collapse-inner">
                  <div className="dropdown-panel" style={{ display: 'flex', flexDirection: 'column', gap: '12px' }}>
                    {availableLanguages.size > 1 && (
                      <div>
                        <div className="filter-section-label">Język</div>
                        <div className="chip-wrap">
                          {(['ALL', 'ENGLISH', 'JAPANESE'] as SetLangFilter[]).map((l) => (
                            <button
                              key={l}
                              type="button"
                              className={`option-chip${langFilter === l ? ' active' : ''}`}
                              onClick={() => setLangFilter(l)}
                            >
                              {l === 'ALL' ? 'Wszystkie' : l === 'ENGLISH' ? 'EN' : 'JP'}
                            </button>
                          ))}
                        </div>
                      </div>
                    )}
                    <div>
                      <div className="filter-section-label">Status setu</div>
                      <div className="chip-wrap">
                        {(['ALL', 'STARTED', 'COMPLETED'] as SetStatusFilter[]).map((st) => (
                          <button
                            key={st}
                            type="button"
                            className={`option-chip${statusFilter === st ? ' active' : ''}`}
                            onClick={() => setStatusFilter(st)}
                          >
                            {st === 'ALL' ? 'Wszystkie' : st === 'STARTED' ? 'Rozpoczęte' : 'Kompletne'}
                          </button>
                        ))}
                      </div>
                    </div>
                  </div>
                </div>
              </div>
            </div>
          </div>
        </div>

        {/* Empty / Search / Grid */}
        {!hasSearchQuery ? (
          filteredSets.length === 0 ? (
            <div className="vault-card" style={{ textAlign: 'center', padding: '28px 18px', marginTop: '8px' }}>
              <div style={{ fontSize: '15px', fontWeight: 600, marginBottom: '6px' }}>Brak setów do wyświetlenia</div>
              <div style={{ fontSize: '13px', color: 'var(--text-secondary)' }}>
                Zaimportuj moduły kart w Ustawieniach lub zmień filtry.
              </div>
            </div>
          ) : (
            <div className="grid-2">
              {filteredSets.map((s) => (
                <SetGridTile
                  key={s.setId}
                  set={s}
                  owned={ownedMap?.get(s.setId)?.uniqueOwnedCount ?? 0}
                  total={setTotalCards(s)}
                  onClick={() => openSet(s)}
                />
              ))}
            </div>
          )
        ) : filteredSets.length === 0 && sortedSearchedCards.length === 0 && filteredSearchedSealed.length === 0 ? (
          <div className="vault-card" style={{ textAlign: 'center', padding: '28px 18px' }}>
            <div style={{ fontSize: '15px', fontWeight: 600, marginBottom: '6px' }}>Brak wyników wyszukiwania</div>
            <div style={{ fontSize: '13px', color: 'var(--text-secondary)' }}>
              Wpisz nazwę lub kod setu, nazwę/numer karty albo nazwę produktu.
            </div>
          </div>
        ) : (
          <div style={{ display: 'flex', flexDirection: 'column', gap: '12px' }}>
            {filteredSets.length > 0 && (
              <div>
                <div className="filter-section-label">Sety ({filteredSets.length})</div>
                <div className="grid-2">
                  {filteredSets.map((s) => (
                    <SetGridTile
                      key={s.setId}
                      set={s}
                      owned={ownedMap?.get(s.setId)?.uniqueOwnedCount ?? 0}
                      total={s.totalCount || s.officialCount}
                      onClick={() => openSet(s)}
                    />
                  ))}
                </div>
              </div>
            )}

            {sortedSearchedCards.length > 0 && (
              <div ref={cardsSectionRef}>
                <div
                  style={{
                    display: 'flex',
                    alignItems: 'center',
                    justifyContent: 'space-between',
                    marginBottom: '8px',
                    position: 'relative',
                  }}
                >
                  <span style={{ fontSize: '13px', fontWeight: 600, color: 'var(--text-secondary)' }}>
                    Karty ({sortedSearchedCards.length})
                  </span>
                  <button
                    ref={searchSortBtnRef}
                    type="button"
                    className={`pill-btn sort-btn${isCustomSearchSort ? ' has-active' : ''}`}
                    style={{ height: '32px', fontSize: '12px', padding: '0 10px' }}
                    onClick={() => setSearchSortOpen((v) => !v)}
                  >
                    {SEARCH_CARD_SORT_LABELS[cardSearchSort].short}
                  </button>
                  <SortMenuPopover
                    open={searchSortOpen}
                    anchorRef={searchSortBtnRef}
                    selected={cardSearchSort}
                    items={(Object.keys(SEARCH_CARD_SORT_LABELS) as CardSearchSort[]).map((opt) => ({
                      value: opt,
                      label: SEARCH_CARD_SORT_LABELS[opt].label,
                    }))}
                    onSelect={(opt) => {
                      setCardSearchSort(opt);
                      setSearchSortOpen(false);
                    }}
                    onClose={() => setSearchSortOpen(false)}
                  />
                </div>

                <div className="grid-3">
                  {sortedSearchedCards.map((c) => {
                    const p = effectiveUnitPricePln(c, 'NORMAL', prefs.eurPlnRate, priceType);
                    const qty = ownedCardQtyMap.get(c.cardId) ?? 0;
                    const badge = languageBadgeLabel(c);
                    return (
                      <button
                        key={c.cardId}
                        type="button"
                        className="item-tile"
                        onClick={() => onSelectTarget({ kind: 'card', card: c })}
                      >
                        <div className="item-thumb">
                          <MediaImage path={c.imageUrl} alt={c.name} />
                          {badge && <span className="badge-lang">{badge}</span>}
                          {qty > 0 && <span className="badge-qty">×{qty}</span>}
                        </div>
                        <div className="item-name">{c.name}</div>
                        <div className="item-sub">{c.setName}</div>
                        <div className="item-price tabular" style={{ color: p != null ? 'var(--green)' : 'var(--text-muted)' }}>
                          {p != null ? formatPln(p) : '—'}
                        </div>
                      </button>
                    );
                  })}
                </div>
              </div>
            )}

            {filteredSearchedSealed.length > 0 && (
              <div>
                <div className="filter-section-label">Produkty ({filteredSearchedSealed.length})</div>
                <div className="grid-2">
                  {filteredSearchedSealed.map((s) => {
                    const p = sealedEffectiveUnitPricePln(s, prefs.eurPlnRate, priceType);
                    const qty = ownedSealedQtyMap.get(s.sealedId) ?? 0;
                    const badge = languageBadgeLabel(s);
                    return (
                      <button
                        key={s.sealedId}
                        type="button"
                        className="item-tile"
                        onClick={() => onSelectTarget({ kind: 'sealed', sealed: s })}
                      >
                        <div className="item-thumb item-thumb--sealed">
                          <MediaImage path={s.imageUrl} alt={s.name} />
                          {badge && <span className="badge-lang">{badge}</span>}
                          {qty > 0 && <span className="badge-qty">×{qty}</span>}
                        </div>
                        <div className="item-name">{s.name}</div>
                        <div className="item-sub">{s.setName}</div>
                        <div className="item-price tabular" style={{ color: p != null ? 'var(--green)' : 'var(--text-muted)' }}>
                          {p != null ? formatPln(p) : '—'}
                        </div>
                      </button>
                    );
                  })}
                </div>
              </div>
            )}
          </div>
        )}
      </div>

      {/* Full-screen Set Detail Overlay (slides right over live Sets list, supports edge swipe-back) */}
      {selectedSet && (
        <>
          <div
            className={`overlay-scrim${setExiting ? ' exiting' : ''}${swipeBack.dragging ? ' overlay-dragging' : ''}`}
            style={swipeBack.dragging ? { opacity: 0.35 * (1 - swipeBack.progress) } : undefined}
          />
          <div
            ref={setOverlayRef}
            className={`app-shell--fullscreen entering${setExiting ? ' exiting' : ''}${swipeBack.dragging ? ' overlay-dragging' : ''}`}
            style={
              swipeBack.dragging
                ? { transform: `translateX(${swipeBack.dragOffsetPx}px)`, borderRadius: '24px 0 0 24px' }
                : undefined
            }
          >
            <div className="fullscreen-header-wrap">
              <header className="screen-header screen-header--overlay">
                <div style={{ display: 'flex', alignItems: 'center', gap: '10px', minWidth: 0, flex: 1 }}>
                  <button type="button" className="icon-btn round" onClick={closeSet} aria-label="Wróć">
                    <ArrowBackIcon size={20} />
                  </button>
                  <MediaImage
                    path={setIconUrl(selectedSet) ?? selectedSet.logoUrl}
                    alt=""
                    fallbackSrc="/PokeVault/fallback-logo.png"
                    className="set-header-icon"
                    eager
                  />
                  <div style={{ minWidth: 0 }}>
                    <h1 className="screen-title" style={{ fontSize: '18px', whiteSpace: 'nowrap', overflow: 'hidden', textOverflow: 'ellipsis' }}>
                      {selectedSet.name}
                    </h1>
                    <div className="screen-subtitle tabular">
                      {displaySetCode(selectedSet) || selectedSet.language.toUpperCase()} ·{' '}
                      {insideTab === 'SEALED'
                        ? `Produkty (${insideTotalSealed})`
                        : `${ownedMap?.get(selectedSet.setId)?.uniqueOwnedCount ?? 0} / ${setTotalCards(selectedSet)} kart`}
                    </div>
                  </div>
                </div>
                <button type="button" className="icon-btn" onClick={onOpenSettings} aria-label="Ustawienia">
                  <SettingsIcon size={20} />
                </button>
              </header>
            </div>

            <div ref={setScrollRef} className="fullscreen-scroll" style={{ paddingBottom: 'calc(96px + var(--safe-bottom))' }}>
              <div style={{ display: 'flex', flexDirection: 'column', gap: '10px', paddingTop: '4px' }}>
                {insideTotalSealed > 0 && (
                  <div style={{ display: 'flex', gap: '8px' }}>
                    <button
                      type="button"
                      className={`option-chip${insideTab === 'CARDS' ? ' active' : ''}`}
                      style={{ flex: 1 }}
                      onClick={() => {
                        setInsideTab('CARDS');
                        setInsideFiltersOpen(false);
                        setInsideSortOpen(false);
                      }}
                    >
                      Karty ({insideTotalCards})
                    </button>
                    <button
                      type="button"
                      className={`option-chip${insideTab === 'SEALED' ? ' active' : ''}`}
                      style={{ flex: 1 }}
                      onClick={() => {
                        setInsideTab('SEALED');
                        setInsideFiltersOpen(false);
                        setInsideSortOpen(false);
                      }}
                    >
                      Produkty ({insideTotalSealed})
                    </button>
                  </div>
                )}

                {/* Single full-width expandable "Filtry" button up to "Sortuj" */}
                <div className="filter-group">
                <div className="filter-bar">
                  <button
                    type="button"
                    className={`filter-toggle-btn${insideHasActiveFilter || insideFiltersOpen ? ' has-active' : ''}`}
                    style={{ height: '36px' }}
                    onClick={() => {
                      setInsideFiltersOpen((v) => !v);
                      setInsideSortOpen(false);
                    }}
                  >
                    <span>
                      {insideHasActiveFilter ? `Filtry · ${OWNED_LABELS[insideFilter]}` : 'Filtry'}
                    </span>
                    {insideFiltersOpen ? <ChevronUpIcon size={18} /> : <ChevronDownIcon size={18} />}
                  </button>

                  <button
                    ref={insideSortBtnRef}
                    type="button"
                    className={`pill-btn sort-btn${insideIsCustomSort ? ' has-active' : ''}`}
                    style={{ height: '36px' }}
                    onClick={() => {
                      setInsideSortOpen((v) => !v);
                      setInsideFiltersOpen(false);
                    }}
                  >
                    {!insideIsCustomSort
                      ? 'Sortuj'
                      : insideTab === 'CARDS'
                        ? INSIDE_SORT_LABELS[insideSort].short
                        : INSIDE_SEALED_SORT_LABELS[insideSealedSort].short}
                  </button>

                  {insideTab === 'CARDS' ? (
                    <SortMenuPopover
                      open={insideSortOpen}
                      anchorRef={insideSortBtnRef}
                      selected={insideSort}
                      items={(Object.keys(INSIDE_SORT_LABELS) as InsideSort[]).map((opt) => ({
                        value: opt,
                        label: INSIDE_SORT_LABELS[opt].label,
                      }))}
                      onSelect={(opt) => {
                        setManualInsideSort(opt);
                        setInsideSortOpen(false);
                      }}
                      onClose={() => setInsideSortOpen(false)}
                    />
                  ) : (
                    <SortMenuPopover
                      open={insideSortOpen}
                      anchorRef={insideSortBtnRef}
                      selected={insideSealedSort}
                      items={(Object.keys(INSIDE_SEALED_SORT_LABELS) as InsideSealedSort[]).map((opt) => ({
                        value: opt,
                        label: INSIDE_SEALED_SORT_LABELS[opt].label,
                      }))}
                      onSelect={(opt) => {
                        setManualInsideSealedSort(opt);
                        setInsideSortOpen(false);
                      }}
                      onClose={() => setInsideSortOpen(false)}
                    />
                  )}
                </div>

                {/* Expandable ownership filter panel */}
                <div className={`collapse-grid${insideFiltersOpen ? ' open' : ''}`}>
                  <div className="collapse-inner">
                    <div className="dropdown-panel" style={{ display: 'flex', gap: '8px' }}>
                      {(['ALL', 'UNOWNED', 'OWNED'] as InsideOwnedFilter[]).map((f) => (
                        <button
                          key={f}
                          type="button"
                          className={`option-chip${insideFilter === f ? ' active' : ''}`}
                          style={{ flex: 1 }}
                          onClick={() => {
                            setInsideFilter(f);
                          }}
                        >
                          {OWNED_LABELS[f]}
                        </button>
                      ))}
                    </div>
                  </div>
                </div>
                </div>

                {insideTab === 'CARDS' ? (
                  visibleInsideCards.length === 0 ? (
                    <div className="vault-card" style={{ textAlign: 'center', padding: '24px 16px', fontSize: '13px', color: 'var(--text-secondary)' }}>
                      {insideFilter === 'UNOWNED'
                        ? 'Wszystkie karty z tego setu zostały zebrane!'
                        : 'Brak kart pasujących do filtra.'}
                    </div>
                  ) : (
                    <div className="grid-3">
                      {visibleInsideCards.map((c, idx) => {
                        const qty = ownedCardQtyMap.get(c.cardId) ?? 0;
                        const p = effectiveUnitPricePln(c, 'NORMAL', prefs.eurPlnRate, priceType);
                        return (
                          <button
                            key={c.cardId}
                            type="button"
                            className="item-tile"
                            onClick={() => onSelectTarget({ kind: 'card', card: c })}
                          >
                            <div className="item-thumb">
                              <MediaImage path={c.imageUrl} alt={c.name} eager={idx < 18} />
                              {qty > 0 && <span className="badge-qty">×{qty}</span>}
                            </div>
                            <div className="item-name">{c.name}</div>
                            <div className="item-sub">{c.displayNumber || c.localId}</div>
                            <div className="item-price tabular" style={{ color: p != null ? 'var(--green)' : 'var(--text-muted)' }}>
                              {p != null ? formatPln(p) : '—'}
                            </div>
                          </button>
                        );
                      })}
                    </div>
                  )
                ) : visibleInsideSealed.length === 0 ? (
                  <div className="vault-card" style={{ textAlign: 'center', padding: '24px 16px', fontSize: '13px', color: 'var(--text-secondary)' }}>
                    Brak produktów pasujących do filtra.
                  </div>
                ) : (
                  <div className="grid-2">
                    {visibleInsideSealed.map((s) => {
                      const qty = ownedSealedQtyMap.get(s.sealedId) ?? 0;
                      const p = sealedEffectiveUnitPricePln(s, prefs.eurPlnRate, priceType);
                      return (
                        <button
                          key={s.sealedId}
                          type="button"
                          className="item-tile"
                          onClick={() => onSelectTarget({ kind: 'sealed', sealed: s })}
                        >
                          <div className="item-thumb item-thumb--sealed">
                            <MediaImage path={s.imageUrl} alt={s.name} />
                            {qty > 0 && <span className="badge-qty">×{qty}</span>}
                          </div>
                          <div className="item-name">{s.name}</div>
                          <div className="item-price tabular" style={{ color: p != null ? 'var(--green)' : 'var(--text-muted)' }}>
                            {p != null ? formatPln(p) : '—'}
                          </div>
                        </button>
                      );
                    })}
                  </div>
                )}
              </div>
            </div>
          </div>
        </>
      )}
    </div>
  );
}
