import { defineConfig } from 'vite'
import react from '@vitejs/plugin-react'

export default defineConfig({
  plugins: [react()],
  server: {
    port: 5174, // file-upload-demo uses 5173
    strictPort: true,
    proxy: {
      '/api': 'http://localhost:8090',
    },
  },
})
