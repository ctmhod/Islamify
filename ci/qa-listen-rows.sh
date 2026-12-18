#!/usr/bin/env bash
# Listening screen: one download button per surah row, gone only for a surah already saved
# for the current reciter, and no play/stop control in the rows.
set -uo pipefail
SHOTS=./shots; mkdir -p "$SHOTS"; : > "$SHOTS/results.txt"
PKG=com.ctmhod.islamify
shot() { adb exec-out screencap -p > "$SHOTS/$1.png"; echo "SHOT $1" | tee -a "$SHOTS/results.txt"; }
dump() { adb shell rm -f /sdcard/ui.xml >/dev/null 2>&1; rm -f /tmp/ui.xml; adb shell uiautomator dump /sdcard/ui.xml >/dev/null 2>&1; adb pull /sdcard/ui.xml /tmp/ui.xml >/dev/null 2>&1; }
check() { if "${@:2}"; then echo "PASS $1" | tee -a "$SHOTS/results.txt"; else echo "FAIL $1" | tee -a "$SHOTS/results.txt"; fi; }
has_desc() { dump; grep -q "content-desc=\"$1\"" /tmp/ui.xml; }
no_desc() { dump; ! grep -q "content-desc=\"$1\"" /tmp/ui.xml; }

adb shell wm size 1080x2400 >/dev/null 2>&1
adb shell wm density 420 >/dev/null 2>&1
adb shell settings put global policy_control immersive.full=* >/dev/null 2>&1
sleep 2
adb install -r app/build/outputs/apk/debug/app-universal-debug.apk 2>&1 | tail -1 | tee -a "$SHOTS/results.txt"

python3 - > /tmp/prefs.xml <<'PY'
import struct
bits = lambda v: struct.unpack('<q', struct.pack('<d', v))[0]
print("<?xml version='1.0' encoding='utf-8' standalone='yes' ?>")
print('<map>')
print('<boolean name="onboarded" value="true" />')
print('<string name="lang">en</string>')
print('<int name="theme" value="1" />')
print('<string name="day">2026-12-18</string>')
print('<string name="kahf_day">2026-12-18</string>')
print('<long name="city_lat" value="%d" />' % bits(30.0444))
print('<long name="city_lon" value="%d" />' % bits(31.2357))
print('<string name="city_name">Cairo</string>')
print('<string name="city_tz">Africa/Cairo</string>')
print('<string name="city_method">EGY</string>')
print('</map>')
PY
adb shell run-as $PKG mkdir -p shared_prefs
adb push /tmp/prefs.xml /data/local/tmp/islamify-prefs.xml >/dev/null
adb shell run-as $PKG cp /data/local/tmp/islamify-prefs.xml shared_prefs/islamify.xml
adb shell am force-stop $PKG
adb shell pm grant $PKG android.permission.POST_NOTIFICATIONS >/dev/null 2>&1 || true

adb shell am start -n $PKG/.MainActivity --ei tab 3 --es tool listen >/dev/null; sleep 8
shot 41-listen-before
check "row 1 has a download button" has_desc ln_dl_1
check "row 2 has a download button" has_desc ln_dl_2
check "no play button in the rows" bash -c '! adb shell uiautomator dump /sdcard/u.xml >/dev/null 2>&1; adb pull /sdcard/u.xml /tmp/u.xml >/dev/null 2>&1; grep -q "content-desc=\"ln_play_" /tmp/u.xml'

# a saved surah for the current reciter: the app's own path, same rule as a real download
DIR=$(python3 - <<'PY'
rec = "مشاري راشد العفاسي"
h = 0
for ch in rec:
    h = (31 * h + ord(ch)) & 0xFFFFFFFF
if h >= 2**31: h -= 2**32
print("rec%d" % h)
PY
)
echo "reciter dir: $DIR" | tee -a "$SHOTS/results.txt"
adb shell run-as $PKG mkdir -p files/listen/$DIR
adb shell "run-as $PKG sh -c 'dd if=/dev/zero of=files/listen/$DIR/001.mp3 bs=1000 count=120 2>/dev/null'"
adb shell run-as $PKG ls -l files/listen/$DIR | tee -a "$SHOTS/results.txt"

adb shell am force-stop $PKG; adb shell am start -n $PKG/.MainActivity --ei tab 3 --es tool listen >/dev/null; sleep 8
shot 42-listen-after
check "saved surah has no download button" no_desc ln_dl_1
check "other rows keep the download button" has_desc ln_dl_2
check "no crash" bash -c "! adb logcat -d | grep -q 'FATAL EXCEPTION'"
echo DONE | tee -a "$SHOTS/results.txt"
