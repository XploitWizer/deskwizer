# Protocol

What phone and screens exchange. The source is the reference: `engine/core/src/protocol.rs`,
`engine/transport/src`, and `receiver/web/src`. There is no version number yet; page and engine are
built together, and an outdated page reloads itself (see `build` below).

## Where

| | Address | Encrypted |
|---|---|---|
| USB debugging | `127.0.0.1:8787` on the phone, reached through `adb forward` | No, it never leaves the cable |
| Network | Port 8787 on each local network of the phone | The page and handshake are not; everything after them is |

`GET /` returns the page. Its `<html>` element says which connection to use (`data-link="cable"` or
`"wifi"`) and which version it is (`data-build`). WebSocket requests from pages of another origin are refused.

Options after `#` in the address: `token=<secret>`, `stats` shows frame rate and bandwidth, `tv` is for
the TV app.

## Finding a phone

While the desktop runs, the phone app announces the service `_deskwizer._tcp` by DNS-SD (mDNS) with the
phone's model as its name, and the port. It carries no secret.

## Pairing over the network

WebSocket `/pair`, text messages with JSON. `nonce` is a random value, `offer` and `answer` are WebRTC session
descriptions.

**With the secret**

| | Message |
|---|---|
| Screen | `{offer, nonce, signature}` |
| Phone | `{answer, signature}` |

`signature` is HMAC-SHA256 in hexadecimal, keyed with the secret, over three lines: the label
`deskwizer receiver` or `deskwizer phone`, the SHA-256 of the nonce, and the session description.

**Without it**

| | Message |
|---|---|
| Screen | `{offer, commitment}`, where `commitment` is the SHA-256 of its nonce |
| Phone | `{answer, nonce}` |
| Screen | `{nonce}` |

Both compute the number: SHA-256 over the line `deskwizer code` and the SHA-256 of offer, answer, screen's
nonce and phone's nonce, one per line; the first four bytes as a big-endian number, modulo 1 000 000.
The phone then waits up to 60 seconds for the user.

**Errors** are `{error}` with one of `expired`, `unsupported`, `busy`, `refused`, `failed`. Each handshake message must arrive
within 10 seconds.

## Connection over the network

WebRTC. The phone uses UDP port 8787 for the first screen and free ports for others.

| Channel | Content |
|---|---|
| Video track | H.264 |
| Audio track | Opus, 48 kHz stereo, in a stream of its own |
| Data channel `input` | From the phone, first: `{width, height, build, token}`. `token` is the secret for screens that were allowed by number. From the screen: input messages |

## Connection over USB debugging

WebSocket `/session?token=<secret>`.

| From the phone | |
|---|---|
| Text | `{codec, width, height, build}`, before the first picture |
| Binary | One byte of flags (1 keyframe, 2 sound), the time in microseconds as 8 bytes, then H.264 or Opus data |

Input messages go the other way.

## Input messages

Binary, little-endian. Anything unknown or malformed is ignored. At most 1024 bytes, keys at most 64.

| Type byte | Then |
|---|---|
| 1 pointer | action (0 move, 1 down, 2 up), buttons, x, y (16 bits each) |
| 2 scroll | x, y, dx, dy (16 bits each; dx and dy signed, in hundredths of a wheel notch) |
| 3 key | down (0 or 1), modifiers, then the browser's `KeyboardEvent.code` as text |
| 4 text | UTF-8, written where the cursor is. Control characters other than line break and tab are dropped |

Keys are sent as keys only if a US keyboard has the same character there, so that holding one works. All
other characters are sent as text. `receiver/web/src/keys.ts` decides.
Buttons: 1 left, 2 right, 4 middle, 8 a finger instead of a mouse. Modifiers: 1 Shift, 2 Ctrl, 4 Alt, 8 Meta,
16 Caps Lock. Positions are pixels of the desktop.
