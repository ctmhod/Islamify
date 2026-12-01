#!/usr/bin/env bash
# Islamify Lite QA (API 29 + API 36): Lite is display-only. Onboarding has three
# steps (no reminders page), the four tabs work (home/adhkar/quran/settings), the
# settings page has no reminders section, and the app registers no notification
# channels, no services, no alarms, no audio - plus the APK carries no audio assets
# and none of the full app's reminder permissions.
set -uo pipefail
export SHOTS=./shots; mkdir -p "$SHOTS"; : > "$SHOTS/results.txt"; N=0
PKG=com.ctmhod.islamify.lite
APK=lite/build/outputs/apk/debug/lite-debug.apk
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
has_text() { dump; grep -q "$1" /tmp/ui.xml; }
check() { if "${@:2}"; then echo "PASS $1" | tee -a "$SHOTS/results.txt"; else echo "FAIL $1" | tee -a "$SHOTS/results.txt"; fi; }
s() { N=$((N+1)); shot "d$(printf '%02d' $N)-$1.png"; }
back() { adb shell input keyevent 4; sleep 1; }
fresh() { adb shell am force-stop $PKG; adb shell pm clear $PKG >/dev/null; adb shell am start -n $PKG/com.ctmhod.islamify.MainActivity >/dev/null; sleep 4; }
nocrash() { ! adb logcat -d | grep -q 'FATAL EXCEPTION'; }
xnot() { dump; ! grep -q "$1" /tmp/ui.xml; }
relaunch() { adb shell am start --activity-clear-top -n $PKG/com.ctmhod.islamify.MainActivity >/dev/null; sleep 2; }

echo "== Islamify Lite QA (API $(adb shell getprop ro.build.version.sdk | tr -d '\r'))"
adb install -r "$APK" | tee -a "$SHOTS/results.txt"

# static: permissions and assets
aapt dump permissions "$APK" > "$SHOTS/lite-permissions.txt" 2>&1
check "S1 no POST_NOTIFICATIONS" sh -c '! grep -q POST_NOTIFICATIONS "$SHOTS/lite-permissions.txt"'
check "S2 no FOREGROUND_SERVICE" sh -c '! grep -q FOREGROUND_SERVICE "$SHOTS/lite-permissions.txt"'
check "S3 no RECEIVE_BOOT_COMPLETED" sh -c '! grep -q RECEIVE_BOOT_COMPLETED "$SHOTS/lite-permissions.txt"'
check "S4 no battery-opt request" sh -c '! grep -q REQUEST_IGNORE_BATTERY_OPTIMIZATIONS "$SHOTS/lite-permissions.txt"'
check "S5 no VIBRATE" sh -c '! grep -q VIBRATE "$SHOTS/lite-permissions.txt"'
unzip -l "$APK" > "$SHOTS/lite-apk-files.txt" 2>&1
check "S6 no audio assets" sh -c '! grep -q "res/raw/" "$SHOTS/lite-apk-files.txt"'
check "S7 quran text bundled" grep -q 'assets/quran.txt' "$SHOTS/lite-apk-files.txt"
check "S8 adhkar bundled" grep -q 'assets/adhkar.json' "$SHOTS/lite-apk-files.txt"

# onboarding: three steps, no reminders page
fresh
s ob-1-lang
check "L1 welcome page" has_text "Welcome"
tap_text "Continue"; sleep 2
s ob-2-loc
check "L2 location page" has_text "Allow location"
tap_text "Continue"; sleep 2
s ob-3-app
check "L3 appearance page" has_text "Theme"
check "L4 no reminders page" xnot "Reminders"
check "L5 no reminder toggles" xnot "Prayer time alerts"
tap_text "Start"; sleep 4

# home tab
s home
check "L6 home shows prayers" has_text "Fajr"
check "L7 home shows a dhikr chip" bash -c "grep -qE 'سبحان الله|الحمد لله|الله أكبر|أستغفر الله|ما شاء الله|حسبي الله|بسم الله' /tmp/ui.xml"

# adhkar tab: morning + evening only
tap_text "Adhkar"; sleep 2
s adhkar
check "L8 adhkar tab" has_text "Morning Adhkar"
check "L9 evening card" has_text "Evening Adhkar"
tap_text "Morning Adhkar"; sleep 3
s adhkar-reader
check "L10 adhkar reader opens" nocrash
relaunch

# quran tab
tap_text "Quran"; sleep 2
s quran
check "L11 quran list" has_text "Al-Faatiha"
tap_text "Al-Faatiha"; sleep 3
s quran-reader
check "L12 quran reader opens" nocrash
relaunch

# settings: appearance/times/about, no reminders
tap_text "Settings"; sleep 2
s settings
check "L13 appearance section" has_text "Appearance"
check "L14 times section" has_text "Prayer times"
adb shell input swipe 160 500 160 150; sleep 1
check "L15 about section" has_text "About"
check "L16 no reminders section" xnot "Reminders"
check "L17 no prayer alerts row" xnot "Prayer time alerts"
check "L18 no adhan/muezzin rows" xnot "Muezzin"

# runtime: no channels, no services, no audio
adb shell dumpsys notification > "$SHOTS/lite-dumpsys-notification.txt" 2>&1
check "L19 no notification channels" sh -c '! grep -q "rma_\|rm_" "$SHOTS/lite-dumpsys-notification.txt"'
adb shell dumpsys activity services $PKG > "$SHOTS/lite-dumpsys-services.txt" 2>&1
check "L20 no running services" sh -c '! grep -q "ServiceRecord" "$SHOTS/lite-dumpsys-services.txt"'
adb shell dumpsys audio > "$SHOTS/lite-dumpsys-audio.txt" 2>&1
check "L21 no audio playback" sh -c '! grep -q "islamify.lite" "$SHOTS/lite-dumpsys-audio.txt"'
adb shell dumpsys alarm > "$SHOTS/lite-dumpsys-alarm.txt" 2>&1
check "L22 no alarms scheduled" sh -c '! grep -q "islamify.lite" "$SHOTS/lite-dumpsys-alarm.txt"'

check "L23 no crash" nocrash
echo "done"
! grep -q '^FAIL' "$SHOTS/results.txt"
