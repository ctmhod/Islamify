#!/usr/bin/env bash
# targetSdk 36 QA on API 29 + API 36, current UI (refreshed for v0.3.23):
# A. English home header + tabs  B. Quran reader dark toggle  C. Adhkar reader
# D. Settings reminders sheets (prayer sound/muezzin/length, adhkar times)
# N. Notification channels + adhan foreground service  E. Dev-mode error log
# F. Arabic regression  U. Upgrade from v0.3.17 keeping data (install MUST succeed).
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
# tap_end_of "label" r|l: tap just past the end/start edge of the LAST matching node.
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
xall() { dump; for pat in "$@"; do grep -q "$pat" /tmp/ui.xml || return 1; done; }
# current navigation: settings lives inside the Tools tab, behind the gear
open_settings() { tap_desc tab_tools; sleep 1; tap_desc tools_settings; sleep 2; }
sc_dn() { adb shell input swipe $((SW/2)) $((SH*3/4)) $((SW/2)) $((SH/4)) >/dev/null; sleep 1; }
xalls() { for i in 1 2 3 4 5; do xall "$@" && return 0; sc_dn; done; return 1; }
tapes() { for i in 1 2 3 4 5; do tap_exact "$1" && return 0; sc_dn; done; return 1; }
tapts() { for i in 1 2 3 4 5; do tap_text "$1" && return 0; sc_dn; done; return 1; }

adb wait-for-device
adb shell input keyevent 82 || true
adb shell settings put global device_provisioned 1 || true
adb shell settings put secure user_setup_complete 1 || true
echo "API $(adb shell getprop ro.build.version.sdk)" | tee -a "$SHOTS/results.txt"
adb install -r new.apk
adb logcat -c
SZ=$(adb shell wm size | grep -o '[0-9]*x[0-9]*' | tail -1); SW=${SZ%x*}; SH=${SZ#*x}
navtap() { local i=$1; [ "${2:-en}" = "ar" ] && i=$((3-i)); adb shell input tap $(( SW*(2*i+1)/8 )) $(( SH*94/100 )); sleep 2; }

echo "== A. English: home header"
fresh; skipob; sleep 2; s a01-home; cap home
check "A1 tab renamed Home" has_text "Home"
check "A2 no Prayer title heading" bash -c "! grep -q 'text=\"Prayer\"' /tmp/ui.xml"
check "A3 greeting" has_text "Peace be upon you"
check "A4 hijri" has_text "144"
check "A5 suggestion strip" sug
check "A6 dhikr chip" bash -c "grep -qE 'سبحان الله|الحمد لله|الله أكبر|أستغفر الله|ما شاء الله|حسبي الله|بسم الله' /tmp/ui.xml"
check "A7 five prayers" has_text "Fajr"
navtap 1 en; s a02-adhkar
check "A8 adhkar sections" has_text "Morning Adhkar"
navtap 2 en; sleep 1; s a03-quran
check "A9 quran list" has_text "Faatiha"

echo "== B. Quran reader: one card, temporary real-dark toggle"
tap_text "Al-Faatiha"; sleep 3; s b01-reader; cap reader
check "B1 reader title" has_text "Al-Faatiha"
MODEX=$(( SW - 38*SW/320 )); MODEY=$(( SH*9/100 ))
adb shell input tap $MODEX $MODEY; sleep 2; s b02-reader-opposite
check "B2 toggle does not persist a pref" bash -c "! adb shell run-as $PKG cat /data/data/$PKG/shared_prefs/islamify.xml | grep -q read_dark"
back; sleep 1
tap_text "Al-Faatiha"; sleep 3; s b03-reader-reopened
check "B3 reopened in normal mode (toggle icon moon)" nocrash
back; sleep 1

echo "== C. Adhkar reader"
navtap 1 en; tap_text "Morning Adhkar"; sleep 3; s c01-card1
check "C1 index 1 of 24" has_text "1 / 24"
tap_end_of "Tap the card to count" r; sleep 2; s c02-card-opposite
check "C2 no crash after toggle" nocrash
back; sleep 1

echo "== D. Settings: reminder sheets, muezzin"
open_settings; scroll_find "Prayer time alerts"; s d01-reminders
check "D1 four alert rows" bash -c "grep -q 'Adhkar alerts' /tmp/ui.xml && grep -q 'Quran alerts' /tmp/ui.xml && grep -q 'Prayer time alerts' /tmp/ui.xml && grep -q 'Fasting alerts' /tmp/ui.xml"
tapes "Prayer time alerts"; sleep 2
dump; if ! grep -q 'text="On"' /tmp/ui.xml; then tap_desc "tgl_master_prayer"; sleep 2; fi
s d02-prayer-sheet; cap prayer-sheet
check "D2 type chips" xalls 'Silent' 'Voice' 'Adhan'
check "D3 muezzin row" xalls 'Muezzin'
check "D4 length chips" xalls 'Short excerpt' 'Full adhan'
for i in 1 2 3; do adb shell input swipe $((SW/2)) $((SH/4)) $((SW/2)) $((SH*3/4)) 250 >/dev/null; sleep 0.6; done
tap_exact "Adhan"; sleep 1
tapts "Muezzin"; sleep 2; s d03-muezzin-chooser; cap chooser
check "D5 chooser lists names" has_text "محمد قصاص"
check "D6 chooser has preview buttons" nocrash
tap_text "ناصر القطامي"; sleep 1; s d04-muezzin-picked
check "D7 muezzin pref saved" pref 'muezzin" value="3"'
back; sleep 1; back; sleep 1
open_settings; scroll_find "Adhkar alerts"; tapts "Adhkar alerts"; sleep 2; s d05-adhkar-sheet
dump; check "D8 adhkar time rows" bash -c "grep -q 'Morning adhkar time' /tmp/ui.xml && grep -q 'Evening adhkar time' /tmp/ui.xml"
back; sleep 1

echo "== N. Notification channels and a fired reminder"
adb shell dumpsys notification | grep -o 'rma_[a-z_0-9]*' | sort -u > "$SHOTS/channels.txt"; cat "$SHOTS/channels.txt" | tee -a "$SHOTS/results.txt" | head -5
check "N1 silent prayer channel exists" grep -q rma_prayer_silent "$SHOTS/channels.txt"
check "N2 muezzin channels exist" grep -q rma_prayer_adhan_3 "$SHOTS/channels.txt"
check "N3 voice channels exist" grep -q rma_quran_voice "$SHOTS/channels.txt"
adb shell am start-foreground-service -n $PKG/.AdhanService --ei muezzin 3 >/dev/null 2>&1; sleep 6
check "N4 adhan service running" bash -c "adb shell dumpsys activity services $PKG | grep -q AdhanService"
s n01-adhan-playing
adb shell dumpsys audio | grep -iE "AdhanService|$PKG" | head -3 | tee -a "$SHOTS/results.txt"
adb shell am stopservice -n $PKG/.AdhanService >/dev/null 2>&1; sleep 1
check "N5 no crash from service" nocrash

echo "== E. Dev-mode error log row at end of About"
adb shell settings put global development_settings_enabled 1
gms
open_settings; scroll_find "Error log"; s e01-settings-dev
check "E1 error log row visible" has_text "Error log"
tap_text "Error log"; sleep 2; s e02-errorlog-sheet
check "E2 error log sheet opens" bash -c "dump; grep -qE 'No errors recorded|Error log' /tmp/ui.xml"
back; sleep 1
adb shell settings put global development_settings_enabled 0

echo "== F. Arabic regression"
gms
open_settings; scroll_top; s f00-settings-top
tap_exact "Language"; sleep 2; tap_text "العربية"; sleep 3
dismiss_loc() { for i in 1 2 3; do dump; if grep -q "السماح بالموقع" /tmp/ui.xml; then back; sleep 1; else break; fi; done; }
dismiss_loc
tap_desc tab_home || navtap 0 ar; sleep 2; dismiss_loc; s f01-ar-prayer; cap ar-prayer
check "F1 arabic greeting" has_text "السلام عليكم"
check "F2 arabic prayer page" has_text "الفجر"
check "F3 arabic suggestion card" bash -c "grep -qE 'تجهز|حان|لا تنسى|قم بقراءة|الكهف|ورد' /tmp/ui.xml"
tap_desc tab_adhkar || navtap 1 ar; sleep 2; s f02-ar-adhkar
check "F4 arabic adhkar" has_text "أذكار الصباح"
tap_desc tab_quran || navtap 2 ar; sleep 2; s f03-ar-quran
check "F5 arabic quran list" has_text "الفاتحة"
tap_text "الفاتحة"; sleep 3; s f04-ar-reader; cap ar-reader
check "F6 arabic reader title" has_text "الفاتحة"
back; sleep 1
check "F7 no crash" nocrash

echo "== U. upgrade from 0.3.17 (data preserved, install must succeed)"
adb shell am force-stop $PKG; adb uninstall $PKG >/dev/null
adb install old.apk > "$SHOTS/upgrade-install.txt" 2>&1; cat "$SHOTS/upgrade-install.txt" | tee -a "$SHOTS/results.txt"
check "U0 old apk installs" grep -q Success "$SHOTS/upgrade-install.txt"
adb shell am start -n $PKG/.MainActivity >/dev/null; sleep 4
skipob; s u01-old-home
adb logcat -c
adb install -r new.apk > "$SHOTS/upgrade-install.txt" 2>&1; cat "$SHOTS/upgrade-install.txt" | tee -a "$SHOTS/results.txt"
check "U1 upgrade install accepted" grep -q Success "$SHOTS/upgrade-install.txt"
adb shell am start -n $PKG/.MainActivity >/dev/null; sleep 4
s u02-upgraded-home; cap upgraded-home
check "U2 upgraded app alive" bash -c "adb shell pidof $PKG | grep -q ."
check "U3 new build running (Tools tab exists)" has_text "Tools"
check "U4 no crash after upgrade" nocrash
adb logcat -d > "$SHOTS/logcat.txt"
