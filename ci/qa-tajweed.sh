#!/usr/bin/env bash
# Tajweed colours: the same Quran page with the option on and off, the Quran
# settings page that carries the switch, and the tools grid.
set -uo pipefail
OUT=./shots; mkdir -p "$OUT"; : > "$OUT/results.txt"
PKG=com.ctmhod.islamify
shot() { adb exec-out screencap -p > "$OUT/$1.png"; echo "SHOT $1" | tee -a "$OUT/results.txt"; }
prefs() {
  python3 - "$1" "${2:-}" > /tmp/prefs.xml <<'PY'
import struct, sys
bits = lambda v: struct.unpack('<q', struct.pack('<d', v))[0]
print("<?xml version='1.0' encoding='utf-8' standalone='yes' ?>")
print('<map>')
print('<boolean name="onboarded" value="true" />')
print('<string name="lang">ar</string>')
print('<int name="theme" value="1" />')
print('<string name="day">2026-12-19</string>')
print('<long name="city_lat" value="%d" />' % bits(30.0444))
print('<long name="city_lon" value="%d" />' % bits(31.2357))
print('<string name="city_name">القاهرة</string>')
print('<string name="city_tz">Africa/Cairo</string>')
print('<string name="city_method">EGY</string>')
print('<boolean name="tajweed" value="%s" />' % sys.argv[1])
if len(sys.argv) > 2: print(sys.argv[2])
print('</map>')
PY
  adb shell run-as $PKG mkdir -p shared_prefs
  adb push /tmp/prefs.xml /data/local/tmp/islamify-prefs.xml >/dev/null
  adb shell run-as $PKG cp /data/local/tmp/islamify-prefs.xml shared_prefs/islamify.xml
}

adb shell wm size 1080x2400 >/dev/null 2>&1
adb shell wm density 420 >/dev/null 2>&1
adb shell settings put global policy_control immersive.full=* >/dev/null 2>&1
sleep 2
adb install -r app/build/outputs/apk/debug/app-universal-debug.apk 2>&1 | tail -1 | tee -a "$OUT/results.txt"
adb shell pm grant $PKG android.permission.POST_NOTIFICATIONS >/dev/null 2>&1 || true

# 01: Al-Faatiha with tajweed on
prefs true
adb shell am force-stop $PKG; sleep 1
adb shell am start -n $PKG/.MainActivity --ei tab 2 --ei surah 1 >/dev/null; sleep 8
shot 01-quran-tajweed-on

# 02: the same page with tajweed off
prefs false
adb shell am force-stop $PKG; sleep 1
adb shell am start -n $PKG/.MainActivity --ei tab 2 --ei surah 1 >/dev/null; sleep 8
shot 02-quran-tajweed-off

# 02b: An-Nas, a page with the ghunnah and the qalqalah in it
prefs true
adb shell am force-stop $PKG; sleep 1
adb shell am start -n $PKG/.MainActivity --ei tab 2 --ei surah 114 >/dev/null; sleep 8
shot 02b-quran-nas-tajweed-on

# 02c: the same page scrolled to its last line, with the key still under the card
for i in 1 2 3; do adb shell input swipe 540 1700 540 700 300; sleep 2; done
sleep 1
shot 02c-quran-scrolled

# 03: the Quran settings page with the switch
adb shell am force-stop $PKG; sleep 1
adb shell am start -n $PKG/.MainActivity --ei tab 3 --es tool set_quran >/dev/null; sleep 6
shot 03-quran-settings

# 04: the tools grid
adb shell am force-stop $PKG; sleep 1
adb shell am start -n $PKG/.MainActivity --ei tab 3 >/dev/null; sleep 6
shot 04-tools

# 05: the azkar tracker, cards in day order (wake-up, morning, evening, sleep)
adb shell am force-stop $PKG; sleep 1
adb shell am start -n $PKG/.MainActivity --ei tab 3 --es tool atrack >/dev/null; sleep 6
shot 05-azkar-tracker

# 06: the fasting page, qada worked out by the app (no stepper)
prefs true
adb shell am force-stop $PKG; sleep 1
adb shell am start -n $PKG/.MainActivity --ei tab 3 --es tool fasting >/dev/null; sleep 6
shot 06-fasting-qada

# 07: the same card with the log backdated into Ramadan 1447 and five days logged fasted,
#     to show the count moving on its own (1447-09-08 is 2026-02-25)
prefs true '<string name="fs_start">20260225</string><boolean name="fs_20260226" value="true" /><boolean name="fs_20260227" value="true" /><boolean name="fs_20260228" value="true" /><boolean name="fs_20260301" value="true" /><boolean name="fs_20260302" value="true" />'
adb shell am force-stop $PKG; sleep 1
adb shell am start -n $PKG/.MainActivity --ei tab 3 --es tool fasting >/dev/null; sleep 6
shot 07-fasting-qada-demo

# 08: the qibla page, its tip in formal Arabic
prefs true
adb shell am force-stop $PKG; sleep 1
adb shell am start -n $PKG/.MainActivity --ei tab 3 --es tool qibla >/dev/null; sleep 7
shot 08-qibla

# 09: the prayer mode page
adb shell am force-stop $PKG; sleep 1
adb shell am start -n $PKG/.MainActivity --ei tab 3 --es tool pmode >/dev/null; sleep 6
shot 09-prayer-mode

echo DONE | tee -a "$OUT/results.txt"
