#!/usr/bin/env bash
# Islamify error log check (dev options on): Copy and Clear.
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
adb shell settings put global development_settings_enabled 1
adb install -r app/build/outputs/apk/debug/app-universal-debug.apk
adb shell pm clear $PKG || true
adb shell am start -n $PKG/.MainActivity; sleep 4
tap_text "Continue"; sleep 2
tap_text "Continue"; sleep 2
tap_text "Continue"; sleep 2
tap_text "Start"; sleep 3
# seed a sample log so Copy has something to copy
printf "[2026-11-29 20:00:00] update check\njava.net.UnknownHostException: api.github.com\n\tat demo.sample(Demo.kt:1)\n" > /tmp/error.log; adb push /tmp/error.log /data/local/tmp/error.log; adb shell "run-as $PKG cp /data/local/tmp/error.log files/error.log"; adb shell am force-stop $PKG; adb shell am start -n $PKG/.MainActivity; sleep 3
open_settings
scroll_find "Error log"; adb shell input swipe 540 1500 540 300 250; sleep 1; s about-devoptions-on
tap_text "Error log"; sleep 2; s errorlog-open-copy-and-clear
tap_text "Copy"; sleep 1; s after-copy-toast
sleep 3
dump; cp /tmp/ui.xml "$SHOTS/errorlog-ui.xml"
tap_text "Clear"; sleep 2; s after-clear
scroll_find "Error log"
tap_text "Error log"; sleep 2; s errorlog-reopened-empty
# gating: dev options off hides the row
back; sleep 1
adb shell settings put global development_settings_enabled 0
adb shell am force-stop $PKG; adb shell am start -n $PKG/.MainActivity; sleep 4
open_settings
scroll_find "Contact"; sleep 1; s settings-devoptions-off
if has_text "Error log"; then check gate-hidden-when-off false; else check gate-hidden-when-off true; fi
