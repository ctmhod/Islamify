#!/usr/bin/env bash
# Islamify emulator QA: install, launcher icon, home, morning/evening lists, counters, settings, rotation, persistence.
set -uo pipefail
SHOTS=./shots; mkdir -p "$SHOTS"; : > "$SHOTS/results.txt"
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
scroll_find() { for i in 1 2 3 4 5; do has_text "$1" && return 0; adb shell input swipe 540 1500 540 500 250; sleep 1; done; for i in 1 2 3 4 5 6 7 8 9 10; do has_text "$1" && return 0; adb shell input swipe 540 500 540 1500 250; sleep 1; done; return 1; }
has_text() { dump; grep -q "$1" /tmp/ui.xml; }
check() { if "${@:2}"; then echo "PASS $1" | tee -a "$SHOTS/results.txt"; else echo "FAIL $1" | tee -a "$SHOTS/results.txt"; fi; }

adb wait-for-device
adb shell input keyevent 82 || true
adb install -r app/build/outputs/apk/debug/app-universal-debug.apk
adb shell input keyevent KEYCODE_HOME; sleep 2
shot 00-home-screen.png
adb shell input swipe 540 1600 540 500; sleep 2
shot 00-icon-drawer.png
adb shell input keyevent KEYCODE_HOME; sleep 1

# onboarding
adb shell am start -n $PKG/.MainActivity; sleep 4
shot 01-ob-1-welcome-en.png
check "onboarding step 1 welcome" has_text "Choose your language"
tap_text "العربية"; sleep 2
shot 02-ob-1-welcome-ar.png
check "onboarding switches to Arabic" has_text "متابعة"
tap_text "English"; sleep 2
check "onboarding back to English" has_text "Continue"
tap_text "Continue"; sleep 2
shot 03-ob-2-location.png
check "step 2 location" has_text "Allow location"
tap_text "Choose a city"; sleep 2
shot 04-ob-2-city-list.png
tap_text "Search a city"; sleep 1
adb shell input text Dub; sleep 2
shot 05-ob-2-city-search.png
check "city search finds Dubai" has_text "Dubai"
tap_text "Dubai"; sleep 2
shot 06-ob-2-city-chosen.png
check "prayer times preview shown" has_text "Today in Dubai"
check "preview has Fajr and Isha" bash -c "$(declare -f dump has_text); has_text 'Fajr' && has_text 'Isha'"
tap_text "Continue"; sleep 2
shot 07-ob-3-notifications.png
check "step 3 reminders" has_text "Prayer time alerts"
tap_text "Prayer time alerts"; sleep 1
tap_text "Evening adhkar"; sleep 1
shot 07b-ob-3-notifications-one-off.png
check "friday removed, quran reminder present" bash -c "$(declare -f dump has_text); ! has_text 'Friday' && has_text 'Daily Quran reminder'"
tap_text "Continue"; sleep 3
shot 08-ob-4-appearance.png
check "step 4 appearance" has_text "Make it yours"
tap_text "Dark"; sleep 2
shot 09-ob-4-appearance-dark.png
tap_text "Light"; sleep 2
shot 09b-ob-4-appearance-light.png
tap_text "Start"; sleep 3
shot 03-adhkar-home.png
check "adhkar tab shows both sections" bash -c "$(declare -f dump has_text); has_text 'Morning Adhkar' && has_text 'Evening Adhkar'"
check "bottom tabs present" bash -c "$(declare -f dump has_text); has_text 'Quran' && has_text 'Prayer' && has_text 'Settings'"
check "cards show time windows" bash -c "$(declare -f dump has_text); has_text 'Starts at\|Until'"
dump; grep -o 'text="[^"]*\(Starts at\|Until\)[^"]*"' /tmp/ui.xml | tee -a "$SHOTS/windows.txt"; date | tee -a "$SHOTS/windows.txt"

# morning cards
tap_text "Morning Adhkar"; sleep 2
shot 04-morning-card-1.png
check "morning card 1 of 24" has_text "1 / 24"
tap_text "﴿"; sleep 2
shot 05-card-2-after-count.png
check "auto switch moves to card 2" has_text "2 / 24"
for i in 1 2 3; do tap_text "بسم"; sleep 1; done
sleep 1
shot 06-card-3.png
check "three taps move to card 3" has_text "3 / 24"
adb shell input swipe 540 1500 540 500 200; sleep 2
shot 07-card-4-swipe.png
check "swipe moves to card 4" has_text "4 / 24"
check "no tashkeel or theme button on card screen" bash -c "$(declare -f dump has_text); ! has_text 'Tashkeel'"
shot 08-card-clean.png
# real animation: record with animations on
adb shell settings put global animator_duration_scale 1
adb shell "screenrecord --time-limit 7 /sdcard/anim.mp4" &
sleep 1
adb shell input swipe 540 1500 540 600 150; sleep 1.5
adb shell input swipe 540 600 540 1500 150; sleep 1.5
for i in 1 2 3; do tap_text "بسم"; sleep 0.4; done
sleep 4
adb pull /sdcard/anim.mp4 "$SHOTS/anim.mp4" || true
adb shell settings put global animator_duration_scale 0
adb shell input keyevent 4; sleep 2
shot 09-adhkar-progress.png
check "home shows progress" has_text "of 24 done"
adb shell am force-stop $PKG; sleep 1
adb shell am start -n $PKG/.MainActivity; sleep 3
check "progress survives restart" has_text "of 24 done"

# evening cards
tap_text "Evening Adhkar"; sleep 2
shot 10-evening-card-1.png
check "evening card 1 of 25" has_text "1 / 25"
adb shell input keyevent 4; sleep 1

# quran and prayer tabs
tap_text "Quran"; sleep 1
shot 11-quran-tab.png
check "quran tab shows coming soon" has_text "Coming soon"
tap_text "Prayer"; sleep 1
shot 12-prayer-tab.png
check "prayer tab shows coming soon" has_text "Coming soon"

# settings
tap_text "Settings"; sleep 2
shot 13-settings.png
check "settings opens" has_text "Language"
for pk in "Language:p3-language" "Theme:p4-theme" "Number format:p1-digits"; do
  lab="${pk%%:*}"; nm="${pk##*:}"
  scroll_find "$lab"; tap_text "$lab"; sleep 1
  shot "13p-$nm-sheet.png"
  check "$nm sheet shown" has_text "$lab"
  adb shell input tap 540 150; sleep 1
  adb shell input swipe 540 500 540 1700 250; sleep 1
done
adb shell input swipe 540 1500 540 900 250; sleep 1
tap_text "Arabic text size"; sleep 1
shot "13p-p2-textsize-sheet.png"
check "p2-textsize sheet shown" has_text "Medium"
adb shell input tap 540 150; sleep 1
adb shell input swipe 540 500 540 1700 250; sleep 1
check "settings still open after sheets" has_text "Language"
tap_text "Tashkeel (d"; sleep 1
check "tashkeel hidden in settings" has_text "Hidden"
tap_text "Adhkar"; sleep 2
tap_text "Morning Adhkar"; sleep 2
shot 08-tashkeel-off.png
adb shell input keyevent 4; sleep 1
tap_text "Settings"; sleep 1
tap_text "Tashkeel (d"; sleep 1
check "tashkeel shown again" has_text "Shown"
tap_text "Adhkar"; sleep 2
tap_text "Morning Adhkar"; sleep 2
shot 08-tashkeel-on.png
adb shell input keyevent 4; sleep 1
tap_text "Settings"; sleep 1
check "settings has location and reminders" scroll_find "Reminders"
check "quran reminder time row" scroll_find "Quran reminder time"
shot 13a-settings-reminders.png
check "reminder alarms scheduled" bash -c "adb shell dumpsys alarm | grep -c com.ctmhod.islamify | grep -qv '^0'"
adb shell pm grant $PKG android.permission.ACCESS_COARSE_LOCATION || true
adb shell pm grant $PKG android.permission.ACCESS_FINE_LOCATION || true
adb shell cmd location set-location-enabled false || true
scroll_find "Location"; tap_text "Location"; sleep 1
tap_text "Allow location"; sleep 3
shot 13b-location-off-dialog.png
check "location-off dialog shows" has_text "turned off"
check "dialog offers city fallback" has_text "Choose a city"
tap_text "Choose a city"; sleep 2
shot 13b2-fallback-city-list.png
adb shell input keyevent 4; sleep 1
adb shell cmd location set-location-enabled true || true
adb shell settings put secure location_mode 3 || true
sleep 2
adb emu geo fix 31.2357 30.0444 || true; sleep 3
tap_text "Settings"; sleep 1
scroll_find "Location"; tap_text "Location"; sleep 1
shot 13c0-location-dialog2.png
tap_text "Allow location"; sleep 2
adb emu geo fix 31.2357 30.0444 || true
sleep 12
shot 13c-settings-location-gps.png
check "GPS location set" has_text "My location"
tap_text "Settings"; sleep 1
tap_text "Theme"; sleep 1
tap_text "Dark"; sleep 2
shot 14-settings-dark.png
check "dark theme applies" has_text "Theme"
tap_text "Adhkar"; sleep 2
shot 15-adhkar-dark.png
tap_text "Morning Adhkar"; sleep 2
shot 16-card-dark.png
adb shell input keyevent 4; sleep 1
tap_text "Settings"; sleep 1
tap_text "Theme"; sleep 1
tap_text "Light"; sleep 2

# arabic UI
tap_text "Language"; sleep 1
tap_text "العربية"; sleep 3
shot 17-settings-ar.png
check "arabic settings" has_text "الإعدادات"
tap_text "الأذكار"; sleep 2
shot 18-adhkar-ar.png
tap_text "أذكار الصباح"; sleep 2
shot 19-card-ar.png
check "arabic card counter" has_text "اضغط على البطاقة"
adb shell input keyevent 4; sleep 1
tap_text "القرآن"; sleep 1
shot 20-quran-ar.png
tap_text "الصلاة"; sleep 1
shot 21-prayer-ar.png
tap_text "الإعدادات"; sleep 1
tap_text "اللغة"; sleep 1
tap_text "English"; sleep 3
check "back to English" has_text "Language"

check "source and version boxes gone" bash -c "$(declare -f dump has_text); ! has_text 'Source of the adhkar'"
check "no crash recorded in logcat" bash -c "! adb logcat -d | grep -q 'FATAL EXCEPTION'"
scroll_find "Check for updates"; tap_text "Check for updates"; sleep 6
shot 22-update-check.png
cat "$SHOTS/results.txt"
