# Deskwizer: your phone is your computer

A product by **Xploitwizer**.

## 1. Goal

A family that owns a phone but cannot afford a computer should be able to plug in
or connect to any screen they already have, and do everyday work: study, browse,
write documents, fill in forms, make video calls, manage files and print.

Rules that follow from this goal:

- **Use what people own.** An old TV, monitor, laptop or tablet is the screen. No special dock.
- **Every phone, tuned for the cheapest.** We support budget to flagship, but optimize on a 4 GB phone
  first. If it is slow there, it is not done. Flagships then use their extra power (section 8).
- **It is free and open source**, with no account and no ads, and works offline (section 11).
- **Setup must be doable by someone who has never opened developer settings**, in their own language.

## 2. Core idea: one desktop, many outputs

The desktop is always the same Android display running our shell. Only the way its
picture reaches a screen changes. Each connection type is a plug-in, so adding one
never means rewriting the desktop.

```
 Apps + our shell (dock, launcher, windows)
                    |
             Desktop display
          /         |          \
   Direct video   Encoded video   Phone/tablet screen
   (USB-C, cast)  (Rust engine)   (no second screen)
                    |
        browser / PC app / TV app / USB cable
                    |
     keyboard, mouse, touch, audio travel back
```

## 3. Ways to connect

| # | Screen the user has | How it connects | Phone needs | State, 2026-12-16 |
|---|---|---|---|---|
| 1 | Any PC, laptop or tablet with a browser | Wi-Fi or phone hotspot, scan a QR code | Nothing special | Works, also on a real phone |
| 2 | Old PC or laptop | USB cable and our small receiver app | Any USB port | Works with a browser and developer tools; the receiver app is still to do |
| 3 | Monitor or TV | USB-C to HDMI | Phone with USB-C video output | Built, tested with a simulated display only |
| 4 | Android TV, or a TV with a low-cost Android TV stick | Wi-Fi and our TV receiver app | Nothing special | Built, tested on the Android TV emulator only |
| 5 | TV with built-in screen casting | The phone's own cast feature | Phone with cast support | Built, tested with a simulated display only |
| 6 | No second screen | Desktop on the phone or tablet itself | Nothing special | Works on the emulator |
| 7 | Monitor through a USB graphics adapter | The adapter maker's Android app | USB host support | Later |

Rows 1, 2 and 4 matter most: they cover phones that have no video output at all.
The phone's hotspot means row 1 works with no internet and no router.

Input: Bluetooth or USB keyboard and mouse, the receiving computer's own keyboard
and mouse, or the phone as trackpad and keyboard.

## 4. Language choice

**Rust for the engine, Kotlin for the Android parts.** Android's window, display and
app-launch controls are only reachable through Java/Kotlin APIs, so an all-Rust app
would still need Kotlin and gain no speed there. The time-critical path is all Rust.

| Part | Language | Why |
|---|---|---|
| Streaming, input, networking, pairing, encryption | Rust | No garbage-collection pauses, low memory, one codebase for all platforms |
| Receiver app for Windows, Linux, macOS | Rust | Small and fast on old computers |
| Desktop shell UI | Kotlin, Jetpack Compose | Native Android look, keyboards, languages and accessibility |
| Privileged helper | Kotlin, thin | Calls Android system services and hands the work to Rust |
| Browser receiver | TypeScript, minimal | Runs on anything with a modern browser |
| TV receiver | Kotlin around the browser page | One implementation of pairing, picture and sound |

What actually makes it fast:

1. The phone's **hardware video encoder** does the compression, not the CPU.
2. Frames stay on the GPU from display to encoder, with no copies through app memory.
3. Nothing is sent when nothing on screen changes.
4. Input travels on its own channel and never waits behind video.
5. Old frames are dropped, never queued. Quality falls before responsiveness does.

## 5. Control levels

The app detects what the phone allows and picks the best level automatically.

| Level | Setup | What the user gets |
|---|---|---|
| Basic | None | Desktop home, taskbar, our own apps (browser, files, notes, PDF), and phone as trackpad inside them. Other apps may open full screen on a directly connected display |
| Full | One-time guided setup | Any app in movable windows, snapping, full input, and the desktop sent to every connection type |
| Native | None or one-time | Uses the phone's own desktop windowing where it exists, with our shell on top |

**How Full works:** the app uses Android's on-device wireless debugging to start a
small helper with the same rights as a USB debugging session. No root, no second app.

Checked on the Android 17 emulator: that access level holds the permissions to create
trusted displays, capture their video, inject input, manage and remove tasks, and change
secure settings. The Phase 0 prototype uses them successfully there; real phones may still restrict them.

Planned Android versions: 10 and up for Basic, 11 and up for Full.

## 6. Everyday computer tasks

Version 1 is judged on these, not on feature count:

- [ ] Browse desktop-size websites with tabs
- [ ] Write a document and a spreadsheet, and save them
- [ ] Open, fill in and print a PDF
- [ ] Join a video class with notes open beside it
- [ ] Move files between phone, USB drive and receiving computer
- [ ] Copy and paste between windows with normal keyboard shortcuts
- [ ] Take a phone call without losing the desktop

Languages: English and Hindi first (done, the Hindi texts need a review by native speakers), then others by demand. Right-to-left support from the start.

## 7. Speed targets

These are targets to measure against, not results. The reference phone is a 4 GB budget model;
a flagship must beat every number here.

| Measure | Target |
|---|---|
| Shell and engine memory | Under 200 MB |
| Cursor delay, direct video output | Feels local; at most 2 frames |
| Input to picture, USB cable | Under 50 ms |
| Input to picture, 5 GHz Wi-Fi | Under 80 ms |
| Shell opens | Under 1 second |
| CPU use when the screen is still | Under 2% |
| Default stream | Set by performance profile (section 8) |
| Windows open together | Set by performance profile (section 8) |

## 8. Performance profiles

One app for all phones. On first run it measures memory, video encoder and temperature
behaviour, then picks a profile. Users can change it, and it steps down when the phone gets hot.

| | Lite | Standard | Max |
|---|---|---|---|
| Typical phone | Up to 4 GB | 6 to 8 GB | 12 GB and up, flagship chip |
| Picture | 720p to 1080p, 30 to 60 fps | 1080p, 60 fps | Up to 4K or 120 fps where the hardware allows |
| Windows open together | 2 | 4 | 8 or more |
| Visual effects | None | Light | Full blur and animation |
| Screens | 1 | 1 | 2 or more |
| Video format | H.264 | H.264 or HEVC | HEVC or AV1 |

Lite is the default design. Standard and Max only switch extras on, so a flagship feature
can never slow down a budget phone.

## 9. Build order

Each phase has a test that must pass before the next one starts.

**Phase 0: prove it.** The helper creates a desktop display, opens two apps in windows,
moves, resizes and closes them, and shows them in a browser with working mouse and keyboard.
*Pass:* works on the emulator, then on two real phones from different brands.
*Status, 2026-12-15:* **passes on the Android 17 emulator. Starts and opens app windows on a
first real phone, a [vivo I2207](docs/devices/vivo-I2207.md) with Android 15; full test still to do.**

| Measured on the emulator (software video encoder, debug build) | Result | Target |
|---|---|---|
| Input to picture, local connection | 73 ms median | Under 80 ms on Wi-Fi |
| App and helper memory together | About 170 MB | Under 200 MB |
| Frames sent when the screen is still | 0 | 0 |

**Wi-Fi connection, 2026-12-15:** works on the emulator over WebRTC, by QR code or by typing the
address and comparing a number. The desktop keeps running after the cable is removed.

| Simulated connection | Input to picture, median | While dragging a window |
|---|---|---|
| Fast | 77 ms | 60 fps |
| 2 Mbit/s, 20 ms delay | 110 ms | 60 fps |
| 0.9 Mbit/s, 20 ms delay | 107 ms | 55 fps |

**Setup without a computer, 2026-12-15:** works. The user pairs once with a 6-digit code, then starts
the desktop with one tap, also after a restart. Confirmed on the emulator with USB debugging off
from the start, and one-tap start confirmed on the vivo I2207 (about 6 seconds).

**Sound, 2026-12-15:** works in stereo over Wi-Fi and USB, on the emulator and the vivo I2207. Each
user chooses in the app whether the screen or the phone plays it.

Known gaps: starting needs Wi-Fi; a phone on mobile data alone cannot start. Sound is 78 ms behind
the picture on the vivo over Wi-Fi (`npm run test:sync`); up to about 120 ms goes unnoticed. The vivo
encodes about 45 pictures a second during video, not 60. Sending to two screens while video plays took about 70% of one of the vivo's
eight cores; sending packets in batches should lower that. Every keyboard layout and language can be typed, and tablets have their own on-screen keyboard.

**Phase 1: usable desktop.** Dock, launcher, window title bars, snapping, trackpad,
guided setup, browser connection by QR code.
*Pass:* a first-time user completes setup unaided and writes a document.
*Status:* the desktop design is done and tested on the Android 17 emulator: dock, top bar, quick
settings, calendar, launcher, all-windows view, snapping to halves and quarters, resizing from every
edge, minimizing, light and dark, four wallpapers, and touch. Idle, it draws nothing and uses no
processor time. The phone app has its new design too, and the phone works as touchpad and keyboard.
Still open: the same check on a real phone and on Android 11 and 12, notifications on
the desktop, keyboard shortcuts, your own photo as wallpaper, rearranging the dock, other screen sizes.

**Phase 2: wired.** USB-C video output, USB cable to PC, Rust receiver app, audio, clipboard, file transfer.
*Pass:* speed targets met on the reference phone.
*Status:* USB-C video output is built and works with a simulated display; a real cable is still to be
tested. Audio works. PC receiver app, clipboard and file transfer are to do.

**Phase 3: living room.** TV app, system casting, on-phone desktop.
*Pass:* one hour on a TV without disconnecting.
*Status:* all three are built and pass their tests on emulators; see [TVs](docs/tv.md). The hour on a real
TV is still to do. Next: try real TVs, a Miracast adapter, a Fire TV stick and a Chromecast; put the TV app
in the stores; remember TVs that were allowed once.

**Phase 4: everyone.** Battery and heat tuning, languages, accessibility, device test reports, public release.
*Pass:* all section 6 tasks work on at least five brands, from a 4 GB budget phone to a flagship.

**Phase 5: extras.** 4K, several screens, saved workspaces and automation; then remote access over the
internet; then setting up many phones at once for schools. Open source like the rest.
*Pass:* every section 6 task still works without the extras and without our servers.

## 10. Risks and answers

| Risk | Answer |
|---|---|
| A manufacturer blocks window control | Separate adapter per brand; fall back to one full-screen app at a time |
| The helper stops when the phone restarts | Restart it automatically where Android allows; otherwise one tap with clear guidance |
| Some banking apps refuse to run while developer options are on | Warn during setup; offer a simple way to turn them off and on |
| The helper has powerful access | Accept commands only from our own app, encrypt every connection, confirm each new screen on the phone, publish the helper's source |
| Paid video apps show a black picture | Protected video cannot be streamed; say so plainly and use direct output where the app permits it |
| Phone heats up or battery drains | Lower frame rate by temperature; recommend a charger; charge over USB where possible |
| Low memory closes apps | Limit open windows by memory; restore what was open |
| Browsers on smart TVs vary widely | Offer the TV app; treat TV browsers as best effort |
| Someone offers an altered, harmful copy under our name | Sign our releases, say where the real ones are, reserve the [name and logo](TRADEMARKS.md) |
| App store rejects the Full level | Offer direct download as well; keep Basic acceptable by itself |

**Limits no software can remove:** an app cannot add video output to a USB port that
lacks it (rows 1, 2 and 4 are the way around this), and Windows programs will not run
as Android apps. Web versions cover many of those needs.

## 11. Open source

**Everything is open source under the [MIT licence](LICENSE), for everyone and for good** (decided 2026-12-16).
Xploitwizer will never bring out a paid version or closed parts. This covers apps, helper, engine, receivers,
documents, and the extras of Phase 5.

- Anyone may use, change, share and sell Deskwizer, as long as the copyright and licence text stay with it.
- **What MIT does not do:** others may build closed products from it and need not share their changes.
- There are no ads, and no user data is sold.
- One public repository on Xploitwizer's GitHub holds everything.
- The name and logo are [reserved](TRADEMARKS.md), so that nobody passes off an altered app as ours.
- Contributions come under the same licence.
- Libraries must fit: MIT, BSD, ISC, Apache-2.0 and similar, no GPL. See [libraries](docs/third-party.md).
  The build checks the Rust libraries and the page, and puts all licence texts into the apps.

**Before the first public release**

- Have a lawyer look over the licence and the rules for the name and logo.

## 12. Name

**Deskwizer, "by Xploitwizer"** (confirmed 2026-12-15). It says what the product does, shares the brand's
ending, and keeps "xploit" out of the app name, where it could worry people who are
being asked to grant powerful access.

Checked on 2026-12-15: `deskwizer.com`, `deskwizer.app` and the GitHub name `deskwizer` had no
registration on record, and a web search found no product with this exact name. The nearest is
Steelcase's DeskWizard, a desk-booking device, so a proper trademark search is still needed.

| Alternative | Note |
|---|---|
| Dockwizer | Also unregistered, but suggests a dock is required |
| PocketWizer | Also unregistered, but very close to PocketWizard, a photography brand |

Android package names: `com.xploitwizer.deskwizer`, and `com.xploitwizer.deskwizer.tv` for the TV. They cannot change after the app is published.

## 13. Code layout

One public repository, all under the MIT licence:

```
android/app        Shell UI, setup, phone trackpad (Kotlin)
android/helper     Privileged helper (Kotlin)
android/tv         TV receiver
engine/core        Session, protocol, adaptive quality (Rust)
engine/transport   Wi-Fi/WebRTC, USB (Rust)
engine/starter     Starts the helper from the phone (Rust)
engine/android     Bindings to Kotlin and the hardware encoder (Rust)
receiver/desktop   Windows, Linux, macOS app (Rust)
receiver/web       Browser page (TypeScript)
docs               Guides, architecture, security, test results for each device
tests/e2e          Tests with a device
```

Later, for Phase 5:

```
remote/            Internet remote access service
manage/            Setting up many phones at once, for schools
```

## 14. Decisions still open

1. Register the domains and accounts, and run a trademark search.
2. How costs such as servers for remote access are covered, now that nothing is sold.
3. Phones and TVs available for testing, with brand, model and memory.
4. A contact address for security reports.
