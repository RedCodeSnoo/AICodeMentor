import { defineConfig } from 'vite'
import react from '@vitejs/plugin-react'

export default defineConfig({
  plugins: [react()],
  base: './',
  server: {
    proxy: {
      // Si le front appelle '/api', redirige-le vers le backend
      '/api': {
        target: 'http://localhost:7001', // L'adresse de votre Helidon
        changeOrigin: true,
      }
    }
  }
})