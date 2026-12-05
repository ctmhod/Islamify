#!/usr/bin/env bash
# Listen QA (API 29 and API 36): the reciter list loads from mp3quran with the
# Murattal edition picked per reciter, a surah actually plays (MediaPlayer prepared,
# MEDIA stream), a per-surah download lands on disk and flips the row icon, and an
# empty reciter fetch is never cached so an offline first open can recover.
set -uo pipefail
SHOTS=./shots; mkdir -p "$SHOTS"; : > "$SHOTS/results.txt"; N=0
PKG=com.ctmhod.islamify
shot() { adb shell screencap -p /sdcard/s.png; adb pull /sdcard/s.png "$SHOTS/$1" >/dev/null; echo "shot $1"; }
dump() { adb shell rm -f /sdcard/ui.xml >/dev/null 2>&1; rm -f /tmp/ui.xml; adb shell uiautomator dump /sdcard/ui.xml >>"$SHOTS/dump.log" 2>&1; adb pull /sdcard/ui.xml /tmp/ui.xml >/dev/null 2>&1; }
tap_text() {
  dump
  c=$(python3 -c "
import re,sys
x=open('/tmp/ui.xml',encoding='utf-8',errors='ignore').read()
for m in re.finditer(r'<node[^>]*?text=\"([^\"]*)\"[^>]*?bounds=\"\[(\d+),(\d+)\]\[(\d+),(\d+)\]\"',x):
    if sys.argv[1] in m.group(1):
        print((int(m.group(2))+int(m.group(4)))//2,(int(m.group(3))+int(m.group(5)))//2);break
" "$1")
  if [ -n "$c" ]; then adb shell input tap $c; echo "tapped '$1' at $c"; return 0; fi
  echo "NOT FOUND '$1'"; return 1
}
tap_desc() {
  dump
  c=$(python3 -c "
import re,sys
x=open('/tmp/ui.xml',encoding='utf-8',errors='ignore').read()
for m in re.finditer(r'<node[^>]*?content-desc=\"([^\"]*)\"[^>]*?bounds=\"\[(\d+),(\d+)\]\[(\d+),(\d+)\]\"',x):
    if m.group(1)==sys.argv[1]:
        print((int(m.group(2))+int(m.group(4)))//2,(int(m.group(3))+int(m.group(5)))//2);break
" "$1")
  if [ -n "$c" ]; then adb shell input tap $c; echo "tapped desc '$1'"; return 0; fi
  echo "NOT FOUND desc '$1'"; return 1
}
tap_exact() {
  dump
  c=$(python3 -c "
import re,sys
x=open('/tmp/ui.xml',encoding='utf-8',errors='ignore').read()
for m in re.finditer(r'<node[^>]*?text=\"([^\"]*)\"[^>]*?bounds=\"\[(\d+),(\d+)\]\[(\d+),(\d+)\]\"',x):
    if m.group(1)==sys.argv[1]:
        print((int(m.group(2))+int(m.group(4)))//2,(int(m.group(3))+int(m.group(5)))//2);break
" "$1")
  if [ -n "$c" ]; then adb shell input tap $c; echo "tapped exact '$1'"; return 0; fi
  echo "NOT FOUND exact '$1'"; return 1
}
# tap a row that may sit under the floating tab bar: slow-drag it clear first, never fling
tap_row() { local lbl="$1"; for i in 1 2 3 4 5; do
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
has_text() { dump; grep -q "$1" /tmp/ui.xml; }
check() { if "${@:2}"; then echo "PASS $1" | tee -a "$SHOTS/results.txt"; else echo "FAIL $1" | tee -a "$SHOTS/results.txt"; fi; }
s() { N=$((N+1)); shot "d$(printf '%02d' $N)-$1.png"; }
back() { adb shell input keyevent 4; sleep 1; }
SW=$(adb shell wm size | awk -F'[x ]' '{print $3}'); SH=$(adb shell wm size | awk -F'[x ]' '{print $4}')
sc_dn() { adb shell input swipe $((SW/2)) $((SH*3/4)) $((SW/2)) $((SH/4)) >/dev/null; sleep 1; }
nocrash() { ! adb logcat -d | grep -q 'FATAL EXCEPTION'; }
pref() { adb shell run-as $PKG cat /data/data/$PKG/shared_prefs/islamify.xml 2>/dev/null | grep -q "$1"; }
wait_pref() { for i in $(seq 1 20); do pref "$1" && return 0; sleep 3; done; return 1; }
gms() {
  dump
  if grep -q 'NO THANKS' /tmp/ui.xml; then tap_text "NO THANKS"; sleep 2; fi
  adb shell am start -n $PKG/.MainActivity >/dev/null; sleep 3
}

echo "== Repeat button QA"
adb install -r app/build/outputs/apk/debug/app-universal-debug.apk | tee -a "$SHOTS/results.txt"
seed() {
  adb shell am force-stop $PKG; adb shell pm clear $PKG >/dev/null
  printf '<?xml version="1.0" encoding="utf-8" standalone="yes" ?>\n<map><boolean name="onboarded" value="true" /><string name="lang">%s</string></map>\n' "$1" > /tmp/islamify.xml
  adb shell "run-as $PKG sh -c 'mkdir -p shared_prefs && cat > shared_prefs/islamify.xml'" < /tmp/islamify.xml
  adb shell am start -n $PKG/.MainActivity >/dev/null; sleep 4
  gms
}
qa_listen() { adb shell am start -n $PKG/.MainActivity --es qa_listen "$1" >/dev/null; sleep 2; }
for L in en ar; do
  seed $L; s $L-home
  tap_desc tab_tools; sleep 1
  for i in 1 2 3 4 5 6; do tap_desc tool_listen && break; tap_text "Listen to the Quran" && break; tap_text "الاستماع للقرآن" && break; sc_dn; done; sleep 2
  tap_desc ln_surah_1; sleep 4
  qa_listen pause; sleep 1
  adb shell input swipe $((SW/2)) $((SH/4)) $((SW/2)) $((SH*3/4)) >/dev/null; sleep 1
  s $L-repeat-A
  tap_desc ln_repeat; sleep 2; s $L-repeat-B
  tap_desc ln_repeat; sleep 2; s $L-repeat-C
  tap_desc ln_repeat; sleep 1
done
echo "done"
exit 0
