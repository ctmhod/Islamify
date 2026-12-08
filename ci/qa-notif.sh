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
echo "== Notification sheets (API $(adb shell getprop ro.build.version.sdk | tr -d '\r'))"
adb install -r app/build/outputs/apk/debug/app-x86_64-debug.apk | tee -a "$SHOTS/results.txt"
adb shell pm grant com.ctmhod.islamify android.permission.POST_NOTIFICATIONS
adb logcat -c
fresh
skipob
gms
adb shell pm grant com.ctmhod.islamify android.permission.POST_NOTIFICATIONS
sheet() { # label prefix master-desc
  open_settings
  tap_reminders_row "$1"; sleep 2
  dump; if grep -q "$4" /tmp/ui.xml; then tap_desc "$3"; sleep 3; permback; fi
  s "$2-top"
  sc_dn; s "$2-bottom"
  adb shell am force-stop $PKG; adb shell am start -n $PKG/.MainActivity >/dev/null; sleep 4
}
adb shell dumpsys package $PKG | grep -c "SYSTEM_ALERT_WINDOW" > "$SHOTS/overlay-perm-count.txt"
check "no overlay permission declared" bash -c '[ "$(cat '"$SHOTS"'/overlay-perm-count.txt)" = "0" ]'
open_settings; s settings-top
adb shell am force-stop $PKG; adb shell am start -n $PKG/.MainActivity >/dev/null; sleep 4
tap_desc tab_tools; sleep 2; tapes "Screen extras"; sleep 3; s extras-screen
check "extras has no adhan screen row" xnot 'tgl_adhan_screen'
check "extras keeps 3 keep-screen-on rows" xall 'tgl_se_keep_quran' 'tgl_se_keep_adhkar' 'tgl_se_keep_listen'
adb shell am force-stop $PKG; adb shell am start -n $PKG/.MainActivity >/dev/null; sleep 4
sheet "Prayer time alerts" prayer tgl_master_prayer 'text="Off"'
open_settings; tap_reminders_row "Prayer time alerts"; sleep 2; tap_exact "Custom"; sleep 2; s prayer-custom; adb shell am force-stop $PKG; adb shell am start -n $PKG/.MainActivity >/dev/null; sleep 4
sheet "Quran alerts" quran tgl_master_quran 'text="Off"'
sheet "Fasting alerts" fast tgl_master_fast 'text="Off"'
adb root >/dev/null 2>&1 || true; sleep 2; adb wait-for-device
adb shell am broadcast -n $PKG/.ReminderReceiver --es kind prayer --es extra fajr > "$SHOTS/bc.txt" 2>&1; sleep 2
adb shell am broadcast -n $PKG/.ReminderReceiver --es kind quran >> "$SHOTS/bc.txt" 2>&1; sleep 2
adb shell am broadcast -n $PKG/.ReminderReceiver --es kind morning >> "$SHOTS/bc.txt" 2>&1; sleep 2
sleep 2; adb shell dumpsys notification --noredact | grep -E "pkg=com.ctmhod|icon=Icon|tickerText|id=20[0-9]" > "$SHOTS/icons.txt" 2>&1; adb shell dumpsys notification --noredact | grep -B2 -A12 "pkg=com.ctmhod.islamify" | head -120 > "$SHOTS/notif-dump.txt"; adb logcat -d | grep -i "islamify\|ErrorLog" | tail -30 > "$SHOTS/log.txt"
adb shell run-as $PKG cat files/error.log > "$SHOTS/error-log.txt" 2>&1; adb shell dumpsys package $PKG | grep -i "POST_NOTIF" > "$SHOTS/perm.txt" 2>&1; adb shell "dumpsys notification --noredact | grep -c com.ctmhod" > "$SHOTS/cnt.txt" 2>&1; adb shell cmd notification allow_listener x >/dev/null 2>&1
s statusbar-icons
adb shell cmd statusbar expand-notifications; sleep 2; s shade-icons
adb shell cmd statusbar collapse
check "no crash EN" nocrash
adb root >/dev/null 2>&1 || true; sleep 2; adb wait-for-device
# Arabic pass: same screens with the app language set to Arabic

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
adb shell am start -n $PKG/.MainActivity >/dev/null; sleep 6
sheet "تنبيهات الصلاة" ar-prayer tgl_master_prayer 'text="معطّل"'
sheet "تنبيهات القرآن" ar-quran tgl_master_quran 'text="معطّل"'
sheet "تنبيهات الصيام" ar-fast tgl_master_fast 'text="معطّل"'
check "no crash overall" nocrash
! grep -q '^FAIL' "$SHOTS/results.txt"
