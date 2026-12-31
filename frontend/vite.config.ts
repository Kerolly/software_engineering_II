import tailwindcss from '@tailwindcss/vite'
import react from '@vitejs/plugin-react'
import { loadEnv } from 'vite'
import { defineConfig } from 'vitest/config'
import { securityHeaders } from './securityHeaders.ts'

const DEV_NONCE = 'dev'

// https://vite.dev/config/
export default defineConfig(({ mode, command, isPreview }) => {
  const emulator = loadEnv(mode, import.meta.dirname).VITE_FIREBASE_AUTH_EMULATOR_URL ?? ''
  // The dev server writes scripts and styles in the page and updates it over a WebSocket.
  const { 'Content-Security-Policy': devPolicy, ...devHeaders } = securityHeaders({
    'script-src': `'nonce-${DEV_NONCE}'`,
    'style-src': `'nonce-${DEV_NONCE}'`,
    'connect-src': `ws: ${emulator}`,
  })

  return {
    plugins: [react(), tailwindcss()],
    html: command === 'serve' && !isPreview ? { cspNonce: DEV_NONCE } : undefined,
    server: {
      // Report only: nothing stops working in development, and the console shows what production would block.
      headers: { ...devHeaders, 'Content-Security-Policy-Report-Only': devPolicy },
      proxy: {
        // The backend serves its API under /api (in production a rewrite rule of the frontend host does the same).
        '/api': 'http://localhost:8080',
      },
    },
    preview: {
      headers: securityHeaders({ 'connect-src': emulator }),
    },
    test: {
      environment: 'jsdom',
      setupFiles: './src/test/setup.ts',
    },
  }
})
