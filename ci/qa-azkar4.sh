#!/usr/bin/env bash
# Four azkar cards + four alert toggles QA (wake-up, morning, evening, sleep).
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
permback() { for k in 1 2 3; do dump; if grep -q "permission_allow_button\|send you notifications" /tmp/ui.xml; then tap_exact "Allow" || adb shell input tap 160 351; sleep 2; elif grep -q "Alarms &amp; reminders\|Alarms & reminders" /tmp/ui.xml; then back; sleep 2; else break; fi; done; }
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
echo "== Azkar x4 (API $(adb shell getprop ro.build.version.sdk | tr -d '\r'))"
adb install -r app/build/outputs/apk/debug/app-x86_64-debug.apk | tee -a "$SHOTS/results.txt"
adb shell pm grant com.ctmhod.islamify android.permission.POST_NOTIFICATIONS; adb shell dumpsys package com.ctmhod.islamify | grep POST_NOTIF | head -2
adb logcat -c
fresh
skipob
gms
tap_desc tab_adhkar; sleep 2
s cards-top
check "A1 wake-up card" has_text "Wake-up Adhkar"
check "A2 morning card" has_text "Morning Adhkar"
check "A3 evening card" has_text "Evening Adhkar"
check "A4 sleep card" has_texts "Sleep Adhkar"
s cards-bottom
tap_text "Sleep Adhkar"; sleep 2
check "A5 sleep reader opens" has_text "reader_back"
s reader-sleep
back; sleep 1
for i in 1 2 3 4; do adb shell input swipe $((SW/2)) $((SH/4)) $((SW/2)) $((SH*3/4)) >/dev/null; sleep 1; done
tap_text "Wake-up Adhkar"; sleep 2
check "A6 wake-up reader opens" has_text "reader_back"
s reader-wakeup
back; sleep 1
open_settings
tap_reminders_row "Adhkar alerts"; sleep 2
dump; if grep -q 'text="Off"' /tmp/ui.xml; then tap_desc tgl_master_adhkar; sleep 3; permback; fi
s sheet-top
check "A7 four toggles" xalls 'tgl_adhkar_wake_up' 'tgl_adhkar_morning' 'tgl_adhkar_evening' 'tgl_adhkar_sleep'
check "A8 time inside each toggle card" xalls 'time_adhkar_wake_up' 'time_adhkar_morning' 'time_adhkar_evening' 'time_adhkar_sleep'
check "A8b wake-up says Before Fajr" xalls "Before Fajr (automatic)"
sc_dn; s sheet-bottom
sc_top
tapds tgl_adhkar_wake_up; sleep 2; permback
check "A9 wake-up toggle off writes pref" pref 'name=\"rem_wake_up\" value=\"false\"'
check "A10 others untouched" bash -c '! adb shell run-as com.ctmhod.islamify cat /data/data/com.ctmhod.islamify/shared_prefs/islamify.xml | grep -q "rem_sleep\" value=\"false\|rem_morning\" value=\"false"'
s wakeup-off
tapds tgl_adhkar_wake_up; sleep 2; permback
check "A11 wake-up toggle back on" bash -c '! adb shell run-as com.ctmhod.islamify cat /data/data/com.ctmhod.islamify/shared_prefs/islamify.xml | grep -q "rem_wake_up\" value=\"false"'
adb logcat -d | grep IslamifySched | tail -12 | tee -a "$SHOTS/sched.txt"
check "A12 wake_up scheduled" bash -c 'grep -q "kind=wake_up next=[0-9]" '"$SHOTS"'/sched.txt'
check "A13 sleep scheduled" bash -c 'grep -q "kind=sleep next=[0-9]" '"$SHOTS"'/sched.txt'
# fire both alerts and look at the notification shade + channels
for k in wake_up sleep; do adb shell am broadcast -n $PKG/.ReminderReceiver --es kind $k --es extra "" >/dev/null 2>&1; sleep 2; done
adb shell dumpsys notification --noredact | grep -E "rma_(wake_up|sleep)_voice" | sort -u | tee -a "$SHOTS/channels.txt"
check "A14 wake-up channel" bash -c 'grep -q rma_wake_up_voice '"$SHOTS"'/channels.txt'
check "A15 sleep channel" bash -c 'grep -q rma_sleep_voice '"$SHOTS"'/channels.txt'
adb shell cmd statusbar expand-notifications; sleep 2; s shade
adb shell cmd statusbar collapse
# Arabic pass: same screens with the app language set to Arabic
adb root >/dev/null 2>&1 || true; sleep 2; adb wait-for-device
eval "$(python3 ci/prayertimes.py 30.0444 31.2357 Africa/Cairo)"
printf "%s\n" "<?xml version='1.0' encoding='utf-8' standalone='yes' ?>" "<map>" \
  "    <boolean name=\"onboarded\" value=\"true\" />" "    <string name=\"city_name\">Cairo</string>" \
  "    <long name=\"city_lat\" value=\"$CITY_LAT_BITS\" />" "    <long name=\"city_lon\" value=\"$CITY_LON_BITS\" />" \
  "    <string name=\"city_tz\">Africa/Cairo</string>" "    <string name=\"city_method\">EGY</string>" \
  "    <string name=\"lang\">ar</string>" "</map>" > /tmp/prefs.xml
adb shell am force-stop $PKG
adb shell "mkdir -p /data/data/$PKG/shared_prefs"
adb push /tmp/prefs.xml /data/data/$PKG/shared_prefs/islamify.xml >/dev/null
AUID=$(adb shell stat -c '%u' /data/data/$PKG | tr -d '\r')
adb shell "chown $AUID.$AUID /data/data/$PKG/shared_prefs/islamify.xml; chmod 660 /data/data/$PKG/shared_prefs/islamify.xml"
adb shell am start -n $PKG/.MainActivity >/dev/null; sleep 6
tap_desc tab_adhkar; sleep 2
s ar-cards-top
check "AR1 cards in Arabic" xall 'أذكار الاستيقاظ' 'أذكار الصباح' 'أذكار المساء'
check "AR2 sleep card in Arabic" has_texts 'أذكار النوم'
s ar-cards-bottom
open_settings
tap_reminders_row "تنبيهات الأذكار"; sleep 2
s ar-sheet-top
check "AR3 four toggles in Arabic sheet" xalls 'tgl_adhkar_wake_up' 'tgl_adhkar_sleep'
check "AR4b wake-up says before Fajr" xalls "قبل الفجر (تلقائي)"
check "AR4 time rows Arabic" xalls 'time_adhkar_wake_up' 'time_adhkar_sleep'
s ar-sheet-bottom
check "no crash overall" nocrash
! grep -q '^FAIL' "$SHOTS/results.txt"
