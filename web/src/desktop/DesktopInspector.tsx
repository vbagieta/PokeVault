// Dedicated Desktop right-side Inspector Panel for Cards & Sealed Products

import React, { useEffect, useMemo, useState } from 'react';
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
import { LiquidDropdownButton, VaultDialog } from '../components/Controls';
import { CardArtwork, SealedArtwork } from '../components/MediaImage';
import { AddIcon, ClearIcon, DeleteOutlinedIcon, EditIcon, ExpandMoreIcon } from '../components/VaultIcons';

const ManualPriceDialog: React.FC<{
  open: boolean;
  title: string;
  currentPln: number | null;
  onDismiss: () => void;
  onSave: (val: number | null) => void;
}> = ({ open, title, currentPln, onDismiss, onSave }) => {
  const [input, setInput] = useState('');
  useEffect(() => {
    if (open) setInput(currentPln && currentPln > 0 ? currentPln.toFixed(2) : '');
  }, [open, currentPln]);

  return (
    <VaultDialog
      open={open}
      title="Nadpisz cenę"
      onDismiss={onDismiss}
      actions={
        <>
          {(currentPln ?? 0) > 0 && (
            <button type="button" className="dialog-btn dialog-btn-destructive" onClick={() => onSave(null)}>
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
        <span style={{ fontSize: 12.5, color: 'var(--text-secondary)' }}>{title}</span>
        <div className="vault-input-wrap">
          <label className="vault-input-label">Cena za 1 szt. (PLN)</label>
          <input
            type="text"
            inputMode="decimal"
            className="vault-input tnum"
            placeholder="np. 49.99"
            autoFocus
            value={input}
            onChange={(e) => {
              if (/^[0-9.,]*$/.test(e.target.value)) setInput(e.target.value);
            }}
          />
        </div>
      </div>
    </VaultDialog>
  );
};

export const DesktopCardInspector: React.FC<{
  card: CardCatalogEntity;
  variantCards: CardCatalogEntity[];
  ownedGroup: GroupedCollectionCard | null;
  eurPlnRate: number;
  priceType: CardmarketPriceType;
  onClose: () => void;
  onConfirmAdd: (card: CardCatalogEntity, variant: CardVariant, condition: CardCondition, qty: number, purchasePricePln: number) => void;
  onConfirmEdit: (entryId: number, variant: CardVariant, condition: CardCondition, qty: number, purchasePricePln: number) => void;
  onSetManualPrice: (cardId: string, pricePln: number | null) => void;
  onEditCustom?: () => void;
  onDeleteEntry: (entryId: number) => void;
  onToast: (msg: string) => void;
}> = ({
  card,
  variantCards,
  ownedGroup,
  eurPlnRate,
  priceType,
  onClose,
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
  const printById = useMemo(() => new Map(orderedPrints.map((p) => [p.cardId, p])), [orderedPrints]);

  const [activeCardId, setActiveCardId] = useState(card.cardId);
  const activeCard = printById.get(activeCardId) ?? card;
  const variants = useMemo(() => availableVariants(activeCard), [activeCard]);

  const [editingEntryId, setEditingEntryId] = useState<number | null>(null);
  const [selectedVariant, setSelectedVariant] = useState<CardVariant>(variants[0] ?? 'NORMAL');
  const [selectedCondition, setSelectedCondition] = useState<CardCondition>('NM');
  const [quantity, setQuantity] = useState(1);
  const [purchaseInput, setPurchaseInput] = useState('');
  const [showManualDialog, setShowManualDialog] = useState(false);
  const [entryToDelete, setEntryToDelete] = useState<{ id: number; label: string } | null>(null);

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

  const normalEur = effectiveMarketPriceEur(activeCard, 'NORMAL', priceType);
  const { pricePln: effectivePln, isFallback } = effectiveUnitPricePlnWithFallback(
    activeCard,
    selectedVariant,
    eurPlnRate,
    orderedPrints,
    priceType
  );
  const isManual = cardHasManualPriceOverride(activeCard);
  const cmId = activeCard.cardmarketProductId;

  return (
    <aside className="pvd-inspector" aria-label="Szczegóły karty">
      <div className="pvd-inspector-header">
        <span style={{ fontSize: 13, fontWeight: 600, color: 'var(--text-secondary)' }}>Szczegóły karty</span>
        <button
          type="button"
          className="pvd-top-btn pvd-top-btn-ghost pvd-top-btn-icon"
          style={{ width: 30, height: 30, borderRadius: 8 }}
          aria-label="Zamknij panel"
          onClick={onClose}
        >
          <ClearIcon size={16} />
        </button>
      </div>

      <div className="pvd-inspector-body">
        <div style={{ display: 'flex', gap: 14, alignItems: 'flex-start' }}>
          <div style={{ width: 122, flexShrink: 0 }}>
            <CardArtwork card={activeCard} highRes />
          </div>
          <div style={{ flex: 1, minWidth: 0, display: 'flex', flexDirection: 'column', gap: 8 }}>
            <div>
              <div className="ellipsis-2" style={{ fontSize: 17, lineHeight: '21px', fontWeight: 600 }}>
                {activeCard.name}
              </div>
              <div className="ellipsis-2" style={{ fontSize: 12, color: 'var(--text-secondary)', marginTop: 2 }}>
                {activeCard.setName}
              </div>
            </div>
            <div style={{ borderRadius: 12, background: 'var(--vault-surface)', border: '1px solid rgba(255,255,255,0.06)', padding: '9px 11px', display: 'flex', flexDirection: 'column', gap: 6, fontSize: 12 }}>
              <InfoRow label="Numer" value={activeCard.displayNumber} mono />
              <div style={{ height: 1, background: 'rgba(255,255,255,0.06)' }} />
              <InfoRow label="Rzadkość" value={normalizedRarityBucket(activeCard)} />
              <div style={{ height: 1, background: 'rgba(255,255,255,0.06)' }} />
              <InfoRow label="Język" value={CARD_LANGUAGE_META[getCardLanguage(activeCard)].shortBadge} mono />
            </div>
          </div>
        </div>

        {orderedPrints.length > 1 && editingEntryId === null && (
          <div style={{ display: 'flex', flexDirection: 'column', gap: 6 }}>
            <span style={{ fontSize: 11.5, color: 'var(--text-muted)', fontWeight: 500 }}>
              Rodzaj karty ({orderedPrints.length})
            </span>
            <div className="pvd-chip-group">
              {orderedPrints.map((pc) => (
                <button
                  key={pc.cardId}
                  type="button"
                  className={`pvd-chip ${pc.cardId === activeCard.cardId ? 'active' : ''}`}
                  onClick={() => setActiveCardId(pc.cardId)}
                >
                  {printVariantLabel(pc, basePrintName)}
                </button>
              ))}
            </div>
          </div>
        )}

        {/* Pricing */}
        <div className="pvd-panel" style={{ padding: 14, gap: 10 }}>
          <div style={{ display: 'flex', justifyContent: 'space-between', alignItems: 'center' }}>
            <span style={{ fontSize: 12.5, fontWeight: 600, color: isManual ? 'var(--amber-notice)' : 'var(--text-secondary)' }}>
              {isManual ? 'Wycena (ręczna)' : isFallback ? 'Wycena (bazowa)' : 'Wycena Cardmarket'}
            </span>
            <span className="tnum" style={{ fontSize: 16, fontWeight: 700, color: effectivePln !== null ? 'var(--profit-emerald)' : 'var(--text-muted)' }}>
              {effectivePln !== null ? formatPln(effectivePln) : 'Brak ceny'}
            </span>
          </div>
          {isManual && normalEur !== null && (
            <span className="tnum" style={{ fontSize: 11.5, color: 'var(--text-muted)' }}>
              Rynkowa Cardmarket: {formatPln(normalEur * eurPlnRate)}
            </span>
          )}
          <div style={{ display: 'flex', gap: 8 }}>
            {cmId && cmId > 0 && (
              <a
                href={`https://www.cardmarket.com/en/Pokemon/Products?idProduct=${cmId}`}
                target="_blank"
                rel="noopener noreferrer"
                className="pvd-top-btn pvd-top-btn-ghost"
                style={{ flex: 1, textDecoration: 'none', fontSize: 12, height: 34 }}
              >
                Cardmarket
              </a>
            )}
            <button
              type="button"
              className="pvd-top-btn pvd-top-btn-ghost"
              style={{ flex: 1, fontSize: 12, height: 34 }}
              onClick={() => setShowManualDialog(true)}
            >
              <EditIcon size={14} />
              <span>{isManual ? 'Zmień cenę' : 'Nadpisz cenę'}</span>
            </button>
            {onEditCustom && (
              <button
                type="button"
                className="pvd-top-btn pvd-top-btn-ghost"
                style={{ fontSize: 12, height: 34 }}
                onClick={onEditCustom}
              >
                <EditIcon size={14} />
                <span>Edytuj</span>
              </button>
            )}
          </div>
        </div>

        {/* Add / Edit form */}
        <div className="pvd-panel" style={{ padding: 14, gap: 10 }}>
          <div style={{ display: 'flex', justifyContent: 'space-between', alignItems: 'center' }}>
            <span style={{ fontSize: 13, fontWeight: 600 }}>
              {editingEntryId !== null ? 'Edytuj egzemplarz' : 'Dodaj do kolekcji'}
            </span>
            {editingEntryId !== null && (
              <button
                type="button"
                style={{ fontSize: 12, color: 'var(--text-muted)' }}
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
                options={variants.map((v) => ({ value: v, label: CARD_VARIANT_META[v].labelPl }))}
                onChange={setSelectedVariant}
                trigger={(_, toggle) => (
                  <button
                    type="button"
                    onClick={toggle}
                    disabled={variants.length <= 1}
                    style={{
                      width: '100%',
                      height: 38,
                      borderRadius: 10,
                      background: 'var(--vault-surface-highest)',
                      padding: '0 11px',
                      display: 'flex',
                      alignItems: 'center',
                      justifyContent: 'space-between',
                      fontSize: 12.5,
                      fontWeight: 600,
                    }}
                  >
                    <span className="ellipsis-1">{CARD_VARIANT_META[selectedVariant].labelPl}</span>
                    {variants.length > 1 && <ExpandMoreIcon size={16} />}
                  </button>
                )}
              />
            </div>
            <div style={{ flex: 1, minWidth: 0 }}>
              <LiquidDropdownButton<CardCondition>
                align="right"
                fullWidth
                value={selectedCondition}
                options={CARD_CONDITIONS.map((c) => ({ value: c, label: `${CARD_CONDITION_META[c].label} · ${CARD_CONDITION_META[c].fullNamePl}` }))}
                onChange={setSelectedCondition}
                trigger={(_, toggle) => (
                  <button
                    type="button"
                    onClick={toggle}
                    style={{
                      width: '100%',
                      height: 38,
                      borderRadius: 10,
                      background: 'var(--vault-surface-highest)',
                      padding: '0 11px',
                      display: 'flex',
                      alignItems: 'center',
                      justifyContent: 'space-between',
                      fontSize: 12.5,
                      fontWeight: 600,
                    }}
                  >
                    <span>{CARD_CONDITION_META[selectedCondition].label}</span>
                    <ExpandMoreIcon size={16} />
                  </button>
                )}
              />
            </div>
          </div>

          <div style={{ display: 'flex', gap: 8, alignItems: 'center' }}>
            <div style={{ height: 42, borderRadius: 10, background: 'var(--vault-surface-highest)', display: 'flex', alignItems: 'center', padding: '0 2px' }}>
              <button
                type="button"
                style={{ width: 32, height: 32, borderRadius: 8, fontSize: 16, fontWeight: 700, color: quantity > 1 ? 'var(--text-primary)' : 'var(--text-muted)' }}
                onClick={() => setQuantity((q) => Math.max(1, q - 1))}
              >
                −
              </button>
              <span className="tnum" style={{ minWidth: 26, textAlign: 'center', fontSize: 14, fontWeight: 700 }}>
                {quantity}
              </span>
              <button
                type="button"
                style={{ width: 32, height: 32, borderRadius: 8, display: 'flex', alignItems: 'center', justifyContent: 'center' }}
                onClick={() => setQuantity((q) => Math.min(99, q + 1))}
              >
                <AddIcon size={15} />
              </button>
            </div>
            <div className="vault-input-wrap" style={{ flex: 1, minHeight: 42, padding: '4px 11px' }}>
              <input
                type="text"
                inputMode="decimal"
                className="vault-input tnum"
                style={{ fontSize: 13.5 }}
                placeholder="Cena zakupu (PLN)"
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
            className="pvd-top-btn pvd-top-btn-primary"
            style={{ width: '100%', height: 40 }}
            onClick={() => {
              const parsed = Math.max(0, parseFloat(purchaseInput.trim()) || 0);
              if (editingEntryId !== null) {
                onConfirmEdit(editingEntryId, selectedVariant, selectedCondition, quantity, parsed);
                onToast(`Zapisano zmiany (×${quantity})`);
                setEditingEntryId(null);
              } else {
                onConfirmAdd(activeCard, selectedVariant, selectedCondition, quantity, parsed);
                onToast(`Dodano do kolekcji (×${quantity})`);
              }
              setQuantity(1);
              setPurchaseInput('');
            }}
          >
            {editingEntryId !== null ? <EditIcon size={15} /> : <AddIcon size={16} />}
            <span>{editingEntryId !== null ? 'Zapisz zmiany' : 'Dodaj do kolekcji'}</span>
          </button>
        </div>

        {/* Owned entries */}
        {ownedGroup && ownedGroup.entries.length > 0 && (
          <div style={{ display: 'flex', flexDirection: 'column', gap: 8 }}>
            <span style={{ fontSize: 12.5, fontWeight: 600, color: 'var(--text-secondary)' }}>
              Twoje egzemplarze ({ownedGroup.totalQuantity})
            </span>
            {ownedGroup.entries.map(({ item }) => {
              const variant = parseCardVariant(item.variant);
              const printLabel =
                orderedPrints.length > 1
                  ? printVariantLabel(printById.get(item.cardId) ?? activeCard, basePrintName)
                  : null;
              const title = `${printLabel ? `${printLabel} · ` : ''}${CARD_VARIANT_META[variant].labelPl} · ${item.condition} · ×${item.quantity}`;
              const sub = `${item.purchasePricePln > 0 ? `Zakup: ${formatPln(item.purchasePricePln)} · ` : ''}${formatTimestamp(item.addedAt)}`;
              const isEd = editingEntryId === item.id;
              return (
                <div
                  key={item.id ?? `${item.cardId}_${item.addedAt}`}
                  onClick={() => {
                    if (item.id === undefined) return;
                    setEditingEntryId(item.id);
                    setActiveCardId(item.cardId);
                    setSelectedVariant(variant);
                    setSelectedCondition(parseCardCondition(item.condition));
                    setQuantity(Math.max(1, Math.min(99, item.quantity)));
                    setPurchaseInput(item.purchasePricePln > 0 ? item.purchasePricePln.toFixed(2) : '');
                  }}
                  style={{
                    borderRadius: 12,
                    padding: '10px 12px',
                    background: isEd ? 'var(--vault-surface-highest)' : 'var(--vault-surface)',
                    border: isEd ? '1px solid rgba(255,255,255,0.28)' : '1px solid rgba(255,255,255,0.06)',
                    display: 'flex',
                    alignItems: 'center',
                    gap: 10,
                    cursor: 'pointer',
                  }}
                >
                  <div style={{ flex: 1, minWidth: 0, display: 'flex', flexDirection: 'column', gap: 2 }}>
                    <span className="ellipsis-1" style={{ fontSize: 12, fontWeight: 600, color: variant === 'REVERSE_HOLO' ? 'var(--reverse-holo-violet)' : 'var(--text-primary)' }}>
                      {title}
                    </span>
                    <span className="ellipsis-1 tnum" style={{ fontSize: 11.5, color: 'var(--text-muted)' }}>
                      {sub}
                    </span>
                  </div>
                  <button
                    type="button"
                    className="entry-desktop-del"
                    aria-label="Usuń egzemplarz"
                    onClick={(e) => {
                      e.stopPropagation();
                      if (item.id !== undefined) {
                        setEntryToDelete({ id: item.id, label: title });
                      }
                    }}
                  >
                    <DeleteOutlinedIcon size={16} />
                  </button>
                </div>
              );
            })}
          </div>
        )}
      </div>

      <ManualPriceDialog
        open={showManualDialog}
        title={activeCard.name}
        currentPln={activeCard.manualPricePln}
        onDismiss={() => setShowManualDialog(false)}
        onSave={(p) => {
          onSetManualPrice(activeCard.cardId, p);
          setShowManualDialog(false);
        }}
      />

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
    </aside>
  );
};

export const DesktopSealedInspector: React.FC<{
  sealed: SealedProductEntity;
  ownedGroup: GroupedCollectionSealed | null;
  eurPlnRate: number;
  priceType: CardmarketPriceType;
  onClose: () => void;
  onConfirmAdd: (condition: CardCondition, qty: number, purchasePricePln: number) => void;
  onConfirmEdit: (entryId: number, condition: CardCondition, qty: number, purchasePricePln: number) => void;
  onSetManualPrice: (sealedId: string, pricePln: number | null) => void;
  onEditCustom?: () => void;
  onDeleteEntry: (entryId: number) => void;
  onToast: (msg: string) => void;
}> = ({
  sealed,
  ownedGroup,
  eurPlnRate,
  priceType,
  onClose,
  onConfirmAdd,
  onConfirmEdit,
  onSetManualPrice,
  onEditCustom,
  onDeleteEntry,
  onToast,
}) => {
  const [editingEntryId, setEditingEntryId] = useState<number | null>(null);
  const [selectedCondition, setSelectedCondition] = useState<CardCondition>('NM');
  const [quantity, setQuantity] = useState(1);
  const [purchaseInput, setPurchaseInput] = useState('');
  const [showManualDialog, setShowManualDialog] = useState(false);
  const [entryToDelete, setEntryToDelete] = useState<{ id: number; label: string } | null>(null);

  useEffect(() => {
    setEditingEntryId(null);
    setQuantity(1);
    setPurchaseInput('');
    setSelectedCondition('NM');
  }, [sealed.sealedId]);

  const marketEur = sealedEffectiveMarketPriceEur(sealed, priceType);
  const effectivePln = sealedEffectiveUnitPricePln(sealed, eurPlnRate, priceType);
  const isManual = sealedHasManualPriceOverride(sealed);
  const cmId = sealed.cardmarketProductId;

  return (
    <aside className="pvd-inspector" aria-label="Szczegóły produktu">
      <div className="pvd-inspector-header">
        <span style={{ fontSize: 13, fontWeight: 600, color: 'var(--text-secondary)' }}>Szczegóły produktu</span>
        <button
          type="button"
          className="pvd-top-btn pvd-top-btn-ghost pvd-top-btn-icon"
          style={{ width: 30, height: 30, borderRadius: 8 }}
          aria-label="Zamknij panel"
          onClick={onClose}
        >
          <ClearIcon size={16} />
        </button>
      </div>

      <div className="pvd-inspector-body">
        <div style={{ display: 'flex', gap: 14, alignItems: 'flex-start' }}>
          <div style={{ width: 112, flexShrink: 0 }}>
            <SealedArtwork sealed={sealed} />
          </div>
          <div style={{ flex: 1, minWidth: 0, display: 'flex', flexDirection: 'column', gap: 8 }}>
            <div>
              <div className="ellipsis-2" style={{ fontSize: 16, lineHeight: '20px', fontWeight: 600 }}>
                {sealed.name}
              </div>
              <div className="ellipsis-2" style={{ fontSize: 12, color: 'var(--text-secondary)', marginTop: 2 }}>
                {sealed.setName}
              </div>
            </div>
            <div style={{ borderRadius: 12, background: 'var(--vault-surface)', border: '1px solid rgba(255,255,255,0.06)', padding: '9px 11px', display: 'flex', flexDirection: 'column', gap: 6, fontSize: 12 }}>
              <InfoRow label="Język" value={CARD_LANGUAGE_META[getSealedLanguage(sealed)].shortBadge} mono />
            </div>
          </div>
        </div>

        <div className="pvd-panel" style={{ padding: 14, gap: 10 }}>
          <div style={{ display: 'flex', justifyContent: 'space-between', alignItems: 'center' }}>
            <span style={{ fontSize: 12.5, fontWeight: 600, color: isManual ? 'var(--amber-notice)' : 'var(--text-secondary)' }}>
              {isManual ? 'Wycena (ręczna)' : 'Wycena Cardmarket'}
            </span>
            <span className="tnum" style={{ fontSize: 16, fontWeight: 700, color: effectivePln !== null ? 'var(--profit-emerald)' : 'var(--text-muted)' }}>
              {effectivePln !== null ? formatPln(effectivePln) : 'Brak ceny'}
            </span>
          </div>
          {isManual && marketEur !== null && (
            <span className="tnum" style={{ fontSize: 11.5, color: 'var(--text-muted)' }}>
              Rynkowa Cardmarket: {formatPln(marketEur * eurPlnRate)}
            </span>
          )}
          <div style={{ display: 'flex', gap: 8 }}>
            {cmId && cmId > 0 && (
              <a
                href={`https://www.cardmarket.com/en/Pokemon/Products?idProduct=${cmId}`}
                target="_blank"
                rel="noopener noreferrer"
                className="pvd-top-btn pvd-top-btn-ghost"
                style={{ flex: 1, textDecoration: 'none', fontSize: 12, height: 34 }}
              >
                Cardmarket
              </a>
            )}
            <button
              type="button"
              className="pvd-top-btn pvd-top-btn-ghost"
              style={{ flex: 1, fontSize: 12, height: 34 }}
              onClick={() => setShowManualDialog(true)}
            >
              <EditIcon size={14} />
              <span>{isManual ? 'Zmień cenę' : 'Nadpisz cenę'}</span>
            </button>
            {onEditCustom && (
              <button
                type="button"
                className="pvd-top-btn pvd-top-btn-ghost"
                style={{ fontSize: 12, height: 34 }}
                onClick={onEditCustom}
              >
                <EditIcon size={14} />
                <span>Edytuj</span>
              </button>
            )}
          </div>
        </div>

        <div className="pvd-panel" style={{ padding: 14, gap: 10 }}>
          <div style={{ display: 'flex', justifyContent: 'space-between', alignItems: 'center' }}>
            <span style={{ fontSize: 13, fontWeight: 600 }}>
              {editingEntryId !== null ? 'Edytuj egzemplarz' : 'Dodaj do kolekcji'}
            </span>
            {editingEntryId !== null && (
              <button
                type="button"
                style={{ fontSize: 12, color: 'var(--text-muted)' }}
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

          <LiquidDropdownButton<CardCondition>
            align="left"
            fullWidth
            value={selectedCondition}
            options={CARD_CONDITIONS.map((c) => ({ value: c, label: `${CARD_CONDITION_META[c].label} · ${CARD_CONDITION_META[c].fullNamePl}` }))}
            onChange={setSelectedCondition}
            trigger={(_, toggle) => (
              <button
                type="button"
                onClick={toggle}
                style={{
                  width: '100%',
                  height: 38,
                  borderRadius: 10,
                  background: 'var(--vault-surface-highest)',
                  padding: '0 11px',
                  display: 'flex',
                  alignItems: 'center',
                  justifyContent: 'space-between',
                  fontSize: 12.5,
                  fontWeight: 600,
                }}
              >
                <span>{CARD_CONDITION_META[selectedCondition].label}</span>
                <ExpandMoreIcon size={16} />
              </button>
            )}
          />

          <div style={{ display: 'flex', gap: 8, alignItems: 'center' }}>
            <div style={{ height: 42, borderRadius: 10, background: 'var(--vault-surface-highest)', display: 'flex', alignItems: 'center', padding: '0 2px' }}>
              <button
                type="button"
                style={{ width: 32, height: 32, borderRadius: 8, fontSize: 16, fontWeight: 700, color: quantity > 1 ? 'var(--text-primary)' : 'var(--text-muted)' }}
                onClick={() => setQuantity((q) => Math.max(1, q - 1))}
              >
                −
              </button>
              <span className="tnum" style={{ minWidth: 26, textAlign: 'center', fontSize: 14, fontWeight: 700 }}>
                {quantity}
              </span>
              <button
                type="button"
                style={{ width: 32, height: 32, borderRadius: 8, display: 'flex', alignItems: 'center', justifyContent: 'center' }}
                onClick={() => setQuantity((q) => Math.min(99, q + 1))}
              >
                <AddIcon size={15} />
              </button>
            </div>
            <div className="vault-input-wrap" style={{ flex: 1, minHeight: 42, padding: '4px 11px' }}>
              <input
                type="text"
                inputMode="decimal"
                className="vault-input tnum"
                style={{ fontSize: 13.5 }}
                placeholder="Cena zakupu (PLN)"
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
            className="pvd-top-btn pvd-top-btn-primary"
            style={{ width: '100%', height: 40 }}
            onClick={() => {
              const parsed = Math.max(0, parseFloat(purchaseInput.trim()) || 0);
              if (editingEntryId !== null) {
                onConfirmEdit(editingEntryId, selectedCondition, quantity, parsed);
                onToast(`Zapisano zmiany (×${quantity})`);
                setEditingEntryId(null);
              } else {
                onConfirmAdd(selectedCondition, quantity, parsed);
                onToast(`Dodano do kolekcji (×${quantity})`);
              }
              setQuantity(1);
              setPurchaseInput('');
            }}
          >
            {editingEntryId !== null ? <EditIcon size={15} /> : <AddIcon size={16} />}
            <span>{editingEntryId !== null ? 'Zapisz zmiany' : 'Dodaj do kolekcji'}</span>
          </button>
        </div>

        {ownedGroup && ownedGroup.entries.length > 0 && (
          <div style={{ display: 'flex', flexDirection: 'column', gap: 8 }}>
            <span style={{ fontSize: 12.5, fontWeight: 600, color: 'var(--text-secondary)' }}>
              Twoje egzemplarze ({ownedGroup.totalQuantity})
            </span>
            {ownedGroup.entries.map((item) => {
              const title = `${item.condition} · ×${item.quantity}`;
              const sub = `${item.purchasePricePln > 0 ? `Zakup: ${formatPln(item.purchasePricePln)} · ` : ''}${formatTimestamp(item.addedAt)}`;
              return (
                <div
                  key={item.id ?? `${item.sealedId}_${item.addedAt}`}
                  onClick={() => {
                    if (item.id === undefined) return;
                    setEditingEntryId(item.id);
                    setSelectedCondition(parseCardCondition(item.condition));
                    setQuantity(Math.max(1, Math.min(99, item.quantity)));
                    setPurchaseInput(item.purchasePricePln > 0 ? item.purchasePricePln.toFixed(2) : '');
                  }}
                  style={{
                    borderRadius: 12,
                    padding: '10px 12px',
                    background: editingEntryId === item.id ? 'var(--vault-surface-highest)' : 'var(--vault-surface)',
                    border: '1px solid rgba(255,255,255,0.06)',
                    display: 'flex',
                    alignItems: 'center',
                    gap: 10,
                    cursor: 'pointer',
                  }}
                >
                  <div style={{ flex: 1, minWidth: 0, display: 'flex', flexDirection: 'column', gap: 2 }}>
                    <span className="ellipsis-1 tnum" style={{ fontSize: 12, fontWeight: 600 }}>
                      {title}
                    </span>
                    <span className="ellipsis-1 tnum" style={{ fontSize: 11.5, color: 'var(--text-muted)' }}>
                      {sub}
                    </span>
                  </div>
                  <button
                    type="button"
                    className="entry-desktop-del"
                    aria-label="Usuń egzemplarz"
                    onClick={(e) => {
                      e.stopPropagation();
                      if (item.id !== undefined) setEntryToDelete({ id: item.id, label: title });
                    }}
                  >
                    <DeleteOutlinedIcon size={16} />
                  </button>
                </div>
              );
            })}
          </div>
        )}
      </div>

      <ManualPriceDialog
        open={showManualDialog}
        title={sealed.name}
        currentPln={sealed.manualPricePln}
        onDismiss={() => setShowManualDialog(false)}
        onSave={(p) => {
          onSetManualPrice(sealed.sealedId, p);
          setShowManualDialog(false);
        }}
      />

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
    </aside>
  );
};

const InfoRow: React.FC<{ label: string; value: string; mono?: boolean }> = ({ label, value, mono }) => (
  <div style={{ display: 'flex', justifyContent: 'space-between', alignItems: 'center', gap: 8 }}>
    <span style={{ color: 'var(--text-muted)' }}>{label}</span>
    <span className={mono ? 'tnum ellipsis-1' : 'ellipsis-1'} style={{ fontWeight: 600, color: 'var(--text-primary)' }}>
      {value}
    </span>
  </div>
);
