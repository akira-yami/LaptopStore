import react from '@vitejs/plugin-react';
import * as path from 'path';
import { defineConfig, loadEnv } from 'vite';

const DEFAULT_ASSET_BASE_URL = 'https://laptopstore-media.ladux-media.workers.dev';

export default defineConfig(({ mode }) => {
  const env = loadEnv(mode, __dirname, 'VITE_');
  const assetBaseUrl = (env.VITE_ASSET_BASE_URL || DEFAULT_ASSET_BASE_URL).replace(/\/+$/, '');

  return {
    plugins: [react()],
    define: {
      'import.meta.env.VITE_ASSET_BASE_URL': JSON.stringify(assetBaseUrl),
    },
    resolve: {
      alias: {
        '@': path.resolve(__dirname, './src'),
      },
    },
    server: {
      port: 5173,
      proxy: {
        '/api': {
          target: 'http://localhost:8081',
          changeOrigin: true,
        },
        // Giữ tương thích với URL /uploads cũ. API chuyển hướng sang CDN.
        '/uploads': {
          target: 'http://localhost:8081',
          changeOrigin: true,
        },
        '/oauth2': {
          target: 'http://localhost:8081',
          changeOrigin: true,
          xfwd: true,
        },
        '/login/oauth2': {
          target: 'http://localhost:8081',
          changeOrigin: true,
          xfwd: true,
        },
      },
    },
  };
});
