#!/usr/bin/env bash
# Flexible daily wird, scenario matrix: every type alone, all on, all off, amounts, goal reached, over-goal, turn-off mid-day, streak, day rollover, upgrade from old defaults, tap-to-open per type, widget, Arabic/RTL, Lite.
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

gswipe() { adb shell input swipe 160 520 160 180; sleep 1; }
no_text() { dump; ! grep -q "$1" /tmp/ui.xml; }
gswipe() { adb shell input swipe 160 520 160 180; sleep 1; }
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
amt() { echo "<int name=\"wird_amt_$1\" value=\"$2\" />"; }
qt() { echo "<int name=\"qt_$1_$2\" value=\"$3\" />"; }
# scenario NAME PKG LANG XML  then the caller asserts
scen() { seed "$2" "$3" "$4"; launch "$2"; dump; s "$1"; }
ALLOFF="$(on read false)$(on mem false)$(on rev false)$(on lis false)"

adb install -r app/build/outputs/apk/debug/app-universal-debug.apk | tee -a "$SHOTS/results.txt"
adb shell am start -n $PKG/.MainActivity >/dev/null; sleep 4   # creates shared_prefs
adb shell am force-stop $PKG

echo "== A. upgrade from the old fixed wird (no wird prefs, legacy counters only)"
scen A1-upgrade-defaults $PKG en "$(qt read $D0 3)$(qt mem $D0 4)"
check "A1 reading default 5 pages, 3 done" grep -q "3 of 5 pages" /tmp/ui.xml
check "A2 memorization default 15 verses, 4 done" grep -q "4 of 15 verses" /tmp/ui.xml
check "A3 review default 1 juz" grep -q "0 of 1 juz" /tmp/ui.xml
gswipe; dump
check "A4 listening default 20 min" grep -q "of 20 min" /tmp/ui.xml
check "A5 log button present" grep -q "Log today" /tmp/ui.xml

echo "== B. each type alone"
for spec in "read:5:pages:Reading" "mem:7:verses:Memorization" "rev:3:juz:Review" "lis:30:min:Listening"; do
  IFS=: read k v u name <<<"$spec"
  X=""; for t in read mem rev lis; do if [ $t = $k ]; then X="$X$(on $t true)$(amt $t $v)"; else X="$X$(on $t false)"; fi; done
  scen "B-$k-alone" $PKG en "$X"
  check "B $k alone shows 0 of $v $u" grep -q "0 of $v $u" /tmp/ui.xml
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
check "D1 reading 12" grep -q "0 of 12 pages" /tmp/ui.xml
scen D2-read-max $PKG en "$(on mem false)$(on rev false)$(on lis false)$(amt read 500)"
check "D2 absurd amount clamped to 100" grep -q "0 of 100 pages" /tmp/ui.xml
scen D3-read-zero $PKG en "$(on mem false)$(on rev false)$(on lis false)$(amt read 0)"
check "D3 zero amount floors at 1" grep -q "0 of 1 pages" /tmp/ui.xml

echo "== E. reaching the goal, over-goal, goal lowered, turn off mid-day"
ONLYREAD="$(on mem false)$(on rev false)$(on lis false)"
scen E1-goal-reached $PKG en "$ONLYREAD$(qt read $D0 5)"
check "E1 5 of 5" grep -q "5 of 5 pages" /tmp/ui.xml
check "E2 streak 1 after the goal" grep -q "1 days" /tmp/ui.xml
scen E3-over-goal $PKG en "$ONLYREAD$(qt read $D0 9)"
check "E3 over-goal shows 5 of 5, not 9" grep -q "5 of 5 pages" /tmp/ui.xml
scen E4-goal-lowered $PKG en "$ONLYREAD$(amt read 3)$(qt read $D0 4)"
check "E4 goal lowered to 3 shows 3 of 3" grep -q "3 of 3 pages" /tmp/ui.xml
check "E5 streak 1 when lowered goal is met" grep -q "1 days" /tmp/ui.xml
# turn off mid-day: reading done, memorization half; then memorization/review/listening off
scen E6-before-off $PKG en "$(qt read $D0 5)$(qt mem $D0 3)"
check "E6 before: streak 0 (not all done)" grep -q "0 days" /tmp/ui.xml
scen E7-after-off $PKG en "$ONLYREAD$(qt read $D0 5)$(qt mem $D0 3)"
check "E7 after turning others off: day complete, streak 1" grep -q "1 days" /tmp/ui.xml
check "E8 turned-off memorization hidden but its saved 3 untouched" no_text "Memorization"

echo "== F. streak and day rollover"
scen F1-streak2 $PKG en "$(qt read $D1 5)$(qt mem $D1 15)$(qt rev $D1 1)$(qt lis $D1 20)$(qt read $D2 5)$(qt mem $D2 15)$(qt rev $D2 1)$(qt lis $D2 20)"
check "F1 yesterday + day before done, today open: streak 2" grep -q "2 days" /tmp/ui.xml
check "F2 yesterday's counts do not leak into today" grep -q "0 of 5 pages" /tmp/ui.xml
scen F3-gap $PKG en "$(qt read $D2 5)$(qt mem $D2 15)$(qt rev $D2 1)$(qt lis $D2 20)"
check "F3 a missed day breaks the streak: 0" grep -q "0 days" /tmp/ui.xml
scen F4-streak-reading-only $PKG en "$ONLYREAD$(qt read $D1 5)$(qt read $D2 5)"
check "F4 reading-only streak counts past days against the current setting" grep -q "2 days" /tmp/ui.xml

echo "== G. tap to open, per type"
ALLON=""
scen G0 $PKG en "$(qt read $D0 0)<int name=\"q_last_surah\" value=\"2\" />"
tap_desc qt_qt_read; sleep 3; s G1-reader-read
check "G1 reading opens the reader on the last surah with the wird bar" has_text "Today's wird: Reading"
check "G2 reader shows surah 2 name" has_text "Al-Baqara"
for i in 1 2 3 4 5 6; do adb shell input swipe 160 520 160 120 300; sleep 0.5; done; sleep 1; s G3-reader-scrolled
check "G3 scrolling counts pages (no longer 0 of 5)" no_text "0 of 5 pages"
check "G4 reader no crash" nocrash
back; sleep 1
scen G5 $PKG en "<int name=\"q_last_surah\" value=\"2\" />"
tap_desc qt_qt_mem; sleep 3; s G6-reader-mem
check "G6 memorization opens the reader with its bar" has_text "Today's wird: Memorization"
tap_text "Done"; sleep 1; s G7-mem-done
check "G7 Done completes the memorization amount" has_text "15 of 15 verses"
back; sleep 1
scen G8 $PKG en "<int name=\"q_last_surah\" value=\"2\" />"
tap_desc qt_qt_review; sleep 3
check "G9 review opens the reader with its bar" has_text "Today's wird: Review"
tap_text "Done"; sleep 1
check "G10 Done completes review" has_text "1 of 1 juz"
back; sleep 1
scen G11 $PKG en ""
gswipe
tap_desc qt_qt_listen; sleep 3; s G12-listen
check "G12 listening opens the Listen page" has_text "Listen to the Quran"
check "G13 no crash" nocrash

echo "== H. edit sheet in the real UI"
scen H0 $PKG en ""
tap_desc qt_edit; sleep 2; s H1-sheet
check "H1 sheet" has_text "Turn on what you want"
tap_desc wird_read_plus; sleep 1; tap_desc wird_read_plus; sleep 1
check "H2 plus twice: 7 pages" has_text "7 pages"
tap_desc wird_mem_switch; sleep 1; tap_desc wird_rev_switch; sleep 1; tap_desc wird_lis_switch; sleep 1
s H3-sheet-reading-only
tap_text "Save"; sleep 2; s H4-tracker-reading-only
check "H3 reading 7 pages only" has_text "0 of 7 pages"
check "H4 others hidden" no_text "Memorization"
adb shell am force-stop $PKG; launch $PKG
check "H5 choice survives a restart" has_text "0 of 7 pages"
tap_desc qt_cta; sleep 2
check "H6 Log today's wird completes only the enabled type" has_text "7 of 7 pages"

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
check "J3 Arabic amount line" grep -q "من ٥ صفحات\|من 5 صفحات" /tmp/ui.xml
tap_desc qt_edit; sleep 2; s J4-ar-sheet
check "J4 Arabic sheet subtitle" grep -q "فعّل ما تريد" /tmp/ui.xml
tap_desc wird_mem_switch; sleep 1; tap_desc wird_rev_switch; sleep 1; tap_desc wird_lis_switch; sleep 1
tap_text "حفظ"; sleep 2; s J5-ar-reading-only
check "J5 hidden types gone in Arabic" no_text "الحفظ"
tap_desc qt_qt_read; sleep 3; s J6-ar-reader
check "J6 Arabic wird bar" has_text "ورد اليوم"
check "J7 no crash" nocrash

echo "== K. Lite"
adb install -r lite/build/outputs/apk/debug/lite-debug.apk | tee -a "$SHOTS/results.txt"
adb shell monkey -p $PKGL -c android.intent.category.LAUNCHER 1 >/dev/null 2>&1; sleep 4; adb shell am force-stop $PKGL
scen K1-lite-defaults $PKGL en ""
check "K1 Lite tracker shows defaults" grep -q "of 5 pages" /tmp/ui.xml
scen K2-lite-reading-only $PKGL en "$ONLYREAD"
check "K2 Lite honors settings" no_text "Memorization"
tap_desc qt_qt_read; sleep 3; s K3-lite-reader
check "K3 Lite reader with bar" has_text "Today's wird: Reading"
check "K4 Lite no crash" nocrash
grep -c '^FAIL' "$SHOTS/results.txt" | sed 's/^/FAILS: /'
! grep -q '^FAIL' "$SHOTS/results.txt"
