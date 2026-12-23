/**
 * Tiny observable store + Preact hooks (`useStore`, `useLiveQuery`).
 * `useLiveQuery` automatically retries after transient IndexedDB errors so screens never stay blank.
 */
import { liveQuery } from 'dexie';
import { useEffect, useRef, useState } from 'preact/hooks';

export interface Store<T> {
  get(): T;
  set(next: T | ((prev: T) => T)): void;
  subscribe(listener: (value: T) => void): () => void;
}

export function createStore<T>(initial: T): Store<T> {
  let value = initial;
  const listeners = new Set<(v: T) => void>();
  return {
    get: () => value,
    set(next) {
      const nv = typeof next === 'function' ? (next as (p: T) => T)(value) : next;
      if (Object.is(nv, value)) return;
      value = nv;
      for (const l of [...listeners]) l(value);
    },
    subscribe(listener) {
      listeners.add(listener);
      return () => listeners.delete(listener);
    },
  };
}

/** Subscribe a component to a store (optionally through a selector; re-renders when selected value changes). */
export function useStore<T>(store: Store<T>): T;
export function useStore<T, S>(store: Store<T>, selector: (v: T) => S): S;
export function useStore<T, S>(store: Store<T>, selector?: (v: T) => S): T | S {
  const sel = (selector ?? ((v: T) => v as unknown as S)) as (v: T) => S;
  const selRef = useRef(sel);
  selRef.current = sel;
  const [, force] = useState(0);
  const lastRef = useRef<S>(sel(store.get()));
  lastRef.current = sel(store.get());
  useEffect(() => {
    const check = () => {
      const next = selRef.current(store.get());
      if (!Object.is(next, lastRef.current)) {
        lastRef.current = next;
        force((n) => n + 1);
      }
    };
    check();
    return store.subscribe(check);
  }, [store]);
  return lastRef.current;
}

/**
 * Re-runs `querier` whenever the IndexedDB data it read changes (Dexie liveQuery).
 * Returns `undefined` until the first result arrives (or `initial` if given).
 * Automatically resubscribes on transient IndexedDB errors so UI never permanently freezes empty.
 */
export function useLiveQuery<T>(querier: () => Promise<T> | T, deps: readonly unknown[] = [], initial?: T): T | undefined {
  const [state, setState] = useState<{ value: T | undefined }>({ value: initial });
  useEffect(() => {
    let active = true;
    let retries = 0;
    let retryTimer: number | null = null;
    let sub: { unsubscribe(): void } | null = null;

    const attach = () => {
      if (!active) return;
      sub = liveQuery(querier).subscribe({
        next: (value) => {
          retries = 0;
          if (active) setState({ value });
        },
        error: (err) => {
          console.error('[useLiveQuery]', err);
          if (active && retries < 3) {
            retries++;
            retryTimer = window.setTimeout(attach, 350 * retries);
          }
        },
      });
    };

    attach();
    return () => {
      active = false;
      if (retryTimer != null) window.clearTimeout(retryTimer);
      sub?.unsubscribe();
    };
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, deps);
  return state.value;
}
