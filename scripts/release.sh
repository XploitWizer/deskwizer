#!/bin/sh
# Builds both apps as they are given to people, signed, and puts them into release/.
# See docs/releasing.md.
set -eu
cd "$(dirname "$0")/.."
: "${ANDROID_HOME:=$HOME/Library/Android/sdk}"
export ANDROID_HOME PATH="$HOME/.cargo/bin:$PATH"

scripts/build.sh
(cd android && ./gradlew -q :app:assembleRelease :tv:assembleRelease)
VERSION=$(sed -n 's/.*versionName = "\(.*\)"/\1/p' android/app/build.gradle.kts)
rm -rf release && mkdir release
# Fails if the key was missing.
cp android/app/build/outputs/apk/release/app-release.apk "release/deskwizer-$VERSION.apk"
cp android/tv/build/outputs/apk/release/tv-release.apk "release/deskwizer-tv-$VERSION.apk"
TOOLS=$(ls -d "$ANDROID_HOME"/build-tools/* | sort -V | tail -1)
for apk in release/*.apk; do "$TOOLS/apksigner" verify --print-certs "$apk" | grep 'SHA-256 digest' | head -1; done
(cd release && shasum -a 256 ./*.apk | sed 's| \./| |' > SHA256SUMS.txt && cat SHA256SUMS.txt)
ls -lh release
