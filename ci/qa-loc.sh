#!/usr/bin/env bash
# Location switch QA: Qibla compass and home prayer times with the system Location switch ON and OFF.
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
adb shell pm grant $PKG android.permission.ACCESS_FINE_LOCATION
adb shell pm grant $PKG android.permission.ACCESS_COARSE_LOCATION
adb shell pm grant $PKG android.permission.POST_NOTIFICATIONS >/dev/null 2>&1 || true
locset() { adb shell cmd location set-location-enabled $1 --user 0 2>&1 | tail -1; adb shell settings put secure location_mode $([ "$1" = true ] && echo 3 || echo 0); sleep 2; echo "location enabled=$1 -> $(adb shell cmd location is-location-enabled 2>&1 | tr -d '\r')" | tee -a "$SHOTS/results.txt"; }
locset true
adb emu geo fix 31.2357 30.0444 >/dev/null 2>&1; sleep 2
launch() { adb shell am start -n $PKG/.MainActivity >/dev/null; sleep 6; }

# ---- ON ----
launch; shot home-on
chk "ON: home shows prayer times (no Location is off)" home-on "Location is off" 0
tap tab_tools; tap "Qibla direction"; sleep 4; shot qibla-on
chk "ON: qibla has no Location is off" qibla-on "Location is off" 0
chk "ON: qibla shows compass/heading" qibla-on "Qibla\|qibla\|°" 1

# ---- OFF (resume while on the Qibla page) ----
adb shell input keyevent KEYCODE_HOME; sleep 1
locset false
launch; sleep 2; shot qibla-off
chk "OFF: qibla shows Location is off" qibla-off 'text="Location is off"' 1
chk "OFF: qibla offers Turn on location" qibla-off 'text="Turn on location"' 1
tap tab_home; sleep 2; shot home-off
chk "OFF: home shows Location is off" home-off 'text="Location is off"' 1
chk "OFF: home hides prayer times" home-off 'text="Fajr"' 0
# button opens the system Location settings
tap "Turn on location"; sleep 3; shot settings-opened
adb shell dumpsys window | grep -i "mCurrentFocus" | tee -a "$SHOTS/results.txt"

# ---- back ON (return from settings) ----
locset true
launch; sleep 2; tap tab_tools; sleep 1; tap "Qibla direction"; sleep 4; shot qibla-on-again
chk "BACK ON: qibla no Location is off" qibla-on-again "Location is off" 0
tap tab_home; sleep 2; shot home-on-again
chk "BACK ON: home shows Fajr" home-on-again 'text="Fajr"' 1
! grep -q '^FAIL' "$SHOTS/results.txt"
