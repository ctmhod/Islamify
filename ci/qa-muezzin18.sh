#!/usr/bin/env bash
# Muezzin 18 QA: the added Saad Al-Ghamdi adhan is the 18th muezzin, it is listed in
# the picker in Arabic and in English, choosing it saves muezzin=18, its preview plays
# on the alarm stream, and the full-adhan service plays it for a prayer reminder.
set -uo pipefail
SHOTS=./shots; mkdir -p "$SHOTS"; : > "$SHOTS/results.txt"
PKG=com.ctmhod.islamify
shot() { adb shell screencap -p /sdcard/s.png; adb pull /sdcard/s.png "$SHOTS/$1.png" >/dev/null; adb shell uiautomator dump /sdcard/u.xml >/dev/null 2>&1; adb pull /sdcard/u.xml "$SHOTS/$1.xml" >/dev/null 2>&1; echo "shot $1"; }
chk() { # name file pattern want(1=present,0=absent)
  if grep -q "$3" "$SHOTS/$2.xml"; then [ "$4" = 1 ] && echo "PASS $1" || echo "FAIL $1"; else [ "$4" = 1 ] && echo "FAIL $1" || echo "PASS $1"; fi | tee -a "$SHOTS/results.txt"; }
check() { # name command...
  local n="$1"; shift
  if "$@" >/dev/null 2>&1; then echo "PASS $n" | tee -a "$SHOTS/results.txt"; else echo "FAIL $n" | tee -a "$SHOTS/results.txt"; fi; }
dump() { adb shell rm -f /sdcard/u.xml >/dev/null 2>&1; rm -f /tmp/u.xml; adb shell uiautomator dump /sdcard/u.xml >/dev/null 2>&1; adb pull /sdcard/u.xml /tmp/u.xml >/dev/null 2>&1; }
tap() { # text or content-desc
  dump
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
row_play() { # text: tap the play button on the row that carries this name
  dump
  XY=$(T="$1" python3 - <<'PY'
import re,os
t=os.environ['T']; s=open('/tmp/u.xml',encoding='utf-8',errors='ignore').read()
row=None
for m in re.finditer(r'<node [^>]*>',s):
    n=m.group(0)
    if f'text="{t}"' in n:
        b=re.search(r'bounds="\[(\d+),(\d+)\]\[(\d+),(\d+)\]"',n)
        row=(int(b[2]),int(b[4])); break
if not row: raise SystemExit
y0,y1=row
best=None
for m in re.finditer(r'<node [^>]*>',s):
    n=m.group(0)
    if 'content-desc="adhan_play"' not in n: continue
    b=re.search(r'bounds="\[(\d+),(\d+)\]\[(\d+),(\d+)\]"',n)
    cy=(int(b[2])+int(b[4]))//2
    if y0<=cy<=y1:
        print((int(b[1])+int(b[3]))//2, cy); break
PY
)
  echo "play button for '$1' at: $XY" | tee -a "$SHOTS/results.txt"; [ -n "$XY" ] && adb shell input tap $XY; sleep 3
}
scroll_until() { # text: scroll the open sheet until this name is on screen
  local want="$1"
  for i in 1 2 3 4 5 6 7 8; do
    dump
    grep -q "text=\"$want\"" /tmp/u.xml && return 0
    XY=$(python3 - <<'PY'
import re
s=open('/tmp/u.xml',encoding='utf-8',errors='ignore').read()
for m in re.finditer(r'<node [^>]*>',s):
    n=m.group(0)
    if 'text="محمد قصاص"' in n or 'text="Mohamed Kassas"' in n:
        b=re.search(r'bounds="\[(\d+),(\d+)\]\[(\d+),(\d+)\]"',n)
        print((int(b[1])+int(b[3]))//2,(int(b[2])+int(b[4]))//2); break
PY
)
    [ -z "$XY" ] && XY="540 1200"
    set -- $XY
    adb shell input swipe "$1" "$2" "$1" "$(( $2 - 700 ))" 300
    sleep 1
  done
  return 1
}
find_scroll() { # text: scroll the settings page until present
  for i in 1 2 3 4 5 6; do dump; grep -q "text=\"$1\"" /tmp/u.xml && return 0; adb shell input swipe 540 1500 540 700 300; sleep 1; done; return 1
}
tools_root() { for i in 1 2 3; do dump; grep -q 'content-desc="tools_back"' /tmp/u.xml || return 0; tap tools_back; done; }
push_prefs() { # $1 lang
  adb shell am force-stop $PKG
  printf "%s\n" "<?xml version='1.0' encoding='utf-8' standalone='yes' ?>" "<map>" \
    "    <boolean name=\"onboarded\" value=\"true\" />" "    <string name=\"city_name\">موقعي</string>" \
    "    <long name=\"city_lat\" value=\"$CITY_LAT_BITS\" />" "    <long name=\"city_lon\" value=\"$CITY_LON_BITS\" />" \
    "    <string name=\"city_tz\">Africa/Cairo</string>" "    <string name=\"city_method\">EGY</string>" \
    "    <int name=\"theme\" value=\"1\" />" "    <string name=\"lang\">$1</string>" "</map>" > /tmp/prefs.xml
  adb shell "mkdir -p /data/data/$PKG/shared_prefs"
  adb push /tmp/prefs.xml /data/data/$PKG/shared_prefs/islamify.xml >/dev/null
  AUID=$(adb shell stat -c '%u' /data/data/$PKG | tr -d '\r')
  adb shell "chown $AUID.$AUID /data/data/$PKG/shared_prefs/islamify.xml; chmod 660 /data/data/$PKG/shared_prefs/islamify.xml; restorecon -R /data/data/$PKG/shared_prefs 2>/dev/null"
  adb shell pm grant $PKG android.permission.POST_NOTIFICATIONS >/dev/null 2>&1 || true
}
launch() { adb shell am start -n $PKG/.MainActivity >/dev/null; sleep 6; }
open_picker() { # opens Settings > prayer alerts > adhan > muezzin
  adb shell am start -n $PKG/.MainActivity >/dev/null; sleep 4
  tap tab_tools; sleep 2; tools_root; tap tools_settings; sleep 3
  find_scroll "$1"; tap "$1"; sleep 2
  tap "$2"; sleep 2
  tap "$3"; sleep 2
}

adb install -r app/build/outputs/apk/debug/app-universal-debug.apk 2>&1 | tee -a "$SHOTS/results.txt"
adb shell wm dismiss-keyguard >/dev/null 2>&1 || true
adb root >/dev/null 2>&1 || true; sleep 2; adb wait-for-device
eval "$(python3 ci/prayertimes.py 30.0444 31.2357 Africa/Cairo)"
adb logcat -c

echo "== Arabic pass"
push_prefs ar
launch
open_picker "تنبيهات الصلاة" "أذان" "المؤذن"
scroll_until "سعد الغامدي"; shot m18-1-list-bottom
chk "list shows سعد الغامدي" m18-1-list-bottom 'سعد الغامدي' 1
chk "list still shows the last old name" m18-1-list-bottom 'عبدالمجيد السريحي' 1
tap "سعد الغامدي"; sleep 2; shot m18-2-selected
chk "settings row shows سعد الغامدي" m18-2-selected 'سعد الغامدي' 1
adb shell cat /data/data/$PKG/shared_prefs/islamify.xml > "$SHOTS/prefs.txt" 2>&1
check "choice saved as muezzin 18" grep -q 'name="muezzin" value="18"' "$SHOTS/prefs.txt"
open_picker "تنبيهات الصلاة" "أذان" "المؤذن"
scroll_until "سعد الغامدي"; row_play "سعد الغامدي"
shot m18-3-playing
adb shell dumpsys audio > "$SHOTS/dumpsys-audio.txt" 2>&1
check "preview plays on the alarm stream" grep -q 'usage=USAGE_ALARM' "$SHOTS/dumpsys-audio.txt"
check "preview is not on the media stream" sh -c '! grep -q "usage=USAGE_MEDIA" "$SHOTS/dumpsys-audio.txt"'
check "no preview error logged" sh -c '! adb logcat -d -s AndroidRuntime:E | grep -qi preview'
adb shell input keyevent KEYCODE_BACK; sleep 2

echo "== full adhan service with muezzin 18"
adb shell am force-stop $PKG; sleep 1
adb shell am start-foreground-service -n $PKG/.AdhanService --ei muezzin 18 --es title "المغرب" >/dev/null 2>&1; sleep 5
adb shell dumpsys notification > "$SHOTS/dumpsys-notification.txt" 2>&1
check "adhan notification names سعد الغامدي" grep -q 'سعد الغامدي' "$SHOTS/dumpsys-notification.txt"
adb shell dumpsys audio > "$SHOTS/dumpsys-audio-service.txt" 2>&1
check "full adhan is playing" grep -q 'usage=USAGE_ALARM' "$SHOTS/dumpsys-audio-service.txt"
shot m18-4-adhan-service
adb shell am force-stop $PKG; sleep 1

echo "== English pass"
push_prefs en
launch
open_picker "Prayer time alerts" "Adhan" "Muezzin"
scroll_until "Saad Al-Ghamdi"; shot m18-5-list-en
chk "English list shows Saad Al-Ghamdi" m18-5-list-en 'Saad Al-Ghamdi' 1
chk "English list hides the Arabic name" m18-5-list-en 'سعد الغامدي' 0
adb logcat -d > "$SHOTS/logcat.txt" 2>&1
check "no crash in the run" sh -c '! grep -q "FATAL EXCEPTION" "$SHOTS/logcat.txt"'

echo "done"
! grep -q '^FAIL' "$SHOTS/results.txt"
