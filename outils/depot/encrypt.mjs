#!/usr/bin/env node
// Deposit-box writer: RSA-OAEP-SHA256 wraps a random AES-256-GCM key. node:crypto only.
// Usage: node encrypt.mjs <pubkey.pem|pubkey.jwk.json> <record.json> [--id <uuid>] [--kid <kid>]
// record.json must contain "subject" (string) and "rev" (integer >= 1).
import { readFileSync } from 'node:fs';
import { createPublicKey, publicEncrypt, randomBytes, randomUUID, createCipheriv, constants, createHash } from 'node:crypto';

export const VERSION = 1;
export const MAX_PLAINTEXT = 256 * 1024; // see envelope.md
const b64u = (buf) => Buffer.from(buf).toString('base64url');

export function loadPublicKey(text) {
  const t = text.trim();
  const key = t.startsWith('{')
    ? createPublicKey({ key: JSON.parse(t), format: 'jwk' })
    : createPublicKey(t);
  if (key.asymmetricKeyType !== 'rsa' || key.asymmetricKeyDetails.modulusLength < 3072)
    throw new Error('public key must be RSA >= 3072 bits');
  return key;
}

// kid = first 16 bytes of SHA-256(SPKI DER), base64url — same on both sides.
export const kidOf = (key) => b64u(createHash('sha256').update(key.export({ type: 'spki', format: 'der' })).digest().subarray(0, 16));

export function aadOf({ v, kid, id, subject, rev }) {
  return Buffer.from(`depot|v${v}|${kid}|${id}|${subject}|${rev}`, 'utf8');
}

export function seal(record, publicKey, { id = randomUUID(), kid = kidOf(publicKey) } = {}) {
  if (typeof record?.subject !== 'string' || !record.subject) throw new Error('record.subject required');
  if (!Number.isInteger(record?.rev) || record.rev < 1) throw new Error('record.rev must be integer >= 1');
  const pt = Buffer.from(JSON.stringify(record), 'utf8');
  if (pt.length > MAX_PLAINTEXT) throw new Error(`payload ${pt.length} B > ${MAX_PLAINTEXT} B`);
  const cek = randomBytes(32), iv = randomBytes(12);
  const head = { v: VERSION, kid, id, subject: record.subject, rev: record.rev };
  const c = createCipheriv('aes-256-gcm', cek, iv);
  c.setAAD(aadOf(head));
  const ct = Buffer.concat([c.update(pt), c.final(), c.getAuthTag()]); // WebCrypto layout: ct||tag
  const ek = publicEncrypt({ key: publicKey, padding: constants.RSA_PKCS1_OAEP_PADDING, oaepHash: 'sha256' }, cek);
  cek.fill(0);
  return { ...head, alg: 'RSA-OAEP-256+A256GCM', ek: b64u(ek), iv: b64u(iv), ct: b64u(ct) };
}

if (import.meta.url === `file://${process.argv[1]}`) {
  const [pubPath, recPath, ...rest] = process.argv.slice(2);
  if (!pubPath || !recPath) { console.error('usage: encrypt.mjs <pubkey> <record.json> [--id X] [--kid X]'); process.exit(2); }
  const opt = {};
  for (let i = 0; i < rest.length; i += 2) opt[rest[i].replace(/^--/, '')] = rest[i + 1];
  const env = seal(JSON.parse(readFileSync(recPath, 'utf8')), loadPublicKey(readFileSync(pubPath, 'utf8')), opt);
  process.stdout.write(JSON.stringify(env) + '\n');
}
