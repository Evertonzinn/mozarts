import { defineConfig } from 'vite';
import react from '@vitejs/plugin-react';
export default defineConfig({
  plugins: [react()],
  server: { proxy: { '/api': { target: 'http://127.0.0.1:18081', changeOrigin: false } } },
  preview: { proxy: { '/api': { target: 'http://127.0.0.1:18081', changeOrigin: false } } },
  build: { rollupOptions: { input: { institutional: 'index.html', access: 'acesso/index.html', proposal: 'proposta/index.html' } } }
});
