import { useMemo, useState } from 'preact/hooks';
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

  const todayKey = localDateKey();

  const visiblePoints = useMemo(() => {
    if (!points || points.length === 0) return [];
    const days = CHART_RANGE_INFO[range].days;
    if (days == null) return points;
    const cutoff = Date.now() - days * 86_400_000;
    const filtered = points.filter((p) => {
      const t = Date.parse(p.dateKey);
      return Number.isFinite(t) ? t >= cutoff : true;
    });
    return filtered.length > 0 ? filtered : points.slice(-1);
  }, [points, range]);

  const activePoint: ChartPoint | null =
    scrubIdx != null && visiblePoints[scrubIdx]
      ? visiblePoints[scrubIdx]
      : visiblePoints.length > 0
        ? visiblePoints[visiblePoints.length - 1]
        : null;

  const currentVal = activePoint ? activePoint.totalValuePln : (summary?.totalValuePln ?? 0);
  const currentCost = activePoint ? activePoint.totalCostPln : (summary?.totalCostPln ?? 0);
  const diff = currentVal - currentCost;
  const isProfit = diff >= 0;

  // SVG geometry
  const W = 320;
  const H = 160;
  const PAD = 10;

  const { linePath, areaPath, coords } = useMemo(() => {
    if (visiblePoints.length === 0) {
      return { linePath: '', areaPath: '', coords: [] as Array<{ x: number; y: number }> };
    }
    const vals = visiblePoints.map((p) => p.totalValuePln);
    const min = Math.min(...vals);
    const max = Math.max(...vals);
    const span = max - min || 1;
    const pts = visiblePoints.map((p, i) => {
      const x = visiblePoints.length === 1 ? W / 2 : PAD + (i / (visiblePoints.length - 1)) * (W - PAD * 2);
      const y = H - PAD - ((p.totalValuePln - min) / span) * (H - PAD * 2);
      return { x, y };
    });
    const d = pts.map((pt, i) => `${i === 0 ? 'M' : 'L'} ${pt.x.toFixed(1)} ${pt.y.toFixed(1)}`).join(' ');
    const area = `${d} L ${pts[pts.length - 1].x.toFixed(1)} ${H} L ${pts[0].x.toFixed(1)} ${H} Z`;
    return { linePath: d, areaPath: area, coords: pts };
  }, [visiblePoints]);

  const strokeColor = visiblePoints.length === 0 ? '#a1a1aa' : isProfit ? '#34d399' : '#f87171';

  const handlePointer = (clientX: number, rect: DOMRect) => {
    if (visiblePoints.length === 0) return;
    const rel = Math.max(0, Math.min(1, (clientX - rect.left) / rect.width));
    const idx = Math.round(rel * (visiblePoints.length - 1));
    setScrubIdx(idx);
  };

  return (
    <div className="app-shell">
      <header className="screen-header">
        <div style={{ minWidth: 0, flex: 1 }}>
          <h1 className="screen-title">Wykres kolekcji</h1>
          <div className="screen-subtitle">Codzienne snapshoty wartości i ilości</div>
        </div>
        <button type="button" className="icon-btn" onClick={onOpenSettings} aria-label="Ustawienia">
          <SettingsIcon size={20} />
        </button>
      </header>

      <div className="container">
        {/* Selected day inspection card — hidden when empty (matches Android v1.5.4+) */}
        {visiblePoints.length > 0 && (
          <div className="vault-card" style={{ padding: '14px 16px' }}>
            <div style={{ display: 'flex', justifyContent: 'space-between', alignItems: 'flex-start', gap: '8px' }}>
              <div>
                <div style={{ fontSize: '12px', color: 'var(--text-muted)', fontWeight: 600 }}>
                  {activePoint ? `Wartość (${formatDateKeyShort(activePoint.dateKey)})` : 'Wartość'}
                </div>
                <div
                  className="tabular"
                  style={{
                    fontSize: '26px',
                    fontWeight: 800,
                    marginTop: '4px',
                    color: currentVal === 0 ? 'var(--text-primary)' : isProfit ? 'var(--green)' : 'var(--red)',
                  }}
                >
                  {formatPln(currentVal)}
                </div>
              </div>

              <div style={{ textAlign: 'right' }}>
                <div style={{ fontSize: '12px', color: 'var(--text-muted)', fontWeight: 600 }}>
                  {isProfit ? 'Zysk' : 'Strata'}
                </div>
                <div
                  className="tabular"
                  style={{
                    fontSize: '15px',
                    fontWeight: 700,
                    marginTop: '6px',
                    color: isProfit ? 'var(--green)' : 'var(--red)',
                  }}
                >
                  {formatPln(Math.abs(diff))}
                </div>
              </div>
            </div>
          </div>
        )}

        {/* Chart Canvas (neutral gray border) */}
        <div className="vault-card" style={{ padding: '16px' }}>
          {visiblePoints.length === 0 ? (
            <div
              style={{
                height: 200,
                display: 'flex',
                alignItems: 'center',
                justifyContent: 'center',
                color: 'var(--text-muted)',
                fontSize: '13px',
                textAlign: 'center',
              }}
            >
              Brak snapshotów do wyświetlenia
            </div>
          ) : (
            <svg
              viewBox={`0 0 ${W} ${H}`}
              style={{ width: '100%', height: '200px', touchAction: 'none', display: 'block' }}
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
                  <stop offset="0%" stopColor={strokeColor} stopOpacity="0.28" />
                  <stop offset="100%" stopColor={strokeColor} stopOpacity="0.0" />
                </linearGradient>
              </defs>
              <path d={areaPath} fill="url(#chartGrad)" />
              <path d={linePath} fill="none" stroke={strokeColor} strokeWidth="2.5" strokeLinecap="round" strokeLinejoin="round" />
              {scrubIdx != null && coords[scrubIdx] && (
                <circle cx={coords[scrubIdx].x} cy={coords[scrubIdx].y} r="4.5" fill={strokeColor} stroke="#000" strokeWidth="2" />
              )}
            </svg>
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

      {/* Delete confirmation dialog (VaultSurface gray) */}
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
