import { useEffect, useMemo, useState } from 'preact/hooks';
import {
  addCardToCollection,
  addSealedToCollection,
  CARD_CONDITIONS,
  CARD_VARIANTS,
  deleteCollectionEntry,
  deleteSealedCollectionEntry,
  effectiveUnitPricePlnWithFallback,
  formatPln,
  getSiblingPrintVariants,
  isCustomCard,
  isCustomSealed,
  languageBadgeLabel,
  parseCardmarketPriceType,
  printVariantLabel,
  sealedEffectiveUnitPricePln,
  setManualCardPricePln,
  setManualSealedPricePln,
  updateCollectionEntry,
  updateSealedCollectionEntry,
  useGroupedCollection,
  useGroupedSealedCollection,
  useVaultPrefs,
  type CardCatalogEntity,
  type CardCondition,
  type CardVariant,
  type SealedProductEntity,
} from '../../core';
import { CloseIcon, EditIcon, ExternalLinkIcon, MinusIcon, PlusIcon, TrashIcon } from './Icons';
import { MediaImage } from './MediaImage';
import { useBodyScrollLock } from '../hooks/useBodyScrollLock';

export type DetailTarget =
  | { kind: 'card'; card: CardCatalogEntity }
  | { kind: 'sealed'; sealed: SealedProductEntity };

interface CardDetailSheetProps {
  target: DetailTarget | null;
  onClose: () => void;
  onEditCustomCard?: (card: CardCatalogEntity) => void;
  onEditCustomSealed?: (sealed: SealedProductEntity) => void;
  onToast: (msg: string) => void;
}

const VARIANT_LABELS: Record<CardVariant, string> = {
  NORMAL: 'Normal',
  HOLO: 'Holo',
  REVERSE_HOLO: 'Reverse',
  FIRST_EDITION: '1st Ed',
};

export function CardDetailSheet({
  target,
  onClose,
  onEditCustomCard,
  onEditCustomSealed,
  onToast,
}: CardDetailSheetProps) {
  const [closing, setClosing] = useState(false);
  const prefs = useVaultPrefs();
  const priceType = parseCardmarketPriceType(prefs.priceMetricMode);

  const groupedCards = useGroupedCollection();
  const groupedSealed = useGroupedSealedCollection();

  const [siblings, setSiblings] = useState<CardCatalogEntity[]>([]);
  const [selectedCardId, setSelectedCardId] = useState<string | null>(null);

  const [variant, setVariant] = useState<CardVariant>('NORMAL');
  const [condition, setCondition] = useState<CardCondition>('NM');
  const [quantity, setQuantity] = useState(1);
  const [purchaseInput, setPurchaseInput] = useState('');
  const [editingEntryId, setEditingEntryId] = useState<number | null>(null);
  const [showOverride, setShowOverride] = useState(false);
  const [overrideInput, setOverrideInput] = useState('');
  const [busy, setBusy] = useState(false);

  // Lock background scroll completely while card/product popup is open (mobile & desktop)
  useBodyScrollLock(target != null);

  const handleClose = () => {
    setClosing(true);
    setTimeout(() => {
      setClosing(false);
      onClose();
    }, 170);
  };

  useEffect(() => {
    if (!target) return;
    setClosing(false);
    setEditingEntryId(null);
    setQuantity(1);
    setPurchaseInput('');
    setShowOverride(false);
    setCondition('NM');

    if (target.kind === 'card') {
      const c = target.card;
      setSelectedCardId(c.cardId);
      setOverrideInput(c.manualPricePln != null && c.manualPricePln > 0 ? String(c.manualPricePln) : '');
      const initialVariant: CardVariant = c.hasNormal
        ? 'NORMAL'
        : c.hasHolo
          ? 'HOLO'
          : c.hasReverse
            ? 'REVERSE_HOLO'
            : 'FIRST_EDITION';
      setVariant(initialVariant);
      getSiblingPrintVariants(c).then(setSiblings).catch(() => setSiblings([c]));
    } else {
      setSiblings([]);
      setSelectedCardId(null);
      const s = target.sealed;
      setOverrideInput(s.manualPricePln != null && s.manualPricePln > 0 ? String(s.manualPricePln) : '');
    }
  }, [target]);

  const activeCard = useMemo(() => {
    if (!target || target.kind !== 'card') return null;
    if (!selectedCardId || siblings.length === 0) return target.card;
    return siblings.find((s) => s.cardId === selectedCardId) ?? target.card;
  }, [target, siblings, selectedCardId]);

  const ownedCardEntries = useMemo(() => {
    if (!activeCard || !groupedCards) return [];
    return groupedCards.find((g) => g.card.cardId === activeCard.cardId)?.entries ?? [];
  }, [activeCard, groupedCards]);

  const ownedSealedEntries = useMemo(() => {
    if (!target || target.kind !== 'sealed' || !groupedSealed) return [];
    return groupedSealed.find((g) => g.sealed.sealedId === target.sealed.sealedId)?.entries ?? [];
  }, [target, groupedSealed]);

  if (!target) return null;

  const isCard = target.kind === 'card';
  const card = activeCard;
  const sealed = target.kind === 'sealed' ? target.sealed : null;
  const isCustom = isCard && card ? isCustomCard(card) : sealed ? isCustomSealed(sealed) : false;

  const langBadge = isCard && card ? languageBadgeLabel(card) : sealed ? languageBadgeLabel(sealed) : null;
  const cmId = isCard ? card?.cardmarketProductId : sealed?.cardmarketProductId;
  const isManualOverride =
    isCard && card
      ? card.manualPricePln != null && card.manualPricePln > 0
      : sealed
        ? sealed.manualPricePln != null && sealed.manualPricePln > 0
        : false;

  const priceInfo =
    isCard && card
      ? effectiveUnitPricePlnWithFallback(card, variant, prefs.eurPlnRate, siblings, priceType)
      : sealed
        ? { price: sealedEffectiveUnitPricePln(sealed, prefs.eurPlnRate, priceType), isFallback: false }
        : { price: null, isFallback: false };

  const availableVariants: CardVariant[] = card
    ? CARD_VARIANTS.filter((v) => {
        if (v === 'NORMAL') return card.hasNormal || (!card.hasHolo && !card.hasReverse && !card.hasFirstEdition);
        if (v === 'HOLO') return card.hasHolo;
        if (v === 'REVERSE_HOLO') return card.hasReverse;
        return card.hasFirstEdition;
      })
    : [];

  const resetForm = () => {
    setEditingEntryId(null);
    setQuantity(1);
    setPurchaseInput('');
    setCondition('NM');
  };

  const handleSave = async () => {
    if (busy) return;
    setBusy(true);
    try {
      const parsedPrice = parseFloat(purchaseInput.replace(',', '.'));
      const purchasePrice = Number.isFinite(parsedPrice) && parsedPrice >= 0 ? parsedPrice : 0;

      if (editingEntryId != null) {
        if (isCard) {
          await updateCollectionEntry(editingEntryId, variant, condition, quantity, purchasePrice);
        } else {
          await updateSealedCollectionEntry(editingEntryId, condition, quantity, purchasePrice);
        }
        onToast('Zapisano zmiany');
        resetForm();
      } else {
        if (isCard && card) {
          await addCardToCollection(card, variant, condition, quantity, purchasePrice);
        } else if (sealed) {
          await addSealedToCollection(sealed, condition, quantity, purchasePrice);
        }
        onToast('Dodano do kolekcji');
        resetForm();
      }
    } finally {
      setBusy(false);
    }
  };

  const handleApplyOverride = async (val: number | null) => {
    if (isCard && card) {
      await setManualCardPricePln(card.cardId, val);
    } else if (sealed) {
      await setManualSealedPricePln(sealed.sealedId, val);
    }
    setShowOverride(false);
    onToast(val == null ? 'Usunięto nadpisanie' : 'Zapisano cenę');
  };

  const openCardmarket = () => {
    if (!cmId) return;
    window.open(`https://www.cardmarket.com/en/Pokemon/Products?idProduct=${cmId}`, '_blank', 'noopener,noreferrer');
  };

  return (
    <div
      className={`sheet-backdrop${closing ? ' sheet-backdrop--closing' : ''}`}
      onClick={(e) => {
        if (e.target === e.currentTarget) handleClose();
      }}
    >
      <div className={`sheet-panel${closing ? ' sheet-panel--closing' : ''}`} style={{ overscrollBehavior: 'contain' }}>
        <div className="sheet-handle" />
        <button
          type="button"
          className="icon-btn round card-detail-close"
          onClick={handleClose}
          aria-label="Zamknij"
        >
          <CloseIcon size={17} />
        </button>

        <div className="card-detail-grid">
          <div
            className={`card-detail-media${isCard ? ' card-detail-media--card' : ' item-thumb--sealed'}`}
            style={{
              aspectRatio: isCard ? '63 / 88' : '1 / 1',
              borderRadius: isCard ? '4.8% / 3.4%' : '12px',
              background: isCard ? 'transparent' : '#ffffff',
              padding: isCard ? '0' : '10px',
              border: isCard ? 'none' : '1px solid var(--border-strong)',
              overflow: 'hidden',
              display: 'flex',
              alignItems: 'center',
              justifyContent: 'center',
            }}
          >
            <MediaImage
              path={isCard ? card?.imageUrl : sealed?.imageUrl}
              alt={isCard ? (card?.name ?? '') : (sealed?.name ?? '')}
              eager
            />
          </div>

          <div className="card-detail-header">
            <h2 className="card-detail-title">
              {isCard ? card?.name : sealed?.name}
            </h2>

            <div style={{ fontSize: '13px', color: 'var(--text-secondary)', marginTop: '4px' }}>
              {isCard ? card?.setName : sealed?.setName}
            </div>

            <div style={{ display: 'flex', flexWrap: 'wrap', gap: '6px', marginTop: '8px', alignItems: 'center' }}>
              {langBadge && (
                <span className="pill-btn" style={{ height: 24, padding: '0 8px', fontSize: 11 }}>
                  {langBadge}
                </span>
              )}
              {isCard && card?.rarity && (
                <span className="pill-btn" style={{ height: 24, padding: '0 8px', fontSize: 11 }}>
                  {card.rarity}
                </span>
              )}
              {/* Hide CUSTOM set code on custom products */}
              {!isCard && sealed && !isCustom && sealed.setCode && sealed.setCode.toUpperCase() !== 'CUSTOM' && (
                <span className="pill-btn" style={{ height: 24, padding: '0 8px', fontSize: 11 }}>
                  {sealed.setCode}
                </span>
              )}
            </div>
          </div>

          <div className="card-detail-body">

        {/* Printings switcher (if multiple prints exist) */}
        {isCard && siblings.length > 1 && (
          <div style={{ marginBottom: '10px' }}>
            <div className="field-label">Wariant druku</div>
            <div className="chip-wrap">
              {siblings.map((sib) => (
                <button
                  key={sib.cardId}
                  type="button"
                  className={`option-chip${sib.cardId === activeCard?.cardId ? ' active' : ''}`}
                  style={{ height: 32, fontSize: 12 }}
                  onClick={() => setSelectedCardId(sib.cardId)}
                >
                  {printVariantLabel(sib, siblings[0]?.name)}
                </button>
              ))}
            </div>
          </div>
        )}

        {/* Pricing Card (neutral VaultBorder — no amber/white border; single configured price, no Trend/Avg/Low) */}
        <div className="vault-card" style={{ padding: '12px', marginBottom: '10px' }}>
          <div style={{ display: 'flex', justifyContent: 'space-between', alignItems: 'center', marginBottom: '10px' }}>
            <span style={{ fontSize: '13px', fontWeight: 600, color: isManualOverride ? 'var(--amber)' : 'var(--text-secondary)' }}>
              {isManualOverride ? 'Wycena (ręczna)' : priceInfo.isFallback ? 'Wycena (z wersji podstawowej)' : 'Rynkowa Cardmarket'}
            </span>
            <span
              className="tabular"
              style={{
                fontSize: '16px',
                fontWeight: 700,
                color: priceInfo.price != null ? 'var(--green)' : 'var(--text-muted)',
              }}
            >
              {priceInfo.price != null ? formatPln(priceInfo.price) : 'Brak ceny'}
            </span>
          </div>

          {/* Single-row action buttons: Cardmarket / Override price / Edit custom data */}
          <div style={{ display: 'flex', gap: '8px' }}>
            {cmId != null && cmId > 0 && (
              <button
                type="button"
                className="pill-btn outline"
                style={{ flex: 1, height: 36, fontSize: 12, padding: '0 8px', borderColor: 'var(--border)', color: 'var(--text-primary)' }}
                onClick={openCardmarket}
              >
                <ExternalLinkIcon size={13} />
                <span>Cardmarket</span>
              </button>
            )}
            <button
              type="button"
              className="pill-btn outline"
              style={{ flex: 1, height: 36, fontSize: 12, padding: '0 8px', borderColor: 'var(--border)', color: 'var(--text-primary)' }}
              onClick={() => setShowOverride(true)}
            >
              <EditIcon size={13} />
              <span>{isManualOverride ? 'Zmień cenę' : 'Nadpisz cenę'}</span>
            </button>
            {isCustom && (
              <button
                type="button"
                className="pill-btn outline"
                style={{ flex: 1, height: 36, fontSize: 12, padding: '0 8px', borderColor: 'var(--border)', color: 'var(--text-primary)' }}
                onClick={() => {
                  if (isCard && card && onEditCustomCard) {
                    onClose();
                    onEditCustomCard(card);
                  } else if (sealed && onEditCustomSealed) {
                    onClose();
                    onEditCustomSealed(sealed);
                  }
                }}
              >
                <EditIcon size={13} />
                <span>Edytuj dane</span>
              </button>
            )}
          </div>
        </div>

        {/* Inline Add / Edit Form (consistent spacing in both states) */}
        <div
          className="vault-card"
          style={{
            padding: '12px',
            marginBottom: '10px',
            borderColor: editingEntryId != null ? 'rgba(250, 250, 250, 0.55)' : 'var(--border)',
            display: 'flex',
            flexDirection: 'column',
            gap: '10px',
          }}
        >
          <div style={{ display: 'flex', justifyContent: 'space-between', alignItems: 'center', height: '24px' }}>
            <span style={{ fontSize: '13px', fontWeight: 600, color: editingEntryId != null ? 'var(--cyan)' : 'var(--text-primary)' }}>
              {editingEntryId != null ? (isCard ? 'Edytuj egzemplarz' : 'Edytuj produkt') : 'Dodaj do kolekcji'}
            </span>
            {editingEntryId != null && (
              <button
                type="button"
                style={{ fontSize: '12px', color: 'var(--text-muted)', padding: '2px 6px' }}
                onClick={resetForm}
              >
                Anuluj
              </button>
            )}
          </div>

          {isCard && availableVariants.length > 0 && (
            <div style={{ display: 'flex', gap: '6px', flexWrap: 'wrap' }}>
              {availableVariants.map((v) => (
                <button
                  key={v}
                  type="button"
                  className={`option-chip${variant === v ? ' active' : ''}`}
                  style={{ flex: 1, minWidth: '72px', height: 34, fontSize: 12 }}
                  onClick={() => setVariant(v)}
                >
                  {VARIANT_LABELS[v]}
                </button>
              ))}
            </div>
          )}

          <div style={{ display: 'flex', gap: '6px' }}>
            {CARD_CONDITIONS.map((c) => (
              <button
                key={c}
                type="button"
                className={`option-chip${condition === c ? ' active' : ''}`}
                style={{ flex: 1, height: 34, padding: 0, fontSize: 12 }}
                onClick={() => setCondition(c)}
              >
                {c}
              </button>
            ))}
          </div>

          <div style={{ display: 'grid', gridTemplateColumns: '1fr 1fr', gap: '10px', alignItems: 'end' }}>
            <div>
              <label className="field-label">Ilość</label>
              <div
                style={{
                  display: 'flex',
                  alignItems: 'center',
                  justifyContent: 'space-between',
                  height: '44px',
                  borderRadius: '12px',
                  border: '1px solid var(--border)',
                  background: 'rgba(255,255,255,0.05)',
                  padding: '0 4px',
                }}
              >
                <button
                  type="button"
                  style={{ width: 34, height: 34, display: 'inline-flex', alignItems: 'center', justifyContent: 'center' }}
                  onClick={() => setQuantity((q) => Math.max(1, q - 1))}
                  aria-label="Mniej"
                >
                  <MinusIcon size={16} />
                </button>
                <span className="tabular" style={{ fontSize: '15px', fontWeight: 700 }}>{quantity}</span>
                <button
                  type="button"
                  style={{ width: 34, height: 34, display: 'inline-flex', alignItems: 'center', justifyContent: 'center' }}
                  onClick={() => setQuantity((q) => q + 1)}
                  aria-label="Więcej"
                >
                  <PlusIcon size={16} />
                </button>
              </div>
            </div>

            <div>
              <label className="field-label">Zakup</label>
              <input
                type="text"
                inputMode="decimal"
                className="vault-input"
                style={{ height: '44px' }}
                value={purchaseInput}
                onInput={(e) => setPurchaseInput((e.target as HTMLInputElement).value.replace(/[^0-9.,]/g, ''))}
                placeholder="0.00"
              />
            </div>
          </div>

          <button
            type="button"
            className="pill-btn solid-white"
            style={{ width: '100%', height: '46px', borderRadius: '10px', fontSize: '14px' }}
            disabled={busy}
            onClick={handleSave}
          >
            {editingEntryId != null ? <EditIcon size={16} /> : <PlusIcon size={16} />}
            <span>{editingEntryId != null ? 'Zapisz zmiany' : 'Dodaj do kolekcji'}</span>
          </button>
        </div>

        {/* Owned entries list */}
        {(ownedCardEntries.length > 0 || ownedSealedEntries.length > 0) && (
          <div className="vault-card" style={{ padding: '12px' }}>
            <div className="field-label" style={{ marginBottom: '8px' }}>Twoje egzemplarze</div>
            <div style={{ display: 'flex', flexDirection: 'column', gap: '8px' }}>
              {isCard
                ? ownedCardEntries.map(({ item }) => (
                    <div
                      key={item.id}
                      style={{
                        display: 'flex',
                        alignItems: 'center',
                        justifyContent: 'space-between',
                        gap: '8px',
                        padding: '8px 10px',
                        borderRadius: '10px',
                        border: '1px solid var(--border)',
                        background: 'rgba(255,255,255,0.04)',
                      }}
                    >
                      <div style={{ minWidth: 0 }}>
                        <div style={{ fontSize: '13px', fontWeight: 600 }}>
                          {VARIANT_LABELS[(item.variant as CardVariant) || 'NORMAL']} · {item.condition} · ×{item.quantity}
                        </div>
                        {item.purchasePricePln > 0 && (
                          <div className="tabular" style={{ fontSize: '11px', color: 'var(--text-muted)' }}>
                            Zakup: {formatPln(item.purchasePricePln)}
                          </div>
                        )}
                      </div>
                      <div style={{ display: 'flex', alignItems: 'center', gap: '4px' }}>
                        <button
                          type="button"
                          className="pill-btn outline"
                          style={{ height: 30, padding: '0 10px', fontSize: 12, borderColor: 'var(--border)' }}
                          onClick={() => {
                            if (item.id == null) return;
                            setEditingEntryId(item.id);
                            setVariant((item.variant as CardVariant) || 'NORMAL');
                            setCondition((item.condition as CardCondition) || 'NM');
                            setQuantity(item.quantity);
                            setPurchaseInput(item.purchasePricePln > 0 ? String(item.purchasePricePln) : '');
                          }}
                        >
                          Edytuj
                        </button>
                        <button
                          type="button"
                          aria-label="Usuń wpis"
                          style={{ width: 32, height: 32, display: 'inline-flex', alignItems: 'center', justifyContent: 'center', color: 'var(--red)' }}
                          onClick={async () => {
                            if (item.id != null) await deleteCollectionEntry(item.id);
                          }}
                        >
                          <TrashIcon size={18} />
                        </button>
                      </div>
                    </div>
                  ))
                : ownedSealedEntries.map((item) => (
                    <div
                      key={item.id}
                      style={{
                        display: 'flex',
                        alignItems: 'center',
                        justifyContent: 'space-between',
                        gap: '8px',
                        padding: '8px 10px',
                        borderRadius: '10px',
                        border: '1px solid var(--border)',
                        background: 'rgba(255,255,255,0.04)',
                      }}
                    >
                      <div style={{ minWidth: 0 }}>
                        <div style={{ fontSize: '13px', fontWeight: 600 }}>
                          {item.condition} · ×{item.quantity}
                        </div>
                        {item.purchasePricePln > 0 && (
                          <div className="tabular" style={{ fontSize: '11px', color: 'var(--text-muted)' }}>
                            Zakup: {formatPln(item.purchasePricePln)}
                          </div>
                        )}
                      </div>
                      <div style={{ display: 'flex', alignItems: 'center', gap: '4px' }}>
                        <button
                          type="button"
                          className="pill-btn outline"
                          style={{ height: 30, padding: '0 10px', fontSize: 12, borderColor: 'var(--border)' }}
                          onClick={() => {
                            if (item.id == null) return;
                            setEditingEntryId(item.id);
                            setCondition((item.condition as CardCondition) || 'NM');
                            setQuantity(item.quantity);
                            setPurchaseInput(item.purchasePricePln > 0 ? String(item.purchasePricePln) : '');
                          }}
                        >
                          Edytuj
                        </button>
                        <button
                          type="button"
                          aria-label="Usuń wpis"
                          style={{ width: 32, height: 32, display: 'inline-flex', alignItems: 'center', justifyContent: 'center', color: 'var(--red)' }}
                          onClick={async () => {
                            if (item.id != null) await deleteSealedCollectionEntry(item.id);
                          }}
                        >
                          <TrashIcon size={18} />
                        </button>
                      </div>
                    </div>
                  ))}
            </div>
          </div>
        )}
          </div>
        </div>
      </div>

      {/* Manual Price Override Dialog (VaultSurface gray) */}
      {showOverride && (
        <div className="dialog-backdrop" onClick={() => setShowOverride(false)}>
          <div className="dialog-box" onClick={(e) => e.stopPropagation()}>
            <h3 style={{ margin: '0 0 8px', fontSize: '18px' }}>Nadpisz cenę</h3>
            <p style={{ margin: '0 0 12px', fontSize: '13px', color: 'var(--text-secondary)' }}>
              Wpisz własną cenę w złotówkach, aby zastąpić wycenę rynkową.
            </p>
            <input
              type="text"
              inputMode="decimal"
              className="vault-input"
              value={overrideInput}
              onInput={(e) => setOverrideInput((e.target as HTMLInputElement).value.replace(/[^0-9.,]/g, ''))}
              placeholder="0.00"
              style={{ marginBottom: '16px' }}
            />
            <div style={{ display: 'flex', gap: '8px', justifyContent: 'flex-end', flexWrap: 'wrap' }}>
              {isManualOverride && (
                <button
                  type="button"
                  className="pill-btn danger"
                  onClick={() => handleApplyOverride(null)}
                >
                  Usuń nadpisanie
                </button>
              )}
              <button
                type="button"
                className="pill-btn outline"
                style={{ borderColor: 'transparent', color: 'var(--text-secondary)' }}
                onClick={() => setShowOverride(false)}
              >
                Anuluj
              </button>
              <button
                type="button"
                className="pill-btn cyan"
                onClick={() => {
                  const raw = overrideInput.trim().replace(',', '.');
                  const parsed = parseFloat(raw);
                  handleApplyOverride(raw && Number.isFinite(parsed) && parsed > 0 ? parsed : null);
                }}
              >
                Zapisz
              </button>
            </div>
          </div>
        </div>
      )}
    </div>
  );
}
