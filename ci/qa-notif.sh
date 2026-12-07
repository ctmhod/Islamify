#!/usr/bin/env bash
# Notification delivery QA (API 29 + API 36) with Mahmoud's exact settings
# (prayer alerts on for all prayers, reminder type Voice, muezzin 12, short
# adhan clip, "prayer approaching" 15 min on, "iqama" 5 min on): prove the
# whole pipeline - alarm scheduled, receiver fired, notification posted.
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

# Mahmoud's exact reminder setup, plus the Quran reminder two minutes ahead
H=$(adb shell date '+%H' | tr -d '\r'); M=$(adb shell date '+%M' | tr -d '\r')
QM=$(( (10#$H * 60 + 10#$M + 2) % 1440 ))
echo "device time $H:$M, quran reminder at minute $QM"
adb shell run-as $PKG mkdir -p /data/data/$PKG/shared_prefs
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
adb shell run-as $PKG sh -c "cat > /data/data/$PKG/shared_prefs/islamify.xml" < /tmp/prefs.xml
adb shell run-as $PKG cat /data/data/$PKG/shared_prefs/islamify.xml | tee -a "$SHOTS/results.txt"

adb shell am start -n $PKG/.MainActivity >/dev/null; sleep 6
shot home.png

# 1: alarms really scheduled with AlarmManager
adb shell dumpsys alarm > "$SHOTS/dumpsys-alarm.txt" 2>&1
check "N1 alarms scheduled for app" grep -q "$PKG" "$SHOTS/dumpsys-alarm.txt"
grep -A2 "$PKG" "$SHOTS/dumpsys-alarm.txt" | head -30 >> "$SHOTS/results.txt" || true

# 2: notification channels exist, voice channel for maghrib included
adb shell dumpsys notification > "$SHOTS/dumpsys-channels.txt" 2>&1
check "N2 voice prayer channel created" grep -q 'rma_prayer_voice_maghrib' "$SHOTS/dumpsys-channels.txt"
check "N3 quran channel created" grep -q 'rma_quran_silent' "$SHOTS/dumpsys-channels.txt"

# 3: fire each reminder kind straight at the receiver, as AlarmManager would
for kind in prayer approach iqama; do
  adb shell am broadcast -n $PKG/.ReminderReceiver --es kind $kind --es extra maghrib >/dev/null 2>&1
  sleep 3
done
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
adb shell run-as $PKG cat /data/data/$PKG/files/error.log > "$SHOTS/error.log" 2>/dev/null || true
check "N7 no errors logged" sh -c "! grep -q . '$SHOTS/error.log'"

echo "done"
! grep -q '^FAIL' "$SHOTS/results.txt"
