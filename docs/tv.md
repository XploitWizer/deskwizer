# TVs

Every TV with an HDMI socket can be used. Which way is best depends on the TV and the phone.

Miracast, USB-C and **My TV copies the phone** need Android 13 or newer on the phone. With Android 11 or 12 use
the TV app or a browser.

| Your TV | Best way | Cable | Extra hardware |
|---|---|---|---|
| Android TV, Google TV, Fire TV | [Deskwizer TV app](#deskwizer-tv-app) | No | None |
| Samsung, LG or another smart TV with screen sharing | [Miracast](#miracast) | No | None |
| TV without smart features | [Miracast adapter](#miracast) or any Android TV stick in the HDMI socket | No | Adapter or stick |
| Any TV or monitor, and a phone with video output | [USB-C to HDMI](#usb-c-to-hdmi) | Yes | Adapter |
| TV that can only copy the phone, such as a Chromecast | [My TV copies the phone](#a-tv-that-copies-the-phone) | No | None |
| Newer smart TV with a good browser | Its browser: choose **Laptop** in the app and open the address | No | None |

Except with the TV app and the TV's browser, the phone becomes the touchpad and keyboard by itself
as soon as the TV is connected.

![The phone as touchpad](ui/touchpad.jpg)

## Deskwizer TV app

![Choosing the phone on the TV](ui/tv-app.jpg)

1. Install `Deskwizer TV` on the TV. Until it is in app stores, get `deskwizer-tv-….apk` from
   [the downloads](https://github.com/XploitWizer/deskwizer/releases) and open it with a file manager on the TV, or use `adb install`.
2. Start Deskwizer on the phone. Both must use the same network. The TV may use a network cable.
3. Choose the phone on the TV, compare the number, tap **Allow** on the phone.

| Remote control | Effect |
|---|---|
| Arrows | Move the pointer; hold to go faster |
| OK | Click; hold for a right click |
| Channel, page, or rewind and fast-forward keys | Scroll |
| Back | Back in the app; press twice to leave the desktop |

The phone's touchpad works at the same time and is quicker for longer work.

It needs Android 7.1 or newer on the TV.

## Miracast

TV makers call it Screen Share, Screen Mirroring, Smart View or Wireless Display.

1. Turn screen sharing on at the TV, if it has such a page, or plug a Miracast adapter into HDMI.
2. In the app choose **TV**, then **Find the TV**. The phone's own page for wireless screens opens.
3. Choose the TV. The desktop appears on it by itself.

Not every phone can do this. Some makers, among them Google for its Pixel phones, leave Miracast out.

## USB-C to HDMI

Plug a USB-C to HDMI adapter into the phone and the TV. The desktop appears by itself. This is the
sharpest and quickest way.

It needs a phone with video output on its USB-C port, usually called "DisplayPort over USB-C". Many
budget phones do not have it, and no app can add it. Use another way from the table then.

## A TV that copies the phone

Chromecast and some casting apps show a copy of the phone's screen rather than a second screen.

1. Start casting the phone's screen to the TV.
2. In Deskwizer choose **TV**, then **My TV copies the phone**. The desktop fills the phone's screen, and so the TV.
3. Slide a finger to move the pointer. Tap with three fingers for the keyboard. Swipe back to leave.

## What was tested

| Way | State |
|---|---|
| External display, as with HDMI and Miracast | Tested with a simulated display on the Android 17 emulator: 1080p, 720p and 4:3, connecting and unplugging. **Not yet with a real cable, TV or Miracast adapter** |
| TV app | Tested on the Android TV 14 emulator. Finding the phone was tested on one device only. **Not yet on a real TV or Fire TV** |
| TV that copies the phone | Tested on the emulator's own screen. **Not yet with a Chromecast** |
| Browsers of Samsung and LG TVs | Not tested. Samsung's documentation lists WebRTC, which Deskwizer needs, for only a few recent platform versions, and LG's does not mention it. Use Miracast on these TVs |
