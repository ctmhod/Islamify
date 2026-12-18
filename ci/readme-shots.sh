#!/usr/bin/env bash
# The eight README screenshots: English, light, one Pixel 6 size, no status or navigation bar.
set -uo pipefail
OUT=./shots; mkdir -p "$OUT"; : > "$OUT/results.txt"
PKG=com.ctmhod.islamify
shot() { adb exec-out screencap -p > "$OUT/$1.png"; echo "SHOT $1" | tee -a "$OUT/results.txt"; }
prefs() {
  python3 - > /tmp/prefs.xml <<'PY'
import struct
bits = lambda v: struct.unpack('<q', struct.pack('<d', v))[0]
print("<?xml version='1.0' encoding='utf-8' standalone='yes' ?>")
print('<map>')
print('<boolean name="onboarded" value="true" />')
print('<string name="lang">en</string>')
print('<int name="theme" value="1" />')
print('<string name="day">2026-12-18</string>')
print('<long name="city_lat" value="%d" />' % bits(30.0444))
print('<long name="city_lon" value="%d" />' % bits(31.2357))
print('<string name="city_name">Cairo</string>')
print('<string name="city_tz">Africa/Cairo</string>')
print('<string name="city_method">EGY</string>')
print('</map>')
PY
  adb shell run-as $PKG mkdir -p shared_prefs
  adb push /tmp/prefs.xml /data/local/tmp/islamify-prefs.xml >/dev/null
  adb shell run-as $PKG cp /data/local/tmp/islamify-prefs.xml shared_prefs/islamify.xml
}

adb shell wm size 1080x2400 >/dev/null 2>&1
adb shell wm density 420 >/dev/null 2>&1
adb shell settings put global policy_control immersive.full=* >/dev/null 2>&1
sleep 2
adb install -r app/build/outputs/apk/debug/app-universal-debug.apk 2>&1 | tail -1 | tee -a "$OUT/results.txt"
adb shell pm grant $PKG android.permission.POST_NOTIFICATIONS >/dev/null 2>&1 || true

# 01 welcome: a fresh install, no preferences
adb shell pm clear $PKG >/dev/null 2>&1
adb shell am start -n $PKG/.MainActivity >/dev/null; sleep 6
shot 01-welcome

prefs
adb shell am force-stop $PKG

adb shell am start -n $PKG/.MainActivity >/dev/null; sleep 6
shot 02-home

adb shell am force-stop $PKG; adb shell am start -n $PKG/.MainActivity --ei tab 1 >/dev/null; sleep 6
shot 03-adhkar

# 04: the morning adhkar reader, first card
adb shell uiautomator dump /sdcard/ui.xml >/dev/null 2>&1; adb pull /sdcard/ui.xml /tmp/ui.xml >/dev/null 2>&1
XY=$(python3 - <<'PY'
import re
x=open('/tmp/ui.xml',encoding='utf-8',errors='ignore').read()
for m in re.finditer(r'<node\b[^>]*>',x):
    t=re.search(r'text="([^"]*)"',m.group(0)); b=re.search(r'bounds="\[(\d+),(\d+)\]\[(\d+),(\d+)\]"',m.group(0))
    if t and b and 'Morning' in t.group(1):
        x1,y1,x2,y2=map(int,b.groups()); print((x1+x2)//2,(y1+y2)//2); break
PY
)
echo "tap morning -> ${XY:-none}" >> "$OUT/results.txt"
[ -n "$XY" ] && adb shell input tap $XY
sleep 6
shot 04-morning-adhkar

adb shell am force-stop $PKG; adb shell am start -n $PKG/.MainActivity --ei tab 2 >/dev/null; sleep 6
shot 05-quran

adb shell am force-stop $PKG; adb shell am start -n $PKG/.MainActivity --ei tab 2 --ei surah 1 >/dev/null; sleep 7
shot 06-quran-reader

adb shell am force-stop $PKG; adb shell am start -n $PKG/.MainActivity --ei tab 3 >/dev/null; sleep 6
shot 07-tools

adb shell am force-stop $PKG; adb shell am start -n $PKG/.MainActivity --ei tab 3 --es tool settings >/dev/null; sleep 6
shot 08-settings

echo DONE | tee -a "$OUT/results.txt"
