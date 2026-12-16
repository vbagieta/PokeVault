import { defineConfig } from 'vite';
import preact from '@preact/preset-vite';
import { VitePWA } from 'vite-plugin-pwa';

// Build output goes to /docs so GitHub Pages can serve branch "safari" from folder /docs.
export default defineConfig({
  base: '/PokeVault/',
  build: { outDir: 'docs', emptyOutDir: true },
  plugins: [
    preact(),
    VitePWA({
      registerType: 'autoUpdate',
      includeAssets: ['apple-touch-icon.png', 'fallback-logo.png'],
      manifest: {
        name: 'PokeVault',
        short_name: 'PokeVault',
        description: 'Kolekcja kart Pokémon TCG',
        start_url: '/PokeVault/',
        scope: '/PokeVault/',
        display: 'standalone',
        background_color: '#000000',
        theme_color: '#000000',
        icons: [
          { src: 'icon-192.png', sizes: '192x192', type: 'image/png' },
          { src: 'icon-512.png', sizes: '512x512', type: 'image/png', purpose: 'any maskable' },
        ],
      },
      workbox: { globPatterns: ['**/*.{js,css,html,png,svg,webp}'] },
    }),
  ],
  test: { environment: 'node' },
});
