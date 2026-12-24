// Dedicated Desktop Collection View (KPI strip + inline filters + Grid / Table mode)

import React, { useEffect, useMemo, useState } from 'react';
import {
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
import { VaultStateSnapshot } from '../data/repository';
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
import { ArtworkPillBadge, LiquidDropdownButton, LiquidSegmentedControl } from '../components/Controls';
import { CardArtwork, SealedArtwork } from '../components/MediaImage';
import { ExpandMoreIcon, GridViewIcon, ListIcon, SearchIcon } from '../components/VaultIcons';

export interface DesktopCollectionViewProps {
  vault: VaultStateSnapshot;
  searchQuery: string;
  selectedCardId: string | null;
  selectedSealedId: string | null;
  onSelectCard: (card: CardCatalogEntity) => void;
  onSelectSealed: (sealed: GroupedCollectionSealed['sealed']) => void;
  onNavigateToEras: () => void;
  onNavigateToSets: () => void;
}

export const DesktopCollectionView: React.FC<DesktopCollectionViewProps> = ({
  vault,
  searchQuery,
  selectedCardId,
  selectedSealedId,
  onSelectCard,
  onSelectSealed,
  onNavigateToEras,
  onNavigateToSets,
}) => {
  const defaultCardsSort = parseCollectionCardsSort(vault.prefs.defaultCollectionSort);
  const defaultSealedSort = parseCollectionSealedSort(vault.prefs.defaultCollectionSealedSort);
  const priceType = parsePriceType(vault.prefs.priceMetricMode);
  const eurPlnRate = vault.portfolioSummary.eurPlnRate;

  const [tab, setTab] = useState<CollectionContentTab>('CARDS');
  const [viewMode, setViewMode] = useState<'GRID' | 'TABLE'>('GRID');
  const [langFilter, setLangFilter] = useState<CollectionLanguageFilter>('ALL');
  const [cardsFilter, setCardsFilter] = useState<CollectionCardsFilter>({ kind: 'ALL', label: 'Wszystkie' });
  const [cardsSort, setCardsSort] = useState<CollectionCardsSort>(defaultCardsSort);
  const [sealedSort, setSealedSort] = useState<CollectionSealedSort>(defaultSealedSort);

  useEffect(() => setCardsSort(defaultCardsSort), [defaultCardsSort]);
  useEffect(() => setSealedSort(defaultSealedSort), [defaultSealedSort]);

  const hasDatabaseData = vault.prefs.databaseImported || vault.sets.length > 0;
  const allCards = vault.groupedCollection;
  const allSealed = vault.groupedSealedCollection;
  const hasAny = allCards.length > 0 || allSealed.length > 0;
  const hasBoth = allCards.length > 0 && allSealed.length > 0;

  useEffect(() => {
    if (!hasBoth && allCards.length === 0 && allSealed.length > 0) setTab('SEALED');
    else if (!hasBoth && allSealed.length === 0 && allCards.length > 0) setTab('CARDS');
  }, [hasBoth, allCards.length, allSealed.length]);

  const availableLanguages = useMemo<CardLanguage[]>(() => {
    const s = new Set<CardLanguage>();
    for (const g of allCards) s.add(getCardLanguage(g.card));
    for (const g of allSealed) s.add(getSealedLanguage(g.sealed));
    return (['ENGLISH', 'JAPANESE', 'CHINESE'] as CardLanguage[]).filter((l) => s.has(l));
  }, [allCards, allSealed]);

  const rarityFilters = useMemo<CollectionCardsFilter[]>(() => {
    const list: CollectionCardsFilter[] = [{ kind: 'ALL', label: 'Wszystkie' }];
    if (allCards.some((g) => g.totalQuantity > 1)) list.push({ kind: 'DUPLICATES', label: 'Duplikaty' });
    const rarities = [...new Set(allCards.map((g) => normalizedRarityBucket(g.card)))].sort(
      (a, b) => rarityDisplayPriority(a, vault.prefs.customRarityOrder) - rarityDisplayPriority(b, vault.prefs.customRarityOrder) || a.localeCompare(b)
    );
    for (const r of rarities) list.push({ kind: 'RARITY', rarityName: r, label: r });
    return list;
  }, [allCards, vault.prefs.customRarityOrder]);

  const qLower = searchQuery.trim().toLowerCase();
  const matchesLang = (lang: CardLanguage) =>
    langFilter === 'ALL' ||
    (langFilter === 'EN' && lang === 'ENGLISH') ||
    (langFilter === 'JA' && lang === 'JAPANESE') ||
    (langFilter === 'ZH' && lang === 'CHINESE');

  const filteredCards = useMemo<GroupedCollectionCard[]>(() => {
    const list = allCards.filter((g) => {
      if (!matchesLang(getCardLanguage(g.card))) return false;
      if (cardsFilter.kind === 'DUPLICATES' && g.totalQuantity <= 1) return false;
      if (cardsFilter.kind === 'RARITY' && normalizedRarityBucket(g.card) !== cardsFilter.rarityName) return false;
      if (qLower) {
        const c = g.card;
        if (
          !c.name.toLowerCase().includes(qLower) &&
          !c.setName.toLowerCase().includes(qLower) &&
          !c.displayNumber.toLowerCase().includes(qLower) &&
          !c.localId.toLowerCase().includes(qLower) &&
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
          return compareByPriceDesc(a.card, b.card, eurPlnRate, [], [], priceType);
        case 'PRICE_ASC':
          return compareByPriceAsc(a.card, b.card, eurPlnRate, [], [], priceType);
        case 'RARITY_DESC':
          return compareByRarityDesc(a.card, b.card, vault.prefs.customRarityOrder);
        case 'RARITY_ASC':
          return compareByRarityAsc(a.card, b.card, vault.prefs.customRarityOrder);
        case 'NUMBER':
          return compareByNumber(a.card, b.card);
        default:
          return b.latestAddedAt - a.latestAddedAt;
      }
    });
  }, [allCards, langFilter, cardsFilter, qLower, cardsSort, eurPlnRate, priceType, vault.prefs.customRarityOrder]);

  const filteredSealed = useMemo<GroupedCollectionSealed[]>(() => {
    const list = allSealed.filter((g) => {
      if (!matchesLang(getSealedLanguage(g.sealed))) return false;
      if (qLower) {
        const s = g.sealed;
        if (
          !s.name.toLowerCase().includes(qLower) &&
          !s.setName.toLowerCase().includes(qLower) &&
          !s.setCode.toLowerCase().includes(qLower)
        ) {
          return false;
        }
      }
      return true;
    });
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
  }, [allSealed, langFilter, qLower, sealedSort, eurPlnRate, priceType]);

  if (!vault.ready) return null;

  if (!hasAny) {
    return (
      <div className="pvd-container" style={{ minHeight: '72vh', alignItems: 'center', justifyContent: 'center' }}>
        {!hasDatabaseData ? (
          <div className="pvd-panel" style={{ maxWidth: 460, alignItems: 'center', textAlign: 'center', padding: '36px 32px' }}>
            <h2 style={{ margin: 0, fontSize: 22, fontWeight: 600 }}>Pobierz moduły kart</h2>
            <p style={{ margin: 0, fontSize: 14, color: 'var(--text-secondary)', lineHeight: '20px' }}>
              Zainstaluj wybrane ery z katalogu online lub zaimportuj lokalne archiwa .zip, aby rozpocząć budowanie kolekcji.
            </p>
            <button type="button" className="pvd-top-btn pvd-top-btn-primary" style={{ height: 42, padding: '0 22px', marginTop: 6 }} onClick={onNavigateToEras}>
              Otwórz katalogi kart
            </button>
          </div>
        ) : (
          <div className="pvd-panel" style={{ maxWidth: 680, width: '100%', flexDirection: 'row', alignItems: 'center', gap: 28, padding: '28px 32px' }}>
            <div style={{ width: 148, flexShrink: 0 }}>
              {vault.emptySpotlightCard ? (
                <CardArtwork card={vault.emptySpotlightCard} highRes />
              ) : (
                <div className="card-artwork" />
              )}
            </div>
            <div style={{ display: 'flex', flexDirection: 'column', gap: 10, minWidth: 0 }}>
              {vault.emptySpotlightCard && (
                <div style={{ display: 'flex', alignItems: 'center', gap: 8, fontSize: 12, color: 'var(--text-muted)' }}>
                  <span style={{ color: 'var(--text-secondary)', fontWeight: 600 }}>{vault.emptySpotlightCard.name}</span>
                  <span>·</span>
                  <span className="tnum">{vault.emptySpotlightCard.displayNumber}</span>
                </div>
              )}
              <h2 style={{ margin: 0, fontSize: 22, fontWeight: 600 }}>Twój skarbiec jest pusty</h2>
              <p style={{ margin: 0, fontSize: 14, color: 'var(--text-secondary)' }}>
                Dodaj pierwszą kartę Pokémon w zakładce Sety lub utwórz własną pozycję przyciskiem „Dodaj”.
              </p>
              <div style={{ marginTop: 6 }}>
                <button type="button" className="pvd-top-btn pvd-top-btn-primary" style={{ height: 40 }} onClick={onNavigateToSets}>
                  <SearchIcon size={16} />
                  <span>Przeglądaj sety</span>
                </button>
              </div>
            </div>
          </div>
        )}
      </div>
    );
  }

  const summary = vault.portfolioSummary;
  const showMultiLang = availableLanguages.length > 1;
  const isSealedTab = tab === 'SEALED';

  return (
    <div className="pvd-container">
      {/* Inline Desktop Filter / Sort / View Mode Bar */}
      <div className="pvd-toolbar">
        {hasBoth && (
          <div style={{ width: 250, flexShrink: 0 }}>
            <LiquidSegmentedControl
              options={[`Karty (${summary.totalCopies})`, `Produkty (${summary.sealedCopies})`]}
              selectedIndex={isSealedTab ? 1 : 0}
              onSelect={(i) => setTab(i === 1 ? 'SEALED' : 'CARDS')}
              height={34}
            />
          </div>
        )}

        {showMultiLang && (
          <div className="pvd-chip-group">
            {(['ALL', ...(availableLanguages.includes('ENGLISH') ? ['EN'] : []), ...(availableLanguages.includes('JAPANESE') ? ['JA'] : [])] as CollectionLanguageFilter[]).map((lf) => (
              <button
                key={lf}
                type="button"
                className={`pvd-chip ${langFilter === lf ? 'active' : ''}`}
                onClick={() => setLangFilter(lf)}
              >
                {COLLECTION_LANGUAGE_LABEL[lf]}
              </button>
            ))}
          </div>
        )}

        {!isSealedTab && (
          <div className="pvd-chip-group" style={{ flex: 1, minWidth: 0 }}>
            {rarityFilters.slice(0, 8).map((f) => {
              const active =
                f.kind === cardsFilter.kind &&
                (f.kind !== 'RARITY' || (cardsFilter.kind === 'RARITY' && f.rarityName === cardsFilter.rarityName));
              return (
                <button
                  key={f.kind === 'RARITY' ? f.rarityName : f.kind}
                  type="button"
                  className={`pvd-chip ${active ? 'active' : ''}`}
                  onClick={() => setCardsFilter(f)}
                >
                  {f.label}
                </button>
              );
            })}
          </div>
        )}

        <div style={{ display: 'flex', alignItems: 'center', gap: 8, marginLeft: 'auto' }}>
          {isSealedTab ? (
            <LiquidDropdownButton<CollectionSealedSort>
              value={sealedSort}
              options={COLLECTION_SEALED_SORT_OPTIONS.map((o) => ({ value: o.value, label: o.label }))}
              onChange={setSealedSort}
              showCheck
              trigger={(_, toggle) => (
                <button type="button" className="pvd-top-btn pvd-top-btn-ghost" style={{ height: 32, fontSize: 12 }} onClick={toggle}>
                  <span>{COLLECTION_SEALED_SORT_OPTIONS.find((o) => o.value === sealedSort)?.label}</span>
                  <ExpandMoreIcon size={16} />
                </button>
              )}
            />
          ) : (
            <LiquidDropdownButton<CollectionCardsSort>
              value={cardsSort}
              options={COLLECTION_CARDS_SORT_OPTIONS.map((o) => ({ value: o.value, label: o.label }))}
              onChange={setCardsSort}
              showCheck
              trigger={(_, toggle) => (
                <button type="button" className="pvd-top-btn pvd-top-btn-ghost" style={{ height: 32, fontSize: 12 }} onClick={toggle}>
                  <span>{COLLECTION_CARDS_SORT_OPTIONS.find((o) => o.value === cardsSort)?.label}</span>
                  <ExpandMoreIcon size={16} />
                </button>
              )}
            />
          )}

          <div className="pvd-view-toggle">
            <button type="button" className={viewMode === 'GRID' ? 'active' : ''} onClick={() => setViewMode('GRID')}>
              <GridViewIcon size={14} />
              <span>Siatka</span>
            </button>
            <button type="button" className={viewMode === 'TABLE' ? 'active' : ''} onClick={() => setViewMode('TABLE')}>
              <ListIcon size={14} />
              <span>Tabela</span>
            </button>
          </div>
        </div>
      </div>

      {/* Main Collection Content */}
      {!isSealedTab ? (
        filteredCards.length === 0 ? (
          <div style={{ padding: '64px 0', textAlign: 'center', color: 'var(--text-secondary)', fontSize: 14 }}>
            Brak kart w kolekcji dla wybranego filtra.
          </div>
        ) : viewMode === 'GRID' ? (
          <div className="pvd-card-grid">
            {filteredCards.map((grouped) => {
              const primaryVariant = grouped.entries[0] ? parseCardVariant(grouped.entries[0].item.variant) : 'NORMAL';
              const hasRev = grouped.entries.some((e) => parseCardVariant(e.item.variant) === 'REVERSE_HOLO');
              const pricePln = effectiveUnitPricePln(grouped.card, primaryVariant, eurPlnRate, priceType);
              const langBadge = cardLanguageBadgeLabel(grouped.card);
              const isSelected = selectedCardId === grouped.card.cardId;
              return (
                <button
                  key={grouped.card.cardId}
                  type="button"
                  className={`pvd-card-tile ${isSelected ? 'selected' : ''}`}
                  onClick={() => onSelectCard(grouped.card)}
                >
                  <CardArtwork card={grouped.card}>
                    {showMultiLang && langBadge && <ArtworkPillBadge text={langBadge} position="top-start" />}
                    {grouped.totalQuantity > 1 && (
                      <ArtworkPillBadge text={`×${grouped.totalQuantity}`} bg="rgba(52,211,153,0.92)" color="#000" position="top-end" />
                    )}
                    {hasRev && <ArtworkPillBadge text="REV" color="var(--reverse-holo-violet)" position="bottom-start" />}
                  </CardArtwork>
                  <div style={{ display: 'flex', flexDirection: 'column', gap: 2, padding: '0 2px', width: '100%' }}>
                    <span className="ellipsis-1" style={{ fontSize: 13, fontWeight: 600, color: 'var(--text-primary)' }}>
                      {grouped.card.name}
                    </span>
                    <span className="ellipsis-1" style={{ fontSize: 11, color: 'var(--text-muted)' }}>
                      {grouped.card.setName} · {grouped.card.displayNumber}
                    </span>
                    <span
                      className="tnum"
                      style={{
                        fontSize: 12.5,
                        fontWeight: pricePln && pricePln > 0 ? 600 : 400,
                        color: pricePln && pricePln > 0 ? 'var(--profit-emerald)' : 'var(--text-muted)',
                        marginTop: 2,
                      }}
                    >
                      {pricePln && pricePln > 0 ? formatPln(pricePln) : '—'}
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
                  <th>Nazwa</th>
                  <th>Set</th>
                  <th>Numer</th>
                  <th>Rzadkość</th>
                  <th>Język</th>
                  <th className="num">Ilość</th>
                  <th className="num">Cena szt.</th>
                  <th className="num">Łącznie</th>
                </tr>
              </thead>
              <tbody>
                {filteredCards.map((g) => {
                  const pv = g.entries[0] ? parseCardVariant(g.entries[0].item.variant) : 'NORMAL';
                  const unit = effectiveUnitPricePln(g.card, pv, eurPlnRate, priceType);
                  const total = unit !== null ? unit * g.totalQuantity : null;
                  return (
                    <tr
                      key={g.card.cardId}
                      className={selectedCardId === g.card.cardId ? 'selected' : ''}
                      onClick={() => onSelectCard(g.card)}
                    >
                      <td>
                        <div style={{ width: 32 }}>
                          <CardArtwork card={g.card} style={{ borderRadius: 4 }} />
                        </div>
                      </td>
                      <td style={{ fontWeight: 600 }}>{g.card.name}</td>
                      <td style={{ color: 'var(--text-secondary)' }}>{g.card.setName}</td>
                      <td className="tnum" style={{ color: 'var(--text-secondary)' }}>{g.card.displayNumber}</td>
                      <td style={{ color: 'var(--text-muted)' }}>{normalizedRarityBucket(g.card)}</td>
                      <td className="tnum" style={{ color: 'var(--text-secondary)' }}>{g.card.language.toUpperCase()}</td>
                      <td className="num tnum" style={{ fontWeight: 600 }}>×{g.totalQuantity}</td>
                      <td className="num tnum" style={{ color: unit ? 'var(--profit-emerald)' : 'var(--text-muted)' }}>
                        {unit ? formatPln(unit) : '—'}
                      </td>
                      <td className="num tnum" style={{ fontWeight: 600, color: total ? 'var(--profit-emerald)' : 'var(--text-muted)' }}>
                        {total ? formatPln(total) : '—'}
                      </td>
                    </tr>
                  );
                })}
              </tbody>
            </table>
          </div>
        )
      ) : filteredSealed.length === 0 ? (
        <div style={{ padding: '64px 0', textAlign: 'center', color: 'var(--text-secondary)', fontSize: 14 }}>
          Brak produktów w kolekcji dla wybranego filtra.
        </div>
      ) : viewMode === 'GRID' ? (
        <div className="pvd-sealed-grid">
          {filteredSealed.map((grouped) => {
            const s = grouped.sealed;
            const pricePln = sealedEffectiveUnitPricePln(s, eurPlnRate, priceType);
            const langBadge = sealedLanguageBadgeLabel(s);
            return (
              <button
                key={s.sealedId}
                type="button"
                className={`pvd-card-tile ${selectedSealedId === s.sealedId ? 'selected' : ''}`}
                onClick={() => onSelectSealed(s)}
              >
                <SealedArtwork sealed={s}>
                  {showMultiLang && langBadge && <ArtworkPillBadge text={langBadge} position="top-start" />}
                  {grouped.totalQuantity > 1 && (
                    <ArtworkPillBadge text={`×${grouped.totalQuantity}`} bg="rgba(52,211,153,0.92)" color="#000" position="top-end" />
                  )}
                </SealedArtwork>
                <div style={{ display: 'flex', flexDirection: 'column', gap: 2, padding: '0 2px' }}>
                  <span className="ellipsis-1" style={{ fontSize: 13, fontWeight: 600 }}>{s.name}</span>
                  <span className="ellipsis-1" style={{ fontSize: 11, color: 'var(--text-muted)' }}>{s.setName}</span>
                  <span className="tnum" style={{ fontSize: 12.5, fontWeight: 600, color: pricePln ? 'var(--profit-emerald)' : 'var(--text-muted)', marginTop: 2 }}>
                    {pricePln ? formatPln(pricePln) : '—'}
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
                <th>Nazwa</th>
                <th>Set</th>
                <th className="num">Ilość</th>
                <th className="num">Cena szt.</th>
                <th className="num">Łącznie</th>
              </tr>
            </thead>
            <tbody>
              {filteredSealed.map((g) => {
                const unit = sealedEffectiveUnitPricePln(g.sealed, eurPlnRate, priceType);
                const total = unit !== null ? unit * g.totalQuantity : null;
                return (
                  <tr
                    key={g.sealed.sealedId}
                    className={selectedSealedId === g.sealed.sealedId ? 'selected' : ''}
                    onClick={() => onSelectSealed(g.sealed)}
                  >
                    <td>
                      <div style={{ width: 34 }}>
                        <SealedArtwork sealed={g.sealed} style={{ borderRadius: 6 }} />
                      </div>
                    </td>
                    <td style={{ fontWeight: 600 }}>{g.sealed.name}</td>
                    <td style={{ color: 'var(--text-secondary)' }}>{g.sealed.setName}</td>
                    <td className="num tnum" style={{ fontWeight: 600 }}>×{g.totalQuantity}</td>
                    <td className="num tnum" style={{ color: unit ? 'var(--profit-emerald)' : 'var(--text-muted)' }}>
                      {unit ? formatPln(unit) : '—'}
                    </td>
                    <td className="num tnum" style={{ fontWeight: 600, color: total ? 'var(--profit-emerald)' : 'var(--text-muted)' }}>
                      {total ? formatPln(total) : '—'}
                    </td>
                  </tr>
                );
              })}
            </tbody>
          </table>
        </div>
      )}
    </div>
  );
};
