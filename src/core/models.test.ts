import { describe, expect, it } from 'vitest';
import {
  buildCardSearchQueryParts,
  buildPortfolioSummary,
  effectiveMarketPriceEur,
  effectiveUnitPricePln,
  effectiveUnitPricePlnWithFallback,
  makeCard,
  makeSealed,
  normalizedRarityBucket,
  parseCardmarketPriceType,
  printVariantLabel,
  rarityDisplayPriority,
  sealedEffectiveUnitPricePln,
  sortedPrintVariants,
  cardNumberGroupKey,
  isPhysicalSet,
  makeSet,
  profitMetrics,
} from './models';
import { compareByNumber, compareByPriceDesc, compareByRarityDesc, formatEur, formatPln, formatTimestamp } from './format';
import { isPriceSyncDue, lastSlotBoundary } from './priceGuide';
import { pickDominantAccentColor } from './images';

const card = (p: Parameters<typeof makeCard>[0]) => makeCard({ setName: 'Set', ...p });

describe('effective price', () => {
  it('avg / low chain for normal / holo variants (TREND migrates to AVG)', () => {
    const c = card({ cardId: 'a', setId: 's', name: 'A', trendEur: 0, avg7Eur: 2, lowEur: 1, trendHoloEur: 5 });
    expect(parseCardmarketPriceType('TREND')).toBe('AVG');
    expect(parseCardmarketPriceType('LOW')).toBe('LOW');
    expect(parseCardmarketPriceType(undefined)).toBe('AVG');
    expect(effectiveMarketPriceEur(c, 'NORMAL', 'AVG')).toBe(2);
    expect(effectiveMarketPriceEur(c, 'HOLO', 'AVG')).toBe(2); // avg7 wins in AVG mode
    expect(effectiveMarketPriceEur(card({ cardId: 'bh', setId: 's', name: 'BH', trendHoloEur: 5 }), 'HOLO', 'AVG')).toBe(5); // fallback to trendHoloEur
    expect(effectiveMarketPriceEur(c, 'REVERSE_HOLO', 'LOW')).toBe(1); // lowHolo null -> low
    const onlyHolo = card({ cardId: 'b', setId: 's', name: 'B', trendHoloEur: 7 });
    expect(effectiveMarketPriceEur(onlyHolo, 'NORMAL')).toBe(7);
    expect(effectiveMarketPriceEur(card({ cardId: 'c', setId: 's', name: 'C' }))).toBeNull();
  });

  it('manual PLN override wins, else EUR * rate', () => {
    const c = card({ cardId: 'a', setId: 's', name: 'A', trendEur: 2, manualPricePln: 10 });
    expect(effectiveUnitPricePln(c, 'NORMAL', 4)).toBe(10);
    expect(effectiveUnitPricePln({ ...c, manualPricePln: 0 }, 'NORMAL', 4)).toBe(8);
    expect(effectiveUnitPricePln(card({ cardId: 'z', setId: 's', name: 'Z' }), 'NORMAL', 4)).toBeNull();
  });

  it('falls back to sibling print variants (base print first)', () => {
    const base = card({ cardId: 'base', setId: 's', name: 'Rayquaza', displayNumber: '153/217', trendEur: 3 });
    const pattern = card({ cardId: 'pat', setId: 's', name: 'Rayquaza (Energy Symbol Pattern)', displayNumber: '153/217' });
    const ball = card({ cardId: 'ball', setId: 's', name: 'Rayquaza (Friend Ball)', displayNumber: '153/217', trendEur: 9 });
    const siblings = [pattern, ball, base];
    const r = effectiveUnitPricePlnWithFallback(pattern, 'NORMAL', 4, siblings);
    expect(r).toEqual({ price: 12, isFallback: true }); // base (3 EUR) preferred over ball
    expect(effectiveUnitPricePlnWithFallback(base, 'NORMAL', 4, siblings)).toEqual({ price: 12, isFallback: false });
    expect(effectiveUnitPricePlnWithFallback(pattern, 'NORMAL', 4, [])).toEqual({ price: null, isFallback: false });
  });

  it('sealed price', () => {
    const s = makeSealed({ sealedId: 's1', setId: 's', name: 'ETB', avg7Eur: 50 });
    expect(sealedEffectiveUnitPricePln(s, 4, 'AVG')).toBe(200);
    expect(sealedEffectiveUnitPricePln({ ...s, manualPricePln: 99 }, 4)).toBe(99);
  });
});

describe('search query parts', () => {
  it('empty', () => expect(buildCardSearchQueryParts('  ')).toEqual({ query: '', altQuery: '', localOnly: '', altLocalOnly: '' }));
  it('name', () => expect(buildCardSearchQueryParts(' Pikachu ')).toEqual({ query: 'Pikachu', altQuery: '', localOnly: '', altLocalOnly: '' }));
  it('number with leading zeros → stripped alt', () =>
    expect(buildCardSearchQueryParts('007')).toEqual({ query: '007', altQuery: '7', localOnly: '', altLocalOnly: '' }));
  it('short number → padded alt', () =>
    expect(buildCardSearchQueryParts('25')).toEqual({ query: '25', altQuery: '025', localOnly: '', altLocalOnly: '' }));
  it('slash form', () =>
    expect(buildCardSearchQueryParts('25/165')).toEqual({ query: '25/165', altQuery: '025/165', localOnly: '25', altLocalOnly: '025' }));
  it('slash with zeros', () =>
    expect(buildCardSearchQueryParts('006/165')).toEqual({ query: '006/165', altQuery: '6/165', localOnly: '006', altLocalOnly: '6' }));
  it('name with space and digit is plain', () =>
    expect(buildCardSearchQueryParts('Charizard 4')).toEqual({ query: 'Charizard 4', altQuery: '', localOnly: '', altLocalOnly: '' }));
});

describe('print variants / rarity', () => {
  it('labels', () => {
    const c = (name: string) => card({ cardId: name, setId: 's', name });
    expect(printVariantLabel(c('Rayquaza (Friend Ball)'))).toBe('Friend Ball');
    expect(printVariantLabel(c('Rayquaza [Poke Ball]'))).toBe('Poke Ball');
    expect(printVariantLabel(c('Rayquaza'))).toBe('Podstawowa');
    expect(printVariantLabel(c('Rayquaza - 153/217'))).toBe('Podstawowa');
    expect(printVariantLabel(c('Rayquaza Alt Art'), 'Rayquaza')).toBe('Alt Art');
  });
  it('sorts base first and groups by number', () => {
    const a = card({ cardId: 'a', setId: 'SV1', name: 'X (Ball)', displayNumber: '1/9' });
    const b = card({ cardId: 'b', setId: 'sv1', name: 'X', displayNumber: '1/9' });
    expect(sortedPrintVariants([a, b]).map((c) => c.cardId)).toEqual(['b', 'a']);
    expect(cardNumberGroupKey(a)).toBe(cardNumberGroupKey(b));
    expect(cardNumberGroupKey(card({ cardId: 'q', setId: 'S', name: 'n', displayNumber: '—', localId: ' 7 ' }))).toBe('s|7');
  });
  it('rarity buckets & priorities', () => {
    expect(normalizedRarityBucket(card({ cardId: 'a', setId: 's', name: 'n', rarity: '' }))).toBe('Other');
    expect(normalizedRarityBucket(card({ cardId: 'a', setId: 's', name: 'n', rarity: 'Unknown' }))).toBe('Other');
    expect(normalizedRarityBucket(card({ cardId: 'a', setId: 's', name: 'n', rarity: ' Black Star Promo ' }))).toBe('Black Star Promo');
    expect(rarityDisplayPriority('Hyper Rare')).toBe(1);
    expect(rarityDisplayPriority('Common')).toBe(16);
    expect(rarityDisplayPriority('weird')).toBe(12);
    expect(rarityDisplayPriority('Common', ['common', 'rare'])).toBe(0);
    expect(rarityDisplayPriority('Rare', ['common'])).toBe(1 + 14);
  });
});

describe('portfolio summary', () => {
  it('values, cost and breakdowns', () => {
    const c1 = card({ cardId: 'c1', setId: 's', name: 'A', rarity: 'Rare', trendEur: 1, trendHoloEur: 3 });
    const c2 = card({ cardId: 'c2', setId: 's', name: 'B', rarity: 'Hyper Rare', manualPricePln: 100 });
    const items = [
      { item: { id: 1, cardId: 'c1', variant: 'NORMAL', condition: 'NM', quantity: 2, purchasePricePln: 3, addedAt: 1 }, card: c1 },
      { item: { id: 2, cardId: 'c1', variant: 'HOLO', condition: 'NM', quantity: 1, purchasePricePln: 0, addedAt: 2 }, card: c1 },
      { item: { id: 3, cardId: 'c2', variant: 'NORMAL', condition: 'NM', quantity: 1, purchasePricePln: 50, addedAt: 3 }, card: c2 },
    ];
    const s = makeSealed({ sealedId: 'x', setId: 's', name: 'Box', trendEur: 10 });
    const sealed = [{ item: { id: 1, sealedId: 'x', condition: 'NM', quantity: 1, purchasePricePln: 20, addedAt: 1 }, sealed: s }];
    const sum = buildPortfolioSummary(items, sealed, 4);
    expect(sum.totalCopies).toBe(4);
    expect(sum.uniqueCards).toBe(2);
    expect(sum.sealedCopies).toBe(1);
    expect(sum.totalValuePln).toBeCloseTo(2 * 4 + 12 + 100 + 40);
    expect(sum.totalValueEur).toBeCloseTo(sum.totalValuePln / 4);
    expect(sum.totalCostPln).toBe(3 * 2 + 50 + 20);
    expect(sum.rarityBreakdown.map((r) => r.rarity)).toEqual(['Hyper Rare', 'Rare']);
    expect(sum.finishBreakdown[0]).toEqual({ variant: 'NORMAL', count: 3 });
    const pm = profitMetrics(sum);
    expect(pm.hasCostBasis).toBe(true);
    expect(pm.isProfit).toBe(true);
    expect(profitMetrics({ totalValuePln: 0, totalCostPln: 0 }).profitLossPercent).toBeNull();
  });
});

describe('physical set filter', () => {
  it('excludes TCG Pocket sets', () => {
    expect(isPhysicalSet(makeSet({ setId: 'A1', name: 'Genetic Apex', apiSetId: 'A1' }))).toBe(false);
    expect(isPhysicalSet(makeSet({ setId: 'sv1', name: 'Scarlet & Violet', apiSetId: 'sv1' }))).toBe(true);
  });
});

describe('format & sort', () => {
  it('formats PLN/EUR like Android', () => {
    expect(formatPln(1234.5)).toBe('1 234,50 zł');
    expect(formatPln(0)).toBe('0,00 zł');
    expect(formatEur(1234567.891)).toBe('1 234 567,89 €');
    expect(formatPln(-5.5)).toBe('-5,50 zł');
    expect(formatTimestamp(0)).toBe('Brak synchronizacji');
    expect(formatTimestamp(new Date(2026, 11, 3, 9, 5).getTime())).toBe('03.12.2026 · 09:05');
  });
  it('sorts by number, rarity, price', () => {
    const a = card({ cardId: 'a', setId: 's', name: 'a', localId: '10', rarity: 'Common', trendEur: 1 });
    const b = card({ cardId: 'b', setId: 's', name: 'b', localId: '2', rarity: 'Hyper Rare', trendEur: 5 });
    const t = card({ cardId: 't', setId: 's', name: 't', localId: 'TG01', rarity: '' });
    expect([a, t, b].sort(compareByNumber).map((c) => c.cardId)).toEqual(['b', 'a', 't']);
    expect([a, t, b].sort((x, y) => compareByRarityDesc(x, y)).map((c) => c.cardId)).toEqual(['b', 'a', 't']);
    expect([a, t, b].sort((x, y) => compareByPriceDesc(x, y, 4)).map((c) => c.cardId)).toEqual(['b', 'a', 't']);
  });
});

describe('price sync schedule & colour', () => {
  it('isPriceSyncDue', () => {
    const noon = new Date(2026, 5, 10, 12, 0).getTime();
    expect(isPriceSyncDue(0, noon)).toBe(true);
    expect(isPriceSyncDue(noon - 3_600_000, noon)).toBe(false); // <6h
    expect(isPriceSyncDue(noon - 13 * 3_600_000, noon)).toBe(true); // >12h
    // 7h ago = 05:00, slot 06:00 passed → due
    expect(isPriceSyncDue(noon - 7 * 3_600_000, noon)).toBe(true);
    // 22:00 now, last sync 20:30 → <6h
    const late = new Date(2026, 5, 10, 22, 0).getTime();
    expect(isPriceSyncDue(new Date(2026, 5, 10, 20, 30).getTime(), late)).toBe(false);
    // 15:00 vs sync at 06:30: 8.5h, no new slot passed (next slot is 18:00)
    const three = new Date(2026, 5, 10, 15, 0).getTime();
    expect(isPriceSyncDue(new Date(2026, 5, 10, 6, 30).getTime(), three)).toBe(false);
    expect(lastSlotBoundary(noon)).toBe(new Date(2026, 5, 10, 6, 0).getTime());
    expect(lastSlotBoundary(late)).toBe(new Date(2026, 5, 10, 18, 0).getTime());
  });
  it('dominant accent colour', () => {
    const red = new Uint8ClampedArray(24 * 24 * 4);
    for (let i = 0; i < red.length; i += 4) [red[i], red[i + 1], red[i + 2], red[i + 3]] = [220, 20, 20, 255];
    const c = pickDominantAccentColor(red);
    expect(c).toMatch(/^#[0-9a-f]{6}$/);
    expect(parseInt(c!.slice(1, 3), 16)).toBeGreaterThan(parseInt(c!.slice(3, 5), 16));
    const gray = new Uint8ClampedArray(16).fill(128);
    for (let i = 3; i < gray.length; i += 4) gray[i] = 255;
    expect(pickDominantAccentColor(gray)).toBeNull();
  });
});
