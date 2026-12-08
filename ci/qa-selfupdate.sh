#!/usr/bin/env bash
# Self-update QA: installed OLD release updates itself to the latest release through the in-app button.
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
curl -sL -o /tmp/old.apk "https://github.com/ctmhod/Islamify/releases/download/v${OLD:-0.3.39}/Islamify-${OLD:-0.3.39}.apk"; adb install -r /tmp/old.apk | tee -a "$SHOTS/results.txt"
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
adb shell appops set $PKG REQUEST_INSTALL_PACKAGES allow >/dev/null 2>&1; adb shell appops set $PKG REQUEST_INSTALL_PACKAGES allow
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
find_scroll() { for i in 1 2 3 4 5 6; do adb shell uiautomator dump /sdcard/u.xml >/dev/null 2>&1; adb pull /sdcard/u.xml /tmp/u.xml >/dev/null 2>&1; grep -q "text=\"$1\"" /tmp/u.xml && return 0; adb shell input swipe 160 500 160 150 300; sleep 1; done; return 1; }
adb shell dumpsys package $PKG | grep versionName | head -1 | tee -a "$SHOTS/results.txt"
launch; tap tab_tools; sleep 2; tools_root; tap tools_settings; sleep 3
find_scroll "Check updates"; tap "Check updates"; sleep 6; shot update-offered
chk "update offered" update-offered 'text="Download"' 1
chk "no download page button when check succeeded" update-offered 'text="Open download page"' 0
tap "Download"; sleep 15; shot after-download
adb shell uiautomator dump /sdcard/u.xml >/dev/null 2>&1; adb pull /sdcard/u.xml "$SHOTS/after-download.xml" >/dev/null 2>&1
adb shell dumpsys window | grep -i "mCurrentFocus" | tee -a "$SHOTS/results.txt"
for i in 1 2 3; do tap "Install"; tap "Update"; sleep 6; done; shot after-install
adb shell dumpsys package $PKG | grep versionName | head -1 | tee -a "$SHOTS/results.txt"
adb shell dumpsys package $PKG | grep -q "versionName=0.3.38" && echo "PASS self-update reached 0.3.38" | tee -a "$SHOTS/results.txt" || echo "FAIL self-update did not reach 0.3.38" | tee -a "$SHOTS/results.txt"
adb logcat -d | grep -iE "PackageInstaller|INSTALL_FAILED|Islamify" | tail -30 > "$SHOTS/logcat-selfupdate.txt"
! grep -q '^FAIL' "$SHOTS/results.txt"
