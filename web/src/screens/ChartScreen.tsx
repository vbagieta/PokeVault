// 1:1 port of Android ChartScreen (Apple Stocks style + Fritsch-Carlson monotone cubic spline)

import React, { useLayoutEffect, useMemo, useRef, useState } from 'react';
import { CHART_RANGES, ChartPoint, ChartRange, daysAgoIsoDateKey } from '../domain/models';
import { VaultStateSnapshot } from '../data/repository';
import { formatDateKeyNatural, formatDateKeyShort, formatPln, formatPlnNumberOnly } from '../utils/formatters';
import { LiquidSegmentedControl, SettingsIconButton, triggerHaptic } from '../components/Controls';

/**
 * Fritsch–Carlson monotone cubic Hermite spline -> SVG path strings.
 * Zero artificial overshoot past local min/max points.
 */
export function buildMonotoneCubicSvgPaths(
  coords: { x: number; y: number }[],
  bottomY: number
): { strokeD: string; fillD: string } {
  const n = coords.length;
  if (n === 0) return { strokeD: '', fillD: '' };

  let strokeD = `M ${coords[0].x.toFixed(2)} ${coords[0].y.toFixed(2)}`;
  let fillD = `M ${coords[0].x.toFixed(2)} ${bottomY.toFixed(2)} L ${coords[0].x.toFixed(2)} ${coords[0].y.toFixed(2)}`;

  if (n === 2) {
    strokeD += ` L ${coords[1].x.toFixed(2)} ${coords[1].y.toFixed(2)}`;
    fillD += ` L ${coords[1].x.toFixed(2)} ${coords[1].y.toFixed(2)} L ${coords[1].x.toFixed(2)} ${bottomY.toFixed(2)} Z`;
    return { strokeD, fillD };
  }

  const dx: number[] = new Array(n - 1);
  const dy: number[] = new Array(n - 1);
  const secant: number[] = new Array(n - 1);
  for (let i = 0; i < n - 1; i++) {
    dx[i] = Math.max(0.0001, coords[i + 1].x - coords[i].x);
    dy[i] = coords[i + 1].y - coords[i].y;
    secant[i] = dy[i] / dx[i];
  }

  const tangent: number[] = new Array(n);
  tangent[0] = secant[0];
  tangent[n - 1] = secant[n - 2];
  for (let i = 1; i < n - 1; i++) {
    tangent[i] = secant[i - 1] * secant[i] <= 0 ? 0 : (secant[i - 1] + secant[i]) * 0.5;
  }

  for (let i = 0; i < n - 1; i++) {
    if (Math.abs(secant[i]) < 1e-6) {
      tangent[i] = 0;
      tangent[i + 1] = 0;
    } else {
      const a = tangent[i] / secant[i];
      const b = tangent[i + 1] / secant[i];
      const magSq = a * a + b * b;
      if (magSq > 9) {
        const tau = 3 / Math.sqrt(magSq);
        tangent[i] = tau * a * secant[i];
        tangent[i + 1] = tau * b * secant[i];
      }
    }
  }

  for (let i = 0; i < n - 1; i++) {
    const p0 = coords[i];
    const p1 = coords[i + 1];
    const h = dx[i];
    const c1x = p0.x + h / 3;
    const c1y = p0.y + (tangent[i] * h) / 3;
    const c2x = p1.x - h / 3;
    const c2y = p1.y - (tangent[i + 1] * h) / 3;
    const seg = ` C ${c1x.toFixed(2)} ${c1y.toFixed(2)}, ${c2x.toFixed(2)} ${c2y.toFixed(2)}, ${p1.x.toFixed(2)} ${p1.y.toFixed(2)}`;
    strokeD += seg;
    fillD += seg;
  }

  fillD += ` L ${coords[n - 1].x.toFixed(2)} ${bottomY.toFixed(2)} Z`;
  return { strokeD, fillD };
}

export const ChartScreen: React.FC<{
  vault: VaultStateSnapshot;
  onNavigateToSettings: () => void;
  onScrollCollapsedChanged: (collapsed: boolean) => void;
}> = ({ vault, onNavigateToSettings, onScrollCollapsedChanged }) => {
  const [selectedRange, setSelectedRange] = useState<ChartRange>('ALL');
  const [selectedIndex, setSelectedIndex] = useState<number | null>(null);
  const [isScrubbing, setIsScrubbing] = useState(false);
  const [plotWidth, setPlotWidth] = useState(360);
  const plotWrapRef = useRef<HTMLDivElement>(null);
  const lastIdxRef = useRef(-1);
  const lastScrollTopRef = useRef(0);

  useLayoutEffect(() => {
    const el = plotWrapRef.current;
    if (!el) return;
    const update = () => setPlotWidth(Math.max(120, el.clientWidth || 360));
    update();
    const ro = new ResizeObserver(update);
    ro.observe(el);
    return () => ro.disconnect();
  }, [vault.chartPoints.length]);

  const points = useMemo<ChartPoint[]>(() => {
    const all = vault.chartPoints;
    if (all.length === 0) return [];
    const rangeDef = CHART_RANGES.find((r) => r.id === selectedRange);
    if (!rangeDef || rangeDef.days === null) return all;
    const cutoff = daysAgoIsoDateKey(rangeDef.days);
    const filtered = all.filter((p) => p.dateKey >= cutoff);
    return filtered.length > 0 ? filtered : [all[all.length - 1]];
  }, [vault.chartPoints, selectedRange]);

  const activePoint =
    selectedIndex !== null && points[selectedIndex]
      ? points[selectedIndex]
      : points[points.length - 1] ?? null;
  const baselinePoint = points[0] ?? null;

  const hasMultiplePoints = points.length >= 2;
  const baselineValue = baselinePoint?.totalValuePln ?? 0;
  const activeValue = activePoint?.totalValuePln ?? 0;
  const periodDelta = hasMultiplePoints ? activeValue - baselineValue : 0;
  const periodDeltaPct =
    hasMultiplePoints && baselineValue > 0.001 ? (periodDelta / baselineValue) * 100 : null;

  const trendColor = !hasMultiplePoints
    ? '#FFFFFF'
    : periodDelta > 0.005
    ? 'var(--profit-emerald)'
    : periodDelta < -0.005
    ? 'var(--loss-coral)'
    : '#FFFFFF';

  const trendStrokeHex = !hasMultiplePoints
    ? '#FFFFFF'
    : periodDelta > 0.005
    ? '#34D399'
    : periodDelta < -0.005
    ? '#F87171'
    : '#FFFFFF';

  // Plot geometry matching Android CollectionHistoryCanvas
  const heightPx = 224;
  const topPadPx = 14;
  const bottomPadPx = 14;
  const rightLabelReservePx = 64;
  const sidePadPx = 4;
  const usableHeightPx = heightPx - topPadPx - bottomPadPx;
  const usableWidthPx = Math.max(1, plotWidth - rightLabelReservePx - sidePadPx);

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

  const coords = values.map((v, idx) => {
    const x =
      values.length === 1
        ? sidePadPx + usableWidthPx / 2
        : sidePadPx + (idx / (values.length - 1)) * usableWidthPx;
    const normY = hasRange ? (v - minVal) / span : 0.5;
    const y = topPadPx + usableHeightPx * (1 - normY);
    return { x, y };
  });

  const baselineNorm = hasRange ? Math.max(0, Math.min(1, (baselineValue - minVal) / span)) : 0.5;
  const baselineY = topPadPx + usableHeightPx * (1 - baselineNorm);
  const normMax = hasRange ? Math.max(0, Math.min(1, (rawMax - minVal) / span)) : 0.5;
  const normMin = hasRange ? Math.max(0, Math.min(1, (rawMin - minVal) / span)) : 0.5;
  const maxLabelY = Math.max(0, topPadPx + usableHeightPx * (1 - normMax) - 7);
  const minLabelY = Math.min(heightPx - 14, Math.max(0, topPadPx + usableHeightPx * (1 - normMin) - 7));

  const { strokeD, fillD } = useMemo(() => buildMonotoneCubicSvgPaths(coords, heightPx), [coords]);
  const activeIdx =
    selectedIndex !== null ? Math.max(0, Math.min(coords.length - 1, selectedIndex)) : coords.length - 1;
  const activePt = coords[activeIdx] ?? null;

  const pickIndexFromClientX = (clientX: number, rect: DOMRect) => {
    if (points.length === 0) return;
    const drawWidth = Math.max(1, rect.width - rightLabelReservePx);
    const ratio = Math.max(0, Math.min(1, (clientX - rect.left) / drawWidth));
    const idx = points.length === 1 ? 0 : Math.round(ratio * (points.length - 1));
    const clamped = Math.max(0, Math.min(points.length - 1, idx));
    if (clamped !== lastIdxRef.current) {
      lastIdxRef.current = clamped;
      triggerHaptic();
      setSelectedIndex(clamped);
    }
  };

  const hasCostBasis = Boolean(activePoint && activePoint.totalCostPln > 0.005);
  const pnl = activePoint ? activePoint.totalValuePln - activePoint.totalCostPln : 0;
  const isLoss = pnl < -0.005;
  const isProfit = pnl > 0.005;
  const rangeDef = CHART_RANGES.find((r) => r.id === selectedRange);

  return (
    <div className="screen-container">
      <div
        className="vault-scroll"
        style={{ width: '100%', height: '100%', display: 'block' }}
        onScroll={(e) => {
          const top = e.currentTarget.scrollTop;
          const prev = lastScrollTopRef.current;
          if (top <= 48) onScrollCollapsedChanged(false);
          else if (top - prev > 12) onScrollCollapsedChanged(true);
          else if (prev - top > 12) onScrollCollapsedChanged(false);
          lastScrollTopRef.current = top;
        }}
      >
        <div
          className="screen-inner"
          style={{
            height: 'auto',
            minHeight: '100%',
            display: 'flex',
            flexDirection: 'column',
            gap: 16,
          }}
        >
          <div className="vault-header">
            <div className="vault-header-row">
              <h1 className="vault-header-title">Wykres kolekcji</h1>
              <SettingsIconButton onClick={onNavigateToSettings} />
            </div>
          </div>

          {points.length === 0 ? (
            <div
              style={{
                width: '100%',
                height: 260,
                padding: '0 16px',
                display: 'flex',
                alignItems: 'center',
                justifyContent: 'center',
                textAlign: 'center',
                fontSize: 14,
                lineHeight: '20px',
                color: 'var(--apple-muted-label)',
              }}
            >
              Brak snapshotów historycznych. Dodaj karty lub zsynchronizuj ceny w Ustawieniach, aby rozpocząć zapis dzienny.
            </div>
          ) : (
            <div style={{ display: 'flex', flexDirection: 'column', gap: 18 }}>
              {/* Hero header directly on #000000 OLED */}
              {activePoint && (
                <div style={{ display: 'flex', flexDirection: 'column', gap: 4, paddingTop: 4 }}>
                  <span className="tnum" style={{ fontSize: 13, fontWeight: 500, color: 'var(--apple-muted-label)' }}>
                    {formatDateKeyNatural(activePoint.dateKey)}
                  </span>

                  <div className="tnum" style={{ lineHeight: '42px', whiteSpace: 'nowrap' }}>
                    <span
                      style={{
                        fontSize: 38,
                        fontWeight: 700,
                        letterSpacing: -0.8,
                        color: 'var(--text-primary)',
                      }}
                    >
                      {formatPlnNumberOnly(activePoint.totalValuePln)}
                    </span>
                    <span style={{ fontSize: 20, fontWeight: 500, color: 'var(--apple-muted-label)' }}>
                      {' zł'}
                    </span>
                  </div>

                  <div style={{ display: 'flex', alignItems: 'center', gap: 8 }}>
                    {hasMultiplePoints ? (
                      <>
                        <span className="tnum" style={{ fontSize: 14, fontWeight: 600, color: trendColor, transition: 'color 220ms ease' }}>
                          {`${periodDelta > 0.005 ? '+' : ''}${formatPln(periodDelta)}`}
                          {periodDeltaPct !== null
                            ? ` (${periodDeltaPct > 0.005 ? '+' : ''}${periodDeltaPct.toFixed(1).replace('.', ',')}%)`
                            : ''}
                        </span>
                        <span className="tnum" style={{ fontSize: 13, fontWeight: 500, color: 'var(--apple-muted-label)' }}>
                          {rangeDef?.label}
                        </span>
                      </>
                    ) : (
                      <span style={{ fontSize: 12, color: 'var(--apple-muted-label)' }}>
                        Brak porównania w tym okresie
                      </span>
                    )}
                  </div>

                  {(hasCostBasis || isProfit) && (
                    <span className="tnum" style={{ fontSize: 12, color: 'var(--apple-muted-label)' }}>
                      {`${isLoss ? 'Strata' : 'Zysk'} całkowity: ${pnl > 0.005 ? '+' : ''}${formatPln(pnl)}${
                        hasCostBasis ? ` · Koszt: ${formatPln(activePoint.totalCostPln)}` : ''
                      }`}
                    </span>
                  )}
                </div>
              )}

              {/* Interactive SVG Monotone Cubic Chart */}
              <div className="chart-interactive-area">
                <div
                  ref={plotWrapRef}
                  style={{ position: 'relative', flex: 1, width: '100%', cursor: points.length > 1 ? 'crosshair' : 'default' }}
                  onPointerDown={(e) => {
                    if (points.length === 0) return;
                    setIsScrubbing(true);
                    pickIndexFromClientX(e.clientX, e.currentTarget.getBoundingClientRect());
                  }}
                  onPointerMove={(e) => {
                    if (points.length === 0) return;
                    if (e.pointerType === 'mouse' || isScrubbing) {
                      if (!isScrubbing && e.pointerType === 'mouse') setIsScrubbing(true);
                      pickIndexFromClientX(e.clientX, e.currentTarget.getBoundingClientRect());
                    }
                  }}
                  onPointerUp={() => {
                    setIsScrubbing(false);
                    lastIdxRef.current = -1;
                    setSelectedIndex(null);
                  }}
                  onPointerCancel={() => {
                    setIsScrubbing(false);
                    lastIdxRef.current = -1;
                    setSelectedIndex(null);
                  }}
                  onPointerLeave={(e) => {
                    if (e.pointerType === 'mouse') {
                      setIsScrubbing(false);
                      lastIdxRef.current = -1;
                      setSelectedIndex(null);
                    }
                  }}
                >
                  <svg
                    width={plotWidth}
                    height={heightPx}
                    viewBox={`0 0 ${plotWidth} ${heightPx}`}
                    style={{ display: 'block', width: '100%', height: heightPx }}
                  >
                    <defs>
                      <linearGradient id="pv-chart-grad" x1="0" y1={topPadPx} x2="0" y2={heightPx} gradientUnits="userSpaceOnUse">
                        <stop offset="0%" stopColor={trendStrokeHex} stopOpacity="0.20" />
                        <stop offset="100%" stopColor={trendStrokeHex} stopOpacity="0" />
                      </linearGradient>
                    </defs>

                    {/* Dashed baseline */}
                    <line
                      x1={sidePadPx}
                      y1={baselineY}
                      x2={plotWidth - rightLabelReservePx}
                      y2={baselineY}
                      stroke="rgba(142, 142, 147, 0.42)"
                      strokeWidth="1"
                      strokeDasharray="6 5"
                    />

                    {coords.length >= 2 && (
                      <>
                        <path d={fillD} fill="url(#pv-chart-grad)" />
                        <path
                          d={strokeD}
                          fill="none"
                          stroke={trendStrokeHex}
                          strokeWidth="2.5"
                          strokeLinecap="round"
                          strokeLinejoin="round"
                        />
                      </>
                    )}

                    {/* Vertical crosshair while scrubbing */}
                    {activePt && (isScrubbing || activeIdx !== coords.length - 1) && coords.length >= 2 && (
                      <line
                        x1={activePt.x}
                        y1={topPadPx * 0.3}
                        x2={activePt.x}
                        y2={heightPx}
                        stroke="rgba(255, 255, 255, 0.25)"
                        strokeWidth="1"
                      />
                    )}

                    {/* Active point halo + dot */}
                    {activePt && (
                      <>
                        <circle
                          cx={activePt.x}
                          cy={activePt.y}
                          r={isScrubbing ? 13 : coords.length === 1 ? 12 : 10}
                          fill={trendStrokeHex}
                          fillOpacity={isScrubbing ? 0.28 : 0.2}
                        />
                        <circle
                          cx={activePt.x}
                          cy={activePt.y}
                          r={isScrubbing ? 6 : coords.length === 1 ? 5.5 : 5}
                          fill="#FFFFFF"
                        />
                        <circle
                          cx={activePt.x}
                          cy={activePt.y}
                          r={isScrubbing ? 4.2 : coords.length === 1 ? 4 : 3.5}
                          fill={trendStrokeHex}
                        />
                      </>
                    )}
                  </svg>

                  {/* Right-aligned Y-axis min/max labels */}
                  <span
                    className="tnum"
                    style={{
                      position: 'absolute',
                      right: 0,
                      top: maxLabelY,
                      fontSize: 11,
                      fontWeight: 500,
                      color: 'var(--apple-muted-label)',
                      pointerEvents: 'none',
                    }}
                  >
                    {formatPlnNumberOnly(rawMax)}
                  </span>
                  {hasRawRange && Math.abs(minLabelY - maxLabelY) > 19 && (
                    <span
                      className="tnum"
                      style={{
                        position: 'absolute',
                        right: 0,
                        top: minLabelY,
                        fontSize: 11,
                        fontWeight: 500,
                        color: 'var(--apple-muted-label)',
                        pointerEvents: 'none',
                      }}
                    >
                      {formatPlnNumberOnly(rawMin)}
                    </span>
                  )}
                </div>

                {/* X-axis short dates */}
                <div
                  style={{
                    marginTop: 10,
                    paddingRight: rightLabelReservePx,
                    display: 'flex',
                    justifyContent: points.length === 1 ? 'center' : 'space-between',
                    fontSize: 11,
                    fontWeight: 500,
                    color: 'var(--apple-muted-label)',
                  }}
                  className="tnum"
                >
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

              <LiquidSegmentedControl
                options={CHART_RANGES.map((r) => r.label)}
                selectedIndex={Math.max(0, CHART_RANGES.findIndex((r) => r.id === selectedRange))}
                onSelect={(idx) => {
                  setIsScrubbing(false);
                  setSelectedIndex(null);
                  setSelectedRange(CHART_RANGES[idx].id);
                }}
                height={38}
              />
            </div>
          )}
        </div>
      </div>
    </div>
  );
};
