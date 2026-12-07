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
adb shell appops set $PKG SYSTEM_ALERT_WINDOW deny >/dev/null 2>&1 || true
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

MODE=${MODE:-unlocked}
echo "== MODE=$MODE overlay denied" | tee -a "$SHOTS/results.txt"
adb shell appops get $PKG SYSTEM_ALERT_WINDOW 2>&1 | head -2 | tee -a "$SHOTS/results.txt"
adb shell dumpsys package $PKG | grep -i "USE_FULL_SCREEN_INTENT" | head -2 | tee -a "$SHOTS/results.txt"
adb shell appops get $PKG USE_FULL_SCREEN_INTENT 2>&1 | head -2 | tee -a "$SHOTS/results.txt"
if [ "$MODE" = locked ]; then
  adb shell locksettings set-pin 1234 2>&1 | tee -a "$SHOTS/results.txt"
  adb shell input keyevent KEYCODE_HOME; sleep 1
  adb shell input keyevent KEYCODE_POWER; sleep 2
  shot screen-off-before.png
else
  adb shell am start -a android.settings.SETTINGS >/dev/null 2>&1; sleep 3   # "another app" in the foreground
  shot other-app-before.png
fi
sleep 95
for n in $(seq 1 22); do shot "adhan-$MODE-$n.png"; adb shell dumpsys window | grep -E "mCurrentFocus|mDreamingLockscreen|isKeyguardShowing" | head -3 | tee -a "$SHOTS/results.txt"; sleep 3; done
adb shell dumpsys notification > "$SHOTS/dumpsys-notification.txt" 2>&1
grep -n "fullScreenIntent\|id=203\|rma_prayer_voiceh_maghrib\|importance" "$SHOTS/dumpsys-notification.txt" | head -20 | tee -a "$SHOTS/results.txt"
check "adhan notification posted" grep -q 'id=203 ' "$SHOTS/dumpsys-notification.txt"
check "adhan notification is on a HIGH importance channel (heads-up + full-screen)" grep -q 'id=203 .*importance=4' "$SHOTS/dumpsys-notification.txt"
adb logcat -d -v brief > "$SHOTS/logcat.txt" 2>&1 || true
! grep -q '^FAIL' "$SHOTS/results.txt"
