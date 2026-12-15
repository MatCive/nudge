/** Small helpers on top of Web Crypto (available in Workers and Node 20+). */

const encoder = new TextEncoder();

export async function sha256Hex(text: string): Promise<string> {
  const digest = await crypto.subtle.digest("SHA-256", encoder.encode(text));
  return [...new Uint8Array(digest)].map((b) => b.toString(16).padStart(2, "0")).join("");
}

/** Compares two secrets in constant time by comparing their hashes. */
export async function secretEquals(a: string, b: string): Promise<boolean> {
  const [ha, hb] = await Promise.all([sha256Hex(a), sha256Hex(b)]);
  let diff = 0;
  for (let i = 0; i < ha.length; i++) diff |= ha.charCodeAt(i) ^ hb.charCodeAt(i);
  return diff === 0 && ha.length === hb.length;
}

function randomBytes(n: number): Uint8Array {
  const bytes = new Uint8Array(n);
  crypto.getRandomValues(bytes);
  return bytes;
}

/** Device token: "ndg_" + 32 random bytes, base64url. Shown to the app once, stored hashed. */
export function newDeviceToken(): string {
  const b64 = btoa(String.fromCharCode(...randomBytes(32)));
  return "ndg_" + b64.replace(/\+/g, "-").replace(/\//g, "_").replace(/=+$/, "");
}

/** Letters and digits that cannot be confused when typed (no 0/O, 1/I/L). */
const CODE_ALPHABET = "ABCDEFGHJKMNPQRSTUVWXYZ23456789";

/** Pairing code shown to the parent, e.g. "K7P3-9QX2". 31^8 combinations, valid 15 minutes. */
export function newPairingCode(): string {
  const bytes = randomBytes(8);
  let code = "";
  for (const b of bytes) code += CODE_ALPHABET[b % CODE_ALPHABET.length];
  return `${code.slice(0, 4)}-${code.slice(4)}`;
}

/** "k7p3 9qx2" -> "K7P39QX2", so the code can be typed loosely. */
export function normalisePairingCode(code: string): string {
  return code.toUpperCase().replace(/[^A-Z0-9]/g, "");
}

export function newId(): string {
  return crypto.randomUUID();
}
