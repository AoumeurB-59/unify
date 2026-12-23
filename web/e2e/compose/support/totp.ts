import { createHmac } from 'node:crypto';

function byteAt(buffer: Buffer, index: number): number {
  const value = buffer[index];
  if (value === undefined) {
    throw new Error(`Octet hors limite : ${String(index)}`);
  }
  return value;
}

/**
 * Code TOTP conforme au realm Unify et au vérificateur Keycloak (RFC 6238 adaptée) :
 * HMAC-SHA1 sur le secret affiché par la page `CONFIGURE_TOTP` encodé en UTF-8 (Keycloak génère
 * une chaîne alphanumérique qui n'est pas du Base32), 6 chiffres, période 30 s.
 */
export function totpCode(
  secret: string,
  { now = Date.now(), periodSeconds = 30, digits = 6 }: TotpOptions = {},
): string {
  const counter = Math.floor(now / 1000 / periodSeconds);
  const counterBuffer = Buffer.alloc(8);
  counterBuffer.writeUInt32BE(Math.floor(counter / 2 ** 32), 0);
  counterBuffer.writeUInt32BE(counter >>> 0, 4);
  const hmac = createHmac('sha1', Buffer.from(secret, 'utf8')).update(counterBuffer).digest();
  const offset = byteAt(hmac, hmac.length - 1) & 0x0f;
  const binary =
    ((byteAt(hmac, offset) & 0x7f) << 24) |
    (byteAt(hmac, offset + 1) << 16) |
    (byteAt(hmac, offset + 2) << 8) |
    byteAt(hmac, offset + 3);
  return String(binary % 10 ** digits).padStart(digits, '0');
}

export interface TotpOptions {
  now?: number;
  periodSeconds?: number;
  digits?: number;
}
