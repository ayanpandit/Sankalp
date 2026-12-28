import pg from 'pg'
import fs from 'node:fs'
export const file = '.runtime.json'
export const config = {
  url: process.env.DATABASE_URL,
  key: process.env.GEMINI_API_KEY,
  model: 'gemini-flash-lite-latest',
  ...JSON.parse(fs.existsSync(file) ? fs.readFileSync(file) : '{}'),
}
export async function connect(url) {
  const u = new URL(url)
  if (
    u.protocol !== 'postgresql:' ||
    !/^ep-[a-z0-9-]+[.][a-z0-9.-]+[.]neon[.]tech$/.test(u.hostname)
  )
    throw Error()
  u.search = ''
  const pool = new pg.Pool({
    connectionString: u.href,
    ssl: { rejectUnauthorized: true },
    max: 4,
    connectionTimeoutMillis: 10000,
  })
  pool.on('error', () => console.warn('Database disconnected'))
  try {
    await pool.query('SELECT id FROM sankalp.profiles LIMIT 0')
    await pool.query(fs.readFileSync('feed.sql', 'utf8'))
    return pool
  } catch (e) {
    await pool.end()
    throw e
  }
}
