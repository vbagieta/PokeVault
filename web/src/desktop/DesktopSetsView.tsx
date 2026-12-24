// Dedicated Desktop Sets View (multi-column sets grid + global search + inline set checklist)

import React, { useEffect, useMemo, useState } from 'react';
import {
  CARD_LANGUAGE_META,
  CardCatalogEntity,
  CardLanguage,
  cardLanguageBadgeLabel,
  cardNumberGroupKey,
  effectiveApiSetId,
  effectiveUnitPricePln,
  effectiveUnitPricePlnWithFallback,
  getSetLanguage,
  normalizedRarityBucket,
  parsePriceType,
  sealedEffectiveUnitPricePln,
  sealedLanguageBadgeLabel,
  SealedProductEntity,
  SetEntity,
  sortedPrintVariants,
} from '../domain/models';
import { repository, VaultStateSnapshot } from '../data/repository';
import {
  CARD_SEARCH_SORT_OPTIONS,
  CardSearchSort,
  COLLECTION_LANGUAGE_LABEL,
  CollectionLanguageFilter,
  parseSetCardsSort,
  parseSetSealedSort,
  SET_CARDS_FILTER_OPTIONS,
  SET_CARDS_SORT_OPTIONS,
  SET_LIST_FILTER_OPTIONS,
  SET_LIST_SORT_OPTIONS,
  SET_SEALED_SORT_OPTIONS,
  SetCardsFilter,
  SetCardsSort,
  SetDetailCategory,
  SetListFilter,
  SetListSort,
  SetSealedSort,
} from '../types/sortOptions';
import { compareByNumber, compareByPriceAsc, compareByPriceDesc, compareByRarityAsc, compareByRarityDesc } from '../utils/cardSort';
import { formatPln } from '../utils/formatters';
import { ArtworkPillBadge, LiquidDropdownButton, LiquidSegmentedControl } from '../components/Controls';
import { CardArtwork, SealedArtwork, SetIconBadge } from '../components/MediaImage';
import { ArrowBackIcon, ExpandMoreIcon, GridViewIcon, ListIcon } from '../components/VaultIcons';

interface SetProgress {
  set: SetEntity;
  ownedUnique: number;
  target: number;
  percent: number;
  completed: boolean;
}

export interface DesktopSetsViewProps {
  vault: VaultStateSnapshot;
  searchQuery: string;
  activeSetId: string | null;
  selectedCardId: string | null;
  selectedSealedId: string | null;
  onActiveSetChange: (set: SetEntity | null) => void;
  onSelectCard: (card: CardCatalogEntity, variants?: CardCatalogEntity[]) => void;
  onSelectSealed: (sealed: SealedProductEntity) => void;
  onNavigateToEras: () => void;
}

export const DesktopSetsView: React.FC<DesktopSetsViewProps> = ({
  vault,
  searchQuery,
  activeSetId,
  selectedCardId,
  selectedSealedId,
  onActiveSetChange,
  onSelectCard,
  onSelectSealed,
  onNavigateToEras,
}) => {
  const defaultSetCardsSort = parseSetCardsSort(vault.prefs.defaultSetCardsSort);
  const defaultSetSealedSort = parseSetSealedSort(vault.prefs.defaultSetSealedSort);
  const priceType = parsePriceType(vault.prefs.priceMetricMode);
  const eurPlnRate = vault.portfolioSummary.eurPlnRate;
  const hideUnmapped = vault.prefs.hideUnmappedSealed;

  const [langFilter, setLangFilter] = useState<CollectionLanguageFilter>('ALL');
  const [listFilter, setListFilter] = useState<SetListFilter>('ALL');
  const [listSort, setListSort] = useState<SetListSort>('NEWEST');
  const [searchSort, setSearchSort] = useState<CardSearchSort>('DEFAULT');

  const [cardSearchResults, setCardSearchResults] = useState<CardCatalogEntity[]>([]);
  const [sealedSearchResults, setSealedSearchResults] = useState<SealedProductEntity[]>([]);

  const [detailCategory, setDetailCategory] = useState<SetDetailCategory>('CARDS');
  const [detailViewMode, setDetailViewMode] = useState<'GRID' | 'TABLE'>('GRID');
  const [cardsFilter, setCardsFilter] = useState<SetCardsFilter>('ALL');
  const [cardsSort, setCardsSort] = useState<SetCardsSort>(defaultSetCardsSort);
  const [sealedFilter, setSealedFilter] = useState<SetCardsFilter>('ALL');
  const [sealedSort, setSealedSort] = useState<SetSealedSort>(defaultSetSealedSort);
  const [rawCards, setRawCards] = useState<CardCatalogEntity[]>([]);
  const [rawSealed, setRawSealed] = useState<SealedProductEntity[]>([]);

  useEffect(() => setCardsSort(defaultSetCardsSort), [defaultSetCardsSort]);
  useEffect(() => setSealedSort(defaultSetSealedSort), [defaultSetSealedSort]);

  const availableLanguages = useMemo<CardLanguage[]>(() => {
    const installed = new Set<CardLanguage>(vault.sets.map((s) => getSetLanguage(s)));
    const enabled = (['ENGLISH', 'JAPANESE', 'CHINESE'] as CardLanguage[]).filter(
      (l) => vault.prefs.enabledLanguages.includes(l) && installed.has(l)
    );
    return enabled.length > 0 ? enabled : installed.size > 0 ? [...installed] : ['ENGLISH'];
  }, [vault.sets, vault.prefs.enabledLanguages]);

  const catalogCounts = useMemo(() => new Map(vault.setCatalogCounts.map((c) => [c.setId, c.totalCount])), [vault.setCatalogCounts]);
  const ownedCounts = useMemo(() => new Map(vault.setOwnedCounts.map((c) => [c.setId, c])), [vault.setOwnedCounts]);
  const ownedByCardId = useMemo(() => new Map(vault.groupedCollection.map((g) => [g.card.cardId, g])), [vault.groupedCollection]);
  const ownedBySealedId = useMemo(() => new Map(vault.groupedSealedCollection.map((g) => [g.sealed.sealedId, g])), [vault.groupedSealedCollection]);

  const allProgress = useMemo<SetProgress[]>(() => {
    return vault.sets
      .filter((s) => {
        const sl = getSetLanguage(s);
        if (!availableLanguages.includes(sl)) return false;
        if (langFilter === 'EN' && sl !== 'ENGLISH') return false;
        if (langFilter === 'JA' && sl !== 'JAPANESE') return false;
        return true;
      })
      .map((set) => {
        const target = catalogCounts.get(set.setId) ?? set.officialCount ?? 0;
        const ownedUnique = ownedCounts.get(set.setId)?.uniqueOwnedCount ?? 0;
        const percent = target > 0 ? Math.min(100, Math.floor((ownedUnique / target) * 100)) : 0;
        return { set, ownedUnique, target, percent, completed: target > 0 && ownedUnique >= target };
      });
  }, [vault.sets, availableLanguages, langFilter, catalogCounts, ownedCounts]);

  const trimmedQuery = searchQuery.trim();
  const qLower = trimmedQuery.toLowerCase();

  const filteredSets = useMemo(() => {
    const list = allProgress.filter((item) => {
      if (listFilter === 'STARTED' && item.ownedUnique <= 0) return false;
      if (listFilter === 'COMPLETED' && !item.completed) return false;
      if (qLower) {
        const apiId = effectiveApiSetId(item.set).toLowerCase();
        if (!item.set.name.toLowerCase().includes(qLower) && !item.set.setId.toLowerCase().includes(qLower) && !apiId.includes(qLower)) {
          return false;
        }
      }
      return true;
    });
    return [...list].sort((a, b) => {
      const ra = a.set.releaseDate?.trim() || '';
      const rb = b.set.releaseDate?.trim() || '';
      if (Boolean(ra) !== Boolean(rb)) return ra ? -1 : 1;
      if (ra !== rb) return listSort === 'NEWEST' ? rb.localeCompare(ra) : ra.localeCompare(rb);
      return a.set.name.localeCompare(b.set.name);
    });
  }, [allProgress, listFilter, listSort, qLower]);

  // Global search
  useEffect(() => {
    if (!qLower || activeSetId) {
      setCardSearchResults([]);
      setSealedSearchResults([]);
      return;
    }
    let cancelled = false;
    const lp: CardLanguage | null = langFilter === 'EN' ? 'ENGLISH' : langFilter === 'JA' ? 'JAPANESE' : null;
    const timer = setTimeout(() => {
      void Promise.all([
        repository.searchLocalCatalog(trimmedQuery, lp),
        repository.searchLocalSealed(trimmedQuery, lp),
      ]).then(([cards, sealed]) => {
        if (cancelled) return;
        const allowedApi = new Set(availableLanguages.flatMap((l) => CARD_LANGUAGE_META[l].apiLanguages));
        setCardSearchResults(
          cards.filter((c) => allowedApi.has(c.language.toLowerCase()) && (!hideUnmapped || Boolean(c.cardmarketProductId && c.cardmarketProductId > 0)))
        );
        setSealedSearchResults(
          sealed.filter((s) => allowedApi.has(s.language.toLowerCase()) && (!hideUnmapped || Boolean(s.cardmarketProductId && s.cardmarketProductId > 0)))
        );
      });
    }, 180);
    return () => {
      cancelled = true;
      clearTimeout(timer);
    };
  }, [trimmedQuery, qLower, activeSetId, langFilter, availableLanguages, hideUnmapped]);

  const sortedSearchCards = useMemo(() => {
    if (searchSort === 'DEFAULT') return cardSearchResults;
    return [...cardSearchResults].sort((a, b) => {
      switch (searchSort) {
        case 'PRICE_DESC':
          return compareByPriceDesc(a, b, eurPlnRate, [], [], priceType);
        case 'PRICE_ASC':
          return compareByPriceAsc(a, b, eurPlnRate, [], [], priceType);
        case 'RARITY_DESC':
          return compareByRarityDesc(a, b, vault.prefs.customRarityOrder);
        case 'RARITY_ASC':
          return compareByRarityAsc(a, b, vault.prefs.customRarityOrder);
        default:
          return 0;
      }
    });
  }, [cardSearchResults, searchSort, eurPlnRate, priceType, vault.prefs.customRarityOrder]);

  // Load selected set
  useEffect(() => {
    if (!activeSetId) {
      setRawCards([]);
      setRawSealed([]);
      return;
    }
    let cancelled = false;
    setDetailCategory('CARDS');
    setCardsFilter('ALL');
    setSealedFilter('ALL');
    void Promise.all([repository.getCardsInSet(activeSetId), repository.getSealedInSet(activeSetId)]).then(
      ([cards, sealed]) => {
        if (cancelled) return;
        setRawCards(cards);
        setRawSealed(sealed);
      }
    );
    return () => {
      cancelled = true;
    };
  }, [activeSetId]);

  const activeProgress = activeSetId
    ? allProgress.find((p) => p.set.setId === activeSetId) ??
      (() => {
        const s = vault.sets.find((x) => x.setId === activeSetId);
        return s ? { set: s, ownedUnique: 0, target: 0, percent: 0, completed: false } : null;
      })()
    : null;

  const groupedSetCards = useMemo(() => {
    const base = rawCards.filter((c) => !hideUnmapped || Boolean(c.cardmarketProductId && c.cardmarketProductId > 0));
    const map = new Map<string, CardCatalogEntity[]>();
    for (const c of base) {
      const k = cardNumberGroupKey(c);
      const arr = map.get(k);
      if (arr) arr.push(c);
      else map.set(k, [c]);
    }
    return [...map.values()].map((list) => {
      const variants = sortedPrintVariants(list);
      const rep = variants[0];
      let ownedQty = 0;
      for (const v of variants) ownedQty += ownedByCardId.get(v.cardId)?.totalQuantity ?? 0;
      return { card: rep, variants, ownedQty, isOwned: ownedQty > 0 };
    });
  }, [rawCards, hideUnmapped, ownedByCardId]);

  const visibleSetSealed = useMemo(
    () => rawSealed.filter((s) => !hideUnmapped || Boolean(s.cardmarketProductId && s.cardmarketProductId > 0)),
    [rawSealed, hideUnmapped]
  );

  const filteredDetailCards = useMemo(() => {
    const list = groupedSetCards.filter((item) => {
      if (cardsFilter === 'MISSING' && item.isOwned) return false;
      if (cardsFilter === 'COLLECTED' && !item.isOwned) return false;
      if (qLower) {
        const c = item.card;
        if (
          !c.name.toLowerCase().includes(qLower) &&
          !c.localId.toLowerCase().includes(qLower) &&
          !c.displayNumber.toLowerCase().includes(qLower) &&
          !normalizedRarityBucket(c).toLowerCase().includes(qLower)
        ) {
          return false;
        }
      }
      return true;
    });
    return [...list].sort((a, b) => {
      switch (cardsSort) {
        case 'PRICE_DESC':
          return compareByPriceDesc(a.card, b.card, eurPlnRate, a.variants, b.variants, priceType);
        case 'PRICE_ASC':
          return compareByPriceAsc(a.card, b.card, eurPlnRate, a.variants, b.variants, priceType);
        case 'RARITY_DESC':
          return compareByRarityDesc(a.card, b.card, vault.prefs.customRarityOrder);
        case 'RARITY_ASC':
          return compareByRarityAsc(a.card, b.card, vault.prefs.customRarityOrder);
        default:
          return compareByNumber(a.card, b.card);
      }
    });
  }, [groupedSetCards, cardsFilter, cardsSort, qLower, eurPlnRate, priceType, vault.prefs.customRarityOrder]);

  const filteredDetailSealed = useMemo(() => {
    const list = visibleSetSealed.filter((s) => {
      const owned = (ownedBySealedId.get(s.sealedId)?.totalQuantity ?? 0) > 0;
      if (sealedFilter === 'MISSING' && owned) return false;
      if (sealedFilter === 'COLLECTED' && !owned) return false;
      if (qLower && !s.name.toLowerCase().includes(qLower) && !s.setCode.toLowerCase().includes(qLower)) return false;
      return true;
    });
    if (sealedSort === 'PRICE_DESC' || sealedSort === 'PRICE_ASC') {
      return [...list].sort((a, b) => {
        const pa = sealedEffectiveUnitPricePln(a, eurPlnRate, priceType);
        const pb = sealedEffectiveUnitPricePln(b, eurPlnRate, priceType);
        if (pa === null && pb === null) return a.name.localeCompare(b.name);
        if (pa === null) return 1;
        if (pb === null) return -1;
        return sealedSort === 'PRICE_DESC' ? pb - pa : pa - pb;
      });
    }
    return list;
  }, [visibleSetSealed, sealedFilter, sealedSort, qLower, ownedBySealedId, eurPlnRate, priceType]);

  // --- Specific Set Detail View ---
  if (activeProgress) {
    const isSealedOnly = groupedSetCards.length === 0 && visibleSetSealed.length > 0;
    const effCat: SetDetailCategory = isSealedOnly ? 'SEALED' : detailCategory;

    return (
      <div className="pvd-container">
        <div className="pvd-panel" style={{ flexDirection: 'row', alignItems: 'center', gap: 18, padding: '16px 20px' }}>
          <button
            type="button"
            className="pvd-top-btn pvd-top-btn-ghost pvd-top-btn-icon"
            aria-label="Wróć do setów"
            onClick={() => onActiveSetChange(null)}
          >
            <ArrowBackIcon size={18} />
          </button>
          <SetIconBadge set={activeProgress.set} width={86} height={42} />
          <div style={{ flex: 1, minWidth: 0 }}>
            <h2 style={{ margin: 0, fontSize: 19, fontWeight: 600 }} className="ellipsis-1">
              {activeProgress.set.name}
            </h2>
            <span className="tnum" style={{ fontSize: 12.5, color: 'var(--text-secondary)' }}>
              {activeProgress.set.releaseDate ? `${activeProgress.set.releaseDate} · ` : ''}
              {activeProgress.ownedUnique} / {activeProgress.target} kart ({activeProgress.percent}%)
            </span>
          </div>
          {activeProgress.target > 0 && (
            <div style={{ width: 160, display: 'flex', flexDirection: 'column', gap: 5 }}>
              <div style={{ display: 'flex', justifyContent: 'space-between', fontSize: 11.5 }}>
                <span style={{ color: 'var(--text-muted)' }}>Postęp</span>
                <span className="tnum" style={{ fontWeight: 600, color: activeProgress.completed ? 'var(--profit-emerald)' : 'var(--text-primary)' }}>
                  {activeProgress.percent}%
                </span>
              </div>
              <div className="linear-progress" style={{ height: 5 }}>
                <div
                  className="linear-progress-fill"
                  style={{
                    width: `${activeProgress.percent}%`,
                    background: activeProgress.completed ? 'var(--profit-emerald)' : '#FFFFFF',
                  }}
                />
              </div>
            </div>
          )}
        </div>

        <div className="pvd-toolbar">
          {groupedSetCards.length > 0 && visibleSetSealed.length > 0 && (
            <div style={{ width: 260 }}>
              <LiquidSegmentedControl
                options={[`Karty (${groupedSetCards.length})`, `Produkty (${visibleSetSealed.length})`]}
                selectedIndex={effCat === 'SEALED' ? 1 : 0}
                onSelect={(i) => setDetailCategory(i === 1 ? 'SEALED' : 'CARDS')}
                height={34}
              />
            </div>
          )}

          <div className="pvd-chip-group">
            {SET_CARDS_FILTER_OPTIONS.map((f) => {
              const active = effCat === 'CARDS' ? cardsFilter === f.value : sealedFilter === f.value;
              return (
                <button
                  key={f.value}
                  type="button"
                  className={`pvd-chip ${active ? 'active' : ''}`}
                  onClick={() => (effCat === 'CARDS' ? setCardsFilter(f.value) : setSealedFilter(f.value))}
                >
                  {f.label}
                </button>
              );
            })}
          </div>

          <div style={{ display: 'flex', gap: 8, marginLeft: 'auto', alignItems: 'center' }}>
            {effCat === 'CARDS' ? (
              <LiquidDropdownButton<SetCardsSort>
                value={cardsSort}
                options={SET_CARDS_SORT_OPTIONS.map((o) => ({ value: o.value, label: o.label }))}
                onChange={setCardsSort}
                showCheck
                trigger={(_, toggle) => (
                  <button type="button" className="pvd-top-btn pvd-top-btn-ghost" style={{ height: 32, fontSize: 12 }} onClick={toggle}>
                    <span>{SET_CARDS_SORT_OPTIONS.find((o) => o.value === cardsSort)?.label}</span>
                    <ExpandMoreIcon size={16} />
                  </button>
                )}
              />
            ) : (
              <LiquidDropdownButton<SetSealedSort>
                value={sealedSort}
                options={SET_SEALED_SORT_OPTIONS.map((o) => ({ value: o.value, label: o.label }))}
                onChange={setSealedSort}
                showCheck
                trigger={(_, toggle) => (
                  <button type="button" className="pvd-top-btn pvd-top-btn-ghost" style={{ height: 32, fontSize: 12 }} onClick={toggle}>
                    <span>{SET_SEALED_SORT_OPTIONS.find((o) => o.value === sealedSort)?.label}</span>
                    <ExpandMoreIcon size={16} />
                  </button>
                )}
              />
            )}
            <div className="pvd-view-toggle">
              <button type="button" className={detailViewMode === 'GRID' ? 'active' : ''} onClick={() => setDetailViewMode('GRID')}>
                <GridViewIcon size={14} />
                <span>Siatka</span>
              </button>
              <button type="button" className={detailViewMode === 'TABLE' ? 'active' : ''} onClick={() => setDetailViewMode('TABLE')}>
                <ListIcon size={14} />
                <span>Tabela</span>
              </button>
            </div>
          </div>
        </div>

        {effCat === 'CARDS' ? (
          filteredDetailCards.length === 0 ? (
            <div style={{ padding: '64px 0', textAlign: 'center', color: 'var(--text-secondary)' }}>
              {qLower ? 'Brak kart pasujących do wyszukiwania.' : 'Brak kart dla wybranego filtra.'}
            </div>
          ) : detailViewMode === 'GRID' ? (
            <div className="pvd-card-grid">
              {filteredDetailCards.map((item) => {
                const c = item.card;
                const pricePln = effectiveUnitPricePlnWithFallback(c, 'NORMAL', eurPlnRate, item.variants, priceType).pricePln;
                return (
                  <button
                    key={c.cardId}
                    type="button"
                    className={`pvd-card-tile ${item.isOwned ? 'owned' : ''} ${selectedCardId === c.cardId ? 'selected' : ''}`}
                    onClick={() => onSelectCard(c, item.variants)}
                  >
                    <CardArtwork card={c} dim={!item.isOwned}>
                      {item.variants.length > 1 && (
                        <ArtworkPillBadge text={`${item.variants.length} war.`} bg="rgba(0,0,0,0.65)" color="#FFF" position="top-start" />
                      )}
                      <ArtworkPillBadge
                        text={item.isOwned ? `×${item.ownedQty}` : 'Brak'}
                        bg={item.isOwned ? 'rgba(52,211,153,0.92)' : 'rgba(0,0,0,0.62)'}
                        color={item.isOwned ? '#000' : 'rgba(255,255,255,0.85)'}
                        position="top-end"
                      />
                    </CardArtwork>
                    <div style={{ display: 'flex', flexDirection: 'column', gap: 1, padding: '0 2px' }}>
                      <span className="ellipsis-1" style={{ fontSize: 12.5, fontWeight: 500, color: item.isOwned ? 'var(--text-primary)' : 'var(--text-secondary)' }}>
                        {c.name}
                      </span>
                      <span className="tnum ellipsis-1" style={{ fontSize: 10.5, color: item.isOwned ? 'var(--cyan-accent)' : 'var(--text-muted)' }}>
                        {c.displayNumber} · {normalizedRarityBucket(c)}
                      </span>
                      <span className="tnum" style={{ fontSize: 12, fontWeight: pricePln !== null ? 600 : 400, color: pricePln !== null ? 'var(--profit-emerald)' : 'var(--text-muted)', marginTop: 1 }}>
                        {pricePln !== null ? formatPln(pricePln) : '—'}
                      </span>
                    </div>
                  </button>
                );
              })}
            </div>
          ) : (
            <div className="pvd-table-wrap">
              <table className="pvd-table">
                <thead>
                  <tr>
                    <th style={{ width: 52 }} />
                    <th>Numer</th>
                    <th>Nazwa</th>
                    <th>Rzadkość</th>
                    <th className="num">Status</th>
                    <th className="num">Cena</th>
                  </tr>
                </thead>
                <tbody>
                  {filteredDetailCards.map((item) => {
                    const c = item.card;
                    const pricePln = effectiveUnitPricePlnWithFallback(c, 'NORMAL', eurPlnRate, item.variants, priceType).pricePln;
                    return (
                      <tr
                        key={c.cardId}
                        className={selectedCardId === c.cardId ? 'selected' : ''}
                        onClick={() => onSelectCard(c, item.variants)}
                      >
                        <td>
                          <div style={{ width: 32 }}>
                            <CardArtwork card={c} dim={!item.isOwned} style={{ borderRadius: 4 }} />
                          </div>
                        </td>
                        <td className="tnum" style={{ color: 'var(--text-secondary)' }}>{c.displayNumber}</td>
                        <td style={{ fontWeight: 600, color: item.isOwned ? 'var(--text-primary)' : 'var(--text-secondary)' }}>
                          {c.name}
                        </td>
                        <td style={{ color: 'var(--text-muted)' }}>{normalizedRarityBucket(c)}</td>
                        <td className="num tnum" style={{ fontWeight: 600, color: item.isOwned ? 'var(--profit-emerald)' : 'var(--text-muted)' }}>
                          {item.isOwned ? `×${item.ownedQty}` : 'Brak'}
                        </td>
                        <td className="num tnum" style={{ color: pricePln !== null ? 'var(--profit-emerald)' : 'var(--text-muted)' }}>
                          {pricePln !== null ? formatPln(pricePln) : '—'}
                        </td>
                      </tr>
                    );
                  })}
                </tbody>
              </table>
            </div>
          )
        ) : filteredDetailSealed.length === 0 ? (
          <div style={{ padding: '64px 0', textAlign: 'center', color: 'var(--text-secondary)' }}>
            Brak produktów dla wybranego filtra.
          </div>
        ) : (
          <div className="pvd-sealed-grid">
            {filteredDetailSealed.map((sealed) => {
              const qty = ownedBySealedId.get(sealed.sealedId)?.totalQuantity ?? 0;
              const pricePln = sealedEffectiveUnitPricePln(sealed, eurPlnRate, priceType);
              return (
                <button
                  key={sealed.sealedId}
                  type="button"
                  className={`pvd-card-tile ${qty > 0 ? 'owned' : ''} ${selectedSealedId === sealed.sealedId ? 'selected' : ''}`}
                  onClick={() => onSelectSealed(sealed)}
                >
                  <SealedArtwork sealed={sealed}>
                    <ArtworkPillBadge
                      text={qty > 0 ? `×${qty}` : 'Brak'}
                      bg={qty > 0 ? 'rgba(52,211,153,0.92)' : 'rgba(0,0,0,0.62)'}
                      color={qty > 0 ? '#000' : 'rgba(255,255,255,0.85)'}
                      position="top-end"
                    />
                  </SealedArtwork>
                  <div style={{ display: 'flex', flexDirection: 'column', gap: 2, padding: '0 2px' }}>
                    <span className="ellipsis-2" style={{ fontSize: 13, fontWeight: 500, minHeight: 34 }}>{sealed.name}</span>
                    <span className="tnum" style={{ fontSize: 12, fontWeight: 600, color: pricePln ? 'var(--profit-emerald)' : 'var(--text-muted)' }}>
                      {pricePln ? formatPln(pricePln) : 'PRODUKT'}
                    </span>
                  </div>
                </button>
              );
            })}
          </div>
        )}
      </div>
    );
  }

  // --- Sets Overview / Global Search ---
  const totalCount = allProgress.length;
  const startedCount = allProgress.filter((p) => p.ownedUnique > 0).length;
  const completedCount = allProgress.filter((p) => p.completed).length;

  return (
    <div className="pvd-container">
      <div className="pvd-toolbar">
        {availableLanguages.length > 1 && (
          <div className="pvd-chip-group">
            {(['ALL', 'EN', 'JA'] as CollectionLanguageFilter[]).map((lf) => (
              <button key={lf} type="button" className={`pvd-chip ${langFilter === lf ? 'active' : ''}`} onClick={() => setLangFilter(lf)}>
                {COLLECTION_LANGUAGE_LABEL[lf]}
              </button>
            ))}
          </div>
        )}

        <div className="pvd-chip-group">
          {SET_LIST_FILTER_OPTIONS.map((f) => {
            const c = f.value === 'ALL' ? totalCount : f.value === 'STARTED' ? startedCount : completedCount;
            return (
              <button key={f.value} type="button" className={`pvd-chip ${listFilter === f.value ? 'active' : ''}`} onClick={() => setListFilter(f.value)}>
                {f.label} ({c})
              </button>
            );
          })}
        </div>

        <div style={{ marginLeft: 'auto' }}>
          <LiquidDropdownButton<SetListSort>
            value={listSort}
            options={SET_LIST_SORT_OPTIONS.map((o) => ({ value: o.value, label: o.label }))}
            onChange={setListSort}
            showCheck
            trigger={(_, toggle) => (
              <button type="button" className="pvd-top-btn pvd-top-btn-ghost" style={{ height: 32, fontSize: 12 }} onClick={toggle}>
                <span>{SET_LIST_SORT_OPTIONS.find((o) => o.value === listSort)?.label}</span>
                <ExpandMoreIcon size={16} />
              </button>
            )}
          />
        </div>
      </div>

      {qLower ? (
        filteredSets.length === 0 && sortedSearchCards.length === 0 && sealedSearchResults.length === 0 ? (
          <div style={{ padding: '72px 0', textAlign: 'center', display: 'flex', flexDirection: 'column', gap: 6 }}>
            <span style={{ fontSize: 16, fontWeight: 600 }}>Brak wyników wyszukiwania</span>
            <span style={{ fontSize: 13, color: 'var(--text-secondary)' }}>Wpisz nazwę lub kod setu, nazwę/numer karty albo nazwę produktu.</span>
          </div>
        ) : (
          <div style={{ display: 'flex', flexDirection: 'column', gap: 20 }}>
            {filteredSets.length > 0 && (
              <div style={{ display: 'flex', flexDirection: 'column', gap: 10 }}>
                <span style={{ fontSize: 13, fontWeight: 600, color: 'var(--text-secondary)' }}>Sety ({filteredSets.length})</span>
                <div className="pvd-sets-grid">
                  {filteredSets.map((item) => (
                    <SetCardTile key={item.set.setId} item={item} onClick={() => onActiveSetChange(item.set)} />
                  ))}
                </div>
              </div>
            )}

            {sortedSearchCards.length > 0 && (
              <div style={{ display: 'flex', flexDirection: 'column', gap: 10 }}>
                <div style={{ display: 'flex', justifyContent: 'space-between', alignItems: 'center' }}>
                  <span style={{ fontSize: 13, fontWeight: 600, color: 'var(--text-secondary)' }}>Karty ({sortedSearchCards.length})</span>
                  <LiquidDropdownButton<CardSearchSort>
                    value={searchSort}
                    options={CARD_SEARCH_SORT_OPTIONS.map((o) => ({ value: o.value, label: o.label }))}
                    onChange={setSearchSort}
                    showCheck
                    trigger={(_, toggle) => (
                      <button type="button" className="pvd-top-btn pvd-top-btn-ghost" style={{ height: 30, fontSize: 12 }} onClick={toggle}>
                        <span>{CARD_SEARCH_SORT_OPTIONS.find((o) => o.value === searchSort)?.label}</span>
                        <ExpandMoreIcon size={15} />
                      </button>
                    )}
                  />
                </div>
                <div className="pvd-card-grid">
                  {sortedSearchCards.map((c) => {
                    const pricePln = effectiveUnitPricePln(c, 'NORMAL', eurPlnRate, priceType);
                    const lb = cardLanguageBadgeLabel(c);
                    return (
                      <button
                        key={c.cardId}
                        type="button"
                        className={`pvd-card-tile ${selectedCardId === c.cardId ? 'selected' : ''}`}
                        onClick={() => onSelectCard(c)}
                      >
                        <CardArtwork card={c}>
                          {availableLanguages.length > 1 && lb && <ArtworkPillBadge text={lb} position="top-start" />}
                        </CardArtwork>
                        <div style={{ display: 'flex', flexDirection: 'column', gap: 1, padding: '0 2px' }}>
                          <span className="ellipsis-1" style={{ fontSize: 12.5, fontWeight: 600 }}>{c.name}</span>
                          <span className="ellipsis-1" style={{ fontSize: 11, color: 'var(--text-muted)' }}>{c.setName} · {c.displayNumber}</span>
                          <span className="tnum" style={{ fontSize: 12, fontWeight: 600, color: pricePln ? 'var(--profit-emerald)' : 'var(--text-muted)' }}>
                            {pricePln ? formatPln(pricePln) : '—'}
                          </span>
                        </div>
                      </button>
                    );
                  })}
                </div>
              </div>
            )}

            {sealedSearchResults.length > 0 && (
              <div style={{ display: 'flex', flexDirection: 'column', gap: 10 }}>
                <span style={{ fontSize: 13, fontWeight: 600, color: 'var(--text-secondary)' }}>Produkty ({sealedSearchResults.length})</span>
                <div className="pvd-sealed-grid">
                  {sealedSearchResults.map((s) => {
                    const qty = ownedBySealedId.get(s.sealedId)?.totalQuantity ?? 0;
                    const pricePln = sealedEffectiveUnitPricePln(s, eurPlnRate, priceType);
                    const lb = sealedLanguageBadgeLabel(s);
                    return (
                      <button
                        key={s.sealedId}
                        type="button"
                        className={`pvd-card-tile ${selectedSealedId === s.sealedId ? 'selected' : ''}`}
                        onClick={() => onSelectSealed(s)}
                      >
                        <SealedArtwork sealed={s}>
                          {availableLanguages.length > 1 && lb && <ArtworkPillBadge text={lb} position="top-start" />}
                          {qty > 0 && <ArtworkPillBadge text={`×${qty}`} bg="rgba(52,211,153,0.92)" color="#000" position="top-end" />}
                        </SealedArtwork>
                        <span className="ellipsis-1" style={{ fontSize: 13, fontWeight: 600 }}>{s.name}</span>
                        <span className="ellipsis-1" style={{ fontSize: 11, color: 'var(--text-muted)' }}>{s.setName}</span>
                        <span className="tnum" style={{ fontSize: 12, fontWeight: 600, color: pricePln ? 'var(--profit-emerald)' : 'var(--text-muted)' }}>
                          {pricePln ? formatPln(pricePln) : '—'}
                        </span>
                      </button>
                    );
                  })}
                </div>
              </div>
            )}
          </div>
        )
      ) : vault.sets.length === 0 ? (
        <div className="pvd-panel" style={{ maxWidth: 460, margin: '48px auto', alignItems: 'center', textAlign: 'center', padding: '32px 28px' }}>
          <h3 style={{ margin: 0, fontSize: 18, fontWeight: 600 }}>Brak zainstalowanych setów</h3>
          <p style={{ margin: 0, fontSize: 13.5, color: 'var(--text-secondary)' }}>
            Pobierz katalogi kart z zakładki Katalogi kart, aby przeglądać sety i wyszukiwać karty.
          </p>
          <button type="button" className="pvd-top-btn pvd-top-btn-primary" style={{ marginTop: 4 }} onClick={onNavigateToEras}>
            Instaluj katalogi kart
          </button>
        </div>
      ) : filteredSets.length === 0 ? (
        <div style={{ padding: '72px 0', textAlign: 'center', color: 'var(--text-secondary)' }}>
          Brak setów pasujących do filtra
        </div>
      ) : (
        <div className="pvd-sets-grid">
          {filteredSets.map((item) => (
            <SetCardTile key={item.set.setId} item={item} onClick={() => onActiveSetChange(item.set)} />
          ))}
        </div>
      )}
    </div>
  );
};

const SetCardTile: React.FC<{ item: SetProgress; onClick: () => void }> = ({ item, onClick }) => (
  <button type="button" className={`pvd-set-tile ${item.completed ? 'completed' : ''}`} onClick={onClick}>
    <div style={{ width: '100%', display: 'flex', justifyContent: 'center', padding: '4px 0' }}>
      <SetIconBadge set={item.set} width={118} height={54} />
    </div>
    <div style={{ display: 'flex', alignItems: 'center', gap: 8, minHeight: 36 }}>
      <span className="ellipsis-2" style={{ flex: 1, fontSize: 14, fontWeight: 600, lineHeight: '18px' }}>
        {item.set.name}
      </span>
      {item.target > 0 && (
        <span
          className="tnum"
          style={{
            borderRadius: 'var(--r-pill)',
            padding: '3px 8px',
            fontSize: 11,
            fontWeight: 600,
            background: item.completed ? 'rgba(52,211,153,0.2)' : 'rgba(255,255,255,0.09)',
            color: item.completed ? 'var(--profit-emerald)' : 'var(--text-primary)',
          }}
        >
          {item.percent}%
        </span>
      )}
    </div>
  </button>
);
