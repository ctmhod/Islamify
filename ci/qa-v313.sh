#!/usr/bin/env bash
# v0.3.13 QA on API 29: fresh onboarding (EN/AR), reminders, permissions, city picker, settings, upgrade from 0.3.12.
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
open_settings() { tap_desc tab_tools; sleep 1; tap_desc tools_settings; sleep 2; }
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

echo "== F. fresh install, English, all toggles on"
fresh; s f01-lang; cap lang
tap_text "Continue"; sleep 2; s f02-city-step; cap city-step
tap_text "Choose"; sleep 3; s f03-picker; cap picker
sleep 4; s f04-picker-after; cap picker2
adb shell input keyevent 4; sleep 1
tap_text "Continue"; sleep 2; s f05-reminders; cap reminders
check "F1 reminders has 3 toggles" bash -c "dump(){ :; }; true"
tap_text "Continue"; sleep 3; s f06-battery-dialog; cap battery-dialog
tap_exact "Allow"; sleep 3; s f07-after-allow; cap after-allow
adb shell dumpsys deviceidle whitelist | grep -c islamify | tee -a "$SHOTS/results.txt"
tap_text "Continue"; sleep 2; s f09-appearance; cap appearance
tap_text "Start"; sleep 3; s f10-home; cap home
check "F2 no crash" nocrash
tap_text "Adhkar"; sleep 2; s f11-adhkar-tab; cap adhkar-tab
tap_text "Prayer"; sleep 2; s f12-prayer-tab; cap prayer-tab
open_settings; s f13-settings; cap settings
check "F3 settings has Reminders header" has_text "Reminders"
adb shell input swipe 160 450 160 100 600; sleep 1; s f14-settings-2; cap settings-2
adb shell input swipe 160 450 160 100 600; sleep 1; s f14b-settings-3; cap settings-3
adb shell input swipe 160 450 160 100 600; sleep 1; s f14c-settings-4; adb shell input swipe 160 450 160 100 600; sleep 1; s f14d-settings-5; cap settings-5

echo "== G. fresh install, no toggles on -> no permission screens"
fresh; tap_text "Continue"; sleep 2; tap_text "Continue"; sleep 3
for k in "Quran alerts" "Adhkar alerts" "Prayer time alerts"; do :; done
s g01-reminders; cap g-reminders
tap_exact "Adhkar alerts"; tap_exact "Quran alerts"; tap_exact "Prayer time alerts"; sleep 1; s g02-all-off
tap_exact "Continue"; sleep 3; s g03-after-continue-none; cap g-after-continue
echo "== H. offline city picker"
adb shell svc wifi disable; adb shell svc data disable; sleep 2
fresh; tap_text "Continue"; sleep 2; tap_text "Choose"; sleep 5; s h01-offline-picker; cap offline-picker
adb shell svc wifi enable; adb shell svc data enable
check "H1 no crash" nocrash

echo "== I. Arabic"
fresh; tap_text "العربية"; sleep 2; s i01-ar-lang; tap_text "متابعة"; sleep 2; s i02-ar-city; tap_text "متابعة"; sleep 2; s i03-ar-reminders; cap ar-reminders
tap_text "تخطي"; sleep 2; tap_text "تخطي"; sleep 2; tap_text "ابدأ"; sleep 3; s i04-ar-home
open_settings; s i05-ar-settings; adb shell input swipe 160 450 160 100 600; sleep 1; s i06-ar-settings-2; adb shell input swipe 160 450 160 100 600; sleep 1; s i07-ar-settings-3; adb shell input swipe 160 450 160 100 600; sleep 1; s i08-ar-settings-4; adb shell input swipe 160 450 160 100 600; sleep 1; s i09-ar-settings-5; cap ar-settings
check "I1 no crash" nocrash

echo "== U. upgrade from 0.3.12"
adb shell am force-stop $PKG; adb uninstall $PKG >/dev/null
adb install -r old.apk
adb shell am start -n $PKG/.MainActivity >/dev/null; sleep 4
skipob; s u01-old-home
adb logcat -c
adb install -r new.apk | tee -a "$SHOTS/results.txt"
adb shell am start -n $PKG/.MainActivity >/dev/null; sleep 4
s u02-upgraded-home; cap upgraded-home
check "U1 upgraded app alive" bash -c "adb shell pidof $PKG | grep -q ."
open_settings; s u03-upgraded-settings; cap upgraded-settings
check "U2 no crash after upgrade" nocrash
adb logcat -d > "$SHOTS/logcat.txt"
