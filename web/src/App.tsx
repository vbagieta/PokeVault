import React, { useCallback, useEffect, useMemo, useState } from 'react';
import { getDb, loadPrefs, savePrefs } from './db/database';
import type {
  CardCatalogEntity,
  CollectionItemEntity,
  GroupedCollectionCard,
  GroupedCollectionSealed,
  ItemPriceTrend,
  PortfolioSnapshotEntity,
  SealedCollectionItemEntity,
  SealedProductEntity,
  SetEntity,
  VaultPrefs,
} from './domain/types';
import { DEFAULT_PREFS } from './domain/types';
import { effectiveCardPricePln, effectiveSealedPricePln } from './domain/models';
import { setFormatterConfig } from './utils/formatters';
import {
  addCardToCollection,
  addSealedToCollection,
  computeItemTrends,
  deleteCardEntry,
  deleteSealedEntry,
  setCardManualPrice,
  setCardPreferredSource,
  setSealedManualPrice,
  setSealedPreferredSource,
  syncHistoricalCardmarketPrices,
  updateCardEntry,
  updateSealedEntry,
  upsertCustomCard,
  upsertCustomSealed,
} from './services/repository';
import { DesktopSidebar, MobileBottomNav, type NavTab } from './components/Navigation';
import { CollectionScreen } from './screens/CollectionScreen';
import { SetsScreen } from './screens/SetsScreen';
import { ChartScreen } from './screens/ChartScreen';
import { SettingsScreen } from './screens/SettingsScreen';
import { ItemDetailSheet } from './components/ItemDetailSheet';
import { SearchModal } from './components/SearchModal';
import { AddCustomItemModal } from './components/AddCustomItemModal';
import { ScannerModal } from './components/ScannerModal';

interface ToastItem {
  id: number;
  msg: string;
  isError?: boolean;
}

export const App: React.FC = () => {
  const [loaded, setLoaded] = useState(false);
  const [prefs, setPrefs] = useState<VaultPrefs>(DEFAULT_PREFS);
  const [sets, setSets] = useState<SetEntity[]>([]);
  const [allCards, setAllCards] = useState<CardCatalogEntity[]>([]);
  const [allSealed, setAllSealed] = useState<SealedProductEntity[]>([]);
  const [colItems, setColItems] = useState<CollectionItemEntity[]>([]);
  const [sealedColItems, setSealedColItems] = useState<SealedCollectionItemEntity[]>([]);
  const [snapshots, setSnapshots] = useState<PortfolioSnapshotEntity[]>([]);
  const [trends, setTrends] = useState<Map<string, ItemPriceTrend>>(new Map());
  const [mediaVersion, setMediaVersion] = useState(0);

  const [activeTab, setActiveTab] = useState<NavTab>('collection');
  const [selectedSetId, setSelectedSetId] = useState<string | null>(null);
  const [settingsOpen, setSettingsOpen] = useState(false);
  const [settingsSubPage, setSettingsSubPage] = useState<'ROOT' | 'MODULES'>('ROOT');
  const [searchOpen, setSearchOpen] = useState(false);
  const [scannerOpen, setScannerOpen] = useState(false);
  const [addCustomOpen, setAddCustomOpen] = useState(false);
  const [editingCustomCard, setEditingCustomCard] = useState<CardCatalogEntity | null>(null);
  const [editingCustomSealed, setEditingCustomSealed] = useState<SealedProductEntity | null>(null);

  const [detailCard, setDetailCard] = useState<{ card: CardCatalogEntity; siblings: CardCatalogEntity[] } | null>(null);
  const [detailSealed, setDetailSealed] = useState<SealedProductEntity | null>(null);

  const [toasts, setToasts] = useState<ToastItem[]>([]);
  const pushToast = useCallback((msg: string, isError = false) => {
    const id = Date.now() + Math.random();
    setToasts((prev) => [...prev.slice(-2), { id, msg, isError }]);
    window.setTimeout(() => {
      setToasts((prev) => prev.filter((t) => t.id !== id));
    }, 3200);
  }, []);

  const reloadAll = useCallback(async () => {
    const db = await getDb();
    const [p, s, c, sp, ci, sci, snaps] = await Promise.all([
      loadPrefs(),
      db.getAll('sets'),
      db.getAll('cards'),
      db.getAll('sealedProducts'),
      db.getAll('collectionItems'),
      db.getAll('sealedCollectionItems'),
      db.getAll('portfolioSnapshots'),
    ]);
    setFormatterConfig(p.displayCurrency, p.eurPlnRate);
    setPrefs(p);
    setSets(s);
    setAllCards(c);
    setAllSealed(sp);
    setColItems(ci);
    setSealedColItems(sci);
    setSnapshots(snaps);

    const cardById = new Map(c.map((x) => [x.cardId, x]));
    const sealedById = new Map(sp.map((x) => [x.sealedId, x]));
    const ownedCardsList = [...new Set(ci.map((i) => i.cardId))]
      .map((id) => cardById.get(id))
      .filter((x): x is CardCatalogEntity => !!x);
    const ownedSealedList = [...new Set(sci.map((i) => i.sealedId))]
      .map((id) => sealedById.get(id))
      .filter((x): x is SealedProductEntity => !!x);
    const computedTrends = await computeItemTrends(p, ownedCardsList, ownedSealedList);
    setTrends(computedTrends);
    setLoaded(true);
  }, []);

  useEffect(() => {
    void (async () => {
      await reloadAll();
      // Silent background historical Cardmarket sync
      void syncHistoricalCardmarketPrices().then(() => reloadAll());
    })();
  }, [reloadAll]);

  const updatePrefs = useCallback(
    async (patch: Partial<VaultPrefs>) => {
      const next = { ...prefs, ...patch };
      setFormatterConfig(next.displayCurrency, next.eurPlnRate);
      setPrefs(next);
      await savePrefs(next);
      if (patch.priceSourceMode || patch.priceMetricMode || patch.cardTrendRange || patch.displayCurrency) {
        await reloadAll();
      }
    },
    [prefs, reloadAll]
  );

  // Keep detail modal entities fresh when DB updates
  const cardById = useMemo(() => new Map(allCards.map((c) => [c.cardId, c])), [allCards]);
  const sealedById = useMemo(() => new Map(allSealed.map((s) => [s.sealedId, s])), [allSealed]);

  const groupedCards: GroupedCollectionCard[] = useMemo(() => {
    const map = new Map<string, CollectionItemEntity[]>();
    for (const entry of colItems) {
      const arr = map.get(entry.cardId);
      if (arr) arr.push(entry);
      else map.set(entry.cardId, [entry]);
    }
    const out: GroupedCollectionCard[] = [];
    for (const [cid, entries] of map) {
      const card = cardById.get(cid);
      if (!card) continue;
      out.push({
        card,
        entries: [...entries].sort((a, b) => b.addedAt - a.addedAt),
        totalQuantity: entries.reduce((acc, e) => acc + Math.max(1, e.quantity), 0),
        latestAddedAt: Math.max(...entries.map((e) => e.addedAt)),
      });
    }
    return out;
  }, [colItems, cardById]);

  const groupedSealed: GroupedCollectionSealed[] = useMemo(() => {
    const map = new Map<string, SealedCollectionItemEntity[]>();
    for (const entry of sealedColItems) {
      const arr = map.get(entry.sealedId);
      if (arr) arr.push(entry);
      else map.set(entry.sealedId, [entry]);
    }
    const out: GroupedCollectionSealed[] = [];
    for (const [sid, entries] of map) {
      const sp = sealedById.get(sid);
      if (!sp) continue;
      out.push({
        sealed: sp,
        entries: [...entries].sort((a, b) => b.addedAt - a.addedAt),
        totalQuantity: entries.reduce((acc, e) => acc + Math.max(1, e.quantity), 0),
        latestAddedAt: Math.max(...entries.map((e) => e.addedAt)),
      });
    }
    return out;
  }, [sealedColItems, sealedById]);

  const groupedCardsById = useMemo(() => new Map(groupedCards.map((g) => [g.card.cardId, g])), [groupedCards]);
  const groupedSealedById = useMemo(() => new Map(groupedSealed.map((g) => [g.sealed.sealedId, g])), [groupedSealed]);

  const { portfolioValuePln, totalCount } = useMemo(() => {
    let val = 0;
    let cnt = 0;
    for (const g of groupedCards) {
      for (const e of g.entries) {
        const p = effectiveCardPricePln(g.card, e.variant, prefs.eurPlnRate, prefs.priceMetricMode, prefs.usdPlnRate, prefs.priceSourceMode) ?? 0;
        val += p * Math.max(1, e.quantity);
        cnt += Math.max(1, e.quantity);
      }
    }
    for (const g of groupedSealed) {
      const p = effectiveSealedPricePln(g.sealed, prefs.eurPlnRate, prefs.priceMetricMode, prefs.usdPlnRate, prefs.priceSourceMode) ?? 0;
      val += p * Math.max(1, g.totalQuantity);
      cnt += Math.max(1, g.totalQuantity);
    }
    return { portfolioValuePln: val, totalCount: cnt };
  }, [groupedCards, groupedSealed, prefs]);

  const handleSelectTab = (tab: NavTab) => {
    setSettingsOpen(false);
    setActiveTab(tab);
    if (tab === 'chart') window.scrollTo({ top: 0, behavior: 'auto' });
  };

  const openModules = () => {
    setSettingsSubPage('MODULES');
    setSettingsOpen(true);
  };

  const openSettingsRoot = () => {
    setSettingsSubPage('ROOT');
    setSettingsOpen(true);
  };

  const liveDetailCard = detailCard ? cardById.get(detailCard.card.cardId) ?? detailCard.card : null;
  const liveDetailSealed = detailSealed ? sealedById.get(detailSealed.sealedId) ?? detailSealed : null;

  if (!loaded) {
    return (
      <div style={{ minHeight: '100dvh', display: 'flex', alignItems: 'center', justifyContent: 'center', background: '#000', color: '#888', fontSize: 14 }}>
        Ładowanie PokéVault…
      </div>
    );
  }

  return (
    <div className="app-shell">
      <DesktopSidebar
        activeTab={activeTab}
        showSettings={settingsOpen}
        onSelectTab={handleSelectTab}
        onOpenSearch={() => setSearchOpen(true)}
        onOpenScanner={() => setScannerOpen(true)}
        onOpenAddCustom={() => setAddCustomOpen(true)}
        onOpenSettings={openSettingsRoot}
        portfolioValuePln={portfolioValuePln}
        totalCount={totalCount}
        displayCurrency={prefs.displayCurrency}
        onToggleCurrency={(c) => void updatePrefs({ displayCurrency: c })}
      />

      <main className="app-main">
        {settingsOpen ? (
          <SettingsScreen
            prefs={prefs}
            setsCount={sets.length}
            cardsCount={allCards.length}
            sealedCount={allSealed.length}
            initialSubPage={settingsSubPage}
            onUpdatePrefs={updatePrefs}
            onDataChanged={reloadAll}
            onMediaChanged={() => setMediaVersion((v) => v + 1)}
            onToast={pushToast}
            onClose={() => setSettingsOpen(false)}
          />
        ) : activeTab === 'collection' ? (
          <CollectionScreen
            groupedCards={groupedCards}
            groupedSealed={groupedSealed}
            prefs={prefs}
            trends={trends}
            mediaVersion={mediaVersion}
            hasCatalogData={sets.length > 0}
            onSelectCard={(card) => setDetailCard({ card, siblings: [card] })}
            onSelectSealed={(sealed) => setDetailSealed(sealed)}
            onOpenAddCustom={() => setAddCustomOpen(true)}
            onOpenScanner={() => setScannerOpen(true)}
            onOpenSettings={openSettingsRoot}
            onGoToSets={() => handleSelectTab('sets')}
            onOpenModules={openModules}
          />
        ) : activeTab === 'sets' ? (
          <SetsScreen
            sets={sets}
            allCards={allCards}
            allSealed={allSealed}
            groupedCardsById={groupedCardsById}
            groupedSealedById={groupedSealedById}
            prefs={prefs}
            trends={trends}
            mediaVersion={mediaVersion}
            selectedSetId={selectedSetId}
            onSelectSet={setSelectedSetId}
            onSelectCard={(card, siblings) => setDetailCard({ card, siblings })}
            onSelectSealed={(sealed) => setDetailSealed(sealed)}
            onOpenModules={openModules}
          />
        ) : (
          <ChartScreen
            snapshots={snapshots}
            groupedCards={groupedCards}
            groupedSealed={groupedSealed}
            prefs={prefs}
            trends={trends}
            mediaVersion={mediaVersion}
            onSelectCard={(card) => setDetailCard({ card, siblings: [card] })}
            onSelectSealed={(sealed) => setDetailSealed(sealed)}
            onOpenSettings={openSettingsRoot}
          />
        )}
      </main>

      {!settingsOpen && (
        <MobileBottomNav
          activeTab={activeTab}
          onSelectTab={handleSelectTab}
          onOpenSearch={() => setSearchOpen(true)}
        />
      )}

      {(liveDetailCard || liveDetailSealed) && (
        <ItemDetailSheet
          card={liveDetailCard}
          variantCards={detailCard?.siblings.map((s) => cardById.get(s.cardId) ?? s)}
          sealed={liveDetailSealed}
          ownedCardEntries={
            liveDetailCard
              ? (detailCard?.siblings ?? [liveDetailCard]).flatMap(
                  (s) => groupedCardsById.get(s.cardId)?.entries ?? []
                )
              : []
          }
          ownedSealedEntries={
            liveDetailSealed ? groupedSealedById.get(liveDetailSealed.sealedId)?.entries ?? [] : []
          }
          prefs={prefs}
          mediaVersion={mediaVersion}
          onDismiss={() => {
            setDetailCard(null);
            setDetailSealed(null);
          }}
          onAddCard={async (cid, v, cond, q, p) => {
            await addCardToCollection(cid, v, cond, q, p);
            await reloadAll();
          }}
          onUpdateCardEntry={async (e) => {
            await updateCardEntry(e);
            await reloadAll();
          }}
          onDeleteCardEntry={async (id) => {
            await deleteCardEntry(id);
            await reloadAll();
          }}
          onAddSealed={async (sid, cond, q, p) => {
            await addSealedToCollection(sid, cond, q, p);
            await reloadAll();
          }}
          onUpdateSealedEntry={async (e) => {
            await updateSealedEntry(e);
            await reloadAll();
          }}
          onDeleteSealedEntry={async (id) => {
            await deleteSealedEntry(id);
            await reloadAll();
          }}
          onSetManualPrice={async (type, id, pricePln) => {
            if (type === 'card') await setCardManualPrice(id, pricePln);
            else await setSealedManualPrice(id, pricePln);
            await reloadAll();
          }}
          onSetPreferredSource={async (type, id, src) => {
            if (type === 'card') await setCardPreferredSource(id, src);
            else await setSealedPreferredSource(id, src);
            await reloadAll();
          }}
          onSetWhiteboxColor={async (sid, hex) => {
            const next = { ...prefs.whiteboxColors };
            if (hex) next[sid] = hex;
            else delete next[sid];
            await updatePrefs({ whiteboxColors: next });
          }}
          onSetHistorySourcePref={async (k, src) => {
            await updatePrefs({ itemHistorySources: { ...prefs.itemHistorySources, [k]: src } });
          }}
          onEditCustom={
            liveDetailCard?.cardId.startsWith('custom_')
              ? () => {
                  setEditingCustomCard(liveDetailCard);
                  setEditingCustomSealed(null);
                  setAddCustomOpen(true);
                }
              : liveDetailSealed?.sealedId.startsWith('custom_')
                ? () => {
                    setEditingCustomSealed(liveDetailSealed);
                    setEditingCustomCard(null);
                    setAddCustomOpen(true);
                  }
                : undefined
          }
          onMediaChanged={() => setMediaVersion((v) => v + 1)}
          onToast={pushToast}
        />
      )}

      {searchOpen && (
        <SearchModal
          allCards={allCards}
          allSealed={allSealed}
          prefs={prefs}
          mediaVersion={mediaVersion}
          onSelectCard={(card) => setDetailCard({ card, siblings: [card] })}
          onSelectSealed={(sealed) => setDetailSealed(sealed)}
          onDismiss={() => setSearchOpen(false)}
        />
      )}

      {scannerOpen && (
        <ScannerModal
          allCards={allCards}
          mediaVersion={mediaVersion}
          onSelectCard={(card) => setDetailCard({ card, siblings: [card] })}
          onDismiss={() => setScannerOpen(false)}
        />
      )}

      {addCustomOpen && (
        <AddCustomItemModal
          editCard={editingCustomCard}
          editSealed={editingCustomSealed}
          onSaveCard={async (card, init) => {
            await upsertCustomCard(card, init);
            await reloadAll();
            pushToast(editingCustomCard ? 'Zapisano zmiany w karcie.' : 'Dodano własną kartę.');
          }}
          onSaveSealed={async (sp, init) => {
            await upsertCustomSealed(sp, init);
            await reloadAll();
            pushToast(editingCustomSealed ? 'Zapisano zmiany w produkcie.' : 'Dodano własny produkt.');
          }}
          onMediaChanged={() => setMediaVersion((v) => v + 1)}
          onDismiss={() => {
            setAddCustomOpen(false);
            setEditingCustomCard(null);
            setEditingCustomSealed(null);
          }}
        />
      )}

      <div className="toast-container">
        {toasts.map((t) => (
          <div key={t.id} className={`toast ${t.isError ? 'error' : ''}`}>
            {t.msg}
          </div>
        ))}
      </div>
    </div>
  );
};
