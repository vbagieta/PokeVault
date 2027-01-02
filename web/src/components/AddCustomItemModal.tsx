import React, { useRef, useState } from 'react';
import type { CardCatalogEntity, CardCondition, CardVariant, SealedProductEntity } from '../domain/types';
import { saveCustomImageBlob } from '../utils/media';
import { IconClose, IconUpload } from './Icons';

interface AddCustomItemModalProps {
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

export const AddCustomItemModal: React.FC<AddCustomItemModalProps> = ({
  onSaveCard,
  onSaveSealed,
  onMediaChanged,
  onDismiss,
}) => {
  const [kind, setKind] = useState<'card' | 'sealed'>('card');
  const [name, setItemName] = useState('');
  const [setName, setSetName] = useState('Custom');
  const [language, setLanguage] = useState('en');
  const [number, setNumber] = useState('');
  const [rarity, setRarity] = useState('Rare');
  const [pricePln, setPricePln] = useState('');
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
    const id = `${kind === 'card' ? 'custom' : 'custom_sealed'}_${Date.now()}`;

    if (photoFile) {
      await saveCustomImageBlob(kind, id, photoFile);
      onMediaChanged();
    }

    if (kind === 'card') {
      await onSaveCard(
        {
          cardId: id,
          setId: 'custom',
          setName: setName.trim() || 'Custom',
          localId: number.trim() || '',
          setCardCount: 0,
          displayNumber: number.trim() || '—',
          name: cleanName,
          rarity: rarity.trim() || 'Custom',
          category: 'Pokemon',
          imageUrl: null,
          hasNormal: true,
          hasHolo: true,
          hasReverse: true,
          hasFirstEdition: false,
          priceUpdatedAt: Date.now(),
          manualPricePln: manual > 0 ? manual : null,
          language,
          apiCardId: id,
        },
        { variant: 'NORMAL', condition: 'NM', quantity: Math.max(1, qty), purchasePricePln: purchase }
      );
    } else {
      await onSaveSealed(
        {
          sealedId: id,
          setId: 'custom',
          setName: setName.trim() || 'Custom',
          setCode: 'CUSTOM',
          name: cleanName,
          imageUrl: null,
          priceUpdatedAt: Date.now(),
          manualPricePln: manual > 0 ? manual : null,
          language,
        },
        { condition: 'NM', quantity: Math.max(1, qty), purchasePricePln: purchase }
      );
    }
    onDismiss();
  };

  return (
    <div className="modal-backdrop" onClick={onDismiss}>
      <form className="dialog-card" onClick={(e) => e.stopPropagation()} onSubmit={handleSubmit}>
        <div style={{ display: 'flex', justifyContent: 'space-between', alignItems: 'center' }}>
          <h3 style={{ margin: 0, fontSize: 18 }}>Dodaj własną pozycję</h3>
          <button type="button" className="icon-circle-btn sm" onClick={onDismiss}>
            <IconClose size={16} />
          </button>
        </div>

        <div className="segmented">
          <button type="button" className={`segmented-btn ${kind === 'card' ? 'active' : ''}`} onClick={() => setKind('card')}>
            Karta
          </button>
          <button type="button" className={`segmented-btn ${kind === 'sealed' ? 'active' : ''}`} onClick={() => setKind('sealed')}>
            Produkt (Sealed)
          </button>
        </div>

        <div>
          <label className="field-label">Nazwa *</label>
          <input className="field-input" required value={name} onChange={(e) => setItemName(e.target.value)} placeholder="np. Charizard ex" />
        </div>

        <div style={{ display: 'grid', gridTemplateColumns: '1fr 90px', gap: 8 }}>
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

        <div style={{ display: 'grid', gridTemplateColumns: '1fr 1fr 74px', gap: 8 }}>
          <div>
            <label className="field-label">Wycena (zł)</label>
            <input className="field-input tnum" type="number" step="0.01" min="0" value={pricePln} onChange={(e) => setPricePln(e.target.value)} />
          </div>
          <div>
            <label className="field-label">Zakup (zł)</label>
            <input className="field-input tnum" type="number" step="0.01" min="0" value={purchasePln} onChange={(e) => setPurchasePln(e.target.value)} />
          </div>
          <div>
            <label className="field-label">Ilość</label>
            <input className="field-input tnum" type="number" min="1" max="99" value={qty} onChange={(e) => setQty(Number(e.target.value) || 1)} />
          </div>
        </div>

        <input ref={fileRef} type="file" accept="image/*" hidden onChange={(e) => setPhotoFile(e.target.files?.[0] ?? null)} />
        <button type="button" className="btn-secondary" onClick={() => fileRef.current?.click()} style={{ width: '100%' }}>
          <IconUpload size={16} />
          <span>{photoFile ? `Zdjęcie: ${photoFile.name}` : 'Dodaj własne zdjęcie (opcjonalnie)'}</span>
        </button>

        <div style={{ display: 'flex', justifyContent: 'flex-end', gap: 8, marginTop: 4 }}>
          <button type="button" className="btn-secondary" onClick={onDismiss}>Anuluj</button>
          <button type="submit" className="btn-primary" style={{ height: 42 }}>Dodaj</button>
        </div>
      </form>
    </div>
  );
};
