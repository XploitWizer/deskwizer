#!/bin/sh
# Builds the browser receiver, the Rust engine and the Android app, in that order.
set -eu
cd "$(dirname "$0")/.."
: "${ANDROID_HOME:=$HOME/Library/Android/sdk}"
export ANDROID_HOME PATH="$HOME/.cargo/bin:$PATH"

(cd receiver/web && { [ -d node_modules ] || npm ci; } && npm run --silent build)
# Error messages in the engine name source files. They must not tell whose computer built it.
export RUSTFLAGS="--remap-path-prefix=$HOME/.cargo=cargo --remap-path-prefix=$PWD=deskwizer"
export CFLAGS="-ffile-prefix-map=$HOME/.cargo=cargo -ffile-prefix-map=$PWD=deskwizer"
(cd engine && cargo ndk -t arm64-v8a -t x86_64 -P 30 -o ../android/app/src/main/jniLibs build --release -p deskwizer-android)
node scripts/licences.mjs
(cd android && ./gradlew -q :app:assembleDebug :tv:assembleDebug)
echo "Built android/app and android/tv (build/outputs/apk/debug)"
