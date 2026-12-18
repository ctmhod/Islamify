#!/usr/bin/env bash
# Morning and evening cards after the reading-rule pass: basmala, size, spacing, closing line.
set -uo pipefail
SHOTS=./shots; mkdir -p "$SHOTS"; : > "$SHOTS/results.txt"
PKG=com.ctmhod.islamify
shot() { adb exec-out screencap -p > "$SHOTS/$1.png"; }
dump() { adb shell rm -f /sdcard/ui.xml >/dev/null 2>&1; rm -f /tmp/ui.xml; adb shell uiautomator dump /sdcard/ui.xml >/dev/null 2>&1; adb pull /sdcard/ui.xml /tmp/ui.xml >/dev/null 2>&1; }
has_text() { dump; grep -q "$1" /tmp/ui.xml; }
check() { if "${@:2}"; then echo "PASS $1" | tee -a "$SHOTS/results.txt"; else echo "FAIL $1" | tee -a "$SHOTS/results.txt"; fi; }
tap_text() {
  dump
  local xy
  xy=$(python3 - "$1" <<'PY'
import re,sys
x=open('/tmp/ui.xml',encoding='utf-8',errors='ignore').read()
want=sys.argv[1]
for m in re.finditer(r'<node\b[^>]*>',x):
    tag=m.group(0)
    t=re.search(r'text="([^"]*)"',tag); b=re.search(r'bounds="\[(\d+),(\d+)\]\[(\d+),(\d+)\]"',tag)
    if t and b and want in t.group(1):
        x1,y1,x2,y2=map(int,b.groups()); print((x1+x2)//2,(y1+y2)//2); break
PY
)
  echo "TAP $1 -> ${xy:-none}" >> "$SHOTS/results.txt"
  [ -n "$xy" ] && adb shell input tap $xy
}
idx() {
  dump
  python3 - <<'PY'
import re
x=open('/tmp/ui.xml',encoding='utf-8',errors='ignore').read()
for m in re.finditer(r'<node\b[^>]*>',x):
    t=re.search(r'text="([^"]*)"',m.group(0))
    if not t: continue
    v=t.group(1).replace('\u2066','').replace('\u2069','').strip()
    if re.fullmatch(r'\d+\s*/\s*\d+', v): print(v.split('/')[0].strip()); break
PY
}
next_card() {
  local before after tries=0
  before=$(idx)
  while [ "$tries" -lt 4 ]; do
    adb shell input swipe 15 1900 15 420 350
    sleep 3
    after=$(idx)
    if [ "$after" != "$before" ]; then echo "CARD $after" >> "$SHOTS/results.txt"; return 0; fi
    tries=$((tries+1))
  done
  echo "STUCK at $before" | tee -a "$SHOTS/results.txt"
}
open_set() {
  adb shell am force-stop $PKG; sleep 1
  adb shell am start -n $PKG/.MainActivity --ei tab 1 >/dev/null; sleep 7
  tap_text "$1"; sleep 6
}

adb shell wm size 1080x2400 >/dev/null 2>&1
adb shell wm density 420 >/dev/null 2>&1
adb shell settings put global policy_control immersive.full=* >/dev/null 2>&1
sleep 2
adb install -r app/build/outputs/apk/debug/app-universal-debug.apk 2>&1 | tail -1 | tee -a "$SHOTS/results.txt"

python3 - > /tmp/prefs.xml <<'PY'
import struct
bits = lambda v: struct.unpack('<q', struct.pack('<d', v))[0]
print("<?xml version='1.0' encoding='utf-8' standalone='yes' ?>")
print('<map>')
print('<boolean name="onboarded" value="true" />')
print('<string name="lang">ar</string>')
print('<int name="theme" value="1" />')
print('<string name="day">2026-12-18</string>')
print('<long name="city_lat" value="%d" />' % bits(30.0444))
print('<long name="city_lon" value="%d" />' % bits(31.2357))
print('<string name="city_name">القاهرة</string>')
print('<string name="city_tz">Africa/Cairo</string>')
print('<string name="city_method">EGY</string>')
print('</map>')
PY
adb shell run-as $PKG mkdir -p shared_prefs
adb push /tmp/prefs.xml /data/local/tmp/islamify-prefs.xml >/dev/null
adb shell run-as $PKG cp /data/local/tmp/islamify-prefs.xml shared_prefs/islamify.xml

open_set "أذكار الصباح"
shot 951-morning-01
check "basmala before Ayat al-Kursi (morning)" has_text "بِسْمِ"
for i in 2 3 4 5; do next_card; shot "95$i-morning-card"; done

open_set "أذكار المساء"
shot 961-evening-01
check "basmala before Ayat al-Kursi (evening)" has_text "بِسْمِ"
for i in 2 3 4 5; do next_card; shot "96$i-evening-card"; done
check "no crash" bash -c "! adb logcat -d | grep -q 'FATAL EXCEPTION'"
echo DONE | tee -a "$SHOTS/results.txt"
