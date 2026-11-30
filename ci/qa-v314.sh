#!/usr/bin/env bash
# v0.3.14 QA on API 29: Prayer, Adhkar, Quran, suggestion card, offline location, Arabic, upgrade from 0.3.13.
set -uo pipefail
SHOTS=./shots; mkdir -p "$SHOTS"; : > "$SHOTS/results.txt"; N=0
PKG=com.ctmhod.islamify
shot() { adb shell screencap -p /sdcard/s.png; adb pull /sdcard/s.png "$SHOTS/$1" >/dev/null; echo "shot $1"; }
dump() { adb shell uiautomator dump /sdcard/ui.xml >/dev/null 2>&1; adb pull /sdcard/ui.xml /tmp/ui.xml >/dev/null 2>&1; }
# tap_text "label": tap center of first node whose text contains label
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
scroll_find() { for i in 1 2 3 4 5; do has_text "$1" && return 0; adb shell input swipe 540 1500 540 500 250; sleep 1; done; for i in 1 2 3 4 5 6 7 8 9 10; do has_text "$1" && return 0; adb shell input swipe 540 500 540 1500 250; sleep 1; done; return 1; }
has_text() { dump; grep -q "$1" /tmp/ui.xml; }
check() { if "${@:2}"; then echo "PASS $1" | tee -a "$SHOTS/results.txt"; else echo "FAIL $1" | tee -a "$SHOTS/results.txt"; fi; }


s() { N=$((N+1)); shot "d$(printf '%02d' $N)-$1.png"; }
back() { adb shell input keyevent 4; sleep 1; }
fresh() { adb shell am force-stop $PKG; adb shell pm clear $PKG >/dev/null; adb shell am start -n $PKG/.MainActivity >/dev/null; sleep 4; }
skipob() { tap_text "Continue"; sleep 1; tap_text "Skip"; sleep 1; tap_text "Skip"; sleep 1; tap_text "Start"; sleep 3; }
nocrash() { ! adb logcat -d | grep -q 'FATAL EXCEPTION'; }
infg() { dump; grep -q 'package="com.ctmhod.islamify"' /tmp/ui.xml; }
reset_app() { adb shell am force-stop $PKG; adb shell am start -n $PKG/.MainActivity >/dev/null; sleep 3; }
toapp() { for i in 1 2 3 4; do infg && return 0; back; done; reset_app; }
rot() { adb shell settings put system accelerometer_rotation 0; adb shell settings put system user_rotation $1; sleep 2; }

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
ui_texts() { dump; python3 - <<'PY'
import re
x=open('/tmp/ui.xml',encoding='utf-8',errors='ignore').read()
print(' | '.join(t for t in re.findall(r'text="([^"]+)"',x)))
PY
}
cap() { echo "UI[$1]: $(ui_texts)" | tee -a "$SHOTS/results.txt"; }
adb wait-for-device
adb shell input keyevent 82 || true
echo "API $(adb shell getprop ro.build.version.sdk)" | tee -a "$SHOTS/results.txt"
adb install -r new.apk
adb logcat -c
SZ=$(adb shell wm size | grep -o '[0-9]*x[0-9]*' | tail -1); SW=${SZ%x*}; SH=${SZ#*x}
# navtap IDX(0 prayer,1 adhkar,2 quran,3 settings) LANG(en|ar): bottom nav, mirrored in Arabic
navtap() { local i=$1; [ "$2" = "ar" ] && i=$((3-i)); adb shell input tap $(( SW*(2*i+1)/8 )) $(( SH*94/100 )); sleep 2; }
grant() { adb shell pm grant $PKG android.permission.ACCESS_FINE_LOCATION; adb shell pm grant $PKG android.permission.ACCESS_COARSE_LOCATION; adb shell pm grant $PKG android.permission.POST_NOTIFICATIONS; }

echo "== A. English: opens on Prayer, five times, next highlight, suggestion card"
fresh; skipob; sleep 2; s a01-home-prayer; cap prayer
check "A1 opens on Prayer with Fajr" has_text "Fajr"
check "A2 five prayers listed" bash -c "dump(){ :; }; grep -c 'Dhuhr\|Asr\|Maghrib\|Isha' /tmp/ui.xml | grep -qv '^0'"
adb shell input swipe 160 450 160 150 400; sleep 1; s a01b-prayer-scrolled; check "A3 next prayer pill" has_text "Next, in"
navtap 1 en; s a02-adhkar; cap adhkar
check "A4 no progress line at 0 done" bash -c "! grep -q ' done' /tmp/ui.xml"
navtap 2 en; sleep 1; s a03-quran; cap quran
check "A5 Quran has search and Al-Fatihah" has_text "Al-Fatihah"
adb shell input tap $(( SW/2 )) $(( SH*39/100 )); sleep 2; adb shell input text "baq"; sleep 2; s a04-quran-suggest; cap suggest
check "A6 suggestion Al-Baqarah" has_text "Al-Baqarah"
tap_text "Al-Baqarah"; sleep 3; s a05-reader; cap reader
check "A7 reader opened" has_text "Al-Baqarah"
adb shell input swipe $(( SW/2 )) $(( SH*70/100 )) $(( SW/2 )) $(( SH*25/100 )) 400; sleep 1; s a06-reader-scroll
back; sleep 1
navtap 3 en; s a07-settings; cap settings
check "A8 Quran source row" bash -c "adb shell input swipe 160 450 160 100 600; sleep 1; has_text 'Source of the Quran text' || { adb shell input swipe 160 450 160 100 600; sleep 1; has_text 'Source of the Quran text'; }"
s a08-settings-bottom

adb shell am force-stop $PKG; adb shell am start -n $PKG/.MainActivity >/dev/null; sleep 8
echo "== B. offline: GPS button blocked with message"
navtap 3 en; adb shell input swipe 160 450 160 250 500; sleep 1; s b0-settings-scrolled; tap_exact "Location"; sleep 2; s b00-location-sheet
adb shell svc wifi disable; adb shell svc data disable; sleep 3
tap_text "Allow location"; sleep 2; s b01-offline-gps; cap offline-gps
check "B1 internet-required message" has_text "internet connection is required to detect"
adb shell svc wifi enable; adb shell svc data enable; sleep 3
check "B2 no crash" nocrash

echo "== C. GPS saves a translated name (English then Arabic)"
fresh; skipob; grant; adb emu geo fix 31.2357 30.0444 >/dev/null 2>&1; sleep 1
navtap 3 en; adb shell input swipe 160 450 160 250 500; sleep 1; tap_exact "Location"; sleep 2; tap_text "Allow location"; sleep 8; s c01-gps-en; cap gps-en
check "C1 My location (en)" has_text "My location"
adb shell input swipe 160 150 160 500 400; adb shell input swipe 160 150 160 500 400; sleep 1; tap_exact "Language"; sleep 2; tap_text "العربية"; sleep 3; s c02-language-ar
navtap 3 ar; sleep 1; adb shell input swipe 160 450 160 250 500; sleep 1; s c02b-ar-settings-scrolled; cap gps-ar
check "C2 Arabic location label" has_text "موقعي الحالي"
check "C3 no English My location in Arabic" bash -c "! grep -q 'My location' /tmp/ui.xml"
navtap 0 ar; s c03-ar-prayer; cap ar-prayer
check "C4 Arabic prayer page" has_text "الفجر"
navtap 1 ar; s c04-ar-adhkar; cap ar-adhkar
navtap 2 ar; s c05-ar-quran; cap ar-quran
check "C5 Arabic Quran list" has_text "الفاتحة"
tap_text "الفاتحة"; sleep 3; s c06-ar-reader; cap ar-reader
back; sleep 1
check "C6 no crash" nocrash

echo "== U. upgrade from 0.3.13"
adb shell am force-stop $PKG; adb uninstall $PKG >/dev/null
adb install -r old.apk
adb shell am start -n $PKG/.MainActivity >/dev/null; sleep 4
skipob; s u01-old-home
adb logcat -c
adb install -r new.apk | tee -a "$SHOTS/results.txt"
adb shell am start -n $PKG/.MainActivity >/dev/null; sleep 4
s u02-upgraded-home; cap upgraded-home
check "U1 upgraded app alive" bash -c "adb shell pidof $PKG | grep -q ."
check "U2 no crash after upgrade" nocrash
adb logcat -d > "$SHOTS/logcat.txt"
