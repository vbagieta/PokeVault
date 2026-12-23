/**
 * Preact hooks over the repository. All `useXxx` return `undefined` until the first DB result arrives.
 */
import { useMemo } from 'preact/hooks';
import { useLiveQuery, useStore } from './store';
import * as dao from './db';
import * as repo from './repository';
import { prefsStore, useVaultPrefs, orderedEnabledLanguages } from './prefs';
import {
  buildGroupedCards,
  buildGroupedSealed,
  buildPortfolioSummary,
  parseCardmarketPriceType,
  type CardLanguage,
  type ChartPoint,
  type GroupedCollectionCard,
  type GroupedCollectionSealed,
  type PortfolioSummary,
} from './models';
import type {
  CardCatalogEntity,
  InstalledModuleMeta,
  SealedProductEntity,
  SetEntity,
  SetOwnedCountTuple,
} from './types';

/** Physical, non-Chinese sets ordered like Android (newest first). */
export const useSets = (): SetEntity[] | undefined => useLiveQuery(repo.querySets, []);

export const useSetOwnedCounts = (hideUnmapped = false): SetOwnedCountTuple[] | undefined =>
  useLiveQuery(() => dao.querySetOwnedCounts(hideUnmapped), [hideUnmapped]);

/** Same, as a Map<setId, tuple> for O(1) lookup. */
export function useSetOwnedCountMap(hideUnmapped = false): Map<string, SetOwnedCountTuple> | undefined {
  const list = useSetOwnedCounts(hideUnmapped);
  return useMemo(() => (list ? new Map(list.map((t) => [t.setId, t])) : undefined), [list]);
}

/** Distinct catalog card counts per set (aligned with SetCardDetail & hideUnmapped toggle). */
export function useSetCatalogCountMap(hideUnmapped = false): Map<string, number> | undefined {
  const list = useLiveQuery(() => dao.querySetCatalogCounts(hideUnmapped), [hideUnmapped]);
  return useMemo(() => (list ? new Map(list.map((t) => [t.setId, t.totalCount])) : undefined), [list]);
}

/** Cards of a set ordered by LENGTH(localId), localId. */
export const useCardsInSet = (setId: string | null): CardCatalogEntity[] | undefined =>
  useLiveQuery(() => (setId ? dao.queryCardsBySetId(setId) : []), [setId]);

export const useSealedInSet = (setId: string | null): SealedProductEntity[] | undefined =>
  useLiveQuery(() => (setId ? dao.querySealedBySetId(setId) : []), [setId]);

/** Card search (LIMIT 600). Pass `enabled = false` to skip scanning the entire catalog when query is empty. */
export const useCardSearch = (
  query: string,
  setId: string | null = null,
  language: CardLanguage | null = 'ENGLISH',
  enabled = true,
): CardCatalogEntity[] | undefined =>
  useLiveQuery(
    () => (enabled ? repo.searchLocalCatalog(query, setId, language) : []),
    [query, setId, language, enabled],
  );

export const useSealedSearch = (
  query: string,
  setId: string | null = null,
  language: CardLanguage | null = 'ENGLISH',
  enabled = true,
): SealedProductEntity[] | undefined =>
  useLiveQuery(
    () => (enabled ? repo.searchLocalSealed(query, setId, language) : []),
    [query, setId, language, enabled],
  );

export const useGroupedCollection = (): GroupedCollectionCard[] | undefined =>
  useLiveQuery(repo.queryGroupedCollection, []);

export const useGroupedSealedCollection = (): GroupedCollectionSealed[] | undefined =>
  useLiveQuery(repo.queryGroupedSealedCollection, []);

/** Portfolio summary; recomputed when collection, prices, EUR/PLN rate or price metric change. */
export function usePortfolioSummary(): PortfolioSummary | undefined {
  const rows = useLiveQuery(repo.queryCollectionRows, []);
  const sealed = useLiveQuery(repo.querySealedCollectionRows, []);
  const rate = useStore(prefsStore, (p) => p.eurPlnRate);
  const metric = useStore(prefsStore, (p) => p.priceMetricMode);
  return useMemo(
    () => (rows && sealed ? buildPortfolioSummary(rows, sealed, rate, parseCardmarketPriceType(metric)) : undefined),
    [rows, sealed, rate, metric],
  );
}

export const useChartPoints = (): ChartPoint[] | undefined => useLiveQuery(repo.queryChartPoints, []);

export const useDistinctRarities = (): string[] | undefined => useLiveQuery(repo.queryDistinctRarities, []);

export const useInstalledModules = (): InstalledModuleMeta[] | undefined =>
  useLiveQuery(dao.queryInstalledModules, []);

/** true once sets exist in IndexedDB (resilient even if localStorage prefs were cleared). undefined while loading. */
export function useIsDatabaseReady(): boolean | undefined {
  const count = useLiveQuery(dao.querySetCount, []);
  return count === undefined ? undefined : count > 0;
}

/** Random card for the empty-collection screen (may be null). Call `ensureEmptySpotlightCardPicked()` to (re)pick. */
export const useEmptySpotlightCard = (): CardCatalogEntity | null => useStore(repo.spotlightStore);

export const usePriceSyncState = () => useStore(repo.priceSyncStore);

export { useVaultPrefs, orderedEnabledLanguages, buildGroupedCards, buildGroupedSealed };
