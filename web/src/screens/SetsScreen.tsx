// 1:1 port of Android SetsScreen (overview 2-col grid, search results, nested SetDetailBody)

import React, { useEffect, useMemo, useRef, useState } from 'react';
import {
  CARD_LANGUAGE_META,
  CardCatalogEntity,
  CardLanguage,
  cardLanguageBadgeLabel,
  cardNumberGroupKey,
  effectiveApiSetId,
  effectiveUnitPricePln,
  effectiveUnitPricePlnWithFallback,
  getCardLanguage,
  getSealedLanguage,
  getSetLanguage,
  GroupedCollectionCard,
  GroupedCollectionSealed,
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
import { SetCardDetailSheet, SetSealedDetailSheet } from '../components/CardDetailSheet';
import {
  ArtworkPillBadge,
  LiquidDropdownButton,
  LiquidSegmentedControl,
  SettingsIconButton,
  SoftPillChip,
} from '../components/Controls';
import { CardArtwork, SealedArtwork, SetIconBadge } from '../components/MediaImage';
import { ArrowBackIcon, ExpandLessIcon, ExpandMoreIcon } from '../components/VaultIcons';

interface SetProgressItem {
  set: SetEntity;
  ownedUniqueCount: number;
  totalCopies: number;
  targetCount: number;
  progressPercent: number;
  isCompleted: boolean;
}

interface SetCardChecklistItem {
  card: CardCatalogEntity;
  variantCards: CardCatalogEntity[];
  ownedGroup: GroupedCollectionCard | null;
  isOwned: boolean;
  ownedQuantity: number;
  hasMultiplePrints: boolean;
}

export interface SetsScreenProps {
  vault: VaultStateSnapshot;
  isActivePage?: boolean;
  resetTrigger: number;
  closeSetTrigger: number;
  externalSearchQuery: string;
  onScrollCollapsedChanged: (collapsed: boolean) => void;
  onSetDetailOpenChanged: (open: boolean) => void;
  onNavigateToSettings: () => void;
  onToast: (msg: string) => void;
}

export const SetsScreen: React.FC<SetsScreenProps> = ({
  vault,
  isActivePage = true,
  resetTrigger,
  closeSetTrigger,
  externalSearchQuery,
  onScrollCollapsedChanged,
  onSetDetailOpenChanged,
  onNavigateToSettings,
  onToast,
}) => {
  const overviewScrollRef = useRef<HTMLDivElement>(null);
  const detailScrollRef = useRef<HTMLDivElement>(null);
  const lastScrollTopRef = useRef(0);
  const pinchStartDistRef = useRef<number | null>(null);

  const defaultSetCardsSort = parseSetCardsSort(vault.prefs.defaultSetCardsSort);
  const defaultSetSealedSort = parseSetSealedSort(vault.prefs.defaultSetSealedSort);
  const priceType = parsePriceType(vault.prefs.priceMetricMode);
  const eurPlnRate = vault.portfolioSummary.eurPlnRate;
  const hideUnmapped = vault.prefs.hideUnmappedSealed;

  const [languageFilter, setLanguageFilter] = useState<CollectionLanguageFilter>('ALL');
  const [setListFilter, setSetListFilter] = useState<SetListFilter>('ALL');
  const [setListSort, setSetListSort] = useState<SetListSort>('NEWEST');
  const [cardSearchSort, setCardSearchSort] = useState<CardSearchSort>('DEFAULT');
  const [overviewFiltersExpanded, setOverviewFiltersExpanded] = useState(false);

  // Global search results
  const [cardSearchResults, setCardSearchResults] = useState<CardCatalogEntity[]>([]);
  const [sealedSearchResults, setSealedSearchResults] = useState<SealedProductEntity[]>([]);

  // Detail state
  const [selectedSetId, setSelectedSetId] = useState<string | null>(null);
  const [detailCategory, setDetailCategory] = useState<SetDetailCategory>('CARDS');
  const [cardsFilter, setCardsFilter] = useState<SetCardsFilter>('ALL');
  const [cardsSort, setCardsSort] = useState<SetCardsSort>(defaultSetCardsSort);
  const [sealedFilter, setSealedFilter] = useState<SetCardsFilter>('ALL');
  const [sealedSort, setSealedSort] = useState<SetSealedSort>(defaultSetSealedSort);
  const [detailCardsFiltersExpanded, setDetailCardsFiltersExpanded] = useState(false);
  const [detailSealedFiltersExpanded, setDetailSealedFiltersExpanded] = useState(false);
  const [detailCardsGridCols, setDetailCardsGridCols] = useState<2 | 3>(3);

  const [rawSetCards, setRawSetCards] = useState<CardCatalogEntity[]>([]);
  const [rawSetSealed, setRawSetSealed] = useState<SealedProductEntity[]>([]);

  // Inspected sheets
  const [inspectedCard, setInspectedCard] = useState<CardCatalogEntity | null>(null);
  const [inspectedVariantCards, setInspectedVariantCards] = useState<CardCatalogEntity[]>([]);
  const [inspectedSealed, setInspectedSealed] = useState<SealedProductEntity | null>(null);

  useEffect(() => {
    setCardsSort(defaultSetCardsSort);
  }, [defaultSetCardsSort]);
  useEffect(() => {
    setSealedSort(defaultSetSealedSort);
  }, [defaultSetSealedSort]);

  useEffect(() => {
    onSetDetailOpenChanged(selectedSetId !== null);
    return () => onSetDetailOpenChanged(false);
  }, [selectedSetId, onSetDetailOpenChanged]);

  useEffect(() => {
    if (closeSetTrigger > 0) setSelectedSetId(null);
  }, [closeSetTrigger]);

  useEffect(() => {
    if (resetTrigger > 0) {
      setSelectedSetId(null);
      setInspectedCard(null);
      setInspectedSealed(null);
      setLanguageFilter('ALL');
      setSetListFilter('ALL');
      setSetListSort('NEWEST');
      setCardSearchSort('DEFAULT');
      setOverviewFiltersExpanded(false);
      overviewScrollRef.current?.scrollTo({ top: 0 });
    }
  }, [resetTrigger]);

  // Escape closes set detail if viewing Sety and no sheet is open
  useEffect(() => {
    if (!isActivePage || !selectedSetId || inspectedCard || inspectedSealed) return;
    const onKey = (e: KeyboardEvent) => {
      if (e.key === 'Escape') setSelectedSetId(null);
    };
    document.addEventListener('keydown', onKey);
    return () => document.removeEventListener('keydown', onKey);
  }, [isActivePage, selectedSetId, inspectedCard, inspectedSealed]);

  const availableLanguages = useMemo<CardLanguage[]>(() => {
    const installedSetLangs = new Set<CardLanguage>(vault.sets.map((s) => getSetLanguage(s)));
    const enabled = (['ENGLISH', 'JAPANESE', 'CHINESE'] as CardLanguage[]).filter(
      (l) => vault.prefs.enabledLanguages.includes(l) && installedSetLangs.has(l)
    );
    return enabled.length > 0 ? enabled : installedSetLangs.size > 0 ? [...installedSetLangs] : ['ENGLISH'];
  }, [vault.sets, vault.prefs.enabledLanguages]);

  const visibleSetsByLang = useMemo(() => {
    return vault.sets.filter((s) => {
      const sl = getSetLanguage(s);
      if (!availableLanguages.includes(sl)) return false;
      if (languageFilter === 'EN' && sl !== 'ENGLISH') return false;
      if (languageFilter === 'JA' && sl !== 'JAPANESE') return false;
      if (languageFilter === 'ZH' && sl !== 'CHINESE') return false;
      return true;
    });
  }, [vault.sets, availableLanguages, languageFilter]);

  const catalogCountMap = useMemo(
    () => new Map(vault.setCatalogCounts.map((c) => [c.setId, c.totalCount])),
    [vault.setCatalogCounts]
  );
  const ownedCountMap = useMemo(
    () => new Map(vault.setOwnedCounts.map((c) => [c.setId, c])),
    [vault.setOwnedCounts]
  );

  const allProgressItems = useMemo<SetProgressItem[]>(() => {
    return visibleSetsByLang.map((set) => {
      const targetCount = catalogCountMap.get(set.setId) ?? set.officialCount ?? 0;
      const owned = ownedCountMap.get(set.setId);
      const ownedUniqueCount = owned?.uniqueOwnedCount ?? 0;
      const totalCopies = owned?.totalCopies ?? 0;
      const frac = targetCount > 0 ? Math.min(1, Math.max(0, ownedUniqueCount / targetCount)) : 0;
      return {
        set,
        ownedUniqueCount,
        totalCopies,
        targetCount,
        progressPercent: Math.min(100, Math.floor(frac * 100)),
        isCompleted: targetCount > 0 && ownedUniqueCount >= targetCount,
      };
    });
  }, [visibleSetsByLang, catalogCountMap, ownedCountMap]);

  const totalSetsCount = allProgressItems.length;
  const startedSetsCount = allProgressItems.filter((i) => i.ownedUniqueCount > 0).length;
  const completedSetsCount = allProgressItems.filter((i) => i.isCompleted).length;

  const trimmedQuery = externalSearchQuery.trim();
  const hasSearchQuery = trimmedQuery.length > 0;

  const filteredSets = useMemo(() => {
    const qLower = trimmedQuery.toLowerCase();
    const list = allProgressItems.filter((item) => {
      if (setListFilter === 'STARTED' && item.ownedUniqueCount <= 0) return false;
      if (setListFilter === 'COMPLETED' && !item.isCompleted) return false;
      if (qLower) {
        const apiId = effectiveApiSetId(item.set).toLowerCase();
        if (
          !item.set.name.toLowerCase().includes(qLower) &&
          !item.set.setId.toLowerCase().includes(qLower) &&
          !apiId.includes(qLower)
        ) {
          return false;
        }
      }
      return true;
    });
    return [...list].sort((a, b) => {
      const ra = a.set.releaseDate?.trim() || '';
      const rb = b.set.releaseDate?.trim() || '';
      if (Boolean(ra) !== Boolean(rb)) return ra ? -1 : 1;
      if (ra !== rb) return setListSort === 'NEWEST' ? rb.localeCompare(ra) : ra.localeCompare(rb);
      return a.set.name.localeCompare(b.set.name);
    });
  }, [allProgressItems, setListFilter, setListSort, trimmedQuery]);

  // Debounced global search inside IndexedDB when outside set detail
  useEffect(() => {
    if (!hasSearchQuery || selectedSetId) {
      setCardSearchResults([]);
      setSealedSearchResults([]);
      return;
    }
    let cancelled = false;
    const langParam: CardLanguage | null =
      languageFilter === 'EN' ? 'ENGLISH' : languageFilter === 'JA' ? 'JAPANESE' : languageFilter === 'ZH' ? 'CHINESE' : null;
    const timer = setTimeout(() => {
      void Promise.all([
        repository.searchLocalCatalog(trimmedQuery, langParam),
        repository.searchLocalSealed(trimmedQuery, langParam),
      ]).then(([cards, sealed]) => {
        if (cancelled) return;
        const allowedApi = new Set(availableLanguages.flatMap((l) => CARD_LANGUAGE_META[l].apiLanguages));
        setCardSearchResults(
          cards.filter(
            (c) =>
              allowedApi.has(c.language.toLowerCase()) &&
              (!hideUnmapped || Boolean(c.cardmarketProductId && c.cardmarketProductId > 0))
          )
        );
        setSealedSearchResults(
          sealed.filter(
            (s) =>
              allowedApi.has(s.language.toLowerCase()) &&
              (!hideUnmapped || Boolean(s.cardmarketProductId && s.cardmarketProductId > 0))
          )
        );
      });
    }, 180);
    return () => {
      cancelled = true;
      clearTimeout(timer);
    };
  }, [trimmedQuery, hasSearchQuery, selectedSetId, languageFilter, availableLanguages, hideUnmapped]);

  const sortedCardSearchResults = useMemo(() => {
    if (cardSearchSort === 'DEFAULT') return cardSearchResults;
    const list = [...cardSearchResults];
    list.sort((a, b) => {
      switch (cardSearchSort) {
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
    return list;
  }, [cardSearchResults, cardSearchSort, eurPlnRate, priceType, vault.prefs.customRarityOrder]);

  // Load selected set cards & sealed products
  useEffect(() => {
    if (!selectedSetId) {
      setRawSetCards([]);
      setRawSetSealed([]);
      return;
    }
    let cancelled = false;
    setDetailCategory('CARDS');
    setCardsFilter('ALL');
    setSealedFilter('ALL');
    setDetailCardsFiltersExpanded(false);
    setDetailSealedFiltersExpanded(false);
    void Promise.all([
      repository.getCardsInSet(selectedSetId),
      repository.getSealedInSet(selectedSetId),
    ]).then(([cards, sealed]) => {
      if (cancelled) return;
      setRawSetCards(cards);
      setRawSetSealed(sealed);
    });
    return () => {
      cancelled = true;
    };
  }, [selectedSetId]);

  const ownedByCardId = useMemo(
    () => new Map(vault.groupedCollection.map((g) => [g.card.cardId, g])),
    [vault.groupedCollection]
  );
  const ownedBySealedId = useMemo(
    () => new Map(vault.groupedSealedCollection.map((g) => [g.sealed.sealedId, g])),
    [vault.groupedSealedCollection]
  );

  // Build grouped checklist items (combining print variants of same number!)
  const visibleSetCards = useMemo<SetCardChecklistItem[]>(() => {
    const base = rawSetCards.filter((c) => !hideUnmapped || Boolean(c.cardmarketProductId && c.cardmarketProductId > 0));
    const groups = new Map<string, CardCatalogEntity[]>();
    for (const c of base) {
      const k = cardNumberGroupKey(c);
      const arr = groups.get(k);
      if (arr) arr.push(c);
      else groups.set(k, [c]);
    }
    const items: SetCardChecklistItem[] = [];
    for (const list of groups.values()) {
      const variants = sortedPrintVariants(list);
      const rep = variants[0];
      let mergedQty = 0;
      let firstOwned: GroupedCollectionCard | null = null;
      for (const v of variants) {
        const g = ownedByCardId.get(v.cardId);
        if (g) {
          mergedQty += g.totalQuantity;
          if (!firstOwned) firstOwned = g;
        }
      }
      items.push({
        card: rep,
        variantCards: variants,
        ownedGroup: firstOwned,
        isOwned: mergedQty > 0,
        ownedQuantity: mergedQty,
        hasMultiplePrints: variants.length > 1,
      });
    }
    return items;
  }, [rawSetCards, hideUnmapped, ownedByCardId]);

  const visibleSetSealed = useMemo(() => {
    return rawSetSealed.filter((s) => !hideUnmapped || Boolean(s.cardmarketProductId && s.cardmarketProductId > 0));
  }, [rawSetSealed, hideUnmapped]);

  const filteredDetailCards = useMemo(() => {
    const qLower = trimmedQuery.toLowerCase();
    const list = visibleSetCards.filter((item) => {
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
          return compareByPriceDesc(a.card, b.card, eurPlnRate, a.variantCards, b.variantCards, priceType);
        case 'PRICE_ASC':
          return compareByPriceAsc(a.card, b.card, eurPlnRate, a.variantCards, b.variantCards, priceType);
        case 'RARITY_DESC':
          return compareByRarityDesc(a.card, b.card, vault.prefs.customRarityOrder);
        case 'RARITY_ASC':
          return compareByRarityAsc(a.card, b.card, vault.prefs.customRarityOrder);
        case 'NUMBER':
        default:
          return compareByNumber(a.card, b.card);
      }
    });
  }, [visibleSetCards, cardsFilter, cardsSort, trimmedQuery, eurPlnRate, priceType, vault.prefs.customRarityOrder]);

  const filteredDetailSealed = useMemo(() => {
    const qLower = trimmedQuery.toLowerCase();
    const list = visibleSetSealed.filter((s) => {
      const owned = (ownedBySealedId.get(s.sealedId)?.totalQuantity ?? 0) > 0;
      if (sealedFilter === 'MISSING' && owned) return false;
      if (sealedFilter === 'COLLECTED' && !owned) return false;
      if (qLower) {
        if (!s.name.toLowerCase().includes(qLower) && !s.setCode.toLowerCase().includes(qLower)) return false;
      }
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
  }, [visibleSetSealed, sealedFilter, sealedSort, trimmedQuery, ownedBySealedId, eurPlnRate, priceType]);

  const selectedSetItem = selectedSetId
    ? allProgressItems.find((i) => i.set.setId === selectedSetId) ??
      (() => {
        const s = vault.sets.find((x) => x.setId === selectedSetId);
        return s
          ? { set: s, ownedUniqueCount: 0, totalCopies: 0, targetCount: 0, progressPercent: 0, isCompleted: false }
          : null;
      })()
    : null;

  const isSealedOnlySet = visibleSetCards.length === 0 && visibleSetSealed.length > 0;
  const effectiveCategory: SetDetailCategory = isSealedOnlySet ? 'SEALED' : detailCategory;

  const handleScroll = (e: React.UIEvent<HTMLDivElement>) => {
    const top = e.currentTarget.scrollTop;
    const prev = lastScrollTopRef.current;
    if (top <= 48) onScrollCollapsedChanged(false);
    else if (top - prev > 12) onScrollCollapsedChanged(true);
    else if (prev - top > 12) onScrollCollapsedChanged(false);
    lastScrollTopRef.current = top;
  };

  const handleOpenCard = (card: CardCatalogEntity, preloadedVariants?: CardCatalogEntity[]) => {
    setInspectedCard(card);
    if (preloadedVariants && preloadedVariants.length > 0) {
      setInspectedVariantCards(preloadedVariants);
    } else {
      setInspectedVariantCards([card]);
      void repository.getSiblingPrintVariants(card).then((sibs) => {
        setInspectedVariantCards(sibs);
      });
    }
  };

  // Merge owned entries across sibling print variants for detail sheet
  const inspectedOwnedGroup = useMemo<GroupedCollectionCard | null>(() => {
    if (!inspectedCard) return null;
    const cardsToCheck = inspectedVariantCards.length > 0 ? inspectedVariantCards : [inspectedCard];
    const entries: GroupedCollectionCard['entries'] = [];
    let latestAddedAt = 0;
    let totalQuantity = 0;
    for (const c of cardsToCheck) {
      const g = ownedByCardId.get(c.cardId);
      if (g) {
        entries.push(...g.entries);
        totalQuantity += g.totalQuantity;
        latestAddedAt = Math.max(latestAddedAt, g.latestAddedAt);
      }
    }
    if (entries.length === 0) return null;
    entries.sort((a, b) => b.item.addedAt - a.item.addedAt);
    return { card: inspectedCard, entries, totalQuantity, latestAddedAt };
  }, [inspectedCard, inspectedVariantCards, ownedByCardId]);

  const inspectedSealedOwnedGroup = inspectedSealed
    ? ownedBySealedId.get(inspectedSealed.sealedId) ?? null
    : null;

  const hasOverviewActiveFilter =
    setListFilter !== 'ALL' || (availableLanguages.length > 1 && languageFilter !== 'ALL');
  const overviewFilterText = [
    ...(availableLanguages.length > 1 && languageFilter !== 'ALL' ? [languageFilter === 'JA' ? 'JP' : 'EN'] : []),
    ...(setListFilter !== 'ALL' ? [SET_LIST_FILTER_OPTIONS.find((o) => o.value === setListFilter)?.label ?? ''] : []),
  ]
    .filter(Boolean)
    .join(' · ');

  const showMultiLangUi = availableLanguages.length > 1;
  const singleActiveLang = availableLanguages.length === 1 ? availableLanguages[0] : null;

  return (
    <div className="screen-container">
      {/* Overview Layer */}
      <div
        ref={overviewScrollRef}
        className="vault-scroll"
        style={{
          width: '100%',
          height: '100%',
          display: 'block',
          transform: selectedSetItem ? 'translateX(-28px) scale(0.96)' : undefined,
          transition: 'transform 240ms var(--ease-ios)',
        }}
        onScroll={selectedSetItem ? undefined : handleScroll}
      >
        <div className="screen-inner" style={{ height: 'auto', minHeight: '100%' }}>
          <div className="vault-header" style={{ marginBottom: 10 }}>
            <div className="vault-header-row">
              <h1 className="vault-header-title">Sety</h1>
              <SettingsIconButton onClick={onNavigateToSettings} />
            </div>

            <div className="filter-sort-row">
              <button
                type="button"
                className={`pill-control-btn expand ${hasOverviewActiveFilter || overviewFiltersExpanded ? 'active' : ''}`}
                onClick={() => setOverviewFiltersExpanded((v) => !v)}
              >
                <span className="ellipsis-1">
                  {hasOverviewActiveFilter ? `Filtry · ${overviewFilterText}` : 'Filtry'}
                </span>
                {overviewFiltersExpanded ? (
                  <ExpandLessIcon size={18} style={{ color: 'var(--text-primary)' }} />
                ) : (
                  <ExpandMoreIcon size={18} style={{ color: hasOverviewActiveFilter ? 'var(--text-primary)' : 'var(--text-secondary)' }} />
                )}
              </button>

              <LiquidDropdownButton<SetListSort>
                value={setListSort}
                options={SET_LIST_SORT_OPTIONS.map((o) => ({ value: o.value, label: o.label }))}
                onChange={setSetListSort}
                trigger={(_, toggle) => (
                  <button
                    type="button"
                    className={`pill-control-btn ${setListSort !== 'NEWEST' ? 'active' : ''}`}
                    onClick={toggle}
                  >
                    {setListSort !== 'NEWEST'
                      ? SET_LIST_SORT_OPTIONS.find((o) => o.value === setListSort)?.shortLabel ?? 'Sortuj'
                      : 'Sortuj'}
                  </button>
                )}
              />
            </div>

            <div className={`filter-panel-collapse ${overviewFiltersExpanded ? 'open' : ''}`}>
              <div className="filter-panel-inner">
                <div className="floating-liquid-panel">
                  {availableLanguages.length > 1 && (
                    <div style={{ display: 'flex', flexDirection: 'column', gap: 6 }}>
                      <span style={{ fontSize: 11, color: 'var(--text-secondary)' }}>Język</span>
                      <div className="vault-scroll-x" style={{ display: 'flex', gap: 8 }}>
                        {(['ALL', 'EN', 'JA'] as CollectionLanguageFilter[]).map((lf) => (
                          <SoftPillChip
                            key={lf}
                            label={COLLECTION_LANGUAGE_LABEL[lf]}
                            selected={languageFilter === lf}
                            onClick={() => setLanguageFilter(lf)}
                          />
                        ))}
                      </div>
                    </div>
                  )}
                  <div style={{ display: 'flex', flexDirection: 'column', gap: 6 }}>
                    <span style={{ fontSize: 11, color: 'var(--text-secondary)' }}>Status setu</span>
                    <div className="vault-scroll-x" style={{ display: 'flex', gap: 8 }}>
                      {SET_LIST_FILTER_OPTIONS.map((f) => {
                        const count =
                          f.value === 'ALL'
                            ? totalSetsCount
                            : f.value === 'STARTED'
                            ? startedSetsCount
                            : completedSetsCount;
                        return (
                          <SoftPillChip
                            key={f.value}
                            label={`${f.label} (${count})`}
                            selected={setListFilter === f.value}
                            onClick={() => setSetListFilter(f.value)}
                          />
                        );
                      })}
                    </div>
                  </div>
                </div>
              </div>
            </div>
          </div>

          {hasSearchQuery ? (
            filteredSets.length === 0 && sortedCardSearchResults.length === 0 && sealedSearchResults.length === 0 ? (
              <div style={{ padding: '72px 16px', textAlign: 'center', display: 'flex', flexDirection: 'column', gap: 8 }}>
                <div style={{ fontSize: 16, fontWeight: 600, color: 'var(--text-primary)' }}>
                  Brak wyników wyszukiwania
                </div>
                <div style={{ fontSize: 13, color: 'var(--text-secondary)' }}>
                  Wpisz nazwę lub kod setu, nazwę/numer karty albo nazwę produktu.
                </div>
              </div>
            ) : (
              <div style={{ display: 'flex', flexDirection: 'column', gap: 10 }}>
                <div style={{ fontSize: 12, color: 'var(--text-secondary)' }}>
                  Wyniki wyszukiwania dla: „{trimmedQuery}”
                </div>

                {filteredSets.length > 0 && (
                  <>
                    <div style={{ fontSize: 13, fontWeight: 600, color: 'var(--text-secondary)', paddingTop: 2 }}>
                      Sety ({filteredSets.length})
                    </div>
                    <div className="grid-2">
                      {filteredSets.map((item) => (
                        <SetOverviewRow key={item.set.setId} item={item} onClick={() => setSelectedSetId(item.set.setId)} />
                      ))}
                    </div>
                  </>
                )}

                {sortedCardSearchResults.length > 0 && (
                  <>
                    <div
                      style={{
                        display: 'flex',
                        justifyContent: 'space-between',
                        alignItems: 'center',
                        paddingTop: filteredSets.length > 0 ? 10 : 2,
                      }}
                    >
                      <span style={{ fontSize: 13, fontWeight: 600, color: 'var(--text-secondary)' }}>
                        Karty ({sortedCardSearchResults.length})
                      </span>
                      <LiquidDropdownButton<CardSearchSort>
                        value={cardSearchSort}
                        options={CARD_SEARCH_SORT_OPTIONS.map((o) => ({ value: o.value, label: o.label }))}
                        onChange={setCardSearchSort}
                        trigger={(_, toggle) => (
                          <button
                            type="button"
                            className={`pill-control-btn ${cardSearchSort !== 'DEFAULT' ? 'active' : ''}`}
                            style={{ height: 34 }}
                            onClick={toggle}
                          >
                            {cardSearchSort !== 'DEFAULT'
                              ? CARD_SEARCH_SORT_OPTIONS.find((o) => o.value === cardSearchSort)?.shortLabel ?? 'Sortuj'
                              : 'Sortuj'}
                          </button>
                        )}
                      />
                    </div>
                    <div className="grid-2">
                      {sortedCardSearchResults.map((card) => {
                        const pricePln = effectiveUnitPricePln(card, 'NORMAL', eurPlnRate, priceType);
                        const langBadge = cardLanguageBadgeLabel(card);
                        return (
                          <button
                            key={card.cardId}
                            type="button"
                            className="search-result-tile"
                            onClick={() => handleOpenCard(card)}
                          >
                            <CardArtwork card={card}>
                              {showMultiLangUi && langBadge && <ArtworkPillBadge text={langBadge} position="top-start" />}
                            </CardArtwork>
                            <div style={{ display: 'flex', flexDirection: 'column', gap: 2, width: '100%' }}>
                              <span className="ellipsis-1" style={{ fontSize: 13, fontWeight: 600, color: 'var(--text-primary)' }}>
                                {card.name}
                              </span>
                              <span className="ellipsis-1" style={{ fontSize: 11, color: 'var(--text-secondary)' }}>
                                {card.setName} · {card.displayNumber}
                              </span>
                            </div>
                            <span
                              className="tnum ellipsis-1"
                              style={{
                                fontSize: 12,
                                fontWeight: pricePln && pricePln > 0 ? 600 : 400,
                                color: pricePln && pricePln > 0 ? 'var(--profit-emerald)' : 'var(--text-muted)',
                              }}
                            >
                              {pricePln && pricePln > 0 ? formatPln(pricePln) : '—'}
                            </span>
                          </button>
                        );
                      })}
                    </div>
                  </>
                )}

                {sealedSearchResults.length > 0 && (
                  <>
                    <div
                      style={{
                        fontSize: 13,
                        fontWeight: 600,
                        color: 'var(--text-secondary)',
                        paddingTop: filteredSets.length > 0 || sortedCardSearchResults.length > 0 ? 10 : 2,
                      }}
                    >
                      Produkty ({sealedSearchResults.length})
                    </div>
                    <div className="grid-2">
                      {sealedSearchResults.map((sealed) => {
                        const qty = ownedBySealedId.get(sealed.sealedId)?.totalQuantity ?? 0;
                        const pricePln = sealedEffectiveUnitPricePln(sealed, eurPlnRate, priceType);
                        const langBadge = sealedLanguageBadgeLabel(sealed);
                        return (
                          <button
                            key={sealed.sealedId}
                            type="button"
                            className="search-result-tile"
                            onClick={() => setInspectedSealed(sealed)}
                          >
                            <SealedArtwork sealed={sealed}>
                              {showMultiLangUi && langBadge && <ArtworkPillBadge text={langBadge} position="top-start" />}
                              {qty > 0 && (
                                <ArtworkPillBadge
                                  text={`×${qty}`}
                                  bg="rgba(52, 211, 153, 0.92)"
                                  color="var(--obsidian-bg)"
                                  position="top-end"
                                />
                              )}
                            </SealedArtwork>
                            <div style={{ display: 'flex', flexDirection: 'column', gap: 2, width: '100%' }}>
                              <span className="ellipsis-1" style={{ fontSize: 13, fontWeight: 600, color: 'var(--text-primary)' }}>
                                {sealed.name}
                              </span>
                              <span className="ellipsis-1" style={{ fontSize: 11, color: 'var(--text-secondary)' }}>
                                {sealed.setName}
                              </span>
                            </div>
                            <span
                              className="tnum ellipsis-1"
                              style={{
                                fontSize: 12,
                                fontWeight: pricePln && pricePln > 0 ? 600 : 400,
                                color: pricePln && pricePln > 0 ? 'var(--profit-emerald)' : 'var(--text-muted)',
                              }}
                            >
                              {pricePln && pricePln > 0 ? formatPln(pricePln) : '—'}
                            </span>
                          </button>
                        );
                      })}
                    </div>
                  </>
                )}
              </div>
            )
          ) : filteredSets.length === 0 ? (
            <div style={{ padding: '72px 16px', textAlign: 'center', fontSize: 16, fontWeight: 500, color: 'var(--text-secondary)' }}>
              {vault.sets.length === 0 ? 'Brak zainstalowanych setów — dodaj katalog w Ustawieniach.' : 'Brak setów pasujących do filtra'}
            </div>
          ) : (
            <div className="grid-2">
              {filteredSets.map((item) => (
                <SetOverviewRow key={item.set.setId} item={item} onClick={() => setSelectedSetId(item.set.setId)} />
              ))}
            </div>
          )}
        </div>
      </div>

      {/* Nested Set Detail Overlay scoped inside pager page 1 so navbar switches & drags cleanly */}
      {selectedSetItem && (
        <>
          <div className="set-detail-backdrop" />
          <div
            ref={detailScrollRef}
            className="set-detail-overlay vault-scroll"
            onScroll={handleScroll}
            onTouchStart={(e) => {
              if (effectiveCategory !== 'CARDS' || e.touches.length !== 2) return;
              pinchStartDistRef.current = Math.hypot(
                e.touches[0].clientX - e.touches[1].clientX,
                e.touches[0].clientY - e.touches[1].clientY
              );
            }}
            onTouchMove={(e) => {
              if (effectiveCategory !== 'CARDS' || e.touches.length !== 2 || pinchStartDistRef.current === null) return;
              const dist = Math.hypot(
                e.touches[0].clientX - e.touches[1].clientX,
                e.touches[0].clientY - e.touches[1].clientY
              );
              const ratio = dist / Math.max(1, pinchStartDistRef.current);
              if (ratio > 1.24 && detailCardsGridCols !== 2) {
                setDetailCardsGridCols(2);
                pinchStartDistRef.current = dist;
              } else if (ratio < 0.78 && detailCardsGridCols !== 3) {
                setDetailCardsGridCols(3);
                pinchStartDistRef.current = dist;
              }
            }}
            onTouchEnd={() => {
              pinchStartDistRef.current = null;
            }}
            onWheel={(e) => {
              if (effectiveCategory !== 'CARDS' || !e.ctrlKey) return;
              e.preventDefault();
              if (e.deltaY < 0 && detailCardsGridCols !== 2) setDetailCardsGridCols(2);
              else if (e.deltaY > 0 && detailCardsGridCols !== 3) setDetailCardsGridCols(3);
            }}
          >
            <div style={{ width: '100%' }}>
              <div className="screen-inner" style={{ height: 'auto', minHeight: '100%' }}>
                <div className="vault-header" style={{ marginBottom: 10 }}>
                  <div className="vault-header-row">
                    <button
                      type="button"
                      className="liquid-glass-icon-btn"
                      style={{ width: 40, height: 40 }}
                      aria-label="Wróć do setów"
                      onClick={() => setSelectedSetId(null)}
                    >
                      <ArrowBackIcon size={19} />
                    </button>
                    <SetIconBadge set={selectedSetItem.set} width={44} height={28} />
                    <h2 className="vault-header-title" style={{ fontSize: 17 }}>
                      {selectedSetItem.set.name}
                    </h2>
                    <SettingsIconButton onClick={onNavigateToSettings} />
                  </div>

                  {visibleSetCards.length > 0 && visibleSetSealed.length > 0 && (
                    <LiquidSegmentedControl
                      options={[
                        `Karty (${visibleSetCards.length})`,
                        `Produkty (${visibleSetSealed.length})`,
                      ]}
                      selectedIndex={effectiveCategory === 'SEALED' ? 1 : 0}
                      onSelect={(i) => setDetailCategory(i === 1 ? 'SEALED' : 'CARDS')}
                      height={38}
                    />
                  )}

                  {effectiveCategory === 'CARDS' ? (
                    <>
                      <div className="filter-sort-row">
                        <button
                          type="button"
                          className={`pill-control-btn expand ${cardsFilter !== 'ALL' || detailCardsFiltersExpanded ? 'active' : ''}`}
                          onClick={() => setDetailCardsFiltersExpanded((v) => !v)}
                        >
                          <span className="ellipsis-1">
                            {cardsFilter !== 'ALL'
                              ? `Filtry · ${SET_CARDS_FILTER_OPTIONS.find((o) => o.value === cardsFilter)?.label}`
                              : 'Filtry'}
                          </span>
                          {detailCardsFiltersExpanded ? (
                            <ExpandLessIcon size={18} />
                          ) : (
                            <ExpandMoreIcon size={18} style={{ color: cardsFilter !== 'ALL' ? 'var(--text-primary)' : 'var(--text-secondary)' }} />
                          )}
                        </button>
                        <LiquidDropdownButton<SetCardsSort>
                          value={cardsSort}
                          options={SET_CARDS_SORT_OPTIONS.map((o) => ({ value: o.value, label: o.label }))}
                          onChange={setCardsSort}
                          trigger={(_, toggle) => (
                            <button
                              type="button"
                              className={`pill-control-btn ${cardsSort !== defaultSetCardsSort ? 'active' : ''}`}
                              onClick={toggle}
                            >
                              {cardsSort !== defaultSetCardsSort
                                ? SET_CARDS_SORT_OPTIONS.find((o) => o.value === cardsSort)?.shortLabel ?? 'Sortuj'
                                : 'Sortuj'}
                            </button>
                          )}
                        />
                      </div>

                      <div className={`filter-panel-collapse ${detailCardsFiltersExpanded ? 'open' : ''}`}>
                        <div className="filter-panel-inner">
                          <div className="floating-liquid-panel">
                            <div style={{ display: 'flex', gap: 8 }}>
                              {SET_CARDS_FILTER_OPTIONS.map((f) => (
                                <SoftPillChip
                                  key={f.value}
                                  label={f.label}
                                  selected={cardsFilter === f.value}
                                  onClick={() => setCardsFilter(f.value)}
                                  style={{ flex: 1 }}
                                />
                              ))}
                            </div>
                          </div>
                        </div>
                      </div>
                    </>
                  ) : (
                    <>
                      <div className="filter-sort-row">
                        <button
                          type="button"
                          className={`pill-control-btn expand ${sealedFilter !== 'ALL' || detailSealedFiltersExpanded ? 'active' : ''}`}
                          onClick={() => setDetailSealedFiltersExpanded((v) => !v)}
                        >
                          <span className="ellipsis-1">
                            {sealedFilter !== 'ALL'
                              ? `Filtry · ${SET_CARDS_FILTER_OPTIONS.find((o) => o.value === sealedFilter)?.label}`
                              : 'Filtry'}
                          </span>
                          {detailSealedFiltersExpanded ? <ExpandLessIcon size={18} /> : <ExpandMoreIcon size={18} />}
                        </button>
                        <LiquidDropdownButton<SetSealedSort>
                          value={sealedSort}
                          options={SET_SEALED_SORT_OPTIONS.map((o) => ({ value: o.value, label: o.label }))}
                          onChange={setSealedSort}
                          trigger={(_, toggle) => (
                            <button
                              type="button"
                              className={`pill-control-btn ${sealedSort !== defaultSetSealedSort ? 'active' : ''}`}
                              onClick={toggle}
                            >
                              {sealedSort !== defaultSetSealedSort
                                ? SET_SEALED_SORT_OPTIONS.find((o) => o.value === sealedSort)?.shortLabel ?? 'Sortuj'
                                : 'Sortuj'}
                            </button>
                          )}
                        />
                      </div>
                      <div className={`filter-panel-collapse ${detailSealedFiltersExpanded ? 'open' : ''}`}>
                        <div className="filter-panel-inner">
                          <div className="floating-liquid-panel">
                            <div style={{ display: 'flex', gap: 8 }}>
                              {SET_CARDS_FILTER_OPTIONS.map((f) => (
                                <SoftPillChip
                                  key={f.value}
                                  label={f.label}
                                  selected={sealedFilter === f.value}
                                  onClick={() => setSealedFilter(f.value)}
                                  style={{ flex: 1 }}
                                />
                              ))}
                            </div>
                          </div>
                        </div>
                      </div>
                    </>
                  )}
                </div>

                {effectiveCategory === 'CARDS' ? (
                  filteredDetailCards.length === 0 ? (
                    <div style={{ padding: '72px 16px', textAlign: 'center', fontSize: 14, color: 'var(--text-secondary)' }}>
                      {trimmedQuery
                        ? 'Brak kart pasujących do wyszukiwania.'
                        : cardsFilter === 'MISSING'
                        ? 'Wszystkie karty z tego setu zostały zebrane!'
                        : cardsFilter === 'COLLECTED'
                        ? 'Nie masz jeszcze żadnych kart z tego setu.'
                        : 'Brak kart w tym secie w lokalnej bazie.'}
                    </div>
                  ) : (
                    <div className={detailCardsGridCols === 2 ? 'grid-2' : 'grid-3'}>
                      {filteredDetailCards.map((item) => {
                        const c = item.card;
                        const rarityRaw = normalizedRarityBucket(c);
                        const rarityDisplay = rarityRaw !== 'Other' && rarityRaw !== 'Unknown' ? rarityRaw : '—';
                        const pricePln = effectiveUnitPricePlnWithFallback(
                          c,
                          'NORMAL',
                          eurPlnRate,
                          item.variantCards,
                          priceType
                        ).pricePln;
                        return (
                          <button
                            key={c.cardId}
                            type="button"
                            className={`set-checklist-tile ${item.isOwned ? 'owned' : ''}`}
                            onClick={() => handleOpenCard(c, item.variantCards)}
                          >
                            <CardArtwork card={c} dim={!item.isOwned}>
                              {item.hasMultiplePrints && (
                                <ArtworkPillBadge
                                  text={`${item.variantCards.length} war.`}
                                  bg="rgba(0,0,0,0.65)"
                                  color="#FFFFFF"
                                  position="top-start"
                                />
                              )}
                              <ArtworkPillBadge
                                text={item.isOwned ? `×${item.ownedQuantity}` : 'Brak'}
                                bg={item.isOwned ? 'rgba(52, 211, 153, 0.92)' : 'rgba(0, 0, 0, 0.62)'}
                                color={item.isOwned ? 'var(--obsidian-bg)' : 'rgba(255,255,255,0.85)'}
                                position="top-end"
                              />
                            </CardArtwork>
                            <span
                              className="ellipsis-1"
                              style={{ fontSize: 12, fontWeight: 500, color: item.isOwned ? 'var(--text-primary)' : 'var(--text-secondary)' }}
                            >
                              {c.name}
                            </span>
                            <span
                              className="tnum ellipsis-1"
                              style={{ fontSize: 10, color: item.isOwned ? 'var(--cyan-accent)' : 'var(--text-muted)' }}
                            >
                              {c.displayNumber}
                            </span>
                            <span className="ellipsis-1" style={{ fontSize: 9, lineHeight: '12px', color: 'var(--text-muted)' }}>
                              {rarityDisplay}
                            </span>
                            <span
                              className="tnum ellipsis-1"
                              style={{
                                fontSize: 10,
                                fontWeight: pricePln !== null ? 600 : 400,
                                color: pricePln !== null ? 'var(--profit-emerald)' : 'var(--text-muted)',
                              }}
                            >
                              {pricePln !== null ? formatPln(pricePln) : '—'}
                            </span>
                          </button>
                        );
                      })}
                    </div>
                  )
                ) : filteredDetailSealed.length === 0 ? (
                  <div style={{ padding: '72px 16px', textAlign: 'center', fontSize: 14, color: 'var(--text-secondary)' }}>
                    {trimmedQuery
                      ? 'Brak produktów pasujących do wyszukiwania.'
                      : 'Brak produktów w tym secie w lokalnej bazie.'}
                  </div>
                ) : (
                  <div className="grid-2">
                    {filteredDetailSealed.map((sealed) => {
                      const ownedQty = ownedBySealedId.get(sealed.sealedId)?.totalQuantity ?? 0;
                      const isOwned = ownedQty > 0;
                      const pricePln = sealedEffectiveUnitPricePln(sealed, eurPlnRate, priceType);
                      return (
                        <button
                          key={sealed.sealedId}
                          type="button"
                          className={`set-sealed-tile ${isOwned ? 'owned' : ''}`}
                          onClick={() => setInspectedSealed(sealed)}
                        >
                          <SealedArtwork sealed={sealed}>
                            <ArtworkPillBadge
                              text={isOwned ? `×${ownedQty}` : 'Brak'}
                              bg={isOwned ? 'rgba(52, 211, 153, 0.92)' : 'rgba(0,0,0,0.62)'}
                              color={isOwned ? 'var(--obsidian-bg)' : 'rgba(255,255,255,0.85)'}
                              position="top-end"
                            />
                          </SealedArtwork>
                          <span
                            className="ellipsis-2"
                            style={{ fontSize: 12, lineHeight: '16px', minHeight: 32, fontWeight: 500, color: 'var(--text-primary)' }}
                          >
                            {sealed.name}
                          </span>
                          <div style={{ display: 'flex', justifyContent: 'space-between', alignItems: 'center', gap: 4 }}>
                            <span className="tnum ellipsis-1" style={{ fontSize: 11, fontWeight: 600, color: 'var(--cyan-accent)' }}>
                              {sealed.setCode}
                            </span>
                            <span
                              className="tnum"
                              style={{
                                fontSize: pricePln !== null ? 11 : 9,
                                fontWeight: pricePln !== null ? 600 : 400,
                                color: pricePln !== null ? 'var(--profit-emerald)' : 'var(--text-muted)',
                              }}
                            >
                              {pricePln !== null ? formatPln(pricePln) : 'PRODUKT'}
                            </span>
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

      {inspectedCard && (
        <SetCardDetailSheet
          card={inspectedCard}
          variantCards={inspectedVariantCards}
          ownedGroup={inspectedOwnedGroup}
          eurPlnRate={eurPlnRate}
          priceType={priceType}
          showLanguageRow={showMultiLangUi || getCardLanguage(inspectedCard) !== singleActiveLang}
          onDismiss={() => setInspectedCard(null)}
          onConfirmAdd={(c, v, cond, qty, price) => {
            void repository.addCardToCollection({ card: c, variant: v, condition: cond, quantity: qty, purchasePricePln: price });
          }}
          onConfirmEdit={(entryId, v, cond, qty, price) => {
            void repository.updateCollectionEntry({ entryId, variant: v, condition: cond, quantity: qty, purchasePricePln: price });
          }}
          onSetManualPrice={(cardId, p) => {
            void repository.setManualCardPricePln(cardId, p);
          }}
          onDeleteEntry={(entryId) => {
            void repository.deleteCollectionEntry(entryId);
          }}
          onToast={onToast}
        />
      )}

      {inspectedSealed && (
        <SetSealedDetailSheet
          sealed={inspectedSealed}
          ownedGroup={inspectedSealedOwnedGroup}
          eurPlnRate={eurPlnRate}
          priceType={priceType}
          showLanguageRow={showMultiLangUi || getSealedLanguage(inspectedSealed) !== singleActiveLang}
          onDismiss={() => setInspectedSealed(null)}
          onConfirmAdd={(cond, qty, price) => {
            void repository.addSealedToCollection({ sealed: inspectedSealed, condition: cond, quantity: qty, purchasePricePln: price });
          }}
          onConfirmEdit={(entryId, cond, qty, price) => {
            void repository.updateSealedCollectionEntry({ entryId, condition: cond, quantity: qty, purchasePricePln: price });
          }}
          onSetManualPrice={(sealedId, p) => {
            void repository.setManualSealedPricePln(sealedId, p);
          }}
          onDeleteEntry={(entryId) => {
            void repository.deleteSealedCollectionEntry(entryId);
          }}
          onToast={onToast}
        />
      )}
    </div>
  );
};

// 1:1 Android SetOverviewRow (NO progress bar rendered!)
const SetOverviewRow: React.FC<{ item: SetProgressItem; onClick: () => void }> = ({ item, onClick }) => (
  <button
    type="button"
    className={`set-overview-tile ${item.isCompleted ? 'completed' : ''}`}
    onClick={onClick}
  >
    <div style={{ width: '100%', display: 'flex', justifyContent: 'center' }}>
      <SetIconBadge set={item.set} width={100} height={50} />
    </div>
    <div
      style={{
        width: '100%',
        minHeight: 40,
        display: 'flex',
        alignItems: 'center',
        gap: 8,
      }}
    >
      <span
        className="ellipsis-2"
        style={{
          flex: 1,
          fontSize: 13.5,
          lineHeight: '18px',
          fontWeight: 600,
          color: 'var(--text-primary)',
        }}
      >
        {item.set.name}
      </span>
      {item.targetCount > 0 && (
        <span
          className="tnum"
          style={{
            borderRadius: 'var(--r-pill)',
            background: item.isCompleted ? 'rgba(52, 211, 153, 0.2)' : 'rgba(255, 255, 255, 0.1)',
            color: item.isCompleted ? 'var(--profit-emerald)' : 'var(--text-primary)',
            padding: '3px 8px',
            fontSize: 11,
            fontWeight: 600,
            flexShrink: 0,
          }}
        >
          {item.progressPercent}%
        </span>
      )}
    </div>
  </button>
);
