# Security

## What Deskwizer holds

The helper has the rights of Android's debugging shell. That is far more than an app normally has: it can
see any display, act as the user, and manage apps. The design keeps others from using it.

| Danger | Protection |
|---|---|
| Another app commands the helper | `HelperBinder` accepts calls only from Deskwizer's user id |
| Deskwizer itself is used to start anything with shell rights | The helper starts apps only by their main page, opens only pages of Android's settings, and takes pictures only of windows on the desktop |
| Someone on the network opens the address | Connecting needs the secret in the QR code, or the user's permission after comparing a number |
| Someone changes the traffic during pairing | Both ways of pairing cover the encryption keys of both sides; see below |
| Someone listens on the network | Picture, sound and input are encrypted by WebRTC (DTLS and SRTP) |
| Another website in the same browser connects | The server checks the origin of every request |
| Repeated requests wear the user down | One request at a time, 60 seconds to answer, 30 seconds of rest after a refusal |
| The start key is stolen from a backup | It is in the app's private storage, and backup is off |
| Debugging stays open | Wireless debugging is on only while the helper starts |

## Pairing

The page and the handshake use plain HTTP, because browsers accept HTTPS only with a certificate that a
phone cannot have. So the handshake itself is protected. Each side's offer contains the fingerprint of
its encryption key, and the two ways of pairing make sure nobody swapped it.

**With the QR code.** The code contains a secret of 128 random bits, new at every start. Both sides sign
their part with it (HMAC-SHA256).

**By comparing a number.** The screen first commits to a random value without showing it. The phone sends
its own. The screen reveals its value. Both compute six digits from the two values and both offers.
Because of the commitment, an attacker cannot search for keys that happen to give the same digits; they
have one chance in a million per attempt. `engine/core/src/pairing.rs` is the reference.

This was also seen in practice: a relay that changed one address in the phone's answer made the two
screens show different numbers.

## Known gaps

- **The page itself could be replaced.** It loads without encryption. Someone who can alter traffic on
  the network could serve a different page. Use a Wi-Fi you trust or the phone's hotspot. The TV app has
  the same gap, because it loads the same page.
- **Whoever sees the QR code can connect** until the desktop is restarted. The app says so beside it.
- **The USB connection is not encrypted.** It listens only on the phone itself and needs the secret.
- **Anyone in the room can use a connected screen,** like any computer that is left unlocked. There is no
  lock screen on the desktop yet.
- **No outside review has taken place.** One should before the first public release.

## Reporting a problem

Please report it privately, not in a public issue. [SECURITY](../SECURITY.md) says how and what to include.
