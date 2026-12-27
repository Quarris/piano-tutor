import { copyFileSync } from 'node:fs';
import { resolve } from 'node:path';
import { defineConfig } from 'vite';

const LIBRARY = '@claudiamatosa/homr-web';

export default defineConfig(({ mode }) => ({
  base: './',
  publicDir: `node_modules/${LIBRARY}/dist/pdfjs`,
  worker: { format: 'es' },
  // The default build of PDF.js only runs on the newest browsers, which many phones don't have yet.
  resolve: {
    alias: {
      'homr-web': resolve(`node_modules/${LIBRARY}/dist`),
      'pdfjs-dist/build': resolve('node_modules/pdfjs-dist/legacy/build'),
      'pdfjs-dist': resolve('node_modules/pdfjs-dist/legacy/build/pdf.mjs'),
    },
  },
  optimizeDeps: { exclude: [LIBRARY] },
  build: {
    target: 'es2024',
    outDir: `dist/${mode}`,
    ...(mode === 'web' ? { license: { fileName: 'licenses.txt' } } : { rolldownOptions: { input: 'app.html' } }),
  },
  plugins: [mode === 'app' && { name: 'licenses', writeBundle: () => copyFileSync('dist/web/licenses.txt', 'dist/app/licenses.txt') }],
}));
