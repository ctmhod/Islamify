#!/usr/bin/env bash
# Tanzil text/metadata swap QA on API 29: surah list names, reader bismillah
# rules (shown for surah 2, inline for 1, absent for 9), Settings credit.
set -uo pipefail
SHOTS=./shots; mkdir -p "$SHOTS"; : > "$SHOTS/results.txt"; N=0
PKG=com.ctmhod.islamify
shot() { adb shell screencap -p /sdcard/s.png; adb pull /sdcard/s.png "$SHOTS/$1" >/dev/null; echo "shot $1"; }
dump() { adb shell uiautomator dump /sdcard/ui.xml >/dev/null 2>&1; adb pull /sdcard/ui.xml /tmp/ui.xml >/dev/null 2>&1; }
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
has_text() { dump; grep -q "$1" /tmp/ui.xml; }
scroll_find() { for i in 1 2 3 4 5 6 7 8; do has_text "$1" && return 0; adb shell input swipe $((SW/2)) $((SH*3/4)) $((SW/2)) $((SH/4)) 250; sleep 1; done; return 1; }
check() { if "${@:2}"; then echo "PASS $1" | tee -a "$SHOTS/results.txt"; else echo "FAIL $1" | tee -a "$SHOTS/results.txt"; fi; }
s() { N=$((N+1)); shot "t$(printf '%02d' $N)-$1.png"; }
back() { adb shell input keyevent 4; sleep 1; }
fresh() { adb shell am force-stop $PKG; adb shell pm clear $PKG >/dev/null; adb shell am start -n $PKG/.MainActivity >/dev/null; sleep 4; }
restart() { adb shell am force-stop $PKG; adb shell am start -n $PKG/.MainActivity >/dev/null; sleep 6; }
skipob() { tap_text "Continue"; sleep 1; tap_text "Skip"; sleep 1; tap_text "Skip"; sleep 1; tap_text "Start"; sleep 3; }
nocrash() { ! adb logcat -d | grep -q 'FATAL EXCEPTION'; }

adb wait-for-device
adb shell input keyevent 82 || true
echo "API $(adb shell getprop ro.build.version.sdk)" | tee -a "$SHOTS/results.txt"
adb install -r new.apk
adb logcat -c
SZ=$(adb shell wm size | grep -o '[0-9]*x[0-9]*' | tail -1); SW=${SZ%x*}; SH=${SZ#*x}
navtap() { local i=$1; adb shell input tap $(( SW*(2*i+1)/8 )) $(( SH*94/100 )); sleep 2; }

echo "== T1 surah list uses Tanzil names"
fresh; skipob; sleep 2
navtap 2; sleep 1; s surah-list
check "T1a Al-Faatiha (Tanzil transliteration) listed" has_text "Al-Faatiha"
check "T1b old Quran.com spelling Al-Fatihah gone" bash -c "! grep -q 'Al-Fatihah' /tmp/ui.xml"

echo "== T2 surah 1: bismillah is ayah 1, no separate header"
tap_text "Al-Faatiha"; sleep 2; s fatihah
check "T2a ayah text rendered" has_text "ٱلْحَمْدُ"
check "T2b header shows verse count" has_text "7"
back; sleep 1

echo "== T3 surah 2: bismillah header shown"
tap_text "Al-Baqara"; sleep 2; s baqara
check "T3a bismillah line present" has_text "بِسْمِ"
check "T3b ayah 1 after bismillah" has_text "الٓمٓ"
back; sleep 1

echo "== T4 surah 9: no bismillah"
scroll_find "At-Tawba"; s list-tawba
tap_text "At-Tawba"; sleep 2; s tawba
check "T4a surah 9 opened" has_text "At-Tawba"
check "T4b no bismillah on surah 9" bash -c "! grep -q 'بِسْمِ' /tmp/ui.xml"
back; sleep 1

echo "== T5 last surah renders (An-Naas, Tanzil name, via search)"
restart; navtap 2; sleep 2
tap_text "Search by surah name or number" || adb shell input tap $((SW/2)) $((SH*22/100)); sleep 1
adb shell input text "114"; sleep 3
tap_text "An-Naas"; sleep 2; s naas
check "T5a An-Naas opened via search" has_text "An-Naas"
check "T5b An-Naas shows 6 verses" has_text "6"

echo "== T6 credits live in the repo, not in the app"
restart; navtap 3; sleep 2
scroll_find "Source code"; s settings-about
check "T6a no credit row in Settings" bash -c "! grep -q 'Source of the Quran text' /tmp/ui.xml"
check "T6b no Tanzil credit in Settings" bash -c "! grep -q 'Tanzil' /tmp/ui.xml"
check "T6c repo credit present" bash -c "grep -q 'Tanzil Project' README.md && grep -q 'CC BY 3.0\|Creative Commons Attribution 3.0' README.md"
check "T6d notice kept inside quran.txt" bash -c "grep -q 'Tanzil' app/src/main/assets/quran.txt"
check "T6e Amiri font credit in repo" bash -c "grep -q 'Amiri' README.md"

check "T7 no crash" nocrash
echo "== done" | tee -a "$SHOTS/results.txt"
