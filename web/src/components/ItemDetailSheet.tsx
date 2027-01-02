import React, { useEffect, useMemo, useRef, useState } from 'react';
import { getDb } from '../db/database';
import type {
  CardCatalogEntity,
  CardCondition,
  CardVariant,
  ChartRange,
  CollectionItemEntity,
  ItemPriceSnapshotEntity,
  MarketPriceSource,
  SealedCollectionItemEntity,
  SealedProductEntity,
  VaultPrefs,
} from '../domain/types';
import {
  availableVariants,
  CARD_CONDITIONS,
  CARD_VARIANT_LABELS,
  cardMarketPriceEur,
  cardTcgPriceUsd,
  CHART_RANGES,
  demoItemHistory,
  effectiveCardPricePln,
  effectiveSealedPricePln,
  filterPointsByRange,
  hasManualOverride,
  isHoloVariant,
  languageShortBadge,
  printVariantLabel,
  resolveCardSource,
  resolveSealedSource,
  sealedMarketPriceEur,
  sealedTcgPriceUsd,
  sortedPrintVariants,
} from '../domain/models';
import {
  currencySuffix,
  formatDateKeyNatural,
  formatInt,
  formatPrice,
  formatPriceNumber,
  formatTimestamp,
  formatTrendBadge,
} from '../utils/formatters';
import {
  deleteCustomImageBlob,
  extractGlowColor,
  hasCustomImageBlob,
  resolveImageUrl,
  saveCustomImageBlob,
  suggestColorsFromImage,
} from '../utils/media';
import { MediaImage } from './MediaImage';
import { MonotoneChart } from './MonotoneChart';
import {
  IconBack,
  IconChevronDown,
  IconChevronUp,
  IconEdit,
  IconMinus,
  IconPalette,
  IconPlus,
  IconTrash,
} from './Icons';

interface ItemDetailSheetProps {
  card?: CardCatalogEntity | null;
  variantCards?: CardCatalogEntity[];
  sealed?: SealedProductEntity | null;
  ownedCardEntries?: CollectionItemEntity[];
  ownedSealedEntries?: SealedCollectionItemEntity[];
  prefs: VaultPrefs;
  mediaVersion: number;
  onDismiss: () => void;
  onAddCard: (cardId: string, variant: CardVariant, condition: CardCondition, qty: number, purchasePln: number) => Promise<void>;
  onUpdateCardEntry: (entry: CollectionItemEntity) => Promise<void>;
  onDeleteCardEntry: (id: number) => Promise<void>;
  onAddSealed: (sealedId: string, condition: CardCondition, qty: number, purchasePln: number) => Promise<void>;
  onUpdateSealedEntry: (entry: SealedCollectionItemEntity) => Promise<void>;
  onDeleteSealedEntry: (id: number) => Promise<void>;
  onSetManualPrice: (type: 'card' | 'sealed', id: string, pricePln: number | null) => Promise<void>;
  onSetPreferredSource: (type: 'card' | 'sealed', id: string, source: MarketPriceSource) => Promise<void>;
  onSetWhiteboxColor: (sealedId: string, hex: string | null) => Promise<void>;
  onSetHistorySourcePref: (key: string, src: 'CARDMARKET' | 'MANUAL') => Promise<void>;
  onEditCustom?: () => void;
  onMediaChanged: () => void;
  onToast: (msg: string, isError?: boolean) => void;
}

export const ItemDetailSheet: React.FC<ItemDetailSheetProps> = ({
  card,
  variantCards,
  sealed,
  ownedCardEntries = [],
  ownedSealedEntries = [],
  prefs,
  mediaVersion,
  onDismiss,
  onAddCard,
  onUpdateCardEntry,
  onDeleteCardEntry,
  onAddSealed,
  onUpdateSealedEntry,
  onDeleteSealedEntry,
  onSetManualPrice,
  onSetPreferredSource,
  onSetWhiteboxColor,
  onSetHistorySourcePref,
  onEditCustom,
  onMediaChanged,
  onToast,
}) => {
  const isSealed = !!sealed;
  const orderedPrints = useMemo(() => {
    if (!card) return [];
    const pool = variantCards && variantCards.some((v) => v.cardId === card.cardId)
      ? variantCards
      : [card, ...(variantCards ?? [])];
    const seen = new Set<string>();
    return sortedPrintVariants(pool.filter((v) => (seen.has(v.cardId) ? false : (seen.add(v.cardId), true))));
  }, [card, variantCards]);

  const [activeCardId, setActiveCardId] = useState(card?.cardId ?? '');
  useEffect(() => {
    if (card) setActiveCardId(card.cardId);
  }, [card?.cardId]);

  const activeCard = orderedPrints.find((c) => c.cardId === activeCardId) ?? card ?? null;
  const itemType = isSealed ? 'sealed' : 'card';
  const itemId = isSealed ? sealed!.sealedId : activeCard?.cardId ?? '';
  const itemName = isSealed ? sealed!.name : activeCard?.name ?? '';
  const itemSetName = isSealed ? sealed!.setName : activeCard?.setName ?? '';
  const itemLang = languageShortBadge(isSealed ? sealed!.language : activeCard?.language);
  const rawImgUrl = isSealed ? sealed!.imageUrl : activeCard?.imageUrl;
  const cmId = (isSealed ? sealed!.cardmarketProductId : activeCard?.cardmarketProductId) ?? 0;
  const tcgId = (isSealed ? sealed!.tcgplayerProductId : activeCard?.tcgplayerProductId) ?? 0;

  const variants = activeCard ? availableVariants(activeCard) : ['NORMAL' as CardVariant];
  const [selectedVariant, setSelectedVariant] = useState<CardVariant>(variants[0]);
  const [selectedCondition, setSelectedCondition] = useState<CardCondition>('NM');
  const [qty, setQty] = useState(1);
  const [purchaseInput, setPurchaseInput] = useState('');
  const [editingCardEntry, setEditingCardEntry] = useState<CollectionItemEntity | null>(null);
  const [editingSealedEntry, setEditingSealedEntry] = useState<SealedCollectionItemEntity | null>(null);

  const [pricingExpanded, setPricingExpanded] = useState(false);
  const [historyExpanded, setHistoryExpanded] = useState(false);
  const [historyRange, setHistoryRange] = useState<ChartRange>(prefs.cardTrendRange);
  const [historyScrubIdx, setHistoryScrubIdx] = useState<number | null>(null);
  const [manualDialogOpen, setManualDialogOpen] = useState(false);
  const [manualInput, setManualInput] = useState('');

  const [hasCustomImg, setHasCustomImg] = useState(false);
  const [resolvedPreviewUrl, setResolvedPreviewUrl] = useState<string | null>(null);
  const [glowColor, setGlowColor] = useState('#3a3f4a');
  const [fullscreenOpen, setFullscreenOpen] = useState(false);
  const [colorPickerOpen, setColorPickerOpen] = useState(false);
  const [suggestedColors, setSuggestedColors] = useState<string[]>([]);
  const [hexDraft, setHexDraft] = useState('');
  const fileInputRef = useRef<HTMLInputElement | null>(null);

  // Fullscreen 3D tilt & flip
  const [tilt, setTilt] = useState({ x: 0, y: 0 });
  const [flipDeg, setFlipDeg] = useState(0);
  const [flipping, setFlipping] = useState(false);
  const dragStartRef = useRef<{ x: number; y: number } | null>(null);

  useEffect(() => {
    if (!itemId) return;
    void hasCustomImageBlob(itemType, itemId).then(setHasCustomImg);
    void resolveImageUrl(rawImgUrl, `${itemType}|${itemId}`, tcgId || null, true).then((u) => {
      setResolvedPreviewUrl(u);
      if (u) void extractGlowColor(u).then(setGlowColor);
    });
  }, [itemType, itemId, rawImgUrl, tcgId, mediaVersion]);

  useEffect(() => {
    if (!editingCardEntry && activeCard && !variants.includes(selectedVariant)) {
      setSelectedVariant(variants[0]);
    }
  }, [activeCard?.cardId]);

  const activeSource: MarketPriceSource = isSealed
    ? resolveSealedSource(sealed!, prefs.priceSourceMode)
    : activeCard
      ? resolveCardSource(activeCard, prefs.priceSourceMode)
      : 'CARDMARKET';

  const currentPricePln = isSealed
    ? effectiveSealedPricePln(sealed!, prefs.eurPlnRate, prefs.priceMetricMode, prefs.usdPlnRate, prefs.priceSourceMode)
    : activeCard
      ? effectiveCardPricePln(activeCard, selectedVariant, prefs.eurPlnRate, prefs.priceMetricMode, prefs.usdPlnRate, prefs.priceSourceMode)
      : null;

  const isManual = isSealed ? hasManualOverride(sealed!) : activeCard ? hasManualOverride(activeCard) : false;
  const manualPln = isSealed ? sealed!.manualPricePln ?? null : activeCard?.manualPricePln ?? null;
  const liveNormalPln = isSealed
    ? (activeSource === 'TCGPLAYER'
        ? (sealedTcgPriceUsd(sealed!, prefs.priceMetricMode) ?? 0) * prefs.usdPlnRate
        : (sealedMarketPriceEur(sealed!, prefs.priceMetricMode) ?? 0) * prefs.eurPlnRate) || null
    : activeCard
      ? (activeSource === 'TCGPLAYER'
          ? (cardTcgPriceUsd(activeCard, 'NORMAL', prefs.priceMetricMode) ?? 0) * prefs.usdPlnRate
          : (cardMarketPriceEur(activeCard, 'NORMAL', prefs.priceMetricMode) ?? 0) * prefs.eurPlnRate) || null
      : null;

  // History snapshots from IndexedDB
  const [rawHistory, setRawHistory] = useState<ItemPriceSnapshotEntity[]>([]);
  useEffect(() => {
    if (!itemId) return;
    let active = true;
    void (async () => {
      const db = await getDb();
      const rows = await db.getAllFromIndex('itemPriceSnapshots', 'by_item', [itemType, itemId]);
      if (!active) return;
      const filtered = rows
        .filter((r) => r.priceSource.toUpperCase() === activeSource)
        .sort((a, b) => a.dateKey.localeCompare(b.dateKey));
      setRawHistory(filtered);
    })();
    return () => {
      active = false;
    };
  }, [itemType, itemId, activeSource, currentPricePln, prefs.lastPriceSyncAtMillis]);

  const historySourceKey = `${itemType}|${itemId}`;
  const hasMarketHistory = !!(liveNormalPln || rawHistory.some((r) => (r.avgPricePln ?? r.avgHoloPricePln ?? 0) > 0));
  const hasManualHistory = !!(manualPln && manualPln > 0) || rawHistory.some((r) => (r.manualPricePln ?? 0) > 0);
  const showHistorySourceSwitch = hasMarketHistory && hasManualHistory;
  const savedHistSrc = prefs.itemHistorySources[historySourceKey];
  const effectiveHistSrc: 'CARDMARKET' | 'MANUAL' = showHistorySourceSwitch
    ? savedHistSrc ?? 'CARDMARKET'
    : hasMarketHistory
      ? 'CARDMARKET'
      : 'MANUAL';

  const historyPoints = useMemo(() => {
    const baseSnaps = prefs.demoModeEnabled && (currentPricePln ?? 0) > 0
      ? demoItemHistory(itemType, itemId, currentPricePln!, prefs.eurPlnRate)
      : rawHistory;
    const isHolo = !isSealed && isHoloVariant(selectedVariant);
    const hasHoloSeries = isHolo && (activeCard?.avgHoloEur ?? 0) > 0 && baseSnaps.some((s) => (s.avgHoloPricePln ?? 0) > 0);
    const pts = baseSnaps
      .map((s) => {
        if (effectiveHistSrc === 'MANUAL') {
          return s.manualPricePln && s.manualPricePln > 0 ? { dateKey: s.dateKey, value: s.manualPricePln } : null;
        }
        const val = hasHoloSeries
          ? prefs.priceMetricMode === 'LOW'
            ? s.lowHoloPricePln ?? s.avgHoloPricePln ?? s.avgPricePln
            : s.avgHoloPricePln ?? s.lowHoloPricePln ?? s.avgPricePln
          : prefs.priceMetricMode === 'LOW'
            ? s.lowPricePln ?? s.avgPricePln ?? s.avgHoloPricePln
            : s.avgPricePln ?? s.lowPricePln ?? s.avgHoloPricePln;
        return val && val > 0 ? { dateKey: s.dateKey, value: val } : null;
      })
      .filter((x): x is { dateKey: string; value: number } => x !== null);
    return filterPointsByRange(pts, historyRange);
  }, [rawHistory, prefs.demoModeEnabled, prefs.eurPlnRate, prefs.priceMetricMode, effectiveHistSrc, historyRange, currentPricePln, isSealed, selectedVariant, activeCard]);

  const activeHistPoint =
    historyScrubIdx != null && historyPoints[historyScrubIdx]
      ? historyPoints[historyScrubIdx]
      : historyPoints[historyPoints.length - 1];
  const histHasMulti = historyPoints.length >= 2;
  const histRawDelta = histHasMulti && activeHistPoint ? activeHistPoint.value - historyPoints[0].value : 0;
  const histUnchanged =
    !histHasMulti ||
    !activeHistPoint ||
    formatPrice(activeHistPoint.value) === formatPrice(historyPoints[0].value) ||
    Math.abs(histRawDelta) < 0.005;
  const histDelta = histUnchanged ? 0 : histRawDelta;
  const histPct = !histUnchanged && historyPoints[0]?.value > 0.001 ? (histDelta / historyPoints[0].value) * 100 : null;
  const histColor = !histHasMulti ? '#fafafa' : histDelta > 0.005 ? '#34d399' : histDelta < -0.005 ? '#f87171' : '#fafafa';
  const collapsedTrendBadge = histHasMulti && histPct != null
    ? formatTrendBadge({ deltaPln: histDelta, deltaPercent: histPct })
    : null;

  const isJapanese = itemLang === 'JP';
  const showHoloSheen =
    !isSealed &&
    !['common', 'c', 'uncommon', 'u'].includes((activeCard?.rarity ?? '').trim().toLowerCase());
  const whiteboxPlate = isSealed ? prefs.whiteboxColors[itemId] || '#ffffff' : undefined;

  const handleUploadPhoto = async (e: React.ChangeEvent<HTMLInputElement>) => {
    const file = e.target.files?.[0];
    e.target.value = '';
    if (!file) return;
    try {
      const url = await saveCustomImageBlob(itemType, itemId, file);
      setHasCustomImg(true);
      setResolvedPreviewUrl(url);
      onMediaChanged();
      onToast('Zapisano własne zdjęcie.');
    } catch {
      onToast('Nie udało się zapisać zdjęcia.', true);
    }
  };

  const handleDeleteCustomPhoto = async () => {
    await deleteCustomImageBlob(itemType, itemId);
    setHasCustomImg(false);
    onMediaChanged();
    const u = await resolveImageUrl(rawImgUrl, null, tcgId || null, true);
    setResolvedPreviewUrl(u);
    onToast('Usunięto własne zdjęcie.');
  };

  const openColorPicker = async () => {
    const current = prefs.whiteboxColors[itemId] ?? '';
    setHexDraft(current);
    setColorPickerOpen(true);
    if (resolvedPreviewUrl) {
      const cols = await suggestColorsFromImage(resolvedPreviewUrl, 3);
      setSuggestedColors(cols.slice(0, 3));
    } else {
      setSuggestedColors(['#FFFFFF', '#E8E8ED', '#1C1C1E']);
    }
  };

  const parsedHexValid = /^#[0-9A-F]{6}$/i.test(hexDraft.trim());
  const totalOwnedQty = isSealed
    ? ownedSealedEntries.reduce((a, e) => a + e.quantity, 0)
    : ownedCardEntries.reduce((a, e) => a + e.quantity, 0);

  return (
    <div
      className="sheet-overlay"
      onClick={(e) => {
        if (e.target === e.currentTarget) onDismiss();
      }}
    >
      <div className="sheet-panel detail-sheet-panel">
        <input ref={fileInputRef} type="file" accept="image/*" hidden onChange={handleUploadPhoto} />

        {/* Top back bar */}
        <div style={{ display: 'flex', alignItems: 'center', justifyContent: 'space-between', marginBottom: 12 }}>
          <button className="icon-circle-btn sm" onClick={onDismiss} aria-label="Zamknij">
            <IconBack size={18} />
          </button>
          <span style={{ fontSize: 12, fontWeight: 600, color: 'var(--text-muted)' }}>
            {isSealed ? 'Produkt' : 'Karta'} · {itemLang}
          </span>
          <div style={{ width: 34 }} />
        </div>

        <div className="detail-split-layout">
          <div className="detail-left-col">
            {/* Hero artwork with ambient glow (ALWAYS clickable!) */}
            <div
              style={{
                display: 'flex',
                justifyContent: 'center',
                padding: '10px 0 12px',
                position: 'relative',
                width: '100%',
              }}
            >
              <div
                style={{
                  position: 'absolute',
                  width: 240,
                  height: 240,
                  borderRadius: '50%',
                  background: glowColor,
                  filter: 'blur(72px)',
                  opacity: 0.28,
                  top: '50%',
                  left: '50%',
                  transform: 'translate(-50%, -50%)',
                  pointerEvents: 'none',
                }}
              />
              <button
                onClick={() => {
                  setFlipDeg(0);
                  setTilt({ x: 0, y: 0 });
                  setFullscreenOpen(true);
                }}
                style={{
                  position: 'relative',
                  width: isSealed ? 240 : 230,
                  maxWidth: '100%',
                  borderRadius: 14,
                  overflow: 'hidden',
                  background: isSealed ? whiteboxPlate : 'transparent',
                  padding: isSealed ? 10 : 0,
                  cursor: 'pointer',
                  boxShadow: '0 16px 40px rgba(0,0,0,0.6)',
                }}
                title="Dotknij, aby powiększyć lub zmienić zdjęcie"
              >
                <div style={{ aspectRatio: isSealed ? '1 / 1' : '2.5 / 3.5', display: 'flex', alignItems: 'center', justifyContent: 'center' }}>
                  <MediaImage
                    rawUrl={rawImgUrl}
                    customKey={`${itemType}|${itemId}`}
                    tcgplayerId={tcgId || null}
                    preferHiRes
                    alt={itemName}
                    mediaVersion={mediaVersion}
                    style={{ width: '100%', height: '100%', objectFit: isSealed ? 'contain' : 'cover', borderRadius: 10 }}
                  />
                </div>
              </button>
            </div>
            <div className="detail-desktop-hint">
              Kliknij grafikę, aby otworzyć podgląd 3D{isSealed ? ', zmienić tło' : ''} lub wgrać własne zdjęcie.
            </div>
          </div>

          <div className="detail-right-col">

        {/* Title & Metadata */}
        <div style={{ marginBottom: 14 }}>
          <h2 style={{ margin: '0 0 4px', fontSize: 22, fontWeight: 700, lineHeight: 1.2 }}>{itemName}</h2>
          <div style={{ fontSize: 13.5, color: 'var(--text-secondary)', fontWeight: 500 }}>
            {itemSetName && itemSetName.toLowerCase() !== 'custom' ? `${itemSetName} · ` : ''}
            {itemLang}
          </div>
          {!isSealed && activeCard && (
            <div className="tnum" style={{ fontSize: 12, color: 'var(--text-muted)', marginTop: 2 }}>
              {[activeCard.rarity, activeCard.displayNumber !== '—' ? activeCard.displayNumber : ''].filter(Boolean).join(' · ')}
            </div>
          )}
        </div>

        {/* Print Variant Selector */}
        {!isSealed && orderedPrints.length > 1 && !editingCardEntry && (
          <div style={{ marginBottom: 12 }}>
            <div style={{ fontSize: 12, color: 'var(--text-secondary)', marginBottom: 6 }}>
              Rodzaj karty ({orderedPrints.length})
            </div>
            <div style={{ display: 'flex', flexWrap: 'wrap', gap: 6 }}>
              {orderedPrints.map((p) => (
                <button
                  key={p.cardId}
                  className={`chip ${p.cardId === activeCard?.cardId ? 'active' : ''}`}
                  onClick={() => setActiveCardId(p.cardId)}
                >
                  {printVariantLabel(p, orderedPrints[0].name)}
                </button>
              ))}
            </div>
          </div>
        )}

        <div style={{ display: 'flex', flexDirection: 'column', gap: 12 }}>
          {/* Pricing Dropdown */}
          <div className="surface-card">
            <button
              className="settings-row"
              onClick={() => setPricingExpanded((v) => !v)}
              style={{ justifyContent: 'space-between' }}
            >
              <span style={{ fontSize: 13.5, fontWeight: 600, color: isManual ? 'var(--amber)' : 'var(--text-secondary)' }}>
                {isManual ? 'Wycena (ręczna)' : 'Wycena'}
              </span>
              <span style={{ display: 'flex', alignItems: 'center', gap: 8 }}>
                {!pricingExpanded && !isManual && currentPricePln != null && (
                  <span style={{ fontSize: 10.5, fontWeight: 700, padding: '2px 6px', borderRadius: 6, background: 'var(--surface-highest)', color: 'var(--text-secondary)' }}>
                    {activeSource === 'TCGPLAYER' ? 'TCG' : 'CM'}
                  </span>
                )}
                <span className="tnum" style={{ fontSize: 16, fontWeight: 700, color: currentPricePln != null ? 'var(--profit)' : 'var(--text-muted)' }}>
                  {currentPricePln != null ? formatPrice(currentPricePln) : 'Brak ceny'}
                </span>
                {pricingExpanded ? <IconChevronUp size={18} /> : <IconChevronDown size={18} />}
              </span>
            </button>

            {pricingExpanded && (
              <div style={{ padding: '0 14px 14px', display: 'flex', flexDirection: 'column', gap: 10 }}>
                {cmId > 0 && tcgId > 0 && (
                  <div className="segmented">
                    <button
                      className={`segmented-btn ${activeSource === 'CARDMARKET' ? 'active' : ''}`}
                      onClick={() => onSetPreferredSource(itemType, itemId, 'CARDMARKET')}
                    >
                      Cardmarket
                    </button>
                    <button
                      className={`segmented-btn ${activeSource === 'TCGPLAYER' ? 'active' : ''}`}
                      onClick={() => onSetPreferredSource(itemType, itemId, 'TCGPLAYER')}
                    >
                      TCGplayer
                    </button>
                  </div>
                )}

                {isManual && liveNormalPln != null && liveNormalPln > 0 && (
                  <div style={{ fontSize: 12, color: 'var(--text-muted)' }}>
                    Rynkowa {activeSource === 'TCGPLAYER' ? 'TCGplayer' : 'Cardmarket'}: {formatPrice(liveNormalPln)}
                  </div>
                )}

                {(cmId > 0 || tcgId > 0) && (
                  <div className="mono" style={{ fontSize: 11.5, color: 'var(--text-muted)', display: 'flex', gap: 12, flexWrap: 'wrap' }}>
                    {cmId > 0 && <span>CM ID: {cmId}</span>}
                    {tcgId > 0 && <span>TCG ID: {tcgId}</span>}
                  </div>
                )}

                <div style={{ display: 'flex', gap: 8, flexWrap: 'wrap' }}>
                  {cmId > 0 && activeSource === 'CARDMARKET' && (
                    <a
                      href={`https://www.cardmarket.com/en/Pokemon/Products?idProduct=${cmId}`}
                      target="_blank"
                      rel="noreferrer"
                      className="btn-secondary"
                      style={{ flex: 1, textDecoration: 'none', height: 38 }}
                    >
                      Cardmarket
                    </a>
                  )}
                  {tcgId > 0 && (activeSource === 'TCGPLAYER' || cmId === 0) && (
                    <a
                      href={`https://www.tcgplayer.com/product/${tcgId}`}
                      target="_blank"
                      rel="noreferrer"
                      className="btn-secondary"
                      style={{ flex: 1, textDecoration: 'none', height: 38 }}
                    >
                      TCGplayer
                    </a>
                  )}
                  <button
                    className="btn-secondary"
                    style={{ flex: 1, height: 38 }}
                    onClick={() => {
                      setManualInput(manualPln && manualPln > 0 ? String(manualPln) : '');
                      setManualDialogOpen(true);
                    }}
                  >
                    {isManual ? 'Zmień cenę' : 'Nadpisz cenę'}
                  </button>
                  {onEditCustom && (
                    <button className="btn-secondary" style={{ flex: 1, height: 38 }} onClick={onEditCustom}>
                      <IconEdit size={15} />
                      <span>Edytuj</span>
                    </button>
                  )}
                </div>
              </div>
            )}
          </div>

          {/* Price History Dropdown */}
          {(hasMarketHistory || hasManualHistory) && (
            <div className="surface-card">
              <button
                className="settings-row"
                onClick={() => setHistoryExpanded((v) => !v)}
                style={{ justifyContent: 'space-between' }}
              >
                <span style={{ fontSize: 13.5, fontWeight: 600, color: 'var(--text-secondary)' }}>Historia ceny</span>
                <span style={{ display: 'flex', alignItems: 'center', gap: 8 }}>
                  {!historyExpanded && collapsedTrendBadge && (
                    <span className={`tnum ${collapsedTrendBadge.colorClass}`} style={{ fontSize: 12.5, fontWeight: 600 }}>
                      {collapsedTrendBadge.text}
                    </span>
                  )}
                  {historyExpanded ? <IconChevronUp size={18} /> : <IconChevronDown size={18} />}
                </span>
              </button>

              {historyExpanded && (
                <div style={{ padding: '0 14px 14px', display: 'flex', flexDirection: 'column', gap: 12 }}>
                  {showHistorySourceSwitch && (
                    <div className="segmented">
                      <button
                        className={`segmented-btn ${effectiveHistSrc === 'CARDMARKET' ? 'active' : ''}`}
                        onClick={() => onSetHistorySourcePref(historySourceKey, 'CARDMARKET')}
                      >
                        {activeSource === 'TCGPLAYER' ? 'TCGplayer' : 'Cardmarket'}
                      </button>
                      <button
                        className={`segmented-btn ${effectiveHistSrc === 'MANUAL' ? 'active' : ''}`}
                        onClick={() => onSetHistorySourcePref(historySourceKey, 'MANUAL')}
                      >
                        Własna
                      </button>
                    </div>
                  )}

                  {historyPoints.length === 0 ? (
                    <div style={{ textAlign: 'center', padding: '18px 8px', fontSize: 12.5, color: 'var(--text-muted)' }}>
                      Brak zapisanej historii ceny. Pojawi się automatycznie po synchronizacji cen.
                    </div>
                  ) : (
                    <>
                      <div>
                        <div className="tnum" style={{ fontSize: 11.5, color: '#8e8e93' }}>
                          {activeHistPoint ? formatDateKeyNatural(activeHistPoint.dateKey) : ''}
                        </div>
                        <div className="tnum" style={{ display: 'flex', alignItems: 'baseline', gap: 4 }}>
                          <span style={{ fontSize: 26, fontWeight: 700, letterSpacing: '-0.02em' }}>
                            {formatPriceNumber(activeHistPoint?.value ?? 0)}
                          </span>
                          <span style={{ fontSize: 15, color: '#8e8e93' }}>{currencySuffix().trim()}</span>
                        </div>
                        {histHasMulti && (
                          <div className="tnum" style={{ fontSize: 12.5, fontWeight: 600, color: histColor, marginTop: 2 }}>
                            {histDelta > 0.005 ? '+' : ''}{formatPrice(histDelta)}
                            {histPct != null ? ` (${histPct > 0.005 ? '+' : ''}${histPct.toFixed(1).replace('.', ',')}%)` : ''}{' '}
                            <span style={{ color: '#8e8e93', fontWeight: 500 }}>
                              {CHART_RANGES.find((r) => r.value === historyRange)?.label}
                            </span>
                          </div>
                        )}
                      </div>

                      <MonotoneChart
                        points={historyPoints}
                        trendColor={histColor}
                        height={165}
                        selectedIndex={historyScrubIdx}
                        onSelectIndex={setHistoryScrubIdx}
                      />

                      <div className="segmented">
                        {CHART_RANGES.map((r) => (
                          <button
                            key={r.value}
                            className={`segmented-btn ${historyRange === r.value ? 'active' : ''}`}
                            onClick={() => {
                              setHistoryRange(r.value);
                              setHistoryScrubIdx(null);
                            }}
                          >
                            {r.label}
                          </button>
                        ))}
                      </div>
                    </>
                  )}
                </div>
              )}
            </div>
          )}

          {/* Add / Edit Entry Form */}
          <div className="surface-card" style={{ padding: 14, display: 'flex', flexDirection: 'column', gap: 10 }}>
            <div style={{ display: 'flex', justifyContent: 'space-between', alignItems: 'center' }}>
              <span style={{ fontSize: 13.5, fontWeight: 600 }}>
                {editingCardEntry || editingSealedEntry ? 'Edytuj egzemplarz' : 'Dodaj do kolekcji'}
              </span>
              {(editingCardEntry || editingSealedEntry) && (
                <button
                  style={{ fontSize: 12, color: 'var(--text-muted)' }}
                  onClick={() => {
                    setEditingCardEntry(null);
                    setEditingSealedEntry(null);
                    setQty(1);
                    setPurchaseInput('');
                  }}
                >
                  Anuluj
                </button>
              )}
            </div>

            {!isSealed && (
              <div style={{ display: 'grid', gridTemplateColumns: '1fr 1fr', gap: 8 }}>
                <select
                  className="field-select"
                  value={selectedVariant}
                  disabled={variants.length <= 1}
                  onChange={(e) => setSelectedVariant(e.target.value as CardVariant)}
                >
                  {variants.map((v) => (
                    <option key={v} value={v}>{CARD_VARIANT_LABELS[v]}</option>
                  ))}
                </select>
                <select
                  className="field-select"
                  value={selectedCondition}
                  onChange={(e) => setSelectedCondition(e.target.value as CardCondition)}
                >
                  {CARD_CONDITIONS.map((c) => (
                    <option key={c.code} value={c.code}>{c.label}</option>
                  ))}
                </select>
              </div>
            )}

            <div style={{ display: 'flex', gap: 8, alignItems: 'center' }}>
              <div
                style={{
                  display: 'flex',
                  alignItems: 'center',
                  background: 'var(--surface-highest)',
                  borderRadius: 12,
                  height: 44,
                  padding: '0 4px',
                }}
              >
                <button
                  className="icon-circle-btn sm"
                  style={{ background: 'transparent', border: 'none' }}
                  onClick={() => setQty((q) => Math.max(1, q - 1))}
                >
                  <IconMinus size={16} />
                </button>
                <span className="tnum" style={{ minWidth: 28, textAlign: 'center', fontWeight: 700, fontSize: 15 }}>
                  {qty}
                </span>
                <button
                  className="icon-circle-btn sm"
                  style={{ background: 'transparent', border: 'none' }}
                  onClick={() => setQty((q) => Math.min(99, q + 1))}
                >
                  <IconPlus size={16} />
                </button>
              </div>

              <input
                className="field-input tnum"
                type="number"
                step="0.01"
                min="0"
                placeholder="Zakup (zł)"
                value={purchaseInput}
                onChange={(e) => setPurchaseInput(e.target.value)}
                style={{ flex: 1 }}
              />
            </div>

            <button
              className="btn-primary"
              style={{ width: '100%' }}
              onClick={async () => {
                const parsedPurchase = Math.max(0, Number(purchaseInput.replace(',', '.')) || 0);
                if (isSealed) {
                  if (editingSealedEntry) {
                    await onUpdateSealedEntry({
                      ...editingSealedEntry,
                      condition: selectedCondition,
                      quantity: qty,
                      purchasePricePln: parsedPurchase,
                    });
                    setEditingSealedEntry(null);
                    onToast('Zapisano zmiany.');
                  } else {
                    await onAddSealed(itemId, selectedCondition, qty, parsedPurchase);
                    onToast(`Dodano do kolekcji (×${qty})`);
                  }
                } else {
                  if (editingCardEntry) {
                    await onUpdateCardEntry({
                      ...editingCardEntry,
                      variant: selectedVariant,
                      condition: selectedCondition,
                      quantity: qty,
                      purchasePricePln: parsedPurchase,
                    });
                    setEditingCardEntry(null);
                    onToast('Zapisano zmiany.');
                  } else {
                    await onAddCard(itemId, selectedVariant, selectedCondition, qty, parsedPurchase);
                    onToast(`Dodano do kolekcji (×${qty})`);
                  }
                }
                setQty(1);
                setPurchaseInput('');
              }}
            >
              {editingCardEntry || editingSealedEntry ? <IconEdit size={16} /> : <IconPlus size={16} />}
              <span>{editingCardEntry || editingSealedEntry ? 'Zapisz zmiany' : 'Dodaj do kolekcji'}</span>
            </button>
          </div>

          {/* Owned Entries List */}
          {totalOwnedQty > 0 && (
            <div style={{ display: 'flex', flexDirection: 'column', gap: 8, marginTop: 6 }}>
              <div style={{ fontSize: 13.5, fontWeight: 600 }}>
                {isSealed ? 'Twoje pozycje' : 'Twoje egzemplarze'} ({formatInt(totalOwnedQty)})
              </div>

              {!isSealed && ownedCardEntries.map((entry) => (
                <div
                  key={entry.id}
                  className="surface-card"
                  style={{
                    display: 'flex',
                    alignItems: 'center',
                    justifyContent: 'space-between',
                    padding: '12px 14px',
                    gap: 10,
                    background: editingCardEntry?.id === entry.id ? 'var(--surface-highest)' : 'var(--surface)',
                  }}
                >
                  <button
                    style={{ flex: 1, textAlign: 'left' }}
                    onClick={() => {
                      setEditingCardEntry(entry);
                      setActiveCardId(entry.cardId);
                      setSelectedVariant(entry.variant);
                      setSelectedCondition(entry.condition);
                      setQty(entry.quantity);
                      setPurchaseInput(entry.purchasePricePln > 0 ? String(entry.purchasePricePln) : '');
                    }}
                  >
                    <div className="tnum" style={{ fontSize: 13, fontWeight: 600 }}>
                      {CARD_VARIANT_LABELS[entry.variant]} · {entry.condition} · ×{entry.quantity}
                    </div>
                    <div className="tnum" style={{ fontSize: 11.5, color: 'var(--text-secondary)', marginTop: 2 }}>
                      {entry.purchasePricePln > 0 ? `Zakup: ${formatPrice(entry.purchasePricePln)} · ` : ''}
                      Dodano: {formatTimestamp(entry.addedAt)}
                    </div>
                  </button>
                  <button
                    className="icon-circle-btn sm"
                    style={{ color: 'var(--loss)', borderColor: 'rgba(248,113,113,0.22)' }}
                    onClick={() => entry.id != null && onDeleteCardEntry(entry.id)}
                    aria-label="Usuń"
                  >
                    <IconTrash size={15} />
                  </button>
                </div>
              ))}

              {isSealed && ownedSealedEntries.map((entry) => (
                <div
                  key={entry.id}
                  className="surface-card"
                  style={{
                    display: 'flex',
                    alignItems: 'center',
                    justifyContent: 'space-between',
                    padding: '12px 14px',
                    gap: 10,
                    background: editingSealedEntry?.id === entry.id ? 'var(--surface-highest)' : 'var(--surface)',
                  }}
                >
                  <button
                    style={{ flex: 1, textAlign: 'left' }}
                    onClick={() => {
                      setEditingSealedEntry(entry);
                      setSelectedCondition(entry.condition);
                      setQty(entry.quantity);
                      setPurchaseInput(entry.purchasePricePln > 0 ? String(entry.purchasePricePln) : '');
                    }}
                  >
                    <div className="tnum" style={{ fontSize: 13, fontWeight: 600 }}>
                      {entry.condition} · ×{entry.quantity}
                    </div>
                    <div className="tnum" style={{ fontSize: 11.5, color: 'var(--text-secondary)', marginTop: 2 }}>
                      {entry.purchasePricePln > 0 ? `Zakup: ${formatPrice(entry.purchasePricePln)} · ` : ''}
                      Dodano: {formatTimestamp(entry.addedAt)}
                    </div>
                  </button>
                  <button
                    className="icon-circle-btn sm"
                    style={{ color: 'var(--loss)', borderColor: 'rgba(248,113,113,0.22)' }}
                    onClick={() => entry.id != null && onDeleteSealedEntry(entry.id)}
                    aria-label="Usuń"
                  >
                    <IconTrash size={15} />
                  </button>
                </div>
              ))}
            </div>
          )}
        </div>
        </div>
        </div>
      </div>

      {/* Manual Price Override Modal */}
      {manualDialogOpen && (
        <div className="modal-backdrop" onClick={() => setManualDialogOpen(false)}>
          <div className="dialog-card" onClick={(e) => e.stopPropagation()}>
            <h3 style={{ margin: 0, fontSize: 18 }}>Nadpisz cenę</h3>
            <div style={{ fontSize: 13, color: 'var(--text-secondary)' }}>{itemName}</div>
            <input
              className="field-input tnum"
              type="number"
              step="0.01"
              min="0"
              placeholder="Cena za 1 szt. (zł)"
              value={manualInput}
              onChange={(e) => setManualInput(e.target.value)}
              autoFocus
            />
            <div style={{ display: 'flex', justifyContent: 'flex-end', gap: 8 }}>
              <button className="btn-secondary" onClick={() => setManualDialogOpen(false)}>Anuluj</button>
              {isManual && (
                <button
                  className="btn-danger"
                  onClick={async () => {
                    await onSetManualPrice(itemType, itemId, null);
                    setManualDialogOpen(false);
                  }}
                >
                  Usuń
                </button>
              )}
              <button
                className="btn-primary"
                style={{ height: 42 }}
                onClick={async () => {
                  const val = Number(manualInput.replace(',', '.'));
                  await onSetManualPrice(itemType, itemId, val > 0 ? val : null);
                  setManualDialogOpen(false);
                }}
              >
                Zapisz
              </button>
            </div>
          </div>
        </div>
      )}

      {/* Fullscreen 3D Preview Overlay (clean CSS blur, NO Liquid Glass border!) */}
      {fullscreenOpen && (
        <div
          className="fullscreen-preview"
          onClick={() => {
            if (!colorPickerOpen) setFullscreenOpen(false);
          }}
        >
          <div
            className="preview-3d-stage"
            onClick={(e) => e.stopPropagation()}
            onPointerDown={(e) => {
              if (!prefs.gyroCardTiltEnabled || isSealed) return;
              dragStartRef.current = { x: e.clientX, y: e.clientY };
            }}
            onPointerMove={(e) => {
              if (!prefs.gyroCardTiltEnabled || isSealed) return;
              const rect = e.currentTarget.getBoundingClientRect();
              const nx = ((e.clientX - (rect.left + rect.width / 2)) / (rect.width / 2 || 1));
              const ny = ((e.clientY - (rect.top + rect.height / 2)) / (rect.height / 2 || 1));
              setTilt({
                x: Math.max(-1, Math.min(1, ny)),
                y: Math.max(-1, Math.min(1, nx)),
              });
            }}
            onPointerUp={(e) => {
              if (!isSealed && dragStartRef.current) {
                const dx = e.clientX - dragStartRef.current.x;
                if (Math.abs(dx) >= 48) {
                  setFlipping(true);
                  setFlipDeg((prev) => prev + (dx > 0 ? 180 : -180));
                  window.setTimeout(() => setFlipping(false), 540);
                }
              }
              dragStartRef.current = null;
              setTilt({ x: 0, y: 0 });
            }}
            onPointerLeave={() => setTilt({ x: 0, y: 0 })}
          >
            {(() => {
              const norm = ((flipDeg % 360) + 360) % 360;
              const showingBack = !isSealed && norm >= 90 && norm <= 270;
              const rotX = isSealed ? 0 : -tilt.x * 15;
              const rotY = isSealed ? 0 : flipDeg + tilt.y * 17;
              const sheenPos = 50 + (tilt.y * 28 - tilt.x * 14);
              return (
                <div
                  className={`preview-3d-card ${flipping ? 'flipping' : ''}`}
                  style={{
                    transform: `rotateX(${rotX}deg) rotateY(${rotY}deg)`,
                    background: isSealed ? whiteboxPlate : 'transparent',
                    padding: isSealed ? 16 : 0,
                    borderRadius: isSealed ? 22 : 18,
                    cursor: isSealed ? 'default' : 'grab',
                  }}
                  onClick={() => {
                    if (!isSealed) {
                      setFlipping(true);
                      setFlipDeg((d) => d + 180);
                      window.setTimeout(() => setFlipping(false), 540);
                    }
                  }}
                >
                  {showingBack ? (
                    <img
                      src={isJapanese ? './card_back_jp.webp' : './card_back_en.webp'}
                      alt="Tył karty"
                      style={{ maxHeight: '76dvh', maxWidth: 'min(84vw, 420px)', display: 'block', transform: 'scaleX(-1)' }}
                    />
                  ) : resolvedPreviewUrl ? (
                    <img
                      src={resolvedPreviewUrl}
                      alt={itemName}
                      draggable={false}
                      style={{
                        maxHeight: '74dvh',
                        maxWidth: 'min(82vw, 420px)',
                        display: 'block',
                        objectFit: isSealed ? 'contain' : 'cover',
                        borderRadius: isSealed ? 10 : 18,
                      }}
                    />
                  ) : (
                    <div
                      style={{
                        width: 260,
                        height: 260,
                        display: 'flex',
                        alignItems: 'center',
                        justifyContent: 'center',
                        textAlign: 'center',
                        color: 'var(--text-secondary)',
                        padding: 20,
                      }}
                    >
                      Brak zdjęcia. Dotknij +, aby dodać własne.
                    </div>
                  )}

                  {showHoloSheen && !showingBack && (
                    <div
                      className="preview-holo-sheen"
                      style={{
                        background: `linear-gradient(125deg, transparent ${sheenPos - 26}%, rgba(47,230,255,0.28) ${sheenPos - 14}%, rgba(255,255,255,0.34) ${sheenPos}%, rgba(255,228,107,0.28) ${sheenPos + 12}%, rgba(255,126,209,0.22) ${sheenPos + 20}%, transparent ${sheenPos + 30}%)`,
                      }}
                    />
                  )}
                </div>
              );
            })()}
          </div>

          {/* Bottom-left Preview Action Buttons */}
          <div className="preview-actions" onClick={(e) => e.stopPropagation()}>
            {hasCustomImg && (
              <button className="preview-action-btn" onClick={handleDeleteCustomPhoto} title="Usuń własne zdjęcie">
                <IconTrash size={18} />
              </button>
            )}
            <button
              className="preview-action-btn"
              onClick={() => fileInputRef.current?.click()}
              title="Dodaj własne zdjęcie"
            >
              <IconPlus size={20} />
            </button>
            {isSealed && (
              <button className="preview-action-btn" onClick={openColorPicker} title="Kolor tła produktu">
                <IconPalette size={18} />
              </button>
            )}
          </div>

          {/* Whitebox Color Picker Overlay (inside same blur container!) */}
          {colorPickerOpen && isSealed && (
            <div
              className="modal-backdrop"
              style={{ zIndex: 130, background: 'rgba(0,0,0,0.42)', backdropFilter: 'none' }}
              onClick={(e) => {
                e.stopPropagation();
                setColorPickerOpen(false);
              }}
            >
              <div className="dialog-card" onClick={(e) => e.stopPropagation()}>
                <h3 style={{ margin: 0, fontSize: 18 }}>Kolor tła produktu</h3>
                <div style={{ fontSize: 12.5, color: 'var(--text-secondary)' }}>
                  Wybierz jeden z 3 kolorów ze zdjęcia lub wpisz własny kod HEX.
                </div>

                {suggestedColors.length > 0 && (
                  <div style={{ display: 'flex', justifyContent: 'center', gap: 14, padding: '4px 0' }}>
                    {suggestedColors.slice(0, 3).map((hex) => {
                      const active = hexDraft.toUpperCase() === hex.toUpperCase();
                      return (
                        <button
                          key={hex}
                          onClick={() => setHexDraft(hex)}
                          title={hex}
                          style={{
                            width: 44,
                            height: 44,
                            borderRadius: '50%',
                            background: hex,
                            border: active ? '3px solid #fff' : '1px solid rgba(255,255,255,0.28)',
                          }}
                        />
                      );
                    })}
                  </div>
                )}

                <div style={{ display: 'flex', alignItems: 'center', gap: 10 }}>
                  <div
                    style={{
                      width: 38,
                      height: 38,
                      borderRadius: '50%',
                      flexShrink: 0,
                      background: parsedHexValid ? hexDraft : 'var(--surface-highest)',
                      border: '1px solid rgba(255,255,255,0.22)',
                    }}
                  />
                  <input
                    className="field-input mono"
                    placeholder="#FFFFFF"
                    maxLength={7}
                    value={hexDraft}
                    onChange={(e) => setHexDraft(e.target.value.toUpperCase())}
                  />
                </div>

                <div style={{ display: 'flex', justifyContent: 'flex-end', gap: 8 }}>
                  <button className="btn-secondary" onClick={() => setColorPickerOpen(false)}>Anuluj</button>
                  {prefs.whiteboxColors[itemId] && (
                    <button
                      className="btn-secondary"
                      onClick={async () => {
                        await onSetWhiteboxColor(itemId, null);
                        setColorPickerOpen(false);
                      }}
                    >
                      Auto
                    </button>
                  )}
                  <button
                    className="btn-primary"
                    style={{ height: 42 }}
                    disabled={!parsedHexValid}
                    onClick={async () => {
                      await onSetWhiteboxColor(itemId, hexDraft.trim().toUpperCase());
                      setColorPickerOpen(false);
                    }}
                  >
                    Zapisz
                  </button>
                </div>
              </div>
            </div>
          )}
        </div>
      )}
    </div>
  );
};
