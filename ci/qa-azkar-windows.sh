#!/usr/bin/env bash
# Sleep and wake-up adhkar windows: the home suggestion, the tracker's Now badge, and the
# settings' automatic reminder times. The emulator clock is moved to each window.
set -uo pipefail
SHOTS=./shots; mkdir -p "$SHOTS"; : > "$SHOTS/results.txt"
PKG=com.ctmhod.islamify
DAY=2026-12-18
shot() { adb exec-out screencap -p > "$SHOTS/$1.png"; echo "SHOT $1" | tee -a "$SHOTS/results.txt"; }
dump() { adb shell rm -f /sdcard/ui.xml >/dev/null 2>&1; rm -f /tmp/ui.xml; adb shell uiautomator dump /sdcard/ui.xml >/dev/null 2>&1; adb pull /sdcard/ui.xml /tmp/ui.xml >/dev/null 2>&1; }
tap_desc() {
  dump
  c=$(python3 - "$1" <<'PY'
import re,sys
x=open('/tmp/ui.xml',encoding='utf-8',errors='ignore').read()
for m in re.finditer(r'<node[^>]*?content-desc="([^"]*)"[^>]*?bounds="\[(\d+),(\d+)\]\[(\d+),(\d+)\]"',x):
    if m.group(1)==sys.argv[1]:
        print((int(m.group(2))+int(m.group(4)))//2,(int(m.group(3))+int(m.group(5)))//2);break
PY
)
  if [ -n "$c" ]; then adb shell input tap $c; echo "tapped desc '$1'" | tee -a "$SHOTS/results.txt"; return 0; fi
  echo "NOT FOUND desc '$1'" | tee -a "$SHOTS/results.txt"; return 1
}
has_text() { dump; grep -q "$1" /tmp/ui.xml; }
check() { if "${@:2}"; then echo "PASS $1" | tee -a "$SHOTS/results.txt"; else echo "FAIL $1" | tee -a "$SHOTS/results.txt"; fi; }
texts() { dump && python3 - >> "$SHOTS/results.txt" <<'PY'
import re
x=open('/tmp/ui.xml',encoding='utf-8',errors='ignore').read()
seen=[]
for m in re.finditer(r'<node[^>]*?text="([^"]+)"',x):
    if m.group(1) not in seen: seen.append(m.group(1))
print("TEXTS " + " | ".join(seen))
PY
}
set_time() { # $1 = epoch seconds
  adb root >/dev/null 2>&1; sleep 2; adb wait-for-device
  adb shell settings put global auto_time 0 >/dev/null 2>&1
  adb shell "su 0 date @$1" >/dev/null 2>&1 || adb shell "date @$1" >/dev/null 2>&1
  sleep 2
  echo "clock: $(adb shell date | tr -d '\r')" | tee -a "$SHOTS/results.txt"
}
relaunch() { adb shell am force-stop $PKG; sleep 1; adb shell am start -n $PKG/.MainActivity >/dev/null; sleep 7; }

adb shell wm size 1080x2400 >/dev/null 2>&1
adb shell wm density 420 >/dev/null 2>&1
adb shell settings put secure immersive_mode_confirmations confirmed >/dev/null 2>&1
adb shell settings put global policy_control immersive.full=* >/dev/null 2>&1
adb shell settings put global window_animation_scale 0 >/dev/null 2>&1
adb shell settings put global transition_animation_scale 0 >/dev/null 2>&1
adb shell settings put global animator_duration_scale 0 >/dev/null 2>&1
sleep 2
echo "display: $(adb shell wm size | tr -d '\r') / $(adb shell wm density | tr -d '\r')" | tee -a "$SHOTS/results.txt"

adb install -r app/build/outputs/apk/debug/app-universal-debug.apk 2>&1 | tail -1 | tee -a "$SHOTS/results.txt"

# onboarded, English, light theme, Cairo; Kahf already read so the Friday card stays out of the way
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
adb shell pm grant $PKG android.permission.ACCESS_FINE_LOCATION >/dev/null 2>&1 || true
adb emu geo fix 31.2357 30.0444 >/dev/null 2>&1 || true

# ---- night: 21:00 Cairo (after Isha, before Fajr) -> sleep adhkar
set_time "$(python3 -c 'import datetime,calendar;print(calendar.timegm(datetime.datetime(2026,12,18,19,0).timetuple()))')"
relaunch
shot 11-night-home
texts
check "home suggests the sleep adhkar" has_text "sleep adhkar"
tap_desc tab_tools; sleep 3
tap_desc tab_home; sleep 2
tap_desc tab_adhkar; sleep 3
shot 12-night-adhkar-tab
check "adhkar tab marks sleep" has_text "Sleep Adhkar"
tap_desc tab_tools; sleep 2
dump; python3 - >> "$SHOTS/results.txt" <<'PY'
import re
x=open('/tmp/ui.xml',encoding='utf-8',errors='ignore').read()
m=re.search(r'content-desc="tools_settings"[^>]*bounds="\[(\d+),(\d+)\]\[(\d+),(\d+)\]"',x)
print("settings xy", m.group(0) if m else "none")
PY
tap_desc tab_tools; sleep 1
# the tracker: reached from the grid's first card
dump
c=$(python3 - <<'PY'
import re
x=open('/tmp/ui.xml',encoding='utf-8',errors='ignore').read()
for m in re.finditer(r'<node[^>]*?text="([^"]*)"[^>]*?bounds="\[(\d+),(\d+)\]\[(\d+),(\d+)\]"',x):
    if 'dhkar tracker' in m.group(1):
        print((int(m.group(2))+int(m.group(4)))//2,(int(m.group(3))+int(m.group(5)))//2);break
PY
)
if [ -n "$c" ]; then adb shell input tap $c; sleep 3; fi
shot 13-night-tracker
texts
check "tracker marks sleep as now" has_text "Sleep Adhkar"

# ---- before dawn: 04:45 Cairo (inside the wake-up window, sleep still open) -> wake-up wins
set_time "$(python3 -c 'import datetime,calendar;print(calendar.timegm(datetime.datetime(2026,12,18,2,45).timetuple()))')"
relaunch
shot 21-dawn-home
texts
check "home suggests the wake-up adhkar" has_text "wake-up adhkar"
adb shell am start -n $PKG/.MainActivity --ei tab 3 --es tool atrack >/dev/null; sleep 4
shot 22-dawn-tracker
texts
check "tracker marks wake-up as now" has_text "Wake-up Adhkar"

# ---- the reminder times in Settings > Azkar content
adb shell am start -n $PKG/.MainActivity --ei tab 3 --es tool set_adhkar >/dev/null; sleep 4
shot 23-reminder-times
texts
check "wake-up reminder label" has_text "An hour before Fajr (automatic)"
check "sleep reminder label" has_text "After Isha (automatic)"
adb shell dumpsys alarm 2>/dev/null | grep -a "com.ctmhod.islamify" | head -12 >> "$SHOTS/results.txt" || true

check "no crash" bash -c "! adb logcat -d | grep -q 'FATAL EXCEPTION'"
echo DONE | tee -a "$SHOTS/results.txt"
