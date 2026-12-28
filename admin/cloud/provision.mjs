import { pbkdf2Sync, generateKeyPairSync } from 'node:crypto'
import { readFileSync, existsSync, writeFileSync } from 'node:fs'
import { parseEnv } from 'node:util'
import pg from '../../web/node_modules/pg/lib/index.js'

const read = (path) => readFileSync(new URL(path, import.meta.url), 'utf8')
const { ADMIN_PASSWORD, ADMIN_SALT } = parseEnv(read('../app/.env'))
if (
  !/^[a-f0-9]{64}$/.test(ADMIN_SALT) ||
  !ADMIN_PASSWORD ||
  ADMIN_PASSWORD.length < 8
)
  throw Error('Check admin/app/.env')
const keyFile = new URL('../app/settings.key', import.meta.url)
if (!existsSync(keyFile)) {
  const { privateKey } = generateKeyPairSync('rsa', { modulusLength: 3072 })
  writeFileSync(keyFile, privateKey.export({ format: 'pem', type: 'pkcs8' }), {
    mode: 0o600,
    flag: 'wx',
  })
}
const url = new URL(parseEnv(read('../../.env')).DATABASE_URL)
url.search = ''
const password = pbkdf2Sync(
  ADMIN_PASSWORD,
  ADMIN_SALT,
  600000,
  32,
  'sha256',
).toString('hex')
const client = new pg.Client({
  connectionString: url.href,
  ssl: { rejectUnauthorized: true },
})
try {
  await client.connect()
  await client.query('BEGIN')
  const existing = await client.query(
    "SELECT 1 FROM pg_roles WHERE rolname='sankalp_admin_app'",
  )
  if (!existing.rowCount)
    await client.query(
      "CREATE ROLE sankalp_admin_app LOGIN NOINHERIT NOCREATEDB NOCREATEROLE CONNECTION LIMIT 4; COMMENT ON ROLE sankalp_admin_app IS 'Sankalp mobile administration'",
    )
  const schema = (
    await client.query(
      "SELECT quote_ident(extnamespace::regnamespace::text) AS name FROM pg_extension WHERE extname='pgcrypto'",
    )
  ).rows[0].name
  await client.query(read('./manage.sql').replace('CRYPTO_SCHEMA', schema))
  await client.query("ALTER ROLE sankalp_admin_app PASSWORD '" + password + "'")
  await client.query('COMMIT')
  console.log('Admin role provisioned')
} catch (error) {
  console.error('Admin provisioning failed', error.code)
  process.exitCode = 1
} finally {
  await client.end()
}
