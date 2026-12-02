#!/usr/bin/env bash
# Fasting QA (API 29 and API 36): the next-fast hero and Ramadan row follow the
# Hijri calendar (Umm al-Qura) instead of the Gregorian day-of-month, and the
# fasting reminder toggles in Settings schedule an evening-before alarm.
# Deterministic: the debug build accepts --es fs_debug_hijri 1448-1-12 which makes
# the app render and schedule as if today were that Hijri date.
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
has_re() { dump; grep -Eq "$1" /tmp/ui.xml; }
has_texts() { for i in 1 2 3 4 5; do has_text "$1" && return 0; sc_dn; done; return 1; }
hasnt() { dump; ! grep -q "$1" /tmp/ui.xml; }
check() { if "${@:2}"; then echo "PASS $1" | tee -a "$SHOTS/results.txt"; else echo "FAIL $1" | tee -a "$SHOTS/results.txt"; fi; }
s() { N=$((N+1)); shot "d$(printf '%02d' $N)-$1.png"; }
back() { adb shell input keyevent 4; sleep 1; }
SW=$(adb shell wm size | awk -F'[x ]' '{print $3}'); SH=$(adb shell wm size | awk -F'[x ]' '{print $4}')
sc_dn() { adb shell input swipe $((SW/2)) $((SH*3/4)) $((SW/2)) $((SH/4)) >/dev/null; sleep 1; }
open_settings() { tap_desc tab_tools; sleep 1; tap_desc tools_settings; sleep 2; }
nocrash() { ! adb logcat -d | grep -q 'FATAL EXCEPTION'; }
pref() { adb shell run-as $PKG cat /data/data/$PKG/shared_prefs/islamify.xml 2>/dev/null | grep -q "$1"; }
prefnot() { ! pref "$1"; }

# relaunch with a fixed Hijri date and open the fasting page
case_at() {
  adb shell am force-stop $PKG
  adb shell am start -n $PKG/.MainActivity --es fs_debug_hijri "$1" >/dev/null; sleep 4
  tap_desc tab_tools; sleep 1
  tap_row "Fasting tracker"; sleep 2
}
gms() {
  dump
  if grep -q 'NO THANKS' /tmp/ui.xml; then tap_text "NO THANKS"; sleep 2; fi
  adb shell am start -n $PKG/.MainActivity >/dev/null; sleep 3
}

echo "== Fasting QA (API $(adb shell getprop ro.build.version.sdk | tr -d '\r'))"
adb install -r app/build/outputs/apk/debug/app-universal-debug.apk | tee -a "$SHOTS/results.txt"

adb shell am force-stop $PKG; adb shell pm clear $PKG >/dev/null
adb shell am start -n $PKG/.MainActivity >/dev/null; sleep 4
tap_text "Continue"; sleep 1; tap_text "Skip"; sleep 1; tap_text "Skip"; sleep 1; tap_text "Start"; sleep 3
gms

# C1: out of Ramadan, white days start tomorrow (12 Muharram)
case_at "1448-1-12"
s out-ramadan
check "F1 hero shows next fast" has_text "Next fast"
check "F2 ramadan row counts down" has_texts "days left"
check "F3 white days line" has_text "The white days"

# C2/C3: white day boundaries 13 and 15 (today is a white day)
case_at "1448-1-13"
s white-13
check "F4 white day 13 in hero" has_text "The white days"
case_at "1448-1-15"
s white-15
check "F5 white day 15 in hero" has_text "The white days"

# C4: right after the white days, next ones are next month (~4 weeks out)
case_at "1448-1-16"
s after-white
check "F6 white days weeks away" has_re 'in 2[0-9] days' 

# C5: month rollover, late Muharram -> white days of Safar
case_at "1448-1-28"
s rollover
check "F7 rollover white days" has_re 'in 1[0-9] days'
check "F8 rollover still out of ramadan" has_texts "days left"

# C6: inside Ramadan, day 12
case_at "1448-9-12"
s ramadan-12
check "F9 ramadan state day 12" has_text "Day 12 of Ramadan"
check "F10 no countdown in ramadan" hasnt "days left"

# C7: a white day inside Ramadan stays the Ramadan state
case_at "1448-9-13"
s ramadan-13
check "F11 ramadan state day 13" has_text "Day 13 of Ramadan"
check "F12 no white-days-today in ramadan" hasnt "The white days today"
check "F13 hijri header shows the date" has_text "1448"

# settings wiring: the fasting sheet has both toggles and they write prefs
# (hardware back would exit the app from a sub-page; use the in-page back arrow)
case_at "1448-1-12"
tap_desc tools_back; sleep 1
open_settings
tap_row "Fasting alerts"; sleep 2
s fast-sheet
check "F14 sheet has mon/thu toggle" has_text "Mondays and Thursdays"
check "F15 sheet has white days toggle" has_text "The white days"
# onboarding was skipped, so all reminder kinds are off; enable the fasting master
# (the per-category toggles alone do not schedule anything)
if ! pref 'name="rem_fast" value="true"'; then tap_desc tgl_master_fast; sleep 2; fi
check "F15b fasting master on" pref 'name="rem_fast" value="true"'
tap_desc tgl_fast_monthu; sleep 2
check "F16 mon/thu toggle writes pref" pref 'name="fast_monthu" value="false"'
tap_desc tgl_fast_monthu; sleep 2
check "F17 mon/thu toggle back on" pref 'name="fast_monthu" value="true"'
tap_desc tgl_fast_white; sleep 2
check "F18 white toggle writes pref" pref 'name="fast_white" value="false"'
tap_desc tgl_fast_white; sleep 2
check "F19 white toggle back on" pref 'name="fast_white" value="true"'
check "F25 sheet has ramadan toggle" has_text "Ramadan"
tap_desc tgl_fast_ramadan; sleep 2
check "F26 ramadan toggle writes pref" pref 'name="fast_ramadan" value="false"'
tap_desc tgl_fast_ramadan; sleep 2
check "F27 ramadan toggle back on" pref 'name="fast_ramadan" value="true"'

adb shell run-as $PKG cat /data/data/$PKG/shared_prefs/islamify.xml > "$SHOTS/prefs.xml" 2>/dev/null
adb shell run-as $PKG cat files/error.log > "$SHOTS/error.log" 2>/dev/null
# evening-before scheduling: 12 Muharram -> the white day on the 13th is announced the evening before
check "F20 fires for the 13th" pref 'name="dbg_fast_day">1448-1-13<'
check "F21 fire is the evening before" pref 'name="dbg_fast_eve_ok">1<'

# with white days off, the next fast is a Monday/Thursday
tap_desc tgl_fast_white; sleep 2
check "F22 monthu-only picks a weekday" pref 'name="dbg_fast_cat">monthu<'
check "F23 monthu fire is the evening before" pref 'name="dbg_fast_eve_ok">1<'
tap_desc tgl_fast_white; sleep 2
back; sleep 1

# ramadan switch on: inside Ramadan the evening-before reminder fires for the next day
case_at "1448-9-12"
check "F28 fires inside ramadan (for the 13th)" pref 'name="dbg_fast_day">1448-9-13<'
check "F29 ramadan fire is the evening before" pref 'name="dbg_fast_eve_ok">1<'
check "F30 category is ramadan" pref 'name="dbg_fast_cat">ramadan<'
# ramadan switch off: ramadan days are skipped, the next fire is a weekday/white day after the month
tap_desc tools_back; sleep 1
open_settings
tap_row "Fasting alerts"; sleep 2
tap_desc tgl_fast_ramadan; sleep 2
check "F31 ramadan off writes pref" pref 'name="fast_ramadan" value="false"'
back; sleep 1
case_at "1448-9-20"
check "F32 no ramadan fire when the switch is off" prefnot 'name="dbg_fast_cat">ramadan<'
tap_desc tools_back; sleep 1
open_settings
tap_row "Fasting alerts"; sleep 2
tap_desc tgl_fast_ramadan; sleep 2
back; sleep 1

# leave no debug state behind
adb shell am force-stop $PKG
adb shell am start -n $PKG/.MainActivity --es fs_debug_hijri off >/dev/null; sleep 3

check "F24 no crash" nocrash
echo "done"
! grep -q '^FAIL' "$SHOTS/results.txt"
