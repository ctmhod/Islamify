#!/usr/bin/env bash
# Verify published release APKs: apksigner, badging, and install 0.3.36 then update to 0.3.37 over it.
set -uo pipefail
S=./shots; mkdir -p $S; : > $S/results.txt
BT=$(ls -d $ANDROID_HOME/build-tools/* | sort -V | tail -1); echo "build-tools $BT" | tee -a $S/results.txt
for v in ${VERSIONS:-0.3.36 0.3.37}; do
  curl -sL -o /tmp/I-$v.apk https://github.com/ctmhod/Islamify/releases/download/v$v/Islamify-$v.apk
  { echo "== $v"; ls -l /tmp/I-$v.apk; sha256sum /tmp/I-$v.apk; $BT/apksigner verify --verbose --print-certs /tmp/I-$v.apk 2>&1 | head -20; $BT/aapt2 dump badging /tmp/I-$v.apk 2>&1 | head -8; $BT/zipalign -c -P 16 -v 4 /tmp/I-$v.apk 2>&1 | tail -3; } 2>&1 | tee -a $S/results.txt
done
adb wait-for-device
for v in ${VERSIONS:-0.3.36 0.3.37}; do
  echo "== adb install -r $v" | tee -a $S/results.txt
  adb install -r /tmp/I-$v.apk 2>&1 | tee -a $S/results.txt
  adb shell dumpsys package com.ctmhod.islamify | grep -E "versionName|versionCode|signatures|minSdk" | head -4 | tee -a $S/results.txt
done
adb logcat -d | grep -iE "PackageManager|PackageInstaller|INSTALL_FAILED|parse" | tail -30 > $S/logcat-install.txt
true
