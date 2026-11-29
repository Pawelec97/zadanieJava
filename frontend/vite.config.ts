import react from '@vitejs/plugin-react'
import { defineConfig } from 'vite'

// https://vite.dev/config/
export default defineConfig({
  plugins: [react()],
  server: {
    // Lokalny dev: ta sama reguła co nginx w kontenerze — /api idzie do backendu.
    proxy: {
      '/api': 'http://localhost:8080',
    },
  },
})
