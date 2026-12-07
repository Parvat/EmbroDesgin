import { defineConfig } from 'vite';
import react from '@vitejs/plugin-react';

// The built app goes into the server's static folder, so the server serves it at /.
export default defineConfig({
  plugins: [react()],
  build: { outDir: '../server/src/main/resources/static', emptyOutDir: true },
  server: { proxy: { '/api': 'http://localhost:8080' } },
  test: { environment: 'jsdom', globals: true, setupFiles: ['src/test-setup.ts'] },
});
