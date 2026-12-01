#!/usr/bin/env bash
# Dhikr chip QA (runs on API 29 and API 36): the chip on the home header rotates
# sequentially through the 7-dhikr pool on EVERY home open - switching to another
# tab and back, and force-stopping and reopening the app (the index is persisted,
# so the sequence continues across restarts without repeating).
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
check() { if "${@:2}"; then echo "PASS $1" | tee -a "$SHOTS/results.txt"; else echo "FAIL $1" | tee -a "$SHOTS/results.txt"; fi; }
s() { N=$((N+1)); shot "d$(printf '%02d' $N)-$1.png"; }
back() { adb shell input keyevent 4; sleep 1; }
fresh() { adb shell am force-stop $PKG; adb shell pm clear $PKG >/dev/null; adb shell am start -n $PKG/.MainActivity >/dev/null; sleep 4; }
skipob() { tap_text "Continue"; sleep 1; tap_text "Skip"; sleep 1; tap_text "Skip"; sleep 1; tap_text "Start"; sleep 3; }
nocrash() { ! adb logcat -d | grep -q 'FATAL EXCEPTION'; }
pref() { adb shell run-as $PKG cat /data/data/$PKG/shared_prefs/islamify.xml 2>/dev/null | grep -q "$1"; }
gms() {
  dump
  if grep -q 'NO THANKS' /tmp/ui.xml; then tap_text "NO THANKS"; sleep 2; fi
  dump
  if grep -q 'Sign in - Google Accounts' /tmp/ui.xml; then back; sleep 1; back; sleep 1; fi
  adb shell am start -n $PKG/.MainActivity >/dev/null; sleep 3
}

# Which pool entry (0-6) the home chip currently shows; -1 none found, -2 ambiguous.
chip() {
  dump
  python3 - <<'PY'
import re
x=open('/tmp/ui.xml',encoding='utf-8',errors='ignore').read()
pool=["سبحان الله","الحمد لله","الله أكبر","أستغفر الله","ما شاء الله","حسبي الله","بسم الله"]
hits=[i for i,d in enumerate(pool) if re.search(r'text="%s"'%re.escape(d), x)]
print(hits[0] if len(hits)==1 else (-2 if hits else -1))
PY
}

SW=$(adb shell wm size | awk -F'[x ]' '{print $3}'); SH=$(adb shell wm size | awk -F'[x ]' '{print $4}')
echo "== Dhikr chip (API $(adb shell getprop ro.build.version.sdk | tr -d '\r'))"
adb install -r app/build/outputs/apk/debug/app-universal-debug.apk | tee -a "$SHOTS/results.txt"

fresh
skipob
gms

i1=$(chip); echo "chip on first home: $i1" | tee -a "$SHOTS/results.txt"
s chip-first
check "D1 chip visible on home" bash -c "[ $i1 -ge 0 ]"

tap_exact "Adhkar"; sleep 2
tap_exact "Home"; sleep 2
i2=$(chip); echo "chip after tab switch: $i2" | tee -a "$SHOTS/results.txt"
s chip-tab-switch
check "D2 chip advances on tab switch" bash -c "[ $i2 -ge 0 ] && [ $i2 -eq $(( (i1+1) % 7 )) ]"

adb shell am force-stop $PKG; adb shell am start -n $PKG/.MainActivity >/dev/null; sleep 4
i3=$(chip); echo "chip after app reopen: $i3" | tee -a "$SHOTS/results.txt"
s chip-reopen
check "D3 chip advances on app reopen (persisted)" bash -c "[ $i3 -ge 0 ] && [ $i3 -eq $(( (i2+1) % 7 )) ]"
check "D4 chip index persisted in prefs" pref 'dhikr_idx'

# rotation keeps the same home open (no rebuild): the chip must NOT advance
adb shell settings put system accelerometer_rotation 0 >/dev/null 2>&1
adb shell input keyevent KEYCODE_WAKEUP >/dev/null 2>&1
adb shell wm user-rotation lock 1 >/dev/null 2>&1; sleep 3
i4=$(chip); echo "chip after rotation: $i4" | tee -a "$SHOTS/results.txt"
adb shell wm user-rotation lock 0 >/dev/null 2>&1; sleep 3
i5=$(chip); echo "chip after rotation back: $i5" | tee -a "$SHOTS/results.txt"
check "D5 chip stable across rotation" bash -c "[ $i4 -eq $i3 ] && [ $i5 -eq $i3 ]"

# warm reopen (leave with the home button, come back): advances exactly once
adb shell input keyevent KEYCODE_HOME >/dev/null; sleep 1
adb shell am start -n $PKG/.MainActivity >/dev/null; sleep 4
i6=$(chip); echo "chip after warm reopen: $i6" | tee -a "$SHOTS/results.txt"
s chip-warm-reopen
check "D6 chip advances once on warm reopen" bash -c "[ $i6 -eq $(( (i5+1) % 7 )) ]"

check "D7 no crash" nocrash
echo "done"
! grep -q '^FAIL' "$SHOTS/results.txt"
