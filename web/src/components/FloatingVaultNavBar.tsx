// 1:1 port of Android FloatingVaultNavBar (Kyant0 Liquid Glass style, cross-browser Chrome + Safari + PC)

import React, { useEffect, useLayoutEffect, useRef, useState } from 'react';
import {
  AddIcon,
  ClearIcon,
  CollectionsIcon,
  GridViewIcon,
  ScannerIcon,
  SearchIcon,
  ShowChartIcon,
} from './VaultIcons';
import { triggerHaptic } from './Controls';

const PILL_SIZE = 56;
const DOUBLE_PILL_WIDTH = 104;
const PILL_GAP = 10;
const INNER_PAD = 4;

const NAV_ITEMS = [
  { label: 'Kolekcja', Icon: CollectionsIcon },
  { label: 'Sety', Icon: GridViewIcon },
  { label: 'Wykres', Icon: ShowChartIcon },
];

export interface FloatingVaultNavBarProps {
  selectedIndex: number;
  pagerPosition: number; // 0..2 continuous or discrete
  isCollapsed: boolean;
  isSetDetailOpen: boolean;
  isSearchOpen: boolean;
  searchQuery: string;
  searchPlaceholder: string;
  onSelectIndex: (idx: number) => void;
  onDragPosition: (pos: number) => void;
  onDragActiveChanged: (dragging: boolean) => void;
  onExpandFromCollapse: () => void;
  onAddCustomClick: () => void;
  onScannerClick: () => void;
  onSearchToggle: () => void;
  onSearchQueryChange: (q: string) => void;
  onSearchSubmit: () => void;
}

export const FloatingVaultNavBar: React.FC<FloatingVaultNavBarProps> = ({
  selectedIndex,
  pagerPosition,
  isCollapsed,
  isSetDetailOpen,
  isSearchOpen,
  searchQuery,
  searchPlaceholder,
  onSelectIndex,
  onDragPosition,
  onDragActiveChanged,
  onExpandFromCollapse,
  onAddCustomClick,
  onScannerClick,
  onSearchToggle,
  onSearchQueryChange,
  onSearchSubmit,
}) => {
  const trackRef = useRef<HTMLDivElement>(null);
  const inputRef = useRef<HTMLInputElement>(null);
  const glowRef = useRef<HTMLDivElement>(null);
  const [trackWidth, setTrackWidth] = useState(360);
  const [isPressing, setIsPressing] = useState(false);
  const [dragPos, setDragPos] = useState<number | null>(null);
  const [squash, setSquash] = useState({ sx: 1, sy: 1 });

  const dragStateRef = useRef<{
    pointerId: number;
    startX: number;
    grabOffsetPx: number;
    didDrag: boolean;
    lastPos: number;
    lastTime: number;
    velocity: number;
    activeMainW: number;
  } | null>(null);

  useLayoutEffect(() => {
    const el = trackRef.current;
    if (!el) return;
    const update = () => setTrackWidth(el.clientWidth || 360);
    update();
    const ro = new ResizeObserver(update);
    ro.observe(el);
    return () => ro.disconnect();
  }, []);

  useEffect(() => {
    if (isSearchOpen) {
      const id = requestAnimationFrame(() => inputRef.current?.focus());
      return () => cancelAnimationFrame(id);
    } else {
      inputRef.current?.blur();
    }
  }, [isSearchOpen]);

  const showCollapsed = isCollapsed && !isSearchOpen;
  const clampedPos = Math.max(0, Math.min(2, dragPos ?? pagerPosition));

  // Right pill extra action visibility (1 on Collection/Sets overview, 0 on Chart or Set detail)
  const extraVis = isSetDetailOpen ? 0 : Math.max(0, Math.min(1, 2 - clampedPos));
  const rightPillWidth = PILL_SIZE + (DOUBLE_PILL_WIDTH - PILL_SIZE) * extraVis;

  const mainPillWidth = isSearchOpen
    ? trackWidth
    : showCollapsed
    ? PILL_SIZE
    : Math.max(PILL_SIZE, trackWidth - rightPillWidth - PILL_GAP);

  const innerW = Math.max(1, mainPillWidth - INNER_PAD * 2);
  const slotW = innerW / 3;
  const dropletX = clampedPos * slotW;

  const updateGlow = (clientX: number, clientY: number) => {
    if (!glowRef.current || !trackRef.current) return;
    const rect = trackRef.current.getBoundingClientRect();
    const x = Math.max(0, Math.min(mainPillWidth, clientX - rect.left));
    const y = Math.max(0, Math.min(PILL_SIZE, clientY - rect.top));
    glowRef.current.style.background = `radial-gradient(circle 84px at ${x}px ${y}px, rgba(255,255,255,0.18), transparent 75%)`;
  };

  const handleMainPointerDown = (e: React.PointerEvent<HTMLDivElement>) => {
    if (isSearchOpen || showCollapsed) return;
    if (e.button !== 0 && e.pointerType === 'mouse') return;
    const rect = e.currentTarget.getBoundingClientRect();
    const localX = e.clientX - rect.left - INNER_PAD;
    const currentCenterX = (clampedPos + 0.5) * slotW;
    const dist = localX - currentCenterX;
    const grabOffsetPx = Math.abs(dist) <= slotW * 0.55 ? dist : 0;

    e.currentTarget.setPointerCapture(e.pointerId);
    dragStateRef.current = {
      pointerId: e.pointerId,
      startX: localX,
      grabOffsetPx,
      didDrag: false,
      lastPos: clampedPos,
      lastTime: performance.now(),
      velocity: 0,
      activeMainW: mainPillWidth,
    };
    setIsPressing(true);
    setSquash({ sx: 1.24, sy: 1.24 });
    updateGlow(e.clientX, e.clientY);
  };

  const handleMainPointerMove = (e: React.PointerEvent<HTMLDivElement>) => {
    const st = dragStateRef.current;
    if (!st || st.pointerId !== e.pointerId) return;
    const rect = e.currentTarget.getBoundingClientRect();
    const localX = e.clientX - rect.left - INNER_PAD;
    updateGlow(e.clientX, e.clientY);
    if (!st.didDrag && Math.abs(localX - st.startX) >= 8) {
      st.didDrag = true;
      onDragActiveChanged(true);
    }
    if (st.didDrag) {
      const iw = Math.max(1, st.activeMainW - INNER_PAD * 2);
      const sw = iw / 3;
      const desiredCenter = Math.max(sw * 0.5, Math.min(iw - sw * 0.5, localX - st.grabOffsetPx));
      const nextPos = Math.max(0, Math.min(2, desiredCenter / sw - 0.5));
      const now = performance.now();
      const dt = Math.max(1, now - st.lastTime);
      const vel = (nextPos - st.lastPos) / dt;
      st.velocity = vel;
      const prevIdx = Math.round(st.lastPos);
      const nextIdx = Math.round(nextPos);
      if (prevIdx !== nextIdx) triggerHaptic();
      st.lastPos = nextPos;
      st.lastTime = now;
      const stretch = Math.max(-0.18, Math.min(0.18, vel * 32));
      setSquash({ sx: 1.24 + Math.abs(stretch) * 0.85, sy: 1.24 - Math.abs(stretch) * 0.35 });
      setDragPos(nextPos);
      onDragPosition(nextPos);
    }
  };

  const handleMainPointerUp = (e: React.PointerEvent<HTMLDivElement>) => {
    const st = dragStateRef.current;
    if (!st || st.pointerId !== e.pointerId) return;
    dragStateRef.current = null;
    if (e.currentTarget.hasPointerCapture(e.pointerId)) {
      e.currentTarget.releasePointerCapture(e.pointerId);
    }
    const iw = Math.max(1, st.activeMainW - INNER_PAD * 2);
    const sw = iw / 3;
    const targetIdx = st.didDrag
      ? Math.max(0, Math.min(2, Math.round(st.lastPos)))
      : Math.max(0, Math.min(2, Math.floor(st.startX / sw)));
    triggerHaptic();
    setDragPos(null);
    setIsPressing(false);
    setSquash({ sx: 1, sy: 1 });
    onDragActiveChanged(false);
    onSelectIndex(targetIdx);
  };

  const ActiveIcon = NAV_ITEMS[selectedIndex]?.Icon ?? CollectionsIcon;
  const hasExtraAction = selectedIndex === 0 || (selectedIndex === 1 && !isSetDetailOpen);

  return (
    <div className="floating-nav-wrapper">
      <div ref={trackRef} className="floating-nav-track">
        {/* Main Left Liquid Glass Pill */}
        <div
          className={`floating-nav-main-pill ${isPressing ? 'pressing' : ''}`}
          style={{
            width: mainPillWidth,
            transform: isPressing && !isSearchOpen && !showCollapsed ? 'scale(1.02)' : undefined,
          }}
          onPointerDown={handleMainPointerDown}
          onPointerMove={handleMainPointerMove}
          onPointerUp={handleMainPointerUp}
          onPointerCancel={handleMainPointerUp}
        >
          <div className="floating-nav-glass-bg liquid-glass-bar">
            <div
              ref={glowRef}
              className="floating-nav-glow"
              style={{ opacity: isPressing ? 1 : 0 }}
            />
          </div>

          {!isSearchOpen ? (
            <>
              {/* Expanded tabs */}
              <div
                className="floating-nav-tabs"
                style={{
                  opacity: showCollapsed ? 0 : 1,
                  transform: showCollapsed ? 'scale(0.92)' : 'scale(1)',
                  pointerEvents: showCollapsed ? 'none' : 'auto',
                  transition: 'opacity 160ms ease, transform 180ms var(--ease-ios)',
                }}
              >
                {NAV_ITEMS.map((item, idx) => (
                  <div
                    key={item.label}
                    className="floating-nav-tab-btn"
                    aria-label={item.label}
                    role="tab"
                    aria-selected={selectedIndex === idx}
                  >
                    <item.Icon size={23} />
                  </div>
                ))}

                {/* Droplet indicator thumb */}
                <div
                  className={`floating-nav-droplet ${isPressing ? 'lens-active' : ''}`}
                  style={{
                    width: slotW,
                    transform: `translate3d(${dropletX}px, 0, 0) scale(${squash.sx}, ${squash.sy})`,
                    transition: dragPos !== null
                      ? 'background-color 140ms ease, box-shadow 140ms ease'
                      : 'transform 280ms cubic-bezier(0.22, 1.12, 0.36, 1), background-color 140ms ease, box-shadow 140ms ease',
                  }}
                >
                  <ActiveIcon size={23} />
                </div>
              </div>

              {/* Collapsed single-icon button */}
              {showCollapsed && (
                <button
                  type="button"
                  aria-label="Rozwiń nawigację"
                  onClick={onExpandFromCollapse}
                  style={{
                    position: 'absolute',
                    inset: 0,
                    zIndex: 3,
                    borderRadius: '50%',
                    display: 'flex',
                    alignItems: 'center',
                    justifyContent: 'center',
                    color: 'var(--text-primary)',
                  }}
                >
                  <ActiveIcon size={22} />
                </button>
              )}
            </>
          ) : (
            <form
              className="floating-search-form"
              style={{ position: 'relative', zIndex: 3 }}
              onSubmit={(e) => {
                e.preventDefault();
                inputRef.current?.blur();
                onSearchSubmit();
              }}
            >
              <SearchIcon size={20} style={{ color: 'rgba(255,255,255,0.92)' }} />
              <input
                ref={inputRef}
                type="search"
                className="floating-search-input"
                placeholder={searchPlaceholder}
                value={searchQuery}
                onChange={(e) => onSearchQueryChange(e.target.value)}
                onKeyDown={(e) => {
                  if (e.key === 'Escape') {
                    e.stopPropagation();
                    onSearchToggle();
                  }
                }}
              />
              {searchQuery ? (
                <button
                  type="button"
                  aria-label="Wyczyść tekst"
                  onClick={() => {
                    onSearchQueryChange('');
                    inputRef.current?.focus();
                  }}
                  style={{
                    width: 36,
                    height: 36,
                    borderRadius: '50%',
                    display: 'flex',
                    alignItems: 'center',
                    justifyContent: 'center',
                    color: 'rgba(255,255,255,0.92)',
                  }}
                >
                  <ClearIcon size={18} />
                </button>
              ) : (
                <button
                  type="button"
                  aria-label="Zamknij wyszukiwarkę"
                  onClick={onSearchToggle}
                  style={{
                    width: 36,
                    height: 36,
                    borderRadius: '50%',
                    display: 'flex',
                    alignItems: 'center',
                    justifyContent: 'center',
                    color: 'rgba(255,255,255,0.7)',
                  }}
                >
                  <ClearIcon size={18} />
                </button>
              )}
            </form>
          )}
        </div>

        {/* Right Liquid Glass Action Pill */}
        <div
          className="floating-nav-right-pill liquid-glass-bar"
          style={{
            left: Math.min(trackWidth - rightPillWidth, mainPillWidth + PILL_GAP),
            width: rightPillWidth,
            opacity: isSearchOpen ? 0 : 1,
            transform: isSearchOpen ? 'scale(0.8)' : 'scale(1)',
            pointerEvents: isSearchOpen ? 'none' : 'auto',
          }}
        >
          {hasExtraAction && (
            <button
              type="button"
              className="floating-nav-action-btn"
              aria-label={selectedIndex === 0 ? 'Dodaj własną kartę' : 'Skaner kart'}
              style={{
                position: 'absolute',
                left: 4,
                opacity: extraVis,
                transform: `scale(${0.72 + 0.28 * extraVis})`,
                pointerEvents: extraVis > 0.35 ? 'auto' : 'none',
              }}
              onClick={() => {
                triggerHaptic();
                if (selectedIndex === 0) onAddCustomClick();
                else if (selectedIndex === 1 && !isSetDetailOpen) onScannerClick();
              }}
            >
              {selectedIndex === 0 ? <AddIcon size={22} /> : <ScannerIcon size={20} />}
            </button>
          )}
          <button
            type="button"
            className="floating-nav-action-btn"
            aria-label="Szukaj"
            onClick={() => {
              triggerHaptic();
              onSearchToggle();
            }}
          >
            <SearchIcon size={22} />
          </button>
        </div>
      </div>
    </div>
  );
};
