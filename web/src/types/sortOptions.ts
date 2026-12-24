// Shared sort & filter definitions matching Android CollectionViewModel & SetsViewModel 1:1

export type CollectionLanguageFilter = 'ALL' | 'EN' | 'JA' | 'ZH';

export const COLLECTION_LANGUAGE_LABEL: Record<CollectionLanguageFilter, string> = {
  ALL: 'Wszystkie',
  EN: 'EN',
  JA: 'JP',
  ZH: 'ZH',
};

export type CollectionCardsFilter =
  | { kind: 'ALL'; label: 'Wszystkie' }
  | { kind: 'DUPLICATES'; label: 'Duplikaty' }
  | { kind: 'RARITY'; rarityName: string; label: string };

export type CollectionContentTab = 'CARDS' | 'SEALED';

export type CollectionCardsSort =
  | 'DEFAULT'
  | 'PRICE_DESC'
  | 'PRICE_ASC'
  | 'RARITY_DESC'
  | 'RARITY_ASC'
  | 'NUMBER';

export const COLLECTION_CARDS_SORT_OPTIONS: readonly {
  value: CollectionCardsSort;
  label: string;
  shortLabel: string;
}[] = [
  { value: 'DEFAULT', label: 'Ostatnio dodane', shortLabel: 'Ostatnie' },
  { value: 'PRICE_DESC', label: 'Cena malejąco', shortLabel: 'Cena ↓' },
  { value: 'PRICE_ASC', label: 'Cena rosnąco', shortLabel: 'Cena ↑' },
  { value: 'RARITY_DESC', label: 'Rzadkość malejąco', shortLabel: 'Rzadkość ↓' },
  { value: 'RARITY_ASC', label: 'Rzadkość rosnąco', shortLabel: 'Rzadkość ↑' },
  { value: 'NUMBER', label: 'Numer karty', shortLabel: 'Numer' },
];

export type CollectionSealedSort = 'DEFAULT' | 'PRICE_DESC' | 'PRICE_ASC';

export const COLLECTION_SEALED_SORT_OPTIONS: readonly {
  value: CollectionSealedSort;
  label: string;
  shortLabel: string;
}[] = [
  { value: 'DEFAULT', label: 'Ostatnio dodane', shortLabel: 'Ostatnie' },
  { value: 'PRICE_DESC', label: 'Cena malejąco', shortLabel: 'Cena ↓' },
  { value: 'PRICE_ASC', label: 'Cena rosnąco', shortLabel: 'Cena ↑' },
];

export type SetListFilter = 'ALL' | 'STARTED' | 'COMPLETED';

export const SET_LIST_FILTER_OPTIONS: readonly { value: SetListFilter; label: string }[] = [
  { value: 'ALL', label: 'Wszystkie' },
  { value: 'STARTED', label: 'Rozpoczęte' },
  { value: 'COMPLETED', label: 'Kompletne' },
];

export type SetListSort = 'NEWEST' | 'OLDEST';

export const SET_LIST_SORT_OPTIONS: readonly {
  value: SetListSort;
  label: string;
  shortLabel: string;
}[] = [
  { value: 'NEWEST', label: 'Od najnowszych', shortLabel: 'Najnowsze' },
  { value: 'OLDEST', label: 'Od najstarszych', shortLabel: 'Najstarsze' },
];

export type SetDetailCategory = 'CARDS' | 'SEALED';

export type SetCardsFilter = 'ALL' | 'MISSING' | 'COLLECTED';

export const SET_CARDS_FILTER_OPTIONS: readonly { value: SetCardsFilter; label: string }[] = [
  { value: 'ALL', label: 'Wszystkie' },
  { value: 'MISSING', label: 'Niezebrane' },
  { value: 'COLLECTED', label: 'Zebrane' },
];

export type SetCardsSort = 'NUMBER' | 'PRICE_DESC' | 'PRICE_ASC' | 'RARITY_DESC' | 'RARITY_ASC';

export const SET_CARDS_SORT_OPTIONS: readonly {
  value: SetCardsSort;
  label: string;
  shortLabel: string;
}[] = [
  { value: 'NUMBER', label: 'Numer karty', shortLabel: 'Numer' },
  { value: 'PRICE_DESC', label: 'Cena malejąco', shortLabel: 'Cena ↓' },
  { value: 'PRICE_ASC', label: 'Cena rosnąco', shortLabel: 'Cena ↑' },
  { value: 'RARITY_DESC', label: 'Rzadkość malejąco', shortLabel: 'Rzadkość ↓' },
  { value: 'RARITY_ASC', label: 'Rzadkość rosnąco', shortLabel: 'Rzadkość ↑' },
];

export type SetSealedSort = 'DEFAULT' | 'PRICE_DESC' | 'PRICE_ASC';

export const SET_SEALED_SORT_OPTIONS: readonly {
  value: SetSealedSort;
  label: string;
  shortLabel: string;
}[] = [
  { value: 'DEFAULT', label: 'Domyślnie', shortLabel: 'Sortuj' },
  { value: 'PRICE_DESC', label: 'Cena malejąco', shortLabel: 'Cena ↓' },
  { value: 'PRICE_ASC', label: 'Cena rosnąco', shortLabel: 'Cena ↑' },
];

export type CardSearchSort = 'DEFAULT' | 'PRICE_DESC' | 'PRICE_ASC' | 'RARITY_DESC' | 'RARITY_ASC';

export const CARD_SEARCH_SORT_OPTIONS: readonly {
  value: CardSearchSort;
  label: string;
  shortLabel: string;
}[] = [
  { value: 'DEFAULT', label: 'Domyślnie', shortLabel: 'Sortuj' },
  { value: 'PRICE_DESC', label: 'Cena malejąco', shortLabel: 'Cena ↓' },
  { value: 'PRICE_ASC', label: 'Cena rosnąco', shortLabel: 'Cena ↑' },
  { value: 'RARITY_DESC', label: 'Rzadkość malejąco', shortLabel: 'Rzadkość ↓' },
  { value: 'RARITY_ASC', label: 'Rzadkość rosnąco', shortLabel: 'Rzadkość ↑' },
];

export function parseCollectionCardsSort(raw: string): CollectionCardsSort {
  return COLLECTION_CARDS_SORT_OPTIONS.some((o) => o.value === raw)
    ? (raw as CollectionCardsSort)
    : 'DEFAULT';
}

export function parseCollectionSealedSort(raw: string): CollectionSealedSort {
  return COLLECTION_SEALED_SORT_OPTIONS.some((o) => o.value === raw)
    ? (raw as CollectionSealedSort)
    : 'DEFAULT';
}

export function parseSetCardsSort(raw: string): SetCardsSort {
  return SET_CARDS_SORT_OPTIONS.some((o) => o.value === raw) ? (raw as SetCardsSort) : 'NUMBER';
}

export function parseSetSealedSort(raw: string): SetSealedSort {
  return SET_SEALED_SORT_OPTIONS.some((o) => o.value === raw) ? (raw as SetSealedSort) : 'DEFAULT';
}
