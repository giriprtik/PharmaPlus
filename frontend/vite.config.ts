import { defineConfig } from 'vitest/config'
import react from '@vitejs/plugin-react'

// Dev server proxies the backend so the browser sees ONE origin (localhost:5173).
// Session cookie (SameSite=Strict) and CSRF then work exactly as in production, with no CORS.
// 127.0.0.1, not "localhost": Node may resolve localhost to IPv6 (::1), but the backend listens on IPv4 only.
const backend = 'http://127.0.0.1:8080'

export default defineConfig({
  plugins: [react()],
  server: {
    port: 5173,
    strictPort: true,
    proxy: {
      '/api': { target: backend },
      '/actuator': { target: backend },
    },
  },
  build: {
    // The startup bundle (React, router, antd core, i18n, query) is ~970 kB / ~315 kB gzipped; every screen is its own
    // lazy chunk (Step 7, F-FE3). Warn only if the startup bundle grows past 1 MB, then look at F-FE8 (vendor chunk).
    chunkSizeWarningLimit: 1000,
  },
  test: {
    environment: 'jsdom',          // gives tests document.cookie, like a browser
    setupFiles: ['./src/test/setup.ts'],
    testTimeout: 15_000,
  },
})