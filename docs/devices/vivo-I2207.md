# vivo I2207

Tested 2026-12-15 and 2026-12-16. Android 15, MediaTek MT6877V, 6 GB, kernel 4.19.

**The new desktop and phone app, 2026-12-16,** over USB, in a short test while its owner used the phone:

| Check | Result |
|---|---|
| Installing over the old version, start | Works |
| Dock, top bar, menu, launcher with search | Work |
| Calculator in a window: move, resize, snap to the left half | Work |
| Maximize, minimize, restore, close; typing; TVs; a long session; heat | Not tested yet |
| Hiding and showing the app while the desktop moves | **Crashed.** Fixed in 0.1.0; the fix is tested on the emulator only |
| Pictures a second while a window moves, with the live monitor in the app at the same time | 11 in one measurement. Too few; to be looked into |
| Memory | App 242 MB, helper 81 MB |

**The first prototype, 2026-12-15:**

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

vivo reports wireless debugging as off until the user has answered its question; `Starter.kt` allows
for that.

vivo's audio code needs the helper to have an application object (`ShellContext.kt`), and its display
ignores the first attempt to force a picture (`Desktop.requestKeyframe`).

Known limit: this kernel does not let the helper tie a connection to Wi-Fi ("Operation not
permitted"). Connecting may fail when the Wi-Fi has no internet and mobile data is on.
