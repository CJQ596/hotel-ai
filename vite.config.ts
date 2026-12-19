import { fileURLToPath, URL } from 'node:url'
import { defineConfig } from 'vite'
import vue from '@vitejs/plugin-vue'

const ports: Record<string, number> = { web: 5173, admin: 5174, cleaner: 5175 }

export default defineConfig(({ mode }) => ({
  root: 'hotel-' + mode,
  envDir: process.cwd(),
  cacheDir: 'node_modules/.vite-' + mode,
  preview: { port: ports[mode], strictPort: true },
  plugins: [vue()],
  resolve: {
    alias: {
      '@': fileURLToPath(new URL('./packages/shared/src', import.meta.url))
    }
  },
  server: {
    port: ports[mode],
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
