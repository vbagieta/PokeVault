import React, { useMemo, useState } from 'react';
import type {
  CardCatalogEntity,
  ChartPoint,
  ChartRange,
  GroupedCollectionCard,
  GroupedCollectionSealed,
  ItemPriceTrend,
  PortfolioSnapshotEntity,
  SealedProductEntity,
  VaultPrefs,
} from '../domain/types';
import {
  CHART_RANGES,
  demoPortfolioPoints,
  effectiveCardPricePln,
  effectiveSealedPricePln,
  filterPointsByRange,
  trendKey,
} from '../domain/models';
import {
  currencySuffix,
  formatDateKeyNatural,
  formatInt,
  formatPrice,
  formatPriceNumber,
  formatRate4Pln,
  formatTrendBadge,
} from '../utils/formatters';
import { MonotoneChart } from '../components/MonotoneChart';
import { MediaImage } from '../components/MediaImage';
import { IconSettings } from '../components/Icons';

interface ChartScreenProps {
  snapshots: PortfolioSnapshotEntity[];
  groupedCards: GroupedCollectionCard[];
  groupedSealed: GroupedCollectionSealed[];
  prefs: VaultPrefs;
  trends: Map<string, ItemPriceTrend>;
  mediaVersion: number;
  onSelectCard: (card: CardCatalogEntity) => void;
  onSelectSealed: (sealed: SealedProductEntity) => void;
  onOpenSettings: () => void;
}

export const ChartScreen: React.FC<ChartScreenProps> = ({
  snapshots,
  groupedCards,
  groupedSealed,
  prefs,
  trends,
  mediaVersion,
  onSelectCard,
  onSelectSealed,
  onOpenSettings,
}) => {
  const [range, setRange] = useState<ChartRange>('ALL');
  const [selectedIdx, setSelectedIdx] = useState<number | null>(null);

  const allPoints: ChartPoint[] = useMemo(() => {
    const activeSrc = prefs.priceSourceMode;
    let sourceSnaps = snapshots.filter((s) => s.priceSource.toUpperCase() === activeSrc);
    if (sourceSnaps.length === 0) {
      sourceSnaps = snapshots.filter((s) => s.priceSource.toUpperCase() === 'CARDMARKET');
    }
    const real = [...sourceSnaps]
      .sort((a, b) => a.dateKey.localeCompare(b.dateKey))
      .map((s) => ({
        dateKey: s.dateKey,
        totalCardsCount: s.totalCardsCount,
        totalValuePln: s.totalValuePln,
        totalValueEur: s.totalValueEur,
        totalCostPln: s.totalCostPln,
      }));
    if (prefs.demoModeEnabled) {
      const last = real[real.length - 1];
      return demoPortfolioPoints(
        last?.totalValuePln ?? 0,
        last?.totalCostPln ?? 0,
        last?.totalCardsCount ?? 0,
        prefs.eurPlnRate
      );
    }
    return real;
  }, [snapshots, prefs.priceSourceMode, prefs.demoModeEnabled, prefs.eurPlnRate]);

  const filtered = useMemo(() => filterPointsByRange(allPoints, range), [allPoints, range]);
  const activePoint =
    selectedIdx != null && selectedIdx >= 0 && selectedIdx < filtered.length
      ? filtered[selectedIdx]
      : filtered[filtered.length - 1];
  const basePoint = filtered[0];

  const hasMultiple = filtered.length >= 2;
  const rawDelta = hasMultiple && activePoint && basePoint ? activePoint.totalValuePln - basePoint.totalValuePln : 0;
  const unchanged =
    !hasMultiple ||
    !activePoint ||
    !basePoint ||
    formatPrice(activePoint.totalValuePln) === formatPrice(basePoint.totalValuePln) ||
    Math.abs(rawDelta) < 0.005;
  const delta = unchanged ? 0 : rawDelta;
  const deltaPct = !unchanged && basePoint && basePoint.totalValuePln > 0.001 ? (delta / basePoint.totalValuePln) * 100 : null;
  const trendColor = !hasMultiple ? '#fafafa' : delta > 0.005 ? '#34d399' : delta < -0.005 ? '#f87171' : '#fafafa';

  const totalProfitPln = activePoint ? activePoint.totalValuePln - activePoint.totalCostPln : 0;
  const rangeLabel = CHART_RANGES.find((r) => r.value === range)?.label ?? 'MAX';

  // Top 10 most expensive items in collection (mixed cards + products)
  const top10 = useMemo(() => {
    const combined: Array<{
      key: string;
      name: string;
      pricePln: number;
      trend?: ItemPriceTrend;
      card?: CardCatalogEntity;
      sealed?: SealedProductEntity;
    }> = [];

    for (const g of groupedCards) {
      let best = 0;
      let isHolo = false;
      for (const e of g.entries) {
        const p = effectiveCardPricePln(g.card, e.variant, prefs.eurPlnRate, prefs.priceMetricMode, prefs.usdPlnRate, prefs.priceSourceMode) ?? 0;
        if (p > best) {
          best = p;
          isHolo = e.variant !== 'NORMAL';
        }
      }
      if (best > 0) {
        combined.push({
          key: `card|${g.card.cardId}`,
          name: g.card.name,
          pricePln: best,
          trend: (isHolo ? trends.get(trendKey('card', g.card.cardId, true)) : undefined) ?? trends.get(trendKey('card', g.card.cardId)),
          card: g.card,
        });
      }
    }

    for (const g of groupedSealed) {
      const p = effectiveSealedPricePln(g.sealed, prefs.eurPlnRate, prefs.priceMetricMode, prefs.usdPlnRate, prefs.priceSourceMode) ?? 0;
      if (p > 0) {
        combined.push({
          key: `sealed|${g.sealed.sealedId}`,
          name: g.sealed.name,
          pricePln: p,
          trend: trends.get(trendKey('sealed', g.sealed.sealedId)),
          sealed: g.sealed,
        });
      }
    }

    combined.sort((a, b) => b.pricePln - a.pricePln);
    return combined.slice(0, 10);
  }, [groupedCards, groupedSealed, prefs, trends]);

  return (
    <div className="page-container">
      <header className="page-header">
        <h1 className="page-title">Wykres kolekcji</h1>
        <button className="icon-circle-btn" onClick={onOpenSettings} aria-label="Ustawienia">
          <IconSettings size={18} />
        </button>
      </header>

      {filtered.length === 0 ? (
        <div className="empty-state">
          <div style={{ fontSize: 17, fontWeight: 700 }}>Brak danych do wykresu</div>
          <div style={{ color: 'var(--text-secondary)', maxWidth: 340 }}>
            Dodaj karty lub produkty do kolekcji, aby rozpocząć śledzenie wartości w czasie.
          </div>
        </div>
      ) : (
        <div className="chart-desktop-layout">
          <div className="chart-main-card">
            <div style={{ marginBottom: 16 }}>
              <div className="tnum" style={{ fontSize: 12.5, color: 'var(--text-secondary)', marginBottom: 4 }}>
                {activePoint ? formatDateKeyNatural(activePoint.dateKey) : ''}
              </div>
              <div className="tnum" style={{ display: 'flex', alignItems: 'baseline', gap: 6 }}>
                <span style={{ fontSize: 'clamp(34px, 7vw, 46px)', fontWeight: 700, letterSpacing: '-0.03em', lineHeight: 1.05 }}>
                  {formatPriceNumber(activePoint?.totalValuePln ?? 0)}
                </span>
                <span style={{ fontSize: 20, fontWeight: 500, color: 'var(--text-secondary)' }}>
                  {currencySuffix().trim()}
                </span>
              </div>

              {hasMultiple && (
                <div className="tnum" style={{ display: 'flex', alignItems: 'center', gap: 8, marginTop: 6, fontSize: 14, fontWeight: 600 }}>
                  <span style={{ color: trendColor }}>
                    {delta > 0.005 ? '+' : ''}{formatPrice(delta)}
                    {deltaPct != null ? ` (${deltaPct > 0.005 ? '+' : ''}${deltaPct.toFixed(1).replace('.', ',')}%)` : ''}
                  </span>
                  <span style={{ color: 'var(--text-muted)', fontWeight: 500 }}>{rangeLabel}</span>
                </div>
              )}

              <div className="tnum" style={{ fontSize: 13, color: 'var(--text-secondary)', marginTop: 4 }}>
                Zysk całkowity:{' '}
                <span style={{ fontWeight: 600, color: totalProfitPln >= 0 ? 'var(--text-primary)' : 'var(--loss)' }}>
                  {totalProfitPln >= 0 ? '+' : ''}{formatPrice(totalProfitPln)}
                </span>
              </div>
            </div>

            <div style={{ marginBottom: 14 }}>
              <MonotoneChart
                points={filtered.map((p) => ({ dateKey: p.dateKey, value: p.totalValuePln }))}
                trendColor={trendColor}
                height={250}
                selectedIndex={selectedIdx}
                onSelectIndex={setSelectedIdx}
              />
            </div>

            <div className="segmented" style={{ maxWidth: 520 }}>
              {CHART_RANGES.map((r) => (
                <button
                  key={r.value}
                  className={`segmented-btn ${range === r.value ? 'active' : ''}`}
                  onClick={() => {
                    setRange(r.value);
                    setSelectedIdx(null);
                  }}
                >
                  {r.label}
                </button>
              ))}
            </div>
          </div>

          <aside className="chart-side-panel">
            <div className="chart-stat-card">
              <div style={{ fontSize: 13, fontWeight: 700, color: 'var(--text-primary)' }}>Podsumowanie</div>
              <div className="chart-stat-row">
                <span>Wartość</span>
                <strong className="tnum">{formatPrice(activePoint?.totalValuePln ?? 0)}</strong>
              </div>
              <div className="chart-stat-row">
                <span>Koszt zakupu</span>
                <strong className="tnum">{formatPrice(activePoint?.totalCostPln ?? 0)}</strong>
              </div>
              <div className="chart-stat-row">
                <span>Zysk / Strata</span>
                <strong className={`tnum ${totalProfitPln > 0.005 ? 'profit-text' : totalProfitPln < -0.005 ? 'loss-text' : ''}`}>
                  {totalProfitPln >= 0 ? '+' : ''}{formatPrice(totalProfitPln)}
                </strong>
              </div>
              <div className="chart-stat-row">
                <span>Liczba sztuk</span>
                <strong className="tnum">{formatInt(activePoint?.totalCardsCount ?? 0)}</strong>
              </div>
              <div className="chart-stat-row">
                <span>Średnia / szt.</span>
                <strong className="tnum">
                  {(activePoint?.totalCardsCount ?? 0) > 0
                    ? formatPrice((activePoint?.totalValuePln ?? 0) / activePoint!.totalCardsCount)
                    : formatPrice(0)}
                </strong>
              </div>
            </div>

            <div className="chart-stat-card">
              <div style={{ fontSize: 13, fontWeight: 700, color: 'var(--text-primary)' }}>Parametry wyceny</div>
              <div className="chart-stat-row">
                <span>Źródło</span>
                <strong>{prefs.priceSourceMode === 'TCGPLAYER' ? 'TCGplayer' : 'Cardmarket'}</strong>
              </div>
              <div className="chart-stat-row">
                <span>Tryb ceny</span>
                <strong>{prefs.priceMetricMode}</strong>
              </div>
              <div className="chart-stat-row">
                <span>EUR/PLN</span>
                <strong className="tnum">{formatRate4Pln(prefs.eurPlnRate)}</strong>
              </div>
              <div className="chart-stat-row">
                <span>USD/PLN</span>
                <strong className="tnum">{formatRate4Pln(prefs.usdPlnRate)}</strong>
              </div>
            </div>
          </aside>
        </div>
      )}

      {top10.length > 0 && (
        <section>
          <h2 style={{ fontSize: 17, fontWeight: 700, margin: '0 0 12px' }}>Najdroższe w kolekcji</h2>
          <div className="chart-top-grid">
            {top10.map((item) => {
              const trendBadge = formatTrendBadge(item.trend);
              const isSealed = !!item.sealed;
              const plate = item.sealed ? prefs.whiteboxColors[item.sealed.sealedId] || '#e8e8ed' : '#e8e8ed';
              return (
                <button
                  key={item.key}
                  className="item-tile"
                  onClick={() => {
                    if (item.card) onSelectCard(item.card);
                    else if (item.sealed) onSelectSealed(item.sealed);
                  }}
                >
                  <div
                    className={isSealed ? 'sealed-artwork-box' : 'card-artwork-box'}
                    style={{
                      aspectRatio: '2.5 / 3.5',
                      background: isSealed ? plate : undefined,
                      padding: isSealed ? 6 : 0,
                    }}
                  >
                    <MediaImage
                      rawUrl={item.card?.imageUrl ?? item.sealed?.imageUrl}
                      customKey={item.card ? `card|${item.card.cardId}` : `sealed|${item.sealed!.sealedId}`}
                      tcgplayerId={item.card?.tcgplayerProductId ?? item.sealed?.tcgplayerProductId}
                      alt={item.name}
                      mediaVersion={mediaVersion}
                    />
                  </div>
                  <div className="tile-name">{item.name}</div>
                  <div className="tile-price-row">
                    <span className="tile-price tnum">{formatPrice(item.pricePln)}</span>
                    {trendBadge && (
                      <span className={`tile-trend tnum ${trendBadge.colorClass}`}>{trendBadge.text}</span>
                    )}
                  </div>
                </button>
              );
            })}
          </div>
        </section>
      )}
    </div>
  );
};
