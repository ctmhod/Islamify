#!/usr/bin/env bash
# Notification delivery QA (API 29 + API 36), Mahmoud's exact scenario:
# a city (Cairo), his settings (voice adhan, muezzin 12, approach 15 min,
# iqama 5 min), then the emulator clock is set to 2 minutes before the real
# computed maghrib and we watch the adhan notification fire on its own.
# Also: direct-broadcast approach reminder, timed quran reminder, channels,
# alarms, error log. Optional: APK_URL env = install-test that release APK last.
set -uo pipefail
SHOTS=./shots; mkdir -p "$SHOTS"; : > "$SHOTS/results.txt"
PKG=com.ctmhod.islamify
shot() { adb shell screencap -p /sdcard/s.png; adb pull /sdcard/s.png "$SHOTS/$1" >/dev/null; echo "shot $1"; }
check() { if "${@:2}"; then echo "PASS $1" | tee -a "$SHOTS/results.txt"; else echo "FAIL $1" | tee -a "$SHOTS/results.txt"; fi; }
recs() { grep "NotificationRecord(.*pkg=$PKG" "$1" 2>/dev/null || true; }

echo "== Notification delivery (API $(adb shell getprop ro.build.version.sdk | tr -d '\r'))"
adb install -r app/build/outputs/apk/debug/app-arm64-v8a-debug.apk | tee -a "$SHOTS/results.txt"

SDK=$(adb shell getprop ro.build.version.sdk | tr -d '\r')
if [ "$SDK" -ge 33 ]; then adb shell pm grant $PKG android.permission.POST_NOTIFICATIONS; fi
adb shell appops set $PKG SYSTEM_ALERT_WINDOW allow >/dev/null 2>&1 || true
adb shell appops set $PKG SCHEDULE_EXACT_ALARM allow >/dev/null 2>&1 || true
adb shell appops get $PKG SYSTEM_ALERT_WINDOW 2>&1 | head -2 | tee -a "$SHOTS/results.txt"
adb shell wm dismiss-keyguard >/dev/null 2>&1 || true

# root: deterministic clock + prefs seeding
adb root >/dev/null 2>&1 || true
sleep 2
adb wait-for-device

# set the clock to 2 minutes before real computed maghrib in Cairo
eval "$(python3 ci/prayertimes.py 30.0444 31.2357 Africa/Cairo)"
echo "computed maghrib (Cairo) $MAGHRIB, setting clock to $DATE_ARG, quran reminder at minute $QURAN_MIN" | tee -a "$SHOTS/results.txt"
adb shell setprop persist.sys.timezone Africa/Cairo
adb shell cmd alarm set-timezone Africa/Cairo >/dev/null 2>&1 || adb shell service call alarm 3 s16 Africa/Cairo >/dev/null 2>&1 || true
adb shell getprop persist.sys.timezone | tee -a "$SHOTS/results.txt"
adb shell "date $DATE_ARG" | tee -a "$SHOTS/results.txt"
sleep 1

# Mahmoud's exact reminder setup + Cairo as the city
printf "%s\n" \
  "<?xml version='1.0' encoding='utf-8' standalone='yes' ?>" \
  "<map>" \
  "    <boolean name=\"onboarded\" value=\"true\" />" \
  "    <string name=\"city_name\">Cairo</string>" \
  "    <long name=\"city_lat\" value=\"$CITY_LAT_BITS\" />" \
  "    <long name=\"city_lon\" value=\"$CITY_LON_BITS\" />" \
  "    <string name=\"city_tz\">Africa/Cairo</string>" \
  "    <string name=\"city_method\">EGY</string>" \
  "    <int name=\"quran_min\" value=\"$QURAN_MIN\" />" \
  "    <int name=\"remtype_prayer\" value=\"1\" />" \
  "    <int name=\"muezzin\" value=\"12\" />" \
  "    <boolean name=\"adhan_screen\" value=\"true\" />" \
  "    <boolean name=\"approach_on\" value=\"true\" />" \
  "    <int name=\"approach_min\" value=\"15\" />" \
  "    <boolean name=\"iqama_on\" value=\"true\" />" \
  "    <int name=\"iqama_min\" value=\"5\" />" \
  "</map>" > /tmp/prefs.xml
adb shell "mkdir -p /data/data/$PKG/shared_prefs"
adb push /tmp/prefs.xml /data/data/$PKG/shared_prefs/islamify.xml
AUID=$(adb shell stat -c '%u' /data/data/$PKG | tr -d '\r')
adb shell "chown $AUID.$AUID /data/data/$PKG/shared_prefs/islamify.xml; chmod 660 /data/data/$PKG/shared_prefs/islamify.xml"
adb shell "cat /data/data/$PKG/shared_prefs/islamify.xml" | grep -q 'onboarded' || { echo "FAIL N0 prefs seeding failed" | tee -a "$SHOTS/results.txt"; exit 1; }
adb shell am force-stop $PKG

adb logcat -c 2>/dev/null || true
adb shell am start -n $PKG/.MainActivity >/dev/null; sleep 6
shot home.png
adb shell "cat /data/data/$PKG/shared_prefs/islamify.xml" > "$SHOTS/prefs-after-launch.txt" 2>&1 || true

# 1: alarms really scheduled with AlarmManager
adb shell dumpsys alarm > "$SHOTS/dumpsys-alarm.txt" 2>&1
check "N1 alarms scheduled for app" grep -q "$PKG" "$SHOTS/dumpsys-alarm.txt"
grep -A2 "$PKG" "$SHOTS/dumpsys-alarm.txt" | head -30 >> "$SHOTS/results.txt" || true
if grep -A2 "$PKG.*ReminderReceiver" "$SHOTS/dumpsys-alarm.txt" | grep -q 'window=+0ms'; then
  echo "INFO exact alarms in use" | tee -a "$SHOTS/results.txt"
else
  echo "INFO alarms carry a batching window (inexact)" | tee -a "$SHOTS/results.txt"
fi

# 2: notification channels exist, voice channel for maghrib included
for i in 1 2 3 4 5 6 7 8; do adb shell dumpsys notification > "$SHOTS/dumpsys-channels.txt" 2>&1; grep -q rma_quran_silent "$SHOTS/dumpsys-channels.txt" && grep -q rma_prayer_voiceh_maghrib "$SHOTS/dumpsys-channels.txt" && break; sleep 4; done
check "N2 voice prayer channel created" grep -q 'rma_prayer_voiceh_maghrib' "$SHOTS/dumpsys-channels.txt"
check "N3 quran channel created" grep -q 'rma_quran_silent' "$SHOTS/dumpsys-channels.txt"

# 3: wait for the real timed reminders: adhan at maghrib (+2min), quran (+4min), iqama (+7min).
# Go home first: the adhan screen must appear over other apps, not over Islamify itself.
echo "waiting for maghrib adhan + quran + iqama timed reminders (~7.5 min)..." | tee -a "$SHOTS/results.txt"
adb shell input keyevent KEYCODE_HOME >/dev/null 2>&1 || true
sleep 150
shot adhan-overlay.png
adb shell dumpsys window windows > "$SHOTS/windows.txt" 2>&1; grep -i "islamify" "$SHOTS/windows.txt" | head -4 | tee -a "$SHOTS/results.txt"
python3 - "$SHOTS/adhan-overlay.png" > "$SHOTS/overlay-pixels.txt" 2>&1 <<'PYEOF'
import sys
from PIL import Image, ImageStat
im = Image.open(sys.argv[1]).convert("RGB")
st = ImageStat.Stat(im)
print("mean", [round(m,1) for m in st.mean], "stddev", [round(d,1) for d in st.stddev])
# the adhan screen is one calm cream card page: bright overall, low variance;
# a launcher or app page behind it would be far busier
bright = sum(st.mean) / 3 > 175
calm = sum(st.stddev) / 3 < 60
print("overlay:", "shown" if (bright and calm) else "NOT shown")
PYEOF
cat "$SHOTS/overlay-pixels.txt" | tee -a "$SHOTS/results.txt"
check "N10 adhan screen shown over apps" grep -q 'overlay: shown' "$SHOTS/overlay-pixels.txt"
sleep 315
adb shell dumpsys notification > "$SHOTS/dumpsys-notification.txt" 2>&1
recs "$SHOTS/dumpsys-notification.txt" | tee -a "$SHOTS/results.txt"
check "N8 timed maghrib ADHAN notification fired" grep -q 'id=203 .*channel=rma_prayer_voiceh_maghrib' "$SHOTS/dumpsys-notification.txt"
check "N6 timed quran reminder fired" grep -q 'id=202 ' "$SHOTS/dumpsys-notification.txt"
check "N9 timed iqama notification fired" grep -q 'id=205 .*channel=rma_iqama_voice_maghrib' "$SHOTS/dumpsys-notification.txt"

adb shell cmd statusbar expand-notifications >/dev/null 2>&1; sleep 2
shot shade-timed.png
adb shell input keyevent 4 >/dev/null 2>&1 || true

# 4: approach reminder fired straight at the receiver, as AlarmManager would
adb shell am broadcast -n $PKG/.ReminderReceiver --es kind approach --es extra maghrib >/dev/null 2>&1
sleep 3
adb logcat -d -v brief > "$SHOTS/logcat.txt" 2>&1 || true
adb shell dumpsys notification > "$SHOTS/dumpsys-notification2.txt" 2>&1
recs "$SHOTS/dumpsys-notification2.txt" | tee -a "$SHOTS/results.txt"
check "N5 approach notification posted" grep -q 'id=204 .*channel=rma_approach_voice_maghrib' "$SHOTS/dumpsys-notification2.txt"
adb shell cmd statusbar expand-notifications >/dev/null 2>&1; sleep 2
shot shade.png
adb shell input keyevent 4 >/dev/null 2>&1 || true

# app-side error log (notify/schedule failures land here)
adb shell "cat /data/data/$PKG/files/error.log" > "$SHOTS/error.log" 2>/dev/null || true
check "N7 no errors logged" sh -c "! grep -q . '$SHOTS/error.log'"

# 5: optional release APK install test (runs last: it replaces the debug app)
if [ -n "${APK_URL:-}" ]; then
  echo "== Release install test: $APK_URL" | tee -a "$SHOTS/results.txt"
  curl -sL "$APK_URL" -o /tmp/rel.apk && ls -la /tmp/rel.apk | tee -a "$SHOTS/results.txt"
  AAPT=$(ls "$ANDROID_HOME"/build-tools/*/aapt 2>/dev/null | sort -V | tail -1)
  if [ -n "$AAPT" ]; then "$AAPT" dump badging /tmp/rel.apk 2>&1 | head -6 | tee "$SHOTS/release-badging.txt" -a "$SHOTS/results.txt"; fi
  adb uninstall $PKG >/dev/null 2>&1 || true
  OUT=$(adb install /tmp/rel.apk 2>&1); echo "$OUT" | tee "$SHOTS/release-install.txt" -a "$SHOTS/results.txt"
  check "R1 release APK installs" grep -q Success "$SHOTS/release-install.txt"
  adb shell monkey -p $PKG -c android.intent.category.LAUNCHER 1 >/dev/null 2>&1 || true
  sleep 6
  shot release-home.png
fi

echo "done"
! grep -q '^FAIL' "$SHOTS/results.txt"
