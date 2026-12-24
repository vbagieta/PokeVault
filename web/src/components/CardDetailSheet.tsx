// 1:1 port of Android SetCardDetailSheet & SetSealedDetailSheet

import React, { useEffect, useMemo, useRef, useState } from 'react';
import { createPortal } from 'react-dom';
import {
  availableVariants,
  CARD_CONDITION_META,
  CARD_CONDITIONS,
  CARD_LANGUAGE_META,
  CARD_VARIANT_META,
  CardCatalogEntity,
  CardCondition,
  cardHasManualPriceOverride,
  CardmarketPriceType,
  CardVariant,
  effectiveMarketPriceEur,
  effectiveUnitPricePlnWithFallback,
  getCardLanguage,
  getSealedLanguage,
  GroupedCollectionCard,
  GroupedCollectionSealed,
  normalizedRarityBucket,
  parseCardCondition,
  parseCardVariant,
  printVariantLabel,
  sealedEffectiveMarketPriceEur,
  sealedEffectiveUnitPricePln,
  sealedHasManualPriceOverride,
  SealedProductEntity,
  sortedPrintVariants,
} from '../domain/models';
import { formatPln, formatTimestamp } from '../utils/formatters';
import { LiquidDropdownButton, VaultDialog } from './Controls';
import { CardArtwork, SealedArtwork } from './MediaImage';
import { AddIcon, DeleteOutlinedIcon, EditIcon, ExpandMoreIcon } from './VaultIcons';

const SwipeEntryRow: React.FC<{
  title: string;
  subtitle: string;
  titleColor: string;
  isEditing: boolean;
  onClick: () => void;
  onRequestDelete: () => void;
}> = ({ title, subtitle, titleColor, isEditing, onClick, onRequestDelete }) => {
  const [offsetX, setOffsetX] = useState(0);
  const [dragging, setDragging] = useState(false);
  const startRef = useRef<{ x: number; y: number; active: boolean } | null>(null);

  const onPointerDown = (e: React.PointerEvent<HTMLDivElement>) => {
    if (e.pointerType === 'mouse') return; // PC uses hover delete button cleanly
    startRef.current = { x: e.clientX, y: e.clientY, active: true };
  };

  const onPointerMove = (e: React.PointerEvent<HTMLDivElement>) => {
    const st = startRef.current;
    if (!st?.active) return;
    const dx = e.clientX - st.x;
    const dy = e.clientY - st.y;
    if (Math.abs(dy) > Math.abs(dx) && Math.abs(dx) < 12) {
      st.active = false;
      setDragging(false);
      setOffsetX(0);
      return;
    }
    if (dx < -6) {
      setDragging(true);
      setOffsetX(Math.max(-108, dx));
    }
  };

  const onPointerEnd = () => {
    if (!startRef.current) return;
    startRef.current = null;
    setDragging(false);
    if (offsetX <= -64) {
      setOffsetX(0);
      onRequestDelete();
    } else {
      setOffsetX(0);
    }
  };

  return (
    <div className="swipe-entry-wrapper">
      <div
        className="swipe-entry-bg"
        style={{ background: offsetX <= -64 ? 'rgba(248, 113, 113, 0.24)' : 'rgba(248, 113, 113, 0.12)' }}
      >
        Usuń
      </div>
      <div
        className={`swipe-entry-fg ${isEditing ? 'editing' : ''} ${dragging ? 'dragging' : ''}`}
        style={{ transform: offsetX ? `translateX(${offsetX}px)` : undefined, cursor: 'pointer' }}
        onPointerDown={onPointerDown}
        onPointerMove={onPointerMove}
        onPointerUp={onPointerEnd}
        onPointerCancel={onPointerEnd}
        onClick={onClick}
      >
        <div style={{ minWidth: 0, flex: 1, display: 'flex', flexDirection: 'column', gap: 2 }}>
          <span
            className="ellipsis-1"
            style={{ fontSize: 11.5, lineHeight: '15px', fontWeight: 500, color: titleColor }}
          >
            {title}
          </span>
          <span className="ellipsis-1 tnum" style={{ fontSize: 12, lineHeight: '16px', color: 'var(--text-secondary)' }}>
            {subtitle}
          </span>
        </div>
        <button
          type="button"
          className="entry-desktop-del"
          aria-label="Usuń egzemplarz"
          onClick={(e) => {
            e.stopPropagation();
            onRequestDelete();
          }}
        >
          <DeleteOutlinedIcon size={17} />
        </button>
      </div>
    </div>
  );
};

const ManualPriceOverrideDialog: React.FC<{
  open: boolean;
  itemTitle: string;
  currentManualPln: number | null;
  onDismiss: () => void;
  onSave: (pricePln: number | null) => void;
}> = ({ open, itemTitle, currentManualPln, onDismiss, onSave }) => {
  const [input, setInput] = useState('');

  useEffect(() => {
    if (open) {
      setInput(currentManualPln && currentManualPln > 0 ? currentManualPln.toFixed(2) : '');
    }
  }, [open, currentManualPln]);

  return (
    <VaultDialog
      open={open}
      title="Nadpisz cenę"
      onDismiss={onDismiss}
      actions={
        <>
          {(currentManualPln ?? 0) > 0 && (
            <button
              type="button"
              className="dialog-btn dialog-btn-destructive"
              onClick={() => onSave(null)}
            >
              Usuń
            </button>
          )}
          <button type="button" className="dialog-btn dialog-btn-cancel" onClick={onDismiss}>
            Anuluj
          </button>
          <button
            type="button"
            className="dialog-btn dialog-btn-primary"
            onClick={() => {
              const parsed = parseFloat(input.trim().replace(',', '.'));
              onSave(!Number.isNaN(parsed) && parsed > 0 ? parsed : null);
            }}
          >
            Zapisz
          </button>
        </>
      }
    >
      <div style={{ display: 'flex', flexDirection: 'column', gap: 10 }}>
        <div className="ellipsis-2" style={{ fontSize: 12, color: 'var(--text-secondary)' }}>
          {itemTitle}
        </div>
        <div className="vault-input-wrap">
          <label className="vault-input-label">Cena za 1 szt.</label>
          <input
            type="text"
            inputMode="decimal"
            className="vault-input tnum"
            placeholder="np. 49.99"
            value={input}
            autoFocus
            onChange={(e) => {
              const v = e.target.value;
              if (/^[0-9.,]*$/.test(v)) setInput(v);
            }}
          />
        </div>
      </div>
    </VaultDialog>
  );
};

export const SetCardDetailSheet: React.FC<{
  card: CardCatalogEntity;
  variantCards?: CardCatalogEntity[];
  ownedGroup: GroupedCollectionCard | null;
  eurPlnRate: number;
  priceType: CardmarketPriceType;
  showLanguageRow?: boolean;
  onDismiss: () => void;
  onConfirmAdd: (card: CardCatalogEntity, variant: CardVariant, condition: CardCondition, quantity: number, purchasePricePln: number) => void;
  onConfirmEdit: (entryId: number, variant: CardVariant, condition: CardCondition, quantity: number, purchasePricePln: number) => void;
  onSetManualPrice?: (cardId: string, pricePln: number | null) => void;
  onEditCustom?: () => void;
  onDeleteEntry: (entryId: number) => void;
  onToast: (msg: string) => void;
}> = ({
  card,
  variantCards = [],
  ownedGroup,
  eurPlnRate,
  priceType,
  showLanguageRow = true,
  onDismiss,
  onConfirmAdd,
  onConfirmEdit,
  onSetManualPrice,
  onEditCustom,
  onDeleteEntry,
  onToast,
}) => {
  const orderedPrints = useMemo(() => {
    const map = new Map<string, CardCatalogEntity>();
    for (const c of [card, ...variantCards]) map.set(c.cardId, c);
    return sortedPrintVariants([...map.values()]);
  }, [card, variantCards]);

  const basePrintName = orderedPrints[0]?.name ?? card.name;
  const printByCardId = useMemo(() => new Map(orderedPrints.map((p) => [p.cardId, p])), [orderedPrints]);

  const [activeCardId, setActiveCardId] = useState(card.cardId);
  const activeCard = printByCardId.get(activeCardId) ?? card;

  const variants = useMemo(() => availableVariants(activeCard), [activeCard]);
  const [editingEntryId, setEditingEntryId] = useState<number | null>(null);
  const [entryToDelete, setEntryToDelete] = useState<{ id: number; label: string } | null>(null);
  const [selectedVariant, setSelectedVariant] = useState<CardVariant>(variants[0] ?? 'NORMAL');
  const [selectedCondition, setSelectedCondition] = useState<CardCondition>('NM');
  const [quantity, setQuantity] = useState(1);
  const [purchaseInput, setPurchaseInput] = useState('');
  const [showManualDialog, setShowManualDialog] = useState(false);

  useEffect(() => {
    setActiveCardId(card.cardId);
    setEditingEntryId(null);
    setQuantity(1);
    setPurchaseInput('');
    setSelectedCondition('NM');
  }, [card.cardId]);

  useEffect(() => {
    if (editingEntryId === null && !variants.includes(selectedVariant)) {
      setSelectedVariant(variants[0] ?? 'NORMAL');
    }
  }, [variants, editingEntryId, selectedVariant]);

  useEffect(() => {
    const onKey = (e: KeyboardEvent) => {
      if (e.key === 'Escape' && !showManualDialog && !entryToDelete) onDismiss();
    };
    document.addEventListener('keydown', onKey);
    return () => document.removeEventListener('keydown', onKey);
  }, [onDismiss, showManualDialog, entryToDelete]);

  const normalEur = effectiveMarketPriceEur(activeCard, 'NORMAL', priceType);
  const { pricePln: effectivePln, isFallback: isFallbackPrice } = effectiveUnitPricePlnWithFallback(
    activeCard,
    selectedVariant,
    eurPlnRate,
    orderedPrints,
    priceType
  );
  const isManualOverride = cardHasManualPriceOverride(activeCard);
  const rarityText = normalizedRarityBucket(activeCard);
  const cmProductId = activeCard.cardmarketProductId;

  const sheetNode = (
    <div className="sheet-backdrop" onClick={onDismiss}>
      <div className="sheet-container" onClick={(e) => e.stopPropagation()} role="dialog" aria-modal="true">
        <div className="sheet-drag-handle"><span /></div>
        <div className="vault-scroll sheet-body">
          {/* Top card header */}
          <div style={{ display: 'flex', gap: 12, alignItems: 'flex-start' }}>
            <div style={{ width: 114, flexShrink: 0 }}>
              <CardArtwork card={activeCard} highRes />
            </div>
            <div
              style={{
                flex: 1,
                minWidth: 0,
                height: 160,
                display: 'flex',
                flexDirection: 'column',
                justifyContent: 'flex-end',
              }}
            >
              <div style={{ display: 'flex', flexDirection: 'column', gap: 2, paddingBottom: 10 }}>
                <div
                  className="ellipsis-2"
                  style={{ fontSize: 19, lineHeight: '22px', fontWeight: 600, color: 'var(--text-primary)' }}
                >
                  {activeCard.name}
                </div>
                <div
                  className="ellipsis-2"
                  style={{ fontSize: 11.5, lineHeight: '15px', fontWeight: 500, color: 'var(--text-secondary)' }}
                >
                  {activeCard.setName}
                </div>
              </div>
              <div
                style={{
                  borderRadius: 18,
                  background: 'var(--vault-surface)',
                  padding: '9px 13px',
                }}
              >
                <MetaRow label="Numer" value={activeCard.displayNumber} />
                <div style={{ height: 0.5, background: 'var(--vault-separator)', margin: '5px 0' }} />
                <MetaRow label="Rzadkość" value={rarityText} />
                {showLanguageRow && (
                  <>
                    <div style={{ height: 0.5, background: 'var(--vault-separator)', margin: '5px 0' }} />
                    <MetaRow label="Język" value={CARD_LANGUAGE_META[getCardLanguage(activeCard)].shortBadge} />
                  </>
                )}
              </div>
            </div>
          </div>

          {/* Print variants */}
          {orderedPrints.length > 1 && editingEntryId === null && (
            <div style={{ display: 'flex', flexDirection: 'column', gap: 5 }}>
              <span style={{ fontSize: 11.5, fontWeight: 500, color: 'var(--text-secondary)' }}>
                Rodzaj karty ({orderedPrints.length})
              </span>
              <div style={{ display: 'flex', flexWrap: 'wrap', gap: 6 }}>
                {orderedPrints.map((pc) => {
                  const sel = pc.cardId === activeCard.cardId;
                  return (
                    <button
                      key={pc.cardId}
                      type="button"
                      onClick={() => setActiveCardId(pc.cardId)}
                      style={{
                        borderRadius: 'var(--r-pill)',
                        padding: '8px 12px',
                        fontSize: 11.5,
                        fontWeight: sel ? 600 : 500,
                        background: sel ? 'var(--text-primary)' : 'var(--vault-surface-highest)',
                        color: sel ? 'var(--obsidian-bg)' : 'rgba(250,250,250,0.85)',
                      }}
                    >
                      {printVariantLabel(pc, basePrintName)}
                    </button>
                  );
                })}
              </div>
            </div>
          )}

          {/* Pricing Card */}
          <div
            style={{
              borderRadius: 20,
              background: 'var(--vault-surface)',
              padding: 14,
              display: 'flex',
              flexDirection: 'column',
              gap: 10,
            }}
          >
            <div style={{ display: 'flex', justifyContent: 'space-between', alignItems: 'center', height: 28 }}>
              <span
                style={{
                  fontSize: 13,
                  fontWeight: 600,
                  color: isManualOverride ? 'var(--amber-notice)' : 'var(--text-secondary)',
                }}
              >
                {isManualOverride
                  ? 'Wycena (ręczna)'
                  : isFallbackPrice
                  ? 'Wycena (z wersji podstawowej)'
                  : 'Wycena Cardmarket'}
              </span>
              <span
                className="tnum"
                style={{
                  fontSize: 15,
                  fontWeight: 700,
                  color: effectivePln !== null ? 'var(--profit-emerald)' : 'var(--text-muted)',
                }}
              >
                {effectivePln !== null ? formatPln(effectivePln) : 'Brak ceny'}
              </span>
            </div>

            {isManualOverride && normalEur !== null && (
              <div className="tnum" style={{ fontSize: 12, color: 'var(--text-muted)' }}>
                Rynkowa Cardmarket: {formatPln(normalEur * eurPlnRate)}
              </div>
            )}

            <div style={{ display: 'flex', gap: 8 }}>
              {cmProductId && cmProductId > 0 && (
                <a
                  href={`https://www.cardmarket.com/en/Pokemon/Products?idProduct=${cmProductId}`}
                  target="_blank"
                  rel="noopener noreferrer"
                  style={{
                    flex: 1,
                    height: 38,
                    borderRadius: 'var(--r-pill)',
                    background: 'var(--vault-surface-highest)',
                    color: '#ffffff',
                    textDecoration: 'none',
                    fontSize: 11.5,
                    fontWeight: 600,
                    display: 'inline-flex',
                    alignItems: 'center',
                    justifyContent: 'center',
                  }}
                >
                  Cardmarket
                </a>
              )}
              {onSetManualPrice && (
                <button
                  type="button"
                  onClick={() => setShowManualDialog(true)}
                  style={{
                    flex: 1,
                    height: 38,
                    borderRadius: 'var(--r-pill)',
                    background: 'var(--vault-surface-highest)',
                    color: 'var(--text-primary)',
                    fontSize: 11.5,
                    fontWeight: 500,
                    display: 'inline-flex',
                    alignItems: 'center',
                    justifyContent: 'center',
                    gap: 5,
                    padding: '0 10px',
                  }}
                >
                  <EditIcon size={14} />
                  <span className="ellipsis-1">{isManualOverride ? 'Zmień cenę' : 'Nadpisz cenę'}</span>
                </button>
              )}
              {onEditCustom && (
                <button
                  type="button"
                  onClick={onEditCustom}
                  style={{
                    flex: 1,
                    height: 38,
                    borderRadius: 'var(--r-pill)',
                    background: 'var(--vault-surface-highest)',
                    color: 'var(--text-primary)',
                    fontSize: 11.5,
                    fontWeight: 500,
                    display: 'inline-flex',
                    alignItems: 'center',
                    justifyContent: 'center',
                    gap: 4,
                  }}
                >
                  <EditIcon size={14} />
                  <span>Edytuj</span>
                </button>
              )}
            </div>
          </div>

          {/* Inline Add / Edit Collection Form */}
          <div
            style={{
              borderRadius: 20,
              background: 'var(--vault-surface)',
              padding: 14,
              display: 'flex',
              flexDirection: 'column',
              gap: 10,
            }}
          >
            <div style={{ display: 'flex', justifyContent: 'space-between', alignItems: 'center', height: 28 }}>
              <span
                style={{
                  fontSize: 13,
                  fontWeight: 600,
                  color: editingEntryId !== null ? 'var(--cyan-accent)' : 'var(--text-primary)',
                }}
              >
                {editingEntryId !== null ? 'Edytuj egzemplarz' : 'Dodaj do kolekcji'}
              </span>
              {editingEntryId !== null && (
                <button
                  type="button"
                  style={{ fontSize: 11.5, color: 'var(--text-muted)', padding: '2px 6px' }}
                  onClick={() => {
                    setEditingEntryId(null);
                    setSelectedVariant(variants[0] ?? 'NORMAL');
                    setSelectedCondition('NM');
                    setQuantity(1);
                    setPurchaseInput('');
                  }}
                >
                  Anuluj
                </button>
              )}
            </div>

            <div style={{ display: 'flex', gap: 8 }}>
              <div style={{ flex: 1, minWidth: 0 }}>
                <LiquidDropdownButton<CardVariant>
                  align="left"
                  fullWidth
                  disabled={variants.length <= 1}
                  value={selectedVariant}
                  options={variants.map((v) => ({
                    value: v,
                    label: CARD_VARIANT_META[v].labelPl,
                    color: v === 'REVERSE_HOLO' && v === selectedVariant ? 'var(--reverse-holo-violet)' : undefined,
                  }))}
                  onChange={setSelectedVariant}
                  trigger={(_, toggle) => (
                    <button
                      type="button"
                      onClick={toggle}
                      disabled={variants.length <= 1}
                      style={{
                        width: '100%',
                        height: 44,
                        borderRadius: 12,
                        background: 'var(--vault-surface-highest)',
                        padding: '0 12px',
                        display: 'flex',
                        alignItems: 'center',
                        justifyContent: 'space-between',
                        fontSize: 13,
                        fontWeight: 600,
                        color:
                          selectedVariant === 'REVERSE_HOLO'
                            ? 'var(--reverse-holo-violet)'
                            : 'var(--text-primary)',
                      }}
                    >
                      <span className="ellipsis-1">{CARD_VARIANT_META[selectedVariant].labelPl}</span>
                      {variants.length > 1 && <ExpandMoreIcon size={18} style={{ color: 'var(--text-secondary)' }} />}
                    </button>
                  )}
                />
              </div>

              <div style={{ flex: 1, minWidth: 0 }}>
                <LiquidDropdownButton<CardCondition>
                  align="right"
                  fullWidth
                  value={selectedCondition}
                  options={CARD_CONDITIONS.map((c) => ({ value: c, label: CARD_CONDITION_META[c].label }))}
                  onChange={setSelectedCondition}
                  trigger={(_, toggle) => (
                    <button
                      type="button"
                      onClick={toggle}
                      style={{
                        width: '100%',
                        height: 44,
                        borderRadius: 12,
                        background: 'var(--vault-surface-highest)',
                        padding: '0 12px',
                        display: 'flex',
                        alignItems: 'center',
                        justifyContent: 'space-between',
                        fontSize: 13,
                        fontWeight: 600,
                        color: 'var(--text-primary)',
                      }}
                    >
                      <span className="ellipsis-1">{CARD_CONDITION_META[selectedCondition].label}</span>
                      <ExpandMoreIcon size={18} style={{ color: 'var(--text-secondary)' }} />
                    </button>
                  )}
                />
              </div>
            </div>

            <div style={{ display: 'flex', gap: 10, alignItems: 'center' }}>
              <div
                style={{
                  height: 52,
                  borderRadius: 12,
                  background: 'var(--vault-surface-highest)',
                  display: 'flex',
                  alignItems: 'center',
                  padding: '0 2px',
                  gap: 2,
                }}
              >
                <button
                  type="button"
                  aria-label="Zmniejsz ilość"
                  onClick={() => setQuantity((q) => Math.max(1, q - 1))}
                  style={{
                    width: 38,
                    height: 38,
                    borderRadius: '50%',
                    fontSize: 17,
                    fontWeight: 700,
                    color: quantity > 1 ? 'var(--text-primary)' : 'var(--text-muted)',
                  }}
                >
                  −
                </button>
                <span
                  className="tnum"
                  style={{
                    padding: '0 6px',
                    fontSize: 15,
                    fontWeight: 700,
                    minWidth: 26,
                    textAlign: 'center',
                  }}
                >
                  {quantity}
                </span>
                <button
                  type="button"
                  aria-label="Zwiększ ilość"
                  onClick={() => setQuantity((q) => Math.min(99, q + 1))}
                  style={{
                    width: 38,
                    height: 38,
                    borderRadius: '50%',
                    display: 'flex',
                    alignItems: 'center',
                    justifyContent: 'center',
                    color: 'var(--text-primary)',
                  }}
                >
                  <AddIcon size={16} />
                </button>
              </div>

              <div className="vault-input-wrap" style={{ flex: 1 }}>
                <input
                  type="text"
                  inputMode="decimal"
                  className="vault-input tnum"
                  placeholder="Zakup"
                  value={purchaseInput}
                  onChange={(e) => {
                    const sanitized = e.target.value.replace(',', '.');
                    if (sanitized === '' || /^\d{0,7}(\.\d{0,2})?$/.test(sanitized)) {
                      setPurchaseInput(sanitized);
                    }
                  }}
                />
              </div>
            </div>

            <button
              type="button"
              onClick={() => {
                const parsed = Math.max(0, parseFloat(purchaseInput.trim()) || 0);
                if (editingEntryId !== null) {
                  onConfirmEdit(editingEntryId, selectedVariant, selectedCondition, quantity, parsed);
                  onToast(`Zapisano zmiany (×${quantity})`);
                  setEditingEntryId(null);
                  setQuantity(1);
                  setPurchaseInput('');
                } else {
                  onConfirmAdd(activeCard, selectedVariant, selectedCondition, quantity, parsed);
                  onToast(`Dodano do kolekcji (×${quantity})`);
                  setQuantity(1);
                  setPurchaseInput('');
                }
              }}
              style={{
                width: '100%',
                height: 48,
                borderRadius: 'var(--r-pill)',
                background: 'var(--text-primary)',
                color: 'var(--obsidian-bg)',
                fontSize: 13,
                fontWeight: 600,
                display: 'flex',
                alignItems: 'center',
                justifyContent: 'center',
                gap: 6,
              }}
            >
              {editingEntryId !== null ? <EditIcon size={17} /> : <AddIcon size={17} />}
              <span>{editingEntryId !== null ? 'Zapisz zmiany' : 'Dodaj do kolekcji'}</span>
            </button>
          </div>

          {/* Owned entries list */}
          {ownedGroup && ownedGroup.entries.length > 0 && (
            <>
              <div style={{ height: 0.5, background: 'var(--vault-border)', margin: '2px 0' }} />
              <div style={{ fontSize: 13, fontWeight: 500, color: 'var(--text-primary)' }}>
                Twoje egzemplarze ({ownedGroup.totalQuantity})
              </div>
              {ownedGroup.entries.map(({ item }) => {
                const variant = parseCardVariant(item.variant);
                const printLabel =
                  orderedPrints.length > 1 ? printVariantLabel(printByCardId.get(item.cardId) ?? activeCard, basePrintName) : null;
                const title = `${printLabel ? `${printLabel} · ` : ''}${CARD_VARIANT_META[variant].labelPl} · ${item.condition} · ×${item.quantity}`;
                const sub = `${item.purchasePricePln > 0 ? `Zakup: ${formatPln(item.purchasePricePln)} · ` : ''}Dodano: ${formatTimestamp(item.addedAt)}`;
                return (
                  <SwipeEntryRow
                    key={item.id ?? `${item.cardId}_${item.addedAt}`}
                    title={title}
                    subtitle={sub}
                    titleColor={variant === 'REVERSE_HOLO' ? 'var(--reverse-holo-violet)' : 'var(--cyan-accent)'}
                    isEditing={editingEntryId === item.id}
                    onClick={() => {
                      if (item.id === undefined) return;
                      setEditingEntryId(item.id);
                      setActiveCardId(item.cardId);
                      setSelectedVariant(variant);
                      setSelectedCondition(parseCardCondition(item.condition));
                      setQuantity(Math.max(1, Math.min(99, item.quantity)));
                      setPurchaseInput(item.purchasePricePln > 0 ? item.purchasePricePln.toFixed(2) : '');
                    }}
                    onRequestDelete={() => {
                      if (item.id !== undefined) {
                        setEntryToDelete({
                          id: item.id,
                          label: `${CARD_VARIANT_META[variant].labelPl} · ${item.condition} · ×${item.quantity}`,
                        });
                      }
                    }}
                  />
                );
              })}
            </>
          )}
        </div>
      </div>

      <VaultDialog
        open={entryToDelete !== null}
        title="Usuń egzemplarz?"
        onDismiss={() => setEntryToDelete(null)}
        actions={
          <>
            <button type="button" className="dialog-btn dialog-btn-cancel" onClick={() => setEntryToDelete(null)}>
              Anuluj
            </button>
            <button
              type="button"
              className="dialog-btn dialog-btn-destructive"
              onClick={() => {
                if (entryToDelete) {
                  if (editingEntryId === entryToDelete.id) setEditingEntryId(null);
                  onDeleteEntry(entryToDelete.id);
                  setEntryToDelete(null);
                }
              }}
            >
              Usuń
            </button>
          </>
        }
      >
        <span className="tnum">Usunąć {entryToDelete?.label} z kolekcji?</span>
      </VaultDialog>

      {onSetManualPrice && (
        <ManualPriceOverrideDialog
          open={showManualDialog}
          itemTitle={activeCard.name}
          currentManualPln={activeCard.manualPricePln}
          onDismiss={() => setShowManualDialog(false)}
          onSave={(newPrice) => {
            onSetManualPrice(activeCard.cardId, newPrice);
            setShowManualDialog(false);
          }}
        />
      )}
    </div>
  );

  return createPortal(sheetNode, document.body);
};

export const SetSealedDetailSheet: React.FC<{
  sealed: SealedProductEntity;
  ownedGroup: GroupedCollectionSealed | null;
  eurPlnRate: number;
  priceType: CardmarketPriceType;
  showLanguageRow?: boolean;
  onDismiss: () => void;
  onConfirmAdd: (condition: CardCondition, quantity: number, purchasePricePln: number) => void;
  onConfirmEdit: (entryId: number, condition: CardCondition, quantity: number, purchasePricePln: number) => void;
  onSetManualPrice?: (sealedId: string, pricePln: number | null) => void;
  onEditCustom?: () => void;
  onDeleteEntry: (entryId: number) => void;
  onToast: (msg: string) => void;
}> = ({
  sealed,
  ownedGroup,
  eurPlnRate,
  priceType,
  showLanguageRow = true,
  onDismiss,
  onConfirmAdd,
  onConfirmEdit,
  onSetManualPrice,
  onEditCustom,
  onDeleteEntry,
  onToast,
}) => {
  const [editingEntryId, setEditingEntryId] = useState<number | null>(null);
  const [entryToDelete, setEntryToDelete] = useState<{ id: number; label: string } | null>(null);
  const [selectedCondition, setSelectedCondition] = useState<CardCondition>('NM');
  const [quantity, setQuantity] = useState(1);
  const [purchaseInput, setPurchaseInput] = useState('');
  const [showManualDialog, setShowManualDialog] = useState(false);

  useEffect(() => {
    setEditingEntryId(null);
    setQuantity(1);
    setPurchaseInput('');
    setSelectedCondition('NM');
  }, [sealed.sealedId]);

  useEffect(() => {
    const onKey = (e: KeyboardEvent) => {
      if (e.key === 'Escape' && !showManualDialog && !entryToDelete) onDismiss();
    };
    document.addEventListener('keydown', onKey);
    return () => document.removeEventListener('keydown', onKey);
  }, [onDismiss, showManualDialog, entryToDelete]);

  const marketEur = sealedEffectiveMarketPriceEur(sealed, priceType);
  const effectivePln = sealedEffectiveUnitPricePln(sealed, eurPlnRate, priceType);
  const isManualOverride = sealedHasManualPriceOverride(sealed);
  const showSealedCode =
    !sealed.sealedId.startsWith('custom_sealed_') && sealed.setCode.toUpperCase() !== 'CUSTOM';
  const cmId = sealed.cardmarketProductId;

  const sheetNode = (
    <div className="sheet-backdrop" onClick={onDismiss}>
      <div className="sheet-container" onClick={(e) => e.stopPropagation()} role="dialog" aria-modal="true">
        <div className="sheet-drag-handle"><span /></div>
        <div className="vault-scroll sheet-body">
          <div style={{ display: 'flex', gap: 12, alignItems: 'flex-start' }}>
            <div style={{ width: 114, flexShrink: 0 }}>
              <SealedArtwork sealed={sealed} />
            </div>
            <div
              style={{
                flex: 1,
                minWidth: 0,
                height: 114,
                display: 'flex',
                flexDirection: 'column',
                justifyContent: 'flex-end',
              }}
            >
              <div style={{ display: 'flex', flexDirection: 'column', gap: 2, paddingBottom: 10 }}>
                <div className="ellipsis-2" style={{ fontSize: 17, lineHeight: '21px', fontWeight: 600 }}>
                  {sealed.name}
                </div>
                <div className="ellipsis-2" style={{ fontSize: 11.5, color: 'var(--text-secondary)' }}>
                  {sealed.setName}
                </div>
              </div>
              {(showSealedCode || showLanguageRow) && (
                <div style={{ borderRadius: 18, background: 'var(--vault-surface)', padding: '9px 13px' }}>
                  {showSealedCode && <MetaRow label="Kod setu" value={sealed.setCode} />}
                  {showSealedCode && showLanguageRow && (
                    <div style={{ height: 0.5, background: 'var(--vault-separator)', margin: '5px 0' }} />
                  )}
                  {showLanguageRow && (
                    <MetaRow label="Język" value={CARD_LANGUAGE_META[getSealedLanguage(sealed)].shortBadge} />
                  )}
                </div>
              )}
            </div>
          </div>

          <div
            style={{
              borderRadius: 20,
              background: 'var(--vault-surface)',
              padding: 14,
              display: 'flex',
              flexDirection: 'column',
              gap: 10,
            }}
          >
            <div style={{ display: 'flex', justifyContent: 'space-between', alignItems: 'center', height: 28 }}>
              <span
                style={{
                  fontSize: 13,
                  fontWeight: 600,
                  color: isManualOverride ? 'var(--amber-notice)' : 'var(--text-secondary)',
                }}
              >
                {isManualOverride ? 'Wycena (ręczna)' : 'Wycena Cardmarket'}
              </span>
              <span
                className="tnum"
                style={{
                  fontSize: 15,
                  fontWeight: 700,
                  color: effectivePln !== null ? 'var(--profit-emerald)' : 'var(--text-muted)',
                }}
              >
                {effectivePln !== null ? formatPln(effectivePln) : 'Brak ceny'}
              </span>
            </div>

            {isManualOverride && marketEur !== null && (
              <div className="tnum" style={{ fontSize: 12, color: 'var(--text-muted)' }}>
                Rynkowa Cardmarket: {formatPln(marketEur * eurPlnRate)}
              </div>
            )}

            <div style={{ display: 'flex', gap: 8 }}>
              {cmId && cmId > 0 && (
                <a
                  href={`https://www.cardmarket.com/en/Pokemon/Products?idProduct=${cmId}`}
                  target="_blank"
                  rel="noopener noreferrer"
                  style={{
                    flex: 1,
                    height: 38,
                    borderRadius: 'var(--r-pill)',
                    background: 'var(--vault-surface-highest)',
                    color: '#ffffff',
                    textDecoration: 'none',
                    fontSize: 11.5,
                    fontWeight: 600,
                    display: 'inline-flex',
                    alignItems: 'center',
                    justifyContent: 'center',
                  }}
                >
                  Cardmarket
                </a>
              )}
              {onSetManualPrice && (
                <button
                  type="button"
                  onClick={() => setShowManualDialog(true)}
                  style={{
                    flex: 1,
                    height: 38,
                    borderRadius: 'var(--r-pill)',
                    background: 'var(--vault-surface-highest)',
                    color: 'var(--text-primary)',
                    fontSize: 11.5,
                    fontWeight: 500,
                    display: 'inline-flex',
                    alignItems: 'center',
                    justifyContent: 'center',
                    gap: 5,
                  }}
                >
                  <EditIcon size={14} />
                  <span>{isManualOverride ? 'Zmień cenę' : 'Nadpisz cenę'}</span>
                </button>
              )}
              {onEditCustom && (
                <button
                  type="button"
                  onClick={onEditCustom}
                  style={{
                    flex: 1,
                    height: 38,
                    borderRadius: 'var(--r-pill)',
                    background: 'var(--vault-surface-highest)',
                    color: 'var(--text-primary)',
                    fontSize: 11.5,
                    fontWeight: 500,
                    display: 'inline-flex',
                    alignItems: 'center',
                    justifyContent: 'center',
                    gap: 4,
                  }}
                >
                  <EditIcon size={14} />
                  <span>Edytuj</span>
                </button>
              )}
            </div>
          </div>

          <div
            style={{
              borderRadius: 20,
              background: 'var(--vault-surface)',
              padding: 14,
              display: 'flex',
              flexDirection: 'column',
              gap: 10,
            }}
          >
            <div style={{ display: 'flex', justifyContent: 'space-between', alignItems: 'center', height: 28 }}>
              <span
                style={{
                  fontSize: 13,
                  fontWeight: 600,
                  color: editingEntryId !== null ? 'var(--cyan-accent)' : 'var(--text-primary)',
                }}
              >
                {editingEntryId !== null ? 'Edytuj produkt' : 'Dodaj do kolekcji'}
              </span>
              {editingEntryId !== null && (
                <button
                  type="button"
                  style={{ fontSize: 11.5, color: 'var(--text-muted)', padding: '2px 6px' }}
                  onClick={() => {
                    setEditingEntryId(null);
                    setSelectedCondition('NM');
                    setQuantity(1);
                    setPurchaseInput('');
                  }}
                >
                  Anuluj
                </button>
              )}
            </div>

            <div style={{ display: 'flex', gap: 6 }}>
              {CARD_CONDITIONS.map((cond) => {
                const sel = selectedCondition === cond;
                return (
                  <button
                    key={cond}
                    type="button"
                    onClick={() => setSelectedCondition(cond)}
                    style={{
                      flex: 1,
                      borderRadius: 'var(--r-pill)',
                      padding: '8px 4px',
                      fontSize: 11.5,
                      fontWeight: sel ? 600 : 500,
                      background: sel ? 'var(--text-primary)' : 'var(--vault-surface-highest)',
                      color: sel ? 'var(--obsidian-bg)' : 'rgba(250,250,250,0.85)',
                    }}
                  >
                    {CARD_CONDITION_META[cond].label}
                  </button>
                );
              })}
            </div>

            <div style={{ display: 'flex', gap: 10, alignItems: 'center' }}>
              <div
                style={{
                  height: 52,
                  borderRadius: 12,
                  background: 'var(--vault-surface-highest)',
                  display: 'flex',
                  alignItems: 'center',
                  padding: '0 2px',
                  gap: 2,
                }}
              >
                <button
                  type="button"
                  onClick={() => setQuantity((q) => Math.max(1, q - 1))}
                  style={{
                    width: 38,
                    height: 38,
                    borderRadius: '50%',
                    fontSize: 17,
                    fontWeight: 700,
                    color: quantity > 1 ? 'var(--text-primary)' : 'var(--text-muted)',
                  }}
                >
                  −
                </button>
                <span className="tnum" style={{ padding: '0 6px', fontSize: 15, fontWeight: 700, minWidth: 26, textAlign: 'center' }}>
                  {quantity}
                </span>
                <button
                  type="button"
                  onClick={() => setQuantity((q) => Math.min(99, q + 1))}
                  style={{
                    width: 38,
                    height: 38,
                    borderRadius: '50%',
                    display: 'flex',
                    alignItems: 'center',
                    justifyContent: 'center',
                    color: 'var(--text-primary)',
                  }}
                >
                  <AddIcon size={16} />
                </button>
              </div>
              <div className="vault-input-wrap" style={{ flex: 1 }}>
                <input
                  type="text"
                  inputMode="decimal"
                  className="vault-input tnum"
                  placeholder="Zakup"
                  value={purchaseInput}
                  onChange={(e) => {
                    const s = e.target.value.replace(',', '.');
                    if (s === '' || /^\d{0,7}(\.\d{0,2})?$/.test(s)) setPurchaseInput(s);
                  }}
                />
              </div>
            </div>

            <button
              type="button"
              onClick={() => {
                const parsed = Math.max(0, parseFloat(purchaseInput.trim()) || 0);
                if (editingEntryId !== null) {
                  onConfirmEdit(editingEntryId, selectedCondition, quantity, parsed);
                  onToast(`Zapisano zmiany (×${quantity})`);
                  setEditingEntryId(null);
                  setQuantity(1);
                  setPurchaseInput('');
                } else {
                  onConfirmAdd(selectedCondition, quantity, parsed);
                  onToast(`Dodano do kolekcji (×${quantity})`);
                  setQuantity(1);
                  setPurchaseInput('');
                }
              }}
              style={{
                width: '100%',
                height: 48,
                borderRadius: 'var(--r-pill)',
                background: 'var(--text-primary)',
                color: 'var(--obsidian-bg)',
                fontSize: 13,
                fontWeight: 600,
                display: 'flex',
                alignItems: 'center',
                justifyContent: 'center',
                gap: 6,
              }}
            >
              {editingEntryId !== null ? <EditIcon size={17} /> : <AddIcon size={17} />}
              <span>{editingEntryId !== null ? 'Zapisz zmiany' : 'Dodaj do kolekcji'}</span>
            </button>
          </div>

          {ownedGroup && ownedGroup.entries.length > 0 && (
            <>
              <div style={{ height: 0.5, background: 'var(--vault-border)', margin: '2px 0' }} />
              <div style={{ fontSize: 13, fontWeight: 500, color: 'var(--text-primary)' }}>
                Twoje sztuki ({ownedGroup.totalQuantity})
              </div>
              {ownedGroup.entries.map((entry) => {
                const title = `Produkt · ${entry.condition} · ×${entry.quantity}`;
                const sub = `${entry.purchasePricePln > 0 ? `Zakup: ${formatPln(entry.purchasePricePln)} · ` : ''}Dodano: ${formatTimestamp(entry.addedAt)}`;
                return (
                  <SwipeEntryRow
                    key={entry.id ?? `${entry.sealedId}_${entry.addedAt}`}
                    title={title}
                    subtitle={sub}
                    titleColor="var(--cyan-accent)"
                    isEditing={editingEntryId === entry.id}
                    onClick={() => {
                      if (entry.id === undefined) return;
                      setEditingEntryId(entry.id);
                      setSelectedCondition(parseCardCondition(entry.condition));
                      setQuantity(Math.max(1, Math.min(99, entry.quantity)));
                      setPurchaseInput(entry.purchasePricePln > 0 ? entry.purchasePricePln.toFixed(2) : '');
                    }}
                    onRequestDelete={() => {
                      if (entry.id !== undefined) {
                        setEntryToDelete({ id: entry.id, label: `Produkt · ${entry.condition} · ×${entry.quantity}` });
                      }
                    }}
                  />
                );
              })}
            </>
          )}
        </div>
      </div>

      <VaultDialog
        open={entryToDelete !== null}
        title="Usuń produkt?"
        onDismiss={() => setEntryToDelete(null)}
        actions={
          <>
            <button type="button" className="dialog-btn dialog-btn-cancel" onClick={() => setEntryToDelete(null)}>
              Anuluj
            </button>
            <button
              type="button"
              className="dialog-btn dialog-btn-destructive"
              onClick={() => {
                if (entryToDelete) {
                  if (editingEntryId === entryToDelete.id) setEditingEntryId(null);
                  onDeleteEntry(entryToDelete.id);
                  setEntryToDelete(null);
                }
              }}
            >
              Usuń
            </button>
          </>
        }
      >
        <span className="tnum">Usunąć {entryToDelete?.label} z kolekcji?</span>
      </VaultDialog>

      {onSetManualPrice && (
        <ManualPriceOverrideDialog
          open={showManualDialog}
          itemTitle={sealed.name}
          currentManualPln={sealed.manualPricePln}
          onDismiss={() => setShowManualDialog(false)}
          onSave={(newPrice) => {
            onSetManualPrice(sealed.sealedId, newPrice);
            setShowManualDialog(false);
          }}
        />
      )}
    </div>
  );

  return createPortal(sheetNode, document.body);
};

const MetaRow: React.FC<{ label: string; value: string }> = ({ label, value }) => (
  <div style={{ display: 'flex', justifyContent: 'space-between', alignItems: 'center', gap: 8 }}>
    <span style={{ fontSize: 12, color: 'var(--text-muted)' }}>{label}</span>
    <span
      className="tnum ellipsis-1"
      style={{ fontSize: 11.5, fontWeight: 500, color: 'var(--text-primary)', textAlign: 'right' }}
    >
      {value}
    </span>
  </div>
);
