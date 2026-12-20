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
}

export function ChartScreen({ onOpenSettings }: ChartScreenProps) {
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
    const min = Math.min(...vals);
    const max = Math.max(...vals);
    const rangeExists = max - min > 0.001;
    const span = rangeExists ? max - min : 1;

    const pts = vals.map((v, i) => {
      const x = vals.length === 1 ? width / 2 : padX + (i / (vals.length - 1)) * usableW;
      const normY = rangeExists ? (v - min) / span : 0.5;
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
      minVal: min,
      maxVal: max,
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
        <button type="button" className="icon-btn round" onClick={onOpenSettings} aria-label="Ustawienia">
          <SettingsIcon size={20} />
        </button>
      </header>

      <div className="container">
        {/* Selected day inspection card — hidden when empty (matches Android v1.5.4+) */}
        {visiblePoints.length > 0 && (
          <div className="vault-card" style={{ padding: '14px 16px' }}>
            <div style={{ fontSize: '12px', color: 'var(--text-muted)', fontWeight: 600 }}>
              {activePoint ? `Wartość (${formatDateKeyShort(activePoint.dateKey)})` : 'Wartość'}
            </div>
            <div
              className="tabular"
              style={{
                fontSize: '26px',
                fontWeight: 800,
                marginTop: '4px',
                color: isProfit ? 'var(--green)' : isLoss ? 'var(--red)' : 'var(--text-primary)',
              }}
            >
              {formatPln(currentVal)}
            </div>
            {(hasCost || isProfit) && (
              <div
                className="tabular"
                style={{
                  fontSize: '12px',
                  fontWeight: 600,
                  marginTop: '6px',
                  color: isProfit ? 'var(--green)' : isLoss ? 'var(--red)' : 'var(--text-primary)',
                }}
              >
                {isLoss ? 'Strata' : 'Zysk'}: {diff > 0.005 ? '+' : ''}
                {formatPln(diff)}
                {pnlPct != null && ` (${pnlPct > 0 ? '+' : ''}${pnlPct.toFixed(1)}%)`}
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
                      <stop offset="0%" stopColor={lineColor} stopOpacity="0.28" />
                      <stop offset="100%" stopColor={lineColor} stopOpacity="0.0" />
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
                      strokeWidth="1"
                      strokeDasharray="6 6"
                    />
                  ))}

                  {/* Single-point guide line + halo */}
                  {coords.length === 1 && (
                    <>
                      <line
                        x1={sidePad}
                        y1={coords[0].y}
                        x2={W - sidePad}
                        y2={coords[0].y}
                        stroke={lineColor}
                        strokeOpacity="0.35"
                        strokeWidth="1.5"
                        strokeDasharray="6 5"
                      />
                      <circle cx={coords[0].x} cy={coords[0].y} r="13" fill={lineColor} fillOpacity="0.2" />
                    </>
                  )}

                  {/* Multi-point area + line */}
                  {coords.length >= 2 && (
                    <>
                      <path d={areaPath} fill="url(#chartGrad)" />
                      <path
                        d={linePath}
                        fill="none"
                        stroke={lineColor}
                        strokeWidth="2.5"
                        strokeLinecap="round"
                        strokeLinejoin="round"
                      />
                    </>
                  )}

                  {/* Vertical selection guide */}
                  {selectedDotIdx != null && coords[selectedDotIdx] && (
                    <line
                      x1={coords[selectedDotIdx].x}
                      y1="0"
                      x2={coords[selectedDotIdx].x}
                      y2={H}
                      stroke={lineColor}
                      strokeOpacity="0.45"
                      strokeWidth="1.5"
                    />
                  )}

                  {/* Data point markers */}
                  {coords.map((pt, idx) =>
                    idx === selectedDotIdx ? (
                      <g key={idx}>
                        <circle cx={pt.x} cy={pt.y} r="7.5" fill="#000000" />
                        <circle cx={pt.x} cy={pt.y} r="5" fill={lineColor} />
                      </g>
                    ) : (
                      <circle key={idx} cx={pt.x} cy={pt.y} r="2.75" fill={lineColor} fillOpacity="0.72" />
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
                  {[...visiblePoints].reverse().slice(0, 10).map((pt) => {
                    const isToday = pt.dateKey === todayKey;
                    return (
                      <div
                        key={pt.dateKey}
                        className="vault-card"
                        style={{
                          display: 'flex',
                          alignItems: 'center',
                          justifyContent: 'space-between',
                          padding: '10px 14px',
                        }}
                      >
                        <span style={{ fontSize: '13px', fontWeight: 500, color: 'var(--text-primary)' }}>
                          {pt.displayDate}
                        </span>
                        <div style={{ display: 'flex', alignItems: 'center', gap: '8px' }}>
                          <span
                            className="tabular"
                            style={{
                              fontSize: '13px',
                              fontWeight: 600,
                              color: pt.totalValuePln > 0 ? 'var(--green)' : 'var(--text-muted)',
                            }}
                          >
                            {pt.totalValuePln > 0 ? formatPln(pt.totalValuePln) : '—'}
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
                              onClick={() => setSnapshotToDelete(pt)}
                            >
                              <TrashIcon size={18} />
                            </button>
                          )}
                        </div>
                      </div>
                    );
                  })}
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
