# Changelog

Downloads are on [GitHub](https://github.com/XploitWizer/deskwizer/releases). Dates are when the work was finished.

## 0.1.0, 2026-12-16

The first version anyone can install. It is a preview; what has not been tested yet is listed in
[devices](docs/devices/README.md) and [TVs](docs/tv.md). Everything below is in it.

**Fixed: crashes**
- The desktop could end suddenly when the app's live monitor was hidden and shown again, seen on a vivo phone.
- The app crashed if the touchpad was used in the moment the desktop ended.

**Smaller**
- The phone app is a 6 MB download, the TV app 0.05 MB. The phone app needs a 64-bit phone.

**Licence**
- Deskwizer is open source under the MIT licence, all of it and for good. There will be no paid version.
- Both apps show their licences and those of the libraries inside them, under **Free and open source**.
- The name and logo stay reserved for Xploitwizer; see [TRADEMARKS](TRADEMARKS.md).

**Security**
- [SECURITY](SECURITY.md) says how to report a weakness privately.

**Typing and languages**
- Every keyboard layout and language of the laptop can be typed, including Hindi, accents, input methods and emoji.
- Tablets have an on-screen keyboard with Esc, Tab, Ctrl and arrows.
- Typing Hindi or emoji no longer replaces what was copied.
- On a Mac, Cmd shortcuts work, and letters no longer stay pressed after them.
- The launcher finds apps by their English name too, whatever the language.
- Phone app, desktop, TV app and the page in the browser are in English and Hindi. The app has a language switch.
- Showing the desktop on a TV through the phone, or on the phone itself, now needs Android 13.

**Fixed: danger for the phone**
- When the desktop ended suddenly, the live picture in the app could crash or freeze all of Android.

**Fixed: desktop**
- The Back button on an empty desktop closed the wallpaper and left it black.

**TVs**
- The desktop appears by itself on any TV or monitor that Android drives: USB-C to HDMI, docks, Miracast.
- New app for Android TV, Google TV and Fire TV. It finds the phone by itself and works with the remote control.
- The phone becomes touchpad and keyboard, in any language the phone's keyboard has.
- Mode for TVs that can only copy the phone's screen. It also shows the desktop without any other screen.
- The video encoder sleeps while no browser is connected.

**Logo**
- New mark, a D whose opening is a phone, for the launcher, the TV banner, notifications and the desktop's top bar.
  The launcher icon follows Android's icon shapes and themed colours.
- The browser tab shows it too.

**Phone app**
- New design: a live monitor with a power button, a choice of where to see the desktop, and a dock.
- Setup leads through one step at a time.

**Desktop**
- New design: dock, top bar, quick settings, calendar, full-screen launcher, all-windows view, four
  wallpapers, light and dark.
- Windows can be minimized, resized from every edge, and snapped to halves and quarters. They move without
  lagging behind their title bar.

**Fixed**
- A title bar could be away from its window after the app opened another page.
- Parts of the desktop could vanish while Settings was open.
- Restarting with `scripts/run.sh` could leave a phone setting changed.

## 2026-12-15

- Sound in stereo, on the connected screen or the phone.
- Start from the phone alone, without a computer.
- Wi-Fi connection by QR code or by comparing a number.
- First prototype: apps in windows, shown in a browser.
