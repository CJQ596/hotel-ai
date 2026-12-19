import { fileURLToPath, URL } from 'node:url'
import { defineConfig } from 'vite'
import vue from '@vitejs/plugin-vue'

export default defineConfig(({ mode }) => ({
  root: 'hotel-' + mode,
  envDir: process.cwd(),
  plugins: [vue()],
  resolve: {
    alias: {
      '@': fileURLToPath(new URL('./packages/shared/src', import.meta.url))
    }
  },
  server: {
    port: 5173 + ['web', 'admin', 'cleaner'].indexOf(mode),
    strictPort: true,
    proxy: {
      '/gateway': {
        target: process.env.HOTEL_API || 'http://127.0.0.1:8080',
        changeOrigin: true,
        rewrite: path => path.replace(/^\/gateway/, '')
      }
    }
  }
}))
