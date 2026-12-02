#!/usr/bin/env bash
# Suggestion-card states: set the emulator clock into each suggestion window,
# relaunch, screenshot home. Runs on the rooted CI emulator (API 36, UTC).
# Cairo-seeded prayer times on the emulator clock: Fajr 3:09, Dhuhr 9:44,
# Asr 12:35, Maghrib 14:54, Isha 16:14.
set -uo pipefail
OUT=./suggest; mkdir -p "$OUT"
PKG=com.ctmhod.islamify

adb install -r app/build/outputs/apk/debug/app-universal-debug.apk

# onboarded, Arabic, dark, Cairo; fin_evening=yesterday-of-Dec-3 so the pre-dawn
# fallback shot slips past the evening-adhkar suggestion into the Quran default
cat > /tmp/prefs.xml <<XML
<?xml version='1.0' encoding='utf-8' standalone='yes' ?>
<map>
<boolean name="onboarded" value="true" />
<string name="lang">ar</string>
<int name="theme" value="2" />
<long name="city_lat" value="4629149964472414529" />
<long name="city_lon" value="4629485285612169934" />
<string name="fin_evening">2026-12-02</string>
</map>
XML
adb shell run-as $PKG mkdir -p shared_prefs
adb push /tmp/prefs.xml /data/local/tmp/islamify-prefs.xml >/dev/null
adb shell run-as $PKG cp /data/local/tmp/islamify-prefs.xml shared_prefs/islamify.xml
adb shell am force-stop $PKG
adb emu geo fix 31.2357 30.0444 >/dev/null 2>&1 || true
adb root >/dev/null 2>&1 || true
sleep 2

shot() { # $1 name, $2 MMDDhhmmYYYY.00
  adb shell "date $2" >/dev/null 2>&1 || echo "DATE-FAIL $1"
  adb shell am force-stop $PKG
  for try in 1 2 3; do
    adb shell am start -n $PKG/.MainActivity >/dev/null
    sleep $((4 + 3 * try))
    adb shell screencap -p /sdcard/sg.png
    adb pull /sdcard/sg.png "$OUT/$1.png" >/dev/null
    # a mid-launch capture is mostly black and compresses to ~20KB; a real home
    # shot is ~68KB - retry with a longer wait instead of keeping the black frame
    sz=$(stat -c%s "$OUT/$1.png" 2>/dev/null || echo 0)
    [ "$sz" -gt 40000 ] && break
    echo "shot $1 came out dark ($sz bytes), retrying"
    adb shell am force-stop $PKG
  done
  echo "shot $1"
}

shot sg-1-morning-adhkar 120208002026.00   # 08:00: inside Fajr+15m..Asr-15m, untouched set
shot sg-2-prayer-prep    120209342026.00   # Dhuhr-10m: "get ready"
shot sg-3-prayer-now     120209442026.00   # Dhuhr exactly: "it is time"
shot sg-4-wird-now       120220052026.00   # 20:05: wird time is 20:00, Quran not opened
shot sg-5-kahf-friday    120408002026.00   # Friday Dec 4, Al-Kahf not read
shot sg-6-quran-fallback 120302002026.00   # pre-dawn, yesterday's evening adhkar finished

ls -l "$OUT"
