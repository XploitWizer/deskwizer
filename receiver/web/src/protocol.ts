// Mirrors engine/core/src/protocol.rs.

export enum PointerAction { Move = 0, Down = 1, Up = 2 }

/** Added to the buttons when a finger is used instead of a mouse. */
export const TOUCH = 8;

export function encodePointer(action: PointerAction, buttons: number, x: number, y: number): Uint8Array<ArrayBuffer> {
  const v = new DataView(new ArrayBuffer(7));
  v.setUint8(0, 1);
  v.setUint8(1, action);
  v.setUint8(2, buttons & 15);
  v.setUint16(3, x, true);
  v.setUint16(5, y, true);
  return new Uint8Array(v.buffer);
}

/** `dx` and `dy` are in wheel notches. */
export function encodeScroll(x: number, y: number, dx: number, dy: number): Uint8Array<ArrayBuffer> {
  const hundredths = (n: number) => Math.max(-32768, Math.min(32767, Math.round(n * 100)));
  const v = new DataView(new ArrayBuffer(9));
  v.setUint8(0, 2);
  v.setUint16(1, x, true);
  v.setUint16(3, y, true);
  v.setInt16(5, hundredths(dx), true);
  v.setInt16(7, hundredths(dy), true);
  return new Uint8Array(v.buffer);
}

export function encodeKey(down: boolean, mods: number, code: string): Uint8Array<ArrayBuffer> {
  return new Uint8Array([3, down ? 1 : 0, mods, ...new TextEncoder().encode(code)]);
}

/** In pieces the phone accepts, never cutting a character in two. */
export function encodeText(text: string): Uint8Array<ArrayBuffer>[] {
  const pieces: Uint8Array<ArrayBuffer>[] = [];
  const characters = [...text];
  for (let i = 0; i < characters.length; i += 200) {
    pieces.push(new Uint8Array([4, ...new TextEncoder().encode(characters.slice(i, i + 200).join(""))]));
  }
  return pieces;
}
