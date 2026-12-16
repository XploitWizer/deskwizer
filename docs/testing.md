# Testing

## Without a device

```sh
(cd engine && cargo test --workspace --exclude deskwizer-android && cargo clippy --all-targets)
(cd receiver/web && npm test)
(cd android && ./gradlew :app:testDebugUnitTest :app:lintDebug :tv:lintDebug)
```

| Tests | Cover |
|---|---|
| `engine/core` | Messages, key codes, pairing, dropping of old frames |
| `engine/transport` | Connecting, refusing, limits |
| `engine/starter` | Pairing with Android's debugging |
| `receiver/web` | Pairing gives the same results as the engine; keys of several keyboards |
| `WindowLayoutTest` | Placing, snapping, limits, the all-windows view |
| `TouchpadGesturesTest`, `TypingSyncTest` | Fingers and phone keyboards |

`:helper:lintDebug` reports one error about hidden Android calls. That rule is for apps; the helper is none.

## With a device or emulator

Start the desktop with `scripts/run.sh --unplug <serial>`. Its log, which contains the secret link, is
`/data/local/tmp/deskwizer.log` on the device.

```sh
adb -s <serial> forward tcp:8788 tcp:8787
cd tests/e2e && npm ci
npm test -- "http://localhost:8788/#token=<secret>" <serial>
```

| Command | Checks |
|---|---|
| `npm test -- <link> <serial>` | Windows: open, move, resize, snap, minimize, close |
| `npm run test:sound -- <link> <serial>` | Left, right, loudness, silence |
| `npm run test:sync -- <serial> [host:port]` | Sound against picture, at most 120 ms |
| `npm run test:wifi -- <serial>` | Pairing, refusing, reconnecting, stopping |
| `npm run test:typing -- <serial> [host:port]` | Keyboards of several countries, Hindi, emoji, shortcuts, the clipboard |
| `npm run test:survive -- <emulator> [times]` | Android is unharmed when the desktop is killed. Emulators only |
| `npm run test:tv -- <serial> [host:port]` | TV appears and disappears, touchpad, keyboard, remote control |

- `test:tv` plugs in a simulated display through a developer setting. Use an emulator.
- `test:wifi` on an emulator forwards ports by itself and stops the desktop at the end.
- `test:sync` on an emulator needs `adb emu redir add tcp:8787:8787` and the same for `udp`, then `127.0.0.1:8787`.
- Start the emulator with `-gpu host`. With software graphics everything is too slow to judge.
- On someone's own phone, ask first. The tests open apps and click.

## Testing a new phone or TV

Copy the table from [devices/vivo-I2207.md](devices/vivo-I2207.md), and fill in what you saw, also what failed.
Check at least: set up without a computer, start, connect a laptop, open two apps, move and resize, type,
play a video with sound, connect a TV if there is one, stop, and that the phone is as before.

## Before a release

1. All of the above on an emulator with the newest and the oldest supported Android version.
2. The device check on at least two real phones of different brands.
3. `test:survive` with 100 times.
4. One hour of video without a disconnect, watching temperature and memory.
5. [CHANGELOG](../CHANGELOG.md) and the documents that a change touches are up to date.

Test the files from `scripts/release.sh`, not a debug build: they are shrunk, which can break things.
`DESKWIZER_APK=release/deskwizer-….apk scripts/run.sh --unplug <serial>` installs one. How to build and publish them
is in [Releasing](releasing.md).
