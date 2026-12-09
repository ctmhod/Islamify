#!/usr/bin/env bash
# Azkar/quran/fast reminder notifications must be alerting (importance DEFAULT) on the phone's
# default notification sound. The old LOW *_silent channels must be deleted on upgrade.
# Phase 1 installs the previous release's Reminders.kt to create the old channels, phase 2
# upgrades to the new build and checks the channels and the posted notifications.
set -uo pipefail
SHOTS=./shots; mkdir -p "$SHOTS"; : > "$SHOTS/results.txt"
PKG=com.ctmhod.islamify
shot() { adb shell screencap -p /sdcard/s.png; adb pull /sdcard/s.png "$SHOTS/$1" >/dev/null; echo "shot $1"; }
ok() { if eval "$2"; then echo "PASS $1" | tee -a "$SHOTS/results.txt"; else echo "FAIL $1" | tee -a "$SHOTS/results.txt"; fi; }

echo "== phase 1: old build creates the LOW silent channels"
cp app/src/main/java/com/ctmhod/islamify/Reminders.kt /tmp/Reminders.new.kt
git show origin/main:app/src/main/java/com/ctmhod/islamify/Reminders.kt > app/src/main/java/com/ctmhod/islamify/Reminders.kt
bash ./gradlew assembleDebug -q
adb install -r app/build/outputs/apk/debug/app-x86_64-debug.apk 2>&1 | tail -1 | tee -a "$SHOTS/results.txt"
adb root >/dev/null; sleep 2
adb shell pm grant $PKG android.permission.POST_NOTIFICATIONS
adb shell am start -n $PKG/.MainActivity >/dev/null; sleep 6
adb shell dumpsys notification --noredact > "$SHOTS/notif-old.txt"
ok "old build created LOW adhkar channel" 'grep "mId=.rma_adhkar_silent" "$SHOTS/notif-old.txt" | grep -m1 -q "mImportance=2"'

echo "== phase 2: upgrade to the new build"
cp /tmp/Reminders.new.kt app/src/main/java/com/ctmhod/islamify/Reminders.kt
bash ./gradlew assembleDebug -q
adb install -r app/build/outputs/apk/debug/app-x86_64-debug.apk 2>&1 | tail -1 | tee -a "$SHOTS/results.txt"
adb shell am start -n $PKG/.MainActivity >/dev/null; sleep 6

echo "== fire wake-up, morning and quran reminders"
for k in wake_up morning quran; do
  adb shell am broadcast -n $PKG/.ReminderReceiver --es kind $k 2>&1 | tail -1 | tee -a "$SHOTS/results.txt"
  sleep 2
done
sleep 4
adb shell dumpsys notification --noredact > "$SHOTS/notif-new.txt"

for ch in rma_adhkar_def rma_quran_def rma_fast_def; do
  ok "$ch importance DEFAULT (3)" "grep \"mId=.$ch\" $SHOTS/notif-new.txt | grep -m1 -q \"mImportance=3\""
  ok "$ch uses the phone default sound" "grep \"mId=.$ch\" $SHOTS/notif-new.txt | grep -m1 -q \"mSound=content://settings/system/notification_sound\""
done
for ch in rma_adhkar_silent rma_quran_silent rma_fast_silent; do
  ok "old $ch deleted" "! grep \"mId=.$ch\" $SHOTS/notif-new.txt | grep -q \"mDeleted=false\""
done
ok "adhan channel untouched" "grep \"mId=.adhan_fgs2\" $SHOTS/notif-new.txt | grep -m1 -q \"mImportance=3\""
ok "wake-up reminder posted alerting" 'grep "id=207 " $SHOTS/notif-new.txt | grep -m1 -q importance=3'
ok "morning reminder posted alerting" 'grep "id=200 " $SHOTS/notif-new.txt | grep -m1 -q importance=3'
ok "quran reminder posted alerting" 'grep "id=202 " $SHOTS/notif-new.txt | grep -m1 -q importance=3'

adb shell cmd statusbar expand-notifications; sleep 2
shot d01-shade
adb shell cmd statusbar collapse; sleep 1

echo "== settings sheet shows the Default sound chip"
dump() { adb shell rm -f /sdcard/ui.xml >/dev/null 2>&1; rm -f /tmp/ui.xml; adb shell uiautomator dump /sdcard/ui.xml >>"$SHOTS/dump.log" 2>&1; adb pull /sdcard/ui.xml /tmp/ui.xml >/dev/null 2>&1; }
tap_text() {
  dump
  c=$(python3 - "$1" <<'PY'
import re,sys
x=open('/tmp/ui.xml',encoding='utf-8',errors='ignore').read()
for m in re.finditer(r'<node[^>]*?text="([^"]*)"[^>]*?bounds="\[(\d+),(\d+)\]\[(\d+),(\d+)\]"',x):
    if sys.argv[1] in m.group(1):
        print((int(m.group(2))+int(m.group(4)))//2,(int(m.group(3))+int(m.group(5)))//2);break
PY
)
  if [ -n "$c" ]; then adb shell input tap $c; echo "tapped '$1' at $c"; return 0; fi
  echo "NOT FOUND '$1'"; return 1
}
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
skipob() { tap_text "Continue"; sleep 1; tap_text "Skip"; sleep 1; tap_text "Skip"; sleep 1; tap_text "Start"; sleep 3; }
adb shell am start -n $PKG/.MainActivity >/dev/null; sleep 4
skipob
tap_desc tab_tools; sleep 1
tap_desc tools_settings; sleep 2
SH=$(adb shell wm size | tr -d '\r' | grep -o '[0-9]*$')
SW=$(adb shell wm size | tr -d '\r' | grep -o '^[0-9]*')
for i in 1 2 3 4 5; do
  dump
  y=$(python3 -c "
import re,sys
x=open('/tmp/ui.xml',encoding='utf-8',errors='ignore').read()
for m in re.finditer(r'<node[^>]*?text=\"([^\"]*)\"[^>]*?bounds=\"\[(\d+),(\d+)\]\[(\d+),(\d+)\]\"',x):
    if m.group(1)=='Adhkar alerts':
        print((int(m.group(3))+int(m.group(5)))//2);break
")
  if [ -n "$y" ]; then
    if [ "$y" -gt $((SH*4/5)) ]; then
      adb shell input swipe $((SW/2)) $((SH/2)) $((SW/2)) $((SH/2 - SH/6)) 500 >/dev/null; sleep 1
    else
      x=$(python3 -c "
import re,sys
x=open('/tmp/ui.xml',encoding='utf-8',errors='ignore').read()
for m in re.finditer(r'<node[^>]*?text=\"([^\"]*)\"[^>]*?bounds=\"\[(\d+),(\d+)\]\[(\d+),(\d+)\]\"',x):
    if m.group(1)=='Adhkar alerts':
        print((int(m.group(2))+int(m.group(4)))//2);break
")
      adb shell input tap $x $y; echo "tapped Adhkar alerts at $x,$y"; sleep 2; break
    fi
  else
    adb shell input swipe $((SW/2)) $((SH/2)) $((SW/2)) $((SH/2 - SH/6)) 500 >/dev/null; sleep 1
  fi
done
shot d02-adhkar-sheet
dump; grep -q "Default" /tmp/ui.xml && echo "PASS adhkar sheet shows Default chip" | tee -a "$SHOTS/results.txt" || echo "FAIL adhkar sheet shows Default chip" | tee -a "$SHOTS/results.txt"
grep -c PASS "$SHOTS/results.txt" | xargs echo "passes:"
grep -c FAIL "$SHOTS/results.txt" | xargs echo "fails:"
