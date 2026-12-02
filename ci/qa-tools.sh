#!/usr/bin/env bash
# Tools tab QA (runs on API 29 and API 36): the 4th tab grid with its 8 cards,
# settings via the gear, each feature page opening and a basic interaction,
# and the 5-card adhkar tab including the new after-prayer reader.
set -uo pipefail
SHOTS=./shots; mkdir -p "$SHOTS"; : > "$SHOTS/results.txt"; N=0
PKG=com.ctmhod.islamify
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

adb install -r app/build/outputs/apk/debug/app-universal-debug.apk | tee -a "$SHOTS/results.txt"
gswipe() { adb shell input swipe 160 520 160 180; sleep 1; }
fresh
skipob
s home

# 1. tools grid (scroll for the lower cards)
tap_desc tab_tools; sleep 2
s tools-grid
check "tools tab opens" has_text "Tools"
for t in "Qibla direction" "Prayer tracker" "Quran tracker" "Fasting tracker"; do
  check "grid card: $t" has_text "$t"
done
gswipe
s tools-grid-scrolled
for t in "Listen to the Quran" "Digital tasbih" "Prayer mode" "Screen extras"; do
  check "grid card: $t" has_text "$t"
done

# 2. settings via gear
open_settings
s tools-settings
check "gear opens settings" has_text "Settings"
tool_back
check "back to grid" has_text "Qibla direction"

# 3. qibla
tap_row "Qibla direction"; sleep 2
s tool-qibla
check "qibla page" has_text "Qibla direction"
check "qibla no crash" nocrash
tool_back

# 4. prayer tracker
tap_row "Prayer tracker"; sleep 2
s tool-ptrack
check "ptrack page" has_text "prayers"
check "ptrack has prayers" has_text "Fajr"
tap_desc pt_fajr; sleep 1
s tool-ptrack-logged
check "ptrack no crash" nocrash
tool_back

# 5. quran tracker
tap_row "Quran tracker"; sleep 2
s tool-qtrack
check "qtrack page" has_text "Reading"
gswipe
check "qtrack rows" has_text "Listening"
check "qtrack no crash" nocrash
tool_back

# 6. fasting
tap_row "Fasting tracker"; sleep 2
s tool-fasting
check "fasting page" has_text "This week"
tap_desc fs_day_0; sleep 1
s tool-fasting-marked
check "fasting no crash" nocrash
tool_back

# 7. listening
gswipe
tap_row "Listen to the Quran"; sleep 2
s tool-listen
check "listen page" has_text "Reciter"
check "listen has surahs" has_text "Al-Faatiha"
tap_desc ln_surah_1; sleep 6
s tool-listen-playing
check "listen no crash" nocrash
# stop playback through the hook: uiautomator cannot idle while audio decodes on the emulator
adb shell am start -n $PKG/.MainActivity --es qa_listen stop >/dev/null; sleep 2
tool_back

# 8. tasbih
gswipe
tap_row "Digital tasbih"; sleep 2
s tool-tasbih
check "tasbih page" has_text "Session"
tap_desc tgl_tasbih; sleep 1
s tool-tasbih-ticked
check "tasbih no crash" nocrash
tool_back

# 9. prayer mode
gswipe
tap_row "Prayer mode"; sleep 2
s tool-pmode
check "pmode page" has_text "Prayer mode"
tap_desc tgl_pmode; sleep 1
s tool-pmode-on
check "pmode no crash" nocrash
tap_desc tgl_pmode; sleep 1
tool_back

# 10. extras
gswipe
tap_row "Screen extras"; sleep 2
s tool-extras
check "extras page" has_text "Screen extras"
tap_desc tgl_se_keep_quran; sleep 1
check "extras no crash" nocrash
tool_back

# 11. adhkar tab: 5 cards + after-prayer reader. The five cards do not all fit on
# screen, so check the visible top cards first and scroll for the lower ones.
tap_desc tab_adhkar; sleep 2
s adhkar-5
check "adhkar wake up" has_text "Wake-up Adhkar"
check "adhkar morning" has_text "Morning Adhkar"
check "adhkar evening" has_text "Evening Adhkar"
seek_text() { local lbl="$1"; for i in 1 2 3 4 5 6; do dump; grep -q "$lbl" /tmp/ui.xml && return 0; gswipe; done; return 1; }
check "adhkar sleep" seek_text "Sleep Adhkar"
check "adhkar after prayer" seek_text "After-prayer Adhkar"
tap_row "After-prayer Adhkar"; sleep 2
s adhkar-after-prayer
check "after prayer reader" nocrash
back; sleep 1
s adhkar-scrolled

check "no crash overall" nocrash
echo "DONE"
! grep -q '^FAIL' "$SHOTS/results.txt"
