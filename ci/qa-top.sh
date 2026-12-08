#!/usr/bin/env bash
# Overlay permission QA: optional adhan screen; explanation, blocked-steps sheet, nothing requested at first launch.
set -uo pipefail
SHOTS=./shots; mkdir -p "$SHOTS"; : > "$SHOTS/results.txt"
PKG=com.ctmhod.islamify
shot() { adb shell screencap -p /sdcard/s.png; adb pull /sdcard/s.png "$SHOTS/$1.png" >/dev/null; adb shell uiautomator dump /sdcard/u.xml >/dev/null 2>&1; adb pull /sdcard/u.xml "$SHOTS/$1.xml" >/dev/null 2>&1; echo "shot $1"; }
chk() { # name file pattern want(1=present,0=absent)
  if grep -q "$3" "$SHOTS/$2.xml"; then [ "$4" = 1 ] && echo "PASS $1" || echo "FAIL $1"; else [ "$4" = 1 ] && echo "FAIL $1" || echo "PASS $1"; fi | tee -a "$SHOTS/results.txt"; }
tap() { # text or content-desc
  for i in 1 2 3; do adb shell uiautomator dump /sdcard/u.xml >/dev/null 2>&1 && adb pull /sdcard/u.xml /tmp/u.xml >/dev/null 2>&1 && break; sleep 2; done
  XY=$(T="$1" python3 - <<'PY'
import re,os
t=os.environ['T']; s=open('/tmp/u.xml',encoding='utf-8',errors='ignore').read()
for m in re.finditer(r'<node [^>]*>',s):
    n=m.group(0)
    if f'text="{t}"' in n or f'content-desc="{t}"' in n:
        b=re.search(r'bounds="\[(\d+),(\d+)\]\[(\d+),(\d+)\]"',n)
        print((int(b[1])+int(b[3]))//2,(int(b[2])+int(b[4]))//2); break
PY
)
  echo "tap '$1' at: $XY" | tee -a "$SHOTS/results.txt"; [ -n "$XY" ] && adb shell input tap $XY; sleep 2
}
run_shots() { # prefix
  APKF="$2"
  adb install -r "$APKF" | tee -a "$SHOTS/results.txt"
  adb shell wm dismiss-keyguard >/dev/null 2>&1 || true
  adb root >/dev/null 2>&1 || true; sleep 2; adb wait-for-device
  eval "$(python3 ci/prayertimes.py 30.0444 31.2357 Africa/Cairo)"
  printf "%s\n" "<?xml version='1.0' encoding='utf-8' standalone='yes' ?>" "<map>" \
    "    <boolean name=\"onboarded\" value=\"true\" />" "    <string name=\"city_name\">My location</string>" \
    "    <long name=\"city_lat\" value=\"$CITY_LAT_BITS\" />" "    <long name=\"city_lon\" value=\"$CITY_LON_BITS\" />" \
    "    <string name=\"city_tz\">Africa/Cairo</string>" "    <string name=\"city_method\">EGY</string>" \
    "    <int name=\"theme\" value=\"1\" />" "    <string name=\"lang\">en</string>" "</map>" > /tmp/prefs.xml
  adb shell am force-stop $PKG
  adb shell "mkdir -p /data/data/$PKG/shared_prefs"
  adb push /tmp/prefs.xml /data/data/$PKG/shared_prefs/islamify.xml >/dev/null
  AUID=$(adb shell stat -c '%u' /data/data/$PKG | tr -d '\r')
  adb shell "chown $AUID.$AUID /data/data/$PKG/shared_prefs/islamify.xml; chmod 660 /data/data/$PKG/shared_prefs/islamify.xml"
  adb shell pm grant $PKG android.permission.POST_NOTIFICATIONS >/dev/null 2>&1 || true
  adb shell appops set $PKG SYSTEM_ALERT_WINDOW deny >/dev/null 2>&1 || true
  
  launch() { adb shell am start -n $PKG/.MainActivity >/dev/null; sleep 6; }
  launch; shot $1-home
  tap tab_adhkar; sleep 2; shot $1-adhkar
  tap tab_quran; sleep 3; shot $1-quran
  tap tab_tools; sleep 1; adb shell input tap 276 100; sleep 2; shot $1-tools
  adb shell input tap 276 100; sleep 3; shot $1-settings
  adb shell input tap 276 100; sleep 2
  tap "Qibla direction"; sleep 4; shot $1-qibla
  adb shell input keyevent KEYCODE_BACK; sleep 1
  # names in English: Listen reciter list
  adb shell am start -n $PKG/.MainActivity >/dev/null; sleep 3
  tap tab_tools; sleep 1; adb shell input tap 276 100; sleep 2
  find_scroll "Listen to the Quran"; tap "Listen to the Quran"; sleep 4; shot $1-listen
  tap ln_reciter_pick; sleep 5; shot $1-reciters
  adb shell input swipe 160 500 160 200 300; sleep 1; shot $1-reciters2
  adb shell input keyevent KEYCODE_BACK; sleep 1; adb shell input keyevent KEYCODE_BACK; sleep 1
  # muezzin picker
  adb shell am start -n $PKG/.MainActivity >/dev/null; sleep 3
  tap tab_tools; sleep 1; adb shell input tap 276 100; sleep 2
  find_scroll "Prayer time alerts"; tap "Prayer time alerts"; sleep 2; tap "Adhan"; sleep 2; shot $1-adhan-row
  tap "Muezzin"; sleep 2; shot $1-muezzins
}
curl -sL -o /tmp/before.apk "https://github.com/ctmhod/Islamify/releases/download/v0.3.39/Islamify-0.3.39.apk"
run_shots before /tmp/before.apk
adb uninstall $PKG >/dev/null 2>&1
run_shots after app/build/outputs/apk/debug/app-arm64-v8a-debug.apk
