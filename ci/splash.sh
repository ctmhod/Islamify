#!/usr/bin/env bash
# Cold-start launch screen capture (screen recording -> frames), light and dark.
set -uo pipefail
SHOTS=./shots; mkdir -p "$SHOTS"
PKG=com.ctmhod.islamify
adb wait-for-device
adb shell input keyevent 82 || true
adb install -r app/build/outputs/apk/debug/app-universal-debug.apk
adb shell getprop ro.build.version.sdk > "$SHOTS/sdk.txt"
for mode in no yes; do
  adb shell cmd uimode night $mode; sleep 2
  adb shell am force-stop $PKG; adb shell pm clear $PKG >/dev/null; sleep 1
  adb shell screenrecord --time-limit 4 /sdcard/sp.mp4 &
  SR=$!; sleep 1
  adb shell am start -n $PKG/.MainActivity >/dev/null
  wait $SR
  adb pull /sdcard/sp.mp4 "$SHOTS/splash-$mode.mp4" >/dev/null 2>&1
  ffmpeg -loglevel error -y -i "$SHOTS/splash-$mode.mp4" -vf fps=12 "$SHOTS/splash-$mode-%02d.png" || true
done
