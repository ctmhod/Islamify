#!/usr/bin/env bash
# Notification delivery QA (API 29 + API 36) with Mahmoud's exact settings
# (prayer alerts on for all prayers, reminder type Voice, muezzin 12, short
# adhan clip, "prayer approaching" 15 min on, "iqama" 5 min on): prove the
# whole pipeline - alarm scheduled, receiver fired, notification posted.
# Optional: APK_URL env = also install-test that release APK at the end.
set -uo pipefail
SHOTS=./shots; mkdir -p "$SHOTS"; : > "$SHOTS/results.txt"
PKG=com.ctmhod.islamify
shot() { adb shell screencap -p /sdcard/s.png; adb pull /sdcard/s.png "$SHOTS/$1" >/dev/null; echo "shot $1"; }
check() { if "${@:2}"; then echo "PASS $1" | tee -a "$SHOTS/results.txt"; else echo "FAIL $1" | tee -a "$SHOTS/results.txt"; fi; }

echo "== Notification delivery (API $(adb shell getprop ro.build.version.sdk | tr -d '\r'))"
adb install -r app/build/outputs/apk/debug/app-universal-debug.apk | tee -a "$SHOTS/results.txt"

SDK=$(adb shell getprop ro.build.version.sdk | tr -d '\r')
if [ "$SDK" -ge 33 ]; then adb shell pm grant $PKG android.permission.POST_NOTIFICATIONS; fi
adb shell wm dismiss-keyguard >/dev/null 2>&1 || true

# root: deterministic prefs seeding (run-as is flaky on some emulator images)
adb root >/dev/null 2>&1 || true
sleep 2
adb wait-for-device

# Mahmoud's exact reminder setup, plus the Quran reminder two minutes ahead
H=$(adb shell date '+%H' | tr -d '\r'); M=$(adb shell date '+%M' | tr -d '\r')
QM=$(( (10#$H * 60 + 10#$M + 2) % 1440 ))
echo "device time $H:$M, quran reminder at minute $QM" | tee -a "$SHOTS/results.txt"
printf "%s\n" \
  "<?xml version='1.0' encoding='utf-8' standalone='yes' ?>" \
  "<map>" \
  "    <boolean name=\"onboarded\" value=\"true\" />" \
  "    <int name=\"quran_min\" value=\"$QM\" />" \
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
adb shell "cat /data/data/$PKG/shared_prefs/islamify.xml" | tee -a "$SHOTS/results.txt"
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
# exactness: an exact alarm has no batching window
if grep -A2 "$PKG.*ReminderReceiver" "$SHOTS/dumpsys-alarm.txt" | grep -q 'window=+0ms'; then
  echo "INFO exact alarms in use" | tee -a "$SHOTS/results.txt"
else
  echo "INFO alarms carry a batching window (inexact)" | tee -a "$SHOTS/results.txt"
fi

# 2: notification channels exist, voice channel for maghrib included
adb shell dumpsys notification > "$SHOTS/dumpsys-channels.txt" 2>&1
check "N2 voice prayer channel created" grep -q 'rma_prayer_voice_maghrib' "$SHOTS/dumpsys-channels.txt"
check "N3 quran channel created" grep -q 'rma_quran_silent' "$SHOTS/dumpsys-channels.txt"

# 3: fire each reminder kind straight at the receiver, as AlarmManager would
for kind in prayer approach iqama; do
  adb shell am broadcast -n $PKG/.ReminderReceiver --es kind $kind --es extra maghrib >/dev/null 2>&1
  sleep 3
done
adb logcat -d -v brief > "$SHOTS/logcat.txt" 2>&1 || true
adb shell dumpsys notification > "$SHOTS/dumpsys-notification.txt" 2>&1
check "N4 prayer notification posted" grep -q "pkg=$PKG" "$SHOTS/dumpsys-notification.txt"
COUNT=$(grep -c "NotificationRecord(.*pkg=$PKG" "$SHOTS/dumpsys-notification.txt" || true)
echo "posted notifications for $PKG: $COUNT" | tee -a "$SHOTS/results.txt"
check "N5 prayer+approach+iqama all posted" sh -c "[ '$COUNT' -ge 3 ]"

adb shell cmd statusbar expand-notifications >/dev/null 2>&1; sleep 2
shot shade.png
adb shell input keyevent 4 >/dev/null 2>&1 || true

# 4: the timed Quran reminder fires on its own in about two minutes
BEFORE=$COUNT
sleep 210
adb shell dumpsys notification > "$SHOTS/dumpsys-notification2.txt" 2>&1
AFTER=$(grep -c "NotificationRecord(.*pkg=$PKG" "$SHOTS/dumpsys-notification2.txt" || true)
echo "after timer: $AFTER" | tee -a "$SHOTS/results.txt"
check "N6 timed quran reminder fired" sh -c "[ '$AFTER' -gt '$BEFORE' ]"
adb shell cmd statusbar expand-notifications >/dev/null 2>&1; sleep 2
shot shade-timed.png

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
  OUT=$(adb install /tmp/rel.apk 2>&1); echo "$OUT" | tee -a "$SHOTS/results.txt"
  check "R1 release APK installs" sh -c "echo \"\$OUT\" | grep -q Success"
  adb shell monkey -p $PKG -c android.intent.category.LAUNCHER 1 >/dev/null 2>&1 || true
  sleep 6
  shot release-home.png
fi

echo "done"
! grep -q '^FAIL' "$SHOTS/results.txt"
