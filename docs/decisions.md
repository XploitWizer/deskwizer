# Decisions

What was decided, why, and what it costs. Newest first.

| Date | Decision | Why | Price |
|---|---|---|---|
| 2026-12-16 | The website is deskwizer.xploitwizer.com | It belongs to Xploitwizer already | |
| 2026-12-16 | Security problems are reported through GitHub's private form; see [SECURITY](../SECURITY.md) | Private, and no email address has to be published | Reporters need a GitHub account |
| 2026-12-16 | The name and logo are reserved for Xploitwizer; see [TRADEMARKS](../TRADEMARKS.md) | People must be able to tell our app from an altered one, because it gets powerful access | Versions by others need their own name |
| 2026-12-16 | Everything is open source under the MIT licence for good, on Xploitwizer's GitHub; never a paid version | Deskwizer should belong to everyone | Others may build closed products from it; nothing is earned by selling features |
| 2026-12-16 | Samsung and LG TVs are served by Miracast, not by their browsers | Their documents promise WebRTC for few or no versions; Miracast is built into many of them | Needs a phone that supports Miracast |
| 2026-12-16 | The TV app shows the browser page instead of having its own player | One implementation of pairing, encryption, picture and sound. The app stays below 1 MB | Depends on the TV's web component |
| 2026-12-16 | TVs driven by the phone get pictures through the helper, not video and not the desktop's layers | Sharp and quick without encoding. Mirroring the layers themselves could crash all of Android | Needs Android 13; on 11 and 12 the TV app and the browser remain |
| 2026-12-16 | Screens send text for every letter that is not on a US keyboard | Works with every layout, language and input method | Such letters go through the clipboard, which is put back |
| 2026-12-16 | The touchpad passes on text itself | Android opens no keyboard for our display | |
| 2026-12-16 | Windows are covered by pictures while they move | Android is too slow to keep title bar and app together | More code in `Windows.kt` |
| 2026-12-16 | Glass shows a blurred wallpaper, not the windows behind | Live blur is too expensive for budget phones | A window under the dock does not shine through |
| 2026-12-16 | The dock hides only when a window needs its place | New users must find it; small screens need the space | |
| 2026-12-15 | Sound and picture are separate streams | Together, browsers delay the picture | Sound can be up to about 0.1 s late |
| 2026-12-15 | Start through the phone's own wireless debugging | Works without root and without a computer | Needs Developer options and Wi-Fi |
| 2026-12-15 | Wi-Fi uses WebRTC, with our own pairing | Encrypted and quick in every browser without a certificate | The page itself loads unencrypted |
| 2026-12-15 | Rust for the engine, Kotlin for Android, TypeScript for the page | Speed where it counts, Android's own language where its system is used | Three languages |
| 2026-12-15 | Name: Deskwizer, by Xploitwizer | See [PLAN](../PLAN.md), section 12 | |

Still open: how servers are paid for. See
[PLAN](../PLAN.md), section 14.
