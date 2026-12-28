import { defineConfig } from 'vite'
import react from '@vitejs/plugin-react'

const backend = 'http://127.0.0.1:' + (process.env.PORT || 4180)
export default defineConfig({
  plugins: [react()],
  server: {
    fs: {
      deny: [
        '.env',
        '.env.*',
        '*.{crt,pem,key}',
        '**/.git/**',
        '**/.lan/**',
        '**/.runtime.json*',
      ],
    },
    proxy: { '/api': backend, '/manage': backend },
  },
  build: { target: 'chrome100' },
})
