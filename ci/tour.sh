#!/usr/bin/env bash
# Islamify tour: install, launcher icon, home, morning/evening lists, counters, settings, rotation, persistence.
set -uo pipefail
SHOTS=./shots; mkdir -p "$SHOTS"; N=0
PKG=com.ctmhod.islamify
shot() { adb shell screencap -p /sdcard/s.png; adb pull /sdcard/s.png "$SHOTS/$1" >/dev/null; echo "shot $1"; }
dump() { adb shell uiautomator dump /sdcard/ui.xml >/dev/null 2>&1; adb pull /sdcard/ui.xml /tmp/ui.xml >/dev/null 2>&1; }
# tap_text "label": tap center of first node whose text contains label
tap_text() {
  dump
  c=$(python3 - "$1" <<'PY'
import re,sys
x=open('/tmp/ui.xml',encoding='utf-8',errors='ignore').read()
for m in re.finditer(r'<node[^>]*?text="([^"]*)"[^>]*?bounds="\[(\d+),(\d+)\]\[(\d+),(\d+)\]"',x):
    if sys.argv[1] in m.group(1):
        print((int(m.group(2))+int(m.group(4)))//2,(int(m.group(3))+int(m.group(5)))//2);break
PY
)
  if [ -n "$c" ]; then adb shell input tap $c; echo "tapped '$1' at $c"; return 0; fi
  echo "NOT FOUND '$1'"; return 1
}
scroll_find() { for i in 1 2 3 4 5; do has_text "$1" && return 0; adb shell input swipe 540 1500 540 500 250; sleep 1; done; for i in 1 2 3 4 5 6 7 8 9 10; do has_text "$1" && return 0; adb shell input swipe 540 500 540 1500 250; sleep 1; done; return 1; }
has_text() { dump; grep -q "$1" /tmp/ui.xml; }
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
  if [ -n "$c" ]; then adb shell input tap $c; echo "tapped desc '$1'"; return 0; fi
  echo "NOT FOUND desc '$1'"; return 1
}
open_settings() { tap_desc tab_tools; sleep 1; tap_desc tools_settings; sleep 2; }
check() { if "${@:2}"; then echo "PASS $1" | tee -a "$SHOTS/results.txt"; else echo "FAIL $1" | tee -a "$SHOTS/results.txt"; fi; }


s() { N=$((N+1)); shot "$(printf '%02d' $N)-$1.png"; }
back() { adb shell input keyevent 4; sleep 1; }
adb wait-for-device
adb shell input keyevent 82 || true
adb install -r app/build/outputs/apk/debug/app-universal-debug.apk
adb shell pm clear $PKG || true
adb shell am start -n $PKG/.MainActivity; sleep 4
# DEFAULT STATE ONLY: fresh install, nothing is changed. Dialogs are opened and dismissed without choosing.
s ob1-welcome-default
tap_text "Continue"; sleep 2; s ob2-location-default
tap_text "Choose a city"; sleep 2; s ob2-city-sheet-open
back; sleep 1
tap_text "Continue"; sleep 2; s ob3-reminders-default
tap_text "Continue"; sleep 2; s ob4-appearance-default
tap_text "Start"; sleep 3; s home-default
tap_text "Morning Adhkar"; sleep 2; s morning-card-default; back; sleep 1
tap_text "Evening Adhkar"; sleep 2; s evening-card-default; back; sleep 1
tap_text "Quran"; sleep 1; s tab-quran-default
tap_text "Prayer"; sleep 1; s tab-prayer-default
open_settings; s settings-top-default
ycoord() { dump; python3 - "$1" <<'PY'
import re,sys
x=open('/tmp/ui.xml',encoding='utf-8',errors='ignore').read()
for m in re.finditer(r'<node[^>]*?text="([^"]*)"[^>]*?bounds="\[(\d+),(\d+)\]\[(\d+),(\d+)\]"',x):
    if sys.argv[1] in m.group(1):
        print((int(m.group(3))+int(m.group(5)))//2);break
PY
}
lift() { scroll_find "$1"; for k in 1 2 3; do y=$(ycoord "$1"); [ -n "$y" ] && [ "$y" -gt 1350 ] && { adb shell input swipe 540 1300 540 900 300; sleep 1; } || break; done; }
alive() { dump; if ! grep -q 'package="com.ctmhod.islamify"' /tmp/ui.xml; then adb shell am start -n $PKG/.MainActivity; sleep 3; open_settings; fi; }
row() { lift "$1"; tap_text "$1"; sleep 1; s "settings-$2-sheet"; back; alive; }
row "Language" language
row "Theme" theme
row "Number format" digits
row "Arabic text size" textsize
row "Location" location
lift "Quran reminder time"; s settings-reminders-default
row "Quran reminder time" quran-time
scroll_find "Check updates"; s settings-bottom-default
scroll_find "Report issue"; for i in 1 2 3 4 5 6; do adb shell input swipe 540 1500 540 500 250; sleep 1; done; s about-menu
if has_text "Error log"; then lift "Error log"; tap_text "Error log"; sleep 1; s error-log-sheet; back; fi; alive
scroll_find "Check updates"; tap_text "Check updates"; sleep 6; s check-updates-result
if adb logcat -d | grep -q 'FATAL EXCEPTION'; then echo CRASH; else echo "no crash"; fi | tee "$SHOTS/results.txt"
