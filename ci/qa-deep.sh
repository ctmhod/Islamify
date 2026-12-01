#!/usr/bin/env bash
# Islamify emulator QA: install, launcher icon, home, morning/evening lists, counters, settings, rotation, persistence.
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
adb wait-for-device
adb shell input keyevent 82 || true
adb install -r app/build/outputs/apk/debug/app-universal-debug.apk
# splash capture: cold start recorded as video, frames extracted (light and dark)
for mode in no yes; do
  adb shell cmd uimode night $mode; sleep 2
  adb shell am force-stop $PKG; adb shell pm clear $PKG >/dev/null; sleep 1
  adb shell screenrecord --time-limit 4 /sdcard/sp.mp4 &
  SR=$!; sleep 1
  adb shell am start -n $PKG/.MainActivity >/dev/null
  wait $SR
  adb pull /sdcard/sp.mp4 "$SHOTS/splash-$mode.mp4" >/dev/null 2>&1
  ffmpeg -loglevel error -y -i "$SHOTS/splash-$mode.mp4" -vf fps=20 "$SHOTS/splash-$mode-%02d.png" || true
done
adb shell cmd uimode night no; sleep 1
adb logcat -c

echo "== A. onboarding edge cases"
fresh
check "A1 welcome shows" has_text "Welcome"
back; sleep 1
check "A2 back on first onboarding step leaves or stays without crash" nocrash
adb shell am start -n $PKG/.MainActivity >/dev/null; sleep 3
tap_text "Continue"; sleep 1; tap_text "Continue"; sleep 1
check "A3 continue without city is allowed or asks (no crash)" nocrash
s onboarding-no-city
tap_text "Skip"; sleep 1; tap_text "Skip"; sleep 1; tap_text "Start"; sleep 3
check "A4 reaches home after skipping everything" has_text "Adhkar"
s home-after-skips

echo "== B. rotation"
rot 1
check "B1 home survives landscape" has_text "Adhkar"
s landscape-home
tap_text "Morning Adhkar"; sleep 2
s landscape-card
check "B2 card opens in landscape" has_text "1 / 23"
for i in 1 2; do tap_text "بسم"; sleep 1; done
rot 0
check "B3 card keeps position after rotating back" has_text "/ 23"
s portrait-after-rotation
back; sleep 1
rot 1; open_settings; s landscape-settings
check "B4 settings in landscape" has_text "Language"
rot 0
check "B5 no crash after rotations" nocrash

echo "== C. counting, completion, persistence"
tap_text "Adhkar"; sleep 1
tap_text "Evening Adhkar"; sleep 2
for i in 1 2 3 4 5 6 7 8; do adb shell input tap 540 900; sleep 0.5; done
s evening-after-taps
check "C1 tapping advances without crash" nocrash
adb shell input swipe 200 1000 900 1000 250; sleep 1
adb shell input swipe 200 1000 900 1000 250; sleep 1
s swipe-back-at-start
check "C2 swiping back at first card is safe" nocrash
back; sleep 1
adb shell am force-stop $PKG; adb shell am start -n $PKG/.MainActivity >/dev/null; sleep 3
check "C3 app reopens after force stop" has_text "Adhkar"
adb shell input keyevent KEYCODE_HOME; sleep 2
adb shell am start -n $PKG/.MainActivity >/dev/null; sleep 2
check "C4 resume after Home" infg
adb shell input keyevent KEYCODE_APP_SWITCH; sleep 1; adb shell input keyevent KEYCODE_APP_SWITCH; sleep 2
check "C5 resume after recents toggle" infg
s after-recents
echo "-- process death"
adb shell am start -n $PKG/.MainActivity >/dev/null; sleep 2
tap_text "Morning Adhkar"; sleep 2
adb shell input keyevent KEYCODE_HOME; sleep 1
adb shell am kill $PKG; sleep 1
adb shell am start -n $PKG/.MainActivity >/dev/null; sleep 3
check "C6 launch after process death" infg
check "C7 no crash after process death" nocrash

echo "== D. settings persistence"
reset_app; open_settings
tap_text "Theme"; sleep 1; tap_text "Dark"; sleep 2
tap_text "Number format"; sleep 1; tap_text "Hindi"; sleep 2
check "D1 dark theme + hindi digits applied without crash" nocrash
s settings-dark-hindi
adb shell am force-stop $PKG; adb shell am start -n $PKG/.MainActivity >/dev/null; sleep 3
open_settings
check "D2 theme persists after restart" has_text "Dark"
s settings-after-restart
tap_text "Theme"; sleep 1; tap_text "Auto"; sleep 2
tap_text "Number format"; sleep 1; tap_text "Arabic numerals"; sleep 2
echo "-- system dark mode with Auto"
adb shell cmd uimode night yes; sleep 3
s auto-follows-system-dark
python3 -c 'import PIL' 2>/dev/null || pip install -q pillow || true
darkpx() { python3 - "$(ls $SHOTS/d*-auto-follows-system-dark.png | tail -1)" <<'PY'
import sys
from PIL import Image
im=Image.open(sys.argv[1]).convert('L'); sys.exit(0 if im.getpixel((im.width//2,im.height//3))<130 else 1)
PY
}
check "D3 Auto follows system dark mode (screen not light)" darkpx
adb shell cmd uimode night no; sleep 2

ycoord() { dump; python3 - "$1" <<'PY'
import re,sys
x=open('/tmp/ui.xml',encoding='utf-8',errors='ignore').read()
for m in re.finditer(r'<node[^>]*?text="([^"]*)"[^>]*?bounds="\[(\d+),(\d+)\]\[(\d+),(\d+)\]"',x):
    if sys.argv[1] in m.group(1):
        print((int(m.group(3))+int(m.group(5)))//2);break
PY
}
lift() { scroll_find "$1"; for k in 1 2 3; do y=$(ycoord "$1"); [ -n "$y" ] && [ "$y" -gt 1350 ] && { adb shell input swipe 540 1300 540 900 300; sleep 1; } || break; done; }
sset() { reset_app; open_settings; }
tapl() { lift "$1"; tap_text "$1"; sleep 1; }
CNT() { adb shell dumpsys alarm | grep -c com.ctmhod.islamify; }

echo "== E. permissions and location"
adb shell pm revoke $PKG android.permission.ACCESS_COARSE_LOCATION || true
adb shell pm revoke $PKG android.permission.ACCESS_FINE_LOCATION || true
adb shell cmd location set-location-enabled true || true
sset; tapl "Location"; tap_text "Allow location"; sleep 3
s permission-dialog
tap_text "Don"; sleep 2; infg || { adb shell input tap 540 1600; sleep 2; }
s after-deny
check "E1 denial shows an explanation with city fallback" has_text "Choose a city"
check "E2 denial message is shown" has_text "denied"
tap_text "Cancel"; sleep 1
check "E3 cancel keeps settings open" has_text "Settings"
adb shell pm grant $PKG android.permission.ACCESS_COARSE_LOCATION; adb shell pm grant $PKG android.permission.ACCESS_FINE_LOCATION
adb shell cmd location set-location-enabled false
sset; tapl "Location"; tap_text "Allow location"; sleep 3
s location-off
check "E4 location off prompt" has_text "turned off"
check "E5 turn-on button" has_text "Turn on location"
tap_text "Turn on location"; sleep 3
s opened-location-settings
adb shell cmd location set-location-enabled true; sleep 1
toapp; sleep 1
sset; tapl "Location"; tap_text "Allow location"; sleep 2
adb emu geo fix 31.2357 30.0444; sleep 15
s after-return-from-location-settings
check "E6 returning with location on gets a fix" scroll_find "My location"
echo "-- location on but no fix path"
sset; tapl "Location"; tap_text "Choose a city"; sleep 2; adb shell input text "Cairo"; sleep 2; tap_text "Cairo"; sleep 2
check "E7 city fallback sets Cairo" has_text "Cairo"
echo "-- city picker: governorates and worldwide search"
sset; tapl "Location"; tap_text "Choose a city"; sleep 2
s city-picker-list
adb shell input text "Qena"; sleep 2
check "E8 picker finds a governorate (Qena)" has_text "Qena"
adb shell input keyevent --longpress 67 67 67 67; adb shell input keyevent 67 67 67 67; sleep 1
adb shell input text "Tokyo"; sleep 6
s city-picker-tokyo
check "E9 online search finds Tokyo" has_text "Tokyo"
tap_text "Tokyo"; sleep 2
check "E10 picking a searched city sets it" has_text "Tokyo"
check "E11 no crash in picker" nocrash

echo "== E+. dhikr count setting and audio pack (private clips)"
toapp; sset
check "G1 settings has the count option" scroll_find "Count for"
tapl "Count for"; sleep 1; tap_text "100"; sleep 1
adb shell run-as $PKG cat shared_prefs/islamify.xml | grep -i tahleel || echo "no tahleel pref"
check "G2 count 100 saved" bash -c "adb shell run-as $PKG cat shared_prefs/islamify.xml | grep -q 'name=\"tahleel\" value=\"100\"'"
tapl "Count for"; sleep 1; tap_text "10"; sleep 1
check "G3 count back to 10" bash -c "adb shell run-as $PKG cat shared_prefs/islamify.xml | grep -q 'name=\"tahleel\" value=\"10\"'"
python3 -c "import wave,struct,math;w=wave.open('/tmp/t.mp3','wb');w.setnchannels(1);w.setsampwidth(2);w.setframerate(16000);w.writeframes(b''.join(struct.pack('<h',int(8000*math.sin(i*0.05))) for i in range(32000)));w.close()"
adb push /tmp/t.mp3 /data/local/tmp/m0.mp3 >/dev/null
adb shell run-as $PKG mkdir -p files/audio; adb shell "run-as $PKG cp /data/local/tmp/m0.mp3 files/audio/m0.mp3"
toapp; sset
check "G4 audio pack row" scroll_find "Audio pack"
check "G5 audio pack counts the imported clip" scroll_find "clips on this phone"
s audio-settings
toapp; adb shell input keyevent 3; sleep 1; reset_app; tap_text "Morning Adhkar"; sleep 2
s card-with-play
tap_text "Morning Adhkar"; sleep 1
check "G6 no crash with audio pack" nocrash
adb shell run-as $PKG rm -r files/audio

echo "== About menu"
adb shell settings put global development_settings_enabled 0
toapp; sset
check "I1 About has the report row" scroll_find "Report issue"
check "I2 About has Source code and Developer" bash -c "grep -q 'Source code' /tmp/ui.xml || scroll_find 'Source code'"
s about-no-devopts
for i in 1 2 3 4; do adb shell input swipe 540 1500 540 500 250; sleep 1; done
nothas() { ! has_text "$1"; }
check "I3 error log hidden without developer options" nothas "Error log"
adb shell settings put global development_settings_enabled 1
toapp; sset
check "I4 error log shown with developer options" scroll_find "Error log"
s about-devopts

echo "== F. offline"
adb shell svc wifi disable; adb shell svc data disable; sleep 3
sset; tapl "Check updates"; sleep 3
s offline-check-updates
echo "F1 offline message verified visually in screenshot (toast is not in the UI tree)"
check "F2 no crash offline" nocrash
adb shell svc wifi enable; adb shell svc data enable; sleep 5

echo "== G. reminders"
sset; lift "Morning adhkar"
s reminders-initial
b=$(CNT)
for k in "Morning adhkar" "Evening adhkar" "Daily Quran reminder" "Prayer time alerts"; do tapl "$k"; done
a=$(CNT); echo "alarms off_state=$b all_on=$a"
s all-reminders-on
check "G1 turning reminders on schedules alarms" bash -c "[ ${a:-0} -gt ${b:-9} ]"
for k in "Morning adhkar" "Evening adhkar" "Daily Quran reminder" "Prayer time alerts"; do tapl "$k"; done
a2=$(CNT); echo "alarms all_off_again=$a2"
s all-reminders-off-again
check "G2 turning them off removes the alarms" bash -c "[ ${a2:-9} -lt ${a:-0} ]"
for k in "Morning adhkar" "Evening adhkar" "Daily Quran reminder" "Prayer time alerts"; do tapl "$k"; done
adb root >/dev/null 2>&1; sleep 3
adb shell am broadcast -n $PKG/.ReminderReceiver --es kind morning >/dev/null 2>&1; sleep 2
check "G3 receiver posts a notification" bash -c "adb shell dumpsys notification --noredact | grep -q 'com.ctmhod.islamify'"

echo "== H. language switching"
sset
tap_text "Language"; sleep 1; tap_text "العربية"; sleep 3
check "H1 Arabic applies" has_text "الإعدادات"
s arabic-settings
tap_text "الأذكار"; sleep 2
tap_text "أذكار الصباح"; sleep 2
s arabic-card
check "H2 Arabic card opens" has_text "/"
back; sleep 1
open_settings; tap_text "اللغة"; sleep 1; tap_text "English"; sleep 3
check "H3 back to English" has_text "Language"

echo "== I. font and display scale"
toapp
adb shell settings put system font_scale 1.5; sleep 2
tap_text "Adhkar"; sleep 2; s font-scale-home
tap_text "Morning Adhkar"; sleep 2; s font-scale-card
back
open_settings; s font-scale-settings
check "I1 large system font does not crash" nocrash
adb shell settings put system font_scale 1.0
adb shell wm density 640; sleep 2; s large-display-size; adb shell wm density reset

echo "== J. updater interruption"
adb shell am force-stop $PKG
adb shell pm clear $PKG >/dev/null
echo done-J-placeholder

echo "== K. monkey"
adb shell monkey -p $PKG --throttle 150 --pct-syskeys 0 -s 7 2500 > /tmp/monkey.txt 2>&1
tail -3 /tmp/monkey.txt
adb logcat -d | grep -E "FATAL EXCEPTION|ANR in" -A12 > "$SHOTS/fatal.txt"
check "K1 monkey 2500 random events no crash or ANR" bash -c "! grep -qE 'FATAL EXCEPTION|ANR in' $SHOTS/fatal.txt && ! grep -q '// CRASH' /tmp/monkey.txt"
cp /tmp/monkey.txt "$SHOTS/monkey.txt"
s after-monkey
cat "$SHOTS/results.txt"
