import { randomBytes } from 'node:crypto'
import { spawnSync } from 'node:child_process'
import { existsSync, readFileSync, renameSync, writeFileSync } from 'node:fs'
import { parseEnv } from 'node:util'

const here = import.meta.url
const properties = new URL('./client.properties', here)
const read = path => readFileSync(path, 'utf8')

function sql(url, input, variables = {}) {
  const { status, stderr, stdout } = spawnSync('psql', ['-XqAtw', '-v', 'ON_ERROR_STOP=1'], {
    env: {
      PATH: process.env.PATH,
      PGHOST: url.hostname,
      PGDATABASE: url.pathname.slice(1),
      PGUSER: decodeURIComponent(url.username),
      PGPASSWORD: decodeURIComponent(url.password),
      PGCONNECT_TIMEOUT: '12',
      PGSSLMODE: 'verify-full',
      PGSSLROOTCERT: existsSync('/etc/ssl/cert.pem') ? '/etc/ssl/cert.pem' : 'system',
      PGCHANNELBINDING: 'require',
      ...variables,
    },
    input,
    encoding: 'utf8',
    timeout: 45000,
  })
  if (status !== 0) {
    // Never print raw connection errors, SQL text or credentials.
    const diagnostic = stderr?.split('\n').find(line => line.includes('ERROR:'))
    const issue = diagnostic?.match(/Unsafe client role privileges|Unrelated schema already exists|permission denied|already exists/)
    throw new Error(issue?.[0] ?? 'Check psql 17+, network, TLS, credentials and database privileges.')
  }
  return stdout.trim()
}

function provision() {
  const owner = new URL(parseEnv(read(new URL('../../../.env', here))).DATABASE_URL)
  if (owner.protocol !== 'postgresql:' || !owner.hostname.endsWith('.neon.tech') ||
      !owner.username || !owner.password || owner.port || !/^\/[\w-]+$/.test(owner.pathname)) {
    throw new Error('Expected a Neon PostgreSQL owner URL in .env.')
  }

  const client = new URL('postgresql://sankalp_client@' + owner.hostname + owner.pathname + '?sslmode=require')
  const existing = sql(owner, "SELECT to_regrole('sankalp_client') IS NOT NULL;") === 't'
  if (existing) {
    const previous = existsSync(properties) && new URL(parseEnv(read(properties)).CLIENT_URL)
    if (!previous || previous.hostname !== owner.hostname || previous.pathname !== owner.pathname ||
        previous.username !== client.username || !/^[a-f0-9]{64}$/.test(previous.password)) {
      throw new Error('Restore matching client.properties for this database before provisioning again.')
    }
    client.password = previous.password
    sql(client, 'SELECT 1;')
  } else {
    client.password = randomBytes(32).toString('hex')
  }
  sql(owner, String.raw`\getenv client_password SANKALP_PASSWORD
\getenv new_role SANKALP_NEW_ROLE
` + read(new URL('./schema.sql', here)), {
    SANKALP_PASSWORD: client.password,
    SANKALP_NEW_ROLE: existing ? 'false' : 'true',
  })
  const staged = new URL('./client.properties.' + randomBytes(8).toString('hex'), here)
  writeFileSync(staged, 'CLIENT_URL=' + client.href + '\n', { mode: 0o600, flag: 'wx' })
  renameSync(staged, properties)
  sql(client, read(new URL('./verify.sql', here)))
  console.log('Sankalp schema ready. Restricted client checks passed. Rebuild the private APK.')
}

try {
  provision()
} catch (error) {
  const safe = error.constructor === Error && !error.code
  console.error('Provisioning failed.', safe ? error.message : 'Check .env, client.properties and local file permissions.')
  process.exitCode = 1
}
