# Architecture

One desktop, many outputs. The desktop is always the same Android display. Only the way its picture
reaches a screen changes.

```
   Apps in windows + our dock, top bar, frames            (android/app, on the desktop display)
                        |
               Desktop display 1920x1080                  (created by android/helper)
            /           |             \
   pictures handed   hardware video    pictures handed
   to a TV window    encoder (H.264)   to the phone's screen
        |               |                   |
   HDMI, Miracast   Rust engine         live monitor in the app,
                    /        \          "This phone"
              USB cable     Wi-Fi (WebRTC)
                    \        /
             page in a browser or in the TV app
```

## Parts

| Folder | Language | Job |
|---|---|---|
| `android/helper` | Kotlin | Runs as a separate process with the rights of Android's debugging shell. Creates the display, runs the encoder, records sound, injects input, controls windows |
| `android/app` | Kotlin, Compose | The phone app, the touchpad, and everything drawn on the desktop |
| `android/tv` | Kotlin | The app for Android TV, Google TV and Fire TV: finds phones and shows the browser page |
| `engine/core` | Rust | Messages, key codes, pairing mathematics, dropping of old frames |
| `engine/transport` | Rust | Web server, USB and Wi-Fi connections |
| `engine/starter` | Rust | Talks to the phone's own wireless debugging to start the helper |
| `engine/android` | Rust | Connects the engine to Kotlin |
| `receiver/web` | TypeScript | The page that shows the desktop. Built into the engine |

## Processes on the phone

1. **The app** starts as an ordinary app. To switch the desktop on it connects to the phone's wireless
   debugging (`engine/starter`) and runs the helper. `scripts/run.sh` does the same from a computer.
2. **The helper** (`Main.kt`) runs under `app_process` with the shell's identity. It loads the engine and
   starts the app again as an *instrumentation*, which allows it to lend the app a permission.
3. **The app's process** then holds both the phone app and the desktop's own parts. If it dies, the
   helper opens it again. If the helper dies, Android ends the instrumentation.

They talk through `IHelper.aidl`. Only the app's user id may call it.

## Desktop (`android/app/.../desktop`)

| File | Job |
|---|---|
| `DesktopShell` | Puts everything together |
| `Windows` | Open windows, and what can be done to them |
| `WindowLayout` | Pure arithmetic: placing, snapping, limits |
| `WindowChrome` | Draws title bars, shadows, rounded corners and the minimize animation |
| `Dock`, `TopBar`, `Launcher`, `Overview`, `Panels` | The visible parts |
| `Wallpaper`, `Look`, `Icons` | Scenery, colours, glass, symbols |
| `Overlays`, `TopWindow`, `Cursor` | System windows, and the pointer of the phone's touchpad |

## TVs (`android/app/.../tv` and `remote`)

`Tvs` watches for displays that Android marks for presentations. HDMI, docks and Miracast all appear that
way. For each it opens a window with a `DesktopView`. The helper (`Mirrors`) lets Android draw a copy of the
desktop into pictures and puts each one into that window. Nothing is copied by the processor or encoded, and
without connected browsers the encoder sleeps.

`Remote` moves the pointer and sends keys. `TouchpadGestures` turns fingers into mouse actions.

## Typing

| Where one types | What happens |
|---|---|
| Browser | `keys.ts` decides between key and text. An invisible field receives input methods, dictation and on-screen keyboards; `typing.ts` sends what changed in it |
| Phone as touchpad | `Typing` does the same for the phone's keyboard |
| Keyboard connected to the phone | `Remote.key` sends the letter if it is not the one a US keyboard has there |

All end in the helper's `Keyboard`. It types what is on a US keyboard, and pastes the rest, because Android
lets no one else write into another app's text field. One thread keeps the order. The clipboard is
put back afterwards.

## Things worth knowing before changing the code

**Android's limits**

- **Hidden Android calls live only in `SystemApi.kt`.** They are what breaks on new versions and brands.
- **System windows must be claimed first.** Settings and banking apps hide the overlays of ordinary apps.
  Android decides when a process opens its first window, so `DesktopInstrumentation.onCreate` opens one
  while the helper lends its right.
- **Overlays that stay open must be trusted.** Otherwise Android blocks clicks on the apps below them.
- **Android sometimes moves a window by itself** when its app opens another page, and for a while reports
  a place where the window is not. `WindowControl` reads `windowPlaces`, corrects up to four times, then
  accepts what it finds.
- **Window moves are slow.** Android plays every move it is sent, some taking over a second.
  `WindowControl` sends the next only when the last has arrived.
- **A display of its own focus gets no on-screen keyboard.** So the touchpad receives the phone's keyboard
  and passes the text on.
- **Android must never have to wait for our app.** If it does while our app waits for Android, the whole phone
  freezes for a minute and restarts. Two ways of mirroring the desktop did that, only once in ten times
  and only when the desktop ended suddenly; `Mirrors` explains them. Run `test:survive` after changing it.
- **Android returns pictures late** while their window is hidden. `Mirrors` counts the ones it has handed out and
  skips new ones until one comes back; asking for too many ends the helper.
- **The helper can be gone at any moment,** and some phones report that only seconds later. `HelperLink` makes
  late calls do nothing, so always get the helper through it.
- **An app's own language does not reach windows on other displays.** `DeskTheme` passes it on.
- **Some layers are never mirrored,** among them the highest one. That is why `Overlays.keepOnTop` opens
  the pointer again after every other overlay.

**Our solutions**

- **Covers hide Android's delays.** A window that moves, opens or changes size is replaced by a live
  picture of itself (`Cover`) while the real one gets into position below. A moving window is parked in
  the lower right corner, where Android insists on showing a strip of it; `Patch` paints over that.
- **One view draws every window frame.** Apps cannot sort overlays between other apps' windows, so
  `WindowChrome` lies above all of them and leaves out what a window in front should cover.
- **Frosted glass is not live blur.** Panels show a blurred copy of the wallpaper, which is free to draw.

**Picture and sound**

- **A slow receiver skips ahead.** It waits for the next keyframe instead of playing old pictures.
- **A still desktop draws nothing,** so a new screen would stay black. `Desktop.requestKeyframe` forces a
  picture and checks that it came; some phones need several tries.
- **Sound and picture are separate streams.** Browsers would otherwise delay the picture to match.
- **Silence is announced.** Only a tiny marker is sent while the phone is silent. Without it, browsers
  play everything that follows too late.

**Connections**

- **Debugging is on only as long as needed.** The app turns wireless debugging on to start the helper,
  which turns it off again. USB debugging has to stay on while the desktop runs, because Android ends
  the helper with it; if the app turned it on, it goes off again at the end.
- **Sockets are tied to their network.** Otherwise Android may answer over mobile data.
- **The phone's settings are saved before they are changed** (`Phone.kt`). They are restored at Stop, or by
  the next desktop's Stop if this one was killed.
