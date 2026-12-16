#!/bin/sh
# Builds the browser receiver, the Rust engine and the Android app, in that order.
set -eu
cd "$(dirname "$0")/.."
: "${ANDROID_HOME:=$HOME/Library/Android/sdk}"
export ANDROID_HOME PATH="$HOME/.cargo/bin:$PATH"

(cd receiver/web && { [ -d node_modules ] || npm ci; } && npm run --silent build)
(cd engine && cargo ndk -t arm64-v8a -t x86_64 -P 30 -o ../android/app/src/main/jniLibs build --release -p deskwizer-android)
node scripts/licences.mjs
(cd android && ./gradlew -q :app:assembleDebug :tv:assembleDebug)
echo "Built android/app and android/tv (build/outputs/apk/debug)"
