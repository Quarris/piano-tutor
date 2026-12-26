import { defineConfig } from 'vite';

const LIBRARY = '@claudiamatosa/homr-web';

export default defineConfig({
  base: './',
  publicDir: `node_modules/${LIBRARY}/dist/pdfjs`,
  worker: { format: 'es' },
  optimizeDeps: { exclude: [LIBRARY] },
  build: { target: 'es2024', license: { fileName: 'licenses.txt' } },
});
