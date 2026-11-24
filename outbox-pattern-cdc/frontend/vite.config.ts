import { defineConfig } from 'vite'
import react from '@vitejs/plugin-react'

export default defineConfig({
  plugins: [react()],
  server: {
    port: 5175, // file-upload-demo uses 5173, outbox-pattern-table uses 5174
    strictPort: true,
    proxy: {
      '/api': 'http://localhost:8091',
    },
  },
})
