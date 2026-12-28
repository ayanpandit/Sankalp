const target = __MOBILE__
export const mobile = Boolean(target)
const encoder = new TextEncoder()
export async function derive(password) {
  const key = await crypto.subtle.importKey(
    'raw',
    encoder.encode(password),
    'PBKDF2',
    false,
    ['deriveBits'],
  )
  const bits = await crypto.subtle.deriveBits(
    {
      name: 'PBKDF2',
      hash: 'SHA-256',
      salt: encoder.encode(target.salt),
      iterations: 600000,
    },
    key,
    256,
  )
  return Array.from(new Uint8Array(bits), (n) =>
    n.toString(16).padStart(2, '0'),
  ).join('')
}
async function seal(data) {
  const rsa = { name: 'RSA-OAEP', hash: 'SHA-256' }
  const publicKey = await crypto.subtle.importKey(
    'jwk',
    target.publicKey,
    rsa,
    false,
    ['wrapKey'],
  )
  const key = await crypto.subtle.generateKey(
    { name: 'AES-GCM', length: 256 },
    true,
    ['encrypt'],
  )
  const iv = crypto.getRandomValues(new Uint8Array(12))
  const encode = (bytes) => btoa(String.fromCharCode(...new Uint8Array(bytes)))
  const body = await crypto.subtle.encrypt(
    { name: 'AES-GCM', iv },
    key,
    encoder.encode(JSON.stringify(data)),
  )
  return {
    body: encode(body),
    iv: encode(iv),
    key: encode(await crypto.subtle.wrapKey('raw', key, publicKey, rsa)),
  }
}
export async function manage(credential, action, data) {
  if (action === 'configure') data = { sealed: await seal(data) }
  const { host, path } = target
  const endpoint = 'https://api.' + host.slice(host.indexOf('.') + 1) + '/sql'
  const controller = new AbortController()
  const timer = setTimeout(() => controller.abort(), 30000)
  try {
    const response = await fetch(endpoint, {
      method: 'POST',
      redirect: 'error',
      cache: 'no-store',
      credentials: 'omit',
      signal: controller.signal,
      headers: {
        'Content-Type': 'application/json',
        'Neon-Connection-String':
          'postgresql://sankalp_admin_app:' +
          credential +
          '@' +
          host +
          path +
          '?sslmode=require',
      },
      body: JSON.stringify({
        query: 'SELECT sankalp.mobile_manage($1::jsonb)::text AS result',
        params: [JSON.stringify({ ...data, action })],
      }),
    })
    if (!response.ok)
      throw Error('Check your password and internet connection.')
    const result = JSON.parse((await response.json()).rows[0].result)
    if (result.error) throw Error(result.error)
    return { ...result, host }
  } finally {
    clearTimeout(timer)
  }
}
