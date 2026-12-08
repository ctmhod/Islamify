#!/usr/bin/env bash
# Adhan service notification must be in an alerting (importance >= DEFAULT) channel, with a Stop action, and no channel sound.
set -uo pipefail
SHOTS=./shots; mkdir -p "$SHOTS"; : > "$SHOTS/results.txt"
PKG=com.ctmhod.islamify
adb install -r app/build/outputs/apk/debug/app-x86_64-debug.apk 2>&1 | tail -1 | tee -a "$SHOTS/results.txt"
adb root >/dev/null; sleep 2
adb shell pm grant $PKG android.permission.POST_NOTIFICATIONS
adb shell am start -n $PKG/.MainActivity >/dev/null; sleep 6
adb shell am start-foreground-service -n $PKG/.AdhanService --ei muezzin 1 --es title "Maghrib" 2>&1 | tee -a "$SHOTS/results.txt"
sleep 5
adb shell dumpsys notification --noredact > "$SHOTS/notif-dump.txt"
adb shell cmd statusbar expand-notifications; sleep 2
adb shell screencap -p /sdcard/s.png; adb pull /sdcard/s.png "$SHOTS/d01-shade.png" >/dev/null
adb shell dumpsys notification | grep -A4 "adhan_fgs" | head -30 > "$SHOTS/chan.txt"
ok() { if eval "$2"; then echo "PASS $1" | tee -a "$SHOTS/results.txt"; else echo "FAIL $1" | tee -a "$SHOTS/results.txt"; fi; }
IMP=$(grep -o "id=adhan_fgs2[^}]*importance=[0-9]" "$SHOTS/notif-dump.txt" | head -1 | grep -o "importance=[0-9]" | head -1)
echo "importance: $IMP" | tee -a "$SHOTS/results.txt"
ok "adhan channel importance >= 3" 'grep -q "id=1500.*importance=3" "$SHOTS/notif-dump.txt"'
ok "old adhan_fgs LOW channel gone" '! grep -q "id=adhan_fgs " "$SHOTS/notif-dump.txt"'
ok "notification posted with Stop action" 'grep -q "actions=1\|Stop" "$SHOTS/notif-dump.txt"'
ok "audio playing on alarm stream" 'adb shell dumpsys audio | grep -qi "USAGE_ALARM"'
