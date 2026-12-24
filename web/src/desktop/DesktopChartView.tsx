// Dedicated Desktop Analytics / Chart View (two-column: wide spline chart + rarity/finish breakdown)

import React, { useLayoutEffect, useMemo, useRef, useState } from 'react';
import { CHART_RANGES, ChartPoint, ChartRange, daysAgoIsoDateKey } from '../domain/models';
import { VaultStateSnapshot } from '../data/repository';
import { buildMonotoneCubicSvgPaths } from '../screens/ChartScreen';
import { formatDateKeyNatural, formatDateKeyShort, formatPln, formatPlnNumberOnly } from '../utils/formatters';
import { LiquidSegmentedControl } from '../components/Controls';

export const DesktopChartView: React.FC<{ vault: VaultStateSnapshot }> = ({ vault }) => {
  const [selectedRange, setSelectedRange] = useState<ChartRange>('ALL');
  const [selectedIndex, setSelectedIndex] = useState<number | null>(null);
  const [plotWidth, setPlotWidth] = useState(640);
  const plotRef = useRef<HTMLDivElement>(null);

  useLayoutEffect(() => {
    const el = plotRef.current;
    if (!el) return;
    const update = () => setPlotWidth(Math.max(200, el.clientWidth || 640));
    update();
    const ro = new ResizeObserver(update);
    ro.observe(el);
    return () => ro.disconnect();
  }, [vault.chartPoints.length]);

  const points = useMemo<ChartPoint[]>(() => {
    const all = vault.chartPoints;
    if (all.length === 0) return [];
    const def = CHART_RANGES.find((r) => r.id === selectedRange);
    if (!def || def.days === null) return all;
    const cutoff = daysAgoIsoDateKey(def.days);
    const filtered = all.filter((p) => p.dateKey >= cutoff);
    return filtered.length > 0 ? filtered : [all[all.length - 1]];
  }, [vault.chartPoints, selectedRange]);

  const activePoint =
    selectedIndex !== null && points[selectedIndex]
      ? points[selectedIndex]
      : points[points.length - 1] ?? null;
  const baseline = points[0] ?? null;
  const hasMultiple = points.length >= 2;
  const delta = hasMultiple && activePoint && baseline ? activePoint.totalValuePln - baseline.totalValuePln : 0;
  const deltaPct = hasMultiple && baseline && baseline.totalValuePln > 0.001 ? (delta / baseline.totalValuePln) * 100 : null;
  const trendHex = !hasMultiple ? '#FFFFFF' : delta > 0.005 ? '#34D399' : delta < -0.005 ? '#F87171' : '#FFFFFF';

  const heightPx = 310;
  const topPad = 18;
  const botPad = 18;
  const rightReserve = 76;
  const sidePad = 6;
  const usableH = heightPx - topPad - botPad;
  const usableW = Math.max(1, plotWidth - rightReserve - sidePad);

  const values = points.map((p) => p.totalValuePln);
  const rawMin = values.length > 0 ? Math.min(...values) : 0;
  const rawMax = values.length > 0 ? Math.max(...values) : 0;
  const rawSpan = rawMax - rawMin;
  const meanVal = values.length > 0 ? values.reduce((a, b) => a + b, 0) / values.length : 0;
  const hasRawRange = rawSpan > 0.001;

  let minVal = 0;
  let maxVal = 1;
  if (values.length > 0) {
    if (meanVal > 0 && rawSpan < meanVal * 0.05) {
      minVal = Math.max(0, meanVal * 0.975);
      maxVal = meanVal * 1.025;
    } else if (hasRawRange) {
      const margin = rawSpan * 0.16;
      minVal = Math.max(0, rawMin - margin);
      maxVal = rawMax + margin;
    } else {
      minVal = Math.max(0, rawMin - 1);
      maxVal = rawMax + 1;
    }
  }
  const hasRange = maxVal - minVal > 0.001;
  const span = hasRange ? maxVal - minVal : 1;

  const coords = values.map((v, idx) => ({
    x: values.length === 1 ? sidePad + usableW / 2 : sidePad + (idx / (values.length - 1)) * usableW,
    y: topPad + usableH * (1 - (hasRange ? (v - minVal) / span : 0.5)),
  }));
  const baselineY = topPad + usableH * (1 - (hasRange && baseline ? Math.max(0, Math.min(1, (baseline.totalValuePln - minVal) / span)) : 0.5));
  const { strokeD, fillD } = useMemo(() => buildMonotoneCubicSvgPaths(coords, heightPx), [coords]);
  const activeIdx = selectedIndex !== null ? Math.max(0, Math.min(coords.length - 1, selectedIndex)) : coords.length - 1;
  const activePt = coords[activeIdx] ?? null;

  const summary = vault.portfolioSummary;

  return (
    <div className="pvd-container">
      <div className="pvd-chart-layout">
        <div className="pvd-panel" style={{ padding: 24, gap: 20 }}>
          {points.length === 0 ? (
            <div style={{ height: 340, display: 'flex', alignItems: 'center', justifyContent: 'center', textAlign: 'center', color: 'var(--apple-muted-label)', fontSize: 14, maxWidth: 420, margin: '0 auto' }}>
              Brak snapshotów historycznych. Dodaj karty lub zsynchronizuj ceny w Ustawieniach, aby rozpocząć zapis dzienny.
            </div>
          ) : (
            <>
              <div style={{ display: 'flex', justifyContent: 'space-between', alignItems: 'flex-start', gap: 16, flexWrap: 'wrap' }}>
                {activePoint && (
                  <div style={{ display: 'flex', flexDirection: 'column', gap: 4 }}>
                    <span className="tnum" style={{ fontSize: 13, color: 'var(--apple-muted-label)' }}>
                      {formatDateKeyNatural(activePoint.dateKey)}
                    </span>
                    <div className="tnum" style={{ lineHeight: '44px' }}>
                      <span style={{ fontSize: 40, fontWeight: 700, letterSpacing: -0.9 }}>{formatPlnNumberOnly(activePoint.totalValuePln)}</span>
                      <span style={{ fontSize: 20, fontWeight: 500, color: 'var(--apple-muted-label)' }}>{' zł'}</span>
                    </div>
                    <div style={{ display: 'flex', alignItems: 'center', gap: 8 }}>
                      {hasMultiple ? (
                        <>
                          <span className="tnum" style={{ fontSize: 14, fontWeight: 600, color: trendHex }}>
                            {`${delta > 0.005 ? '+' : ''}${formatPln(delta)}`}
                            {deltaPct !== null ? ` (${deltaPct > 0.005 ? '+' : ''}${deltaPct.toFixed(1).replace('.', ',')}%)` : ''}
                          </span>
                          <span className="tnum" style={{ fontSize: 13, color: 'var(--apple-muted-label)' }}>
                            {CHART_RANGES.find((r) => r.id === selectedRange)?.label}
                          </span>
                        </>
                      ) : (
                        <span style={{ fontSize: 12.5, color: 'var(--apple-muted-label)' }}>Brak porównania w tym okresie</span>
                      )}
                    </div>
                  </div>
                )}
                <div style={{ width: 240 }}>
                  <LiquidSegmentedControl
                    options={CHART_RANGES.map((r) => r.label)}
                    selectedIndex={Math.max(0, CHART_RANGES.findIndex((r) => r.id === selectedRange))}
                    onSelect={(idx) => {
                      setSelectedIndex(null);
                      setSelectedRange(CHART_RANGES[idx].id);
                    }}
                    height={36}
                  />
                </div>
              </div>

              <div>
                <div
                  ref={plotRef}
                  style={{ position: 'relative', width: '100%', height: heightPx, cursor: points.length > 1 ? 'crosshair' : 'default' }}
                  onPointerMove={(e) => {
                    if (points.length === 0) return;
                    const rect = e.currentTarget.getBoundingClientRect();
                    const ratio = Math.max(0, Math.min(1, (e.clientX - rect.left) / Math.max(1, rect.width - rightReserve)));
                    const idx = points.length === 1 ? 0 : Math.round(ratio * (points.length - 1));
                    setSelectedIndex(Math.max(0, Math.min(points.length - 1, idx)));
                  }}
                  onPointerLeave={() => setSelectedIndex(null)}
                >
                  <svg width={plotWidth} height={heightPx} style={{ display: 'block', width: '100%', height: heightPx }}>
                    <defs>
                      <linearGradient id="pvd-chart-grad" x1="0" y1={topPad} x2="0" y2={heightPx} gradientUnits="userSpaceOnUse">
                        <stop offset="0%" stopColor={trendHex} stopOpacity="0.22" />
                        <stop offset="100%" stopColor={trendHex} stopOpacity="0" />
                      </linearGradient>
                    </defs>
                    <line
                      x1={sidePad}
                      y1={baselineY}
                      x2={plotWidth - rightReserve}
                      y2={baselineY}
                      stroke="rgba(142,142,147,0.38)"
                      strokeWidth="1"
                      strokeDasharray="6 5"
                    />
                    {coords.length >= 2 && (
                      <>
                        <path d={fillD} fill="url(#pvd-chart-grad)" />
                        <path d={strokeD} fill="none" stroke={trendHex} strokeWidth="2.5" strokeLinecap="round" strokeLinejoin="round" />
                      </>
                    )}
                    {activePt && selectedIndex !== null && coords.length >= 2 && (
                      <line x1={activePt.x} y1={0} x2={activePt.x} y2={heightPx} stroke="rgba(255,255,255,0.22)" strokeWidth="1" />
                    )}
                    {activePt && (
                      <>
                        <circle cx={activePt.x} cy={activePt.y} r={12} fill={trendHex} fillOpacity="0.2" />
                        <circle cx={activePt.x} cy={activePt.y} r={5.5} fill="#FFFFFF" />
                        <circle cx={activePt.x} cy={activePt.y} r={3.8} fill={trendHex} />
                      </>
                    )}
                  </svg>
                  <span className="tnum" style={{ position: 'absolute', right: 0, top: Math.max(0, topPad + usableH * (1 - (hasRange ? (rawMax - minVal) / span : 0.5)) - 7), fontSize: 11.5, color: 'var(--apple-muted-label)' }}>
                    {formatPlnNumberOnly(rawMax)}
                  </span>
                  {hasRawRange && (
                    <span className="tnum" style={{ position: 'absolute', right: 0, top: Math.min(heightPx - 14, Math.max(0, topPad + usableH * (1 - (rawMin - minVal) / span) - 7)), fontSize: 11.5, color: 'var(--apple-muted-label)' }}>
                      {formatPlnNumberOnly(rawMin)}
                    </span>
                  )}
                </div>
                <div className="tnum" style={{ marginTop: 10, paddingRight: rightReserve, display: 'flex', justifyContent: points.length === 1 ? 'center' : 'space-between', fontSize: 11.5, color: 'var(--apple-muted-label)' }}>
                  {points.length === 1 ? (
                    <span>{formatDateKeyShort(points[0].dateKey)}</span>
                  ) : (
                    <>
                      <span>{formatDateKeyShort(points[0].dateKey)}</span>
                      {points.length > 2 && <span>{formatDateKeyShort(points[Math.floor(points.length / 2)].dateKey)}</span>}
                      <span>{formatDateKeyShort(points[points.length - 1].dateKey)}</span>
                    </>
                  )}
                </div>
              </div>
            </>
          )}
        </div>

        {/* Right Breakdown Sidebar */}
        <div style={{ display: 'flex', flexDirection: 'column', gap: 14 }}>
          <div className="pvd-panel" style={{ padding: 18, gap: 12 }}>
            <h3 style={{ margin: 0, fontSize: 14, fontWeight: 600 }}>Podsumowanie</h3>
            <div style={{ display: 'flex', flexDirection: 'column', gap: 8, fontSize: 13 }}>
              <Row label="Karty (szt.)" value={String(summary.totalCopies)} />
              <Row label="Unikalne karty" value={String(summary.uniqueCards)} />
              <Row label="Produkty sealed" value={String(summary.sealedCopies)} />
              <Row label="Snapshoty" value={String(vault.chartPoints.length)} />
              <Row label="Kurs EUR / PLN" value={`${summary.eurPlnRate.toFixed(4).replace('.', ',')} zł`} />
            </div>
          </div>
        </div>
      </div>
    </div>
  );
};

const Row: React.FC<{ label: string; value: string }> = ({ label, value }) => (
  <div style={{ display: 'flex', justifyContent: 'space-between', alignItems: 'center' }}>
    <span style={{ color: 'var(--text-muted)' }}>{label}</span>
    <span className="tnum" style={{ fontWeight: 600 }}>{value}</span>
  </div>
);
