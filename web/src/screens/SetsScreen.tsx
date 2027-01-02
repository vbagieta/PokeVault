import React, { useMemo, useState } from 'react';
import type {
  CardCatalogEntity,
  GroupedCollectionCard,
  GroupedCollectionSealed,
  ItemPriceTrend,
  SealedProductEntity,
  SetCardsSort,
  SetEntity,
  SetSealedSort,
  VaultPrefs,
} from '../domain/types';
import {
  cardNumberGroupKey,
  compareByTrendAsc,
  compareByTrendDesc,
  compareCardsByNumber,
  effectiveCardPricePln,
  effectiveSealedPricePln,
  languageShortBadge,
  normalizedRarityBucket,
  rarityDisplayPriority,
  sortedPrintVariants,
  trendKey,
} from '../domain/models';
import { formatInt, formatPrice, formatTrendBadge } from '../utils/formatters';
import { MediaImage } from '../components/MediaImage';
import { IconBack, IconClose, IconDownload, IconSearch } from '../components/Icons';

interface SetsScreenProps {
  sets: SetEntity[];
  allCards: CardCatalogEntity[];
  allSealed: SealedProductEntity[];
  groupedCardsById: Map<string, GroupedCollectionCard>;
  groupedSealedById: Map<string, GroupedCollectionSealed>;
  prefs: VaultPrefs;
  trends: Map<string, ItemPriceTrend>;
  mediaVersion: number;
  selectedSetId: string | null;
  onSelectSet: (setId: string | null) => void;
  onSelectCard: (card: CardCatalogEntity, siblings: CardCatalogEntity[]) => void;
  onSelectSealed: (sealed: SealedProductEntity) => void;
  onOpenModules: () => void;
}

export const SetsScreen: React.FC<SetsScreenProps> = ({
  sets,
  allCards,
  allSealed,
  groupedCardsById,
  groupedSealedById,
  prefs,
  trends,
  mediaVersion,
  selectedSetId,
  onSelectSet,
  onSelectCard,
  onSelectSealed,
  onOpenModules,
}) => {
  const [langFilter, setLangFilter] = useState<string>('ALL');
  const [statusFilter, setStatusFilter] = useState<'ALL' | 'STARTED' | 'COMPLETED'>('ALL');
  const [sortOrder, setSortOrder] = useState<'NEWEST' | 'OLDEST'>('NEWEST');
  const [setSearch, setSetSearch] = useState('');

  // Inside selected set
  const [detailTab, setDetailTab] = useState<'CARDS' | 'SEALED'>('CARDS');
  const [cardsFilter, setCardsFilter] = useState<'ALL' | 'MISSING' | 'COLLECTED'>('ALL');
  const [cardsSort, setCardsSort] = useState<SetCardsSort>(prefs.defaultSetCardsSort);
  const [sealedSort, setSealedSort] = useState<SetSealedSort>(prefs.defaultSetSealedSort);
  const [detailSearch, setDetailSearch] = useState('');

  const availableLangs = useMemo(() => {
    const s = new Set<string>();
    for (const set of sets) s.add(languageShortBadge(set.language));
    return [...s].sort();
  }, [sets]);

  const setProgress = useMemo(() => {
    const map = new Map<string, { ownedUnique: number; total: number }>();
    const cardsBySet = new Map<string, Set<string>>();
    const ownedBySet = new Map<string, Set<string>>();

    for (const c of allCards) {
      const gk = cardNumberGroupKey(c);
      let s = cardsBySet.get(c.setId);
      if (!s) {
        s = new Set();
        cardsBySet.set(c.setId, s);
      }
      s.add(gk);
      if (groupedCardsById.has(c.cardId)) {
        let o = ownedBySet.get(c.setId);
        if (!o) {
          o = new Set();
          ownedBySet.set(c.setId, o);
        }
        o.add(gk);
      }
    }

    for (const set of sets) {
      const total = cardsBySet.get(set.setId)?.size ?? set.totalCount;
      const ownedUnique = ownedBySet.get(set.setId)?.size ?? 0;
      map.set(set.setId, { ownedUnique, total });
    }
    return map;
  }, [sets, allCards, groupedCardsById]);

  const filteredSets = useMemo(() => {
    const q = setSearch.trim().toLowerCase();
    const list = sets.filter((s) => {
      if (prefs.hiddenSetIds.includes(s.setId)) return false;
      if (langFilter !== 'ALL' && languageShortBadge(s.language) !== langFilter) return false;
      const prog = setProgress.get(s.setId) ?? { ownedUnique: 0, total: 0 };
      if (statusFilter === 'STARTED' && prog.ownedUnique === 0) return false;
      if (statusFilter === 'COMPLETED' && (prog.total === 0 || prog.ownedUnique < prog.total)) return false;
      if (q && !s.name.toLowerCase().includes(q) && !s.apiSetId.toLowerCase().includes(q)) return false;
      return true;
    });
    list.sort((a, b) => {
      const da = a.releaseDate ?? '';
      const db = b.releaseDate ?? '';
      if (da !== db) return sortOrder === 'NEWEST' ? db.localeCompare(da) : da.localeCompare(db);
      return a.name.localeCompare(b.name);
    });
    return list;
  }, [sets, langFilter, statusFilter, sortOrder, setSearch, prefs.hiddenSetIds, setProgress]);

  const activeSet = selectedSetId ? sets.find((s) => s.setId === selectedSetId) ?? null : null;

  // Grouped cards inside active set
  const setCardGroups = useMemo(() => {
    if (!activeSet) return [];
    const byKey = new Map<string, CardCatalogEntity[]>();
    for (const c of allCards) {
      if (c.setId !== activeSet.setId) continue;
      const k = cardNumberGroupKey(c);
      const arr = byKey.get(k);
      if (arr) arr.push(c);
      else byKey.set(k, [c]);
    }
    const q = detailSearch.trim().toLowerCase();
    let groups = [...byKey.values()].map((list) => {
      const sorted = sortedPrintVariants(list);
      const primary = sorted[0];
      const totalQty = sorted.reduce((acc, c) => acc + (groupedCardsById.get(c.cardId)?.totalQuantity ?? 0), 0);
      return { primary, variants: sorted, totalQty };
    });

    if (cardsFilter === 'MISSING') groups = groups.filter((g) => g.totalQty === 0);
    if (cardsFilter === 'COLLECTED') groups = groups.filter((g) => g.totalQty > 0);
    if (q) {
      groups = groups.filter((g) =>
        g.variants.some(
          (v) =>
            v.name.toLowerCase().includes(q) ||
            v.displayNumber.toLowerCase().includes(q) ||
            v.localId.toLowerCase().includes(q)
        )
      );
    }

    const priceOf = (c: CardCatalogEntity) =>
      effectiveCardPricePln(c, 'NORMAL', prefs.eurPlnRate, prefs.priceMetricMode, prefs.usdPlnRate, prefs.priceSourceMode);
    const trendOf = (c: CardCatalogEntity) => trends.get(trendKey('card', c.cardId));

    groups.sort((a, b) => {
      switch (cardsSort) {
        case 'PRICE_DESC':
          return (priceOf(b.primary) ?? -1) - (priceOf(a.primary) ?? -1) || compareCardsByNumber(a.primary, b.primary);
        case 'PRICE_ASC':
          return (priceOf(a.primary) ?? Number.MAX_SAFE_INTEGER) - (priceOf(b.primary) ?? Number.MAX_SAFE_INTEGER) || compareCardsByNumber(a.primary, b.primary);
        case 'TREND_DESC':
          return compareByTrendDesc(trendOf(a.primary), trendOf(b.primary), () => compareCardsByNumber(a.primary, b.primary));
        case 'TREND_ASC':
          return compareByTrendAsc(trendOf(a.primary), trendOf(b.primary), () => compareCardsByNumber(a.primary, b.primary));
        case 'RARITY_DESC': {
          const d = rarityDisplayPriority(normalizedRarityBucket(a.primary.rarity), prefs.customRarityOrder) -
            rarityDisplayPriority(normalizedRarityBucket(b.primary.rarity), prefs.customRarityOrder);
          return d !== 0 ? d : compareCardsByNumber(a.primary, b.primary);
        }
        case 'RARITY_ASC': {
          const d = rarityDisplayPriority(normalizedRarityBucket(b.primary.rarity), prefs.customRarityOrder) -
            rarityDisplayPriority(normalizedRarityBucket(a.primary.rarity), prefs.customRarityOrder);
          return d !== 0 ? d : compareCardsByNumber(a.primary, b.primary);
        }
        default:
          return compareCardsByNumber(a.primary, b.primary);
      }
    });
    return groups;
  }, [activeSet, allCards, groupedCardsById, detailSearch, cardsFilter, cardsSort, prefs, trends]);

  const setSealedItems = useMemo(() => {
    if (!activeSet) return [];
    const q = detailSearch.trim().toLowerCase();
    const list = allSealed.filter((s) => {
      if (s.setId !== activeSet.setId) return false;
      if (q && !s.name.toLowerCase().includes(q)) return false;
      return true;
    });
    const priceOf = (s: SealedProductEntity) =>
      effectiveSealedPricePln(s, prefs.eurPlnRate, prefs.priceMetricMode, prefs.usdPlnRate, prefs.priceSourceMode);
    const trendOf = (s: SealedProductEntity) => trends.get(trendKey('sealed', s.sealedId));
    list.sort((a, b) => {
      switch (sealedSort) {
        case 'PRICE_DESC':
          return (priceOf(b) ?? -1) - (priceOf(a) ?? -1);
        case 'PRICE_ASC':
          return (priceOf(a) ?? Number.MAX_SAFE_INTEGER) - (priceOf(b) ?? Number.MAX_SAFE_INTEGER);
        case 'TREND_DESC':
          return compareByTrendDesc(trendOf(a), trendOf(b));
        case 'TREND_ASC':
          return compareByTrendAsc(trendOf(a), trendOf(b));
        default:
          return a.name.localeCompare(b.name);
      }
    });
    return list;
  }, [activeSet, allSealed, detailSearch, sealedSort, prefs, trends]);

  if (sets.length === 0) {
    return (
      <div className="page-container">
        <header className="page-header">
          <h1 className="page-title">Sety</h1>
        </header>
        <div className="empty-state">
          <div style={{ fontSize: 18, fontWeight: 700 }}>Brak zainstalowanych katalogów</div>
          <div style={{ color: 'var(--text-secondary)', maxWidth: 360 }}>
            Pobierz oficjalne moduły kart z GitHuba (`pokevault-assets`) lub zaimportuj lokalny plik `.zip`.
          </div>
          <button className="btn-primary" onClick={onOpenModules}>
            <IconDownload size={17} />
            <span>Pobierz moduły</span>
          </button>
        </div>
      </div>
    );
  }

  // DETAIL VIEW FOR A SELECTED SET
  if (activeSet) {
    const prog = setProgress.get(activeSet.setId) ?? { ownedUnique: 0, total: 0 };
    const pct = prog.total > 0 ? Math.round((prog.ownedUnique / prog.total) * 100) : 0;
    const hasSealed = allSealed.some((s) => s.setId === activeSet.setId);
    const activeDetailTab = !hasSealed ? 'CARDS' : detailTab;

    return (
      <div className="page-container">
        <header className="page-header">
          <div style={{ display: 'flex', alignItems: 'center', gap: 10, minWidth: 0 }}>
            <button
              className="icon-circle-btn sm"
              onClick={() => {
                setDetailSearch('');
                onSelectSet(null);
              }}
              aria-label="Wróć do setów"
            >
              <IconBack size={18} />
            </button>
            <div style={{ minWidth: 0 }}>
              <h1 className="page-title" style={{ fontSize: 21, whiteSpace: 'nowrap', overflow: 'hidden', textOverflow: 'ellipsis' }}>
                {activeSet.name}
              </h1>
              <div className="tnum" style={{ fontSize: 12, color: 'var(--text-secondary)' }}>
                {languageShortBadge(activeSet.language)} · {formatInt(prog.ownedUnique)} / {formatInt(prog.total)} ({pct}%)
              </div>
            </div>
          </div>
        </header>

        <div className="progress-track" style={{ marginBottom: 14 }}>
          <div className={`progress-fill ${pct >= 100 ? 'done' : ''}`} style={{ width: `${Math.min(100, pct)}%` }} />
        </div>

        <div className="search-bar">
          <IconSearch size={17} className="muted-text" />
          <input
            value={detailSearch}
            onChange={(e) => setDetailSearch(e.target.value)}
            placeholder={activeDetailTab === 'CARDS' ? 'Szukaj karty lub numeru…' : 'Szukaj produktu…'}
          />
          {detailSearch && (
            <button onClick={() => setDetailSearch('')} aria-label="Wyczyść">
              <IconClose size={16} className="muted-text" />
            </button>
          )}
        </div>

        {hasSealed && (
          <div className="segmented" style={{ marginBottom: 12, maxWidth: 420 }}>
            <button
              className={`segmented-btn ${activeDetailTab === 'CARDS' ? 'active' : ''}`}
              onClick={() => setDetailTab('CARDS')}
            >
              Karty ({formatInt(setCardGroups.length)})
            </button>
            <button
              className={`segmented-btn ${activeDetailTab === 'SEALED' ? 'active' : ''}`}
              onClick={() => setDetailTab('SEALED')}
            >
              Produkty ({formatInt(setSealedItems.length)})
            </button>
          </div>
        )}

        <div className="controls-row">
          {activeDetailTab === 'CARDS' && (
            <div className="chip-scroll">
              {(['ALL', 'MISSING', 'COLLECTED'] as const).map((f) => (
                <button
                  key={f}
                  className={`chip ${cardsFilter === f ? 'active' : ''}`}
                  onClick={() => setCardsFilter(f)}
                >
                  {f === 'ALL' ? 'Wszystkie' : f === 'MISSING' ? 'Niezebrane' : 'Zebrane'}
                </button>
              ))}
            </div>
          )}
          <div style={{ marginLeft: 'auto' }}>
            {activeDetailTab === 'CARDS' ? (
              <select className="select-pill" value={cardsSort} onChange={(e) => setCardsSort(e.target.value as SetCardsSort)}>
                <option value="NUMBER">Numer</option>
                <option value="PRICE_DESC">Cena ↓</option>
                <option value="PRICE_ASC">Cena ↑</option>
                <option value="TREND_DESC">Trend ↑</option>
                <option value="TREND_ASC">Trend ↓</option>
                <option value="RARITY_DESC">Rzadkość ↓</option>
                <option value="RARITY_ASC">Rzadkość ↑</option>
              </select>
            ) : (
              <select className="select-pill" value={sealedSort} onChange={(e) => setSealedSort(e.target.value as SetSealedSort)}>
                <option value="DEFAULT">Domyślnie</option>
                <option value="PRICE_DESC">Cena ↓</option>
                <option value="PRICE_ASC">Cena ↑</option>
                <option value="TREND_DESC">Trend ↑</option>
                <option value="TREND_ASC">Trend ↓</option>
              </select>
            )}
          </div>
        </div>

        {activeDetailTab === 'CARDS' ? (
          <div className="cards-grid" style={{ '--cols': prefs.defaultGridColumns === 2 ? 2 : 3 } as React.CSSProperties}>
            {setCardGroups.map((g) => {
              const price = effectiveCardPricePln(
                g.primary,
                'NORMAL',
                prefs.eurPlnRate,
                prefs.priceMetricMode,
                prefs.usdPlnRate,
                prefs.priceSourceMode
              );
              const trendBadge = formatTrendBadge(trends.get(trendKey('card', g.primary.cardId)));
              return (
                <button
                  key={g.primary.cardId}
                  className="item-tile"
                  onClick={() => onSelectCard(g.primary, g.variants)}
                >
                  <div className="card-artwork-box">
                    <MediaImage
                      rawUrl={g.primary.imageUrl}
                      customKey={`card|${g.primary.cardId}`}
                      tcgplayerId={g.primary.tcgplayerProductId}
                      alt={g.primary.name}
                      fallbackLabel={g.primary.displayNumber}
                      mediaVersion={mediaVersion}
                    />
                    {g.totalQty === 0 ? (
                      <span className="tile-badge-missing">Brak</span>
                    ) : (
                      <span className="tile-badge-qty tnum">×{g.totalQty}</span>
                    )}
                  </div>
                  <div className="tile-name">{g.primary.name}</div>
                  <div className="tile-meta tnum">
                    {g.primary.displayNumber}{g.variants.length > 1 ? ` · ${g.variants.length} wer.` : ''}
                  </div>
                  <div className="tile-price-row">
                    <span className={`tile-price tnum ${price == null ? 'muted' : ''}`}>
                      {price != null ? formatPrice(price) : 'Brak ceny'}
                    </span>
                    {trendBadge && (
                      <span className={`tile-trend tnum ${trendBadge.colorClass}`}>{trendBadge.text}</span>
                    )}
                  </div>
                </button>
              );
            })}
          </div>
        ) : (
          <div className="sealed-grid">
            {setSealedItems.map((sp) => {
              const qty = groupedSealedById.get(sp.sealedId)?.totalQuantity ?? 0;
              const price = effectiveSealedPricePln(sp, prefs.eurPlnRate, prefs.priceMetricMode, prefs.usdPlnRate, prefs.priceSourceMode);
              const trendBadge = formatTrendBadge(trends.get(trendKey('sealed', sp.sealedId)));
              const plate = prefs.whiteboxColors[sp.sealedId] || '#e8e8ed';
              return (
                <button key={sp.sealedId} className="item-tile" onClick={() => onSelectSealed(sp)}>
                  <div className="sealed-artwork-box" style={{ background: plate }}>
                    <MediaImage
                      rawUrl={sp.imageUrl}
                      customKey={`sealed|${sp.sealedId}`}
                      tcgplayerId={sp.tcgplayerProductId}
                      alt={sp.name}
                      fallbackLabel="Sealed"
                      mediaVersion={mediaVersion}
                    />
                    {qty > 0 && <span className="tile-badge-qty tnum">×{qty}</span>}
                  </div>
                  <div className="tile-name">{sp.name}</div>
                  <div className="tile-price-row">
                    <span className={`tile-price tnum ${price == null ? 'muted' : ''}`}>
                      {price != null ? formatPrice(price) : 'Brak ceny'}
                    </span>
                    {trendBadge && (
                      <span className={`tile-trend tnum ${trendBadge.colorClass}`}>{trendBadge.text}</span>
                    )}
                  </div>
                </button>
              );
            })}
          </div>
        )}
      </div>
    );
  }

  // SETS LIST
  return (
    <div className="page-container">
      <header className="page-header">
        <h1 className="page-title">Sety ({formatInt(filteredSets.length)})</h1>
        <button className="btn-secondary" onClick={onOpenModules} style={{ height: 36, fontSize: 12.5 }}>
          <IconDownload size={15} />
          <span>Moduły</span>
        </button>
      </header>

      <div className="sets-toolbar-desktop">
        <div className="search-bar sets-search-inline">
          <IconSearch size={17} className="muted-text" />
          <input
            value={setSearch}
            onChange={(e) => setSetSearch(e.target.value)}
            placeholder="Szukaj seta po nazwie lub kodzie…"
          />
          {setSearch && (
            <button onClick={() => setSetSearch('')} aria-label="Wyczyść">
              <IconClose size={16} className="muted-text" />
            </button>
          )}
        </div>

        <div className="controls-row" style={{ flex: 1, marginBottom: 0 }}>
          <div className="chip-scroll">
            <button className={`chip ${langFilter === 'ALL' ? 'active' : ''}`} onClick={() => setLangFilter('ALL')}>
              Wszystkie
            </button>
            {availableLangs.map((lang) => (
              <button key={lang} className={`chip ${langFilter === lang ? 'active' : ''}`} onClick={() => setLangFilter(lang)}>
                {lang}
              </button>
            ))}
          </div>

          <div style={{ marginLeft: 'auto', display: 'flex', gap: 8 }}>
            <select className="select-pill" value={statusFilter} onChange={(e) => setStatusFilter(e.target.value as 'ALL' | 'STARTED' | 'COMPLETED')}>
              <option value="ALL">Wszystkie</option>
              <option value="STARTED">Rozpoczęte</option>
              <option value="COMPLETED">Kompletne</option>
            </select>
            <select className="select-pill" value={sortOrder} onChange={(e) => setSortOrder(e.target.value as 'NEWEST' | 'OLDEST')}>
              <option value="NEWEST">Najnowsze</option>
              <option value="OLDEST">Najstarsze</option>
            </select>
          </div>
        </div>
      </div>

      <div className="sets-grid">
        {filteredSets.map((set) => {
          const prog = setProgress.get(set.setId) ?? { ownedUnique: 0, total: 0 };
          const pct = prog.total > 0 ? Math.round((prog.ownedUnique / prog.total) * 100) : 0;
          return (
            <button key={set.setId} className="set-card" onClick={() => onSelectSet(set.setId)}>
              <div className="set-card-top">
                <div className="set-logo-box">
                  <MediaImage rawUrl={set.logoUrl} alt={set.name} fallbackLabel={set.apiSetId} mediaVersion={mediaVersion} />
                </div>
                <div style={{ minWidth: 0, flex: 1 }}>
                  <div style={{ fontSize: 15, fontWeight: 600, whiteSpace: 'nowrap', overflow: 'hidden', textOverflow: 'ellipsis' }}>
                    {set.name}
                  </div>
                  <div style={{ fontSize: 12, color: 'var(--text-secondary)', marginTop: 2 }}>
                    {languageShortBadge(set.language)} · {set.apiSetId.toUpperCase()}
                    {set.releaseDate ? ` · ${set.releaseDate.slice(0, 4)}` : ''}
                  </div>
                </div>
                <span className="tnum" style={{ fontSize: 13, fontWeight: 700, color: pct >= 100 ? 'var(--profit)' : 'var(--text-secondary)' }}>
                  {pct}%
                </span>
              </div>
              <div className="progress-track">
                <div className={`progress-fill ${pct >= 100 ? 'done' : ''}`} style={{ width: `${Math.min(100, pct)}%` }} />
              </div>
              <div className="tnum" style={{ fontSize: 12, color: 'var(--text-muted)', display: 'flex', justifyContent: 'space-between' }}>
                <span>{formatInt(prog.ownedUnique)} / {formatInt(prog.total)} kart</span>
                {pct >= 100 && <span className="profit-text">Komplet</span>}
              </div>
            </button>
          );
        })}
      </div>
    </div>
  );
};
