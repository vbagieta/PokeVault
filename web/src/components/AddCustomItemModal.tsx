import React, { useRef, useState } from 'react';
import type { CardCatalogEntity, CardCondition, CardVariant, SealedProductEntity } from '../domain/types';
import { saveCustomImageBlob } from '../utils/media';
import { IconClose, IconUpload } from './Icons';

interface AddCustomItemModalProps {
  editCard?: CardCatalogEntity | null;
  editSealed?: SealedProductEntity | null;
  onSaveCard: (
    card: CardCatalogEntity,
    initial?: { variant: CardVariant; condition: CardCondition; quantity: number; purchasePricePln: number }
  ) => Promise<void>;
  onSaveSealed: (
    sealed: SealedProductEntity,
    initial?: { condition: CardCondition; quantity: number; purchasePricePln: number }
  ) => Promise<void>;
  onMediaChanged: () => void;
  onDismiss: () => void;
}

function parseOptionalPositiveId(raw: string): number | null {
  const clean = raw.replace(/\D/g, '').trim();
  if (!clean) return null;
  const n = Number.parseInt(clean, 10);
  return Number.isFinite(n) && n > 0 ? n : null;
}

export const AddCustomItemModal: React.FC<AddCustomItemModalProps> = ({
  editCard,
  editSealed,
  onSaveCard,
  onSaveSealed,
  onMediaChanged,
  onDismiss,
}) => {
  const isEditing = !!(editCard || editSealed);
  const [kind, setKind] = useState<'card' | 'sealed'>(editSealed ? 'sealed' : 'card');
  const [name, setItemName] = useState(editCard?.name ?? editSealed?.name ?? '');
  const [setName, setSetName] = useState(editCard?.setName ?? editSealed?.setName ?? 'Custom');
  const [language, setLanguage] = useState(editCard?.language ?? editSealed?.language ?? 'en');
  const [number, setNumber] = useState(editCard?.displayNumber && editCard.displayNumber !== '—' ? editCard.displayNumber : '');
  const [rarity, setRarity] = useState(editCard?.rarity ?? 'Rare');
  const [cardmarketId, setCardmarketId] = useState(
    editCard?.cardmarketProductId ? String(editCard.cardmarketProductId) : editSealed?.cardmarketProductId ? String(editSealed.cardmarketProductId) : ''
  );
  const [tcgplayerId, setTcgplayerId] = useState(
    editCard?.tcgplayerProductId ? String(editCard.tcgplayerProductId) : editSealed?.tcgplayerProductId ? String(editSealed.tcgplayerProductId) : ''
  );
  const [pricePln, setPricePln] = useState(
    editCard?.manualPricePln ? String(editCard.manualPricePln) : editSealed?.manualPricePln ? String(editSealed.manualPricePln) : ''
  );
  const [purchasePln, setPurchasePln] = useState('');
  const [qty, setQty] = useState(1);
  const [photoFile, setPhotoFile] = useState<File | null>(null);
  const fileRef = useRef<HTMLInputElement | null>(null);

  const handleSubmit = async (e: React.FormEvent) => {
    e.preventDefault();
    const cleanName = name.trim();
    if (!cleanName) return;
    const manual = Number(pricePln.replace(',', '.'));
    const purchase = Math.max(0, Number(purchasePln.replace(',', '.')) || 0);
    const cmId = parseOptionalPositiveId(cardmarketId);
    const tcgId = parseOptionalPositiveId(tcgplayerId);
    const id = editCard?.cardId ?? editSealed?.sealedId ?? `${kind === 'card' ? 'custom' : 'custom_sealed'}_${Date.now()}`;

    if (photoFile) {
      await saveCustomImageBlob(kind, id, photoFile);
      onMediaChanged();
    }

    if (kind === 'card') {
      const existing = editCard;
      await onSaveCard(
        {
          cardId: id,
          setId: existing?.setId ?? 'custom',
          setName: setName.trim() || 'Custom',
          localId: number.trim() || existing?.localId || '',
          setCardCount: existing?.setCardCount ?? 0,
          displayNumber: number.trim() || '—',
          name: cleanName,
          rarity: rarity.trim() || 'Custom',
          category: existing?.category ?? 'Pokemon',
          imageUrl: existing?.imageUrl ?? null,
          hasNormal: existing?.hasNormal ?? true,
          hasHolo: existing?.hasHolo ?? true,
          hasReverse: existing?.hasReverse ?? true,
          hasFirstEdition: existing?.hasFirstEdition ?? false,
          trendEur: existing?.trendEur ?? null,
          trendHoloEur: existing?.trendHoloEur ?? null,
          avg7Eur: existing?.avg7Eur ?? null,
          avgHoloEur: existing?.avgHoloEur ?? null,
          lowEur: existing?.lowEur ?? null,
          lowHoloEur: existing?.lowHoloEur ?? null,
          cardmarketUpdated: existing?.cardmarketUpdated ?? null,
          priceUpdatedAt: Date.now(),
          manualPricePln: manual > 0 ? manual : null,
          language,
          apiCardId: existing?.apiCardId ?? id,
          cardmarketProductId: cmId,
          tcgplayerProductId: tcgId,
          tcgMarketUsd: existing?.tcgMarketUsd ?? null,
          tcgLowUsd: existing?.tcgLowUsd ?? null,
          tcgMarketHoloUsd: existing?.tcgMarketHoloUsd ?? null,
          tcgLowHoloUsd: existing?.tcgLowHoloUsd ?? null,
          preferredPriceSource: existing?.preferredPriceSource ?? (cmId ? 'CARDMARKET' : tcgId ? 'TCGPLAYER' : null),
        },
        isEditing ? undefined : { variant: 'NORMAL', condition: 'NM', quantity: Math.max(1, qty), purchasePricePln: purchase }
      );
    } else {
      const existing = editSealed;
      await onSaveSealed(
        {
          sealedId: id,
          setId: existing?.setId ?? 'custom',
          setName: setName.trim() || 'Custom',
          setCode: existing?.setCode ?? 'CUSTOM',
          name: cleanName,
          imageUrl: existing?.imageUrl ?? null,
          trendEur: existing?.trendEur ?? null,
          avg7Eur: existing?.avg7Eur ?? null,
          lowEur: existing?.lowEur ?? null,
          cardmarketUpdated: existing?.cardmarketUpdated ?? null,
          priceUpdatedAt: Date.now(),
          manualPricePln: manual > 0 ? manual : null,
          language,
          cardmarketProductId: cmId,
          tcgplayerProductId: tcgId,
          tcgMarketUsd: existing?.tcgMarketUsd ?? null,
          tcgLowUsd: existing?.tcgLowUsd ?? null,
          preferredPriceSource: existing?.preferredPriceSource ?? (cmId ? 'CARDMARKET' : tcgId ? 'TCGPLAYER' : null),
        },
        isEditing ? undefined : { condition: 'NM', quantity: Math.max(1, qty), purchasePricePln: purchase }
      );
    }
    onDismiss();
  };

  return (
    <div className="modal-backdrop" onClick={onDismiss}>
      <form className="dialog-card" style={{ maxWidth: 520 }} onClick={(e) => e.stopPropagation()} onSubmit={handleSubmit}>
        <div style={{ display: 'flex', justifyContent: 'space-between', alignItems: 'center' }}>
          <h3 style={{ margin: 0, fontSize: 18 }}>
            {isEditing ? (kind === 'card' ? 'Edytuj własną kartę' : 'Edytuj własny produkt') : 'Dodaj własną pozycję'}
          </h3>
          <button type="button" className="icon-circle-btn sm" onClick={onDismiss} aria-label="Zamknij">
            <IconClose size={16} />
          </button>
        </div>

        {!isEditing && (
          <div className="segmented">
            <button type="button" className={`segmented-btn ${kind === 'card' ? 'active' : ''}`} onClick={() => setKind('card')}>
              Karta
            </button>
            <button type="button" className={`segmented-btn ${kind === 'sealed' ? 'active' : ''}`} onClick={() => setKind('sealed')}>
              Produkt (Sealed)
            </button>
          </div>
        )}

        <div>
          <label className="field-label">Nazwa *</label>
          <input className="field-input" required value={name} onChange={(e) => setItemName(e.target.value)} placeholder="np. Charizard ex" />
        </div>

        <div style={{ display: 'grid', gridTemplateColumns: '1fr 96px', gap: 8 }}>
          <div>
            <label className="field-label">Nazwa setu</label>
            <input className="field-input" value={setName} onChange={(e) => setSetName(e.target.value)} />
          </div>
          <div>
            <label className="field-label">Język</label>
            <select className="field-select" value={language} onChange={(e) => setLanguage(e.target.value)}>
              <option value="en">EN</option>
              <option value="ja">JP</option>
              <option value="zh">ZH</option>
              <option value="pl">PL</option>
              <option value="de">DE</option>
              <option value="fr">FR</option>
            </select>
          </div>
        </div>

        {kind === 'card' && (
          <div style={{ display: 'grid', gridTemplateColumns: '1fr 1fr', gap: 8 }}>
            <div>
              <label className="field-label">Numer</label>
              <input className="field-input" value={number} onChange={(e) => setNumber(e.target.value)} placeholder="np. 199/165" />
            </div>
            <div>
              <label className="field-label">Rzadkość</label>
              <input className="field-input" value={rarity} onChange={(e) => setRarity(e.target.value)} />
            </div>
          </div>
        )}

        {/* Cardmarket ID & TCGplayer ID */}
        <div style={{ display: 'grid', gridTemplateColumns: '1fr 1fr', gap: 8 }}>
          <div>
            <label className="field-label">Cardmarket ID (opcjonalnie)</label>
            <input
              className="field-input mono"
              inputMode="numeric"
              placeholder="np. 746123"
              value={cardmarketId}
              onChange={(e) => setCardmarketId(e.target.value.replace(/\D/g, ''))}
            />
          </div>
          <div>
            <label className="field-label">TCGplayer ID (opcjonalnie)</label>
            <input
              className="field-input mono"
              inputMode="numeric"
              placeholder="np. 517045"
              value={tcgplayerId}
              onChange={(e) => setTcgplayerId(e.target.value.replace(/\D/g, ''))}
            />
          </div>
        </div>
        <div style={{ fontSize: 11.5, color: 'var(--text-muted)', marginTop: -8, lineHeight: 1.35 }}>
          Przypisanie Cardmarket ID włączy automatyczne ceny, historię wykresów i link do produktu po następnej synchronizacji cen.
        </div>

        <div style={{ display: 'grid', gridTemplateColumns: isEditing ? '1fr' : '1fr 1fr 74px', gap: 8 }}>
          <div>
            <label className="field-label">Ręczna wycena (zł, opcjonalnie)</label>
            <input className="field-input tnum" type="number" step="0.01" min="0" value={pricePln} onChange={(e) => setPricePln(e.target.value)} />
          </div>
          {!isEditing && (
            <>
              <div>
                <label className="field-label">Zakup (zł)</label>
                <input className="field-input tnum" type="number" step="0.01" min="0" value={purchasePln} onChange={(e) => setPurchasePln(e.target.value)} />
              </div>
              <div>
                <label className="field-label">Ilość</label>
                <input className="field-input tnum" type="number" min="1" max="99" value={qty} onChange={(e) => setQty(Number(e.target.value) || 1)} />
              </div>
            </>
          )}
        </div>

        <input ref={fileRef} type="file" accept="image/*" hidden onChange={(e) => setPhotoFile(e.target.files?.[0] ?? null)} />
        <button type="button" className="btn-secondary" onClick={() => fileRef.current?.click()} style={{ width: '100%' }}>
          <IconUpload size={16} />
          <span>{photoFile ? `Zdjęcie: ${photoFile.name}` : isEditing ? 'Zmień zdjęcie (opcjonalnie)' : 'Dodaj własne zdjęcie (opcjonalnie)'}</span>
        </button>

        <div style={{ display: 'flex', justifyContent: 'flex-end', gap: 8, marginTop: 4 }}>
          <button type="button" className="btn-secondary" onClick={onDismiss}>Anuluj</button>
          <button type="submit" className="btn-primary" style={{ height: 42 }}>
            {isEditing ? 'Zapisz zmiany' : 'Dodaj'}
          </button>
        </div>
      </form>
    </div>
  );
};
