#!/usr/bin/env bash
# Notification delivery QA (API 29 + API 36): prove that a scheduled reminder
# actually turns into a posted notification. The Quran reminder is set two
# minutes into the future through the app's own prefs, the app schedules its
# alarms on launch, and we then check the AlarmManager entry, the posted
# NotificationRecord and the visible shade.
set -uo pipefail
SHOTS=./shots; mkdir -p "$SHOTS"; : > "$SHOTS/results.txt"
PKG=com.ctmhod.islamify
shot() { adb shell screencap -p /sdcard/s.png; adb pull /sdcard/s.png "$SHOTS/$1" >/dev/null; echo "shot $1"; }
check() { if "${@:2}"; then echo "PASS $1" | tee -a "$SHOTS/results.txt"; else echo "FAIL $1" | tee -a "$SHOTS/results.txt"; fi; }

echo "== Notification delivery (API $(adb shell getprop ro.build.version.sdk | tr -d '\r'))"
adb install -r app/build/outputs/apk/debug/app-universal-debug.apk | tee -a "$SHOTS/results.txt"

SDK=$(adb shell getprop ro.build.version.sdk | tr -d '\r')
if [ "$SDK" -ge 33 ]; then adb shell pm grant $PKG android.permission.POST_NOTIFICATIONS; fi

# onboarded with default reminders on; Quran reminder two minutes from now (device clock)
H=$(adb shell date '+%H' | tr -d '\r'); M=$(adb shell date '+%M' | tr -d '\r')
QM=$(( (10#$H * 60 + 10#$M + 2) % 1440 ))
echo "device time $H:$M, quran reminder at minute $QM"
adb shell run-as $PKG mkdir -p /data/data/$PKG/shared_prefs
printf "<?xml version='1.0' encoding='utf-8' standalone='yes' ?>\n<map>\n    <boolean name=\"onboarded\" value=\"true\" />\n    <int name=\"quran_min\" value=\"%d\" />\n</map>\n" "$QM" > /tmp/prefs.xml
adb shell run-as $PKG sh -c "cat > /data/data/$PKG/shared_prefs/islamify.xml" < /tmp/prefs.xml
adb shell run-as $PKG cat /data/data/$PKG/shared_prefs/islamify.xml | tee -a "$SHOTS/results.txt"

adb shell am start -n $PKG/.MainActivity >/dev/null; sleep 6
shot home.png

# 1: the alarm is really scheduled with AlarmManager
adb shell dumpsys alarm > "$SHOTS/dumpsys-alarm.txt" 2>&1
check "N1 alarm scheduled for app" grep -q "$PKG" "$SHOTS/dumpsys-alarm.txt"

# 2: notification channels exist
adb shell dumpsys notification > "$SHOTS/dumpsys-channels.txt" 2>&1
check "N2 reminder channels created" grep -q 'rma_quran_silent' "$SHOTS/dumpsys-channels.txt"

# wait for the reminder to fire (2 min lead + 90 s margin)
sleep 210

adb shell dumpsys notification > "$SHOTS/dumpsys-notification.txt" 2>&1
check "N3 notification posted to the shade" grep -q 'NotificationRecord' "$SHOTS/dumpsys-notification.txt"
grep -c "$PKG" "$SHOTS/dumpsys-notification.txt" | tee -a "$SHOTS/results.txt"
check "N4 posted notification belongs to Islamify" grep -q "pkg=$PKG" "$SHOTS/dumpsys-notification.txt"

adb shell cmd statusbar expand-notifications >/dev/null 2>&1; sleep 2
shot shade.png

# app-side error log (notify/schedule failures land here)
adb shell run-as $PKG cat /data/data/$PKG/files/error.log > "$SHOTS/error.log" 2>/dev/null || true
check "N5 no errors logged" sh -c "! grep -q . '$SHOTS/error.log'"

echo "done"
! grep -q '^FAIL' "$SHOTS/results.txt"
