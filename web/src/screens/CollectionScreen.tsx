// 1:1 port of Android CollectionScreen (no unused PortfolioSummaryCard!)

import React, { useEffect, useMemo, useRef, useState } from 'react';
import {
  CARD_LANGUAGE_META,
  CardCatalogEntity,
  CardLanguage,
  cardLanguageBadgeLabel,
  effectiveUnitPricePln,
  getCardLanguage,
  getSealedLanguage,
  GroupedCollectionCard,
  GroupedCollectionSealed,
  normalizedRarityBucket,
  parseCardVariant,
  parsePriceType,
  rarityDisplayPriority,
  sealedEffectiveUnitPricePln,
  sealedLanguageBadgeLabel,
} from '../domain/models';
import { repository, VaultStateSnapshot } from '../data/repository';
import {
  COLLECTION_CARDS_SORT_OPTIONS,
  COLLECTION_LANGUAGE_LABEL,
  COLLECTION_SEALED_SORT_OPTIONS,
  CollectionCardsFilter,
  CollectionCardsSort,
  CollectionContentTab,
  CollectionLanguageFilter,
  CollectionSealedSort,
  parseCollectionCardsSort,
  parseCollectionSealedSort,
} from '../types/sortOptions';
import { compareByNumber, compareByPriceAsc, compareByPriceDesc, compareByRarityAsc, compareByRarityDesc } from '../utils/cardSort';
import { formatPln } from '../utils/formatters';
import { AddCustomCardSheet } from '../components/AddCustomCardSheet';
import { SetCardDetailSheet, SetSealedDetailSheet } from '../components/CardDetailSheet';
import {
  ArtworkPillBadge,
  LiquidDropdownButton,
  LiquidSegmentedControl,
  SettingsIconButton,
  SoftPillChip,
} from '../components/Controls';
import { CardArtwork, SealedArtwork } from '../components/MediaImage';
import { ExpandLessIcon, ExpandMoreIcon, SearchIcon } from '../components/VaultIcons';

export interface CollectionScreenProps {
  vault: VaultStateSnapshot;
  resetTrigger: number;
  openAddCustomTrigger: number;
  externalSearchQuery: string;
  onScrollCollapsedChanged: (collapsed: boolean) => void;
  onNavigateToSearch: () => void;
  onNavigateToSettings: () => void;
  onCustomItemEditorOpenChanged: (open: boolean) => void;
  onToast: (msg: string) => void;
}

export const CollectionScreen: React.FC<CollectionScreenProps> = ({
  vault,
  resetTrigger,
  openAddCustomTrigger,
  externalSearchQuery,
  onScrollCollapsedChanged,
  onNavigateToSearch,
  onNavigateToSettings,
  onCustomItemEditorOpenChanged,
  onToast,
}) => {
  const scrollRef = useRef<HTMLDivElement>(null);
  const lastScrollTopRef = useRef(0);
  const pinchStartDistRef = useRef<number | null>(null);

  const defaultCardsSort = parseCollectionCardsSort(vault.prefs.defaultCollectionSort);
  const defaultSealedSort = parseCollectionSealedSort(vault.prefs.defaultCollectionSealedSort);
  const priceType = parsePriceType(vault.prefs.priceMetricMode);

  const [selectedTab, setSelectedTab] = useState<CollectionContentTab>('CARDS');
  const [languageFilter, setLanguageFilter] = useState<CollectionLanguageFilter>('ALL');
  const [cardsFilter, setCardsFilter] = useState<CollectionCardsFilter>({ kind: 'ALL', label: 'Wszystkie' });
  const [cardsSort, setCardsSort] = useState<CollectionCardsSort>(defaultCardsSort);
  const [sealedSort, setSealedSort] = useState<CollectionSealedSort>(defaultSealedSort);
  const [filtersExpanded, setFiltersExpanded] = useState(false);
  const [cardsGridCols, setCardsGridCols] = useState<2 | 3>(3);

  const [selectedCardId, setSelectedCardId] = useState<string | null>(null);
  const [selectedSealedId, setSelectedSealedId] = useState<string | null>(null);
  const [showAddCustom, setShowAddCustom] = useState(false);
  const [editingCustomCard, setEditingCustomCard] = useState<CardCatalogEntity | null>(null);
  const [editingCustomSealed, setEditingCustomSealed] = useState<GroupedCollectionSealed['sealed'] | null>(null);

  // Sync defaults when prefs change
  useEffect(() => {
    setCardsSort(defaultCardsSort);
  }, [defaultCardsSort]);
  useEffect(() => {
    setSealedSort(defaultSealedSort);
  }, [defaultSealedSort]);

  useEffect(() => {
    if (openAddCustomTrigger > 0) setShowAddCustom(true);
  }, [openAddCustomTrigger]);

  const isCustomEditorOpen = showAddCustom || Boolean(editingCustomCard) || Boolean(editingCustomSealed);
  useEffect(() => {
    onCustomItemEditorOpenChanged(isCustomEditorOpen);
    return () => onCustomItemEditorOpenChanged(false);
  }, [isCustomEditorOpen, onCustomItemEditorOpenChanged]);

  useEffect(() => {
    if (resetTrigger > 0) {
      setLanguageFilter('ALL');
      setCardsFilter({ kind: 'ALL', label: 'Wszystkie' });
      setCardsSort(defaultCardsSort);
      setSealedSort(defaultSealedSort);
      setFiltersExpanded(false);
      scrollRef.current?.scrollTo({ top: 0, behavior: 'smooth' });
    }
  }, [resetTrigger, defaultCardsSort, defaultSealedSort]);

  useEffect(() => {
    if (scrollRef.current && scrollRef.current.scrollTop > 0) {
      scrollRef.current.scrollTo({ top: 0 });
    }
  }, [externalSearchQuery]);

  const hasDatabaseData = vault.prefs.databaseImported || vault.sets.length > 0;
  const allCards = vault.groupedCollection;
  const allSealed = vault.groupedSealedCollection;
  const hasAnyCards = allCards.length > 0 || allSealed.length > 0;
  const hasBothCardsAndSealed = allCards.length > 0 && allSealed.length > 0;

  useEffect(() => {
    if (!hasBothCardsAndSealed && allCards.length === 0 && allSealed.length > 0) {
      setSelectedTab('SEALED');
    } else if (!hasBothCardsAndSealed && allSealed.length === 0 && allCards.length > 0) {
      setSelectedTab('CARDS');
    }
  }, [hasBothCardsAndSealed, allCards.length, allSealed.length]);

  useEffect(() => {
    if (selectedTab === 'SEALED' && filtersExpanded) setFiltersExpanded(false);
  }, [selectedTab, filtersExpanded]);

  const availableLanguages = useMemo<CardLanguage[]>(() => {
    const langs = new Set<CardLanguage>();
    for (const g of allCards) langs.add(getCardLanguage(g.card));
    for (const g of allSealed) langs.add(getSealedLanguage(g.sealed));
    return (['ENGLISH', 'JAPANESE', 'CHINESE'] as CardLanguage[]).filter((l) => langs.has(l));
  }, [allCards, allSealed]);

  const visibleLangFilters = useMemo<CollectionLanguageFilter[]>(() => {
    const list: CollectionLanguageFilter[] = ['ALL'];
    if (availableLanguages.includes('ENGLISH')) list.push('EN');
    if (availableLanguages.includes('JAPANESE')) list.push('JA');
    if (availableLanguages.includes('CHINESE')) list.push('ZH');
    return list;
  }, [availableLanguages]);

  useEffect(() => {
    if (languageFilter !== 'ALL' && !visibleLangFilters.includes(languageFilter)) {
      setLanguageFilter('ALL');
    }
  }, [languageFilter, visibleLangFilters]);

  const availableFilters = useMemo<CollectionCardsFilter[]>(() => {
    const list: CollectionCardsFilter[] = [{ kind: 'ALL', label: 'Wszystkie' }];
    if (allCards.some((g) => g.totalQuantity > 1)) {
      list.push({ kind: 'DUPLICATES', label: 'Duplikaty' });
    }
    const rarities = [...new Set(allCards.map((g) => normalizedRarityBucket(g.card)))].sort(
      (a, b) => rarityDisplayPriority(a, vault.prefs.customRarityOrder) - rarityDisplayPriority(b, vault.prefs.customRarityOrder) || a.localeCompare(b)
    );
    for (const r of rarities) {
      list.push({ kind: 'RARITY', rarityName: r, label: r });
    }
    return list;
  }, [allCards, vault.prefs.customRarityOrder]);

  const trimmedSearch = externalSearchQuery.trim();
  const searchLower = trimmedSearch.toLowerCase();

  const matchesLang = (lang: CardLanguage): boolean => {
    if (languageFilter === 'ALL') return true;
    if (languageFilter === 'EN') return lang === 'ENGLISH';
    if (languageFilter === 'JA') return lang === 'JAPANESE';
    return lang === 'CHINESE';
  };

  const filteredCards = useMemo<GroupedCollectionCard[]>(() => {
    const list = allCards.filter((g) => {
      if (!matchesLang(getCardLanguage(g.card))) return false;
      if (cardsFilter.kind === 'DUPLICATES' && g.totalQuantity <= 1) return false;
      if (cardsFilter.kind === 'RARITY' && normalizedRarityBucket(g.card) !== cardsFilter.rarityName) return false;
      if (searchLower) {
        const c = g.card;
        const hit =
          c.name.toLowerCase().includes(searchLower) ||
          c.setName.toLowerCase().includes(searchLower) ||
          c.displayNumber.toLowerCase().includes(searchLower) ||
          c.localId.toLowerCase().includes(searchLower) ||
          normalizedRarityBucket(c).toLowerCase().includes(searchLower);
        if (!hit) return false;
      }
      return true;
    });

    const eurPlnRate = vault.portfolioSummary.eurPlnRate;
    const customOrder = vault.prefs.customRarityOrder;
    return [...list].sort((a, b) => {
      switch (cardsSort) {
        case 'PRICE_DESC':
          return compareByPriceDesc(a.card, b.card, eurPlnRate, [], [], priceType);
        case 'PRICE_ASC':
          return compareByPriceAsc(a.card, b.card, eurPlnRate, [], [], priceType);
        case 'RARITY_DESC':
          return compareByRarityDesc(a.card, b.card, customOrder);
        case 'RARITY_ASC':
          return compareByRarityAsc(a.card, b.card, customOrder);
        case 'NUMBER':
          return compareByNumber(a.card, b.card);
        case 'DEFAULT':
        default:
          return b.latestAddedAt - a.latestAddedAt;
      }
    });
  }, [allCards, languageFilter, cardsFilter, searchLower, cardsSort, vault.portfolioSummary.eurPlnRate, vault.prefs.customRarityOrder, priceType]);

  const filteredSealed = useMemo<GroupedCollectionSealed[]>(() => {
    const list = allSealed.filter((g) => {
      if (!matchesLang(getSealedLanguage(g.sealed))) return false;
      if (searchLower) {
        const s = g.sealed;
        if (
          !s.name.toLowerCase().includes(searchLower) &&
          !s.setName.toLowerCase().includes(searchLower) &&
          !s.setCode.toLowerCase().includes(searchLower)
        ) {
          return false;
        }
      }
      return true;
    });

    const eurPlnRate = vault.portfolioSummary.eurPlnRate;
    return [...list].sort((a, b) => {
      if (sealedSort === 'PRICE_DESC' || sealedSort === 'PRICE_ASC') {
        const pa = sealedEffectiveUnitPricePln(a.sealed, eurPlnRate, priceType);
        const pb = sealedEffectiveUnitPricePln(b.sealed, eurPlnRate, priceType);
        if (pa === null && pb === null) return b.latestAddedAt - a.latestAddedAt;
        if (pa === null) return 1;
        if (pb === null) return -1;
        return sealedSort === 'PRICE_DESC' ? pb - pa : pa - pb;
      }
      return b.latestAddedAt - a.latestAddedAt;
    });
  }, [allSealed, languageFilter, searchLower, sealedSort, vault.portfolioSummary.eurPlnRate, priceType]);

  const handleScroll = (e: React.UIEvent<HTMLDivElement>) => {
    const top = e.currentTarget.scrollTop;
    const prev = lastScrollTopRef.current;
    if (top <= 48) {
      onScrollCollapsedChanged(false);
    } else if (top - prev > 12) {
      onScrollCollapsedChanged(true);
    } else if (prev - top > 12) {
      onScrollCollapsedChanged(false);
    }
    lastScrollTopRef.current = top;
  };

  // Pinch-to-toggle 2 <-> 3 columns (touch) + Ctrl+wheel (PC)
  const handleTouchStart = (e: React.TouchEvent<HTMLDivElement>) => {
    if (selectedTab !== 'CARDS' || e.touches.length !== 2) return;
    const dx = e.touches[0].clientX - e.touches[1].clientX;
    const dy = e.touches[0].clientY - e.touches[1].clientY;
    pinchStartDistRef.current = Math.hypot(dx, dy);
  };
  const handleTouchMove = (e: React.TouchEvent<HTMLDivElement>) => {
    if (selectedTab !== 'CARDS' || e.touches.length !== 2 || pinchStartDistRef.current === null) return;
    const dx = e.touches[0].clientX - e.touches[1].clientX;
    const dy = e.touches[0].clientY - e.touches[1].clientY;
    const dist = Math.hypot(dx, dy);
    const ratio = dist / Math.max(1, pinchStartDistRef.current);
    if (ratio > 1.24 && cardsGridCols !== 2) {
      setCardsGridCols(2);
      pinchStartDistRef.current = dist;
    } else if (ratio < 0.78 && cardsGridCols !== 3) {
      setCardsGridCols(3);
      pinchStartDistRef.current = dist;
    }
  };
  const handleTouchEnd = () => {
    pinchStartDistRef.current = null;
  };
  const handleWheel = (e: React.WheelEvent<HTMLDivElement>) => {
    if (selectedTab !== 'CARDS' || !e.ctrlKey) return;
    e.preventDefault();
    if (e.deltaY < 0 && cardsGridCols !== 2) setCardsGridCols(2);
    else if (e.deltaY > 0 && cardsGridCols !== 3) setCardsGridCols(3);
  };

  const isSealedTab = selectedTab === 'SEALED';
  const filtersEnabled = !isSealedTab;
  const effectiveExpanded = filtersExpanded && filtersEnabled;
  const hasActiveFilter =
    (availableLanguages.length > 1 && languageFilter !== 'ALL') ||
    (!isSealedTab && cardsFilter.kind !== 'ALL');

  const filterSummary = [
    'Filtry',
    ...(availableLanguages.length > 1 && languageFilter !== 'ALL' ? [COLLECTION_LANGUAGE_LABEL[languageFilter]] : []),
    ...(!isSealedTab && cardsFilter.kind !== 'ALL' ? [cardsFilter.label] : []),
  ].join(' · ');

  const isCustomSort = isSealedTab ? sealedSort !== defaultSealedSort : cardsSort !== defaultCardsSort;
  const sortLabel = !isCustomSort
    ? 'Sortuj'
    : isSealedTab
    ? COLLECTION_SEALED_SORT_OPTIONS.find((o) => o.value === sealedSort)?.shortLabel ?? 'Sortuj'
    : COLLECTION_CARDS_SORT_OPTIONS.find((o) => o.value === cardsSort)?.shortLabel ?? 'Sortuj';

  const showMultiLangUi = availableLanguages.length > 1;
  const singleActiveLang = availableLanguages.length === 1 ? availableLanguages[0] : null;
  const eurPlnRate = vault.portfolioSummary.eurPlnRate;

  const selectedGroup = selectedCardId ? allCards.find((g) => g.card.cardId === selectedCardId) ?? null : null;
  const selectedSealedGroup = selectedSealedId ? allSealed.find((g) => g.sealed.sealedId === selectedSealedId) ?? null : null;

  if (!vault.ready) {
    return <div className="screen-container" />;
  }

  return (
    <div className="screen-container">
      {!hasAnyCards ? (
        <>
          <div className="vault-header" style={{ paddingLeft: 16, paddingRight: 16, position: 'absolute', top: 0, left: '50%', transform: 'translateX(-50%)', zIndex: 10 }}>
            <div className="vault-header-row">
              <h1 className="vault-header-title">PokéVault</h1>
              <SettingsIconButton onClick={onNavigateToSettings} />
            </div>
          </div>

          <div
            className="screen-inner"
            style={{
              display: 'flex',
              flexDirection: 'column',
              alignItems: 'center',
              justifyContent: 'center',
              paddingLeft: 24,
              paddingRight: 24,
              paddingBottom: 'calc(104px + var(--safe-bottom))',
            }}
          >
            {!hasDatabaseData ? (
              <div style={{ display: 'flex', flexDirection: 'column', alignItems: 'center', gap: 16, textAlign: 'center' }}>
                <h2 style={{ margin: 0, fontSize: 20, fontWeight: 600, color: 'var(--text-primary)' }}>
                  Pobierz moduły kart
                </h2>
                <button
                  type="button"
                  onClick={onNavigateToSettings}
                  style={{
                    height: 48,
                    padding: '0 24px',
                    borderRadius: 12,
                    background: 'var(--text-primary)',
                    color: 'var(--obsidian-bg)',
                    fontSize: 13,
                    fontWeight: 600,
                  }}
                >
                  Przejdź do ustawień
                </button>
              </div>
            ) : (
              <div style={{ width: '100%', display: 'flex', flexDirection: 'column', alignItems: 'center' }}>
                <div
                  style={{
                    width: '100%',
                    height: 204,
                    borderRadius: 20,
                    background: 'linear-gradient(180deg, var(--vault-surface-elevated) 0%, var(--vault-surface) 100%)',
                    padding: '18px 20px',
                    display: 'flex',
                    alignItems: 'center',
                    justifyContent: 'center',
                  }}
                >
                  {vault.emptySpotlightCard ? (
                    <div style={{ display: 'flex', alignItems: 'center', gap: 18, maxWidth: 360, height: '100%' }}>
                      <div style={{ height: '100%', aspectRatio: '2.5 / 3.5', flexShrink: 0 }}>
                        <CardArtwork card={vault.emptySpotlightCard} highRes style={{ height: '100%', width: 'auto' }} />
                      </div>
                      <div style={{ display: 'flex', flexDirection: 'column', gap: 6, minWidth: 110, maxWidth: 185, textAlign: 'left' }}>
                        <span className="ellipsis-2" style={{ fontSize: 16, fontWeight: 600, lineHeight: '20px', color: 'var(--text-primary)' }}>
                          {vault.emptySpotlightCard.name}
                        </span>
                        <span className="tnum ellipsis-1" style={{ fontSize: 13, color: 'var(--cyan-accent)' }}>
                          {vault.emptySpotlightCard.displayNumber}
                        </span>
                        <span className="ellipsis-1" style={{ fontSize: 12, color: 'var(--text-secondary)' }}>
                          {normalizedRarityBucket(vault.emptySpotlightCard)}
                        </span>
                      </div>
                    </div>
                  ) : (
                    <span className="vault-spinner" style={{ width: 22, height: 22, color: 'var(--text-muted)' }} />
                  )}
                </div>

                <h2 style={{ margin: '22px 0 0', fontSize: 20, fontWeight: 600, color: 'var(--text-primary)', textAlign: 'center' }}>
                  Twój skarbiec jest pusty
                </h2>
                <p style={{ margin: '8px 0 0', fontSize: 14, color: 'var(--text-secondary)', textAlign: 'center' }}>
                  Dodaj pierwszą kartę Pokémon w zakładce sety.
                </p>

                <button
                  type="button"
                  onClick={onNavigateToSearch}
                  style={{
                    marginTop: 24,
                    width: '100%',
                    height: 48,
                    borderRadius: 12,
                    background: 'var(--text-primary)',
                    color: 'var(--obsidian-bg)',
                    fontSize: 13,
                    fontWeight: 600,
                    display: 'flex',
                    alignItems: 'center',
                    justifyContent: 'center',
                    gap: 6,
                  }}
                >
                  <SearchIcon size={16} />
                  <span>Szukaj</span>
                </button>
              </div>
            )}
          </div>
        </>
      ) : (
        <div
          ref={scrollRef}
          className="vault-scroll"
          style={{ width: '100%', height: '100%', display: 'block' }}
          onScroll={handleScroll}
          onTouchStart={handleTouchStart}
          onTouchMove={handleTouchMove}
          onTouchEnd={handleTouchEnd}
          onWheel={handleWheel}
        >
          <div className="screen-inner" style={{ height: 'auto', minHeight: '100%' }}>
            {/* Header sits inside scroll flow just like Android LazyVerticalGrid item */}
            <div className="vault-header" style={{ marginBottom: 10 }}>
              <div className="vault-header-row">
                <h1 className="vault-header-title">PokéVault</h1>
                <SettingsIconButton onClick={onNavigateToSettings} />
              </div>

              {hasBothCardsAndSealed && (
                <LiquidSegmentedControl
                  options={[
                    `Karty (${vault.portfolioSummary.totalCopies})`,
                    `Produkty (${vault.portfolioSummary.sealedCopies})`,
                  ]}
                  selectedIndex={isSealedTab ? 1 : 0}
                  onSelect={(i) => setSelectedTab(i === 1 ? 'SEALED' : 'CARDS')}
                  height={38}
                />
              )}

              <div className="filter-sort-row">
                <button
                  type="button"
                  disabled={!filtersEnabled}
                  className={`pill-control-btn expand ${filtersEnabled && (hasActiveFilter || effectiveExpanded) ? 'active' : ''}`}
                  onClick={() => setFiltersExpanded((v) => !v)}
                >
                  <span className="ellipsis-1">{filtersEnabled ? filterSummary : 'Filtry'}</span>
                  {effectiveExpanded ? (
                    <ExpandLessIcon size={18} style={{ color: 'var(--text-primary)' }} />
                  ) : (
                    <ExpandMoreIcon size={18} style={{ color: filtersEnabled && hasActiveFilter ? 'var(--text-primary)' : 'var(--text-secondary)' }} />
                  )}
                </button>

                {isSealedTab ? (
                  <LiquidDropdownButton<CollectionSealedSort>
                    value={sealedSort}
                    options={COLLECTION_SEALED_SORT_OPTIONS.map((o) => ({ value: o.value, label: o.label }))}
                    onChange={setSealedSort}
                    trigger={(_, toggle) => (
                      <button
                        type="button"
                        className={`pill-control-btn ${isCustomSort ? 'active' : ''}`}
                        onClick={toggle}
                      >
                        {sortLabel}
                      </button>
                    )}
                  />
                ) : (
                  <LiquidDropdownButton<CollectionCardsSort>
                    value={cardsSort}
                    options={COLLECTION_CARDS_SORT_OPTIONS.map((o) => ({ value: o.value, label: o.label }))}
                    onChange={setCardsSort}
                    trigger={(_, toggle) => (
                      <button
                        type="button"
                        className={`pill-control-btn ${isCustomSort ? 'active' : ''}`}
                        onClick={toggle}
                      >
                        {sortLabel}
                      </button>
                    )}
                  />
                )}
              </div>

              <div className={`filter-panel-collapse ${effectiveExpanded ? 'open' : ''}`}>
                <div className="filter-panel-inner">
                  <div className="floating-liquid-panel">
                    {availableLanguages.length > 1 && (
                      <div style={{ display: 'flex', flexDirection: 'column', gap: 6 }}>
                        <span style={{ fontSize: 11, color: 'var(--text-secondary)' }}>Język</span>
                        <div className="vault-scroll-x" style={{ display: 'flex', gap: 8 }}>
                          {visibleLangFilters.map((lf) => (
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
                      <span style={{ fontSize: 11, color: 'var(--text-secondary)' }}>Rzadkość</span>
                      <div className="vault-scroll-x" style={{ display: 'flex', gap: 8 }}>
                        {availableFilters.map((f) => {
                          const isSelected =
                            f.kind === cardsFilter.kind &&
                            (f.kind !== 'RARITY' || (cardsFilter.kind === 'RARITY' && f.rarityName === cardsFilter.rarityName));
                          return (
                            <SoftPillChip
                              key={f.kind === 'RARITY' ? `r_${f.rarityName}` : f.kind}
                              label={f.label}
                              selected={isSelected}
                              onClick={() => setCardsFilter(f)}
                            />
                          );
                        })}
                      </div>
                    </div>
                  </div>
                </div>
              </div>
            </div>

            {trimmedSearch && (
              <div style={{ fontSize: 12, color: 'var(--text-secondary)', marginBottom: 10 }}>
                Wyniki wyszukiwania dla: „{trimmedSearch}”
              </div>
            )}

            {!isSealedTab ? (
              filteredCards.length === 0 ? (
                <div style={{ padding: '48px 16px', textAlign: 'center', fontSize: 14, color: 'var(--text-secondary)' }}>
                  Brak kart w kolekcji dla wybranego filtra.
                </div>
              ) : (
                <div
                  className={cardsGridCols === 2 ? 'grid-2' : 'grid-3'}
                  style={{ gap: '12px 10px' }}
                >
                  {filteredCards.map((grouped) => {
                    const hasReverse = grouped.entries.some((e) => parseCardVariant(e.item.variant) === 'REVERSE_HOLO');
                    const primaryVariant = grouped.entries[0] ? parseCardVariant(grouped.entries[0].item.variant) : 'NORMAL';
                    const pricePln = effectiveUnitPricePln(grouped.card, primaryVariant, eurPlnRate, priceType);
                    const langBadge = cardLanguageBadgeLabel(grouped.card);
                    const showLang = showMultiLangUi || getCardLanguage(grouped.card) !== singleActiveLang;

                    return (
                      <button
                        key={grouped.card.cardId}
                        type="button"
                        className="collection-card-item"
                        onClick={() => setSelectedCardId(grouped.card.cardId)}
                      >
                        <CardArtwork card={grouped.card}>
                          {showLang && langBadge && (
                            <ArtworkPillBadge text={langBadge} position="top-start" />
                          )}
                          {grouped.totalQuantity > 1 && (
                            <ArtworkPillBadge
                              text={`×${grouped.totalQuantity}`}
                              bg="rgba(52, 211, 153, 0.92)"
                              color="var(--obsidian-bg)"
                              position="top-end"
                            />
                          )}
                          {hasReverse && (
                            <ArtworkPillBadge
                              text="REV"
                              color="var(--reverse-holo-violet)"
                              position="bottom-start"
                            />
                          )}
                        </CardArtwork>
                        <div style={{ width: '100%', padding: '0 4px', display: 'flex', flexDirection: 'column', gap: 1 }}>
                          <span className="ellipsis-1" style={{ fontSize: 12, fontWeight: 500, color: 'var(--text-primary)' }}>
                            {grouped.card.name}
                          </span>
                          <span
                            className="tnum ellipsis-1"
                            style={{
                              fontSize: 11,
                              fontWeight: pricePln && pricePln > 0 ? 600 : 400,
                              color: pricePln && pricePln > 0 ? 'var(--profit-emerald)' : 'var(--text-muted)',
                            }}
                          >
                            {pricePln && pricePln > 0 ? formatPln(pricePln) : '—'}
                          </span>
                        </div>
                      </button>
                    );
                  })}
                </div>
              )
            ) : filteredSealed.length === 0 ? (
              <div style={{ padding: '48px 16px', textAlign: 'center', fontSize: 14, color: 'var(--text-secondary)' }}>
                Brak produktów w kolekcji dla wybranego języka.
              </div>
            ) : (
              <div className="grid-2-spacious">
                {filteredSealed.map((grouped) => {
                  const s = grouped.sealed;
                  const pricePln = sealedEffectiveUnitPricePln(s, eurPlnRate, priceType);
                  const langBadge = sealedLanguageBadgeLabel(s);
                  const showLang = showMultiLangUi || getSealedLanguage(s) !== singleActiveLang;

                  return (
                    <button
                      key={s.sealedId}
                      type="button"
                      className="collection-card-item"
                      onClick={() => setSelectedSealedId(s.sealedId)}
                    >
                      <SealedArtwork sealed={s}>
                        {showLang && langBadge && (
                          <ArtworkPillBadge text={langBadge} position="top-start" />
                        )}
                        {grouped.totalQuantity > 1 && (
                          <ArtworkPillBadge
                            text={`×${grouped.totalQuantity}`}
                            bg="rgba(52, 211, 153, 0.92)"
                            color="var(--obsidian-bg)"
                            position="top-end"
                          />
                        )}
                      </SealedArtwork>
                      <div style={{ width: '100%', padding: '0 4px', display: 'flex', flexDirection: 'column', gap: 1 }}>
                        <span className="ellipsis-1" style={{ fontSize: 12, fontWeight: 500, color: 'var(--text-primary)' }}>
                          {s.name}
                        </span>
                        <span
                          className="tnum ellipsis-1"
                          style={{
                            fontSize: 11,
                            fontWeight: pricePln && pricePln > 0 ? 600 : 400,
                            color: pricePln && pricePln > 0 ? 'var(--profit-emerald)' : 'var(--text-muted)',
                          }}
                        >
                          {pricePln && pricePln > 0 ? formatPln(pricePln) : '—'}
                        </span>
                      </div>
                    </button>
                  );
                })}
              </div>
            )}
          </div>
        </div>
      )}

      {selectedGroup && (
        <SetCardDetailSheet
          card={selectedGroup.card}
          ownedGroup={selectedGroup}
          eurPlnRate={eurPlnRate}
          priceType={priceType}
          showLanguageRow={showMultiLangUi || getCardLanguage(selectedGroup.card) !== singleActiveLang}
          onDismiss={() => setSelectedCardId(null)}
          onConfirmAdd={(c, v, cond, qty, price) => {
            void repository.addCardToCollection({ card: c, variant: v, condition: cond, quantity: qty, purchasePricePln: price });
          }}
          onConfirmEdit={(entryId, v, cond, qty, price) => {
            void repository.updateCollectionEntry({ entryId, variant: v, condition: cond, quantity: qty, purchasePricePln: price });
          }}
          onSetManualPrice={(cardId, p) => {
            void repository.setManualCardPricePln(cardId, p);
          }}
          onEditCustom={
            selectedGroup.card.cardId.startsWith('custom_')
              ? () => {
                  setEditingCustomCard(selectedGroup.card);
                  setSelectedCardId(null);
                }
              : undefined
          }
          onDeleteEntry={(entryId) => {
            void repository.deleteCollectionEntry(entryId);
          }}
          onToast={onToast}
        />
      )}

      {selectedSealedGroup && (
        <SetSealedDetailSheet
          sealed={selectedSealedGroup.sealed}
          ownedGroup={selectedSealedGroup}
          eurPlnRate={eurPlnRate}
          priceType={priceType}
          showLanguageRow={showMultiLangUi || getSealedLanguage(selectedSealedGroup.sealed) !== singleActiveLang}
          onDismiss={() => setSelectedSealedId(null)}
          onConfirmAdd={(cond, qty, price) => {
            void repository.addSealedToCollection({ sealed: selectedSealedGroup.sealed, condition: cond, quantity: qty, purchasePricePln: price });
          }}
          onConfirmEdit={(entryId, cond, qty, price) => {
            void repository.updateSealedCollectionEntry({ entryId, condition: cond, quantity: qty, purchasePricePln: price });
          }}
          onSetManualPrice={(sealedId, p) => {
            void repository.setManualSealedPricePln(sealedId, p);
          }}
          onEditCustom={
            selectedSealedGroup.sealed.sealedId.startsWith('custom_sealed_')
              ? () => {
                  setEditingCustomSealed(selectedSealedGroup.sealed);
                  setSelectedSealedId(null);
                }
              : undefined
          }
          onDeleteEntry={(entryId) => {
            void repository.deleteSealedCollectionEntry(entryId);
          }}
          onToast={onToast}
        />
      )}

      {isCustomEditorOpen && (
        <AddCustomCardSheet
          initialMode={selectedTab === 'SEALED' ? 'PRODUCT' : 'CARD'}
          editingCard={editingCustomCard}
          editingSealed={editingCustomSealed}
          onDismiss={() => {
            setShowAddCustom(false);
            setEditingCustomCard(null);
            setEditingCustomSealed(null);
          }}
          onNavigateToSettings={onNavigateToSettings}
          onConfirmCard={(params) => {
            const edit = editingCustomCard;
            setShowAddCustom(false);
            setEditingCustomCard(null);
            if (edit) {
              void repository
                .updateCustomCard({ existingCard: edit, ...params })
                .then(() => onToast('Zapisano zmiany w karcie'))
                .catch((e) => onToast(e instanceof Error ? e.message : 'Błąd zapisu karty'));
            } else {
              void repository
                .addCustomCardToCollection(params)
                .then(() => onToast('Dodano własną kartę'))
                .catch((e) => onToast(e instanceof Error ? e.message : 'Błąd dodawania karty'));
            }
          }}
          onConfirmProduct={(params) => {
            const edit = editingCustomSealed;
            setShowAddCustom(false);
            setEditingCustomSealed(null);
            if (edit) {
              void repository
                .updateCustomProduct({ existingSealed: edit, ...params })
                .then(() => onToast('Zapisano zmiany w produkcie'))
                .catch((e) => onToast(e instanceof Error ? e.message : 'Błąd zapisu produktu'));
            } else {
              void repository
                .addCustomProductToCollection(params)
                .then(() => onToast('Dodano własny produkt'))
                .catch((e) => onToast(e instanceof Error ? e.message : 'Błąd dodawania produktu'));
            }
          }}
        />
      )}
    </div>
  );
};
