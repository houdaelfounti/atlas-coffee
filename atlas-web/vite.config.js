import { defineConfig } from 'vite'
import vue from '@vitejs/plugin-vue'

export default defineConfig({
  plugins: [vue()],
  server: {
    // The gateway's CORS rule allows exactly http://localhost:5173, so never fall back to another port.
    port: 5173,
    strictPort: true,
  },
})
