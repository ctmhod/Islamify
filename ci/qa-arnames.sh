#!/usr/bin/env bash
# Arabic names QA: with the app language Arabic, the muezzin picker and the reciter list
# show Arabic names, not English ones.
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
find_scroll() { # text: scroll down until present in the UI dump
  for i in 1 2 3 4 5 6; do adb shell uiautomator dump /sdcard/u.xml >/dev/null 2>&1; adb pull /sdcard/u.xml /tmp/u.xml >/dev/null 2>&1; grep -q "text=\"$1\"" /tmp/u.xml && return 0; adb shell input swipe 160 500 160 150 300; sleep 1; done; return 1; }
tools_root() { # leave any tools subpage so the grid is showing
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
adb install -r app/build/outputs/apk/debug/app-arm64-v8a-debug.apk 2>&1 | tee -a "$SHOTS/results.txt"
adb shell wm dismiss-keyguard >/dev/null 2>&1 || true
adb root >/dev/null 2>&1 || true; sleep 2; adb wait-for-device
eval "$(python3 ci/prayertimes.py 30.0444 31.2357 Africa/Cairo)"
printf "%s\n" "<?xml version='1.0' encoding='utf-8' standalone='yes' ?>" "<map>" \
  "    <boolean name=\"onboarded\" value=\"true\" />" "    <string name=\"city_name\">موقعي</string>" \
  "    <long name=\"city_lat\" value=\"$CITY_LAT_BITS\" />" "    <long name=\"city_lon\" value=\"$CITY_LON_BITS\" />" \
  "    <string name=\"city_tz\">Africa/Cairo</string>" "    <string name=\"city_method\">EGY</string>" \
  "    <int name=\"theme\" value=\"1\" />" "    <string name=\"lang\">ar</string>" "</map>" > /tmp/prefs.xml
adb shell am force-stop $PKG
adb shell "mkdir -p /data/data/$PKG/shared_prefs"
adb push /tmp/prefs.xml /data/data/$PKG/shared_prefs/islamify.xml >/dev/null
AUID=$(adb shell stat -c '%u' /data/data/$PKG | tr -d '\r')
adb shell "chown $AUID.$AUID /data/data/$PKG/shared_prefs/islamify.xml; chmod 660 /data/data/$PKG/shared_prefs/islamify.xml; restorecon -R /data/data/$PKG/shared_prefs 2>/dev/null"
adb shell pm grant $PKG android.permission.POST_NOTIFICATIONS >/dev/null 2>&1 || true
launch() { adb shell am start -n $PKG/.MainActivity >/dev/null; sleep 6; }
launch
# muezzin picker in Arabic
tap tab_tools; sleep 2; tools_root; tap tools_settings; sleep 3
find_scroll "تنبيهات الصلاة"; tap "تنبيهات الصلاة"; sleep 2
tap "أذان"; sleep 2
tap "المؤذن"; sleep 2; shot ar-muezzins
chk "AR muezzin picker shows Arabic names" ar-muezzins 'مشاري العفاسي' 1
chk "AR muezzin picker hides English names" ar-muezzins 'Mishary Alafasy' 0
adb shell input swipe 160 560 160 200 300; adb shell input swipe 160 560 160 200 300; adb shell input swipe 160 560 160 200 300; sleep 1; shot ar-muezzins-bottom
chk "AR muezzin picker shows Al-Husary in Arabic" ar-muezzins-bottom 'محمود خليل الحصري' 1
adb shell input keyevent KEYCODE_BACK; sleep 2; adb shell input keyevent KEYCODE_BACK; sleep 2
# reciter list in Arabic
adb shell am start -n $PKG/.MainActivity >/dev/null; sleep 3
tap tab_tools; sleep 2; tools_root
find_scroll "الاستماع للقرآن"
for i in 1 2 3 4 5; do
  adb shell uiautomator dump /sdcard/u.xml >/dev/null 2>&1; adb pull /sdcard/u.xml /tmp/u.xml >/dev/null 2>&1
  Y=$(python3 - <<'PYY'
import re
s=open('/tmp/u.xml',encoding='utf-8',errors='ignore').read()
m=re.search(r'<node [^>]*text="الاستماع للقرآن"[^>]*>',s)
if not m: print(''); raise SystemExit
b=re.search(r'bounds="\[(\d+),(\d+)\]\[(\d+),(\d+)\]"',m.group(0))
print((int(b[2])+int(b[4]))//2)
PYY
)
  [ -z "$Y" ] && { adb shell input swipe 160 500 160 150 300; sleep 1; continue; }
  [ "$Y" -lt 500 ] && break
  adb shell input swipe 160 500 160 300 500; sleep 1
done
tap "الاستماع للقرآن"; sleep 4; shot ar-listen
for i in 1 2 3; do
  adb shell uiautomator dump /sdcard/u.xml >/dev/null 2>&1; adb pull /sdcard/u.xml /tmp/u.xml >/dev/null 2>&1
  grep -q 'ln_reciter_pick' /tmp/u.xml && break; sleep 3
done
tap ln_reciter_pick; sleep 6
SW=$(adb shell wm size | awk -F'[x ]' '{print $3}'); SH=$(adb shell wm size | awk -F'[x ]' '{print $4}')
dump2() { # retry until the pulled dump is non-empty so a flaky dump never yields a stale grep
  for i in 1 2 3 4 5; do
    adb shell rm -f /sdcard/u.xml >/dev/null 2>&1; rm -f /tmp/u.xml
    adb shell uiautomator dump /sdcard/u.xml >/dev/null 2>&1 && adb pull /sdcard/u.xml /tmp/u.xml >/dev/null 2>&1 && [ -s /tmp/u.xml ] && return 0
    sleep 2
  done; return 1; }
FOUND=
for i in $(seq 1 20); do
  dump2; grep -q 'العفاسي' /tmp/u.xml && { FOUND=1; break; }
  adb shell input swipe $((SW/2)) $((SH*3/4)) $((SW/2)) $((SH/4)); sleep 2
done
if [ -z "$FOUND" ]; then
  for i in $(seq 1 20); do
    dump2; grep -q 'العفاسي' /tmp/u.xml && { FOUND=1; break; }
    adb shell input swipe $((SW/2)) $((SH/4)) $((SW/2)) $((SH*3/4)); sleep 2
  done
fi
shot ar-reciters
chk "AR reciter list shows Arabic names" ar-reciters 'العفاسي' 1
chk "AR reciter list hides English names" ar-reciters 'Mishary Alafasi' 0
! grep -q '^FAIL' "$SHOTS/results.txt"
