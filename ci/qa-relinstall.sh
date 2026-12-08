#!/usr/bin/env bash
set -uo pipefail
SHOTS=./shots; mkdir -p "$SHOTS"; : > "$SHOTS/results.txt"
curl -sL -o rel.apk https://github.com/ctmhod/Islamify/releases/download/v0.3.47/Islamify-0.3.47.apk
sha256sum rel.apk | tee -a "$SHOTS/results.txt"
adb shell getprop ro.build.version.release | tee -a "$SHOTS/results.txt"
adb install rel.apk 2>&1 | tee -a "$SHOTS/results.txt"
adb shell pm path com.ctmhod.islamify | tee -a "$SHOTS/results.txt"
adb shell dumpsys package com.ctmhod.islamify | grep -E "versionName|minSdk|signatures|Signing|apkSigningVersion" | head | tee -a "$SHOTS/results.txt"
adb shell am start -n com.ctmhod.islamify/.MainActivity >/dev/null; sleep 6
adb shell screencap -p /sdcard/s.png; adb pull /sdcard/s.png "$SHOTS/d01-launch.png" >/dev/null
