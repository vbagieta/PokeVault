import { useEffect, useRef, useState } from 'preact/hooks';
import {
  addCustomCardToCollection,
  addCustomProductToCollection,
  customSetBadge,
  updateCustomCard,
  updateCustomProduct,
  useVaultPrefs,
  type CardCatalogEntity,
  type CardVariant,
  type SealedProductEntity,
} from '../../core';
import { ArrowBackIcon, PlusIcon, SettingsIcon } from '../components/Icons';
import { MediaImage } from '../components/MediaImage';
import { useBodyScrollLock } from '../hooks/useBodyScrollLock';
import { useSwipeBack } from '../hooks/useSwipeBack';

export type CustomItemMode = 'CARD' | 'PRODUCT';

export interface CustomItemEditorProps {
  initialMode: CustomItemMode;
  editingCard?: CardCatalogEntity | null;
  editingSealed?: SealedProductEntity | null;
  onClose: () => void;
  onOpenSettings: () => void;
  onToast: (msg: string) => void;
}

const FINISH_OPTIONS: Array<{ value: CardVariant; label: string }> = [
  { value: 'NORMAL', label: 'Normal' },
  { value: 'HOLO', label: 'Holo' },
  { value: 'REVERSE_HOLO', label: 'Reverse' },
];

export function CustomItemScreen({
  initialMode,
  editingCard = null,
  editingSealed = null,
  onClose,
  onOpenSettings,
  onToast,
}: CustomItemEditorProps) {
  const prefs = useVaultPrefs();
  const customSets = prefs.customSets;

  const isEditingCard = Boolean(editingCard);
  const isEditingSealed = Boolean(editingSealed);
  const isEditing = isEditingCard || isEditingSealed;

  const [exiting, setExiting] = useState(false);
  const overlayRef = useRef<HTMLDivElement>(null);
  useBodyScrollLock(true);
  const [mode, setMode] = useState<CustomItemMode>(
    isEditingCard ? 'CARD' : isEditingSealed ? 'PRODUCT' : initialMode,
  );
  const [name, setName] = useState(editingCard?.name ?? editingSealed?.name ?? '');
  const [selectedSetName, setSelectedSetName] = useState<string>(() => {
    const existing = editingCard?.setName ?? editingSealed?.setName;
    if (existing && customSets.some((s) => s.name.toLowerCase() === existing.toLowerCase())) {
      return customSets.find((s) => s.name.toLowerCase() === existing.toLowerCase())!.name;
    }
    return customSets[0]?.name ?? '';
  });
  const [number, setNumber] = useState(editingCard?.displayNumber ?? editingCard?.localId ?? '');
  const [rarityInput, setRarityInput] = useState(
    editingCard?.rarity && editingCard.rarity.toLowerCase() !== 'custom' ? editingCard.rarity : '',
  );
  const [selectedVariant, setSelectedVariant] = useState<CardVariant>('NORMAL');
  const [cardmarketIdInput, setCardmarketIdInput] = useState(
    editingCard?.cardmarketProductId
      ? String(editingCard.cardmarketProductId)
      : editingSealed?.cardmarketProductId
        ? String(editingSealed.cardmarketProductId)
        : '',
  );
  const [priceInput, setPriceInput] = useState(() => {
    const p = editingCard?.manualPricePln ?? editingSealed?.manualPricePln;
    return p != null && p > 0 ? String(p) : '';
  });
  const [purchasePriceInput, setPurchasePriceInput] = useState('');
  const [imageFile, setImageFile] = useState<File | null>(null);
  const [previewUrl, setPreviewUrl] = useState<string | null>(null);
  const [saving, setSaving] = useState(false);

  const fileInputRef = useRef<HTMLInputElement>(null);

  useEffect(() => {
    if (!selectedSetName && customSets.length > 0) {
      setSelectedSetName(customSets[0].name);
    } else if (
      selectedSetName &&
      customSets.length > 0 &&
      !customSets.some((s) => s.name.toLowerCase() === selectedSetName.toLowerCase())
    ) {
      setSelectedSetName(customSets[0].name);
    }
  }, [customSets, selectedSetName]);

  useEffect(() => {
    if (!imageFile) {
      setPreviewUrl(null);
      return;
    }
    const url = URL.createObjectURL(imageFile);
    setPreviewUrl(url);
    return () => URL.revokeObjectURL(url);
  }, [imageFile]);

  const handleAnimatedClose = () => {
    setExiting(true);
    window.setTimeout(onClose, 220);
  };

  const swipeBack = useSwipeBack(overlayRef, !exiting, handleAnimatedClose);

  const selectedSet = customSets.find((s) => s.name.toLowerCase() === selectedSetName.toLowerCase()) ?? null;
  const isProduct = mode === 'PRODUCT';
  const canSubmit = !saving && selectedSet != null && name.trim().length > 0 && (isProduct || number.trim().length > 0);
  const existingImagePath = editingCard?.imageUrl ?? editingSealed?.imageUrl ?? null;

  const title = isEditingCard
    ? 'Edytuj własną kartę'
    : isEditingSealed
      ? 'Edytuj własny produkt'
      : isProduct
        ? 'Dodaj własny produkt'
        : 'Dodaj własną kartę';

  const subtitle = isEditingCard
    ? 'Zaktualizuj dane swojej karty w kolekcji'
    : isEditingSealed
      ? 'Zaktualizuj dane swojego produktu w kolekcji'
      : isProduct
        ? 'Uzupełnij dane i zapisz produkt lokalnie'
        : 'Uzupełnij dane i zapisz kartę lokalnie';

  const parseDecimal = (raw: string): number | null => {
    const clean = raw.trim().replace(',', '.');
    if (!clean) return null;
    const n = parseFloat(clean);
    return Number.isFinite(n) && n > 0 ? n : null;
  };

  const handleSubmit = async () => {
    if (!selectedSet || !canSubmit) return;
    setSaving(true);
    try {
      const cmRaw = cardmarketIdInput.trim().replace(/\D+/g, '');
      const cardmarketId = cmRaw ? Number(cmRaw) : null;
      const manualPricePln = parseDecimal(priceInput);
      const purchasePricePln = parseDecimal(purchasePriceInput);

      if (isEditingCard && editingCard) {
        const res = await updateCustomCard(editingCard, {
          name,
          setName: selectedSet.name,
          number,
          imageFile,
          cardmarketId,
          manualPricePln,
          language: selectedSet.language,
          rarity: rarityInput.trim() || 'Custom',
        });
        if (!res.ok) {
          onToast(res.error);
          return;
        }
        onToast('Zapisano zmiany');
      } else if (isEditingSealed && editingSealed) {
        const res = await updateCustomProduct(editingSealed, {
          name,
          setName: selectedSet.name,
          imageFile,
          cardmarketId,
          manualPricePln,
          language: selectedSet.language,
        });
        if (!res.ok) {
          onToast(res.error);
          return;
        }
        onToast('Zapisano zmiany');
      } else if (isProduct) {
        const res = await addCustomProductToCollection({
          name,
          setName: selectedSet.name,
          imageFile,
          cardmarketId,
          manualPricePln,
          purchasePricePln,
          language: selectedSet.language,
        });
        if (!res.ok) {
          onToast(res.error);
          return;
        }
        onToast('Dodano produkt do kolekcji');
      } else {
        const res = await addCustomCardToCollection({
          name,
          setName: selectedSet.name,
          number,
          imageFile,
          cardmarketId,
          manualPricePln,
          purchasePricePln,
          language: selectedSet.language,
          variant: selectedVariant,
          rarity: rarityInput.trim() || 'Custom',
        });
        if (!res.ok) {
          onToast(res.error);
          return;
        }
        onToast('Dodano kartę do kolekcji');
      }
      handleAnimatedClose();
    } finally {
      setSaving(false);
    }
  };

  return (
    <>
      <div
        className={`overlay-scrim${exiting ? ' exiting' : ''}${swipeBack.dragging ? ' overlay-dragging' : ''}`}
        style={swipeBack.dragging ? { opacity: 0.35 * (1 - swipeBack.progress) } : undefined}
      />
      <div
        ref={overlayRef}
        className={`app-shell--fullscreen entering${exiting ? ' exiting' : ''}${swipeBack.dragging ? ' overlay-dragging' : ''}`}
        style={
          swipeBack.dragging
            ? { transform: `translateX(${swipeBack.dragOffsetPx}px)`, borderRadius: '24px 0 0 24px' }
            : undefined
        }
      >
        <div className="fullscreen-header-wrap">
          <header className="screen-header screen-header--overlay">
            <div style={{ display: 'flex', alignItems: 'center', gap: '10px', minWidth: 0, flex: 1 }}>
              <button type="button" className="icon-btn round" onClick={handleAnimatedClose} aria-label="Wróć">
                <ArrowBackIcon size={20} />
              </button>
              <div style={{ minWidth: 0, flex: 1 }}>
                <h1 className="screen-title" style={{ fontSize: '20px', whiteSpace: 'nowrap', overflow: 'hidden', textOverflow: 'ellipsis' }}>
                  {title}
                </h1>
                <div className="screen-subtitle">{subtitle}</div>
              </div>
            </div>
            <div className="header-actions">
              <button
                type="button"
                className="icon-btn"
                onClick={onOpenSettings}
                aria-label="Ustawienia"
              >
                <SettingsIcon size={20} />
              </button>
            </div>
          </header>
        </div>

        <div className="fullscreen-scroll">
          <div className="custom-editor-grid">
            <div className="custom-editor-col">
              {/* Karta / Produkt switcher */}
            {!isEditing && (
              <div style={{ display: 'flex', gap: '8px' }}>
                <button
                  type="button"
                  className={`option-chip${!isProduct ? ' active' : ''}`}
                  style={{ flex: 1 }}
                  onClick={() => setMode('CARD')}
                >
                  Karta
                </button>
                <button
                  type="button"
                  className={`option-chip${isProduct ? ' active' : ''}`}
                  style={{ flex: 1 }}
                  onClick={() => setMode('PRODUCT')}
                >
                  Produkt
                </button>
              </div>
            )}

            {/* Photo picker */}
            <div className="vault-card" style={{ padding: '14px' }}>
              <button
                type="button"
                style={{ width: '100%', display: 'flex', alignItems: 'center', gap: '14px', textAlign: 'left' }}
                onClick={() => fileInputRef.current?.click()}
              >
                <div
                  style={{
                    width: isProduct ? '84px' : '76px',
                    aspectRatio: isProduct ? '1 / 1' : '63 / 88',
                    borderRadius: '10px',
                    background: isProduct && (previewUrl || existingImagePath) ? '#ffffff' : 'var(--surface-elevated)',
                    padding: isProduct && (previewUrl || existingImagePath) ? '6px' : '0',
                    border: `1px solid ${previewUrl || existingImagePath ? 'rgba(255,255,255,0.25)' : 'var(--border)'}`,
                    display: 'flex',
                    alignItems: 'center',
                    justifyContent: 'center',
                    overflow: 'hidden',
                    flexShrink: 0,
                    color: isProduct && (previewUrl || existingImagePath) ? '#52525b' : 'var(--text-muted)',
                  }}
                >
                  {previewUrl ? (
                    <img
                      src={previewUrl}
                      alt="Podgląd"
                      className="media-img"
                    />
                  ) : existingImagePath ? (
                    <MediaImage path={existingImagePath} alt={name} />
                  ) : (
                    <PlusIcon size={24} />
                  )}
                </div>
                <div style={{ flex: 1, minWidth: 0 }}>
                  <div style={{ fontSize: '15px', fontWeight: 600 }}>
                    {previewUrl || existingImagePath
                      ? 'Zmień zdjęcie'
                      : isProduct
                        ? 'Zdjęcie produktu'
                        : 'Zdjęcie karty'}
                  </div>
                  <div style={{ fontSize: '12px', color: 'var(--text-muted)', marginTop: '3px' }}>
                    {previewUrl || existingImagePath
                      ? 'Zdjęcie zostało załadowane lokalnie.'
                      : 'Dotknij, aby wybrać grafikę z galerii.'}
                  </div>
                </div>
              </button>
              <input
                ref={fileInputRef}
                type="file"
                accept="image/*"
                style={{ display: 'none' }}
                onChange={(e) => {
                  const f = (e.target as HTMLInputElement).files?.[0] ?? null;
                  if (f) setImageFile(f);
                }}
              />
            </div>

            </div>

            <div className="custom-editor-col">
              {/* Core info */}
            <div className="vault-card" style={{ display: 'flex', flexDirection: 'column', gap: '12px' }}>
              <div style={{ fontSize: '13px', fontWeight: 600, color: 'var(--text-secondary)' }}>
                {isProduct ? 'Dane produktu' : 'Dane karty'}
              </div>

              <div>
                <label className="field-label">{isProduct ? 'Nazwa produktu' : 'Nazwa karty'}</label>
                <input
                  type="text"
                  className="vault-input"
                  value={name}
                  onInput={(e) => setName((e.target as HTMLInputElement).value)}
                  placeholder={isProduct ? 'np. Elite Trainer Box' : 'np. Pikachu ex'}
                />
              </div>

              <div>
                <div className="field-label">Twoje sety</div>
                {customSets.length > 0 ? (
                  <div className="chip-wrap">
                    {customSets.map((cs) => {
                      const active = selectedSetName.toLowerCase() === cs.name.toLowerCase();
                      return (
                        <button
                          key={cs.name}
                          type="button"
                          className={`option-chip${active ? ' active' : ''}`}
                          onClick={() => setSelectedSetName(cs.name)}
                        >
                          {cs.name} ({customSetBadge(cs)})
                        </button>
                      );
                    })}
                  </div>
                ) : (
                  <div
                    style={{
                      padding: '10px 12px',
                      borderRadius: '10px',
                      background: 'rgba(248, 113, 113, 0.08)',
                      border: '1px solid rgba(248, 113, 113, 0.25)',
                      color: 'var(--red)',
                      fontSize: '12px',
                    }}
                  >
                    Brak custom setów. Dodaj najpierw set w Ustawieniach.
                  </div>
                )}
              </div>

              {!isProduct && (
                <>
                  <div style={{ display: 'grid', gridTemplateColumns: '1fr 1.3fr', gap: '10px' }}>
                    <div>
                      <label className="field-label">Numer</label>
                      <input
                        type="text"
                        className="vault-input"
                        value={number}
                        onInput={(e) => setNumber((e.target as HTMLInputElement).value)}
                        placeholder="001/132"
                      />
                    </div>
                    <div>
                      <label className="field-label">Wariant / rzadkość</label>
                      <input
                        type="text"
                        className="vault-input"
                        value={rarityInput}
                        onInput={(e) => setRarityInput((e.target as HTMLInputElement).value)}
                        placeholder="np. Art Rare"
                      />
                    </div>
                  </div>

                  {!isEditing && (
                    <div>
                      <div className="field-label">Wykończenie</div>
                      <div style={{ display: 'flex', gap: '8px' }}>
                        {FINISH_OPTIONS.map((opt) => (
                          <button
                            key={opt.value}
                            type="button"
                            className={`option-chip${selectedVariant === opt.value ? ' active' : ''}`}
                            style={{ flex: 1 }}
                            onClick={() => setSelectedVariant(opt.value)}
                          >
                            {opt.label}
                          </button>
                        ))}
                      </div>
                    </div>
                  )}
                </>
              )}
            </div>

            </div>

            <div className="custom-editor-col custom-editor-col--span-left">
              {/* Optional pricing */}
            <div className="vault-card" style={{ display: 'flex', flexDirection: 'column', gap: '10px' }}>
              <div style={{ fontSize: '13px', fontWeight: 600, color: 'var(--text-secondary)' }}>
                Wycena i link (opcjonalne)
              </div>

              <div>
                <label className="field-label">Cardmarket ID</label>
                <input
                  type="text"
                  inputMode="numeric"
                  className="vault-input"
                  value={cardmarketIdInput}
                  onInput={(e) =>
                    setCardmarketIdInput((e.target as HTMLInputElement).value.replace(/\D+/g, ''))
                  }
                  placeholder="np. 851072"
                />
              </div>

              <div style={{ display: 'grid', gridTemplateColumns: isEditing ? '1fr' : '1fr 1fr', gap: '10px' }}>
                <div>
                  <label className="field-label">Cena</label>
                  <input
                    type="text"
                    inputMode="decimal"
                    className="vault-input"
                    value={priceInput}
                    onInput={(e) =>
                      setPriceInput((e.target as HTMLInputElement).value.replace(/[^0-9.,]/g, ''))
                    }
                    placeholder="0.00"
                  />
                </div>
                {!isEditing && (
                  <div>
                    <label className="field-label">Cena zakupu</label>
                    <input
                      type="text"
                      inputMode="decimal"
                      className="vault-input"
                      value={purchasePriceInput}
                      onInput={(e) =>
                        setPurchasePriceInput((e.target as HTMLInputElement).value.replace(/[^0-9.,]/g, ''))
                      }
                      placeholder="0.00"
                    />
                  </div>
                )}
              </div>
            </div>

            <button
              type="button"
              className="pill-btn solid-white"
              style={{ width: '100%', height: '50px', borderRadius: '14px', fontSize: '14px', marginTop: '2px' }}
              disabled={!canSubmit}
              onClick={handleSubmit}
            >
              {isEditing ? 'Zapisz zmiany' : 'Dodaj do kolekcji'}
            </button>
            </div>
          </div>
        </div>
      </div>
    </>
  );
}
