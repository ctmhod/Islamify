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

echo "== Prayer reminders sheet (API $(adb shell getprop ro.build.version.sdk | tr -d '\r'))"

fresh
skipob
gms

tap_exact "Settings"; sleep 2
tap_exact "Prayer time alerts"; sleep 2
s sheet-all
check "R1 sheet opens with master card" bash -c "dump; grep -q 'text=\"On\"' /tmp/ui.xml"
check "R2 selector label" has_text "Apply reminders to"
check "R3 selector options" bash -c "dump; grep -q 'All prayers' /tmp/ui.xml && grep -q 'Custom' /tmp/ui.xml"
check "R4 sound type options" bash -c "dump; grep -q 'Silent' /tmp/ui.xml && grep -q 'Voice' /tmp/ui.xml && grep -q 'Adhan' /tmp/ui.xml"
check "R5 muezzin card" has_text "Muezzin"
check "R6 extra voice section" has_text "Extra voice reminders"
check "R7 approach card" bash -c "dump; grep -q 'Prayer approaching' /tmp/ui.xml && grep -q 'Before the prayer time' /tmp/ui.xml && grep -q '15 min' /tmp/ui.xml"
check "R8 iqama card" bash -c "dump; grep -q 'Iqama' /tmp/ui.xml && grep -q 'After the adhan' /tmp/ui.xml && grep -q '20 min' /tmp/ui.xml"
check "R9 extras off by default" bash -c "! pref 'name=\"approach_on\"' && ! pref 'name=\"iqama_on\"'"

# approach toggle on, then change its minutes through the chip chooser
tap_desc "tgl_approach"; sleep 2
check "R10 approach toggle writes pref" pref 'name=\"approach_on\" value=\"true\"'
tap_exact "15 min"; sleep 2
s approach-chooser
tap_exact "25 min"; sleep 2
check "R11 approach minutes chip writes pref" pref 'name=\"approach_min\" value=\"25\"'
s sheet-all-after

# iqama toggle on
tap_desc "tgl_iqama"; sleep 2
check "R12 iqama toggle writes pref" pref 'name=\"iqama_on\" value=\"true\"'

# custom mode: compact list, then the per-prayer sheet
tap_exact "Custom"; sleep 2
s sheet-custom
check "R13 custom list shows five prayers" bash -c "dump; for p in Fajr Dhuhr Asr Maghrib Isha; do grep -q \"\\b$p\\b\" /tmp/ui.xml || exit 1; done"
check "R14 custom list has no controls" bash -c "dump; ! grep -q 'Extra voice reminders' /tmp/ui.xml"
tap_exact "Fajr"; sleep 2
s sheet-fajr
check "R15 per-prayer sheet title" has_text "Fajr reminder"
check "R16 per-prayer sheet has full controls" bash -c "dump; grep -q 'Muezzin' /tmp/ui.xml && grep -q 'Extra voice reminders' /tmp/ui.xml"
check "R17 fajr starts on the global values" has_text "25 min"
tap_desc "tgl_master_prayer"; sleep 2
check "R18 fajr master override writes pref" pref 'name=\"rem_on_p_fajr\" value=\"0\"'
tap_desc "tgl_master_prayer"; sleep 2
check "R19 fajr master back on writes 1" pref 'name=\"rem_on_p_fajr\" value=\"1\"'
tap_desc "tgl_iqama"; sleep 2
check "R20 fajr iqama override writes pref" pref 'name=\"iqama_on_p_fajr\" value=\"0\"'
back; sleep 1
back; sleep 1

# arabic spot check of the sheet
tap_exact "Settings"; sleep 1
tap_exact "Language"; sleep 2; tap_text "العربية"; sleep 3
dismiss() { for i in 1 2 3; do dump; if grep -q 'السماح بالموقع' /tmp/ui.xml; then back; sleep 1; else break; fi; done; }
dismiss
tap_exact "الإعدادات"; sleep 2
tap_exact "تنبيهات الصلاة"; sleep 2
s sheet-ar
check "R21 arabic sheet renders" bash -c "dump; grep -q 'تطبيق التنبيهات على' /tmp/ui.xml && grep -q 'جميع الصلوات' /tmp/ui.xml && grep -q 'مخصص' /tmp/ui.xml"
check "R22 arabic extra cards" bash -c "dump; grep -q 'تنبيهات صوتية إضافية' /tmp/ui.xml && grep -q 'اقتربت الصلاة' /tmp/ui.xml && grep -q 'قد قامت الصلاة' /tmp/ui.xml && grep -q 'قبل دخول الوقت' /tmp/ui.xml && grep -q 'بعد الأذان' /tmp/ui.xml"
tap_exact "مخصص"; sleep 2
s sheet-custom-ar
check "R23 arabic custom list" bash -c "dump; for p in الفجر الظهر العصر المغرب العشاء; do grep -q \"text=\\\"$p\\\"\" /tmp/ui.xml || exit 1; done"
tap_exact "الفجر"; sleep 2
s sheet-fajr-ar
check "R24 arabic per-prayer title" has_text "تنبيه الفجر"
back; sleep 1
back; sleep 1

check "R25 no crash" nocrash
echo "done"
