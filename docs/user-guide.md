# User guide

Deskwizer turns an Android phone into a computer. The phone does the work; a laptop, tablet or TV
you already have is the screen.

![The app with the computer switched off](ui/phone-start.jpg) ![The app with the computer switched on](ui/phone-home.jpg)

## Install it

1. On the phone, open [the downloads](https://github.com/XploitWizer/deskwizer/releases) and get the newest `deskwizer-….apk`, about 6 MB. The
   file with `tv` in its name is for TVs; see [TVs](tv.md).
2. Open the file. Android asks whether the browser may install apps; allow it for this once.

It is a preview for trying out. Deskwizer gets powerful access to the phone, so install it only from that page.
If Android says the app cannot be installed, the phone may be too old: it needs Android 11 and a 64-bit chip.

## Set it up once

You need Wi-Fi. It takes a few minutes and no computer.
The app shows one step at a time:

1. **Turn on Developer options.** Open About phone and tap "Build number" seven times. Some phones call
   it "Software version".
2. **Connect to Wi-Fi.** It does not need internet.
3. **Pair Deskwizer with the phone.** Tap **Begin**, turn on "Wireless debugging", tap its name, then "Pair
   device with pairing code". Pull down the notifications and type the six digits under Deskwizer.

This gives Deskwizer the right to open apps in windows. [Security](security.md) explains what that means.

## Switch it on

Press the power button in the app. The little monitor then shows your desktop, live. The first time
on each Wi-Fi, Android asks whether to allow wireless debugging. Tap Allow.

## See it on a screen

Under **Where do you want to see it?** choose:

| | What to do |
|---|---|
| **Laptop** | Connect it to the same Wi-Fi. Open the address the app shows in its browser. Compare the number on both screens and tap Allow |
| **TV** | With or without a cable; see [TVs](tv.md) |
| **Tablet** | Scan the code with its camera. This works for another phone too |
| **This phone** | Use the desktop right on the phone |

No Wi-Fi around? Turn on the phone's hotspot and connect the laptop or tablet to that.

Only tap **Allow** if you are connecting a screen right now and both show the same number.

## The desktop

![Apps in windows](ui/windows.jpg)

| To | Do this |
|---|---|
| Open an app | Click it in the dock, or click the first dock icon for all apps and type its name |
| Move a window | Drag its title bar |
| Fill half or a quarter of the screen | Drag the window to an edge or a corner |
| Fill the whole screen | Double-click the title bar, or drag it to the top |
| Change its size | Drag any edge or corner |
| Put it away | Click the line in the title bar. It shrinks into the dock; click its icon to bring it back |
| See all windows | Click the second dock icon |
| Keep an app in the dock | Right-click it, or hold a finger on it, then **Keep in dock** |
| Change volume, dark mode or wallpaper | Click the battery at the top right |

The dock moves out of the way when a window needs the space. Move the mouse to the bottom edge, or tap
the small line there, to get it back.

## The phone as touchpad and keyboard

Tap **Touchpad** in the app. With a TV it opens by itself.

| Fingers | Effect |
|---|---|
| Slide one | Move the pointer |
| Tap with one | Click |
| Tap, then slide | Drag |
| Slide two | Scroll |
| Tap with two | Right click |
| Tap with three | Open or close the keyboard |

**Keyboard** opens the phone's own keyboard, in any language it has. Words in Hindi and other scripts
appear when the word is finished.

A mouse and keyboard connected to the phone by Bluetooth or cable work as well.

## Typing

| On | How |
|---|---|
| Laptop | Just type. Every keyboard and language of the laptop works, including Hindi input tools. On a Mac, Cmd+C, Cmd+V and the like work as Ctrl does |
| Tablet | Tap the keyboard button at the right edge. Above the tablet's keyboard is a row with Esc, Tab, Ctrl and arrows. Tap Ctrl, then a letter, for a shortcut |
| TV | Use the phone as the keyboard; see above |

Cmd+W, Cmd+T, Cmd+Q and a few others belong to the browser and cannot reach the desktop.

## Language

![The app in Hindi](ui/phone-hindi.jpg)

The app speaks English and Hindi and follows the phone. To choose another language than the phone's, tap
its name at the top right while the desktop is switched off (Android 13 and newer). The page on the laptop follows the
laptop's browser.

## Sound

Sound plays on the connected laptop or tablet. Browsers only allow that after a click or key press.
Tap **Sound** in the app to hear it on the phone or its headphones instead. A TV that the phone itself
drives plays the sound like any TV would.

## Switch it off

Tap **Stop desktop**. Open apps move back to the phone and its settings are put back.

To remove Deskwizer's access completely, open Developer options, then Wireless debugging, forget
"Deskwizer@this-phone", and uninstall the app.
