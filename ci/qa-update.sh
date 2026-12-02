#!/usr/bin/env bash
# Update-flow QA: installed build is older than the latest release -> dialog -> download -> install prompt
set -uo pipefail
SHOTS=./shots; mkdir -p "$SHOTS"
PKG=com.ctmhod.islamify
shot() { adb shell screencap -p /sdcard/s.png; adb pull /sdcard/s.png "$SHOTS/$1" >/dev/null; echo "shot $1"; }
dump() { adb shell uiautomator dump /sdcard/ui.xml >/dev/null 2>&1; adb pull /sdcard/ui.xml /tmp/ui.xml >/dev/null 2>&1; }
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
  if [ -n "$c" ]; then adb shell input tap $c; echo "tapped '$1'"; return 0; fi
  echo "NOT FOUND '$1'"; return 1
}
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

r() { if "${@:2}"; then echo "PASS $1" | tee -a "$SHOTS/update-results.txt"; else echo "FAIL $1" | tee -a "$SHOTS/update-results.txt"; fi; }
adb shell am force-stop $PKG
adb shell pm clear $PKG
adb shell am start -n $PKG/.MainActivity; sleep 3
tap_text "Continue"; sleep 1
tap_text "Skip"; sleep 1
tap_text "Skip"; sleep 1
tap_text "Start"; sleep 2
open_settings
SW=$(adb shell wm size | awk -F'[x ]' '{print $3}'); SH=$(adb shell wm size | awk -F'[x ]' '{print $4}')
# the row is in the uiautomator tree while still under the floating tab bar, so keep
# scrolling until its bottom edge is above 3/4 of the screen before tapping it
for i in 1 2 3 4 5 6 7 8; do
  dump
  y=$(python3 - <<'PY'
import re
x=open('/tmp/ui.xml',encoding='utf-8',errors='ignore').read()
for m in re.finditer(r'<node[^>]*?text="([^"]*)"[^>]*?bounds="\[(\d+),(\d+)\]\[(\d+),(\d+)\]"',x):
    if 'Check updates' in m.group(1):
        print(m.group(5));break
PY
)
  if [ -n "$y" ] && [ "$y" -lt $((SH*3/4)) ]; then break; fi
  adb shell input swipe $((SW/2)) $((SH*3/4)) $((SW/2)) $((SH/4)) 500; sleep 1
done
tap_text "Check updates"; sleep 6
shot 20-update-available.png
r "update dialog appears" has_text "A new version is available"
tap_text "Download"; sleep 2
shot 21-downloading.png
sleep 12
shot 22-after-download.png
r "install prompt or permission screen appears" bash -c "$(declare -f dump); dump; grep -qi -E 'install|Allow installation|unknown' /tmp/ui.xml"
r "no crash" bash -c "! adb logcat -d | grep -q 'FATAL EXCEPTION'"
! grep -q '^FAIL' "$SHOTS/update-results.txt"
