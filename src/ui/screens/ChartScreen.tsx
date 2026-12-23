import { useEffect, useMemo, useRef, useState } from 'preact/hooks';
import {
  CHART_RANGE_INFO,
  CHART_RANGES,
  deleteSnapshot,
  formatDateKeyShort,
  formatPln,
  localDateKey,
  useChartPoints,
  usePortfolioSummary,
  type ChartPoint,
  type ChartRange,
} from '../../core';
import { ChevronDownIcon, ChevronUpIcon, SettingsIcon, TrashIcon } from '../components/Icons';

interface ChartScreenProps {
  onOpenSettings: () => void;
  onScrollCollapsedChanged?: (collapsed: boolean) => void;
}

const SWIPE_DELETE_THRESHOLD = 76;

function SnapshotRow({
  point,
  isToday,
  onRequestDelete,
}: {
  point: ChartPoint;
  isToday: boolean;
  onRequestDelete: (pt: ChartPoint) => void;
}) {
  const [offsetX, setOffsetX] = useState(0);
  const [dragging, setDragging] = useState(false);
  const dragRef = useRef<{
    startX: number;
    startY: number;
    decided: boolean;
    active: boolean;
  } | null>(null);

  const onTouchStart = (e: TouchEvent) => {
    if (isToday || e.touches.length !== 1) return;
    const t = e.touches[0];
    dragRef.current = { startX: t.clientX, startY: t.clientY, decided: false, active: false };
  };

  const onTouchMove = (e: TouchEvent) => {
    const d = dragRef.current;
    if (!d || isToday || e.touches.length !== 1) return;
    const t = e.touches[0];
    const dx = t.clientX - d.startX;
    const dy = t.clientY - d.startY;
    if (!d.decided) {
      if (Math.abs(dx) < 8 && Math.abs(dy) < 8) return;
      d.decided = true;
      d.active = dx < 0 && Math.abs(dx) > Math.abs(dy) * 1.2;
      if (!d.active) {
        dragRef.current = null;
        return;
      }
      setDragging(true);
    }
    if (e.cancelable) e.preventDefault();
    const clamped = Math.max(-116, Math.min(0, dx));
    setOffsetX(clamped);
  };

  const onTouchEnd = () => {
    const d = dragRef.current;
    dragRef.current = null;
    if (!d || !d.active) return;
    const triggered = offsetX <= -SWIPE_DELETE_THRESHOLD;
    setDragging(false);
    setOffsetX(0);
    if (triggered) {
      onRequestDelete(point);
    }
  };

  return (
    <div className="snapshot-swipe-wrap">
      {!isToday && (
        <div className="snapshot-swipe-bg" style={{ opacity: offsetX < -4 ? 1 : 0 }}>
          <TrashIcon size={16} />
          <span>Usuń</span>
        </div>
      )}
      <div
        className="vault-card snapshot-swipe-fg"
        style={{
          display: 'flex',
          alignItems: 'center',
          justifyContent: 'space-between',
          padding: '10px 14px',
          transform: `translateX(${offsetX}px)`,
          transition: dragging ? 'none' : 'transform 0.2s cubic-bezier(0.22, 1, 0.36, 1)',
        }}
        onTouchStart={onTouchStart}
        onTouchMove={onTouchMove}
        onTouchEnd={onTouchEnd}
        onTouchCancel={onTouchEnd}
      >
        <span style={{ fontSize: '13px', fontWeight: 500, color: 'var(--text-primary)' }}>
          {point.displayDate}
        </span>
        <div style={{ display: 'flex', alignItems: 'center', gap: '8px' }}>
          <span
            className="tabular"
            style={{
              fontSize: '13px',
              fontWeight: 600,
              color: point.totalValuePln > 0 ? 'var(--green)' : 'var(--text-muted)',
            }}
          >
            {point.totalValuePln > 0 ? formatPln(point.totalValuePln) : '—'}
          </span>
          {!isToday && (
            <button
              type="button"
              aria-label="Usuń snapshot"
              style={{
                width: '30px',
                height: '30px',
                display: 'inline-flex',
                alignItems: 'center',
                justifyContent: 'center',
                color: 'var(--red)',
              }}
              onClick={() => onRequestDelete(point)}
            >
              <TrashIcon size={18} />
            </button>
          )}
        </div>
      </div>
    </div>
  );
}

export function ChartScreen({ onOpenSettings, onScrollCollapsedChanged }: ChartScreenProps) {
  const summary = usePortfolioSummary();
  const points = useChartPoints();
  const [range, setRange] = useState<ChartRange>('D30');
  const [scrubIdx, setScrubIdx] = useState<number | null>(null);
  const [snapshotsExpanded, setSnapshotsExpanded] = useState(false);
  const [snapshotToDelete, setSnapshotToDelete] = useState<ChartPoint | null>(null);

  const canvasBoxRef = useRef<HTMLDivElement>(null);
  const [boxSize, setBoxSize] = useState({ width: 320, height: 180 });

  const hasChartData = (points?.length ?? 0) > 0;

  useEffect(() => {
    const el = canvasBoxRef.current;
    if (!el) return;
    const update = () => {
      const rect = el.getBoundingClientRect();
      if (rect.width > 0 && rect.height > 0) {
        setBoxSize({ width: Math.round(rect.width), height: Math.round(rect.height) });
      }
    };
    update();
    if (typeof ResizeObserver === 'undefined') return;
    const ro = new ResizeObserver(update);
    ro.observe(el);
    return () => ro.disconnect();
  }, [hasChartData]);

  const todayKey = localDateKey();

  useEffect(() => {
    if (!onScrollCollapsedChanged) return;
    let lastY = window.scrollY;
    let collapsed = false;
    onScrollCollapsedChanged(false);
    const onScroll = () => {
      const y = window.scrollY;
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
    window.addEventListener('scroll', onScroll, { passive: true });
    return () => {
      window.removeEventListener('scroll', onScroll);
      onScrollCollapsedChanged(false);
    };
  }, [onScrollCollapsedChanged]);

  const visiblePoints = useMemo(() => {
    if (!points || points.length === 0) return [];
    const sorted = [...points].sort((a, b) => a.dateKey.localeCompare(b.dateKey));
    const days = CHART_RANGE_INFO[range].days;
    if (days == null) return sorted;
    const cutoff = Date.now() - days * 86_400_000;
    const filtered = sorted.filter((p) => {
      const t = Date.parse(p.dateKey);
      return Number.isFinite(t) ? t >= cutoff : true;
    });
    return filtered.length > 0 ? filtered : sorted.slice(-1);
  }, [points, range]);

  const activePoint: ChartPoint | null =
    scrubIdx != null && visiblePoints[scrubIdx]
      ? visiblePoints[scrubIdx]
      : visiblePoints.length > 0
        ? visiblePoints[visiblePoints.length - 1]
        : null;

  const currentVal = activePoint ? activePoint.totalValuePln : (summary?.totalValuePln ?? 0);
  const currentCost = activePoint ? activePoint.totalCostPln : (summary?.totalCostPln ?? 0);
  const hasCost = currentCost > 0.005;
  const diff = currentVal - currentCost;
  const isProfit = hasCost && diff > 0.005;
  const isLoss = hasCost && diff < -0.005;
  const pnlPct = hasCost ? (diff / currentCost) * 100 : null;

  const lineColor = isProfit ? '#34d399' : isLoss ? '#f87171' : '#fafafa';

  const { minVal, maxVal, hasRange, linePath, areaPath, coords, gridYs, W, H, sidePad } = useMemo(() => {
    const width = Math.max(120, boxSize.width);
    const height = Math.max(120, boxSize.height);
    const topPad = 14;
    const bottomPad = 14;
    const padX = 12;
    const usableH = Math.max(1, height - topPad - bottomPad);
    const usableW = Math.max(1, width - padX * 2);

    const gYs = [0, 1, 2, 3].map((i) => topPad + (usableH / 3) * i);

    if (visiblePoints.length === 0) {
      return {
        minVal: 0,
        maxVal: 0,
        hasRange: false,
        linePath: '',
        areaPath: '',
        coords: [] as Array<{ x: number; y: number }>,
        gridYs: gYs,
        W: width,
        H: height,
        sidePad: padX,
      };
    }

    const vals = visiblePoints.map((p) => p.totalValuePln);
    const rawMin = Math.min(...vals);
    const rawMax = Math.max(...vals);
    const rawSpan = rawMax - rawMin;
    const mean = vals.reduce((a, b) => a + b, 0) / vals.length;
    const rangeExists = rawSpan > 0.001;

    // Android v1.11.3 realistic Y-axis domain so small fluctuations don't fill 100% height
    let domainMin = rawMin;
    let domainMax = rawMax;
    if (vals.length >= 2) {
      if (mean > 0 && rawSpan < mean * 0.05) {
        domainMin = Math.max(0, mean * 0.975);
        domainMax = mean * 1.025;
      } else if (rangeExists) {
        const pad = rawSpan * 0.15;
        domainMin = Math.max(0, rawMin - pad);
        domainMax = rawMax + pad;
      } else {
        domainMin = Math.max(0, rawMin - 1);
        domainMax = rawMax + 1;
      }
    }
    const domainSpan = Math.max(0.001, domainMax - domainMin);

    const pts = vals.map((v, i) => {
      const x = vals.length === 1 ? width / 2 : padX + (i / (vals.length - 1)) * usableW;
      const normY = vals.length === 1 ? 0.5 : (v - domainMin) / domainSpan;
      const y = topPad + usableH * (1 - normY);
      return { x, y };
    });

    let stroke = '';
    let fill = '';
    if (pts.length >= 2) {
      stroke = pts.map((pt, i) => `${i === 0 ? 'M' : 'L'} ${pt.x.toFixed(1)} ${pt.y.toFixed(1)}`).join(' ');
      fill = `${stroke} L ${pts[pts.length - 1].x.toFixed(1)} ${height} L ${pts[0].x.toFixed(1)} ${height} Z`;
    }

    return {
      minVal: rawMin,
      maxVal: rawMax,
      hasRange: rangeExists,
      linePath: stroke,
      areaPath: fill,
      coords: pts,
      gridYs: gYs,
      W: width,
      H: height,
      sidePad: padX,
    };
  }, [visiblePoints, boxSize.width, boxSize.height]);

  const selectedDotIdx =
    scrubIdx != null && coords[scrubIdx]
      ? scrubIdx
      : coords.length === 1
        ? 0
        : null;

  const handlePointer = (clientX: number, rect: DOMRect) => {
    if (visiblePoints.length === 0) return;
    if (visiblePoints.length === 1) {
      setScrubIdx(0);
      return;
    }
    const rel = Math.max(0, Math.min(1, (clientX - rect.left) / rect.width));
    const idx = Math.round(rel * (visiblePoints.length - 1));
    setScrubIdx(Math.max(0, Math.min(visiblePoints.length - 1, idx)));
  };

  return (
    <div className="app-shell">
      <header className="screen-header">
        <div style={{ minWidth: 0, flex: 1 }}>
          <h1 className="screen-title">Wykres kolekcji</h1>
          <div className="screen-subtitle">Codzienne snapshoty wartości i ilości</div>
        </div>
        <button type="button" className="icon-btn round mobile-only" onClick={onOpenSettings} aria-label="Ustawienia">
          <SettingsIcon size={20} />
        </button>
      </header>

      <div className="container">
        {/* Selected day inspection card (Android v1.11.3: date, value + % badge pill, P&L · Koszt) */}
        {visiblePoints.length > 0 && (
          <div className="vault-card" style={{ padding: '14px 16px' }}>
            <div style={{ fontSize: '12px', color: 'var(--text-muted)', fontWeight: 600 }}>
              {activePoint ? formatDateKeyShort(activePoint.dateKey) : 'Wartość'}
            </div>
            <div style={{ display: 'flex', alignItems: 'center', justifyContent: 'space-between', gap: '10px', marginTop: '4px', flexWrap: 'wrap' }}>
              <div
                className="tabular"
                style={{
                  fontSize: '26px',
                  fontWeight: 800,
                  color: isProfit ? 'var(--green)' : isLoss ? 'var(--red)' : 'var(--text-primary)',
                  lineHeight: 1.15,
                }}
              >
                {formatPln(currentVal)}
              </div>
              {pnlPct != null && (
                <span
                  className={`tabular chart-pct-badge ${
                    isProfit ? 'chart-pct-badge--profit' : isLoss ? 'chart-pct-badge--loss' : 'chart-pct-badge--neutral'
                  }`}
                >
                  {pnlPct > 0 ? '+' : ''}
                  {pnlPct.toFixed(1).replace('.', ',')}%
                </span>
              )}
            </div>
            {(hasCost || isProfit) && (
              <div
                className="tabular"
                style={{
                  fontSize: '12px',
                  fontWeight: 600,
                  marginTop: '6px',
                  color: isProfit ? 'var(--green)' : isLoss ? 'var(--red)' : 'var(--text-secondary)',
                }}
              >
                {isLoss ? 'Strata' : 'Zysk'}: {diff > 0.005 ? '+' : ''}
                {formatPln(diff)}
                {hasCost && ` · Koszt: ${formatPln(currentCost)}`}
              </div>
            )}
          </div>
        )}

        {/* Interactive Line / Area Chart Card (matches Android ChartScreen.kt) */}
        <div className="vault-card" style={{ padding: '16px', display: 'flex', flexDirection: 'column', gap: '6px', minHeight: '260px' }}>
          {visiblePoints.length === 0 ? (
            <div
              style={{
                flex: 1,
                minHeight: '220px',
                display: 'flex',
                alignItems: 'center',
                justifyContent: 'center',
                color: 'var(--text-secondary)',
                fontSize: '13px',
                lineHeight: 1.45,
                textAlign: 'center',
                padding: '0 12px',
              }}
            >
              Brak snapshotów historycznych. Dodaj karty lub zsynchronizuj ceny w Ustawieniach, aby rozpocząć zapis dzienny.
            </div>
          ) : (
            <>
              <div style={{ display: 'flex', justifyContent: 'space-between', alignItems: 'center', fontSize: '11px', color: 'var(--text-muted)' }}>
                <span className="tabular">{formatPln(maxVal)}</span>
                {hasRange && <span className="tabular">min: {formatPln(minVal)}</span>}
              </div>

              <div ref={canvasBoxRef} style={{ width: '100%', height: '184px', position: 'relative' }}>
                <svg
                  width={W}
                  height={H}
                  viewBox={`0 0 ${W} ${H}`}
                  style={{ width: '100%', height: '100%', touchAction: 'none', display: 'block' }}
                  onPointerDown={(e) => handlePointer(e.clientX, e.currentTarget.getBoundingClientRect())}
                  onPointerMove={(e) => {
                    if (e.buttons > 0 || e.pointerType === 'touch') {
                      handlePointer(e.clientX, e.currentTarget.getBoundingClientRect());
                    }
                  }}
                  onPointerUp={() => setScrubIdx(null)}
                  onPointerCancel={() => setScrubIdx(null)}
                >
                  <defs>
                    <linearGradient id="chartGrad" x1="0" y1="0" x2="0" y2="1">
                      <stop offset="0%" stop-color={lineColor} stop-opacity="0.28" />
                      <stop offset="100%" stop-color={lineColor} stop-opacity="0" />
                    </linearGradient>
                  </defs>

                  {/* Dashed reference grid lines */}
                  {gridYs.map((y, idx) => (
                    <line
                      key={idx}
                      x1="0"
                      y1={y}
                      x2={W}
                      y2={y}
                      stroke="#27272a"
                      stroke-width="1"
                      stroke-dasharray="6 6"
                    />
                  ))}

                  {/* Single-point subtle horizontal line */}
                  {coords.length === 1 && (
                    <line
                      x1={sidePad}
                      y1={coords[0].y}
                      x2={W - sidePad}
                      y2={coords[0].y}
                      stroke={lineColor}
                      stroke-opacity="0.3"
                      stroke-width="1.25"
                      stroke-dasharray="6 5"
                    />
                  )}

                  {/* Multi-point area + line */}
                  {coords.length >= 2 && (
                    <>
                      <path d={areaPath} fill="url(#chartGrad)" />
                      <path
                        d={linePath}
                        fill="none"
                        stroke={lineColor}
                        stroke-width="2.5"
                        stroke-linecap="round"
                        stroke-linejoin="round"
                      />
                    </>
                  )}

                  {/* Vertical guide only while scrubbing multiple points */}
                  {scrubIdx != null && coords.length > 1 && coords[scrubIdx] && (
                    <line
                      x1={coords[scrubIdx].x}
                      y1="0"
                      x2={coords[scrubIdx].x}
                      y2={H}
                      stroke={lineColor}
                      stroke-opacity="0.35"
                      stroke-width="1"
                    />
                  )}

                  {/* Minimal data point markers */}
                  {coords.map((pt, idx) =>
                    idx === selectedDotIdx ? (
                      <circle key={idx} cx={pt.x} cy={pt.y} r="3.5" fill={lineColor} />
                    ) : (
                      <circle key={idx} cx={pt.x} cy={pt.y} r="2" fill={lineColor} fill-opacity="0.6" />
                    ),
                  )}
                </svg>
              </div>

              {/* X-axis date labels */}
              <div
                style={{
                  display: 'flex',
                  justifyContent: visiblePoints.length === 1 ? 'center' : 'space-between',
                  alignItems: 'center',
                  fontSize: '11px',
                  color: 'var(--text-muted)',
                  marginTop: '2px',
                }}
              >
                <span>{formatDateKeyShort(visiblePoints[0].dateKey)}</span>
                {visiblePoints.length > 2 && (
                  <span>{formatDateKeyShort(visiblePoints[Math.floor(visiblePoints.length / 2)].dateKey)}</span>
                )}
                {visiblePoints.length > 1 && (
                  <span>{formatDateKeyShort(visiblePoints[visiblePoints.length - 1].dateKey)}</span>
                )}
              </div>
            </>
          )}
        </div>

        {/* Time range selector (unified app tag design) */}
        <div style={{ display: 'flex', gap: '8px', flexWrap: 'wrap' }}>
          {CHART_RANGES.map((r) => (
            <button
              key={r}
              type="button"
              className={`option-chip${range === r ? ' active' : ''}`}
              style={{
                background: range === r ? 'var(--text-primary)' : 'var(--surface)',
              }}
              onClick={() => {
                setRange(r);
                setScrubIdx(null);
              }}
            >
              {CHART_RANGE_INFO[r].label}
            </button>
          ))}
        </div>

        {/* Collapsible snapshot history list (no item count; trash icon for non-today entries) */}
        {visiblePoints.length > 0 && (
          <>
            <button
              type="button"
              className="vault-card"
              style={{
                width: '100%',
                display: 'flex',
                alignItems: 'center',
                justifyContent: 'space-between',
                padding: '12px 14px',
              }}
              onClick={() => setSnapshotsExpanded((v) => !v)}
            >
              <span style={{ fontSize: '15px', fontWeight: 600 }}>
                Zapisane snapshoty ({visiblePoints.length})
              </span>
              <span style={{ color: 'var(--text-secondary)' }}>
                {snapshotsExpanded ? <ChevronUpIcon size={20} /> : <ChevronDownIcon size={20} />}
              </span>
            </button>

            <div className={`collapse-grid${snapshotsExpanded ? ' open' : ''}`}>
              <div className="collapse-inner">
                <div style={{ display: 'flex', flexDirection: 'column', gap: '8px', paddingTop: '2px' }}>
                  {[...visiblePoints].reverse().slice(0, 10).map((pt) => (
                    <SnapshotRow
                      key={pt.dateKey}
                      point={pt}
                      isToday={pt.dateKey === todayKey}
                      onRequestDelete={setSnapshotToDelete}
                    />
                  ))}
                </div>
              </div>
            </div>
          </>
        )}
      </div>

      {/* Delete confirmation dialog (VaultSurface neutral gray) */}
      {snapshotToDelete && (
        <div className="dialog-backdrop" onClick={() => setSnapshotToDelete(null)}>
          <div className="dialog-box" onClick={(e) => e.stopPropagation()}>
            <h3 style={{ margin: '0 0 8px', fontSize: '18px' }}>Usuń snapshot?</h3>
            <p style={{ margin: '0 0 18px', fontSize: '14px', color: 'var(--text-secondary)' }}>
              Usunąć zapis z dnia {snapshotToDelete.displayDate}?
            </p>
            <div style={{ display: 'flex', gap: '8px', justifyContent: 'flex-end' }}>
              <button
                type="button"
                className="pill-btn outline"
                style={{ color: 'var(--text-secondary)', borderColor: 'transparent' }}
                onClick={() => setSnapshotToDelete(null)}
              >
                Anuluj
              </button>
              <button
                type="button"
                className="pill-btn danger"
                onClick={async () => {
                  const key = snapshotToDelete.dateKey;
                  setSnapshotToDelete(null);
                  await deleteSnapshot(key);
                }}
              >
                Usuń
              </button>
            </div>
          </div>
        </div>
      )}
    </div>
  );
}
