import { useEffect, useMemo, useState } from 'preact/hooks';
import {
  addCardToCollection,
  addSealedToCollection,
  CARD_CONDITIONS,
  CARD_VARIANTS,
  deleteCollectionEntry,
  deleteSealedCollectionEntry,
  effectiveUnitPricePln,
  effectiveUnitPricePlnWithFallback,
  formatPln,
  getSiblingPrintVariants,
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
import { CloseIcon, ExternalLinkIcon, MinusIcon, PlusIcon, TrashIcon } from './Icons';
import { MediaImage } from './MediaImage';

export type DetailTarget =
  | { kind: 'card'; card: CardCatalogEntity }
  | { kind: 'sealed'; sealed: SealedProductEntity };

interface CardDetailSheetProps {
  target: DetailTarget | null;
  onClose: () => void;
  onToast: (msg: string) => void;
}

const CONDITION_LABELS: Record<CardCondition, string> = {
  NM: 'NM',
  LP: 'LP',
  MP: 'MP',
  HP: 'HP',
  DMG: 'DMG',
};

const VARIANT_LABELS: Record<CardVariant, string> = {
  NORMAL: 'Podstawowa',
  HOLO: 'Holo',
  REVERSE_HOLO: 'Reverse',
  FIRST_EDITION: '1st Ed',
};

export function CardDetailSheet({ target, onClose, onToast }: CardDetailSheetProps) {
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
  const [showOverride, setShowOverride] = useState(false);
  const [overrideInput, setOverrideInput] = useState('');
  const [busy, setBusy] = useState(false);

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

  const langBadge = isCard && card ? languageBadgeLabel(card) : sealed ? languageBadgeLabel(sealed) : null;
  const cmId = isCard ? card?.cardmarketProductId : sealed?.cardmarketProductId;

  const priceInfo = isCard && card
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

  const handleSave = async () => {
    if (busy) return;
    setBusy(true);
    try {
      const parsedPrice = parseFloat(purchaseInput.replace(',', '.'));
      const purchasePrice = Number.isFinite(parsedPrice) && parsedPrice >= 0 ? parsedPrice : 0;
      if (isCard && card) {
        await addCardToCollection(card, variant, condition, quantity, purchasePrice);
      } else if (sealed) {
        await addSealedToCollection(sealed, condition, quantity, purchasePrice);
      }
      onToast('Dodano do kolekcji');
      setQuantity(1);
      setPurchaseInput('');
    } finally {
      setBusy(false);
    }
  };

  const handleApplyOverride = async () => {
    const raw = overrideInput.trim().replace(',', '.');
    const val = raw === '' ? null : parseFloat(raw);
    if (raw !== '' && (!Number.isFinite(val) || (val ?? 0) <= 0)) {
      onToast('Podaj poprawną cenę');
      return;
    }
    if (isCard && card) {
      await setManualCardPricePln(card.cardId, val);
    } else if (sealed) {
      await setManualSealedPricePln(sealed.sealedId, val);
    }
    setShowOverride(false);
    onToast(val == null ? 'Usunięto ręczną cenę' : 'Zapisano cenę ręczną');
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
      <div className={`sheet-panel${closing ? ' sheet-panel--closing' : ''}`}>
        <div className="sheet-handle" />

        {/* Top header */}
        <div style={{ display: 'flex', gap: '12px', alignItems: 'flex-start', marginBottom: '14px' }}>
          <div
            style={{
              width: '84px',
              aspectRatio: isCard ? '63 / 88' : '1 / 1',
              borderRadius: '10px',
              background: '#0b0d12',
              border: '1px solid var(--border)',
              overflow: 'hidden',
              flexShrink: 0,
            }}
          >
            <MediaImage
              path={isCard ? card?.imageUrl : sealed?.imageUrl}
              alt={isCard ? (card?.name ?? '') : (sealed?.name ?? '')}
            />
          </div>

          <div style={{ flex: 1, minWidth: 0 }}>
            <div style={{ display: 'flex', alignItems: 'flex-start', justifyContent: 'space-between', gap: '8px' }}>
              <h2 style={{ margin: 0, fontSize: '18px', fontWeight: 700, lineHeight: 1.25 }}>
                {isCard ? card?.name : sealed?.name}
              </h2>
              <button type="button" className="icon-btn" style={{ width: 34, height: 34 }} onClick={handleClose} aria-label="Zamknij">
                <CloseIcon size={17} />
              </button>
            </div>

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
              <span className="tabular" style={{ fontSize: '15px', fontWeight: 700, color: priceInfo.price != null ? 'var(--green)' : 'var(--text-muted)' }}>
                {priceInfo.price != null ? formatPln(priceInfo.price) : 'Brak ceny'}
              </span>
            </div>
          </div>
        </div>

        {/* Print siblings (e.g. Reverse / Pokeball / Staff) */}
        {isCard && siblings.length > 1 && (
          <div className="vault-card" style={{ marginBottom: '10px' }}>
            <div className="filter-section-label">Wariant wydruku</div>
            <div className="chip-wrap">
              {siblings.map((sib) => (
                <button
                  key={sib.cardId}
                  type="button"
                  className={`pill-btn${sib.cardId === card?.cardId ? ' active' : ''}`}
                  onClick={() => setSelectedCardId(sib.cardId)}
                >
                  {printVariantLabel(sib, card?.name)}
                </button>
              ))}
            </div>
          </div>
        )}

        {/* Finish variant (cards only) */}
        {isCard && availableVariants.length > 0 && (
          <div className="vault-card" style={{ marginBottom: '10px' }}>
            <div className="filter-section-label">Wykończenie</div>
            <div className="chip-wrap">
              {availableVariants.map((v) => (
                <button
                  key={v}
                  type="button"
                  className={`pill-btn${variant === v ? ' active' : ''}`}
                  onClick={() => setVariant(v)}
                >
                  {VARIANT_LABELS[v]}
                </button>
              ))}
            </div>
          </div>
        )}

        {/* Condition */}
        <div className="vault-card" style={{ marginBottom: '10px' }}>
          <div className="filter-section-label">Stan</div>
          <div className="chip-wrap">
            {CARD_CONDITIONS.map((c) => (
              <button
                key={c}
                type="button"
                className={`pill-btn${condition === c ? ' active' : ''}`}
                onClick={() => setCondition(c)}
              >
                {CONDITION_LABELS[c]}
              </button>
            ))}
          </div>
        </div>

        {/* Quantity + Purchase price + Zapisz */}
        <div className="vault-card" style={{ marginBottom: '10px' }}>
          <div style={{ display: 'flex', gap: '8px', alignItems: 'center', marginBottom: '10px' }}>
            <div
              style={{
                display: 'flex',
                alignItems: 'center',
                height: '42px',
                borderRadius: '10px',
                border: '1px solid var(--border-strong)',
                background: 'transparent',
                overflow: 'hidden',
              }}
            >
              <button
                type="button"
                style={{ width: 38, height: '100%', display: 'flex', alignItems: 'center', justifyContent: 'center' }}
                onClick={() => setQuantity((q) => Math.max(1, q - 1))}
                aria-label="Zmniejsz ilość"
              >
                <MinusIcon size={16} />
              </button>
              <span className="tabular" style={{ minWidth: 28, textAlign: 'center', fontWeight: 700, fontSize: 15 }}>
                {quantity}
              </span>
              <button
                type="button"
                style={{ width: 38, height: '100%', display: 'flex', alignItems: 'center', justifyContent: 'center' }}
                onClick={() => setQuantity((q) => q + 1)}
                aria-label="Zwiększ ilość"
              >
                <PlusIcon size={16} />
              </button>
            </div>

            <input
              type="text"
              inputMode="decimal"
              value={purchaseInput}
              onInput={(e) => setPurchaseInput((e.target as HTMLInputElement).value)}
              placeholder="Zakup"
              style={{
                flex: 1,
                minWidth: 0,
                height: '42px',
                borderRadius: '10px',
                border: '1px solid var(--border-strong)',
                background: 'transparent',
                padding: '0 12px',
                fontSize: '14px',
              }}
            />

            <button
              type="button"
              className="pill-btn tonal"
              style={{ height: '42px', padding: '0 18px' }}
              disabled={busy}
              onClick={handleSave}
            >
              Zapisz
            </button>
          </div>

          <div style={{ display: 'flex', gap: '8px' }}>
            <button
              type="button"
              className="pill-btn"
              style={{ flex: 1, background: 'transparent', borderColor: 'var(--border-strong)' }}
              onClick={() => setShowOverride((s) => !s)}
            >
              Nadpisz cenę
            </button>
            {cmId != null && (
              <button
                type="button"
                className="pill-btn"
                style={{ flex: 1, background: 'transparent', borderColor: 'var(--border-strong)' }}
                onClick={openCardmarket}
              >
                <ExternalLinkIcon size={14} />
                <span>Sprawdź na Cardmarket</span>
              </button>
            )}
          </div>

          {showOverride && (
            <div style={{ display: 'flex', gap: '8px', marginTop: '10px' }}>
              <input
                type="text"
                inputMode="decimal"
                value={overrideInput}
                onInput={(e) => setOverrideInput((e.target as HTMLInputElement).value)}
                placeholder="Własna cena"
                style={{
                  flex: 1,
                  minWidth: 0,
                  height: '40px',
                  borderRadius: '10px',
                  border: '1px solid var(--border-strong)',
                  background: 'transparent',
                  padding: '0 12px',
                  fontSize: '14px',
                }}
              />
              <button type="button" className="pill-btn tonal" style={{ height: '40px' }} onClick={handleApplyOverride}>
                Ustaw
              </button>
            </div>
          )}
        </div>

        {/* Owned entries */}
        {isCard && ownedCardEntries.length > 0 && (
          <div className="vault-card">
            <div className="filter-section-label">W Twojej kolekcji</div>
            <div style={{ display: 'flex', flexDirection: 'column', gap: '8px' }}>
              {ownedCardEntries.map((entry) => {
                const entryId = entry.item.id;
                const entryVar = (entry.item.variant as CardVariant) || 'NORMAL';
                const entryCond = (entry.item.condition as CardCondition) || 'NM';
                return (
                <div
                  key={entryId}
                  style={{
                    display: 'flex',
                    alignItems: 'center',
                    justifyContent: 'space-between',
                    gap: '8px',
                    padding: '8px 10px',
                    borderRadius: '10px',
                    border: '1px solid var(--border)',
                  }}
                >
                  <div>
                    <div style={{ fontSize: '13px', fontWeight: 600 }}>
                      {VARIANT_LABELS[entryVar] ?? entryVar} · {entryCond}
                    </div>
                    <div className="tabular" style={{ fontSize: '11px', color: 'var(--text-muted)' }}>
                      Ilość: {entry.item.quantity} · Zakup: {formatPln(entry.item.purchasePricePln)}
                    </div>
                  </div>
                  <div style={{ display: 'flex', alignItems: 'center', gap: '6px' }}>
                    <button
                      type="button"
                      className="icon-btn"
                      style={{ width: 32, height: 32 }}
                      onClick={() => {
                        if (entryId == null) return;
                        if (entry.item.quantity <= 1) {
                          deleteCollectionEntry(entryId);
                        } else {
                          updateCollectionEntry(entryId, entryVar, entryCond, entry.item.quantity - 1, entry.item.purchasePricePln);
                        }
                      }}
                      aria-label="Odejmij"
                    >
                      <MinusIcon size={14} />
                    </button>
                    <button
                      type="button"
                      className="icon-btn"
                      style={{ width: 32, height: 32 }}
                      onClick={() => {
                        if (entryId != null) {
                          updateCollectionEntry(entryId, entryVar, entryCond, entry.item.quantity + 1, entry.item.purchasePricePln);
                        }
                      }}
                      aria-label="Dodaj"
                    >
                      <PlusIcon size={14} />
                    </button>
                    <button
                      type="button"
                      className="icon-btn"
                      style={{ width: 32, height: 32, color: 'var(--red)', borderColor: 'rgba(239,68,68,0.35)' }}
                      onClick={() => { if (entryId != null) deleteCollectionEntry(entryId); }}
                      aria-label="Usuń wpis"
                    >
                      <TrashIcon size={14} />
                    </button>
                  </div>
                </div>
                );
              })}
            </div>
          </div>
        )}

        {!isCard && ownedSealedEntries.length > 0 && (
          <div className="vault-card">
            <div className="filter-section-label">W Twojej kolekcji</div>
            <div style={{ display: 'flex', flexDirection: 'column', gap: '8px' }}>
              {ownedSealedEntries.map((entry) => {
                const entryId = entry.id;
                const entryCond = (entry.condition as CardCondition) || 'NM';
                return (
                <div
                  key={entryId}
                  style={{
                    display: 'flex',
                    alignItems: 'center',
                    justifyContent: 'space-between',
                    gap: '8px',
                    padding: '8px 10px',
                    borderRadius: '10px',
                    border: '1px solid var(--border)',
                  }}
                >
                  <div>
                    <div style={{ fontSize: '13px', fontWeight: 600 }}>{entryCond}</div>
                    <div className="tabular" style={{ fontSize: '11px', color: 'var(--text-muted)' }}>
                      Ilość: {entry.quantity} · Zakup: {formatPln(entry.purchasePricePln)}
                    </div>
                  </div>
                  <div style={{ display: 'flex', alignItems: 'center', gap: '6px' }}>
                    <button
                      type="button"
                      className="icon-btn"
                      style={{ width: 32, height: 32 }}
                      onClick={() => {
                        if (entryId == null) return;
                        if (entry.quantity <= 1) {
                          deleteSealedCollectionEntry(entryId);
                        } else {
                          updateSealedCollectionEntry(entryId, entryCond, entry.quantity - 1, entry.purchasePricePln);
                        }
                      }}
                      aria-label="Odejmij"
                    >
                      <MinusIcon size={14} />
                    </button>
                    <button
                      type="button"
                      className="icon-btn"
                      style={{ width: 32, height: 32 }}
                      onClick={() => {
                        if (entryId != null) {
                          updateSealedCollectionEntry(entryId, entryCond, entry.quantity + 1, entry.purchasePricePln);
                        }
                      }}
                      aria-label="Dodaj"
                    >
                      <PlusIcon size={14} />
                    </button>
                    <button
                      type="button"
                      className="icon-btn"
                      style={{ width: 32, height: 32, color: 'var(--red)', borderColor: 'rgba(239,68,68,0.35)' }}
                      onClick={() => { if (entryId != null) deleteSealedCollectionEntry(entryId); }}
                      aria-label="Usuń wpis"
                    >
                      <TrashIcon size={14} />
                    </button>
                  </div>
                </div>
                );
              })}
            </div>
          </div>
        )}
      </div>
    </div>
  );
}
