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

let port
let requestId = 0
let pending
if (mobile) {
  window.addEventListener('message', (event) => {
    if (event.data !== 'sankalp-admin' || !event.ports[0] || port) return
    port = event.ports[0]
    port.onmessage = ({ data }) => {
      const { id, result } = JSON.parse(data)
      if (pending?.id !== id) return
      clearTimeout(pending.timer)
      if (result.error) pending.reject(new Error(result.error))
      else pending.resolve(result)
      pending = undefined
    }
  })
}

export async function manage(credential, action, data) {
  if (action === 'configure') data = { sealed: await seal(data) }
  if (!port)
    throw Error('Android connection unavailable. Reopen Admin and try again.')
  if (pending) throw Error('Wait for the current request to finish.')
  const id = ++requestId
  return new Promise((resolve, reject) => {
    const timer = setTimeout(() => {
      pending = undefined
      reject(
        new Error(
          'No reply from Android. Check your connection and refresh before retrying.',
        ),
      )
    }, 45000)
    pending = { id, timer, resolve, reject }
    port.postMessage(
      JSON.stringify({ id, credential, request: { ...data, action } }),
    )
  })
}
