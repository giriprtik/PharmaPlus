// No look-alike characters (0/O, 1/l/I), so it can be read out loud or written down without mistakes.
const ALPHABET = 'ABCDEFGHJKLMNPQRSTUVWXYZabcdefghijkmnpqrstuvwxyz23456789'

/** Random temporary password, e.g. "Hk7q-Rm2xP-a9Tz3". Uses the browser's cryptographic random source. */
export function generateTemporaryPassword(): string {
  const bytes = new Uint32Array(14)
  crypto.getRandomValues(bytes)
  const body = Array.from(bytes, (b) => ALPHABET[b % ALPHABET.length]).join('')
  return `${body.slice(0, 4)}-${body.slice(4, 9)}-${body.slice(9)}`
}