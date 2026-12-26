import { resolve } from 'node:path';
import { defineConfig } from 'vite';

const LIBRARY = '@claudiamatosa/homr-web';

export default defineConfig({
  base: './',
  publicDir: `node_modules/${LIBRARY}/dist/pdfjs`,
  worker: { format: 'es' },
  // The default build of PDF.js only runs on the newest browsers, which many phones don't have yet.
  resolve: {
    alias: {
      'pdfjs-dist/build': resolve('node_modules/pdfjs-dist/legacy/build'),
      'pdfjs-dist': resolve('node_modules/pdfjs-dist/legacy/build/pdf.mjs'),
    },
  },
  optimizeDeps: { exclude: [LIBRARY] },
  build: { target: 'es2024', license: { fileName: 'licenses.txt' } },
});
