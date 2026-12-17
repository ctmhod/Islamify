#!/usr/bin/env bash
# Main regression sweep for the current app (runs on API 29 and API 36):
# onboarding, home, the four tabs, the tools grid, settings via the gear,
# the quran reader, an adhkar reader, and a language switch.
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
has_text() { dump; grep -q "$1" /tmp/ui.xml; }
tap_edit() {
  dump
  c=$(python3 - <<'PY2'
import re
x=open('/tmp/ui.xml',encoding='utf-8',errors='ignore').read()
for m in re.finditer(r'<node[^>]*?class="([^"]*EditText[^"]*)"[^>]*?bounds="\[(\d+),(\d+)\]\[(\d+),(\d+)\]"',x):
    print((int(m.group(2))+int(m.group(4)))//2,(int(m.group(3))+int(m.group(5)))//2);break
PY2
)
  if [ -n "$c" ]; then adb shell input tap $c; echo "tapped edit at $c"; return 0; fi
  echo "NOT FOUND edit"; return 1
}

SW=$(adb shell wm size | awk -F'[x ]' '{print $3}'); SH=$(adb shell wm size | awk -F'[x ]' '{print $4}')
sc_dn() { adb shell input swipe $((SW/2)) $((SH*3/4)) $((SW/2)) $((SH/4)) 500 >/dev/null; sleep 1; }
sc_up() { adb shell input swipe $((SW/2)) $((SH/4)) $((SW/2)) $((SH*3/4)) 500 >/dev/null; sleep 1; }
has_texts() { for i in 1 2 3 4 5; do has_text "$1" && return 0; sc_dn; done; return 1; }
check() { if "${@:2}"; then echo "PASS $1" | tee -a "$SHOTS/results.txt"; else echo "FAIL $1" | tee -a "$SHOTS/results.txt"; fi; }
s() { N=$((N+1)); shot "m$(printf '%02d' $N)-$1.png"; }
back() { adb shell input keyevent 4; sleep 1; }
grant_loc() {
  adb shell pm grant $PKG android.permission.ACCESS_FINE_LOCATION >/dev/null 2>&1 || true
  adb shell pm grant $PKG android.permission.ACCESS_COARSE_LOCATION >/dev/null 2>&1 || true
  # The emulator console takes longitude first.
  adb emu geo fix 31.2365 30.0444 >/dev/null 2>&1 || echo "geo fix failed"
  sleep 2
}
fresh() { adb shell am force-stop $PKG; adb shell pm clear $PKG >/dev/null; adb shell am start -n $PKG/.MainActivity >/dev/null; sleep 4; }
tap_city_row() {
  # Tap the Nth visible row whose text contains "Cairo". $1 = row index (1-based).
  dump
  c=$(python3 - "$1" <<'PY2'
import re,sys
n=int(sys.argv[1]); hits=[]
x=open('/tmp/ui.xml',encoding='utf-8',errors='ignore').read()
for m in re.finditer(r'<node[^>]*?text="([^"]*Cairo[^"]*)"[^>]*?bounds="\[(\d+),(\d+)\]\[(\d+),(\d+)\]"',x):
    hits.append(((int(m.group(2))+int(m.group(4)))//2,(int(m.group(3))+int(m.group(5)))//2))
if len(hits)>=n: print(hits[n-1][0],hits[n-1][1])
PY2
)
  if [ -n "$c" ]; then adb shell input tap $c; echo "tapped Cairo row $1 at $c"; return 0; fi
  echo "no Cairo row $1"; return 1
}
skipob() {
  tap_text "Continue"; sleep 2
  # The location step. The emulator is given Cairo's coordinates before the walk, so the app can
  # take the real location and the home screen shows real prayer times.
  if tap_text "Allow location"; then sleep 8; fi
  if ! has_text "Fajr"; then
    # No location fix: fall back to the city picker so the checks still exercise the home screen.
    if tap_text "Choose a city"; then
      sleep 3
      if tap_edit; then
        sleep 1
        adb shell input text "Cairo"
        sleep 6
        adb shell input keyevent 4
        sleep 2
        tap_city_row 1 || true
        sleep 3
        if dump; grep -q 'EditText' /tmp/ui.xml; then tap_city_row 2 || true; sleep 3; fi
        if dump; grep -q 'EditText' /tmp/ui.xml; then back; sleep 2; fi
      fi
      if dump; grep -q 'EditText' /tmp/ui.xml; then back; sleep 2; fi
    fi
  fi
  tap_text "Continue" || tap_text "Skip"; sleep 2
  tap_text "Skip"; sleep 1
  tap_text "Start"; sleep 3
}
nocrash() { ! adb logcat -d | grep -q 'FATAL EXCEPTION'; }
open_settings() { tap_desc tab_tools; sleep 1; tap_desc tools_settings; sleep 2; }

adb install -r app/build/outputs/apk/debug/app-universal-debug.apk | tee -a "$SHOTS/results.txt"
check "adhkar data counts" python3 ci/validate-adhkar.py
fresh
grant_loc
s 01-onboarding
check "onboarding shows" has_text "Continue"
skipob
s 02-home
check "home shows prayer times" has_text "Fajr"
check "home shows Isha" has_texts "Isha"

tap_desc tab_adhkar; sleep 2
s 03-adhkar
check "adhkar tab" has_text "Morning Adhkar"
check "adhkar evening card" has_text "Evening Adhkar"
for i in 1 2 3 4 5; do has_text "Morning Adhkar" && break; sc_up; done
tap_text "Morning Adhkar"; sleep 2
s 04-adhkar-reader
check "adhkar reader opens" nocrash
back; sleep 1

tap_desc tab_quran; sleep 2
s 05-quran
check "quran tab lists surahs" has_text "Al-Faatiha"
tap_text "Al-Faatiha"; sleep 2
s 06-quran-reader
check "quran reader opens" nocrash
back; sleep 1

tap_desc tab_tools; sleep 2
s 07-tools
check "tools tab" has_text "Tools"
check "tools grid full" has_texts "Screen extras"
for i in 1 2 3 4 5; do has_text "Qibla direction" && break; sc_up; done
open_settings
s 08-settings
check "settings via gear" has_text "Settings"
check "settings has language" has_text "Language"
tap_desc tools_back; sleep 1

check "no crash overall" nocrash
echo DONE
! grep -q '^FAIL' "$SHOTS/results.txt"
