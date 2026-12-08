#!/usr/bin/env bash
# Top spacing before/after: same screens on the 0.3.39 release APK and the debug build.
set -uo pipefail
SHOTS=./shots; mkdir -p "$SHOTS"; : > "$SHOTS/results.txt"
PKG=com.ctmhod.islamify
shot() { adb shell screencap -p /sdcard/s.png; adb pull /sdcard/s.png "$SHOTS/$1.png" >/dev/null; adb shell uiautomator dump /sdcard/u.xml >/dev/null 2>&1; adb pull /sdcard/u.xml "$SHOTS/$1.xml" >/dev/null 2>&1; echo "shot $1"; }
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
find_scroll() { # text: scroll down until present in the UI dump
  for i in 1 2 3 4 5 6; do adb shell uiautomator dump /sdcard/u.xml >/dev/null 2>&1; adb pull /sdcard/u.xml /tmp/u.xml >/dev/null 2>&1; grep -q "text=\"$1\"" /tmp/u.xml && return 0; adb shell input swipe 160 500 160 150 300; sleep 1; done; return 1; }
tools_root() { # leave any tools subpage (gear page included) so the grid is showing
  for i in 1 2 3; do
    adb shell uiautomator dump /sdcard/u.xml >/dev/null 2>&1; adb pull /sdcard/u.xml /tmp/u.xml >/dev/null 2>&1
    grep -q 'content-desc="tools_back"' /tmp/u.xml || return 0
    XY=$(python3 - <<'PY'
import re
s=open('/tmp/u.xml',encoding='utf-8',errors='ignore').read()
m=re.search(r'<node [^>]*content-desc="tools_back"[^>]*>',s)
b=re.search(r'bounds="\[(\d+),(\d+)\]\[(\d+),(\d+)\]"',m.group(0))
print((int(b[1])+int(b[3]))//2,(int(b[2])+int(b[4]))//2)
PY
)
    [ -n "$XY" ] && adb shell input tap $XY; sleep 2
  done
}
push_prefs() { # push the onboarded prefs; verify they landed; retry once
  for try in 1 2; do
    adb shell am force-stop $PKG
    adb shell "mkdir -p /data/data/$PKG/shared_prefs"
    adb push /tmp/prefs.xml /data/data/$PKG/shared_prefs/islamify.xml >/dev/null
    AUID=$(adb shell stat -c '%u' /data/data/$PKG | tr -d '\r')
    adb shell "chown $AUID.$AUID /data/data/$PKG/shared_prefs/islamify.xml; chmod 660 /data/data/$PKG/shared_prefs/islamify.xml; restorecon -R /data/data/$PKG/shared_prefs 2>/dev/null"
    sleep 1
    adb shell cat /data/data/$PKG/shared_prefs/islamify.xml 2>/dev/null | grep -q 'onboarded' && { echo "prefs verified (try $try)" | tee -a "$SHOTS/results.txt"; return 0; }
    echo "prefs push retry $try" | tee -a "$SHOTS/results.txt"; sleep 3
  done
  echo "PREFS PUSH FAILED" | tee -a "$SHOTS/results.txt"; return 1
}
run_shots() { # prefix apkfile
  adb install -r "$2" | tee -a "$SHOTS/results.txt"
  adb shell wm dismiss-keyguard >/dev/null 2>&1 || true
  adb root >/dev/null 2>&1 || true; sleep 2; adb wait-for-device
  eval "$(python3 ci/prayertimes.py 30.0444 31.2357 Africa/Cairo)"
  printf "%s\n" "<?xml version='1.0' encoding='utf-8' standalone='yes' ?>" "<map>" \
    "    <boolean name=\"onboarded\" value=\"true\" />" "    <string name=\"city_name\">My location</string>" \
    "    <long name=\"city_lat\" value=\"$CITY_LAT_BITS\" />" "    <long name=\"city_lon\" value=\"$CITY_LON_BITS\" />" \
    "    <string name=\"city_tz\">Africa/Cairo</string>" "    <string name=\"city_method\">EGY</string>" \
    "    <int name=\"theme\" value=\"1\" />" "    <string name=\"lang\">en</string>" "</map>" > /tmp/prefs.xml
  push_prefs
  adb shell pm grant $PKG android.permission.POST_NOTIFICATIONS >/dev/null 2>&1 || true
  adb shell appops set $PKG SYSTEM_ALERT_WINDOW deny >/dev/null 2>&1 || true

  launch() { adb shell am start -n $PKG/.MainActivity >/dev/null; sleep 6; }
  # the pushed prefs must take effect: onboarding showing means they did not
  launch
  adb shell uiautomator dump /sdcard/u.xml >/dev/null 2>&1; adb pull /sdcard/u.xml /tmp/u.xml >/dev/null 2>&1
  if grep -q 'Choose your language' /tmp/u.xml; then
    echo "onboarding visible after push, re-pushing" | tee -a "$SHOTS/results.txt"
    push_prefs; launch
  fi
  shot $1-home
  tap tab_adhkar; sleep 2; shot $1-adhkar
  tap tab_quran; sleep 3; shot $1-quran
  tap tab_tools; sleep 2; tools_root; shot $1-tools
  tap tools_settings; sleep 3; shot $1-settings
  adb shell input keyevent KEYCODE_BACK; sleep 2
  tap tab_tools; sleep 2; tools_root
  find_scroll "Qibla direction"; tap "Qibla direction"; sleep 4; shot $1-qibla
  adb shell input keyevent KEYCODE_BACK; sleep 1
  # names in English: Listen reciter list
  adb shell am start -n $PKG/.MainActivity >/dev/null; sleep 3
  tap tab_tools; sleep 2; tools_root
  find_scroll "Listen to the Quran"; tap "Listen to the Quran"; sleep 4; shot $1-listen
  tap ln_reciter_pick; sleep 5; shot $1-reciters
  adb shell input swipe 160 500 160 200 300; sleep 1; shot $1-reciters2
  adb shell input keyevent KEYCODE_BACK; sleep 1; adb shell input keyevent KEYCODE_BACK; sleep 1
  # muezzin picker
  adb shell am start -n $PKG/.MainActivity >/dev/null; sleep 3
  tap tab_tools; sleep 2; tools_root; tap tools_settings; sleep 3
  find_scroll "Prayer time alerts"; tap "Prayer time alerts"; sleep 2; tap "Adhan"; sleep 2; shot $1-adhan-row
  tap "Muezzin"; sleep 2; shot $1-muezzins
}
curl -sL -o /tmp/before.apk "https://github.com/ctmhod/Islamify/releases/download/v0.3.39/Islamify-0.3.39.apk"
run_shots before /tmp/before.apk
adb uninstall $PKG >/dev/null 2>&1
run_shots after app/build/outputs/apk/debug/app-arm64-v8a-debug.apk
