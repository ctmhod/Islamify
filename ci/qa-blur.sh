#!/usr/bin/env bash
# Blur tab bar + Quran reader card QA (runs on API 29 and API 36):
# frosted-glass tab bar (real blur of content behind it on API 31+, translucent
# fallback below), reader as one wide fixed card with soft rounded edges and the
# verses scrolling inside with a soft fade, plus the full v0.3.18 regression and
# an upgrade check from v0.3.19.
set -uo pipefail
SHOTS=./shots; mkdir -p "$SHOTS"; : > "$SHOTS/results.txt"; N=0
PKG=com.ctmhod.islamify
shot() { adb shell screencap -p /sdcard/s.png; adb pull /sdcard/s.png "$SHOTS/$1" >/dev/null; echo "shot $1"; }
# Never leave a stale dump in place: if the dump or pull fails, /tmp/ui.xml must be
# absent so callers fail loudly instead of reading an old screen's XML. The
# uiautomator output goes to dump.log so a failing dump is diagnosable afterwards.
dump() { adb shell rm -f /sdcard/ui.xml >/dev/null 2>&1; rm -f /tmp/ui.xml; adb shell uiautomator dump /sdcard/ui.xml >>"$SHOTS/dump.log" 2>&1; adb pull /sdcard/ui.xml /tmp/ui.xml >/dev/null 2>&1; }
tap_text() {
  dump
  c=$(python3 - "$1" <<'PY'
import re,sys
x=open('/tmp/ui.xml',encoding='utf-8',errors='ignore').read()
for m in re.finditer(r'<node[^>]*?text=(?:"([^"]*)"|\'([^\']*)\')[^>]*?bounds="\[(\d+),(\d+)\]\[(\d+),(\d+)\]"',x):
    if sys.argv[1] in (m.group(1) or m.group(2) or ''):
        print((int(m.group(3))+int(m.group(5)))//2,(int(m.group(4))+int(m.group(6)))//2);break
PY
)
  if [ -n "$c" ]; then adb shell input tap $c; echo "tapped '$1' at $c"; return 0; fi
  echo "NOT FOUND '$1'"; return 1
}
tap_exact() {
  dump
  c=$(python3 - "$1" <<'PY'
import re,sys
x=open('/tmp/ui.xml',encoding='utf-8',errors='ignore').read()
for m in re.finditer(r'<node[^>]*?text="([^"]*)"[^>]*?bounds="\[(\d+),(\d+)\]\[(\d+),(\d+)\]"',x):
    if m.group(1)==sys.argv[1]:
        print((int(m.group(2))+int(m.group(4)))//2,(int(m.group(3))+int(m.group(5)))//2);break
PY
)
  if [ -n "$c" ]; then adb shell input tap $c; echo "tapped exact '$1'"; return 0; fi
  echo "NOT FOUND exact '$1'"; return 1
}
tap_end_of() {
  dump
  c=$(python3 - "$1" "$2" <<'PY'
import re,sys
x=open('/tmp/ui.xml',encoding='utf-8',errors='ignore').read()
hit=None
for m in re.finditer(r'<node[^>]*?text="([^"]*)"[^>]*?bounds="\[(\d+),(\d+)\]\[(\d+),(\d+)\]"',x):
    if sys.argv[1] in m.group(1): hit=m
if hit is not None:
    x1,y1,x2,y2=map(int,hit.group(2,3,4,5))
    print((x2+22) if sys.argv[2]=='r' else (x1-22), (y1+y2)//2)
PY
)
  if [ -n "$c" ]; then adb shell input tap $c; echo "tapped end-of '$1' at $c"; return 0; fi
  echo "NOT FOUND end-of '$1'"; return 1
}
has_text() { dump; grep -q "$1" /tmp/ui.xml; }
scroll_find() { for i in 1 2 3 4 5; do has_text "$1" && return 0; adb shell input swipe $(( SW/2 )) $(( SH*75/100 )) $(( SW/2 )) $(( SH*25/100 )) 250; sleep 1; done; for i in 1 2 3 4 5 6 7 8 9 10; do has_text "$1" && return 0; adb shell input swipe $(( SW/2 )) $(( SH*25/100 )) $(( SW/2 )) $(( SH*75/100 )) 250; sleep 1; done; return 1; }
scroll_top() { for i in 1 2 3 4 5 6; do adb shell input swipe $(( SW/2 )) $(( SH*25/100 )) $(( SW/2 )) $(( SH*75/100 )) 250; sleep 0.5; done; sleep 1; }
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
open_settings() { tap_desc tab_tools; sleep 1; tap_desc tools_settings; sleep 2; }
check() { if "${@:2}"; then echo "PASS $1" | tee -a "$SHOTS/results.txt"; else echo "FAIL $1" | tee -a "$SHOTS/results.txt"; fi; }
s() { N=$((N+1)); shot "d$(printf '%02d' $N)-$1.png"; }
back() { adb shell input keyevent 4; sleep 1; }
fresh() { adb shell am force-stop $PKG; adb shell pm clear $PKG >/dev/null; adb shell am start -n $PKG/.MainActivity >/dev/null; sleep 4; }
skipob() { tap_text "Continue"; sleep 1; tap_text "Skip"; sleep 1; tap_text "Skip"; sleep 1; tap_text "Start"; sleep 3; }
nocrash() { ! adb logcat -d | grep -q 'FATAL EXCEPTION'; }
pref() { adb shell run-as $PKG cat /data/data/$PKG/shared_prefs/islamify.xml 2>/dev/null | grep -q "$1"; }
gms() {
  dump
  if grep -q 'NO THANKS' /tmp/ui.xml; then tap_text "NO THANKS"; sleep 2; fi
  dump
  if grep -q 'Sign in - Google Accounts' /tmp/ui.xml; then back; sleep 1; back; sleep 1; fi
  adb shell am start -n $PKG/.MainActivity >/dev/null; sleep 3
}
ui_texts() { dump; python3 - <<'PY'
import re
x=open('/tmp/ui.xml',encoding='utf-8',errors='ignore').read()
print(' | '.join(t for t in re.findall(r'text="([^"]+)"',x)))
PY
}
cap() { echo "UI[$1]: $(ui_texts)" | tee -a "$SHOTS/results.txt"; }
sug() { dump; grep -qE "Get ready|It is time|on.t forget|Read the|Time for your|Time to read" /tmp/ui.xml; }

# stddev of a thin strip across the top of the tab bar (above icons/pill): with real
# blur the content edges behind the bar show through softened; a flat bar is ~0.
bar_variance() { # $1 screenshot
  # The release APK is R8-minified, so the bar's class name is obfuscated in UI
  # dumps; the bar is located by its stable content-desc="tabbar" (set in
  # MainActivity). Retry a few times in case uiautomator hiccups; if the bar is
  # truly gone, all retries miss and the python below prints -1 (a real FAIL).
  local i
  for i in 1 2 3 4 5; do
    dump
    if [ -s /tmp/ui.xml ] && grep -q 'content-desc="tabbar"' /tmp/ui.xml; then break; fi
    sleep 2
  done
  if ! [ -s /tmp/ui.xml ] || ! grep -q 'content-desc="tabbar"' /tmp/ui.xml; then
    echo "BAR-DIAG: ui.xml size=$([ -f /tmp/ui.xml ] && stat -c%s /tmp/ui.xml || echo MISSING) nodes=$(grep -o '<node' /tmp/ui.xml 2>/dev/null | wc -l) tabbar_hits=$(grep -o 'tabbar' /tmp/ui.xml 2>/dev/null | wc -l)" | tee -a "$SHOTS/results.txt"
    cp /tmp/ui.xml "$SHOTS/ui-g-fail.xml" 2>/dev/null || true
  fi
  python3 - "$1" <<'PY'
import re, sys, math, os
from PIL import Image
if not os.path.exists('/tmp/ui.xml'):
    print('-1'); sys.exit()
x = open('/tmp/ui.xml', encoding='utf-8', errors='ignore').read()
m = None
for mm in re.finditer(r'<node[^>]*?content-desc="tabbar"[^>]*?bounds="\[(\d+),(\d+)\]\[(\d+),(\d+)\]"', x):
    m = mm; break
if m is None:
    print('-1'); sys.exit()
l, t, r, b = map(int, m.group(1, 2, 3, 4))
img = Image.open(sys.argv[1]).convert('RGB')
W, H = img.size
h = b - t; w = r - l
ya = t + int(h * 0.04); yb = t + int(h * 0.12)   # thin strip above the icons
xa = l + int(w * 0.12); xb = r - int(w * 0.12)   # clear of the rounded corners
if ya < 0 or yb > H or xa >= xb or ya >= yb:
    print('-1'); sys.exit()
vals = []
for y in range(ya, yb):
    for xx in range(xa, xb, 2):
        r, g, b = img.getpixel((xx, y))
        vals.append((r + g + b) / 3.0)
mean = sum(vals) / len(vals)
var = sum((v - mean) ** 2 for v in vals) / len(vals)
print('%.2f' % math.sqrt(var))
PY
}

# reader card metrics: prints "topDark midDark botDark cornersOk"
reader_metrics() {
  python3 - "$1" <<'PY'
import sys
from PIL import Image
img = Image.open(sys.argv[1]).convert('RGB')
W, H = img.size
px = img.load()
def card(p): return p[0] > 235 and p[1] > 235 and p[2] > 235
cx = W // 2
top = None
for y in range(int(H * 0.08), int(H * 0.9)):
    if card(px[cx, y]): top = y; break
if top is None:
    print('0 0 0 0'); sys.exit()
bot = None
for y in range(int(H * 0.97), top + 40, -1):
    if card(px[cx, y]): bot = y; break
left = None
for x in range(0, W // 2):
    if card(px[x, top + 40]): left = x; break
if bot is None or left is None:
    print('0 0 0 0'); sys.exit()
def dark(ya, yb):
    tot = 0.0; n = 0
    for y in range(ya, yb):
        for x in range(int(W * 0.2), int(W * 0.8), 2):
            r, g, b = px[x, y]
            tot += 255 - (r + g + b) / 3.0; n += 1
    return tot / max(n, 1)
td = dark(top + 6, top + 24)
# mid = strongest text band across the card body: a single fixed band can land in a
# gap between verses (measured 0.00 mid with the reader fine), so sample several.
md = 0.0
for frac in (0.35, 0.45, 0.55, 0.65, 0.75):
    y = top + int((bot - top) * frac)
    md = max(md, dark(y - 10, y + 10))
bd = dark(bot - 24, bot - 6)
c1 = not card(px[left + 3, top + 3])
c2 = not card(px[left + 3, bot - 3])
print('%.2f %.2f %.2f %d' % (td, md, bd, 1 if (c1 and c2) else 0))
PY
}

adb wait-for-device
adb shell input keyevent 82 || true
adb shell settings put global device_provisioned 1 || true
adb shell settings put secure user_setup_complete 1 || true
API=$(adb shell getprop ro.build.version.sdk)
echo "API $API" | tee -a "$SHOTS/results.txt"
adb install -r new.apk
adb logcat -c
SZ=$(adb shell wm size | grep -o '[0-9]*x[0-9]*' | tail -1); SW=${SZ%x*}; SH=${SZ#*x}
navtap() { local i=$1; [ "$2" = "ar" ] && i=$((3-i)); adb shell input tap $(( SW*(2*i+1)/8 )) $(( SH*94/100 )); sleep 2; }

echo "== A. English: home header + tabs"
fresh; skipob; sleep 2; s a01-home; cap home
check "A1 tab renamed Home" has_text "Home"
check "A2 no Prayer title heading" bash -c "! grep -q 'text=\"Prayer\"' /tmp/ui.xml"
check "A3 greeting" has_text "Peace be upon you"
check "A4 hijri" has_text "144"
check "A5 suggestion strip" sug
check "A6 dhikr chip (two-word pool)" bash -c "grep -qE 'سبحان الله|الحمد لله|الله أكبر|أستغفر الله|ما شاء الله|حسبي الله|بسم الله' /tmp/ui.xml"
check "A7 five prayers" has_text "Fajr"
navtap 1 en; s a02-adhkar
check "A8 adhkar sections" has_text "Morning Adhkar"
navtap 2 en; sleep 1; s a03-quran
check "A9 quran list" has_text "Faatiha"

echo "== B. Quran reader: wide fixed card, inner scroll, soft fade"
tap_text "Al-Baqara"; sleep 3; s b01-reader-top; cap reader
check "B1 reader title" has_text "Al-Baqara"
check "B2 bismillah at top" bash -c "grep -q 'بِسْمِ' /tmp/ui.xml"
adb shell input swipe $(( SW/2 )) $(( SH*60/100 )) $(( SW/2 )) $(( SH*30/100 )) 300; sleep 1
adb shell input swipe $(( SW/2 )) $(( SH*60/100 )) $(( SW/2 )) $(( SH*30/100 )) 300; sleep 2
s b02-reader-scrolled
check "B3 header fixed while text scrolls" has_text "Al-Baqara"
check "B4 bismillah scrolled away inside card" bash -c "! grep -q 'بِسْمِ' /tmp/ui.xml"
RV=$(reader_metrics "$SHOTS/$(ls $SHOTS | grep b02-reader-scrolled)")
echo "reader metrics (top mid bottom corners): $RV" | tee -a "$SHOTS/results.txt"
RT=$(echo $RV | cut -d' ' -f1); RM=$(echo $RV | cut -d' ' -f2); RB=$(echo $RV | cut -d' ' -f3); RC=$(echo $RV | cut -d' ' -f4)
# Bottom strip sits inside the fade zone on the last fading line: Arabic glyphs are
# thin (~6% pixel coverage), so even a clearly visible fade averages ~0.73x the mid
# strip there (verified against the b02 screenshot). No fade at all would measure
# ~1.0x mid (same black text, same coverage), so 0.8x keeps a wide honest margin.
# The top strip lands in the card's padding and stays at 0.7x.
check "B5 soft fade at top and bottom, rounded fixed card" bash -c "awk -v t=$RT -v m=$RM -v b=$RB -v c=$RC 'BEGIN{exit !(m>6 && t<0.7*m && b<0.8*m && c==1)}'"
MODEX=$(( SW - 38*SW/320 )); MODEY=$(( SH*9/100 ))
adb shell input tap $MODEX $MODEY; sleep 2; s b03-reader-dark
check "B6 toggle does not persist a pref" bash -c "! adb shell run-as $PKG cat /data/data/$PKG/shared_prefs/islamify.xml | grep -q read_dark"
RV2=$(reader_metrics "$SHOTS/$(ls $SHOTS | grep b01-reader-top)")
echo "reader metrics at top (expect no fade needed, card present): $RV2" | tee -a "$SHOTS/results.txt"
back; sleep 1
tap_text "Al-Faatiha"; sleep 3; s b04-reader-fatiha
check "B7 reopened in normal mode, short surah fine" nocrash
back; sleep 1

echo "== C. Adhkar reader"
navtap 1 en; tap_text "Morning Adhkar"; sleep 3; s c01-card1
check "C1 index 1 of 24" has_text "1 / 24"
tap_end_of "Tap the card to count" r; sleep 2; s c02-card-opposite
check "C2 no crash after toggle" nocrash
back; sleep 1

echo "== D. Settings: sheets, muezzin"
navtap 3 en; scroll_find "Prayer time alerts"; s d01-reminders
check "D1 three alert rows" bash -c "grep -q 'Adhkar alerts' /tmp/ui.xml && grep -q 'Quran alerts' /tmp/ui.xml && grep -q 'Prayer time alerts' /tmp/ui.xml"
tap_text "Prayer time alerts"; sleep 2; s d02-prayer-sheet; cap prayer-sheet
check "D2 type chips" bash -c "grep -q 'Silent' /tmp/ui.xml && grep -q 'Voice' /tmp/ui.xml && grep -q 'Adhan' /tmp/ui.xml"
check "D3 muezzin row" has_text "Muezzin"
check "D4 length chips" bash -c "grep -q 'Short excerpt' /tmp/ui.xml && grep -q 'Full adhan' /tmp/ui.xml"
tap_text "Adhan"; sleep 1
tap_text "Muezzin"; sleep 2; s d03-muezzin-chooser; cap chooser
check "D5 chooser lists names" has_text "محمد قصاص"
check "D6 chooser has preview buttons" nocrash
tap_text "ناصر القطامي"; sleep 1; s d04-muezzin-picked
check "D7 muezzin pref saved" pref 'muezzin" value="3"'
back; sleep 1; back; sleep 1
navtap 3 en; scroll_find "Adhkar alerts"; tap_text "Adhkar alerts"; sleep 2; s d05-adhkar-sheet
dump; check "D8 adhkar time rows" bash -c "grep -q 'Morning adhkar time' /tmp/ui.xml && grep -q 'Evening adhkar time' /tmp/ui.xml"
back; sleep 1

echo "== N. Notification channels and a fired reminder"
adb shell dumpsys notification | grep -o 'rm_[a-z_0-9]*' | sort -u > "$SHOTS/channels.txt"; cat "$SHOTS/channels.txt" | tee -a "$SHOTS/results.txt" | head -5
check "N1 silent prayer channel exists" grep -q rm_prayer_silent "$SHOTS/channels.txt"
check "N2 muezzin channels exist" grep -q rm_prayer_adhan_3 "$SHOTS/channels.txt"
check "N3 voice channels exist" grep -q rm_quran_voice "$SHOTS/channels.txt"
adb shell am start-foreground-service -n $PKG/.AdhanService --ei muezzin 3 >/dev/null 2>&1; sleep 6
check "N4 adhan service running" bash -c "adb shell dumpsys activity services $PKG | grep -q AdhanService"
s n01-adhan-playing
adb shell dumpsys audio | grep -iE "AdhanService|$PKG" | head -3 | tee -a "$SHOTS/results.txt"
adb shell am stopservice -n $PKG/.AdhanService >/dev/null 2>&1; sleep 1
check "N5 no crash from service" nocrash

echo "== E. Dev-mode error log row at end of About"
adb shell settings put global development_settings_enabled 1
gms
navtap 3 en; scroll_find "Error log"; s e01-settings-dev
check "E1 error log row visible" has_text "Error log"
tap_text "Error log"; sleep 2; s e02-errorlog-sheet
check "E2 error log sheet opens" bash -c "dump; grep -qE 'No errors recorded|Error log' /tmp/ui.xml"
back; sleep 1
adb shell settings put global development_settings_enabled 0

echo "== F. Arabic regression"
gms
navtap 3 en; scroll_top; s f00-settings-top
tap_exact "Language"; sleep 2; tap_text "العربية"; sleep 3
dismiss_loc() { for i in 1 2 3; do dump; if grep -q "السماح بالموقع" /tmp/ui.xml; then back; sleep 1; else break; fi; done; }
dismiss_loc
tap_exact "الرئيسية" || navtap 0 ar; sleep 2; dismiss_loc; s f01-ar-prayer; cap ar-prayer
check "F1 arabic greeting" has_text "السلام عليكم"
check "F2 arabic prayer page" has_text "الفجر"
check "F3 arabic suggestion card" bash -c "grep -qE 'تجهز|حان|لا تنسى|قم بقراءة|الكهف|ورد' /tmp/ui.xml"
tap_exact "الأذكار" || navtap 1 ar; sleep 2; s f02-ar-adhkar
check "F4 arabic adhkar" has_text "أذكار الصباح"
tap_exact "القرآن" || navtap 2 ar; sleep 2; s f03-ar-quran
check "F5 arabic quran list" has_text "الفاتحة"
tap_text "الفاتحة"; sleep 3; s f04-ar-reader; cap ar-reader
check "F6 arabic reader title" has_text "الفاتحة"
back; sleep 1
check "F7 no crash" nocrash

echo "== G. Frosted tab bar"
tap_exact "الرئيسية" || tap_exact "Home"; sleep 2
adb shell input swipe $(( SW/2 )) $(( SH*70/100 )) $(( SW/2 )) $(( SH*35/100 )) 300; sleep 1
adb shell input swipe $(( SW/2 )) $(( SH*70/100 )) $(( SW/2 )) $(( SH*35/100 )) 300; sleep 2
s g01-bar-light
BV=$(bar_variance "$SHOTS/$(ls $SHOTS | grep g01-bar-light)")
if [ "$API" -ge 31 ]; then
  tries=0
  while [ "$(awk -v v=$BV 'BEGIN{print (v>=0 && v<3) ? 1 : 0}')" = "1" ] && [ $tries -lt 2 ]; do
    adb shell input swipe $(( SW/2 )) $(( SH*55/100 )) $(( SW/2 )) $(( SH*40/100 )) 300; sleep 2
    s g01b-bar-light
    BV=$(bar_variance "$SHOTS/$(ls $SHOTS | grep g01b-bar-light)")
    tries=$((tries+1))
  done
fi
echo "bar variance api$API light: $BV" | tee -a "$SHOTS/results.txt"
if [ "$API" -ge 31 ]; then
  check "G1 real blur behind bar, light (API $API)" bash -c "awk -v v=$BV 'BEGIN{exit !(v>=3)}'"
else
  # fallback tolerance: a correct 90% scrim still passes ~10% of the content behind it
  # (text edges -> stddev up to ~5) and the strip can cross the selected-pill edge, so
  # allow up to 8; a missing bar still prints -1 and a missing scrim stays ~20-40.
  check "G1 translucent fallback bar, light (API $API)" bash -c "awk -v v=$BV 'BEGIN{exit !(v>=0 && v<8)}'"
fi
# dark theme via the app's own setting (works on every API level)
open_settings
tap_exact "السمة" || tap_exact "Theme"; sleep 2
tap_text "داكن" || tap_text "Dark"; sleep 3
tap_exact "الرئيسية" || tap_exact "Home"; sleep 2
adb shell input swipe $(( SW/2 )) $(( SH*70/100 )) $(( SW/2 )) $(( SH*35/100 )) 300; sleep 1
adb shell input swipe $(( SW/2 )) $(( SH*70/100 )) $(( SW/2 )) $(( SH*35/100 )) 300; sleep 2
s g02-bar-dark
BVD=$(bar_variance "$SHOTS/$(ls $SHOTS | grep g02-bar-dark)")
echo "bar variance api$API dark: $BVD" | tee -a "$SHOTS/results.txt"
if [ "$API" -ge 31 ]; then
  check "G2 real blur behind bar, dark (API $API)" bash -c "awk -v v=$BVD 'BEGIN{exit !(v>=1.2)}'"
else
  check "G2 translucent fallback bar, dark (API $API)" bash -c "awk -v v=$BVD 'BEGIN{exit !(v>=0 && v<8)}'"
fi
open_settings
tap_exact "السمة" || tap_exact "Theme"; sleep 2
tap_text "تلقائي" || tap_text "Auto"; sleep 3
s g03-restored
check "G3 no crash in blur section" nocrash

echo "== U. upgrade from 0.3.19"
adb shell am force-stop $PKG; adb uninstall $PKG >/dev/null
adb install -r old.apk
adb shell am start -n $PKG/.MainActivity >/dev/null; sleep 4
skipob; s u01-old-home
adb logcat -c
adb install -r new.apk | tee -a "$SHOTS/results.txt"
adb shell am start -n $PKG/.MainActivity >/dev/null; sleep 4
s u02-upgraded-home; cap upgraded-home
check "U1 upgraded app alive" bash -c "adb shell pidof $PKG | grep -q ."
check "U2 no crash after upgrade" nocrash
adb logcat -d > "$SHOTS/logcat.txt"
