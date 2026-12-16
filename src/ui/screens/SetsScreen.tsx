import { useEffect, useMemo, useRef, useState } from 'preact/hooks';
import {
  cardLanguage,
  compareByNumber,
  compareByPriceAsc,
  compareByPriceDesc,
  compareByRarityDesc,
  displaySetCode,
  effectiveUnitPricePln,
  formatPln,
  languageBadgeLabel,
  parseCardmarketPriceType,
  sealedEffectiveUnitPricePln,
  setIconUrl,
  useCardSearch,
  useCardsInSet,
  useGroupedCollection,
  useGroupedSealedCollection,
  useSealedInSet,
  useSealedSearch,
  useSetAccentColor,
  useSetOwnedCountMap,
  useSets,
  useVaultPrefs,
  type CardCatalogEntity,
  type CardLanguage,
  type SealedProductEntity,
  type SetEntity,
} from '../../core';
import type { DetailTarget } from '../components/CardDetailSheet';
import { ArrowBackIcon, CloseIcon, FilterIcon, SearchIcon, SettingsIcon } from '../components/Icons';
import { MediaImage } from '../components/MediaImage';

interface SetsScreenProps {
  onOpenSettings: () => void;
  onSelectTarget: (target: DetailTarget) => void;
}

type SetLangFilter = 'ALL' | CardLanguage;
type SetStatusFilter = 'ALL' | 'STARTED' | 'COMPLETED';
type SetSortOrder = 'NEWEST' | 'OLDEST';
type InsideTab = 'CARDS' | 'SEALED';
type InsideOwnedFilter = 'ALL' | 'UNOWNED' | 'OWNED';
type InsideSort = 'NUMBER' | 'PRICE_DESC' | 'PRICE_ASC' | 'RARITY';

const INSIDE_SORT_LABELS: Record<InsideSort, string> = {
  NUMBER: 'Numer karty',
  PRICE_DESC: 'Cena malejąco',
  PRICE_ASC: 'Cena rosnąco',
  RARITY: 'Rzadkość',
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
  const accent = useSetAccentColor(set);
  const pct = total > 0 ? Math.min(100, Math.round((owned / total) * 100)) : 0;

  return (
    <button type="button" className="set-tile" onClick={onClick}>
      <div className="set-logo-wrap">
        {accent && <div className="set-logo-glow" style={{ background: accent }} />}
        <MediaImage
          path={setIconUrl(set) ?? set.logoUrl}
          alt={set.name}
          fallbackSrc="/PokeVault/fallback-logo.png"
          className="set-logo-img"
        />
      </div>
      <div className="set-name">{set.name}</div>
      <div className="set-meta-row">
        <span>{displaySetCode(set) || set.language.toUpperCase()}</span>
        <span className="tabular">
          {owned} / {total}
        </span>
      </div>
      <div className="progress-track">
        <div className="progress-fill" style={{ width: `${pct}%` }} />
      </div>
    </button>
  );
}

export function SetsScreen({ onOpenSettings, onSelectTarget }: SetsScreenProps) {
  const sets = useSets();
  const ownedMap = useSetOwnedCountMap();
  const prefs = useVaultPrefs();
  const priceType = parseCardmarketPriceType(prefs.priceMetricMode);

  const groupedCards = useGroupedCollection();
  const groupedSealed = useGroupedSealedCollection();

  const [selectedSet, setSelectedSet] = useState<SetEntity | null>(null);
  const savedScrollY = useRef(0);

  // Outer sets list controls
  const [query, setQuery] = useState('');
  const [filtersOpen, setFiltersOpen] = useState(false);
  const [sortOpen, setSortOpen] = useState(false);
  const [langFilter, setLangFilter] = useState<SetLangFilter>('ALL');
  const [statusFilter, setStatusFilter] = useState<SetStatusFilter>('ALL');
  const [setSort, setSetSort] = useState<SetSortOrder>('NEWEST');

  // Inside-set controls
  const [insideTab, setInsideTab] = useState<InsideTab>('CARDS');
  const [insideFilter, setInsideFilter] = useState<InsideOwnedFilter>('ALL');
  const [insideSort, setInsideSort] = useState<InsideSort>('NUMBER');
  const [insideSortOpen, setInsideSortOpen] = useState(false);

  const setCards = useCardsInSet(selectedSet?.setId ?? null);
  const setSealed = useSealedInSet(selectedSet?.setId ?? null);

  const searchLang: CardLanguage | null = langFilter === 'ALL' ? null : langFilter;
  const searchedCards = useCardSearch(selectedSet ? '' : query, null, searchLang);
  const searchedSealed = useSealedSearch(selectedSet ? '' : query, null, searchLang);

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
    savedScrollY.current = window.scrollY;
    setSelectedSet(s);
    setInsideTab('CARDS');
    setInsideFilter('ALL');
    setInsideSort('NUMBER');
    setInsideSortOpen(false);
    window.scrollTo(0, 0);
  };

  const closeSet = () => {
    setSelectedSet(null);
  };

  useEffect(() => {
    if (!selectedSet) {
      requestAnimationFrame(() => window.scrollTo(0, savedScrollY.current));
    }
  }, [selectedSet]);

  const filteredSets = useMemo(() => {
    if (!sets) return [];
    const q = query.trim().toLowerCase();
    const list = sets.filter((s) => {
      if (langFilter !== 'ALL' && cardLanguage(s) !== langFilter) return false;
      if (q) {
        const hit = s.name.toLowerCase().includes(q) || displaySetCode(s).toLowerCase().includes(q);
        if (!hit) return false;
      } else if (statusFilter !== 'ALL') {
        const owned = ownedMap?.get(s.setId)?.uniqueOwnedCount ?? 0;
        const total = s.totalCount || s.officialCount;
        if (statusFilter === 'STARTED' && !(owned > 0 && owned < total)) return false;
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
    return sorted;
  }, [sets, query, langFilter, statusFilter, setSort, ownedMap]);

  const filteredInsideCards = useMemo(() => {
    if (!setCards) return [];
    const list = setCards.filter((c) => {
      const qty = ownedCardQtyMap.get(c.cardId) ?? 0;
      if (insideFilter === 'OWNED') return qty > 0;
      if (insideFilter === 'UNOWNED') return qty === 0;
      return true;
    });

    const sorted = [...list];
    if (insideSort === 'NUMBER') {
      sorted.sort(compareByNumber);
    } else if (insideSort === 'RARITY') {
      sorted.sort((a, b) => compareByRarityDesc(a, b, prefs.customRarityOrder));
    } else if (insideSort === 'PRICE_DESC') {
      sorted.sort((a, b) => compareByPriceDesc(a, b, prefs.eurPlnRate, [], [], priceType));
    } else if (insideSort === 'PRICE_ASC') {
      sorted.sort((a, b) => compareByPriceAsc(a, b, prefs.eurPlnRate, [], [], priceType));
    }
    return sorted;
  }, [setCards, ownedCardQtyMap, insideFilter, insideSort, prefs.eurPlnRate, priceType, prefs.customRarityOrder]);

  const filteredInsideSealed = useMemo(() => {
    if (!setSealed) return [];
    const list = setSealed.filter((s) => {
      const qty = ownedSealedQtyMap.get(s.sealedId) ?? 0;
      if (insideFilter === 'OWNED') return qty > 0;
      if (insideFilter === 'UNOWNED') return qty === 0;
      return true;
    });

    const sorted = [...list];
    if (insideSort === 'PRICE_DESC' || insideSort === 'PRICE_ASC') {
      sorted.sort((a, b) => {
        const pa = sealedEffectiveUnitPricePln(a, prefs.eurPlnRate, priceType);
        const pb = sealedEffectiveUnitPricePln(b, prefs.eurPlnRate, priceType);
        if (pa == null && pb == null) return a.name.localeCompare(b.name);
        if (pa == null) return 1;
        if (pb == null) return -1;
        return insideSort === 'PRICE_DESC' ? pb - pa : pa - pb;
      });
    }
    return sorted;
  }, [setSealed, ownedSealedQtyMap, insideFilter, insideSort, prefs.eurPlnRate, priceType]);

  // ───────── Inside Set View ─────────
  if (selectedSet) {
    const hasSealed = (setSealed?.length ?? 0) > 0;
    const owned = ownedMap?.get(selectedSet.setId)?.uniqueOwnedCount ?? 0;
    const total = selectedSet.totalCount || selectedSet.officialCount;

    return (
      <div className="app-shell">
        <header className="screen-header">
          <div style={{ display: 'flex', alignItems: 'center', gap: '10px', minWidth: 0, flex: 1 }}>
            <button type="button" className="icon-btn" onClick={closeSet} aria-label="Wróć">
              <ArrowBackIcon size={20} />
            </button>
            <div style={{ minWidth: 0 }}>
              <h1 className="screen-title" style={{ fontSize: '18px', whiteSpace: 'nowrap', overflow: 'hidden', textOverflow: 'ellipsis' }}>
                {selectedSet.name}
              </h1>
              <div className="tabular" style={{ fontSize: '12px', color: 'var(--text-muted)' }}>
                {owned} / {total} kart
              </div>
            </div>
          </div>
          <button type="button" className="icon-btn" onClick={onOpenSettings} aria-label="Ustawienia">
            <SettingsIcon size={20} />
          </button>
        </header>

        <div className="container">
          {hasSealed && (
            <div style={{ display: 'flex', gap: '8px', marginBottom: '10px' }}>
              <button
                type="button"
                className={`pill-btn${insideTab === 'CARDS' ? ' active' : ''}`}
                style={{ flex: 1 }}
                onClick={() => setInsideTab('CARDS')}
              >
                Karty ({setCards?.length ?? 0})
              </button>
              <button
                type="button"
                className={`pill-btn${insideTab === 'SEALED' ? ' active' : ''}`}
                style={{ flex: 1 }}
                onClick={() => {
                  setInsideTab('SEALED');
                  if (insideSort === 'RARITY') setInsideSort('NUMBER');
                }}
              >
                Sealed ({setSealed?.length ?? 0})
              </button>
            </div>
          )}

          {/* Single-row filter + sort bar without fade masks */}
          <div className="chip-row" style={{ marginBottom: '10px' }}>
            {(['ALL', 'UNOWNED', 'OWNED'] as InsideOwnedFilter[]).map((f) => (
              <button
                key={f}
                type="button"
                className={`pill-btn${insideFilter === f ? ' active' : ''}`}
                style={{ height: 32, padding: '0 10px', fontSize: 12 }}
                onClick={() => setInsideFilter(f)}
              >
                {f === 'ALL' ? 'Wszystkie' : f === 'UNOWNED' ? 'Niezebrane' : 'Zebrane'}
              </button>
            ))}

            <button
              type="button"
              className="pill-btn"
              style={{ height: 32, padding: '0 10px', fontSize: 12, color: '#ffffff', marginLeft: 'auto' }}
              onClick={() => setInsideSortOpen((v) => !v)}
            >
              {insideSort === 'NUMBER' ? 'Sortuj' : INSIDE_SORT_LABELS[insideSort]}
            </button>
          </div>

          {insideSortOpen && (
            <div className="dropdown-panel">
              <div className="filter-section-label">Sortowanie</div>
              <div className="chip-wrap">
                {(['NUMBER', 'PRICE_DESC', 'PRICE_ASC', ...(insideTab === 'CARDS' ? ['RARITY'] : [])] as InsideSort[]).map(
                  (s) => (
                    <button
                      key={s}
                      type="button"
                      className={`pill-btn${insideSort === s ? ' active' : ''}`}
                      onClick={() => {
                        setInsideSort(s);
                        setInsideSortOpen(false);
                      }}
                    >
                      {INSIDE_SORT_LABELS[s]}
                    </button>
                  ),
                )}
              </div>
            </div>
          )}

          {insideTab === 'CARDS' ? (
            <div className="grid-2">
              {filteredInsideCards.map((c) => {
                const qty = ownedCardQtyMap.get(c.cardId) ?? 0;
                const price = effectiveUnitPricePln(c, 'NORMAL', prefs.eurPlnRate, priceType);
                return (
                  <button
                    key={c.cardId}
                    type="button"
                    className="item-tile"
                    onClick={() => onSelectTarget({ kind: 'card', card: c })}
                  >
                    <div className="item-thumb">
                      <MediaImage path={c.imageUrl} alt={c.name} />
                      {qty > 0 && <span className="badge-qty tabular">{qty}x</span>}
                    </div>
                    <div className="item-name">{c.name}</div>
                    <div className="item-sub tabular">{c.displayNumber}</div>
                    {price != null && <div className="item-price tabular">{formatPln(price)}</div>}
                  </button>
                );
              })}
            </div>
          ) : (
            <div className="grid-2">
              {filteredInsideSealed.map((s) => {
                const qty = ownedSealedQtyMap.get(s.sealedId) ?? 0;
                const price = sealedEffectiveUnitPricePln(s, prefs.eurPlnRate, priceType);
                return (
                  <button
                    key={s.sealedId}
                    type="button"
                    className="item-tile"
                    onClick={() => onSelectTarget({ kind: 'sealed', sealed: s })}
                  >
                    <div className="item-thumb item-thumb--sealed">
                      <MediaImage path={s.imageUrl} alt={s.name} />
                      {qty > 0 && <span className="badge-qty tabular">{qty}x</span>}
                    </div>
                    <div className="item-name">{s.name}</div>
                    {price != null && <div className="item-price tabular">{formatPln(price)}</div>}
                  </button>
                );
              })}
            </div>
          )}
        </div>
      </div>
    );
  }

  // ───────── Sets & Global Search View ─────────
  const isSearching = query.trim().length > 0;

  return (
    <div className="app-shell">
      <header className="screen-header">
        <h1 className="screen-title">Sety</h1>
        <button type="button" className="icon-btn" onClick={onOpenSettings} aria-label="Ustawienia">
          <SettingsIcon size={20} />
        </button>
      </header>

      <div className="container">
        <div className="search-box">
          <SearchIcon size={17} />
          <input
            type="search"
            value={query}
            onInput={(e) => setQuery((e.target as HTMLInputElement).value)}
            placeholder="Szukaj setu, karty, numeru lub Sealed..."
          />
          {query && (
            <button type="button" onClick={() => setQuery('')} aria-label="Wyczyść">
              <CloseIcon size={16} />
            </button>
          )}
        </div>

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
            <span>{setSort === 'NEWEST' ? 'Sortuj' : 'Najstarsze'}</span>
          </button>
        </div>

        {filtersOpen && (
          <div className="dropdown-panel">
            <div style={{ marginBottom: '12px' }}>
              <div className="filter-section-label">Język</div>
              <div className="chip-wrap">
                {(['ALL', 'ENGLISH', 'JAPANESE'] as SetLangFilter[]).map((l) => (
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

            {!isSearching && (
              <div>
                <div className="filter-section-label">Status setu</div>
                <div className="chip-wrap">
                  {(['ALL', 'STARTED', 'COMPLETED'] as SetStatusFilter[]).map((st) => (
                    <button
                      key={st}
                      type="button"
                      className={`pill-btn${statusFilter === st ? ' active' : ''}`}
                      onClick={() => setStatusFilter(st)}
                    >
                      {st === 'ALL' ? 'Wszystkie' : st === 'STARTED' ? 'Rozpoczęte' : 'Kompletne'}
                    </button>
                  ))}
                </div>
              </div>
            )}
          </div>
        )}

        {sortOpen && (
          <div className="dropdown-panel">
            <div className="filter-section-label">Kolejność setów</div>
            <div className="chip-wrap">
              {(['NEWEST', 'OLDEST'] as SetSortOrder[]).map((o) => (
                <button
                  key={o}
                  type="button"
                  className={`pill-btn${setSort === o ? ' active' : ''}`}
                  onClick={() => {
                    setSetSort(o);
                    setSortOpen(false);
                    window.scrollTo(0, 0);
                  }}
                >
                  {o === 'NEWEST' ? 'Najnowsze' : 'Najstarsze'}
                </button>
              ))}
            </div>
          </div>
        )}

        {!isSearching ? (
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
        ) : (
          <div style={{ display: 'flex', flexDirection: 'column', gap: '18px' }}>
            {filteredSets.length > 0 && (
              <section>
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
              </section>
            )}

            {searchedCards && searchedCards.length > 0 && (
              <section>
                <div className="filter-section-label">Karty ({searchedCards.length})</div>
                <div className="grid-2">
                  {searchedCards.map((c: CardCatalogEntity) => {
                    const qty = ownedCardQtyMap.get(c.cardId) ?? 0;
                    const price = effectiveUnitPricePln(c, 'NORMAL', prefs.eurPlnRate, priceType);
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
                          {qty > 0 && <span className="badge-qty tabular">{qty}x</span>}
                        </div>
                        <div className="item-name">{c.name}</div>
                        <div className="item-sub">{c.setName}</div>
                        {price != null && <div className="item-price tabular">{formatPln(price)}</div>}
                      </button>
                    );
                  })}
                </div>
              </section>
            )}

            {searchedSealed && searchedSealed.length > 0 && (
              <section>
                <div className="filter-section-label">Sealed ({searchedSealed.length})</div>
                <div className="grid-2">
                  {searchedSealed.map((s: SealedProductEntity) => {
                    const qty = ownedSealedQtyMap.get(s.sealedId) ?? 0;
                    const price = sealedEffectiveUnitPricePln(s, prefs.eurPlnRate, priceType);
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
                          {qty > 0 && <span className="badge-qty tabular">{qty}x</span>}
                        </div>
                        <div className="item-name">{s.name}</div>
                        <div className="item-sub">{s.setName}</div>
                        {price != null && <div className="item-price tabular">{formatPln(price)}</div>}
                      </button>
                    );
                  })}
                </div>
              </section>
            )}
          </div>
        )}
      </div>
    </div>
  );
}
