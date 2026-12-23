import { defineConfig } from 'vite';
import preact from '@preact/preset-vite';
import { VitePWA } from 'vite-plugin-pwa';

function formatBuildTimestamp(d: Date): string {
  const parts = new Intl.DateTimeFormat('pl-PL', {
    timeZone: 'Europe/Warsaw',
    day: '2-digit',
    month: '2-digit',
    year: 'numeric',
    hour: '2-digit',
    minute: '2-digit',
    hour12: false,
  }).formatToParts(d);
  const get = (t: string) => parts.find((p) => p.type === t)?.value ?? '';
  return `${get('day')}.${get('month')}.${get('year')} · ${get('hour')}:${get('minute')}`;
}

// Build output goes to /docs so GitHub Pages can serve the active web branch from folder /docs.
export default defineConfig({
  base: '/PokeVault/',
  build: { outDir: 'docs', emptyOutDir: true },
  define: {
    __BUILD_TIMESTAMP__: JSON.stringify(formatBuildTimestamp(new Date())),
  },
  plugins: [
    preact(),
    VitePWA({
      strategies: 'injectManifest',
      srcDir: 'src',
      filename: 'sw.ts',
      registerType: 'autoUpdate',
      includeAssets: [
        'apple-touch-icon.png',
        'favicon.png',
        'favicon-32x32.png',
        'favicon-16x16.png',
        'fallback-logo.png',
        'pokevault-logo.png',
      ],
      manifest: {
        name: 'PokéVault',
        short_name: 'PokéVault',
        description: 'Kolekcja kart Pokémon TCG',
        lang: 'pl',
        start_url: '/PokeVault/',
        scope: '/PokeVault/',
        display: 'standalone',
        orientation: 'any',
        background_color: '#000000',
        theme_color: '#000000',
        icons: [
          { src: 'icon-192.png', sizes: '192x192', type: 'image/png', purpose: 'any' },
          { src: 'icon-512.png', sizes: '512x512', type: 'image/png', purpose: 'any' },
          { src: 'icon-512-maskable.png', sizes: '512x512', type: 'image/png', purpose: 'maskable' },
        ],
      },
      injectManifest: {
        globPatterns: ['**/*.{js,css,html,png,svg,webp,webmanifest}'],
      },
    }),
  ],
  test: { environment: 'node' },
});
