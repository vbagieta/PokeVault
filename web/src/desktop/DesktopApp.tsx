// Dedicated Desktop Shell (Left Sidebar + Sticky Command Bar + Split Inspector Panel)

import React, { useCallback, useEffect, useMemo, useRef, useState } from 'react';
import { CardCatalogEntity, GroupedCollectionCard, parsePriceType, SealedProductEntity, SetEntity } from '../domain/models';
import { repository } from '../data/repository';
import { useVaultState } from '../hooks/useVaultState';
import { formatPln } from '../utils/formatters';
import { VaultToast } from '../components/Controls';
import {
  AddIcon,
  ClearIcon,
  CollectionsIcon,
  DownloadIcon,
  GridViewIcon,
  RefreshIcon,
  ScannerIcon,
  SearchIcon,
  SettingsIcon,
  ShowChartIcon,
} from '../components/VaultIcons';
import { DesktopCollectionView } from './DesktopCollectionView';
import { DesktopSetsView } from './DesktopSetsView';
import { DesktopChartView } from './DesktopChartView';
import { DesktopSettingsView } from './DesktopSettingsView';
import { DesktopRemoteErasView } from './DesktopRemoteErasView';
import { DesktopScannerView } from './DesktopScannerView';
import { DesktopCardInspector, DesktopSealedInspector } from './DesktopInspector';
import { DesktopCustomItemModal } from './DesktopCustomItemModal';

type DesktopRoute = 'COLLECTION' | 'SETS' | 'CHART' | 'ERAS' | 'SCANNER' | 'SETTINGS';

export const DesktopApp: React.FC = () => {
  const vault = useVaultState();
  const searchInputRef = useRef<HTMLInputElement>(null);

  const [route, setRoute] = useState<DesktopRoute>('COLLECTION');
  const [collectionSearch, setCollectionSearch] = useState('');
  const [setsSearch, setSetsSearch] = useState('');
  const [activeSet, setActiveSet] = useState<SetEntity | null>(null);

  const [inspectedCard, setInspectedCard] = useState<CardCatalogEntity | null>(null);
  const [inspectedVariants, setInspectedVariants] = useState<CardCatalogEntity[]>([]);
  const [inspectedSealed, setInspectedSealed] = useState<SealedProductEntity | null>(null);

  const [showCustomModal, setShowCustomModal] = useState(false);
  const [editingCustomCard, setEditingCustomCard] = useState<CardCatalogEntity | null>(null);
  const [editingCustomSealed, setEditingCustomSealed] = useState<SealedProductEntity | null>(null);
  const [syncingPrices, setSyncingPrices] = useState(false);

  const [toastMsg, setToastMsg] = useState<string | null>(null);
  const toastTimerRef = useRef<number | null>(null);

  const showToast = useCallback((msg: string) => {
    setToastMsg(msg);
    if (toastTimerRef.current !== null) window.clearTimeout(toastTimerRef.current);
    const isErr = /błąd|nie udało|nieprawidłowy|brak miejsca/i.test(msg);
    toastTimerRef.current = window.setTimeout(() => {
      setToastMsg(null);
      toastTimerRef.current = null;
    }, isErr ? 4200 : 2800);
  }, []);

  useEffect(() => () => {
    if (toastTimerRef.current !== null) window.clearTimeout(toastTimerRef.current);
  }, []);

  const searchValue = route === 'COLLECTION' ? collectionSearch : setsSearch;
  const setSearchValue = (v: string) => {
    if (route === 'COLLECTION') setCollectionSearch(v);
    else {
      if (route !== 'SETS') setRoute('SETS');
      setSetsSearch(v);
    }
  };

  // Global desktop keyboard shortcuts: Ctrl+K / / -> focus search, Esc -> close inspector
  useEffect(() => {
    const onKey = (e: KeyboardEvent) => {
      const target = e.target as HTMLElement | null;
      const typing =
        target && (target.tagName === 'INPUT' || target.tagName === 'TEXTAREA' || target.isContentEditable);

      if ((e.ctrlKey || e.metaKey) && e.key.toLowerCase() === 'k') {
        e.preventDefault();
        searchInputRef.current?.focus();
        return;
      }
      if (e.key === '/' && !typing) {
        e.preventDefault();
        searchInputRef.current?.focus();
        return;
      }
      if (e.key === 'Escape' && !showCustomModal && !editingCustomCard && !editingCustomSealed) {
        if (typing && target === searchInputRef.current && searchValue) {
          setSearchValue('');
        } else if (inspectedCard || inspectedSealed) {
          setInspectedCard(null);
          setInspectedSealed(null);
        }
      }
      if (!typing && !e.ctrlKey && !e.metaKey && !e.altKey) {
        if (e.key === '1') setRoute('COLLECTION');
        else if (e.key === '2') setRoute('SETS');
        else if (e.key === '3') setRoute('CHART');
      }
    };
    window.addEventListener('keydown', onKey);
    return () => window.removeEventListener('keydown', onKey);
  }, [searchValue, inspectedCard, inspectedSealed, showCustomModal, editingCustomCard, editingCustomSealed]);

  const openCardInspector = useCallback((card: CardCatalogEntity, preloadedVariants?: CardCatalogEntity[]) => {
    setInspectedSealed(null);
    setInspectedCard(card);
    if (preloadedVariants && preloadedVariants.length > 0) {
      setInspectedVariants(preloadedVariants);
    } else {
      setInspectedVariants([card]);
      void repository.getSiblingPrintVariants(card).then((sibs) => setInspectedVariants(sibs));
    }
  }, []);

  const openSealedInspector = useCallback((sealed: SealedProductEntity) => {
    setInspectedCard(null);
    setInspectedSealed(sealed);
  }, []);

  const ownedByCardId = useMemo(
    () => new Map(vault.groupedCollection.map((g) => [g.card.cardId, g])),
    [vault.groupedCollection]
  );
  const ownedBySealedId = useMemo(
    () => new Map(vault.groupedSealedCollection.map((g) => [g.sealed.sealedId, g])),
    [vault.groupedSealedCollection]
  );

  const inspectedOwnedGroup = useMemo<GroupedCollectionCard | null>(() => {
    if (!inspectedCard) return null;
    const cards = inspectedVariants.length > 0 ? inspectedVariants : [inspectedCard];
    const entries: GroupedCollectionCard['entries'] = [];
    let qty = 0;
    let latest = 0;
    for (const c of cards) {
      const g = ownedByCardId.get(c.cardId);
      if (g) {
        entries.push(...g.entries);
        qty += g.totalQuantity;
        latest = Math.max(latest, g.latestAddedAt);
      }
    }
    if (entries.length === 0) return null;
    entries.sort((a, b) => b.item.addedAt - a.item.addedAt);
    return { card: inspectedCard, entries, totalQuantity: qty, latestAddedAt: latest };
  }, [inspectedCard, inspectedVariants, ownedByCardId]);

  const inspectedSealedOwned = inspectedSealed ? ownedBySealedId.get(inspectedSealed.sealedId) ?? null : null;
  const priceType = parsePriceType(vault.prefs.priceMetricMode);
  const summary = vault.portfolioSummary;
  const hasInspector = Boolean(inspectedCard || inspectedSealed);

  const handleQuickSyncPrices = async () => {
    if (syncingPrices) return;
    setSyncingPrices(true);
    try {
      const stats = await repository.syncCollectionPricesAndRecordSnapshot(true);
      showToast(`Zsynchronizowano ceny: ${stats.pricedCount}/${stats.checkedCount} (1 EUR = ${stats.eurPlnRate.toFixed(2).replace('.', ',')} zł)`);
    } catch (err) {
      showToast(`Błąd synchronizacji cen: ${err instanceof Error ? err.message : String(err)}`);
    } finally {
      setSyncingPrices(false);
    }
  };

  const titleLabel =
    route === 'COLLECTION'
      ? 'Kolekcja'
      : route === 'SETS'
      ? activeSet
        ? activeSet.name
        : 'Sety'
      : route === 'CHART'
      ? 'Wykres kolekcji'
      : route === 'ERAS'
      ? 'Katalogi kart'
      : route === 'SCANNER'
      ? 'Skaner kart'
      : 'Ustawienia';

  return (
    <div className="pv-desktop">
      {/* Left Navigation Sidebar */}
      <aside className="pvd-sidebar">
        <div className="pvd-brand">
          <img src="./icons/icon-192.png" alt="PokéVault" className="pvd-brand-icon" />
          <span className="pvd-brand-title">PokéVault</span>
          <span className="pvd-brand-ver tnum">2.0</span>
        </div>

        <nav className="pvd-nav-group" aria-label="Główna nawigacja">
          <button
            type="button"
            className={`pvd-nav-item ${route === 'COLLECTION' ? 'active' : ''}`}
            onClick={() => setRoute('COLLECTION')}
          >
            <CollectionsIcon size={18} />
            <span>Kolekcja</span>
            {(summary.totalCopies + summary.sealedCopies) > 0 && (
              <span className="pvd-nav-count tnum">{summary.totalCopies + summary.sealedCopies}</span>
            )}
          </button>

          <button
            type="button"
            className={`pvd-nav-item ${route === 'SETS' ? 'active' : ''}`}
            onClick={() => {
              setRoute('SETS');
              setActiveSet(null);
            }}
          >
            <GridViewIcon size={18} />
            <span>Sety</span>
            {vault.sets.length > 0 && <span className="pvd-nav-count tnum">{vault.sets.length}</span>}
          </button>

          <button
            type="button"
            className={`pvd-nav-item ${route === 'CHART' ? 'active' : ''}`}
            onClick={() => setRoute('CHART')}
          >
            <ShowChartIcon size={18} />
            <span>Wykres</span>
          </button>
        </nav>

        <div className="pvd-sidebar-divider" />
        <div className="pvd-nav-label">Narzędzia</div>
        <nav className="pvd-nav-group" aria-label="Narzędzia">
          <button
            type="button"
            className={`pvd-nav-item ${route === 'ERAS' ? 'active' : ''}`}
            onClick={() => setRoute('ERAS')}
          >
            <DownloadIcon size={18} />
            <span>Katalogi kart</span>
          </button>
          <button
            type="button"
            className={`pvd-nav-item ${route === 'SCANNER' ? 'active' : ''}`}
            onClick={() => setRoute('SCANNER')}
          >
            <ScannerIcon size={18} />
            <span>Skaner kart</span>
          </button>
          <button
            type="button"
            className={`pvd-nav-item ${route === 'SETTINGS' ? 'active' : ''}`}
            onClick={() => setRoute('SETTINGS')}
          >
            <SettingsIcon size={18} />
            <span>Ustawienia</span>
          </button>
        </nav>

        <button type="button" className="pvd-sidebar-summary" onClick={() => setRoute('CHART')}>
          <span style={{ fontSize: 11, fontWeight: 500, color: 'var(--text-muted)' }}>Wartość portfela</span>
          <span className="tnum" style={{ fontSize: 19, fontWeight: 700, color: 'var(--text-primary)' }}>
            {formatPln(summary.totalValuePln)}
          </span>
          <span className="tnum" style={{ fontSize: 11.5, color: 'var(--text-secondary)' }}>
            {summary.totalCopies} kart · {summary.sealedCopies} sealed
          </span>
        </button>
      </aside>

      {/* Main Content + Optional Right Inspector */}
      <div className="pvd-main">
        <header className="pvd-topbar">
          <div className="pvd-topbar-title-group">
            {route === 'SETS' && activeSet && (
              <>
                <button
                  type="button"
                  style={{ fontSize: 13.5, color: 'var(--text-muted)', fontWeight: 500 }}
                  onClick={() => setActiveSet(null)}
                >
                  Sety
                </button>
                <span style={{ color: 'var(--text-muted)' }}>/</span>
              </>
            )}
            <h1 className="pvd-topbar-title">{titleLabel}</h1>
          </div>

          <div className="pvd-search-wrap">
            <SearchIcon size={16} style={{ color: 'var(--text-muted)' }} />
            <input
              ref={searchInputRef}
              type="search"
              className="pvd-search-input"
              placeholder={
                route === 'COLLECTION'
                  ? 'Szukaj w kolekcji…'
                  : route === 'SETS' && activeSet
                  ? `Szukaj w ${activeSet.name}…`
                  : 'Szukaj setu, karty lub produktu…'
              }
              value={searchValue}
              onChange={(e) => setSearchValue(e.target.value)}
            />
            {searchValue ? (
              <button
                type="button"
                aria-label="Wyczyść wyszukiwanie"
                style={{ color: 'var(--text-muted)', display: 'flex' }}
                onClick={() => setSearchValue('')}
              >
                <ClearIcon size={15} />
              </button>
            ) : (
              <span className="pvd-search-kbd">Ctrl K</span>
            )}
          </div>

          <button
            type="button"
            className="pvd-top-btn pvd-top-btn-ghost pvd-top-btn-icon"
            title="Synchronizuj ceny"
            aria-label="Synchronizuj ceny"
            disabled={syncingPrices}
            onClick={() => void handleQuickSyncPrices()}
          >
            {syncingPrices ? <span className="vault-spinner" style={{ width: 15, height: 15 }} /> : <RefreshIcon size={17} />}
          </button>

          <button
            type="button"
            className="pvd-top-btn pvd-top-btn-primary"
            onClick={() => {
              setEditingCustomCard(null);
              setEditingCustomSealed(null);
              setShowCustomModal(true);
            }}
          >
            <AddIcon size={16} />
            <span>Dodaj</span>
          </button>
        </header>

        <div className="pvd-content-split">
          <main className="pvd-scroll">
            {route === 'COLLECTION' && (
              <DesktopCollectionView
                vault={vault}
                searchQuery={collectionSearch}
                selectedCardId={inspectedCard?.cardId ?? null}
                selectedSealedId={inspectedSealed?.sealedId ?? null}
                onSelectCard={(c) => openCardInspector(c)}
                onSelectSealed={openSealedInspector}
                onNavigateToEras={() => setRoute('ERAS')}
                onNavigateToSets={() => setRoute('SETS')}
              />
            )}

            {route === 'SETS' && (
              <DesktopSetsView
                vault={vault}
                searchQuery={setsSearch}
                activeSetId={activeSet?.setId ?? null}
                selectedCardId={inspectedCard?.cardId ?? null}
                selectedSealedId={inspectedSealed?.sealedId ?? null}
                onActiveSetChange={(s) => {
                  setActiveSet(s);
                  setSetsSearch('');
                }}
                onSelectCard={openCardInspector}
                onSelectSealed={openSealedInspector}
                onNavigateToEras={() => setRoute('ERAS')}
              />
            )}

            {route === 'CHART' && <DesktopChartView vault={vault} />}
            {route === 'ERAS' && <DesktopRemoteErasView vault={vault} onToast={showToast} />}
            {route === 'SCANNER' && <DesktopScannerView onSelectCard={(c) => openCardInspector(c)} onToast={showToast} />}
            {route === 'SETTINGS' && (
              <DesktopSettingsView
                vault={vault}
                onNavigateToEras={() => setRoute('ERAS')}
                onToast={showToast}
              />
            )}
          </main>

          {hasInspector && inspectedCard && (
            <DesktopCardInspector
              card={inspectedCard}
              variantCards={inspectedVariants}
              ownedGroup={inspectedOwnedGroup}
              eurPlnRate={summary.eurPlnRate}
              priceType={priceType}
              onClose={() => setInspectedCard(null)}
              onConfirmAdd={(c, v, cond, qty, price) => {
                void repository.addCardToCollection({ card: c, variant: v, condition: cond, quantity: qty, purchasePricePln: price });
              }}
              onConfirmEdit={(entryId, v, cond, qty, price) => {
                void repository.updateCollectionEntry({ entryId, variant: v, condition: cond, quantity: qty, purchasePricePln: price });
              }}
              onSetManualPrice={(cardId, p) => {
                void repository.setManualCardPricePln(cardId, p);
              }}
              onEditCustom={
                inspectedCard.cardId.startsWith('custom_')
                  ? () => {
                      setEditingCustomCard(inspectedCard);
                      setShowCustomModal(true);
                    }
                  : undefined
              }
              onDeleteEntry={(entryId) => void repository.deleteCollectionEntry(entryId)}
              onToast={showToast}
            />
          )}

          {hasInspector && inspectedSealed && (
            <DesktopSealedInspector
              sealed={inspectedSealed}
              ownedGroup={inspectedSealedOwned}
              eurPlnRate={summary.eurPlnRate}
              priceType={priceType}
              onClose={() => setInspectedSealed(null)}
              onConfirmAdd={(cond, qty, price) => {
                void repository.addSealedToCollection({ sealed: inspectedSealed, condition: cond, quantity: qty, purchasePricePln: price });
              }}
              onConfirmEdit={(entryId, cond, qty, price) => {
                void repository.updateSealedCollectionEntry({ entryId, condition: cond, quantity: qty, purchasePricePln: price });
              }}
              onSetManualPrice={(sealedId, p) => {
                void repository.setManualSealedPricePln(sealedId, p);
              }}
              onEditCustom={
                inspectedSealed.sealedId.startsWith('custom_sealed_')
                  ? () => {
                      setEditingCustomSealed(inspectedSealed);
                      setShowCustomModal(true);
                    }
                  : undefined
              }
              onDeleteEntry={(entryId) => void repository.deleteSealedCollectionEntry(entryId)}
              onToast={showToast}
            />
          )}
        </div>
      </div>

      {showCustomModal && (
        <DesktopCustomItemModal
          initialMode="CARD"
          editingCard={editingCustomCard}
          editingSealed={editingCustomSealed}
          onDismiss={() => {
            setShowCustomModal(false);
            setEditingCustomCard(null);
            setEditingCustomSealed(null);
          }}
          onConfirmCard={(params) => {
            const edit = editingCustomCard;
            setShowCustomModal(false);
            setEditingCustomCard(null);
            if (edit) {
              void repository
                .updateCustomCard({ existingCard: edit, ...params })
                .then((updated) => {
                  if (inspectedCard?.cardId === edit.cardId) setInspectedCard(updated);
                  showToast('Zapisano zmiany w karcie');
                })
                .catch((e) => showToast(e instanceof Error ? e.message : 'Błąd zapisu karty'));
            } else {
              void repository
                .addCustomCardToCollection(params)
                .then((created) => {
                  showToast('Dodano własną kartę');
                  openCardInspector(created);
                })
                .catch((e) => showToast(e instanceof Error ? e.message : 'Błąd dodawania karty'));
            }
          }}
          onConfirmProduct={(params) => {
            const edit = editingCustomSealed;
            setShowCustomModal(false);
            setEditingCustomSealed(null);
            if (edit) {
              void repository
                .updateCustomProduct({ existingSealed: edit, ...params })
                .then((updated) => {
                  if (inspectedSealed?.sealedId === edit.sealedId) setInspectedSealed(updated);
                  showToast('Zapisano zmiany w produkcie');
                })
                .catch((e) => showToast(e instanceof Error ? e.message : 'Błąd zapisu produktu'));
            } else {
              void repository
                .addCustomProductToCollection(params)
                .then((created) => {
                  showToast('Dodano własny produkt');
                  openSealedInspector(created);
                })
                .catch((e) => showToast(e instanceof Error ? e.message : 'Błąd dodawania produktu'));
            }
          }}
        />
      )}

      <VaultToast message={toastMsg} />
    </div>
  );
};
