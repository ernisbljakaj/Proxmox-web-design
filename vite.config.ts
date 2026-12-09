import { defineConfig, loadEnv } from 'vite'
import react from '@vitejs/plugin-react'

export default defineConfig(({ mode }) => {
  const env = loadEnv(mode, process.cwd(), 'VIRTUDESK_')
  const target = env.VIRTUDESK_BACKEND_URL || 'http://localhost:8080'
  return { plugins: [react()], server: { proxy: { '/api': { target, changeOrigin: true, ws: true } } } }
})
