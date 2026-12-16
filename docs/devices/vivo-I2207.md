# vivo I2207

Tested 2026-12-15. Android 15, MediaTek MT6877V, 6 GB, kernel 4.19. The new desktop, phone app and TV
support from 2026-12-16 have not been tested on it yet.

| Check | Result |
|---|---|
| Starts without root, by `scripts/run.sh --unplug` | Works |
| Pairing in the app, then **Start desktop** without a computer | Works, about 6 seconds |
| Reconnecting a screen over Wi-Fi after a restart of the desktop | Works |
| Sound behind picture over Wi-Fi | 78 ms (was 1.6 s before silence was marked) |
| From drawn on the phone to shown on the screen | About 35 ms, at 40 to 48 pictures a second during video |
| Sound on the connected screen | Works, stereo, 50 packets a second without gaps |
| Desktop display, taskbar, launcher, title bars | Work |
| App opens in a window (Calculator) | Works |
| Frame rate while the desktop is moving | 58 fps over USB, hardware encoder |
| Memory, app and helper together | About 170 MB, plus 45 MB swapped out |
| Browser connection over Wi-Fi | Works (Chrome, Brave) |
| Move, resize, snap, close; typing; a long session; heat | Not tested yet |

vivo reports wireless debugging as off until the user has answered its question; `Starter.kt` allows
for that.

vivo's audio code needs the helper to have an application object (`ShellContext.kt`), and its display
ignores the first attempt to force a picture (`Desktop.requestKeyframe`).

Known limit: this kernel does not let the helper tie a connection to Wi-Fi ("Operation not
permitted"). Connecting may fail when the Wi-Fi has no internet and mobile data is on.
