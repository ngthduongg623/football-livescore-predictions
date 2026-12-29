// Development only. A persistent private key is never replaced on restart.
import { createPrivateKey, createPublicKey, generateKeyPairSync } from 'node:crypto'
import { chmodSync, chownSync, existsSync, readFileSync, writeFileSync } from 'node:fs'

const privatePath = '/keys/private.pem'
const publicPath = '/keys/public.pem'
if (!existsSync(privatePath)) {
  const { privateKey } = generateKeyPairSync('rsa', { modulusLength: 3072 })
  writeFileSync(privatePath, privateKey.export({ type: 'pkcs8', format: 'pem' }),
    { flag: 'wx', mode: 0o400 })
}
const key = createPrivateKey(readFileSync(privatePath))
if (key.asymmetricKeyType !== 'rsa' || key.asymmetricKeyDetails.modulusLength < 3072) {
  throw new Error('Invalid development signing key')
}
const pem = createPublicKey(key).export({ type: 'spki', format: 'pem' })
if (!existsSync(publicPath)) writeFileSync(publicPath, pem, { flag: 'wx', mode: 0o400 })
if (readFileSync(publicPath, 'utf8') !== pem) throw new Error('Key pair mismatch')
for (const path of [privatePath, publicPath]) {
  chownSync(path, 10001, 10001)
  chmodSync(path, 0o400)
}
