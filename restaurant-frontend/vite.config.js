import react from '@vitejs/plugin-react'
import { defineConfig } from 'vite'
import mkcert from 'vite-plugin-mkcert'

// https://vite.dev/config/
export default defineConfig({
  // mkcert() makes the dev server speak HTTPS with a certificate your browser trusts.
  // The login cookie is "Secure", so the frontend must be served over HTTPS too.
  plugins: [react(), mkcert()],
  server: {
    https: {}, // IMPORTANT (lab). Newer Vite versions do not need it, but it does no harm.
    port: 3001, // Must match app.cors.allowed-origins in the backend: https://localhost:3001
    strictPort: true, // Fail instead of silently moving to another port (CORS would then block every request)
  },
})
