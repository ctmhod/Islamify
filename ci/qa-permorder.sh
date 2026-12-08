#!/usr/bin/env bash
# Four azkar cards + four alert toggles QA (wake-up, morning, evening, sleep).
set -uo pipefail
SHOTS=./shots; mkdir -p "$SHOTS"; : > "$SHOTS/results.txt"; N=0
PKG=com.ctmhod.islamify
shot() { adb shell screencap -p /sdcard/s.png; adb pull /sdcard/s.png "$SHOTS/$1" >/dev/null; echo "shot $1"; }
dump() { adb shell rm -f /sdcard/ui.xml >/dev/null 2>&1; rm -f /tmp/ui.xml; adb shell uiautomator dump /sdcard/ui.xml >>"$SHOTS/dump.log" 2>&1; adb pull /sdcard/ui.xml /tmp/ui.xml >/dev/null 2>&1; }
tap_text() {
  dump
  c=$(python3 - "$1" <<'PY'
import re,sys
x=open('/tmp/ui.xml',encoding='utf-8',errors='ignore').read()
for m in re.finditer(r'<node[^>]*?text=(?:"([^"]*)"|\'([^\']*)\')[^>]*?bounds="\[(\d+),(\d+)\]\[(\d+),(\d+)\]"',x):
    if sys.argv[1] in (m.group(1) or m.group(2) or ''):
        print((int(m.group(3))+int(m.group(5)))//2,(int(m.group(4))+int(m.group(6)))//2);break
PY
)
  if [ -n "$c" ]; then adb shell input tap $c; echo "tapped '$1' at $c"; return 0; fi
  echo "NOT FOUND '$1'"; return 1
}
tap_exact() {
  dump
  c=$(python3 - "$1" <<'PY'
import re,sys
x=open('/tmp/ui.xml',encoding='utf-8',errors='ignore').read()
for m in re.finditer(r'<node[^>]*?text="([^"]*)"[^>]*?bounds="\[(\d+),(\d+)\]\[(\d+),(\d+)\]"',x):
    if m.group(1)==sys.argv[1]:
        print((int(m.group(2))+int(m.group(4)))//2,(int(m.group(3))+int(m.group(5)))//2);break
PY
)
  if [ -n "$c" ]; then adb shell input tap $c; echo "tapped exact '$1'"; return 0; fi
  echo "NOT FOUND exact '$1'"; return 1
}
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
has_text() { dump; grep -q "$1" /tmp/ui.xml; }
open_settings() { tap_desc tab_tools; sleep 1; tap_desc tools_settings; sleep 2; }
tap_reminders_row() { local lbl="${1:-Prayer time alerts}"; for i in 1 2 3 4 5; do
  dump
  y=$(python3 -c "
import re,sys
x=open('/tmp/ui.xml',encoding='utf-8',errors='ignore').read()
for m in re.finditer(r'<node[^>]*?text=\"([^\"]*)\"[^>]*?bounds=\"\[(\d+),(\d+)\]\[(\d+),(\d+)\]\"',x):
    if m.group(1)==sys.argv[1]:
        print((int(m.group(3))+int(m.group(5)))//2);break
" "$lbl")
  if [ -n "$y" ]; then
    if [ "$y" -gt $((SH*4/5)) ]; then
      adb shell input swipe $((SW/2)) $((SH/2)) $((SW/2)) $((SH/2 - SH/6)) 500 >/dev/null; sleep 1
    fi
    tap_exact "$lbl" && return 0
  fi
  sc_dn
done; return 1; }
check() { if "${@:2}"; then echo "PASS $1" | tee -a "$SHOTS/results.txt"; else echo "FAIL $1" | tee -a "$SHOTS/results.txt"; fi; }
s() { N=$((N+1)); shot "d$(printf '%02d' $N)-$1.png"; }
back() { adb shell input keyevent 4; sleep 1; }
fresh() { adb shell am force-stop $PKG; adb shell pm clear $PKG >/dev/null; adb shell am start -n $PKG/.MainActivity >/dev/null; sleep 4; }
skipob() { tap_text "Continue"; sleep 1; tap_text "Skip"; sleep 1; tap_text "Skip"; sleep 1; tap_text "Start"; sleep 3; }
nocrash() { ! adb logcat -d | grep -q 'FATAL EXCEPTION'; }
pref() { adb shell run-as $PKG cat /data/data/$PKG/shared_prefs/islamify.xml 2>/dev/null | grep -q "$1"; }
xall() { dump; for pat in "$@"; do grep -q "$pat" /tmp/ui.xml || return 1; done; }
xnot() { dump; ! grep -q "$1" /tmp/ui.xml; }
xprayers() { dump; for p in "$@"; do grep -q "$p" /tmp/ui.xml || return 1; done; }
extras_off() { ! pref 'name="approach_on"' && ! pref 'name="iqama_on"'; }
SW=$(adb shell wm size | awk -F'[x ]' '{print $3}'); SH=$(adb shell wm size | awk -F'[x ]' '{print $4}')
# the sheet body scrolls on small screens: these variants scroll down until the target shows
sc_dn() { adb shell input swipe $((SW/2)) $((SH*3/4)) $((SW/2)) $((SH/4)) >/dev/null; sleep 1; }
sc_top() { for i in 1 2 3 4 5; do adb shell input swipe $((SW/2)) $((SH/4)) $((SW/2)) $((SH*3/4)) >/dev/null; sleep 1; done; }
xalls() { for i in 1 2 3 4 5; do xall "$@" && return 0; sc_dn; done; return 1; }
xprayerss() { for i in 1 2 3 4 5; do xprayers "$@" && return 0; sc_dn; done; return 1; }
xnots() { for i in 1 2 3 4 5; do dump; grep -q "$1" /tmp/ui.xml && return 1; sc_dn; done; return 0; }
permback() { for k in 1 2 3; do dump; if grep -q "permission_allow_button\|send you notifications" /tmp/ui.xml; then tap_exact "Allow" || adb shell input tap 160 351; sleep 2; elif grep -q "Alarms &amp; reminders\|Alarms & reminders" /tmp/ui.xml; then back; sleep 2; else break; fi; done; }
has_texts() { for i in 1 2 3 4 5; do has_text "$1" && return 0; sc_dn; done; return 1; }
tapes() { for i in 1 2 3 4 5; do tap_exact "$1" && return 0; sc_dn; done; return 1; }
tapds() { for i in 1 2 3 4 5; do tap_desc "$1" && return 0; cp /tmp/ui.xml "$SHOTS/tapds-miss.xml" 2>/dev/null; sc_dn; done; return 1; }
gms() {
  dump
  if grep -q 'NO THANKS' /tmp/ui.xml; then tap_text "NO THANKS"; sleep 2; fi
  dump
  if grep -q 'Sign in - Google Accounts' /tmp/ui.xml; then back; sleep 1; back; sleep 1; fi
  adb shell am start -n $PKG/.MainActivity >/dev/null; sleep 3
}
echo "== Permission order"
adb install -r app/build/outputs/apk/debug/app-x86_64-debug.apk | tee -a "$SHOTS/results.txt"
adb logcat -c
fresh
focus() { adb shell dumpsys window | grep -E "mCurrentFocus" | head -1 | tee -a "$SHOTS/order.txt"; }
tap_text "Continue"; sleep 2          # language step
tap_text "Skip"; sleep 2              # location step
s notif-step
tap_text "Continue"; sleep 3          # asks permissions in order
s perm-1; focus
dump; grep -q "send you notifications" /tmp/ui.xml && echo "FIRST=notifications" | tee -a "$SHOTS/order.txt"
tap_exact "Allow" || adb shell input tap 160 351; sleep 3
s perm-2; focus
dump; grep -qi "battery" /tmp/ui.xml && echo "SECOND=battery" | tee -a "$SHOTS/order.txt"
adb shell uiautomator dump /sdcard/x.xml >/dev/null 2>&1; adb shell cat /sdcard/x.xml | head -c 3000 > "$SHOTS/perm2-ui.txt"
back; sleep 3
s perm-3; focus
dump; grep -qi "alarms" /tmp/ui.xml && echo "THIRD=alarms" | tee -a "$SHOTS/order.txt"
back; sleep 2
s after
check "order notifications first" grep -q "FIRST=notifications" "$SHOTS/order.txt"
check "order battery second" grep -q "SECOND=battery" "$SHOTS/order.txt"
check "order alarms third" grep -q "THIRD=alarms" "$SHOTS/order.txt"
check "no crash" nocrash
! grep -q '^FAIL' "$SHOTS/results.txt"
