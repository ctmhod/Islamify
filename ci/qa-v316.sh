#!/usr/bin/env bash
# v0.3.16 QA on API 29: batch III (prayer-only suggestion card, greeting+Hijri on prayer page,
# no Quran banner, clock format, alert sheets, new morning dhikr, no scrollbars, new tab icons,
# prayer chip, dark reading mode) + full regression + upgrade from 0.3.15.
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
# tap_end_of "label" r|l: tap just inside the icon button sitting past the end/start edge of the
# LAST matching node's bounds (last = topmost window, e.g. a sheet above the page).
tap_end_of() {
  dump
  c=$(python3 - "$1" "$2" <<'PY'
import re,sys
x=open('/tmp/ui.xml',encoding='utf-8',errors='ignore').read()
hit=None
for m in re.finditer(r'<node[^>]*?text="([^"]*)"[^>]*?bounds="\[(\d+),(\d+)\]\[(\d+),(\d+)\]"',x):
    if sys.argv[1] in m.group(1): hit=m
if hit is not None:
    x1,y1,x2,y2=map(int,hit.group(2,3,4,5))
    print((x2+22) if sys.argv[2]=='r' else (x1-22), (y1+y2)//2)
PY
)
  if [ -n "$c" ]; then adb shell input tap $c; echo "tapped end-of '$1' at $c"; return 0; fi
  echo "NOT FOUND end-of '$1'"; return 1
}
has_text() { dump; grep -q "$1" /tmp/ui.xml; }
scroll_find() { for i in 1 2 3 4 5; do has_text "$1" && return 0; adb shell input swipe $(( SW/2 )) $(( SH*75/100 )) $(( SW/2 )) $(( SH*25/100 )) 250; sleep 1; done; for i in 1 2 3 4 5 6 7 8 9 10; do has_text "$1" && return 0; adb shell input swipe $(( SW/2 )) $(( SH*25/100 )) $(( SW/2 )) $(( SH*75/100 )) 250; sleep 1; done; return 1; }
scroll_top() { for i in 1 2 3 4 5 6; do adb shell input swipe $(( SW/2 )) $(( SH*25/100 )) $(( SW/2 )) $(( SH*75/100 )) 250; sleep 0.5; done; sleep 1; }
check() { if "${@:2}"; then echo "PASS $1" | tee -a "$SHOTS/results.txt"; else echo "FAIL $1" | tee -a "$SHOTS/results.txt"; fi; }
s() { N=$((N+1)); shot "d$(printf '%02d' $N)-$1.png"; }
back() { adb shell input keyevent 4; sleep 1; }
fresh() { adb shell am force-stop $PKG; adb shell pm clear $PKG >/dev/null; adb shell am start -n $PKG/.MainActivity >/dev/null; sleep 4; }
skipob() { tap_text "Continue"; sleep 1; tap_text "Skip"; sleep 1; tap_text "Skip"; sleep 1; tap_text "Start"; sleep 3; }
nocrash() { ! adb logcat -d | grep -q 'FATAL EXCEPTION'; }
pref() { adb shell run-as $PKG cat /data/data/$PKG/shared_prefs/islamify.xml 2>/dev/null | grep -q "$1"; }
# dismiss a Google sign-in interstitial if the GMS setup wizard pops one, then bring the app back
gms() {
  dump
  if grep -q 'NO THANKS' /tmp/ui.xml; then tap_text "NO THANKS"; sleep 2; fi
  dump
  if grep -q 'Sign in - Google Accounts' /tmp/ui.xml; then back; sleep 1; back; sleep 1; fi
  adb shell am start -n $PKG/.MainActivity >/dev/null; sleep 3
}
ui_texts() { dump; python3 - <<'PY'
import re
x=open('/tmp/ui.xml',encoding='utf-8',errors='ignore').read()
print(' | '.join(t for t in re.findall(r'text="([^"]+)"',x)))
PY
}
cap() { echo "UI[$1]: $(ui_texts)" | tee -a "$SHOTS/results.txt"; }
sug() { dump; grep -qE "Get ready|It is time|on.t forget|Read the|Time for your|Time to read" /tmp/ui.xml; }

adb wait-for-device
adb shell input keyevent 82 || true
adb shell settings put global device_provisioned 1 || true
adb shell settings put secure user_setup_complete 1 || true
echo "API $(adb shell getprop ro.build.version.sdk)" | tee -a "$SHOTS/results.txt"
adb install -r new.apk
adb logcat -c
SZ=$(adb shell wm size | grep -o '[0-9]*x[0-9]*' | tail -1); SW=${SZ%x*}; SH=${SZ#*x}
navtap() { local i=$1; [ "$2" = "ar" ] && i=$((3-i)); adb shell input tap $(( SW*(2*i+1)/8 )) $(( SH*94/100 )); sleep 2; }

echo "== A. English: prayer header (greeting+Hijri+card), chip, pages without card"
fresh; skipob; sleep 2; s a01-prayer; cap prayer
check "A1 greeting on prayer page" has_text "Peace be upon you"
check "A2 hijri date on prayer page" has_text "144"
check "A3 suggestion card on prayer page" sug
check "A4 five prayers" has_text "Fajr"
check "A5 chip has no Next" bash -c "! grep -q 'Next, in' /tmp/ui.xml"
check "A6 chip has in-duration" bash -c "grep -qE 'in [0-9]' /tmp/ui.xml"
check "A7 chip not clipped (m visible)" bash -c "grep -qE 'in [0-9]+h [0-9]+m|in [0-9]+ min' /tmp/ui.xml"
navtap 1 en; s a02-adhkar; cap adhkar
check "A8 no greeting on adhkar" bash -c "! grep -q 'Peace be upon you' /tmp/ui.xml"
check "A9 no suggestion card on adhkar" bash -c "! grep -qE 'Get ready|It is time|on.t forget|Read the|Time for your|Time to read' /tmp/ui.xml"
check "A10 adhkar sections" has_text "Morning Adhkar"
navtap 2 en; sleep 1; s a03-quran; cap quran
check "A11 no suggestion card on quran" bash -c "! grep -qE 'Get ready|It is time|on.t forget|Read the|Time for your|Time to read' /tmp/ui.xml"
check "A12 quran list" has_text "Faatiha"

echo "== B. Quran reader: no banner, dark toggle"
tap_text "Al-Faatiha"; sleep 3; s b01-reader; cap reader
check "B1 reader header title" has_text "Al-Faatiha"
check "B2 banner removed" bash -c "! grep -q 'سورة' /tmp/ui.xml"
adb shell input swipe $(( SW/2 )) $(( SH*70/100 )) $(( SW/2 )) $(( SH*25/100 )) 400; sleep 1
adb shell input swipe $(( SW/2 )) $(( SH*25/100 )) $(( SW/2 )) $(( SH*70/100 )) 400; sleep 1
MODEX=$(( SW - 38*SW/320 )); MODEY=$(( SH*9/100 ))
adb shell input tap $MODEX $MODEY; sleep 2; s b02-reader-dark; cap reader-dark
check "B3 reader dark pref" pref 'read_dark" value="true"'
adb shell input tap $MODEX $MODEY; sleep 2; s b03-reader-light
check "B4 reader light again" pref 'read_dark" value="false"'
back; sleep 1

echo "== C. Adhkar reader: 24 morning cards, counting, dark card"
navtap 1 en; tap_text "Morning Adhkar"; sleep 3; s c01-card1; cap card1
check "C1 index 1 of 24" has_text "1 / 24"
adb shell input tap $(( SW/2 )) $(( SH*45/100 )); sleep 1; s c02-counted
back; sleep 1; s c03-section; cap section
check "C2 section shows 1 of 24 done" has_text "1 of 24 done"
tap_text "Morning Adhkar"; sleep 2
tap_end_of "Tap the card to count" r; sleep 2; s c04-card-dark
check "C3 card dark pref" pref 'read_dark" value="true"'
for i in $(seq 1 30); do
  if has_text "24 / 24"; then break; fi
  if grep -q "Start again" /tmp/ui.xml; then break; fi
  adb shell input swipe $(( SW/2 )) $(( SH*70/100 )) $(( SW/2 )) $(( SH*30/100 )) 250; sleep 0.7
done
s c05-card-last; cap last
check "C4 last card 24 of 24" has_text "24 / 24"
check "C5 new dhikr present" has_text "نَافِعًا"
tap_end_of "Tap the card to count" r; sleep 2; s c06-card-light
check "C6 card light again" pref 'read_dark" value="false"'
back; sleep 1

echo "== D. Settings: alert sheets, wird time, clock format"
navtap 3 en; s d01-settings; cap settings
scroll_find "Prayer time alerts"; s d02-settings-reminders; cap reminders
check "D1 three alert cards" bash -c "grep -q 'Adhkar alerts' /tmp/ui.xml && grep -q 'Quran alerts' /tmp/ui.xml && grep -q 'Prayer time alerts' /tmp/ui.xml"
check "D2 wird row not on page" bash -c "! grep -q 'Daily Quran time' /tmp/ui.xml"
check "D3 clock format row" has_text "Clock format"
tap_text "Quran alerts"; sleep 2; s d03-alert-sheet; cap alert-sheet
check "D4 sheet has wird time row" has_text "Daily Quran time"
tap_text "Daily Quran time"; sleep 2; s d04-wird-picker; cap picker
check "D5 picker opened" has_text "Daily Quran time"
scroll_find "9:30 PM"; tap_text "9:30 PM"; sleep 1; s d05-wird-set
check "D6 wird label updated" has_text "9:30 PM"
check "D7 wird pref saved" pref 'quran_min" value="1290"'
if dump && grep -q 'text="On"' /tmp/ui.xml; then INIT=On; else INIT=Off; fi
if [ "$INIT" = On ]; then NEW=Off; else NEW=On; fi
tap_end_of "$INIT" r; sleep 1; s d06-alert-flipped
check "D8 sheet toggle flips" bash -c "dump; grep -q 'text=\"$NEW\"' /tmp/ui.xml"
tap_end_of "$NEW" r; sleep 1
check "D9 sheet toggle back" bash -c "dump; grep -q 'text=\"$INIT\"' /tmp/ui.xml"
back; sleep 1
tap_text "Clock format"; sleep 2; s d07-clock-sheet
tap_text "24-hour"; sleep 1; s d08-clock-24
check "D12 clock row shows 24-hour" has_text "24-hour"
check "D13 clock pref saved" pref 'hour24" value="true"'
gms; navtap 0 en; s d09-prayer-24h; cap prayer24
check "D14 no AM/PM in 24h" bash -c "! grep -qE 'text=\"[^\"]*(AM|PM)' /tmp/ui.xml"
navtap 3 en; scroll_find "Clock format"; tap_text "Clock format"; sleep 2; tap_text "12-hour"; sleep 1
gms; navtap 0 en; s d10-prayer-12h
check "D15 12h shows AM or PM" bash -c "dump; grep -qE 'text=\"[^\"]*(AM|PM)' /tmp/ui.xml"

echo "== E. Dev-mode error log row at end of About"
adb shell settings put global development_settings_enabled 1
gms
navtap 3 en; scroll_find "Error log"; s e01-settings-dev
check "E1 error log row visible" has_text "Error log"
tap_text "Error log"; sleep 2; s e02-errorlog-sheet
check "E2 error log sheet opens" bash -c "dump; grep -qE 'No errors recorded|Error log' /tmp/ui.xml"
back; sleep 1
adb shell settings put global development_settings_enabled 0

echo "== F. Arabic regression"
gms
navtap 3 en; scroll_top; s f00-settings-top
tap_exact "Language"; sleep 2; tap_text "العربية"; sleep 3
navtap 0 ar; s f01-ar-prayer; cap ar-prayer
check "F1 arabic greeting" has_text "السلام عليكم"
check "F2 arabic prayer page" has_text "الفجر"
check "F3 arabic suggestion card" bash -c "grep -qE 'تجهز|حان|لا تنسى|قم بقراءة|الكهف|ورد' /tmp/ui.xml"
navtap 1 ar; s f02-ar-adhkar
check "F4 arabic adhkar" has_text "أذكار الصباح"
navtap 2 ar; s f03-ar-quran
check "F5 arabic quran list" has_text "الفاتحة"
tap_text "الفاتحة"; sleep 3; s f04-ar-reader; cap ar-reader
check "F6 arabic reader title" has_text "الفاتحة"
back; sleep 1
check "F7 no crash" nocrash

echo "== U. upgrade from 0.3.15"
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
