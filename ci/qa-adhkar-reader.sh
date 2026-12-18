#!/usr/bin/env bash
# Adhkar reader after the text fix: sleep and wake-up get the wide, unsplit reading; morning
# and evening must look exactly as they did.
set -uo pipefail
SHOTS=./shots; mkdir -p "$SHOTS"; : > "$SHOTS/results.txt"
PKG=com.ctmhod.islamify
shot() { adb exec-out screencap -p > "$SHOTS/$1.png"; echo "SHOT $1" | tee -a "$SHOTS/results.txt"; }
dump() { adb shell rm -f /sdcard/ui.xml >/dev/null 2>&1; rm -f /tmp/ui.xml; adb shell uiautomator dump /sdcard/ui.xml >/dev/null 2>&1; adb pull /sdcard/ui.xml /tmp/ui.xml >/dev/null 2>&1; }
texts() { dump && python3 - >> "$SHOTS/results.txt" <<'PY'
import re
x=open('/tmp/ui.xml',encoding='utf-8',errors='ignore').read()
seen=[]
for m in re.finditer(r'<node[^>]*?text="([^"]+)"',x):
    t=m.group(1)
    if t and t not in seen: seen.append(t)
print("TEXTS " + " || ".join(seen[:6]))
print("TATWEEL " + ("FOUND" if "\u0640" in x else "none"))
PY
}
check() { if "${@:2}"; then echo "PASS $1" | tee -a "$SHOTS/results.txt"; else echo "FAIL $1" | tee -a "$SHOTS/results.txt"; fi; }
has_text() { dump; grep -q "$1" /tmp/ui.xml; }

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
adb shell am force-stop $PKG

# sleep: first card (basmala), then Ayat al-Kursi (the tatweel word)
adb shell am start -n $PKG/.AdhkarActivity --es type sleep >/dev/null; sleep 5
shot 61-sleep-first
texts
for i in 1 2 3; do adb shell input swipe 540 1800 540 500 250; sleep 1; done
shot 62-sleep-kursi
texts
check "no tatweel in the rendered text" bash -c "! grep -q $'\u0640' /tmp/ui.xml"

# wake-up: first card and the long Quran card
adb shell am force-stop $PKG; sleep 1
adb shell am start -n $PKG/.AdhkarActivity --es type wake_up >/dev/null; sleep 5
shot 63-wakeup-first
texts
for i in 1 2 3; do adb shell input swipe 540 1800 540 500 250; sleep 1; done
shot 64-wakeup-fourth
texts

# morning: unchanged
adb shell am force-stop $PKG; sleep 1
adb shell am start -n $PKG/.AdhkarActivity --es type morning >/dev/null; sleep 5
shot 65-morning-first
texts
check "no crash" bash -c "! adb logcat -d | grep -q 'FATAL EXCEPTION'"
echo DONE | tee -a "$SHOTS/results.txt"
