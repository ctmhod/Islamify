#!/usr/bin/env bash
SHOTS=./shots; mkdir -p "$SHOTS"; : > "$SHOTS/results.txt"
F=com.ctmhod.islamify; L=com.ctmhod.islamify.lite
dump() { adb shell rm -f /sdcard/ui.xml >/dev/null 2>&1; adb shell uiautomator dump /sdcard/ui.xml >/dev/null 2>&1; adb pull /sdcard/ui.xml /tmp/ui.xml >/dev/null 2>&1; }
adb root >/dev/null 2>&1; sleep 3
adb install -r app/build/outputs/apk/debug/app-universal-debug.apk >/dev/null
adb install -r lite/build/outputs/apk/debug/lite-debug.apk >/dev/null
for P in $F $L; do adb shell monkey -p $P -c android.intent.category.LAUNCHER 1 >/dev/null 2>&1; sleep 4; adb shell am force-stop $P; done
for K in full:$F lite:$L; do
  k=${K%%:*}; P=${K##*:}
  cat > /tmp/prefs.xml <<XML
<?xml version='1.0' encoding='utf-8' standalone='yes' ?>
<map><boolean name="onboarded" value="true" /><string name="lang">ar</string></map>
XML
  adb push /tmp/prefs.xml /data/local/tmp/islamify-prefs.xml >/dev/null
  adb shell run-as $P cp /data/local/tmp/islamify-prefs.xml shared_prefs/islamify.xml
  adb shell am force-stop $P; sleep 1; adb logcat -c
  adb shell am start -n $P/com.ctmhod.islamify.QuranActivity --ei n 2 >/dev/null; sleep 4
  for i in 1 2 3 4; do adb shell input swipe 160 560 160 160 300; sleep 1; done
  adb shell screencap -p /sdcard/s.png; adb pull /sdcard/s.png "$SHOTS/$k-before.png" >/dev/null
  dump; c=$(python3 - <<'PY'
import re
x=open('/tmp/ui.xml',encoding='utf-8',errors='ignore').read()
m=re.search(r'content-desc="reader_mode"[^>]*?bounds="\[(\d+),(\d+)\]\[(\d+),(\d+)\]"',x)
print((int(m.group(1))+int(m.group(3)))//2,(int(m.group(2))+int(m.group(4)))//2) if m else print("")
PY
)
  echo "toggle at '$c'"
  adb shell input tap $c; sleep 4
  adb shell screencap -p /sdcard/s.png; adb pull /sdcard/s.png "$SHOTS/$k-after.png" >/dev/null
  adb logcat -d -s QuranScroll | tee "$SHOTS/log-$k.txt"
  python3 - $k <<'PY' | tee -a "$SHOTS/results.txt"
import re,sys
t=open(f"shots/log-{sys.argv[1]}.txt").read()
s=re.search(r'save (-?\d+)',t); r=re.search(r'restore (\d+) actual (\d+)',t)
ok=bool(s and r and int(s.group(1))>300 and abs(int(r.group(2))-int(s.group(1)))<=2)
print(("PASS" if ok else "FAIL"),"qscroll",sys.argv[1],s.group(1) if s else None,r.groups() if r else None)
PY
done
! grep -q FAIL "$SHOTS/results.txt"
