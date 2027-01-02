export const CUSTOM_MODULE_PACK_GUIDE_MD = `# PokéVault — Wytyczne tworzenia i importu paczek kart (.zip)

Ten dokument opisuje specyfikację paczek modułów \`.zip\` obsługiwanych przez **PokéVault** (Android i Web), strukturę plików JSON oraz sposób importowania i aktualizowania własnych modułów.

## 1. Źródło oficjalnych modułów (przykład)

- Manifest katalogu: \`https://vbagieta.github.io/pokevault-assets/manifest.json\`
- Ceny Cardmarket (CORS \`*\`): \`https://vbagieta.github.io/cradmarket-prices/prices.json\`
- Historia cen Cardmarket (gzip): \`https://vbagieta.github.io/cradmarket-prices/history/index.json\`

## 2. Struktura archiwum ZIP

Pliki JSON muszą znajdować się bezpośrednio w głównym katalogu (root) archiwum \`.zip\`, a grafiki w katalogu \`images/\`:

\`\`\`text
moj_modul.zip
├── manifest.json
├── set_info.json
├── card_info.json
├── sealed_info.json   (opcjonalne)
└── images/
    ├── MYSET_set_logo.webp
    ├── MYSET_card_001.webp
    └── MYSET_sealed_box.webp
\`\`\`

> **Ważne:** pakuj zawartość katalogu (pliki JSON + \`images/\`), nie folder nadrzędny.

## 3. \`manifest.json\`

\`\`\`json
{
  "moduleId": "CUSTOM_MY_ERA",
  "builtAt": "2026-12-30T12:00:00Z",
  "schemaVersion": "1.0.0",
  "counts": {
    "sets": 1,
    "cardsTotal": 2,
    "cardsMapped": 1,
    "sealedTotal": 1,
    "sealedMapped": 1
  }
}
\`\`\`

## 4. \`set_info.json\`, \`card_info.json\`, \`sealed_info.json\`

- Każda karta i produkt dziedziczą język (\`en\`, \`ja\`/\`jp\`, \`zh\`, itd.) z dopasowanego seta.
- \`cardmarketId\` oraz \`tcgplayerId\` to numeryczne ID z URL produktu.
- Brakujący plik graficzny nie przerywa importu — podstawiany jest placeholder.
- Ścieżki z \`../\` są blokowane (ochrona przed ZIP slip).
`;
