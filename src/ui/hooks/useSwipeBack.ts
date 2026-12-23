import { useEffect, useRef, useState } from 'preact/hooks';
import type { RefObject } from 'preact';

export interface SwipeBackState {
  dragOffsetPx: number;
  dragging: boolean;
  progress: number; // 0..1
}

/**
 * Predictive left-edge swipe-back gesture for full-screen mobile overlays.
 * Dragging rightward starting within 28px of the left screen edge smoothly slides the overlay
 * and fades the scrim; releasing past 30% width (or with fast rightward velocity) triggers `onBack`.
 */
export function useSwipeBack(
  containerRef: RefObject<HTMLDivElement | null>,
  enabled: boolean,
  onBack: () => void,
): SwipeBackState {
  const onBackRef = useRef(onBack);
  onBackRef.current = onBack;

  const [state, setState] = useState<SwipeBackState>({
    dragOffsetPx: 0,
    dragging: false,
    progress: 0,
  });

  useEffect(() => {
    const el = containerRef.current;
    if (!enabled || !el) return;

    let tracking = false;
    let decided = false;
    let isHorizontal = false;
    let startX = 0;
    let startY = 0;
    let lastX = 0;
    let lastTime = 0;
    let width = window.innerWidth || 360;

    const reset = () => {
      tracking = false;
      decided = false;
      isHorizontal = false;
      setState({ dragOffsetPx: 0, dragging: false, progress: 0 });
    };

    const onTouchStart = (e: TouchEvent) => {
      if (e.touches.length !== 1) return;
      const t = e.touches[0];
      // Activate from left edge zone (supports both iOS Safari & Android back edge swipes)
      if (t.clientX > 28) return;
      tracking = true;
      decided = false;
      isHorizontal = false;
      startX = t.clientX;
      startY = t.clientY;
      lastX = t.clientX;
      lastTime = performance.now();
      width = el.getBoundingClientRect().width || window.innerWidth || 360;
    };

    const onTouchMove = (e: TouchEvent) => {
      if (!tracking || e.touches.length !== 1) return;
      const t = e.touches[0];
      const dx = t.clientX - startX;
      const dy = t.clientY - startY;

      if (!decided) {
        if (Math.abs(dx) < 8 && Math.abs(dy) < 8) return;
        decided = true;
        isHorizontal = dx > 0 && Math.abs(dx) > Math.abs(dy) * 1.2;
        if (!isHorizontal) {
          tracking = false;
          return;
        }
      }

      if (e.cancelable) e.preventDefault();
      lastX = t.clientX;
      lastTime = performance.now();
      const clamped = Math.max(0, Math.min(width, dx));
      setState({
        dragOffsetPx: clamped,
        dragging: true,
        progress: width > 0 ? clamped / width : 0,
      });
    };

    const onTouchEnd = () => {
      if (!tracking) return;
      if (!isHorizontal) {
        reset();
        return;
      }
      const dx = lastX - startX;
      const dt = Math.max(16, performance.now() - lastTime);
      const velocity = dx / dt; // px/ms
      const passed = dx > width * 0.3 || (dx > 50 && velocity > 0.45);
      reset();
      if (passed) {
        onBackRef.current();
      }
    };

    el.addEventListener('touchstart', onTouchStart, { passive: true });
    el.addEventListener('touchmove', onTouchMove, { passive: false });
    el.addEventListener('touchend', onTouchEnd, { passive: true });
    el.addEventListener('touchcancel', reset, { passive: true });
    return () => {
      el.removeEventListener('touchstart', onTouchStart);
      el.removeEventListener('touchmove', onTouchMove);
      el.removeEventListener('touchend', onTouchEnd);
      el.removeEventListener('touchcancel', reset);
    };
  }, [containerRef, enabled]);

  return state;
}
