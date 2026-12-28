import { createPublicKey } from 'node:crypto'
import { defineConfig } from 'vite'
import react from '@vitejs/plugin-react'
import { readFileSync } from 'node:fs'
import { parseEnv } from 'node:util'

function mobileTarget() {
  const { ADMIN_SALT: salt } = parseEnv(
    readFileSync('../admin/app/.env', 'utf8'),
  )
  const url = new URL(parseEnv(readFileSync('../.env', 'utf8')).DATABASE_URL)
  if (
    !/^[a-f0-9]{64}$/.test(salt) ||
    !/^ep-[a-z0-9-]+[.][a-z0-9.-]+[.]neon[.]tech$/.test(url.hostname) ||
    !/^\/[\w-]+$/.test(url.pathname)
  )
    throw Error('Invalid mobile target')
  const publicKey = createPublicKey(
    readFileSync('../admin/app/settings.key'),
  ).export({ format: 'jwk' })
  return {
    name: 'sankalp-admin',
    config() {
      return { define: { __MOBILE__: JSON.stringify({ salt, publicKey }) } }
    },
    generateBundle() {
      this.emitFile({
        type: 'asset',
        fileName: 'neon.json',
        source: JSON.stringify({ host: url.hostname, path: url.pathname }),
      })
    },
  }
}
const backend = 'http://127.0.0.1:' + (process.env.PORT || 4180)
export default defineConfig(({ mode, command }) => {
  const mobile = mode === 'mobile' && command === 'build'
  return {
    plugins: [react(), mobile && mobileTarget()],
    define: mobile ? {} : { __MOBILE__: 'null' },
    server: {
      fs: {
        deny: [
          '.env',
          '.env.*',
          '*.{crt,pem,key}',
          '**/.git/**',
          '**/.runtime.json*',
        ],
      },
      proxy: { '/api': backend, '/manage': backend },
    },
    build: { target: 'chrome100' },
  }
})
