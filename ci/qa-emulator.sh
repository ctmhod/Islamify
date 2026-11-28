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

adb shell am start -n $PKG/.MainActivity; sleep 4
shot 01-home.png
check "home shows both sections" bash -c "$(declare -f dump has_text); has_text 'Morning Adhkar' && has_text 'Evening Adhkar'"

tap_text "Morning Adhkar"; sleep 2
shot 02-morning-list.png
check "morning list opens with first dhikr count" has_text "of 24"
# count Ayat al-Kursi (count 1): tap first card
tap_text "Tap when done"; sleep 1
shot 03-first-done.png
check "progress updates to 1 of 24" has_text "1 of 24 done"
# Ikhlas/Falaq/Nas has count 3: tap three times
for i in 1 2 3; do tap_text "بسم"; sleep 1; done
shot 04-counter-three.png
check "progress updates to 2 of 24" has_text "2 of 24 done"
adb shell input swipe 540 1500 540 500; sleep 1
shot 05-scrolled.png
for n in 1 2 3; do adb shell input swipe 540 1500 540 400; sleep 1; shot 05-scrolled-$n.png; done

# persistence: leave and return
adb shell input keyevent 4; sleep 2
shot 06-home-progress.png
check "home shows morning progress" has_text "2 of 24 done"
adb shell am force-stop $PKG; sleep 1
adb shell am start -n $PKG/.MainActivity; sleep 3
check "progress survives app restart" has_text "2 of 24 done"

# evening
tap_text "Evening Adhkar"; sleep 2
shot 07-evening-list.png
for n in 1 2; do adb shell input swipe 540 1500 540 400; sleep 1; shot 07-evening-scrolled-$n.png; done
check "evening list has 25 items" has_text "of 25"
adb shell input keyevent 4; sleep 1

# rotation
adb shell settings put system accelerometer_rotation 0
adb shell settings put system user_rotation 1; sleep 2
shot 08-landscape.png
adb shell settings put system user_rotation 0; sleep 2

# settings
tap_text "Settings"; sleep 2
shot 09-settings.png
check "settings opens" has_text "Check for updates"
tap_text "Theme"; sleep 1
tap_text "Dark"; sleep 2
shot 10-settings-dark.png
check "dark theme applies (settings still open)" has_text "Check for updates"
tap_text "Arabic text size"; sleep 1
tap_text "Large"; sleep 1
tap_text "Error log"; sleep 1
shot 11-error-log.png
check "error log shows" has_text "No errors recorded"
adb shell input keyevent 4; sleep 1
adb shell input keyevent 4; sleep 2
shot 12-home-dark.png
tap_text "Morning Adhkar"; sleep 2
shot 13-morning-dark-large.png
check "no crash recorded in logcat" bash -c "! adb logcat -d | grep -q 'FATAL EXCEPTION'"

# update check (no release exists yet, or latest)
adb shell input keyevent 4; sleep 1
tap_text "Settings"; sleep 2
tap_text "Check for updates"; sleep 6
shot 14-update-check.png
cat "$SHOTS/results.txt"
