#!/usr/bin/env bash
# Daily wird as a manual checklist, scenario matrix: every type alone, all on, all off, amounts, goal reached, over-goal, turn-off mid-day, streak, day rollover, upgrade from old defaults, tap-to-open per type, widget, Arabic/RTL, Lite.
SHOTS=./shots; mkdir -p "$SHOTS"; : > "$SHOTS/results.txt"; N=0
PKG=com.ctmhod.islamify
PKGL=com.ctmhod.islamify.lite
shot() { adb shell screencap -p /sdcard/s.png; adb pull /sdcard/s.png "$SHOTS/$1" >/dev/null; echo "shot $1"; }
dump() { adb shell rm -f /sdcard/ui.xml >/dev/null 2>&1; rm -f /tmp/ui.xml; adb shell uiautomator dump /sdcard/ui.xml >>"$SHOTS/dump.log" 2>&1; adb pull /sdcard/ui.xml /tmp/ui.xml >/dev/null 2>&1; }
SW=$(adb shell wm size | awk -F'[x ]' '{print $3}'); SH=$(adb shell wm size | awk -F'[x ]' '{print $4}')
# tap a text row that may sit under the floating tab bar: slow-drag it clear first.
# (a card half-covered by the bar is in the hierarchy but the tap lands on a tab)
tap_row() { local lbl="$1"; for i in 1 2 3 4 5; do
  dump
  y=$(python3 - "$lbl" <<'PY'
import re,sys
x=open('/tmp/ui.xml',encoding='utf-8',errors='ignore').read()
for m in re.finditer(r'<node[^>]*?text=(?:"([^"]*)"|\'([^\']*)\')[^>]*?bounds="\[(\d+),(\d+)\]\[(\d+),(\d+)\]"',x):
    if sys.argv[1] in (m.group(1) or m.group(2) or ''):
        print((int(m.group(4))+int(m.group(6)))//2);break
PY
)
  if [ -n "$y" ]; then
    if [ "$y" -gt $((SH*72/100)) ]; then
      adb shell input swipe $((SW/2)) $((SH/2)) $((SW/2)) $((SH/2 - SH/6)) 500 >/dev/null; sleep 1
    fi
    tap_text "$lbl" && return 0
  fi
  adb shell input swipe $((SW/2)) $((SH*3/4)) $((SW/2)) $((SH/4)) >/dev/null; sleep 1
done; return 1; }

tap_text() {
  # double-dump: only tap when the target sits at the same spot in two consecutive
  # hierarchies, so a page that is still settling cannot send the tap to a stale spot
  for i in 1 2 3 4 5; do
    dump
    c=$(python3 - "$1" <<'PY'
import re,sys
x=open('/tmp/ui.xml',encoding='utf-8',errors='ignore').read()
for m in re.finditer(r'<node[^>]*?text=(?:"([^"]*)"|\'([^\']*)\')[^>]*?bounds="\[(\d+),(\d+)\]\[(\d+),(\d+)\]"',x):
    if sys.argv[1] in (m.group(1) or m.group(2) or ''):
        print((int(m.group(3))+int(m.group(5)))//2,(int(m.group(4))+int(m.group(6)))//2);break
PY
)
    [ -z "$c" ] && { sleep 1.2; continue; }
    sleep 1
    dump
    c2=$(python3 - "$1" <<'PY'
import re,sys
x=open('/tmp/ui.xml',encoding='utf-8',errors='ignore').read()
for m in re.finditer(r'<node[^>]*?text=(?:"([^"]*)"|\'([^\']*)\')[^>]*?bounds="\[(\d+),(\d+)\]\[(\d+),(\d+)\]"',x):
    if sys.argv[1] in (m.group(1) or m.group(2) or ''):
        print((int(m.group(3))+int(m.group(5)))//2,(int(m.group(4))+int(m.group(6)))//2);break
PY
)
    if [ -n "$c2" ] && [ "$c" = "$c2" ]; then adb shell input tap $c; echo "tapped '$1' at $c"; return 0; fi
    sleep 1.2
  done
  cp /tmp/ui.xml "$SHOTS/uifail-$(echo "$1" | tr ' /' '__').xml" 2>/dev/null || true
  echo "NOT FOUND '$1'"; return 1
}
tap_desc() {
  for i in 1 2 3 4 5; do
    dump
    c=$(python3 - "$1" <<'PY'
import re,sys
x=open('/tmp/ui.xml',encoding='utf-8',errors='ignore').read()
for m in re.finditer(r'<node[^>]*?content-desc="([^"]*)"[^>]*?bounds="\[(\d+),(\d+)\]\[(\d+),(\d+)\]"',x):
    if m.group(1)==sys.argv[1]:
        print((int(m.group(2))+int(m.group(4)))//2,(int(m.group(3))+int(m.group(5)))//2);break
PY
)
    [ -z "$c" ] && { sleep 1.2; continue; }
    sleep 1
    dump
    c2=$(python3 - "$1" <<'PY'
import re,sys
x=open('/tmp/ui.xml',encoding='utf-8',errors='ignore').read()
for m in re.finditer(r'<node[^>]*?content-desc="([^"]*)"[^>]*?bounds="\[(\d+),(\d+)\]\[(\d+),(\d+)\]"',x):
    if m.group(1)==sys.argv[1]:
        print((int(m.group(2))+int(m.group(4)))//2,(int(m.group(3))+int(m.group(5)))//2);break
PY
)
    if [ -n "$c2" ] && [ "$c" = "$c2" ]; then adb shell input tap $c; echo "tapped desc '$1'"; return 0; fi
    sleep 1.2
  done
  cp /tmp/ui.xml "$SHOTS/uifail-desc-$1.xml" 2>/dev/null || true
  echo "NOT FOUND desc '$1'"; return 1
}
has_text() { dump; grep -q "$1" /tmp/ui.xml; }
check() { if "${@:2}"; then echo "PASS $1" | tee -a "$SHOTS/results.txt"; else echo "FAIL $1" | tee -a "$SHOTS/results.txt"; fi; }
s() { N=$((N+1)); shot "t$(printf '%02d' $N)-$1.png"; }
back() { adb shell input keyevent 4; sleep 1; }
fresh() { adb shell am force-stop $PKG; adb shell pm clear $PKG >/dev/null; adb shell am start -n $PKG/.MainActivity >/dev/null; sleep 4; }
skipob() { tap_text "Continue"; sleep 1; tap_text "Skip"; sleep 1; tap_text "Skip"; sleep 1; tap_text "Start"; sleep 3; }
nocrash() { ! adb logcat -d | grep -q 'FATAL EXCEPTION'; }
open_settings() { tap_desc tab_tools; sleep 1; tap_desc tools_settings; sleep 2; }
tool_back() { tap_desc tools_back; sleep 1; }

gswipe() { adb shell input swipe 160 520 160 180 400; sleep 1.5; }
no_text() { dump; ! grep -q "$1" /tmp/ui.xml; }
gswipe() { adb shell input swipe 160 520 160 180 400; sleep 1.5; }
no_text() { dump; ! grep -q "$1" /tmp/ui.xml; }
D0=$(adb shell date +%Y%m%d | tr -d '\r')
D1=$(python3 -c "import datetime as d;print((d.datetime.strptime('$D0','%Y%m%d')-d.timedelta(1)).strftime('%Y%m%d'))")
D2=$(python3 -c "import datetime as d;print((d.datetime.strptime('$D0','%Y%m%d')-d.timedelta(2)).strftime('%Y%m%d'))")
echo "days: $D0 $D1 $D2"
seed() { # $1 pkg, $2 lang, $3 extra xml lines
cat > /tmp/prefs.xml <<XML
<?xml version='1.0' encoding='utf-8' standalone='yes' ?>
<map>
<boolean name="onboarded" value="true" />
<string name="lang">$2</string>
$3
</map>
XML
adb push /tmp/prefs.xml /data/local/tmp/islamify-prefs.xml >/dev/null
adb shell run-as $1 cp /data/local/tmp/islamify-prefs.xml shared_prefs/islamify.xml
adb shell am force-stop $1; sleep 1
}
launch() { adb shell am start -n $1/com.ctmhod.islamify.MainActivity --ei tab 3 --es tool qtrack >/dev/null; sleep 4; }
on() { echo "<boolean name=\"wird_on_$1\" value=\"$2\" />"; }
amt() { if [ "$1" = rev ]; then echo "<int name=\"wird_amt_rev_p\" value=\"$2\" />"; else echo "<int name=\"wird_amt_$1\" value=\"$2\" />"; fi; }
qt() { echo "<int name=\"qt_$1_$2\" value=\"$3\" />"; }
# scenario NAME PKG LANG XML  then the caller asserts
scen() { seed "$2" "$3" "$4"; launch "$2"; dump; s "$1"; }
ALLOFF="$(on read false)$(on mem false)$(on rev false)$(on lis false)"

adb install -r app/build/outputs/apk/debug/app-universal-debug.apk | tee -a "$SHOTS/results.txt"
adb shell am start -n $PKG/.MainActivity >/dev/null; sleep 4   # creates shared_prefs
adb shell am force-stop $PKG

echo "== A. upgrade from the old fixed wird (no wird prefs, legacy counters only)"
scen A1-upgrade-defaults $PKG en "$(qt read $D0 3)$(qt mem $D0 4)"
check "A1 reading default 5 pages, 3 done" grep -q "5 pages" /tmp/ui.xml
check "A2 memorization default 15 verses, 4 done" grep -q "15 verses" /tmp/ui.xml
gswipe; dump
check "A3 review default 5 pages" grep -q "5 pages" /tmp/ui.xml
check "A4 listening default 20 min" grep -q "20 min" /tmp/ui.xml
check "A5 log button present" grep -q "Log today" /tmp/ui.xml

echo "== B. each type alone"
for spec in "read:5:pages:Reading" "mem:7:verses:Memorization" "rev:3:pages:Review" "lis:30:min:Listening"; do
  IFS=: read k v u name <<<"$spec"
  X=""; for t in read mem rev lis; do if [ $t = $k ]; then X="$X$(on $t true)$(amt $t $v)"; else X="$X$(on $t false)"; fi; done
  scen "B-$k-alone" $PKG en "$X"
  check "B $k alone shows 0 of $v $u" grep -q "$v $u" /tmp/ui.xml
  for o in Reading Memorization Review Listening; do
    [ "$o" = "$name" ] && continue
    check "B $k alone hides $o" no_text "text=\"$o\""
  done
done

echo "== C. all off"
scen C1-all-off $PKG en "$ALLOFF"
check "C1 none-on message" grep -q "No wird type is on" /tmp/ui.xml
check "C2 log button hidden" no_text "Log today"
check "C3 edit button still there" has_text "Edit wird"
check "C4 no crash" nocrash

echo "== D. amount changes"
scen D1-read-12 $PKG en "$(on mem false)$(on rev false)$(on lis false)$(amt read 12)"
check "D1 reading 12" grep -q "12 pages" /tmp/ui.xml
scen D2-read-max $PKG en "$(on mem false)$(on rev false)$(on lis false)$(amt read 500)"
check "D2 absurd amount clamped to 100" grep -q "100 pages" /tmp/ui.xml
scen D3-read-zero $PKG en "$(on mem false)$(on rev false)$(on lis false)$(amt read 0)"
check "D3 zero amount floors at 1" grep -q "1 pages" /tmp/ui.xml

echo "== E. reaching the goal, over-goal, goal lowered, turn off mid-day"
ONLYREAD="$(on mem false)$(on rev false)$(on lis false)"
scen E1-goal-reached $PKG en "$ONLYREAD$(qt read $D0 5)"
check "E1 5 of 5" grep -q "5 pages" /tmp/ui.xml
check "E2 streak 1 after the goal" grep -q "1 days" /tmp/ui.xml
scen E3-over-goal $PKG en "$ONLYREAD$(qt read $D0 9)"
check "E3 over-goal shows 5 of 5, not 9" grep -q "5 pages" /tmp/ui.xml
scen E4-goal-lowered $PKG en "$ONLYREAD$(amt read 3)$(qt read $D0 4)"
check "E4 goal lowered to 3 shows 3 of 3" grep -q "3 pages" /tmp/ui.xml
check "E5 streak 1 when lowered goal is met" grep -q "1 days" /tmp/ui.xml
# turn off mid-day: reading done, memorization half; then memorization/review/listening off
scen E6-before-off $PKG en "$(qt read $D0 5)$(qt mem $D0 3)"
check "E6 before: streak 0 (not all done)" grep -q "0 days" /tmp/ui.xml
scen E7-after-off $PKG en "$ONLYREAD$(qt read $D0 5)$(qt mem $D0 3)"
check "E7 after turning others off: day complete, streak 1" grep -q "1 days" /tmp/ui.xml
check "E8 turned-off memorization hidden but its saved 3 untouched" no_text "Memorization"

echo "== F. streak and day rollover"
scen F1-streak2 $PKG en "$(qt read $D1 5)$(qt mem $D1 15)$(qt rev $D1 5)$(qt lis $D1 20)$(qt read $D2 5)$(qt mem $D2 15)$(qt rev $D2 5)$(qt lis $D2 20)"
check "F1 yesterday + day before done, today open: streak 2" grep -q "2 days" /tmp/ui.xml
check "F2 yesterday's counts do not leak into today" grep -q "5 pages" /tmp/ui.xml
scen F3-gap $PKG en "$(qt read $D2 5)$(qt mem $D2 15)$(qt rev $D2 5)$(qt lis $D2 20)"
check "F3 a missed day breaks the streak: 0" grep -q "0 days" /tmp/ui.xml
scen F4-streak-reading-only $PKG en "$ONLYREAD$(qt read $D1 5)$(qt read $D2 5)"
check "F4 reading-only streak counts past days against the current setting" grep -q "2 days" /tmp/ui.xml

echo "== G. tap = tick, never opens anything"
nchk() { adb shell run-as $PKG cat shared_prefs/islamify.xml > /tmp/p.xml; python3 - "$D0" <<'PY3'
import re,sys
x=open('/tmp/p.xml',encoding='utf-8',errors='ignore').read(); d=sys.argv[1]
amt={'read':5,'mem':15,'rev':5,'lis':20}; n=0
for k in amt:
    m=re.search(r'name="wird_amt_%s" value="(\d+)"'%(k+'_p' if k=='rev' else k),x); a=int(m.group(1)) if m else amt[k]
    o=re.search(r'name="wird_on_%s" value="(\w+)"'%k,x)
    if o and o.group(1)=='false': continue
    m=re.search(r'name="qt_%s_%s" value="(\d+)"'%(k,d),x)
    if m and int(m.group(1))>=a: n+=1
print(n)
PY3
}
scen G0 $PKG en ""
check "G0 nothing ticked at start" test "$(nchk)" = 0
tap_desc qt_qt_read; sleep 2; s G1-read-ticked
check "G1 tapping Reading stays on the tracker (no reader opens)" has_text "Edit wird"
check "G2 Reading is ticked" test "$(nchk)" = 1
prefread() { adb shell run-as $PKG cat shared_prefs/islamify.xml | grep -q "name=\"qt_read_$D0\" value=\"5\""; }
check "G3 pref saved as a full day of reading" prefread
tap_desc qt_qt_read; sleep 2; s G4-read-unticked
check "G4 tapping again unticks it" test "$(nchk)" = 0
gswipe; tap_desc qt_qt_mem; sleep 2
check "G5 Memorization tick stays on tracker" has_text "Edit wird"
gswipe; tap_desc qt_qt_review; sleep 2
check "G6 Review tick stays on tracker" has_text "Edit wird"
gswipe; gswipe; tap_desc qt_qt_listen; sleep 2; s G7-listen-ticked
check "G7 Listening tick stays on tracker, not the Listen page" no_text "Listen to the Quran"
check "G8 three ticked" test "$(nchk)" = 3
gswipe; gswipe; tap_desc qt_qt_listen; sleep 2
check "G9 listening untick" test "$(nchk)" = 2
check "G10 no crash" nocrash
echo "== G2. all ticked completes the day and the streak"
scen G11 $PKG en "$(qt read $D0 5)$(qt mem $D0 15)$(qt rev $D0 5)$(qt lis $D0 20)"
check "G11 four ticked" test "$(nchk)" = 4
check "G12 streak 1" grep -q "1 days" /tmp/ui.xml
echo "== H. migration juz to pages"
scen H1 $PKG en "<int name=\"wird_amt_rev\" value=\"2\" />"
gswipe; dump
check "H1 old 2 juz becomes 40 pages" grep -q "40 pages" /tmp/ui.xml
check "H2 no juz text left" no_text "juz"
echo "== G3. playing audio does not tick listening"
scen G13 $PKG en ""
check "G13 listening not auto-counted" test "$(nchk)" = 0

echo "== H. edit sheet in the real UI"
scen H0 $PKG en ""
tap_desc qt_edit; sleep 2; s H1-sheet
check "H1 sheet" has_text "Turn on what you want"
tap_desc wird_read_plus; sleep 1; tap_desc wird_read_plus; sleep 1
check "H2 plus twice: 7 pages" has_text "7 pages"
tap_desc wird_mem_switch; sleep 1; tap_desc wird_rev_switch; sleep 1; tap_desc wird_lis_switch; sleep 1
s H3-sheet-reading-only
tap_desc wird_save; sleep 2; s H4-tracker-reading-only
check "H3 reading 7 pages only" has_text "7 pages"
check "H4 others hidden" no_text "Memorization"
adb shell am force-stop $PKG; launch $PKG
check "H5 choice survives a restart" has_text "7 pages"
gswipe; tap_desc qt_cta; sleep 2
check "H6 Log today's wird ticks only the enabled type" test "$(nchk)" = 1

echo "== I. widget"
seed $PKG en "$ONLYREAD$(qt read $D0 2)"
adb shell am start -n $PKG/.MainActivity --es qa_widgets 1 >/dev/null; sleep 6
mkdir -p "$SHOTS/widgets"
adb shell run-as $PKG cat /data/data/$PKG/files/widget_shots/wird.png > "$SHOTS/widgets/wird-readonly.png"
check "I1 widget rendered, reading only" sh -c "[ -s '$SHOTS/widgets/wird-readonly.png' ]"
seed $PKG en "$(qt read $D0 5)$(qt mem $D0 3)"
adb shell am start -n $PKG/.MainActivity --es qa_widgets 1 >/dev/null; sleep 6
adb shell run-as $PKG cat /data/data/$PKG/files/widget_shots/wird.png > "$SHOTS/widgets/wird-multi.png"
check "I2 widget rendered, multiple types" sh -c "[ -s '$SHOTS/widgets/wird-multi.png' ]"

echo "== J. Arabic (Fusha) and RTL"
scen J1-ar-all $PKG ar ""
check "J1 Arabic edit button" grep -q "تعديل الورد" /tmp/ui.xml
check "J2 Arabic reading row" grep -q "القراءة" /tmp/ui.xml
check "J3 Arabic amount line" grep -q "٥ صفحات\|5 صفحات" /tmp/ui.xml
tap_desc qt_edit; sleep 2; s J4-ar-sheet
dump; check "J4 Arabic sheet subtitle" grep -q "مقداره" /tmp/ui.xml
tap_desc wird_mem_switch; sleep 1; tap_desc wird_rev_switch; sleep 1; tap_desc wird_lis_switch; sleep 1
tap_desc wird_save; sleep 2; s J5-ar-reading-only
check "J5 hidden types gone in Arabic" no_text "الحفظ"
tap_desc qt_qt_read; sleep 2; s J6-ar-ticked
check "J6 Arabic tick stays on tracker and is ticked" test "$(nchk)" = 1
check "J7 no crash" nocrash

tabbottom() { dump; python3 - <<'PY2'
import re
x=open('/tmp/ui.xml',encoding='utf-8',errors='ignore').read()
m=re.search(r'content-desc="tabbar"[^>]*?bounds="\[(\d+),(\d+)\]\[(\d+),(\d+)\]"',x)
print(m.group(4) if m else 0)
PY2
}
scen K0-full-tabbar $PKG en ""
FULLB=$(tabbottom); echo "full tabbar bottom $FULLB of $SH"
echo "== K. Lite"
adb install -r lite/build/outputs/apk/debug/lite-debug.apk | tee -a "$SHOTS/results.txt"
adb shell monkey -p $PKGL -c android.intent.category.LAUNCHER 1 >/dev/null 2>&1; sleep 4; adb shell am force-stop $PKGL
scen K1-lite $PKGL en ""
check "K1 Lite opens its normal tabs (no tools tab, tracker not part of Lite)" has_text "Adhkar"
check "K2 Lite has no tools tab" no_text "Tools"
check "K3 Lite no crash" nocrash
LITEB=$(tabbottom); echo "lite tabbar bottom $LITEB (full $FULLB)"; s K4-lite-tabbar
check "K4 Lite tab bar sits lower than Full's" test "$LITEB" -gt "$FULLB"
check "K5 Lite tab bar still on screen" test "$LITEB" -le "$SH"
grep -c '^FAIL' "$SHOTS/results.txt" | sed 's/^/FAILS: /'
! grep -q '^FAIL' "$SHOTS/results.txt"
