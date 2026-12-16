# Design

## Idea

**The phone is the computer.** So the app does not describe a computer, it shows one: a monitor with the
real desktop on it, a power button, and the question where to see it. Desktop, phone app and TV app share
one landscape, one kind of glass and one accent colour.

![Dark mode](ui/dark.jpg)

## Rules

1. **One thing to do next.** Each state has one filled button. Everything else is quiet.
2. **Show, then tell.** A live picture or a symbol first, one sentence second.
3. **Answer at once.** Something moves the moment a person clicks, even if Android needs seconds.
4. **Movement explains.** Windows go to and come from their dock icon. Nothing moves for decoration.
5. **Still means free.** Nothing repeats endlessly. A still screen draws nothing and costs no battery.
6. **Cheap effects only.** If a 4 GB phone cannot do it smoothly, it is not part of the design.
7. **Plain words.** Say what a person sees and does, never how it works inside.

## Logo

A D whose opening is a phone: the phone is at the heart of the computer. One solid shape in one colour, white on
`#0B6675` in the launcher, the colour of the text everywhere else. Keep free space around it as wide as the opening.
No gradient, shadow or outline. `ic_launcher_foreground.xml`, `ic_notification.xml`, `Icons.logo` and the tab icon in
`receiver/web/src/index.html` hold the same shape; change them together.

## Colours and scenery

`Scene` in `Wallpaper.kt` defines four landscapes, drawn by the phone itself. They fit any screen size and
add nothing to the download. Each brings an accent colour; `Look` derives everything else for light and dark.

| Scene | Accent |
|---|---|
| Monsoon | Teal `#0E8F9C` |
| Saffron | Orange `#E0612F` |
| Himalaya | Blue `#3B6FE0` |
| Blossom | Pink `#C2457F` |

Red (`Danger`) means closing or stopping, nothing else. Title bars take the colour of their app.

## Sizes on the desktop, in dp

| | |
|---|---|
| Top bar | 32 |
| Title bar | 36 |
| Window corners | 12, square when a window fills its part of the screen |
| Dock | 66 high, 8 from the edge, icons 48 and up to 68 under the mouse |
| Edge of a window that can be pulled | 6 |

## Times

| | |
|---|---|
| Panels appear | 170 ms |
| Launcher | 180 ms |
| Window snaps or grows | 220 ms |
| Window flies into the dock | 300 ms |

## Phone app

| State | Screen |
|---|---|
| Not set up | Dark monitor and one setup step at a time |
| Off | Dark monitor with a glowing power button |
| Starting | The same monitor says what is happening |
| On | Live monitor, where to see it, and a dock with touchpad, sound and power |
| A screen asks to connect | Six large digits to compare, and two buttons |
| Controlling a TV | Black touchpad that dims after 20 seconds |

Text scales with the phone's setting. Checked at 360 dp width with text at 130%.

## TV app

Always dark, text from 16 sp up, and one focused element that stands out clearly.
