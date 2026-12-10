import { defineConfig } from 'vitest/config';
import react from '@vitejs/plugin-react';

export default defineConfig({
  plugins: [react()],
  define: {
    global: 'globalThis',
  },
  build: {
    rollupOptions: {
      output: {
        manualChunks(id) {
          if (
            id.includes('node_modules/@livekit/protocol') ||
            id.includes('node_modules/@bufbuild')
          ) {
            return 'livekit-protocol';
          }
          if (
            id.includes('node_modules/webrtc-adapter') ||
            id.includes('node_modules/sdp-transform') ||
            id.includes('node_modules/jose')
          ) {
            return 'livekit-webrtc-deps';
          }
          if (id.includes('node_modules/livekit-client') || id.includes('node_modules/@livekit')) {
            return 'livekit-sdk';
          }
          if (
            id.includes('node_modules/@stomp/stompjs') ||
            id.includes('node_modules/sockjs-client')
          ) {
            return 'stomp-vendor';
          }
          if (
            id.includes('node_modules/react/') ||
            id.includes('node_modules/react-dom/') ||
            id.includes('node_modules/react-router-dom/') ||
            id.includes('node_modules/react-router/')
          ) {
            return 'react-vendor';
          }
          if (id.includes('node_modules/lucide-react')) {
            return 'icons-vendor';
          }
          if (id.includes('node_modules/axios') || id.includes('node_modules/zustand')) {
            return 'state-vendor';
          }
          return undefined;
        },
      },
    },
  },
  server: {
    port: 5173,
    proxy: {
      '/api': {
        target: 'http://127.0.0.1:8080',
        changeOrigin: true,
      },
      '/ws': {
        target: 'http://127.0.0.1:8080',
        changeOrigin: true,
        ws: true,
      },
      '/oauth2': {
        target: 'http://127.0.0.1:8080',
        changeOrigin: true,
      },
      '/login/oauth2': {
        target: 'http://127.0.0.1:8080',
        changeOrigin: true,
      },
    },
  },
  test: {
    globals: true,
    environment: 'jsdom',
    setupFiles: ['./src/testSetup.ts'],
  },
});
