import { networkInterfaces } from 'node:os'
import { execFileSync } from 'node:child_process'
import { mkdirSync, readFileSync, writeFileSync, existsSync } from 'node:fs'
import { randomBytes } from 'node:crypto'

const addresses = Object.values(networkInterfaces())
  .flat()
  .filter(
    (a) =>
      a.family === 'IPv4' &&
      /^(10\.|192\.168\.|172\.(1[6-9]|2\d|3[01])\.)/.test(a.address),
  )
  .map((a) => a.address)
export const ip = process.env.ADMIN_IP || addresses[0]
if (ip && !addresses.includes(ip))
  throw Error('ADMIN_IP must be a private IPv4 address on this computer')
const dir = '.lan'
mkdirSync(dir, { recursive: true, mode: 0o700 })
const ssl = (...args) =>
  execFileSync('openssl', args, { cwd: dir, stdio: 'pipe' })
const write = (name, data) =>
  writeFileSync(dir + '/' + name, data, { mode: 0o600 })
const read = (name) => readFileSync(dir + '/' + name)
if (!existsSync(dir + '/ca.pem')) {
  write(
    'ca.cnf',
    '[req]\ndistinguished_name=dn\nx509_extensions=ca\nprompt=no\n[dn]\nCN=Sankalp Private Admin\n[ca]\nbasicConstraints=critical,CA:true,pathlen:0\nkeyUsage=critical,keyCertSign,cRLSign\n',
  )
  ssl(
    'req',
    '-new',
    '-x509',
    '-nodes',
    '-newkey',
    'rsa:3072',
    '-days',
    '3650',
    '-config',
    'ca.cnf',
    '-keyout',
    'ca.key',
    '-out',
    'ca.pem',
  )
}
write('origin', ip ? 'https://' + ip + ':4181' : '')
export function credentials() {
  write(
    'server.cnf',
    'subjectAltName=IP:' +
      ip +
      '\nbasicConstraints=CA:false\nextendedKeyUsage=serverAuth\nkeyUsage=digitalSignature,keyEncipherment\n',
  )
  ssl(
    'req',
    '-new',
    '-nodes',
    '-newkey',
    'rsa:2048',
    '-subj',
    '/CN=' + ip,
    '-keyout',
    'server.key',
    '-out',
    'server.csr',
  )
  ssl(
    'x509',
    '-req',
    '-in',
    'server.csr',
    '-CA',
    'ca.pem',
    '-CAkey',
    'ca.key',
    '-set_serial',
    '0x' + randomBytes(16).toString('hex'),
    '-days',
    '90',
    '-extfile',
    'server.cnf',
    '-out',
    'server.pem',
  )
  return { key: read('server.key'), cert: read('server.pem') }
}
