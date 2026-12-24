// Centered modal for adding/editing custom cards & products on Desktop

import React, { useEffect, useRef, useState } from 'react';
import { createPortal } from 'react-dom';
import { CardCatalogEntity, CardVariant, SealedProductEntity } from '../domain/models';
import { PlainSegmentedControl } from '../components/Controls';
import { useMediaUrl } from '../components/MediaImage';
import { AddIcon, ClearIcon } from '../components/VaultIcons';

export const DesktopCustomItemModal: React.FC<{
  initialMode: 'CARD' | 'PRODUCT';
  editingCard?: CardCatalogEntity | null;
  editingSealed?: SealedProductEntity | null;
  onDismiss: () => void;
  onConfirmCard: (params: {
    name: string;
    setName: string;
    number: string;
    imageFile: File | null;
    cardmarketId: number | null;
    manualPricePln: number | null;
    purchasePricePln: number | null;
    language: string;
    variant: CardVariant;
    rarity: string;
  }) => void;
  onConfirmProduct: (params: {
    name: string;
    setName: string;
    imageFile: File | null;
    cardmarketId: number | null;
    manualPricePln: number | null;
    purchasePricePln: number | null;
    language: string;
  }) => void;
}> = ({
  initialMode,
  editingCard = null,
  editingSealed = null,
  onDismiss,
  onConfirmCard,
  onConfirmProduct,
}) => {
  const isEditingCard = Boolean(editingCard);
  const isEditingSealed = Boolean(editingSealed);
  const isEditing = isEditingCard || isEditingSealed;

  const [mode, setMode] = useState<'CARD' | 'PRODUCT'>(
    isEditingCard ? 'CARD' : isEditingSealed ? 'PRODUCT' : initialMode
  );
  const [name, setName] = useState(editingCard?.name ?? editingSealed?.name ?? '');
  const [language, setLanguage] = useState(() => {
    const raw = (editingCard?.language ?? editingSealed?.language ?? 'en').toLowerCase();
    return raw.startsWith('j') ? 'ja' : raw.startsWith('z') ? 'zh' : 'en';
  });
  const [number, setNumber] = useState(editingCard?.displayNumber ?? editingCard?.localId ?? '');
  const [rarity, setRarity] = useState(
    editingCard?.rarity && editingCard.rarity.toLowerCase() !== 'custom' ? editingCard.rarity : ''
  );
  const [variant, setVariant] = useState<CardVariant>('NORMAL');
  const [cmIdInput, setCmIdInput] = useState(
    String(editingCard?.cardmarketProductId ?? editingSealed?.cardmarketProductId ?? '')
  );
  const [priceInput, setPriceInput] = useState(() => {
    const p = editingCard?.manualPricePln ?? editingSealed?.manualPricePln;
    return p && p > 0 ? String(p) : '';
  });
  const [purchaseInput, setPurchaseInput] = useState('');
  const [imageFile, setImageFile] = useState<File | null>(null);
  const [previewUrl, setPreviewUrl] = useState<string | null>(null);
  const fileRef = useRef<HTMLInputElement>(null);

  const existingMediaUrl = useMediaUrl(editingCard?.imageUrl ?? editingSealed?.imageUrl ?? null);
  const shownImage = previewUrl ?? existingMediaUrl;

  useEffect(() => {
    if (!imageFile) {
      setPreviewUrl(null);
      return;
    }
    const url = URL.createObjectURL(imageFile);
    setPreviewUrl(url);
    return () => URL.revokeObjectURL(url);
  }, [imageFile]);

  useEffect(() => {
    const onKey = (e: KeyboardEvent) => {
      if (e.key === 'Escape') onDismiss();
    };
    document.addEventListener('keydown', onKey);
    return () => document.removeEventListener('keydown', onKey);
  }, [onDismiss]);

  const isProduct = mode === 'PRODUCT';
  const canSubmit = name.trim().length > 0 && (isProduct || number.trim().length > 0);
  const langOptions = [
    { label: 'EN', value: 'en' },
    { label: 'JP', value: 'ja' },
    { label: 'ZH', value: 'zh' },
  ];
  const variantOptions: { label: string; value: CardVariant }[] = [
    { label: 'Normal', value: 'NORMAL' },
    { label: 'Holo', value: 'HOLO' },
    { label: 'Reverse Holo', value: 'REVERSE_HOLO' },
  ];

  const handleSubmit = () => {
    if (!canSubmit) return;
    const setName = editingCard?.setName ?? editingSealed?.setName ?? 'Custom';
    const parsedCm = cmIdInput.trim() ? parseInt(cmIdInput.trim(), 10) : null;
    const cmId = parsedCm && parsedCm > 0 ? parsedCm : null;
    const priceNum = priceInput.trim() ? parseFloat(priceInput.trim().replace(',', '.')) : null;
    const manualPricePln = priceNum && !Number.isNaN(priceNum) && priceNum > 0 ? priceNum : null;
    const purchaseNum = purchaseInput.trim() ? parseFloat(purchaseInput.trim().replace(',', '.')) : null;
    const purchasePricePln = purchaseNum && !Number.isNaN(purchaseNum) && purchaseNum >= 0 ? purchaseNum : null;

    if (isProduct) {
      onConfirmProduct({ name, setName, imageFile, cardmarketId: cmId, manualPricePln, purchasePricePln, language });
    } else {
      onConfirmCard({
        name,
        setName,
        number,
        imageFile,
        cardmarketId: cmId,
        manualPricePln,
        purchasePricePln,
        language,
        variant,
        rarity: rarity.trim() || 'Custom',
      });
    }
  };

  return createPortal(
    <div className="pvd-modal-backdrop" onClick={onDismiss}>
      <div className="pvd-modal-card" onClick={(e) => e.stopPropagation()} role="dialog" aria-modal="true">
        <div className="pvd-modal-header">
          <h2 style={{ margin: 0, fontSize: 17, fontWeight: 600 }}>
            {isEditingCard ? 'Edytuj kartę' : isEditingSealed ? 'Edytuj produkt' : isProduct ? 'Dodaj własny produkt' : 'Dodaj własną kartę'}
          </h2>
          <button
            type="button"
            className="pvd-top-btn pvd-top-btn-ghost pvd-top-btn-icon"
            style={{ width: 32, height: 32, borderRadius: 8 }}
            aria-label="Zamknij"
            onClick={onDismiss}
          >
            <ClearIcon size={16} />
          </button>
        </div>

        <div className="pvd-modal-body">
          {!isEditing && (
            <PlainSegmentedControl
              options={['Karta', 'Produkt']}
              selectedIndex={isProduct ? 1 : 0}
              onSelect={(i) => setMode(i === 1 ? 'PRODUCT' : 'CARD')}
              height={36}
            />
          )}

          <div style={{ display: 'grid', gridTemplateColumns: '156px minmax(0, 1fr)', gap: 18, alignItems: 'start' }}>
            <div>
              <input
                ref={fileRef}
                type="file"
                accept="image/*"
                style={{ display: 'none' }}
                onChange={(e) => {
                  const f = e.target.files?.[0] ?? null;
                  if (f) setImageFile(f);
                  e.target.value = '';
                }}
              />
              <button
                type="button"
                onClick={() => fileRef.current?.click()}
                style={{
                  width: '100%',
                  aspectRatio: isProduct ? '1 / 1' : '2.5 / 3.5',
                  borderRadius: 14,
                  background: 'var(--vault-surface)',
                  border: '1.5px dashed rgba(255,255,255,0.16)',
                  overflow: 'hidden',
                  display: 'flex',
                  flexDirection: 'column',
                  alignItems: 'center',
                  justifyContent: 'center',
                  gap: 6,
                  padding: shownImage ? 0 : 12,
                }}
              >
                {shownImage ? (
                  <img
                    src={shownImage}
                    alt="Podgląd"
                    style={{ width: '100%', height: '100%', objectFit: isProduct ? 'contain' : 'cover' }}
                  />
                ) : (
                  <>
                    <AddIcon size={22} style={{ color: 'var(--text-secondary)' }} />
                    <span style={{ fontSize: 12, color: 'var(--text-secondary)' }}>Wybierz zdjęcie</span>
                  </>
                )}
              </button>
            </div>

            <div style={{ display: 'flex', flexDirection: 'column', gap: 12 }}>
              <div className="vault-input-wrap">
                <label className="vault-input-label">{isProduct ? 'Nazwa produktu' : 'Nazwa karty'}</label>
                <input
                  type="text"
                  className="vault-input"
                  placeholder={isProduct ? 'np. Elite Trainer Box' : 'np. Pikachu ex'}
                  value={name}
                  autoFocus
                  onChange={(e) => setName(e.target.value)}
                />
              </div>

              {!isProduct && (
                <div style={{ display: 'grid', gridTemplateColumns: '1fr 1.25fr', gap: 10 }}>
                  <div className="vault-input-wrap">
                    <label className="vault-input-label">Numer</label>
                    <input
                      type="text"
                      className="vault-input tnum"
                      placeholder="001/132"
                      value={number}
                      onChange={(e) => setNumber(e.target.value)}
                    />
                  </div>
                  <div className="vault-input-wrap">
                    <label className="vault-input-label">Rzadkość</label>
                    <input
                      type="text"
                      className="vault-input"
                      placeholder="np. Art Rare"
                      value={rarity}
                      onChange={(e) => setRarity(e.target.value)}
                    />
                  </div>
                </div>
              )}

              <div style={{ display: 'flex', flexDirection: 'column', gap: 6 }}>
                <span style={{ fontSize: 11, color: 'var(--text-muted)' }}>Język</span>
                <PlainSegmentedControl
                  options={langOptions.map((l) => l.label)}
                  selectedIndex={Math.max(0, langOptions.findIndex((l) => l.value === language))}
                  onSelect={(i) => setLanguage(langOptions[i].value)}
                  height={34}
                />
              </div>

              {!isProduct && !isEditing && (
                <div style={{ display: 'flex', flexDirection: 'column', gap: 6 }}>
                  <span style={{ fontSize: 11, color: 'var(--text-muted)' }}>Wykończenie</span>
                  <PlainSegmentedControl
                    options={variantOptions.map((v) => v.label)}
                    selectedIndex={Math.max(0, variantOptions.findIndex((v) => v.value === variant))}
                    onSelect={(i) => setVariant(variantOptions[i].value)}
                    height={34}
                  />
                </div>
              )}

              <div style={{ display: 'grid', gridTemplateColumns: isEditing ? '1fr 1fr' : '1fr 1fr 1fr', gap: 10 }}>
                <div className="vault-input-wrap">
                  <label className="vault-input-label">Cena (PLN)</label>
                  <input
                    type="text"
                    inputMode="decimal"
                    className="vault-input tnum"
                    placeholder="0.00"
                    value={priceInput}
                    onChange={(e) => {
                      if (/^[0-9.,]*$/.test(e.target.value)) setPriceInput(e.target.value);
                    }}
                  />
                </div>
                {!isEditing && (
                  <div className="vault-input-wrap">
                    <label className="vault-input-label">Zakup (PLN)</label>
                    <input
                      type="text"
                      inputMode="decimal"
                      className="vault-input tnum"
                      placeholder="0.00"
                      value={purchaseInput}
                      onChange={(e) => {
                        if (/^[0-9.,]*$/.test(e.target.value)) setPurchaseInput(e.target.value);
                      }}
                    />
                  </div>
                )}
                <div className="vault-input-wrap">
                  <label className="vault-input-label">Cardmarket ID</label>
                  <input
                    type="text"
                    inputMode="numeric"
                    className="vault-input tnum"
                    placeholder="np. 851072"
                    value={cmIdInput}
                    onChange={(e) => setCmIdInput(e.target.value.replace(/\D/g, ''))}
                  />
                </div>
              </div>
            </div>
          </div>
        </div>

        <div className="pvd-modal-footer">
          <button type="button" className="pvd-top-btn pvd-top-btn-ghost" onClick={onDismiss}>
            Anuluj
          </button>
          <button
            type="button"
            disabled={!canSubmit}
            className="pvd-top-btn pvd-top-btn-primary"
            style={{ opacity: canSubmit ? 1 : 0.4 }}
            onClick={handleSubmit}
          >
            {isEditing ? 'Zapisz zmiany' : 'Dodaj do kolekcji'}
          </button>
        </div>
      </div>
    </div>,
    document.body
  );
};
