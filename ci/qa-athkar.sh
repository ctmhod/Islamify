#!/usr/bin/env bash
# Athkar tab screenshot QA: seeds an onboarded Cairo profile, opens the Athkar tab, shoots light and dark.
set -uo pipefail
SHOTS=./shots; mkdir -p "$SHOTS"; : > "$SHOTS/results.txt"
PKG=com.ctmhod.islamify
shot() { adb shell screencap -p /sdcard/s.png; adb pull /sdcard/s.png "$SHOTS/$1" >/dev/null; echo "shot $1"; }
adb install -r app/build/outputs/apk/debug/app-arm64-v8a-debug.apk | tee -a "$SHOTS/results.txt"
adb shell wm dismiss-keyguard >/dev/null 2>&1 || true
adb root >/dev/null 2>&1 || true; sleep 2; adb wait-for-device
eval "$(python3 ci/prayertimes.py 30.0444 31.2357 Africa/Cairo)"
for TH in light dark; do
  TV=1; [ "$TH" = dark ] && TV=2
  printf "%s\n" "<?xml version='1.0' encoding='utf-8' standalone='yes' ?>" "<map>" \
    "    <boolean name=\"onboarded\" value=\"true\" />" "    <string name=\"city_name\">Cairo</string>" \
    "    <long name=\"city_lat\" value=\"$CITY_LAT_BITS\" />" "    <long name=\"city_lon\" value=\"$CITY_LON_BITS\" />" \
    "    <string name=\"city_tz\">Africa/Cairo</string>" "    <string name=\"city_method\">EGY</string>" \
    "    <int name=\"theme\" value=\"$TV\" />" "    <string name=\"lang\">en</string>" "</map>" > /tmp/prefs.xml
  adb shell am force-stop $PKG
  adb shell "mkdir -p /data/data/$PKG/shared_prefs"
  adb push /tmp/prefs.xml /data/data/$PKG/shared_prefs/islamify.xml >/dev/null
  AUID=$(adb shell stat -c '%u' /data/data/$PKG | tr -d '\r')
  adb shell "chown $AUID.$AUID /data/data/$PKG/shared_prefs/islamify.xml; chmod 660 /data/data/$PKG/shared_prefs/islamify.xml"
  adb shell am start -n $PKG/.MainActivity >/dev/null; sleep 8
  for i in 1 2 3; do adb shell uiautomator dump /sdcard/u.xml >/dev/null 2>&1 && adb pull /sdcard/u.xml /tmp/u.xml >/dev/null 2>&1 && break; sleep 2; done
  XY=$(python3 - <<'PY'
import re
s=open('/tmp/u.xml',encoding='utf-8',errors='ignore').read()
m=re.search(r'content-desc="tab_adhkar"[^>]*bounds="\[(\d+),(\d+)\]\[(\d+),(\d+)\]"',s) or re.search(r'bounds="\[(\d+),(\d+)\]\[(\d+),(\d+)\]"[^>]*content-desc="tab_adhkar"',s)
print((int(m[1])+int(m[3]))//2,(int(m[2])+int(m[4]))//2) if m else print("")
PY
)
  echo "$TH tab_adhkar at: $XY" | tee -a "$SHOTS/results.txt"
  [ -n "$XY" ] && adb shell input tap $XY
  sleep 3; shot "athkar-$TH.png"
  adb shell uiautomator dump /sdcard/u.xml >/dev/null 2>&1; adb pull /sdcard/u.xml "$SHOTS/athkar-$TH.xml" >/dev/null 2>&1
  for t in "Morning Adhkar" "Evening Adhkar"; do grep -q "$t" "$SHOTS/athkar-$TH.xml" && echo "PASS $TH has $t" | tee -a "$SHOTS/results.txt" || echo "FAIL $TH has $t" | tee -a "$SHOTS/results.txt"; done
  for t in "Sleep Adhkar" "After-prayer" "Wake-up"; do grep -q "$t" "$SHOTS/athkar-$TH.xml" && echo "FAIL $TH still shows $t" | tee -a "$SHOTS/results.txt" || echo "PASS $TH no $t" | tee -a "$SHOTS/results.txt"; done
done
! grep -q '^FAIL' "$SHOTS/results.txt"
