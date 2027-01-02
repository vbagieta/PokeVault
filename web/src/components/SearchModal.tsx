import React, { useMemo, useState } from 'react';
import type { CardCatalogEntity, SealedProductEntity, VaultPrefs } from '../domain/types';
import { effectiveCardPricePln, effectiveSealedPricePln, languageShortBadge } from '../domain/models';
import { formatPrice } from '../utils/formatters';
import { MediaImage } from './MediaImage';
import { IconClose, IconSearch } from './Icons';

interface SearchModalProps {
  allCards: CardCatalogEntity[];
  allSealed: SealedProductEntity[];
  prefs: VaultPrefs;
  mediaVersion: number;
  onSelectCard: (card: CardCatalogEntity) => void;
  onSelectSealed: (sealed: SealedProductEntity) => void;
  onDismiss: () => void;
}

export const SearchModal: React.FC<SearchModalProps> = ({
  allCards,
  allSealed,
  prefs,
  mediaVersion,
  onSelectCard,
  onSelectSealed,
  onDismiss,
}) => {
  const [query, setQuery] = useState('');
  const [scope, setScope] = useState<'ALL' | 'CARDS' | 'SEALED'>('ALL');

  const results = useMemo(() => {
    const q = query.trim().toLowerCase();
    if (!q) return { cards: [] as CardCatalogEntity[], sealed: [] as SealedProductEntity[] };
    const cards =
      scope === 'SEALED'
        ? []
        : allCards
            .filter(
              (c) =>
                c.name.toLowerCase().includes(q) ||
                c.displayNumber.toLowerCase().includes(q) ||
                c.localId.toLowerCase().includes(q) ||
                c.setName.toLowerCase().includes(q)
            )
            .slice(0, 60);
    const sealed =
      scope === 'CARDS'
        ? []
        : allSealed
            .filter((s) => s.name.toLowerCase().includes(q) || s.setName.toLowerCase().includes(q))
            .slice(0, 40);
    return { cards, sealed };
  }, [query, scope, allCards, allSealed]);

  return (
    <div className="sheet-overlay" onClick={(e) => e.target === e.currentTarget && onDismiss()}>
      <div className="sheet-panel" style={{ maxWidth: 820 }}>
        <div style={{ display: 'flex', alignItems: 'center', gap: 10, marginBottom: 12 }}>
          <div className="search-bar" style={{ marginBottom: 0 }}>
            <IconSearch size={18} className="muted-text" />
            <input
              autoFocus
              value={query}
              onChange={(e) => setQuery(e.target.value)}
              placeholder="Szukaj karty, numeru (np. 199/165) lub produktu…"
            />
            {query && (
              <button onClick={() => setQuery('')} aria-label="Wyczyść">
                <IconClose size={16} className="muted-text" />
              </button>
            )}
          </div>
          <button className="icon-circle-btn" onClick={onDismiss} aria-label="Zamknij">
            <IconClose size={19} />
          </button>
        </div>

        <div className="segmented" style={{ maxWidth: 380, marginBottom: 16 }}>
          <button className={`segmented-btn ${scope === 'ALL' ? 'active' : ''}`} onClick={() => setScope('ALL')}>
            Wszystko
          </button>
          <button className={`segmented-btn ${scope === 'CARDS' ? 'active' : ''}`} onClick={() => setScope('CARDS')}>
            Karty
          </button>
          <button className={`segmented-btn ${scope === 'SEALED' ? 'active' : ''}`} onClick={() => setScope('SEALED')}>
            Produkty
          </button>
        </div>

        {!query.trim() ? (
          <div style={{ textAlign: 'center', padding: '48px 16px', color: 'var(--text-muted)' }}>
            Wpisz nazwę karty, numer lub nazwę produktu, aby przeszukać zainstalowane katalogi.
          </div>
        ) : results.cards.length === 0 && results.sealed.length === 0 ? (
          <div style={{ textAlign: 'center', padding: '48px 16px', color: 'var(--text-muted)' }}>
            Brak wyników dla „{query}”.
          </div>
        ) : (
          <div style={{ display: 'flex', flexDirection: 'column', gap: 18 }}>
            {results.cards.length > 0 && (
              <div>
                <div style={{ fontSize: 12, fontWeight: 600, color: 'var(--text-muted)', marginBottom: 8 }}>
                  Karty ({results.cards.length})
                </div>
                <div className="cards-grid" style={{ '--cols': 3, '--cols-lg': 4, '--cols-xl': 4 } as React.CSSProperties}>
                  {results.cards.map((c) => {
                    const price = effectiveCardPricePln(c, 'NORMAL', prefs.eurPlnRate, prefs.priceMetricMode, prefs.usdPlnRate, prefs.priceSourceMode);
                    return (
                      <button
                        key={c.cardId}
                        className="item-tile"
                        onClick={() => {
                          onSelectCard(c);
                          onDismiss();
                        }}
                      >
                        <div className="card-artwork-box">
                          <MediaImage rawUrl={c.imageUrl} customKey={`card|${c.cardId}`} tcgplayerId={c.tcgplayerProductId} alt={c.name} mediaVersion={mediaVersion} />
                          <span className="tile-badge-lang">{languageShortBadge(c.language)}</span>
                        </div>
                        <div className="tile-name">{c.name}</div>
                        <div className="tile-meta">{c.setName} · {c.displayNumber}</div>
                        <div className={`tile-price tnum ${price == null ? 'muted' : ''}`}>
                          {price != null ? formatPrice(price) : 'Brak ceny'}
                        </div>
                      </button>
                    );
                  })}
                </div>
              </div>
            )}

            {results.sealed.length > 0 && (
              <div>
                <div style={{ fontSize: 12, fontWeight: 600, color: 'var(--text-muted)', marginBottom: 8 }}>
                  Produkty ({results.sealed.length})
                </div>
                <div className="sealed-grid" style={{ gridTemplateColumns: 'repeat(auto-fill, minmax(150px, 1fr))' }}>
                  {results.sealed.map((s) => {
                    const price = effectiveSealedPricePln(s, prefs.eurPlnRate, prefs.priceMetricMode, prefs.usdPlnRate, prefs.priceSourceMode);
                    const plate = prefs.whiteboxColors[s.sealedId] || '#e8e8ed';
                    return (
                      <button
                        key={s.sealedId}
                        className="item-tile"
                        onClick={() => {
                          onSelectSealed(s);
                          onDismiss();
                        }}
                      >
                        <div className="sealed-artwork-box" style={{ background: plate }}>
                          <MediaImage rawUrl={s.imageUrl} customKey={`sealed|${s.sealedId}`} tcgplayerId={s.tcgplayerProductId} alt={s.name} mediaVersion={mediaVersion} />
                          <span className="tile-badge-lang">{languageShortBadge(s.language)}</span>
                        </div>
                        <div className="tile-name">{s.name}</div>
                        <div className="tile-meta">{s.setName}</div>
                        <div className={`tile-price tnum ${price == null ? 'muted' : ''}`}>
                          {price != null ? formatPrice(price) : 'Brak ceny'}
                        </div>
                      </button>
                    );
                  })}
                </div>
              </div>
            )}
          </div>
        )}
      </div>
    </div>
  );
};
