#!/usr/bin/env bash
# The adhkar tab in each window: the set whose window it is is highlighted (dark card + Now chip).
set -uo pipefail
SHOTS=./shots; mkdir -p "$SHOTS"; : > "$SHOTS/results.txt"
PKG=com.ctmhod.islamify
DAY=2026-12-18
shot() { adb exec-out screencap -p > "$SHOTS/$1.png"; echo "SHOT $1" | tee -a "$SHOTS/results.txt"; }
dump() { adb shell rm -f /sdcard/ui.xml >/dev/null 2>&1; rm -f /tmp/ui.xml; adb shell uiautomator dump /sdcard/ui.xml >/dev/null 2>&1; adb pull /sdcard/ui.xml /tmp/ui.xml >/dev/null 2>&1; }
texts() { dump && python3 - >> "$SHOTS/results.txt" <<'PY'
import re
x=open('/tmp/ui.xml',encoding='utf-8',errors='ignore').read()
seen=[]
for m in re.finditer(r'<node[^>]*?text="([^"]+)"',x):
    if m.group(1) not in seen: seen.append(m.group(1))
print("TEXTS " + " | ".join(seen))
PY
}
check() { if "${@:2}"; then echo "PASS $1" | tee -a "$SHOTS/results.txt"; else echo "FAIL $1" | tee -a "$SHOTS/results.txt"; fi; }
has_text() { dump; grep -q "$1" /tmp/ui.xml; }
set_time() {
  adb root >/dev/null 2>&1; sleep 2; adb wait-for-device
  adb shell settings put global auto_time 0 >/dev/null 2>&1
  adb shell "su 0 date @$1" >/dev/null 2>&1 || adb shell "date @$1" >/dev/null 2>&1
  sleep 2
  echo "clock: $(adb shell date | tr -d '\r')" | tee -a "$SHOTS/results.txt"
}

adb shell wm size 1080x2400 >/dev/null 2>&1
adb shell wm density 420 >/dev/null 2>&1
adb shell settings put secure immersive_mode_confirmations confirmed >/dev/null 2>&1
adb shell settings put global policy_control immersive.full=* >/dev/null 2>&1
adb shell settings put global window_animation_scale 0 >/dev/null 2>&1
adb shell settings put global transition_animation_scale 0 >/dev/null 2>&1
adb shell settings put global animator_duration_scale 0 >/dev/null 2>&1
sleep 2

adb install -r app/build/outputs/apk/debug/app-universal-debug.apk 2>&1 | tail -1 | tee -a "$SHOTS/results.txt"

python3 - > /tmp/prefs.xml <<PY
import struct
bits = lambda v: struct.unpack('<q', struct.pack('<d', v))[0]
print("<?xml version='1.0' encoding='utf-8' standalone='yes' ?>")
print('<map>')
print('<boolean name="onboarded" value="true" />')
print('<string name="lang">en</string>')
print('<int name="theme" value="1" />')
print('<string name="day">$DAY</string>')
print('<string name="kahf_day">$DAY</string>')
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
adb shell am force-stop $PKG
adb shell pm grant $PKG android.permission.POST_NOTIFICATIONS >/dev/null 2>&1 || true
adb emu geo fix 31.2357 30.0444 >/dev/null 2>&1 || true

# night: 21:00 Cairo -> sleep adhkar highlighted
set_time "$(python3 -c 'import datetime,calendar;print(calendar.timegm(datetime.datetime(2026,12,18,19,0).timetuple()))')"
adb shell am force-stop $PKG; adb shell am start -n $PKG/.MainActivity --ei tab 1 >/dev/null; sleep 7
shot 31-adhkar-tab-sleep
texts
check "sleep highlighted" has_text "Sleep Adhkar"

# before dawn: 04:45 Cairo -> wake-up adhkar highlighted
set_time "$(python3 -c 'import datetime,calendar;print(calendar.timegm(datetime.datetime(2026,12,18,2,45).timetuple()))')"
adb shell am force-stop $PKG; adb shell am start -n $PKG/.MainActivity --ei tab 1 >/dev/null; sleep 7
shot 32-adhkar-tab-wakeup
texts
check "wake-up highlighted" has_text "Wake-up Adhkar"

# and the morning window for contrast: 08:00 Cairo -> morning
set_time "$(python3 -c 'import datetime,calendar;print(calendar.timegm(datetime.datetime(2026,12,18,6,0).timetuple()))')"
adb shell am force-stop $PKG; adb shell am start -n $PKG/.MainActivity --ei tab 1 >/dev/null; sleep 7
shot 33-adhkar-tab-morning
texts

check "no crash" bash -c "! adb logcat -d | grep -q 'FATAL EXCEPTION'"
echo DONE | tee -a "$SHOTS/results.txt"
