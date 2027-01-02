import React, { useId, useMemo, useRef, useState } from 'react';
import { buildMonotoneCubicPath } from '../domain/models';
import { formatDateKeyShort, formatPriceNumber } from '../utils/formatters';

export interface LineChartPoint {
  dateKey: string;
  value: number;
}

interface MonotoneChartProps {
  points: LineChartPoint[];
  trendColor: string;
  height?: number;
  selectedIndex?: number | null;
  onSelectIndex?: (idx: number | null) => void;
}

export const MonotoneChart: React.FC<MonotoneChartProps> = ({
  points,
  trendColor,
  height = 200,
  selectedIndex = null,
  onSelectIndex,
}) => {
  const gradId = useId().replace(/:/g, '_');
  const svgRef = useRef<SVGSVGElement | null>(null);
  const [hovering, setHovering] = useState(false);

  const viewW = 600;
  const viewH = Math.max(120, height);
  const padLeft = 6;
  const padRight = 64;
  const padTop = 14;
  const padBottom = 14;
  const plotW = viewW - padLeft - padRight;
  const plotH = viewH - padTop - padBottom;

  const stats = useMemo(() => {
    const vals = points.map((p) => p.value);
    const rawMin = vals.length ? Math.min(...vals) : 0;
    const rawMax = vals.length ? Math.max(...vals) : 1;
    const rawSpan = rawMax - rawMin;
    const mean = vals.length ? vals.reduce((a, b) => a + b, 0) / vals.length : 0;
    let minVal = 0;
    let maxVal = 1;
    if (mean > 0 && rawSpan < mean * 0.05) {
      minVal = Math.max(0, mean * 0.975);
      maxVal = mean * 1.025;
    } else if (rawSpan > 0.001) {
      const margin = rawSpan * 0.16;
      minVal = Math.max(0, rawMin - margin);
      maxVal = rawMax + margin;
    } else {
      minVal = Math.max(0, rawMin - 1);
      maxVal = rawMax + 1;
    }
    const span = maxVal - minVal > 0.001 ? maxVal - minVal : 1;
    const toY = (v: number) => padTop + (1 - (v - minVal) / span) * plotH;
    const toX = (idx: number) =>
      points.length <= 1 ? padLeft + plotW / 2 : padLeft + (idx / (points.length - 1)) * plotW;

    const coords = points.map((p, i) => ({ x: toX(i), y: toY(p.value) }));
    const linePath = buildMonotoneCubicPath(coords);
    const areaPath =
      coords.length >= 2
        ? `${linePath} L ${coords[coords.length - 1].x.toFixed(2)} ${(padTop + plotH).toFixed(2)} L ${coords[0].x.toFixed(2)} ${(padTop + plotH).toFixed(2)} Z`
        : '';

    return {
      rawMin,
      rawMax,
      baseY: toY(points[0]?.value ?? 0),
      minY: toY(rawMin),
      maxY: toY(rawMax),
      coords,
      linePath,
      areaPath,
    };
  }, [points, plotW, plotH]);

  const activeIdx =
    selectedIndex != null && selectedIndex >= 0 && selectedIndex < points.length
      ? selectedIndex
      : points.length - 1;
  const activeCoord = stats.coords[activeIdx];

  const handlePointer = (clientX: number) => {
    if (!svgRef.current || points.length < 2 || !onSelectIndex) return;
    const rect = svgRef.current.getBoundingClientRect();
    const relX = ((clientX - rect.left) / rect.width) * viewW;
    const ratio = Math.min(1, Math.max(0, (relX - padLeft) / plotW));
    const idx = Math.round(ratio * (points.length - 1));
    onSelectIndex(idx);
  };

  if (points.length === 0) return null;

  return (
    <div style={{ width: '100%' }}>
      <svg
        ref={svgRef}
        viewBox={`0 0 ${viewW} ${viewH}`}
        style={{ width: '100%', height: `${height}px`, display: 'block', touchAction: 'none', cursor: points.length >= 2 ? 'crosshair' : 'default' }}
        onPointerDown={(e) => {
          setHovering(true);
          handlePointer(e.clientX);
        }}
        onPointerMove={(e) => {
          if (e.buttons > 0 || hovering || e.pointerType === 'mouse') {
            handlePointer(e.clientX);
          }
        }}
        onPointerUp={() => {
          setHovering(false);
        }}
        onPointerLeave={() => {
          setHovering(false);
          onSelectIndex?.(null);
        }}
      >
        <defs>
          <linearGradient id={gradId} x1="0" y1="0" x2="0" y2="1">
            <stop offset="0%" stopColor={trendColor} stopOpacity="0.28" />
            <stop offset="100%" stopColor={trendColor} stopOpacity="0" />
          </linearGradient>
        </defs>

        {/* Baseline dashed line */}
        {points.length >= 2 && (
          <line
            x1={padLeft}
            x2={padLeft + plotW}
            y1={stats.baseY}
            y2={stats.baseY}
            stroke="rgba(255,255,255,0.22)"
            strokeWidth="1.2"
            strokeDasharray="5 5"
          />
        )}

        {/* Gradient area */}
        {stats.areaPath && <path d={stats.areaPath} fill={`url(#${gradId})`} />}

        {/* Smooth curve */}
        {points.length >= 2 && (
          <path
            d={stats.linePath}
            fill="none"
            stroke={trendColor}
            strokeWidth="2.6"
            strokeLinecap="round"
            strokeLinejoin="round"
          />
        )}

        {/* Active crosshair line */}
        {hovering && activeCoord && points.length >= 2 && (
          <line
            x1={activeCoord.x}
            x2={activeCoord.x}
            y1={padTop}
            y2={padTop + plotH}
            stroke="rgba(255,255,255,0.32)"
            strokeWidth="1"
          />
        )}

        {/* Active dot */}
        {activeCoord && (
          <>
            <circle cx={activeCoord.x} cy={activeCoord.y} r="7" fill={trendColor} fillOpacity="0.25" />
            <circle cx={activeCoord.x} cy={activeCoord.y} r="4.2" fill={trendColor} stroke="#000" strokeWidth="1.8" />
          </>
        )}

        {/* Right axis max/min labels */}
        <text
          x={viewW - 4}
          y={Math.max(12, Math.min(viewH - 18, stats.maxY + 4))}
          textAnchor="end"
          fill="#8e8e93"
          fontSize="11.5"
          fontWeight="500"
          style={{ fontVariantNumeric: 'tabular-nums' }}
        >
          {formatPriceNumber(stats.rawMax)}
        </text>
        {Math.abs(stats.minY - stats.maxY) > 18 && (
          <text
            x={viewW - 4}
            y={Math.min(viewH - 4, stats.minY + 4)}
            textAnchor="end"
            fill="#8e8e93"
            fontSize="11.5"
            fontWeight="500"
            style={{ fontVariantNumeric: 'tabular-nums' }}
          >
            {formatPriceNumber(stats.rawMin)}
          </text>
        )}
      </svg>

      {/* Date axis labels */}
      <div
        className="tnum"
        style={{
          display: 'flex',
          justifyContent: points.length === 1 ? 'center' : 'space-between',
          fontSize: 11.5,
          color: '#8e8e93',
          marginTop: 6,
          paddingRight: '10%',
        }}
      >
        <span>{formatDateKeyShort(points[0].dateKey)}</span>
        {points.length > 2 && <span>{formatDateKeyShort(points[Math.floor(points.length / 2)].dateKey)}</span>}
        {points.length >= 2 && <span>{formatDateKeyShort(points[points.length - 1].dateKey)}</span>}
      </div>
    </div>
  );
};
