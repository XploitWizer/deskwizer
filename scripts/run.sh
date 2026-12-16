#!/bin/sh
# Installs Deskwizer on a connected device and starts the desktop.
# Usage: scripts/run.sh [--unplug] [device serial] [port]
#
# Normally the desktop stops with Ctrl+C or when the cable is removed. With --unplug it keeps
# running, so the phone can be used over Wi-Fi alone. Stop it in the Deskwizer app.
# DESKWIZER_APK=release/deskwizer-….apk installs that file instead of the last debug build.
set -eu
cd "$(dirname "$0")/.."
: "${ANDROID_HOME:=$HOME/Library/Android/sdk}"
UNPLUG=
[ "${1:-}" = --unplug ] && { UNPLUG=1; shift; }
[ $# -ge 1 ] && export ANDROID_SERIAL="$1"
PORT="${2:-8787}"
APP=com.xploitwizer.deskwizer
ADB="$ANDROID_HOME/platform-tools/adb"

# Only one desktop can run at a time. The pattern is written so that it does not match itself.
# Ending it this way does not put the phone's settings back. The old values stay saved, and the new one
# restores them when it is stopped in the app.
"$ADB" shell "pkill -f '$APP.helper.[M]ain'; for i in 1 2 3 4 5 6 7 8 9 10 11 12 13 14 15 16 17 18 19 20; do
    pgrep -f '$APP.helper.[M]ain' >/dev/null || break; sleep 0.25; done" || true
"$ADB" install -r "${DESKWIZER_APK:-android/app/build/outputs/apk/debug/app-debug.apk}"
APK=$("$ADB" shell pm path "$APP" | head -1 | cut -d: -f2 | tr -d '\r')
START="CLASSPATH=$APK exec app_process / $APP.helper.Main $PORT"

if [ -n "$UNPLUG" ]; then
    # The log contains the secret link, so other apps must not be able to read it.
    LOG=/data/local/tmp/deskwizer.log
    "$ADB" shell "rm -f $LOG; umask 077; nohup setsid sh -c '$START --detached' >$LOG 2>&1 </dev/null &"
    for _ in 1 2 3 4 5 6 7 8 9 10; do
        "$ADB" shell "grep -q READY $LOG" 2>/dev/null && {
            echo "Deskwizer is running. Follow the instructions on the phone; you can unplug it now."
            exit 0
        }
        sleep 1
    done
    "$ADB" shell "cat $LOG" | sed 's/token=.*/token=…/' >&2
    exit 1
fi

"$ADB" forward "tcp:$PORT" "tcp:$PORT"
trap '"$ADB" forward --remove "tcp:$PORT" >/dev/null 2>&1 || true' EXIT INT TERM
"$ADB" shell "$START"
