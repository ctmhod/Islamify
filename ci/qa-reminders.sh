#!/usr/bin/env bash
# Prayer reminders sheet QA (runs on API 29 and API 36): the all-prayers/custom
# selector, the two extra voice reminders (approach/iqama) with their switches
# and minute chips, and the per-prayer sheets writing overrides that fall back
# to the global settings until touched.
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

echo "== Prayer reminders sheet (API $(adb shell getprop ro.build.version.sdk | tr -d '\r'))"
adb install -r app/build/outputs/apk/debug/app-universal-debug.apk | tee -a "$SHOTS/results.txt"

fresh
skipob
gms

open_settings
tap_reminders_row; sleep 2
dump; if ! grep -q 'text="On"' /tmp/ui.xml; then tap_desc "tgl_master_prayer"; sleep 2; fi
s sheet-all
check "R1 sheet opens with master card" xall 'text="On"'
check "R2 selector label" has_text "Apply reminders to"
check "R3 selector options" xall 'All prayers' 'Custom'
check "R4 sound type options" xall 'Silent' 'Voice' 'Adhan'
check "R5 muezzin card" has_texts "Muezzin"
check "R6 extra voice section" has_texts "Extra voice reminders"
check "R7 approach card" xalls 'Prayer approaching' 'Before the prayer time' '15 min'
check "R8 iqama card" xalls 'Iqama' 'After the adhan' '20 min'
check "R9 extras off by default" extras_off

# approach toggle on, then change its minutes through the chip chooser
tapds "tgl_approach"; sleep 2
check "R10 approach toggle writes pref" pref 'name=\"approach_on\" value=\"true\"'
tapes "15 min"; sleep 2
s approach-chooser
tapes "25 min"; sleep 2
check "R11 approach minutes chip writes pref" pref 'name=\"approach_min\" value=\"25\"'
s sheet-all-after

# iqama toggle on
tapds "tgl_iqama"; sleep 2
check "R12 iqama toggle writes pref" pref 'name=\"iqama_on\" value=\"true\"'

# custom mode: compact list, then the per-prayer sheet
sc_top
tap_exact "Custom"; sleep 2
s sheet-custom
check "R13 custom list shows five prayers" xprayerss Fajr Dhuhr Asr Maghrib Isha
check "R14 custom list has no controls" xnots 'Extra voice reminders'
sc_top
tap_exact "Fajr"; sleep 2
s sheet-fajr
check "R15 per-prayer sheet title" has_text "Fajr reminder"
check "R16 per-prayer sheet has full controls" xalls 'Muezzin' 'Extra voice reminders'
check "R17 fajr starts on the global values" has_texts "25 min"
sc_top
tap_desc "tgl_master_prayer"; sleep 2
check "R18 fajr master override writes pref" pref 'name=\"rem_on_p_fajr\" value=\"0\"'
tap_desc "tgl_master_prayer"; sleep 2
check "R19 fajr master back on writes 1" pref 'name=\"rem_on_p_fajr\" value=\"1\"'
tapds "tgl_iqama"; sleep 2
check "R20 fajr iqama override writes pref" pref 'name=\"iqama_on_p_fajr\" value=\"0\"'
back; sleep 1
back; sleep 1

# arabic spot check of the sheet
open_settings
tap_exact "Language"; sleep 2; tap_text "العربية"; sleep 3
dismiss() { for i in 1 2 3; do dump; if grep -q 'السماح بالموقع' /tmp/ui.xml; then back; sleep 1; else break; fi; done; }
dismiss
open_settings
tap_reminders_row "تنبيهات الصلاة"; sleep 2
s sheet-ar
check "R21 arabic sheet renders" xall 'تطبيق التنبيهات على' 'جميع الصلوات' 'مخصص'
tap_exact "جميع الصلوات"; sleep 2
check "R22 arabic extra cards" xalls 'تنبيهات صوتية إضافية' 'اقتربت الصلاة' 'قد قامت الصلاة' 'قبل دخول الوقت' 'بعد الأذان'
sc_top
tap_exact "مخصص"; sleep 2
s sheet-custom-ar
check "R23 arabic custom list" xprayerss الفجر الظهر العصر المغرب العشاء
sc_top
tap_exact "الفجر"; sleep 2
s sheet-fajr-ar
check "R24 arabic per-prayer title" has_text "تنبيه الفجر"
back; sleep 1
back; sleep 1

check "R25 no crash" nocrash
echo "done"
! grep -q '^FAIL' "$SHOTS/results.txt"
