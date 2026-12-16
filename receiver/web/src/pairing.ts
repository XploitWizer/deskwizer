// Mirrors engine/core/src/pairing.rs, which explains the design.
// Uses a library because browsers offer their own cryptography only on HTTPS pages.
import { hmac } from "@noble/hashes/hmac.js";
import { sha256 } from "@noble/hashes/sha2.js";
import { bytesToHex, utf8ToBytes } from "@noble/hashes/utils.js";

export type Side = "receiver" | "phone";

export const digest = (text: string): string => bytesToHex(sha256(utf8ToBytes(text)));

export const randomNonce = (): string => bytesToHex(crypto.getRandomValues(new Uint8Array(16)));

export function sign(secret: string, side: Side, nonce: string, sdp: string): string {
  const message = `deskwizer ${side}\n${digest(nonce)}\n${sdp}\n`;
  return bytesToHex(hmac(sha256, utf8ToBytes(secret), utf8ToBytes(message)));
}

/** The number both screens show. */
export function code(offer: string, answer: string, receiverNonce: string, phoneNonce: string): number {
  const parts = [offer, answer, receiverNonce, phoneNonce].map(digest).join("\n");
  const hash = sha256(utf8ToBytes(`deskwizer code\n${parts}`));
  return new DataView(hash.buffer, hash.byteOffset).getUint32(0) % 1_000_000;
}

/** 4821 becomes "004 821", as on the phone. */
export function formatCode(value: number): string {
  const digits = String(value).padStart(6, "0");
  return `${digits.slice(0, 3)} ${digits.slice(3)}`;
}
