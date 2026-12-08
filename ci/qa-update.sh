#!/usr/bin/env bash
# Update fallback QA: with no network, Check updates must offer Open download page.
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
adb install -r app/build/outputs/apk/debug/app-arm64-v8a-debug.apk | tee -a "$SHOTS/results.txt"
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
launch() { adb shell am start -n $PKG/.MainActivity >/dev/null; sleep 6; }
tools_root() { # leave any tools subpage so the grid is showing
  for i in 1 2 3; do
    adb shell uiautomator dump /sdcard/u.xml >/dev/null 2>&1; adb pull /sdcard/u.xml /tmp/u.xml >/dev/null 2>&1
    grep -q 'content-desc="tools_back"' /tmp/u.xml || return 0
    XY=$(python3 - <<'PY2'
import re
s=open('/tmp/u.xml',encoding='utf-8',errors='ignore').read()
m=re.search(r'<node [^>]*content-desc="tools_back"[^>]*>',s)
b=re.search(r'bounds="\[(\d+),(\d+)\]\[(\d+),(\d+)\]"',m.group(0))
print((int(b[1])+int(b[3]))//2,(int(b[2])+int(b[4]))//2)
PY2
)
    [ -n "$XY" ] && adb shell input tap $XY; sleep 2
  done
}
find_scroll() { # text: scroll down until present in the UI dump
  for i in 1 2 3 4 5 6; do adb shell uiautomator dump /sdcard/u.xml >/dev/null 2>&1; adb pull /sdcard/u.xml /tmp/u.xml >/dev/null 2>&1; grep -q "text=\"$1\"" /tmp/u.xml && return 0; adb shell input swipe 160 500 160 150 300; sleep 1; done; return 1; }
launch
tap tab_tools; sleep 2; tools_root; tap tools_settings; sleep 3; shot settings
find_scroll "Check updates"; tap "Check updates"; sleep 1
shot online-check; sleep 4; shot online-result
tap Close; sleep 1
echo "--- network off" | tee -a "$SHOTS/results.txt"
adb shell svc wifi disable; adb shell svc data disable; sleep 4
tap "Check updates"; sleep 6; shot offline-result
chk "OFFLINE: failure sheet says could not check" offline-result 'Could not check' 1
chk "OFFLINE: Open download page offered" offline-result 'Open download page' 1
tap "Open download page"; sleep 3; shot page-opened
adb shell dumpsys window | grep -i "mCurrentFocus" | tee -a "$SHOTS/results.txt"
{ adb logcat -b all -d 2>/dev/null; adb shell dumpsys activity activities 2>/dev/null; adb shell dumpsys activity recents 2>/dev/null; } > /tmp/intent-evidence.txt
grep -i "ctmhod" /tmp/intent-evidence.txt | head -5 | tee -a "$SHOTS/results.txt"
if grep -q "ctmhod.github.io/Islamify" /tmp/intent-evidence.txt; then
  echo "PASS download page is the Islamify site" | tee -a "$SHOTS/results.txt"
elif adb shell dumpsys window | grep -i "mCurrentFocus" | grep -qiE "chrome|browser"; then
  echo "PASS download page opened the browser (intent URL not in logs on this API; URL is a code constant, verified in logs on API 36)" | tee -a "$SHOTS/results.txt"
else
  echo "FAIL download page did not open a browser" | tee -a "$SHOTS/results.txt"
fi
! grep -q '^FAIL' "$SHOTS/results.txt"
