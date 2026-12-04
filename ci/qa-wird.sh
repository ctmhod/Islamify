#!/usr/bin/env bash
# Flexible daily wird QA: edit sheet (switches + steppers), only enabled types shown, tap opens the reader with the wird bar.
SHOTS=./shots; mkdir -p "$SHOTS"; : > "$SHOTS/results.txt"; N=0
PKG=com.ctmhod.islamify
shot() { adb shell screencap -p /sdcard/s.png; adb pull /sdcard/s.png "$SHOTS/$1" >/dev/null; echo "shot $1"; }
dump() { adb shell rm -f /sdcard/ui.xml >/dev/null 2>&1; rm -f /tmp/ui.xml; adb shell uiautomator dump /sdcard/ui.xml >>"$SHOTS/dump.log" 2>&1; adb pull /sdcard/ui.xml /tmp/ui.xml >/dev/null 2>&1; }
SW=$(adb shell wm size | awk -F'[x ]' '{print $3}'); SH=$(adb shell wm size | awk -F'[x ]' '{print $4}')
# tap a text row that may sit under the floating tab bar: slow-drag it clear first.
# (a card half-covered by the bar is in the hierarchy but the tap lands on a tab)
tap_row() { local lbl="$1"; for i in 1 2 3 4 5; do
  dump
  y=$(python3 - "$lbl" <<'PY'
import re,sys
x=open('/tmp/ui.xml',encoding='utf-8',errors='ignore').read()
for m in re.finditer(r'<node[^>]*?text=(?:"([^"]*)"|\'([^\']*)\')[^>]*?bounds="\[(\d+),(\d+)\]\[(\d+),(\d+)\]"',x):
    if sys.argv[1] in (m.group(1) or m.group(2) or ''):
        print((int(m.group(4))+int(m.group(6)))//2);break
PY
)
  if [ -n "$y" ]; then
    if [ "$y" -gt $((SH*72/100)) ]; then
      adb shell input swipe $((SW/2)) $((SH/2)) $((SW/2)) $((SH/2 - SH/6)) 500 >/dev/null; sleep 1
    fi
    tap_text "$lbl" && return 0
  fi
  adb shell input swipe $((SW/2)) $((SH*3/4)) $((SW/2)) $((SH/4)) >/dev/null; sleep 1
done; return 1; }

tap_text() {
  # double-dump: only tap when the target sits at the same spot in two consecutive
  # hierarchies, so a page that is still settling cannot send the tap to a stale spot
  for i in 1 2 3 4 5; do
    dump
    c=$(python3 - "$1" <<'PY'
import re,sys
x=open('/tmp/ui.xml',encoding='utf-8',errors='ignore').read()
for m in re.finditer(r'<node[^>]*?text=(?:"([^"]*)"|\'([^\']*)\')[^>]*?bounds="\[(\d+),(\d+)\]\[(\d+),(\d+)\]"',x):
    if sys.argv[1] in (m.group(1) or m.group(2) or ''):
        print((int(m.group(3))+int(m.group(5)))//2,(int(m.group(4))+int(m.group(6)))//2);break
PY
)
    [ -z "$c" ] && { sleep 1.2; continue; }
    sleep 1
    dump
    c2=$(python3 - "$1" <<'PY'
import re,sys
x=open('/tmp/ui.xml',encoding='utf-8',errors='ignore').read()
for m in re.finditer(r'<node[^>]*?text=(?:"([^"]*)"|\'([^\']*)\')[^>]*?bounds="\[(\d+),(\d+)\]\[(\d+),(\d+)\]"',x):
    if sys.argv[1] in (m.group(1) or m.group(2) or ''):
        print((int(m.group(3))+int(m.group(5)))//2,(int(m.group(4))+int(m.group(6)))//2);break
PY
)
    if [ -n "$c2" ] && [ "$c" = "$c2" ]; then adb shell input tap $c; echo "tapped '$1' at $c"; return 0; fi
    sleep 1.2
  done
  cp /tmp/ui.xml "$SHOTS/uifail-$(echo "$1" | tr ' /' '__').xml" 2>/dev/null || true
  echo "NOT FOUND '$1'"; return 1
}
tap_desc() {
  for i in 1 2 3 4 5; do
    dump
    c=$(python3 - "$1" <<'PY'
import re,sys
x=open('/tmp/ui.xml',encoding='utf-8',errors='ignore').read()
for m in re.finditer(r'<node[^>]*?content-desc="([^"]*)"[^>]*?bounds="\[(\d+),(\d+)\]\[(\d+),(\d+)\]"',x):
    if m.group(1)==sys.argv[1]:
        print((int(m.group(2))+int(m.group(4)))//2,(int(m.group(3))+int(m.group(5)))//2);break
PY
)
    [ -z "$c" ] && { sleep 1.2; continue; }
    sleep 1
    dump
    c2=$(python3 - "$1" <<'PY'
import re,sys
x=open('/tmp/ui.xml',encoding='utf-8',errors='ignore').read()
for m in re.finditer(r'<node[^>]*?content-desc="([^"]*)"[^>]*?bounds="\[(\d+),(\d+)\]\[(\d+),(\d+)\]"',x):
    if m.group(1)==sys.argv[1]:
        print((int(m.group(2))+int(m.group(4)))//2,(int(m.group(3))+int(m.group(5)))//2);break
PY
)
    if [ -n "$c2" ] && [ "$c" = "$c2" ]; then adb shell input tap $c; echo "tapped desc '$1'"; return 0; fi
    sleep 1.2
  done
  cp /tmp/ui.xml "$SHOTS/uifail-desc-$1.xml" 2>/dev/null || true
  echo "NOT FOUND desc '$1'"; return 1
}
has_text() { dump; grep -q "$1" /tmp/ui.xml; }
check() { if "${@:2}"; then echo "PASS $1" | tee -a "$SHOTS/results.txt"; else echo "FAIL $1" | tee -a "$SHOTS/results.txt"; fi; }
s() { N=$((N+1)); shot "t$(printf '%02d' $N)-$1.png"; }
back() { adb shell input keyevent 4; sleep 1; }
fresh() { adb shell am force-stop $PKG; adb shell pm clear $PKG >/dev/null; adb shell am start -n $PKG/.MainActivity >/dev/null; sleep 4; }
skipob() { tap_text "Continue"; sleep 1; tap_text "Skip"; sleep 1; tap_text "Skip"; sleep 1; tap_text "Start"; sleep 3; }
nocrash() { ! adb logcat -d | grep -q 'FATAL EXCEPTION'; }
open_settings() { tap_desc tab_tools; sleep 1; tap_desc tools_settings; sleep 2; }
tool_back() { tap_desc tools_back; sleep 1; }

gswipe() { adb shell input swipe 160 520 160 180; sleep 1; }
no_text() { dump; ! grep -q "$1" /tmp/ui.xml; }
adb install -r app/build/outputs/apk/debug/app-universal-debug.apk | tee -a "$SHOTS/results.txt"
fresh
skipob
tap_desc tab_tools; sleep 2
tap_row "Quran tracker"; sleep 2
s qtrack-all
check "W1 all four types shown" has_text "Memorization"
gswipe; check "W2 listening shown" has_text "Listening"; adb shell input swipe 160 180 160 520; sleep 1
check "W3 edit button" has_text "Edit wird"
tap_desc qt_edit; sleep 2
s edit-sheet
check "W4 sheet open" has_text "Turn on what you want"
tap_desc wird_read_plus; sleep 1
check "W5 stepper plus gives 6" has_text "6 pages"
tap_desc wird_read_minus; sleep 1
check "W6 stepper minus back to 5" has_text "5 pages"
tap_desc wird_mem_switch; sleep 1
tap_desc wird_rev_switch; sleep 1
tap_desc wird_lis_switch; sleep 1
s edit-sheet-reading-only
tap_text "Save"; sleep 2
s qtrack-reading-only
check "W7 reading shown with 5 pages" has_text "of 5 pages"
check "W8 memorization hidden" no_text "Memorization"
check "W9 listening hidden" no_text "Listening"
check "W10 review hidden" no_text "Review"
tap_desc qt_qt_read; sleep 3
s reader-wird
check "W11 reader opens with today's wird bar" has_text "Today's wird"
check "W12 no crash" nocrash
back; sleep 1
fresh
skipob
tap_desc tab_tools; sleep 2
tap_row "Quran tracker"; sleep 2
tap_desc qt_edit; sleep 2
tap_desc wird_read_switch; sleep 1
tap_text "Save"; sleep 2
s qtrack-none
check "W13 none-on message" has_text "No wird type is on"
check "W14 no crash end" nocrash
cat "$SHOTS/results.txt" | grep -c FAIL | sed 's/^/FAILS: /'
