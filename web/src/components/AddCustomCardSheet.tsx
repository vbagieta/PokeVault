// 1:1 port of Android AddCustomCardSheet

import React, { useEffect, useRef, useState } from 'react';
import { createPortal } from 'react-dom';
import { CardCatalogEntity, CardVariant, SealedProductEntity } from '../domain/models';
import { PlainSegmentedControl, SettingsIconButton } from './Controls';
import { useMediaUrl } from './MediaImage';
import { AddIcon, ArrowBackIcon } from './VaultIcons';

export type CustomItemMode = 'CARD' | 'PRODUCT';

export const AddCustomCardSheet: React.FC<{
  initialMode: CustomItemMode;
  editingCard?: CardCatalogEntity | null;
  editingSealed?: SealedProductEntity | null;
  onDismiss: () => void;
  onNavigateToSettings: () => void;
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
  onNavigateToSettings,
  onConfirmCard,
  onConfirmProduct,
}) => {
  const isEditingCard = Boolean(editingCard);
  const isEditingSealed = Boolean(editingSealed);
  const isEditing = isEditingCard || isEditingSealed;

  const [mode, setMode] = useState<CustomItemMode>(() =>
    isEditingCard ? 'CARD' : isEditingSealed ? 'PRODUCT' : initialMode
  );
  const [name, setName] = useState(editingCard?.name ?? editingSealed?.name ?? '');
  const [language, setLanguage] = useState(() => {
    const raw = (editingCard?.language ?? editingSealed?.language ?? 'en').toLowerCase();
    if (raw.startsWith('j')) return 'ja';
    if (raw.startsWith('z')) return 'zh';
    return 'en';
  });
  const [number, setNumber] = useState(editingCard?.displayNumber ?? editingCard?.localId ?? '');
  const [rarityInput, setRarityInput] = useState(
    editingCard?.rarity && editingCard.rarity.toLowerCase() !== 'custom' ? editingCard.rarity : ''
  );
  const [selectedVariant, setSelectedVariant] = useState<CardVariant>('NORMAL');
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
  const fileInputRef = useRef<HTMLInputElement>(null);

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
    const targetSetName = editingCard?.setName ?? editingSealed?.setName ?? 'Custom';
    const parsedCmId = cmIdInput.trim() ? parseInt(cmIdInput.trim(), 10) : null;
    const cmId = parsedCmId && parsedCmId > 0 ? parsedCmId : null;
    const priceNum = priceInput.trim() ? parseFloat(priceInput.trim().replace(',', '.')) : null;
    const price = priceNum && !Number.isNaN(priceNum) && priceNum > 0 ? priceNum : null;
    const purchaseNum = purchaseInput.trim() ? parseFloat(purchaseInput.trim().replace(',', '.')) : null;
    const purchase = purchaseNum && !Number.isNaN(purchaseNum) && purchaseNum >= 0 ? purchaseNum : null;

    if (isProduct) {
      onConfirmProduct({
        name,
        setName: targetSetName,
        imageFile,
        cardmarketId: cmId,
        manualPricePln: price,
        purchasePricePln: purchase,
        language,
      });
    } else {
      onConfirmCard({
        name,
        setName: targetSetName,
        number,
        imageFile,
        cardmarketId: cmId,
        manualPricePln: price,
        purchasePricePln: purchase,
        language,
        variant: selectedVariant,
        rarity: rarityInput.trim() || 'Custom',
      });
    }
  };

  return createPortal(
    <>
      <div className="fullscreen-overlay-backdrop" style={{ zIndex: 500 }} />
      <div className="fullscreen-overlay" style={{ zIndex: 510 }}>
        <div
          className="vault-scroll"
          style={{
            width: '100%',
            height: '100%',
            display: 'block',
          }}
        >
          <div
            style={{
              width: '100%',
              maxWidth: 'var(--content-max-w)',
              margin: '0 auto',
              padding: '0 16px',
              paddingBottom: 'calc(104px + var(--safe-bottom))',
              display: 'flex',
              flexDirection: 'column',
              gap: 12,
            }}
          >
            <div className="vault-header">
              <div className="vault-header-row">
                <button
                  type="button"
                  className="liquid-glass-icon-btn"
                  style={{ width: 40, height: 40 }}
                  aria-label="Wróć"
                  onClick={onDismiss}
                >
                  <ArrowBackIcon size={19} />
                </button>
                <h1 className="vault-header-title">
                  {isEditingCard
                    ? 'Edytuj kartę'
                    : isEditingSealed
                    ? 'Edytuj produkt'
                    : isProduct
                    ? 'Dodaj produkt'
                    : 'Dodaj kartę'}
                </h1>
                <SettingsIconButton onClick={onNavigateToSettings} />
              </div>
              {!isEditing && (
                <PlainSegmentedControl
                  options={['Karta', 'Produkt']}
                  selectedIndex={isProduct ? 1 : 0}
                  onSelect={(i) => setMode(i === 1 ? 'PRODUCT' : 'CARD')}
                  height={38}
                />
              )}
            </div>

            {/* Photo picker */}
            <input
              ref={fileInputRef}
              type="file"
              accept="image/*"
              style={{ display: 'none' }}
              onChange={(e) => {
                const file = e.target.files?.[0] ?? null;
                if (file) setImageFile(file);
                e.target.value = '';
              }}
            />
            <button
              type="button"
              onClick={() => fileInputRef.current?.click()}
              style={{
                width: '100%',
                borderRadius: 20,
                background: 'var(--vault-surface)',
                padding: 16,
                display: 'flex',
                alignItems: 'center',
                gap: 14,
                textAlign: 'left',
              }}
            >
              {shownImage ? (
                <div
                  style={{
                    width: 64,
                    height: 64,
                    borderRadius: 12,
                    background: 'var(--vault-surface-highest)',
                    overflow: 'hidden',
                    flexShrink: 0,
                  }}
                >
                  <img
                    src={shownImage}
                    alt="Podgląd"
                    style={{ width: '100%', height: '100%', objectFit: isProduct ? 'contain' : 'cover' }}
                  />
                </div>
              ) : (
                <div
                  style={{
                    width: 48,
                    height: 48,
                    borderRadius: '50%',
                    background: 'var(--vault-surface-highest)',
                    display: 'flex',
                    alignItems: 'center',
                    justifyContent: 'center',
                    flexShrink: 0,
                  }}
                >
                  <AddIcon size={22} />
                </div>
              )}
              <div style={{ flex: 1, minWidth: 0, display: 'flex', flexDirection: 'column', gap: 2 }}>
                <span style={{ fontSize: 13, fontWeight: 600, color: 'var(--text-primary)' }}>
                  {shownImage ? 'Zmień zdjęcie' : 'Dodaj zdjęcie'}
                </span>
                <span style={{ fontSize: 12, color: 'var(--text-secondary)' }}>
                  {shownImage ? 'Zdjęcie zostało załadowane lokalnie.' : 'Dotknij, aby wybrać grafikę z galerii.'}
                </span>
              </div>
            </button>

            {/* Core info */}
            <div
              style={{
                borderRadius: 20,
                background: 'var(--vault-surface)',
                padding: 16,
                display: 'flex',
                flexDirection: 'column',
                gap: 14,
              }}
            >
              <span style={{ fontSize: 13, fontWeight: 600, color: 'var(--text-primary)' }}>
                {isProduct ? 'Dane produktu' : 'Dane karty'}
              </span>

              <div className="vault-input-wrap">
                <label className="vault-input-label">{isProduct ? 'Nazwa produktu' : 'Nazwa karty'}</label>
                <input
                  type="text"
                  className="vault-input"
                  placeholder={isProduct ? 'np. Elite Trainer Box' : 'np. Pikachu ex'}
                  value={name}
                  onChange={(e) => setName(e.target.value)}
                />
              </div>

              {!isProduct && (
                <div style={{ display: 'flex', gap: 10 }}>
                  <div className="vault-input-wrap" style={{ flex: 1 }}>
                    <label className="vault-input-label">Numer</label>
                    <input
                      type="text"
                      className="vault-input tnum"
                      placeholder="001/132"
                      value={number}
                      onChange={(e) => setNumber(e.target.value)}
                    />
                  </div>
                  <div className="vault-input-wrap" style={{ flex: 1.25 }}>
                    <label className="vault-input-label">Rzadkość</label>
                    <input
                      type="text"
                      className="vault-input"
                      placeholder="np. Art Rare"
                      value={rarityInput}
                      onChange={(e) => setRarityInput(e.target.value)}
                    />
                  </div>
                </div>
              )}

              <div style={{ height: 0.5, background: 'var(--vault-separator)' }} />

              <div style={{ display: 'flex', flexDirection: 'column', gap: 8 }}>
                <span style={{ fontSize: 11.5, fontWeight: 500, color: 'var(--text-secondary)' }}>Język</span>
                <PlainSegmentedControl
                  options={langOptions.map((l) => l.label)}
                  selectedIndex={Math.max(0, langOptions.findIndex((l) => l.value === language))}
                  onSelect={(i) => setLanguage(langOptions[i].value)}
                  height={38}
                />
              </div>

              {!isProduct && !isEditing && (
                <div style={{ display: 'flex', flexDirection: 'column', gap: 8 }}>
                  <span style={{ fontSize: 11.5, fontWeight: 500, color: 'var(--text-secondary)' }}>Wykończenie</span>
                  <PlainSegmentedControl
                    options={variantOptions.map((v) => v.label)}
                    selectedIndex={Math.max(0, variantOptions.findIndex((v) => v.value === selectedVariant))}
                    onSelect={(i) => setSelectedVariant(variantOptions[i].value)}
                    height={38}
                  />
                </div>
              )}
            </div>

            {/* Pricing & Cardmarket ID */}
            <div
              style={{
                borderRadius: 20,
                background: 'var(--vault-surface)',
                padding: 16,
                display: 'flex',
                flexDirection: 'column',
                gap: 14,
              }}
            >
              <span style={{ fontSize: 13, fontWeight: 600, color: 'var(--text-primary)' }}>Wycena i ID</span>
              <div style={{ display: 'flex', gap: 10 }}>
                <div className="vault-input-wrap" style={{ flex: 1 }}>
                  <label className="vault-input-label">Cena</label>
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
                  <div className="vault-input-wrap" style={{ flex: 1 }}>
                    <label className="vault-input-label">Cena zakupu</label>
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
              </div>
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

        {/* Pinned bottom fade CTA */}
        <div
          style={{
            position: 'fixed',
            left: 0,
            right: 0,
            bottom: 0,
            display: 'flex',
            justifyContent: 'center',
            padding: '14px 16px calc(14px + var(--safe-bottom))',
            background:
              'linear-gradient(180deg, transparent 0%, rgba(0,0,0,0.45) 45%, rgba(0,0,0,0.78) 100%)',
            pointerEvents: 'none',
          }}
        >
          <button
            type="button"
            disabled={!canSubmit}
            className="liquid-glass-white-btn"
            style={{
              width: '100%',
              maxWidth: 'var(--content-max-w)',
              height: 50,
              pointerEvents: 'auto',
            }}
            onClick={handleSubmit}
          >
            {isEditing ? 'Zapisz zmiany' : 'Dodaj do kolekcji'}
          </button>
        </div>
      </div>
    </>,
    document.body
  );
};
