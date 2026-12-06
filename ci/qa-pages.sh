#!/usr/bin/env bash
SHOTS=./shots; mkdir -p "$SHOTS"; : > "$SHOTS/results.txt"
P=com.ctmhod.islamify
adb root >/dev/null 2>&1; sleep 3
adb install -r app/build/outputs/apk/debug/app-universal-debug.apk >/dev/null
adb shell monkey -p $P -c android.intent.category.LAUNCHER 1 >/dev/null 2>&1; sleep 4; adb shell am force-stop $P
setlang() {
  cat > /tmp/prefs.xml <<XML
<?xml version='1.0' encoding='utf-8' standalone='yes' ?>
<map><boolean name="onboarded" value="true" /><string name="lang">$1</string></map>
XML
  adb push /tmp/prefs.xml /data/local/tmp/islamify-prefs.xml >/dev/null
  adb shell run-as $P cp /data/local/tmp/islamify-prefs.xml shared_prefs/islamify.xml
}
shot() { adb shell screencap -p /sdcard/s.png; adb pull /sdcard/s.png "$SHOTS/$1.png" >/dev/null; }
open() { adb shell am force-stop $P; sleep 1; adb shell am start -n $P/com.ctmhod.islamify.QuranActivity "$@" >/dev/null; sleep 4; }
texts() { adb shell rm -f /sdcard/ui.xml; adb shell uiautomator dump /sdcard/ui.xml >/dev/null 2>&1; adb pull /sdcard/ui.xml /tmp/ui.xml >/dev/null 2>&1; python3 -c "
import re;x=open('/tmp/ui.xml',encoding='utf-8',errors='ignore').read();print(' | '.join(re.findall(r'text=\"([^\"]+)\"',x)[:3]))"; }
tapmode() { adb shell rm -f /sdcard/ui.xml; adb shell uiautomator dump /sdcard/ui.xml >/dev/null 2>&1; adb pull /sdcard/ui.xml /tmp/ui.xml >/dev/null 2>&1
  c=$(python3 - <<'PY'
import re
x=open('/tmp/ui.xml',encoding='utf-8',errors='ignore').read()
m=re.search(r'content-desc="reader_mode"[^>]*?bounds="\[(\d+),(\d+)\]\[(\d+),(\d+)\]"',x)
print((int(m.group(1))+int(m.group(3)))//2,(int(m.group(2))+int(m.group(4)))//2) if m else print("")
PY
); adb shell input tap $c; sleep 3; }
W=$(adb shell wm size | grep -o '[0-9]*x[0-9]*' | tail -1); WW=${W%x*}; HH=${W#*x}
swipe_next() { adb shell input swipe $((WW/5)) $((HH/2)) $((WW*4/5)) $((HH/2)) 250; sleep 2; }
swipe_prev() { adb shell input swipe $((WW*4/5)) $((HH/2)) $((WW/5)) $((HH/2)) 250; sleep 2; }
chk() { echo "$1 $2: $3" | tee -a "$SHOTS/results.txt"; }
setlang ar
open --ei n 1;  shot p1-fatiha-light;  chk INFO p1 "$(texts)"
swipe_next; shot p2-after-swipe-light; chk INFO swipe-next "$(texts)"
swipe_prev; chk INFO swipe-prev "$(texts)"
open --ei n 2;  shot p2-baqarah-light; chk INFO p2 "$(texts)"
tapmode; shot p2-baqarah-dark; chk INFO p2dark "$(texts)"
open --ei n 2 --ei page 300; shot p300-middle-light; chk INFO p300 "$(texts)"
tapmode; shot p300-middle-dark; chk INFO p300dark "$(texts)"
open --ei n 18; shot p-kahf-light; chk INFO kahf "$(texts)"
tapmode; shot p-kahf-dark; chk INFO kahfdark "$(texts)"
open --ei n 114; shot p-nas-light; chk INFO nas "$(texts)"
open --ei n 36; chk INFO yasin "$(texts)"
setlang en
open --ei n 1; shot en-p1-light
open --ei n 18; shot en-kahf-light
setlang ar
tapdesc() { adb shell rm -f /sdcard/ui.xml; adb shell uiautomator dump /sdcard/ui.xml >/dev/null 2>&1; adb pull /sdcard/ui.xml /tmp/ui.xml >/dev/null 2>&1
  c=$(python3 - "$1" <<'PY'
import re,sys
x=open('/tmp/ui.xml',encoding='utf-8',errors='ignore').read()
m=re.search(r'content-desc="%s"[^>]*?bounds="\[(\d+),(\d+)\]\[(\d+),(\d+)\]"'%sys.argv[1],x)
print((int(m.group(1))+int(m.group(3)))//2,(int(m.group(2))+int(m.group(4)))//2) if m else print("")
PY
); echo "tap $1 at '$c'"; [ -n "$c" ] && adb shell input tap $c; sleep 2; }
adb shell am force-stop $P; adb shell am start -n $P/.MainActivity >/dev/null; sleep 4
tapdesc tab_tools; tapdesc tools_settings; shot settings-top
adb shell input swipe $((WW/2)) $((HH*3/4)) $((WW/2)) $((HH/4)) 300; sleep 1; shot settings-scrolled
adb shell am force-stop $P; adb shell am start -n $P/.MainActivity >/dev/null; sleep 3; tapdesc tab_adhkar; shot adhkar
open --ei n 2 --ei page 300; shot p300-medium
setlang ar
for PG in 604 293 2 100 300 511 603; do open --ei n 2 --ei page $PG; shot t-p$PG; chk INFO t$PG "$(texts | cut -c1-80)"; done
tapmode; shot t-p603-dark
setlang en
for PG in 604 293; do open --ei n 2 --ei page $PG; shot t-en-p$PG; done
adb shell wm size 480x854; adb shell wm density 240; sleep 3
setlang ar
for PG in 604 293; do open --ei n 2 --ei page $PG; shot t-small-p$PG; done
adb shell wm size reset; adb shell wm density reset; sleep 3
# search by page number
tapxy() { adb shell input tap $1 $2; sleep 2; }
findtap() { adb shell rm -f /sdcard/ui.xml; adb shell uiautomator dump /sdcard/ui.xml >/dev/null 2>&1; adb pull /sdcard/ui.xml /tmp/ui.xml >/dev/null 2>&1
  c=$(python3 - "$1" "$2" <<'PY'
import re,sys
x=open('/tmp/ui.xml',encoding='utf-8',errors='ignore').read()
for m in re.finditer(r'<node[^>]*>',x):
    n=m.group(0)
    if sys.argv[1] in n and (sys.argv[2]=="" or sys.argv[2] in n):
        b=re.search(r'bounds="\[(\d+),(\d+)\]\[(\d+),(\d+)\]"',n)
        print((int(b.group(1))+int(b.group(3)))//2,(int(b.group(2))+int(b.group(4)))//2); break
PY
); echo "tap '$c'"; [ -n "$c" ] && adb shell input tap $c; sleep 2; }
adb shell am force-stop $P; adb shell am start -n $P/.MainActivity >/dev/null; sleep 4
tapdesc tab_quran; findtap 'class="android.widget.EditText"' ""
adb shell input text 82; sleep 2; shot search-82
adb shell input keyevent KEYCODE_BACK; sleep 1
findtap 'text="صفحة' ""; sleep 2; shot search-82-opened; chk INFO s82 "$(texts | cut -c1-80)"
adb shell am force-stop $P; adb shell am start -n $P/.MainActivity >/dev/null; sleep 4
tapdesc tab_quran; findtap 'class="android.widget.EditText"' ""
adb shell input text 604; sleep 2; shot search-604
adb shell input keyevent KEYCODE_BACK; sleep 1
findtap 'text="صفحة' ""; sleep 2; shot search-604-opened; chk INFO s604 "$(texts | cut -c1-80)"
adb shell am force-stop $P; adb shell am start -n $P/.MainActivity >/dev/null; sleep 4
tapdesc tab_quran; findtap 'class="android.widget.EditText"' ""
adb shell input text 1; sleep 2; shot search-1
adb logcat -d -s AndroidRuntime:E | head -20 > "$SHOTS/crash.txt"
! grep -q FATAL "$SHOTS/crash.txt"
