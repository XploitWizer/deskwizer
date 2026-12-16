# Libraries

Deskwizer itself is under the [MIT licence](../LICENSE). It is built with work by others, which keeps its
own licence. Checked on 2026-12-16: all of them may be used in an MIT project, and none is under the GPL.

## Inside the phone app

| Part | Used for | Licence |
|---|---|---|
| Jetpack Compose, Material 3, AndroidX Activity | The phone app's screens | Apache-2.0 |
| ZXing core | Drawing the QR code | Apache-2.0 |
| Kotlin standard library, coroutines, serialization | The language's own libraries | Apache-2.0 |
| Guava ListenableFuture, JSpecify | Come with AndroidX | Apache-2.0 |
| Material Icons by Google | Some of the symbols in `Icons.kt` | Apache-2.0 |
| @noble/hashes | Pairing, in the page for the browser | MIT |
| str0m | WebRTC | MIT or Apache-2.0 |
| tokio, axum | Network connections | MIT |
| libadb | Starting from the phone alone | MIT |
| RustCrypto (`hmac`, `sha2`), `subtle` | Pairing | MIT or Apache-2.0; BSD-3-Clause |
| `jni`, `serde`, `serde_json`, `bytes`, `getrandom`, `futures-util` | Small helpers in the engine | MIT or Apache-2.0; `bytes` MIT |

These bring in more Rust libraries, about 190 in all. Their licences are MIT, Apache-2.0, BSD, ISC,
Unlicense and similar.

## Inside the TV app

Only the Kotlin standard library (Apache-2.0). It loads its page from the phone.

## Only for building and testing

| Part | Licence |
|---|---|
| esbuild, pngjs | MIT |
| TypeScript, jsQR, puppeteer-core | Apache-2.0 |
| JUnit 4 | EPL-1.0 |

## Licence texts in the apps

Most of these licences ask for their text to come with the app. `scripts/licences.mjs`, a step of
`scripts/build.sh`, collects them into `licences.txt` inside each app. People find it under **Free and open
source**, at the end of the phone app's first screen and on the first screen of the TV app.

The script also checks every Rust library and those of the page. If one brings a licence that is not on its list, the
build stops. Add a licence to the list only if it fits MIT.

**Android libraries are not checked by the script.** They bring no licence texts along, so they are named in it by
hand. After adding or updating one, look at `./gradlew :app:dependencies --configuration releaseRuntimeClasspath`,
check its licence, and change the script and this page.
