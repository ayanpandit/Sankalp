import { createServer } from 'node:http'
import {
  timingSafeEqual,
  randomUUID,
  privateDecrypt,
  createDecipheriv,
} from 'node:crypto'
import fs from 'node:fs'
import { config, connect, file } from './db.mjs'
import { refresh, languages } from './quotes.mjs'

const secret = Buffer.from(process.env.ADMIN_TOKEN || '')
if (secret.length < 32)
  throw Error('Set ADMIN_TOKEN to a random value of at least 32 bytes')
let db = await connect(config.url)
let updating = false
async function configure(input = {}) {
  if (updating) throw Error()
  updating = true
  let next
  try {
    const options = {
      url: input.url || config.url,
      model: input.model || config.model,
      key: input.key || config.key,
    }
    if (options.url !== config.url) next = await connect(options.url)
    await refresh(next || db, options, !!input.force)
    if (input.force) {
      fs.writeFileSync(file + '.tmp', JSON.stringify(options), { mode: 0o600 })
      fs.renameSync(file + '.tmp', file)
      if (input.finish) await input.finish('Settings applied', options.model)
      Object.assign(config, options)
      if (next) {
        const old = db
        db = next
        next = null
        await old.end()
      }
    }
  } finally {
    updating = false
    await next?.end()
  }
}
const keyFile = '../admin/app/settings.key'
async function applyPending() {
  if (updating || !fs.existsSync(keyFile)) return
  const source = db
  const {
    rows: [job],
  } = await source.query(
    'SELECT pending,version FROM sankalp.service_settings WHERE pending IS NOT NULL',
  )
  if (!job || updating || source !== db) return
  const finish = (status, model) =>
    source.query(
      'UPDATE sankalp.service_settings SET pending=NULL,status=$1,model=COALESCE($2,model) WHERE version=$3',
      [status, model, job.version],
    )
  try {
    const { key, iv, body } = job.pending
    const aes = privateDecrypt(
      { key: fs.readFileSync(keyFile), oaepHash: 'sha256' },
      Buffer.from(key, 'base64'),
    )
    const bytes = Buffer.from(body, 'base64')
    const decoder = createDecipheriv(
      'aes-256-gcm',
      aes,
      Buffer.from(iv, 'base64'),
    )
    decoder.setAuthTag(bytes.subarray(-16))
    const options = JSON.parse(
      Buffer.concat([decoder.update(bytes.subarray(0, -16)), decoder.final()]),
    )
    await configure({ ...options, force: true, finish })
  } catch {
    await finish(
      'Validation failed. Check the database and Gemini settings.',
      null,
    )
  }
}
const checkSettings = () =>
  applyPending().catch(() => console.warn('Settings check unavailable'))
setInterval(checkSettings, 60000).unref()
checkSettings()
const refill = () =>
  configure().catch(() => console.warn('Quote refresh unavailable'))
refill()
setInterval(refill, 3600000).unref()

const validPassword = (s) =>
  typeof s === 'string' && [...s].length >= 8 && Buffer.byteLength(s) <= 64
function validate(p) {
  const instant = (n) =>
    Number.isSafeInteger(n) && n > 0 && n < 8640000000000000
  const minutes = (n) => Number.isInteger(n) && n > 0 && n <= 1440
  const text = (s) => typeof s === 'string'
  const exact = (obj, keys) => Object.keys(obj).sort().join(' ') === keys
  if (
    !exact(
      p,
      'format intervalMinutes notes quiet remindersEnabled revision tasks',
    ) ||
    (p.quiet !== null && !exact(p.quiet, 'label ring until'))
  )
    throw Error()
  if (
    !p ||
    p.format !== 2 ||
    !Number.isSafeInteger(p.revision) ||
    !minutes(p.intervalMinutes) ||
    typeof p.remindersEnabled !== 'boolean' ||
    (p.quiet &&
      (!text(p.quiet.label) ||
        !instant(p.quiet.until) ||
        typeof p.quiet.ring !== 'boolean'))
  )
    throw Error()
  for (const group of [p.tasks, p.notes]) {
    if (
      !Array.isArray(group) ||
      new Set(group.map((x) => x.id)).size !== group.length
    )
      throw Error()
    for (const x of group)
      if (!text(x.id) || !x.id || !text(x.title)) throw Error()
  }
  for (const x of p.tasks)
    if (
      !exact(
        x,
        'completedAt createdAt description done dueAt id remindBeforeMinutes title',
      ) ||
      !x.title.trim() ||
      !text(x.description) ||
      !instant(x.dueAt) ||
      (x.createdAt !== null &&
        (!instant(x.createdAt) || x.createdAt >= x.dueAt)) ||
      (x.completedAt !== null && !instant(x.completedAt)) ||
      typeof x.done !== 'boolean' ||
      !Number.isInteger(x.remindBeforeMinutes) ||
      x.remindBeforeMinutes < 1 ||
      x.remindBeforeMinutes > 525600
    )
      throw Error()
  for (const x of p.notes)
    if (!exact(x, 'body id title') || !text(x.body)) throw Error()
}

async function admin(b) {
  const token = Buffer.from(b.admin || '')
  if (token.length !== secret.length || !timingSafeEqual(token, secret))
    throw Error()
  const { id, revision, name, planner, password } = b
  switch (b.action) {
    case 'configure':
      await configure({ ...b, force: true })
      return { saved: true }
    case 'list':
      return {
        host: new URL(config.url).hostname,
        model: config.model,
        users: (
          await db.query(
            "SELECT id,name,revision,jsonb_array_length(planner->'tasks') AS tasks FROM sankalp.profiles ORDER BY name",
          )
        ).rows,
      }
    case 'open':
      return (
        await db.query(
          'SELECT id,name,revision,planner FROM sankalp.profiles WHERE id=$1',
          [id],
        )
      ).rows[0]
    case 'edit':
      validate(planner)
      if (!name.trim()) throw Error()
      return (
        await db.query(
          'UPDATE sankalp.profiles SET name=$3,planner=$4,revision=revision+1 WHERE id=$1 AND revision=$2 RETURNING revision',
          [id, revision, name, planner],
        )
      ).rows[0]
    case 'remove':
      return (
        await db.query(
          'DELETE FROM sankalp.profiles WHERE id=$1 AND revision=$2 RETURNING id',
          [id, revision],
        )
      ).rows[0]
    case 'password': {
      if (!validPassword(password)) throw Error()
      const schema = (
        await db.query(
          "SELECT quote_ident(extnamespace::regnamespace::text) AS ns FROM pg_extension WHERE extname='pgcrypto'",
        )
      ).rows[0].ns
      const sql =
        'WITH changed AS (UPDATE sankalp.profiles SET password_hash=' +
        schema +
        '.crypt($3,' +
        schema +
        ".gen_salt('bf',12)),revision=revision+1 WHERE id=$1 AND revision=$2 RETURNING id), revoked AS (DELETE FROM sankalp.sessions WHERE profile_id IN (SELECT id FROM changed)) SELECT id FROM changed"
      return (await db.query(sql, [id, revision, password])).rows[0]
    }
  }
}

async function planner(b) {
  const { action, password, token, revision } = b
  if (action === 'quotes' && languages.includes(b.language)) {
    return (
      (await db.query('SELECT sankalp.quote_feed($1) AS feed', [b.language]))
        .rows[0].feed || { lines: [] }
    )
  }
  const create = action === 'create'
  if (!['create', 'restore', 'write', 'read', 'delete'].includes(action))
    throw Error()
  if ((create || action === 'restore') && !validPassword(password))
    throw Error()
  const doc = create
    ? {
        tasks: [],
        notes: [],
        quiet: null,
        revision: 0,
        format: 2,
        remindersEnabled: true,
        intervalMinutes: 60,
      }
    : b.planner
  if (action === 'write') validate(doc)
  const result = (
    await db.query('SELECT sankalp.sync($1,$2,$3,$4,$5,$6) AS data', [
      action,
      create ? randomUUID() : b.id,
      create || action === 'restore' ? password : token,
      create ? 'Olive_' + randomUUID().slice(0, 6) : null,
      revision,
      doc,
    ])
  ).rows[0].data
  if (result.error)
    return {
      error:
        result.error === 'conflict'
          ? 'Another device saved changes. Reload before editing.'
          : 'Check your credentials or sign in again.',
    }
  return result
}

const assets = {
  '/landscape.jpg': 'dist/landscape.jpg',
  '/': 'dist/index.html',
  '/admin': 'dist/index.html',
}
let attempts = 0
setInterval(() => {
  attempts = 0
}, 60000).unref()
async function handle(req, res) {
  res.setHeader('Cache-Control', 'no-store')
  res.setHeader(
    'Content-Security-Policy',
    "default-src 'self'; frame-ancestors 'none'; base-uri 'none'; form-action 'none'",
  )
  res.setHeader('X-Content-Type-Options', 'nosniff')
  const asset = Object.hasOwn(assets, req.url)
    ? assets[req.url]
    : /^\/assets\/[a-zA-Z0-9_-]+\.(css|js)$/.test(req.url)
      ? 'dist' + req.url
      : null
  if (req.method === 'GET' && asset && fs.existsSync(asset)) {
    res.setHeader(
      'Content-Type',
      {
        jpg: 'image/jpeg',
        js: 'text/javascript',
        html: 'text/html',
        css: 'text/css',
      }[asset.split('.').at(-1)] + '; charset=utf-8',
    )
    return res.end(fs.readFileSync(asset))
  }
  res.setHeader('Content-Type', 'application/json')
  try {
    if (
      req.method !== 'POST' ||
      !['/api', '/manage'].includes(req.url) ||
      req.headers['content-type'] !== 'application/json'
    )
      throw Error()
    const chunks = []
    let size = 0
    for await (const chunk of req) {
      size += chunk.length
      if (size > 2200000) throw Error()
      chunks.push(chunk)
    }
    const b = JSON.parse(Buffer.concat(chunks))
    if (['create', 'restore'].includes(b.action) && ++attempts > 30)
      throw Error()
    const data = await (req.url === '/manage' ? admin(b) : planner(b))
    if (!data) throw Error()
    res.end(JSON.stringify(data))
  } catch {
    res.writeHead(400).end(
      JSON.stringify({
        error:
          'Request failed. Check credentials, connection and current revision.',
      }),
    )
  }
}
const port = Number(process.env.PORT || 4180)
createServer(handle).listen(port, '127.0.0.1', () =>
  console.log('Planner http://127.0.0.1:' + port),
)
