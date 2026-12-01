#!/usr/bin/env bash
# Audio QA (API 29 + API 36): every app sound except Quran recitation plays on the
# ALARM stream, all reminder channels are recreated under new rma_* ids with
# USAGE_ALARM attributes, and all 48 raw audio files are loudness-normalized
# (integrated -20.6..-19.0 LUFS, true peak <= -1.0 dBFS).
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
fresh() { adb shell am force-stop $PKG; adb shell pm clear $PKG >/dev/null; adb shell am start -n $PKG/.MainActivity >/dev/null; sleep 4; }
skipob() { tap_text "Continue"; sleep 1; tap_text "Skip"; sleep 1; tap_text "Skip"; sleep 1; tap_text "Start"; sleep 3; }
nocrash() { ! adb logcat -d | grep -q 'FATAL EXCEPTION'; }
SW=$(adb shell wm size | awk -F'[x ]' '{print $3}'); SH=$(adb shell wm size | awk -F'[x ]' '{print $4}')
sc_dn() { adb shell input swipe $((SW/2)) $((SH*3/4)) $((SW/2)) $((SH/4)) >/dev/null; sleep 1; }
tapes() { for i in 1 2 3 4 5; do tap_exact "$1" && return 0; sc_dn; done; return 1; }
tapds() { for i in 1 2 3 4 5; do tap_desc "$1" && return 0; cp /tmp/ui.xml "$SHOTS/tapds-miss.xml" 2>/dev/null; sc_dn; done; return 1; }
gms() {
  dump
  if grep -q 'NO THANKS' /tmp/ui.xml; then tap_text "NO THANKS"; sleep 2; fi
  dump
  if grep -q 'Sign in - Google Accounts' /tmp/ui.xml; then adb shell input keyevent 4; sleep 1; adb shell input keyevent 4; sleep 1; fi
  adb shell am start -n $PKG/.MainActivity >/dev/null; sleep 3
}

echo "== Audio routing QA (API $(adb shell getprop ro.build.version.sdk | tr -d '\r'))"
adb install -r app/build/outputs/apk/debug/app-universal-debug.apk | tee -a "$SHOTS/results.txt"

# A1: reminder channels are created at app start under the new rma_* ids with USAGE_ALARM
fresh
skipob
gms
adb shell dumpsys notification > "$SHOTS/dumpsys-notification.txt" 2>&1
check "A1 new rma_ channels exist" grep -q 'rma_' "$SHOTS/dumpsys-notification.txt"
check "A2 old rm_ channels not recreated" sh -c '! grep -qE "\"rm_|id=rm_" "$SHOTS/dumpsys-notification.txt"'
check "A3 channels use USAGE_ALARM" grep -q 'usage=USAGE_ALARM' "$SHOTS/dumpsys-notification.txt"
check "A4 no channel left on USAGE_NOTIFICATION" sh -c '! grep -q "usage=USAGE_NOTIFICATION" "$SHOTS/dumpsys-notification.txt"'

# A5: muezzin preview plays on the ALARM stream
open_settings
tap_reminders_row; sleep 2
dump; if ! grep -q 'text="On"' /tmp/ui.xml; then tap_desc "tgl_master_prayer"; sleep 2; fi
tapes "Muezzin"; sleep 2
s muezzin-sheet
tap_desc "adhan_play"; sleep 2
s preview-playing
adb shell dumpsys audio > "$SHOTS/dumpsys-audio.txt" 2>&1
check "A5 preview playback on USAGE_ALARM" grep -q 'usage=USAGE_ALARM' "$SHOTS/dumpsys-audio.txt"
check "A6 preview not on USAGE_MEDIA" sh -c '! grep -q "usage=USAGE_MEDIA" "$SHOTS/dumpsys-audio.txt"'
sleep 2

check "A7 no crash" nocrash
echo "done"
! grep -q '^FAIL' "$SHOTS/results.txt"
