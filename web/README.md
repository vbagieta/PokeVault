# PokéVault Web

Wersja webowa aplikacji PokéVault (design 1:1 z Android v2.0.0 na ekranach mobilnych `< 1024px` + dedykowane **Desktop UI** na ekranach `>= 1024px`).

## Funkcje
- Kolekcja kart i produktów sealed (przechowywana lokalnie w IndexedDB).
- Sety, globalne wyszukiwanie, grupowanie wariantów druku i checklisty.
- Wykres wartości portfela (splajn Fritscha–Carlsona, zakresy `7D`, `1M`, `3M`, `MAX`).
- Katalogi er online (`https://vbagieta.github.io/pokevault-assets/manifest.json`) oraz import lokalnych archiwów `.zip`.
- Ceny z `https://vbagieta.github.io/cradmarket-prices/prices.json` (w tym wbudowany kurs `eur_pln`).
- Skaner kart (WebRTC kamera + upload/drag-and-drop zdjęcia, 64-bit dHash + lazy `tesseract.js` OCR).
- Backup JSON v4 kompatybilny z aplikacją Android PokéVault.
- Wsparcie Chrome, Safari (iOS/macOS) i PC (PWA).

## Uruchomienie lokalne

```bash
cd web
npm install
npm run dev      # http://localhost:5173
npm run build    # build produkcyjny do web/dist
npm run preview  # podgląd buildu produkcyjnego
```

*(W Windows PowerShell z zablokowanymi skryptami `.ps1` użyj `npm.cmd`.)*

## Deploy na GitHub Pages

Repozytorium zawiera gotowy workflow [`.github/workflows/deploy-web.yml`](../.github/workflows/deploy-web.yml), który automatycznie buduje katalog `web/` i publikuje `web/dist` na GitHub Pages po każdym pushu do gałęzi `main` zmieniającym pliki w `web/` (lub ręcznie przez `workflow_dispatch`).

Aby uruchomić publikację:
1. Wypchnij zmiany (`.github/workflows/deploy-web.yml` oraz `web/`) na gałąź `main`.
2. W repozytorium na GitHubie przejdź do **Settings → Pages**.
3. W sekcji **Build and deployment → Source** wybierz **GitHub Actions**.
4. Po zakończeniu akcji strona będzie dostępna pod adresem:
   `https://vbagieta.github.io/PokeVault/`
