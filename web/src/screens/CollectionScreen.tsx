import React, { useMemo, useState } from 'react';
import type {
  CardCatalogEntity,
  CollectionCardsSort,
  CollectionSealedSort,
  GroupedCollectionCard,
  GroupedCollectionSealed,
  ItemPriceTrend,
  SealedProductEntity,
  VaultPrefs,
} from '../domain/types';
import {
  compareByTrendAsc,
  compareByTrendDesc,
  compareCardsByNumber,
  effectiveCardPricePln,
  effectiveSealedPricePln,
  languageShortBadge,
  normalizedRarityBucket,
  rarityDisplayPriority,
  trendKey,
} from '../domain/models';
import { formatInt, formatPrice, formatRate4Pln, formatTrendBadge } from '../utils/formatters';
import { MediaImage } from '../components/MediaImage';
import { IconCamera, IconPlus, IconSettings } from '../components/Icons';

interface CollectionScreenProps {
  groupedCards: GroupedCollectionCard[];
  groupedSealed: GroupedCollectionSealed[];
  prefs: VaultPrefs;
  trends: Map<string, ItemPriceTrend>;
  mediaVersion: number;
  hasCatalogData: boolean;
  onSelectCard: (card: CardCatalogEntity) => void;
  onSelectSealed: (sealed: SealedProductEntity) => void;
  onOpenAddCustom: () => void;
  onOpenScanner: () => void;
  onOpenSettings: () => void;
  onGoToSets: () => void;
  onOpenModules: () => void;
}

export const CollectionScreen: React.FC<CollectionScreenProps> = ({
  groupedCards,
  groupedSealed,
  prefs,
  trends,
  mediaVersion,
  hasCatalogData,
  onSelectCard,
  onSelectSealed,
  onOpenAddCustom,
  onOpenScanner,
  onOpenSettings,
  onGoToSets,
  onOpenModules,
}) => {
  const [tab, setTab] = useState<'CARDS' | 'SEALED'>('CARDS');
  const [langFilter, setLangFilter] = useState<string>('ALL');
  const [cardFilter, setCardFilter] = useState<string>('ALL');
  const [cardSort, setCardSort] = useState<CollectionCardsSort>(prefs.defaultCollectionSort);
  const [sealedSort, setSealedSort] = useState<CollectionSealedSort>(prefs.defaultCollectionSealedSort);

  const hasAny = groupedCards.length > 0 || groupedSealed.length > 0;
  const activeTab = groupedCards.length === 0 && groupedSealed.length > 0 ? 'SEALED' : tab;

  // Dynamic languages built from owned collection
  const availableLangs = useMemo(() => {
    const set = new Set<string>();
    for (const g of groupedCards) set.add(languageShortBadge(g.card.language));
    for (const g of groupedSealed) set.add(languageShortBadge(g.sealed.language));
    return [...set].sort();
  }, [groupedCards, groupedSealed]);

  const availableRarities = useMemo(() => {
    const set = new Set<string>();
    for (const g of groupedCards) set.add(normalizedRarityBucket(g.card.rarity));
    return [...set].sort((a, b) => {
      const pa = rarityDisplayPriority(a, prefs.customRarityOrder);
      const pb = rarityDisplayPriority(b, prefs.customRarityOrder);
      return pa !== pb ? pa - pb : a.localeCompare(b);
    });
  }, [groupedCards, prefs.customRarityOrder]);

  const cardPrice = (g: GroupedCollectionCard) => {
    let best = 0;
    for (const e of g.entries) {
      const p = effectiveCardPricePln(g.card, e.variant, prefs.eurPlnRate, prefs.priceMetricMode, prefs.usdPlnRate, prefs.priceSourceMode) ?? 0;
      if (p > best) best = p;
    }
    return best > 0 ? best : effectiveCardPricePln(g.card, 'NORMAL', prefs.eurPlnRate, prefs.priceMetricMode, prefs.usdPlnRate, prefs.priceSourceMode);
  };

  const cardTrend = (g: GroupedCollectionCard) => {
    const hasHolo = g.entries.some((e) => e.variant !== 'NORMAL');
    return (hasHolo ? trends.get(trendKey('card', g.card.cardId, true)) : undefined) ?? trends.get(trendKey('card', g.card.cardId, false));
  };

  const filteredCards = useMemo(() => {
    let list = groupedCards;
    if (langFilter !== 'ALL') {
      list = list.filter((g) => languageShortBadge(g.card.language) === langFilter);
    }
    if (cardFilter === 'DUPLICATES') {
      list = list.filter((g) => g.totalQuantity > 1);
    } else if (cardFilter !== 'ALL') {
      list = list.filter((g) => normalizedRarityBucket(g.card.rarity) === cardFilter);
    }
    const sorted = [...list];
    switch (cardSort) {
      case 'PRICE_DESC':
        sorted.sort((a, b) => (cardPrice(b) ?? -1) - (cardPrice(a) ?? -1));
        break;
      case 'PRICE_ASC':
        sorted.sort((a, b) => (cardPrice(a) ?? Number.MAX_SAFE_INTEGER) - (cardPrice(b) ?? Number.MAX_SAFE_INTEGER));
        break;
      case 'TREND_DESC':
        sorted.sort((a, b) => compareByTrendDesc(cardTrend(a), cardTrend(b), () => (cardPrice(b) ?? 0) - (cardPrice(a) ?? 0)));
        break;
      case 'TREND_ASC':
        sorted.sort((a, b) => compareByTrendAsc(cardTrend(a), cardTrend(b), () => (cardPrice(b) ?? 0) - (cardPrice(a) ?? 0)));
        break;
      case 'RARITY_DESC':
        sorted.sort((a, b) => {
          const d = rarityDisplayPriority(normalizedRarityBucket(a.card.rarity), prefs.customRarityOrder) -
            rarityDisplayPriority(normalizedRarityBucket(b.card.rarity), prefs.customRarityOrder);
          return d !== 0 ? d : compareCardsByNumber(a.card, b.card);
        });
        break;
      case 'RARITY_ASC':
        sorted.sort((a, b) => {
          const d = rarityDisplayPriority(normalizedRarityBucket(b.card.rarity), prefs.customRarityOrder) -
            rarityDisplayPriority(normalizedRarityBucket(a.card.rarity), prefs.customRarityOrder);
          return d !== 0 ? d : compareCardsByNumber(a.card, b.card);
        });
        break;
      case 'NUMBER':
        sorted.sort((a, b) => compareCardsByNumber(a.card, b.card));
        break;
      default:
        sorted.sort((a, b) => b.latestAddedAt - a.latestAddedAt);
    }
    return sorted;
  }, [groupedCards, langFilter, cardFilter, cardSort, prefs, trends]);

  const filteredSealed = useMemo(() => {
    let list = groupedSealed;
    if (langFilter !== 'ALL') {
      list = list.filter((g) => languageShortBadge(g.sealed.language) === langFilter);
    }
    const sealedPrice = (g: GroupedCollectionSealed) =>
      effectiveSealedPricePln(g.sealed, prefs.eurPlnRate, prefs.priceMetricMode, prefs.usdPlnRate, prefs.priceSourceMode);
    const sealedTrend = (g: GroupedCollectionSealed) => trends.get(trendKey('sealed', g.sealed.sealedId));

    const sorted = [...list];
    switch (sealedSort) {
      case 'PRICE_DESC':
        sorted.sort((a, b) => (sealedPrice(b) ?? -1) - (sealedPrice(a) ?? -1));
        break;
      case 'PRICE_ASC':
        sorted.sort((a, b) => (sealedPrice(a) ?? Number.MAX_SAFE_INTEGER) - (sealedPrice(b) ?? Number.MAX_SAFE_INTEGER));
        break;
      case 'TREND_DESC':
        sorted.sort((a, b) => compareByTrendDesc(sealedTrend(a), sealedTrend(b), () => (sealedPrice(b) ?? 0) - (sealedPrice(a) ?? 0)));
        break;
      case 'TREND_ASC':
        sorted.sort((a, b) => compareByTrendAsc(sealedTrend(a), sealedTrend(b), () => (sealedPrice(b) ?? 0) - (sealedPrice(a) ?? 0)));
        break;
      default:
        sorted.sort((a, b) => b.latestAddedAt - a.latestAddedAt);
    }
    return sorted;
  }, [groupedSealed, langFilter, sealedSort, prefs, trends]);

  const totalCardsQty = groupedCards.reduce((a, g) => a + g.totalQuantity, 0);
  const totalSealedQty = groupedSealed.reduce((a, g) => a + g.totalQuantity, 0);

  const kpiStats = useMemo(() => {
    let val = 0;
    let cost = 0;
    for (const g of groupedCards) {
      for (const e of g.entries) {
        const p = effectiveCardPricePln(g.card, e.variant, prefs.eurPlnRate, prefs.priceMetricMode, prefs.usdPlnRate, prefs.priceSourceMode) ?? 0;
        val += p * Math.max(1, e.quantity);
        cost += e.purchasePricePln * Math.max(1, e.quantity);
      }
    }
    for (const g of groupedSealed) {
      const p = effectiveSealedPricePln(g.sealed, prefs.eurPlnRate, prefs.priceMetricMode, prefs.usdPlnRate, prefs.priceSourceMode) ?? 0;
      val += p * Math.max(1, g.totalQuantity);
      for (const e of g.entries) cost += e.purchasePricePln * Math.max(1, e.quantity);
    }
    return { val, cost, profit: val - cost };
  }, [groupedCards, groupedSealed, prefs]);

  return (
    <div className="page-container">
      <header className="page-header">
        <h1 className="page-title">PokéVault</h1>
        <div className="header-actions">
          <button className="icon-circle-btn" onClick={onOpenScanner} title="Skaner kart" aria-label="Skaner kart">
            <IconCamera size={18} />
          </button>
          <button className="icon-circle-btn" onClick={onOpenAddCustom} title="Dodaj własną pozycję" aria-label="Dodaj">
            <IconPlus size={19} />
          </button>
          <button className="icon-circle-btn" onClick={onOpenSettings} title="Ustawienia" aria-label="Ustawienia">
            <IconSettings size={18} />
          </button>
        </div>
      </header>

      {hasAny && (
        <div className="desktop-kpi-strip">
          <div className="desktop-kpi-card">
            <span className="desktop-kpi-label">Wartość kolekcji</span>
            <span className="desktop-kpi-value tnum">{formatPrice(kpiStats.val)}</span>
            <span className="desktop-kpi-sub">
              {prefs.priceSourceMode === 'TCGPLAYER' ? 'TCGplayer' : 'Cardmarket'} · {prefs.priceMetricMode}
            </span>
          </div>
          <div className="desktop-kpi-card">
            <span className="desktop-kpi-label">Zysk całkowity</span>
            <span className={`desktop-kpi-value tnum ${kpiStats.profit > 0.005 ? 'profit-text' : kpiStats.profit < -0.005 ? 'loss-text' : ''}`}>
              {kpiStats.profit >= 0 ? '+' : ''}{formatPrice(kpiStats.profit)}
            </span>
            <span className="desktop-kpi-sub tnum">Koszt: {formatPrice(kpiStats.cost)}</span>
          </div>
          <div className="desktop-kpi-card">
            <span className="desktop-kpi-label">Karty / Produkty</span>
            <span className="desktop-kpi-value tnum">
              {formatInt(totalCardsQty)} / {formatInt(totalSealedQty)}
            </span>
            <span className="desktop-kpi-sub tnum">
              {formatInt(groupedCards.length)} unikalnych kart
            </span>
          </div>
          <div className="desktop-kpi-card">
            <span className="desktop-kpi-label">Kurs EUR/PLN</span>
            <span className="desktop-kpi-value tnum">{formatRate4Pln(prefs.eurPlnRate)}</span>
            <span className="desktop-kpi-sub tnum">USD: {formatRate4Pln(prefs.usdPlnRate)}</span>
          </div>
        </div>
      )}

      {!hasAny ? (
        <div className="empty-state">
          <div className="empty-spotlight">
            <img
              src="./card_pikachu_30th_029.webp"
              alt="PokéVault"
              style={{ width: 92, borderRadius: 10, display: 'block', flexShrink: 0 }}
            />
            <div>
              <div style={{ fontSize: 17, fontWeight: 700, marginBottom: 4 }}>Twój skarbiec jest pusty</div>
              <div style={{ fontSize: 13, color: 'var(--text-secondary)', lineHeight: 1.45 }}>
                {hasCatalogData
                  ? 'Przeglądaj zainstalowane sety i dodawaj swoje pierwsze karty lub produkty.'
                  : 'Pobierz katalogi kart z GitHuba lub przywróć kopię zapasową z aplikacji Android.'}
              </div>
            </div>
          </div>
          <div style={{ display: 'flex', gap: 10, flexWrap: 'wrap', justifyContent: 'center', marginTop: 6 }}>
            {hasCatalogData ? (
              <button className="btn-primary" onClick={onGoToSets}>
                Przeglądaj sety
              </button>
            ) : (
              <button className="btn-primary" onClick={onOpenModules}>
                Pobierz katalogi kart
              </button>
            )}
            <button className="btn-secondary" onClick={onOpenAddCustom}>
              Dodaj własną kartę
            </button>
          </div>
        </div>
      ) : (
        <>
          {groupedCards.length > 0 && groupedSealed.length > 0 && (
            <div className="segmented" style={{ marginBottom: 12, maxWidth: 460 }}>
              <button
                className={`segmented-btn ${activeTab === 'CARDS' ? 'active' : ''}`}
                onClick={() => setTab('CARDS')}
              >
                Karty ({formatInt(totalCardsQty)})
              </button>
              <button
                className={`segmented-btn ${activeTab === 'SEALED' ? 'active' : ''}`}
                onClick={() => setTab('SEALED')}
              >
                Produkty ({formatInt(totalSealedQty)})
              </button>
            </div>
          )}

          <div className="controls-row">
            {availableLangs.length > 1 && (
              <div className="chip-scroll">
                <button
                  className={`chip ${langFilter === 'ALL' ? 'active' : ''}`}
                  onClick={() => setLangFilter('ALL')}
                >
                  Wszystkie
                </button>
                {availableLangs.map((lang) => (
                  <button
                    key={lang}
                    className={`chip ${langFilter === lang ? 'active' : ''}`}
                    onClick={() => setLangFilter(lang)}
                  >
                    {lang}
                  </button>
                ))}
              </div>
            )}

            <div style={{ marginLeft: 'auto', display: 'flex', gap: 8, flexWrap: 'wrap' }}>
              {activeTab === 'CARDS' && (
                <select
                  className="select-pill"
                  value={cardFilter}
                  onChange={(e) => setCardFilter(e.target.value)}
                  aria-label="Filtr rzadkości"
                >
                  <option value="ALL">Filtry: Wszystkie</option>
                  <option value="DUPLICATES">Duplikaty</option>
                  {availableRarities.map((r) => (
                    <option key={r} value={r}>{r}</option>
                  ))}
                </select>
              )}

              {activeTab === 'CARDS' ? (
                <select
                  className="select-pill"
                  value={cardSort}
                  onChange={(e) => setCardSort(e.target.value as CollectionCardsSort)}
                  aria-label="Sortowanie kart"
                >
                  <option value="DEFAULT">Ostatnie</option>
                  <option value="PRICE_DESC">Cena ↓</option>
                  <option value="PRICE_ASC">Cena ↑</option>
                  <option value="TREND_DESC">Trend ↑</option>
                  <option value="TREND_ASC">Trend ↓</option>
                  <option value="RARITY_DESC">Rzadkość ↓</option>
                  <option value="RARITY_ASC">Rzadkość ↑</option>
                  <option value="NUMBER">Numer</option>
                </select>
              ) : (
                <select
                  className="select-pill"
                  value={sealedSort}
                  onChange={(e) => setSealedSort(e.target.value as CollectionSealedSort)}
                  aria-label="Sortowanie produktów"
                >
                  <option value="DEFAULT">Ostatnie</option>
                  <option value="PRICE_DESC">Cena ↓</option>
                  <option value="PRICE_ASC">Cena ↑</option>
                  <option value="TREND_DESC">Trend ↑</option>
                  <option value="TREND_ASC">Trend ↓</option>
                </select>
              )}
            </div>
          </div>

          {activeTab === 'CARDS' ? (
            <div
              className="cards-grid"
              style={
                {
                  '--cols': prefs.defaultGridColumns === 2 ? 2 : 3,
                } as React.CSSProperties
              }
            >
              {filteredCards.map((g) => {
                const price = cardPrice(g);
                const trendBadge = formatTrendBadge(cardTrend(g));
                return (
                  <button
                    key={g.card.cardId}
                    className="item-tile"
                    onClick={() => onSelectCard(g.card)}
                  >
                    <div className="card-artwork-box">
                      <MediaImage
                        rawUrl={g.card.imageUrl}
                        customKey={`card|${g.card.cardId}`}
                        tcgplayerId={g.card.tcgplayerProductId}
                        alt={g.card.name}
                        fallbackLabel={g.card.displayNumber}
                        mediaVersion={mediaVersion}
                      />
                      {g.totalQuantity > 1 && (
                        <span className="tile-badge-qty tnum">×{g.totalQuantity}</span>
                      )}
                    </div>
                    <div className="tile-name">{g.card.name}</div>
                    <div className="tile-price-row">
                      <span className={`tile-price tnum ${price == null ? 'muted' : ''}`}>
                        {price != null ? formatPrice(price) : 'Brak ceny'}
                      </span>
                      {trendBadge && (
                        <span className={`tile-trend tnum ${trendBadge.colorClass}`}>
                          {trendBadge.text}
                        </span>
                      )}
                    </div>
                  </button>
                );
              })}
            </div>
          ) : (
            <div className="sealed-grid">
              {filteredSealed.map((g) => {
                const price = effectiveSealedPricePln(
                  g.sealed,
                  prefs.eurPlnRate,
                  prefs.priceMetricMode,
                  prefs.usdPlnRate,
                  prefs.priceSourceMode
                );
                const trendBadge = formatTrendBadge(trends.get(trendKey('sealed', g.sealed.sealedId)));
                const plate = prefs.whiteboxColors[g.sealed.sealedId] || '#e8e8ed';
                return (
                  <button
                    key={g.sealed.sealedId}
                    className="item-tile"
                    onClick={() => onSelectSealed(g.sealed)}
                  >
                    <div className="sealed-artwork-box" style={{ background: plate }}>
                      <MediaImage
                        rawUrl={g.sealed.imageUrl}
                        customKey={`sealed|${g.sealed.sealedId}`}
                        tcgplayerId={g.sealed.tcgplayerProductId}
                        alt={g.sealed.name}
                        fallbackLabel="Sealed"
                        mediaVersion={mediaVersion}
                      />
                      {g.totalQuantity > 1 && (
                        <span className="tile-badge-qty tnum">×{g.totalQuantity}</span>
                      )}
                    </div>
                    <div className="tile-name">{g.sealed.name}</div>
                    <div className="tile-price-row">
                      <span className={`tile-price tnum ${price == null ? 'muted' : ''}`}>
                        {price != null ? formatPrice(price) : 'Brak ceny'}
                      </span>
                      {trendBadge && (
                        <span className={`tile-trend tnum ${trendBadge.colorClass}`}>
                          {trendBadge.text}
                        </span>
                      )}
                    </div>
                  </button>
                );
              })}
            </div>
          )}
        </>
      )}
    </div>
  );
};
