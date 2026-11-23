import { defineConfig } from 'vite'
import react from '@vitejs/plugin-react'

export default defineConfig({
  plugins: [react()],
  server: {
    port: 5173,
    strictPort: true, // must match the bucket CORS origin
    proxy: {
      '/api': 'http://localhost:8080',
    },
  },
})
