#!/usr/bin/env bash
# Islamify tour: install, launcher icon, home, morning/evening lists, counters, settings, rotation, persistence.
set -uo pipefail
SHOTS=./shots; mkdir -p "$SHOTS"; N=0
PKG=com.ctmhod.islamify
shot() { adb shell screencap -p /sdcard/s.png; adb pull /sdcard/s.png "$SHOTS/$1" >/dev/null; echo "shot $1"; }
dump() { adb shell uiautomator dump /sdcard/ui.xml >/dev/null 2>&1; adb pull /sdcard/ui.xml /tmp/ui.xml >/dev/null 2>&1; }
# tap_text "label": tap center of first node whose text contains label
tap_text() {
  dump
  c=$(python3 - "$1" <<'PY'
import re,sys
x=open('/tmp/ui.xml',encoding='utf-8',errors='ignore').read()
for m in re.finditer(r'<node[^>]*?text="([^"]*)"[^>]*?bounds="\[(\d+),(\d+)\]\[(\d+),(\d+)\]"',x):
    if sys.argv[1] in m.group(1):
        print((int(m.group(2))+int(m.group(4)))//2,(int(m.group(3))+int(m.group(5)))//2);break
PY
)
  if [ -n "$c" ]; then adb shell input tap $c; echo "tapped '$1' at $c"; return 0; fi
  echo "NOT FOUND '$1'"; return 1
}
scroll_find() { for i in 1 2 3 4 5; do has_text "$1" && return 0; adb shell input swipe 540 1500 540 500 250; sleep 1; done; return 1; }
has_text() { dump; grep -q "$1" /tmp/ui.xml; }
check() { if "${@:2}"; then echo "PASS $1" | tee -a "$SHOTS/results.txt"; else echo "FAIL $1" | tee -a "$SHOTS/results.txt"; fi; }


s() { N=$((N+1)); shot "$(printf '%02d' $N)-$1.png"; }
back() { adb shell input keyevent 4; sleep 1; }
adb wait-for-device
adb shell input keyevent 82 || true
adb install -r app/build/outputs/apk/debug/app-universal-debug.apk
adb shell pm clear $PKG || true
adb shell am start -n $PKG/.MainActivity; sleep 4
# onboarding: every control
s ob1-welcome
tap_text "العربية"; sleep 2; s ob1-arabic-selected
tap_text "English"; sleep 2; s ob1-english-selected
tap_text "Continue"; sleep 2; s ob2-location
tap_text "Allow location"; sleep 3; s ob2-allow-location-tap
adb shell input keyevent 4; sleep 1
tap_text "Choose a city"; sleep 2; s ob2-city-sheet
tap_text "Search a city"; sleep 1; adb shell input text "Cai"; sleep 1; s ob2-city-search-cai
back; back; sleep 1
tap_text "Choose a city"; sleep 2; tap_text "Cairo"; sleep 2; s ob2-city-cairo-chosen
tap_text "Continue"; sleep 2; s ob3-reminders
tap_text "Morning adhkar"; sleep 1; s ob3-morning-toggled
tap_text "Evening adhkar"; sleep 1; tap_text "Daily Quran reminder"; sleep 1; tap_text "Prayer time alerts"; sleep 1; s ob3-all-toggled
tap_text "Morning adhkar"; sleep 1; tap_text "Evening adhkar"; sleep 1; tap_text "Daily Quran reminder"; sleep 1; tap_text "Prayer time alerts"; sleep 1; s ob3-restored
tap_text "Continue"; sleep 2; s ob4-appearance
tap_text "Dark"; sleep 2; s ob4-dark
tap_text "Light"; sleep 2; s ob4-light
tap_text "Start"; sleep 3; s home
# home: both lists
tap_text "Morning Adhkar"; sleep 2; s morning-card-open
tap_text "﴿"; sleep 1; s morning-card-tapped
tap_text "Share"; sleep 2; s card-share-tapped; back
adb shell input swipe 900 1000 200 1000 250; sleep 1; s card-swipe-next
adb shell input swipe 200 1000 900 1000 250; sleep 1; s card-swipe-prev
back; sleep 1; s home-after-card
tap_text "Evening Adhkar"; sleep 2; s evening-card-open
tap_text "﴿"; sleep 1; s evening-card-tapped
back; sleep 1
tap_text "Quran"; sleep 1; s tab-quran
tap_text "Prayer"; sleep 1; s tab-prayer
tap_text "Settings"; sleep 2; s settings-top
# settings rows, top to bottom
row() { scroll_find "$1"; tap_text "$1"; sleep 1; s "settings-$2"; }
row "Language" language; tap_text "العربية"; sleep 3; s language-arabic-applied; tap_text "اللغة"; sleep 1; tap_text "English"; sleep 3
row "Theme" theme; tap_text "Dark"; sleep 2; s theme-dark-applied; tap_text "Theme"; sleep 1; tap_text "Auto"; sleep 2; s theme-auto-applied; tap_text "Theme"; sleep 1; tap_text "Light"; sleep 2
row "Number format" digits; tap_text "Hindi"; sleep 3; s digits-hindi-applied; tap_text "Number format"; sleep 1; tap_text "Arabic numerals"; sleep 3
row "Tashkeel" tashkeel-row-toggled
tap_text "Tashkeel"; sleep 1
row "Arabic text size" textsize; tap_text "Large"; sleep 2; s textsize-large-applied; tap_text "Arabic text size"; sleep 1; tap_text "Medium"; sleep 2
row "Location" location; tap_text "Choose a city"; sleep 2; s location-city-sheet; tap_text "Dubai"; sleep 2; s location-city-dubai-set
adb shell pm grant $PKG android.permission.ACCESS_COARSE_LOCATION || true
adb shell pm grant $PKG android.permission.ACCESS_FINE_LOCATION || true
adb shell cmd location set-location-enabled true || true
adb emu geo fix 31.2357 30.0444 || true
scroll_find "Location"; tap_text "Location"; sleep 1; tap_text "Allow location"; sleep 2; adb emu geo fix 31.2357 30.0444 || true; sleep 12; s location-gps-result
for k in "Morning adhkar" "Evening adhkar" "Daily Quran reminder" "Prayer time alerts"; do
  scroll_find "$k"; tap_text "$k"; sleep 1; s "reminder-toggled-$(echo $k | tr ' ' '-')"
done
scroll_find "Quran reminder time"; tap_text "Quran reminder time"; sleep 1; s quran-time-sheet; adb shell input swipe 540 1500 540 900 250; sleep 1; s quran-time-sheet-scrolled; back
scroll_find "Check for updates"; s settings-bottom
tap_text "Error log"; sleep 1; s error-log-sheet; back
tap_text "Source code"; sleep 3; s source-code-opened; back; sleep 1
tap_text "Developer"; sleep 3; s developer-opened; back; sleep 1
tap_text "Check for updates"; sleep 6; s check-updates-latest
check_crash() { ! adb logcat -d | grep -q 'FATAL EXCEPTION'; }
if check_crash; then echo "no crash"; else echo "CRASH"; fi | tee "$SHOTS/results.txt"
# Arabic pass over all tabs
tap_text "Language"; sleep 1; tap_text "العربية"; sleep 3
s ar-settings
tap_text "الأذكار"; sleep 2; s ar-home
tap_text "أذكار الصباح"; sleep 2; s ar-card; back
tap_text "القرآن"; sleep 1; s ar-quran
tap_text "الصلاة"; sleep 1; s ar-prayer
tap_text "الإعدادات"; sleep 1; tap_text "اللغة"; sleep 1; s ar-language-sheet; tap_text "English"; sleep 2
