# Deskwizer

Your phone is your computer. Deskwizer, by Xploitwizer, gives an Android phone a real desktop, with apps in
windows, on a laptop, TV or tablet you already have, or on the phone itself. Free and open source.

**[deskwizer.xploitwizer.com](https://deskwizer.xploitwizer.com)**

![Apps in windows on the desktop](docs/ui/windows.jpg)

| Phone app | Switched off | Touchpad |
|---|---|---|
| ![Phone app](docs/ui/phone-home.jpg) | ![Switched off](docs/ui/phone-start.jpg) | ![Touchpad](docs/ui/touchpad.jpg) |

It is an early prototype. It can be set up and started on the phone alone, without root and without a
computer. Tested on emulators and, in part, on one real phone; see [devices](docs/devices/README.md).

- **Get it:** [Downloads](https://github.com/XploitWizer/deskwizer/releases), a preview for phones with Android 11 or newer
- **Use it:** [User guide](docs/user-guide.md), [TVs](docs/tv.md), [Troubleshooting](docs/troubleshooting.md)
- **Build it:** [Architecture](docs/architecture.md), [all documents](docs/README.md), [Contributing](CONTRIBUTING.md)
- **Where it is going:** [PLAN](PLAN.md), [CHANGELOG](CHANGELOG.md)

## Run it

You need the Android SDK and NDK, JDK 17 or newer, Node.js, Rust with the
`aarch64-linux-android` and `x86_64-linux-android` targets, and `cargo-ndk`.

```sh
scripts/build.sh                  # builds everything
scripts/run.sh --unplug           # or: scripts/run.sh --unplug <device serial> [port]
```

The first command builds two apps:

| App | File |
|---|---|
| Phone | `android/app/build/outputs/apk/debug/app-debug.apk` |
| TV | `android/tv/build/outputs/apk/debug/tv-debug.apk` |

Without a computer, install the phone app and follow the [user guide](docs/user-guide.md).

`run.sh` restarts a desktop that is already running. With `--unplug` the desktop keeps running after the
cable is removed. Without it, the script prints a link for a browser on the same computer and stops with
Ctrl+C. That link and the QR code contain a secret that gives control of the desktop; do not share them.

Add `#stats` to the address, or `&stats` to a link with a secret, to see frame rate and bandwidth.

## Folders

| | |
|---|---|
| `android/app` | Phone app, and everything drawn on the desktop |
| `android/helper` | The part with debugging rights: display, video, sound, input, windows |
| `android/tv` | App for Android TV, Google TV and Fire TV |
| `engine` | Connections, pairing and encryption, in Rust |
| `receiver/web` | The page that shows the desktop in a browser |
| `tests/e2e` | Tests with a device; see [Testing](docs/testing.md) |
| `docs` | [All documents](docs/README.md) |

## Licence

Free and open source for good, under the [MIT licence](LICENSE): use it, change it and share it, also commercially, as long as the
licence text stays with it. It contains [libraries by others](docs/third-party.md) under their own licences.
The Deskwizer name and logo are [reserved](TRADEMARKS.md): please give your own version its own.
