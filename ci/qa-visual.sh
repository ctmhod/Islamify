#!/usr/bin/env bash
# Combined visual sweep: Arabic, light + dark, the full app and Lite.
# Captures screenshots only (plus a no-crash check per app); the review itself
# is done by reading the artifacts against the approved mockups.
set -u
SHOTS=shots; mkdir -p "$SHOTS"; : > "$SHOTS/results.txt"
PKG=com.ctmhod.islamify
PKGL=com.ctmhod.islamify.lite

shot() { adb shell screencap -p /sdcard/s.png; adb pull /sdcard/s.png "$SHOTS/$1" >/dev/null; echo "shot $1"; }
dump() { adb shell rm -f /sdcard/ui.xml >/dev/null 2>&1; rm -f /tmp/ui.xml; adb shell uiautomator dump /sdcard/ui.xml >>"$SHOTS/dump.log" 2>&1; adb pull /sdcard/ui.xml /tmp/ui.xml >/dev/null 2>&1; }
tap_text() {
  dump
  c=$(python3 -c "
import re,sys
x=open('/tmp/ui.xml',encoding='utf-8',errors='ignore').read()
needle=sys.argv[1]
best=None
for m in re.finditer(r'<node[^>]*?text=\"([^\"]*)\"[^>]*?bounds=\"\[(\d+),(\d+)\]\[(\d+),(\d+)\]\"',x):
    if needle in m.group(1):
        cx=(int(m.group(2))+int(m.group(4)))//2; cy=(int(m.group(3))+int(m.group(5)))//2
        best=(cx,cy);break
print(f'{best[0]} {best[1]}' if best else '')
" "$1")
  if [ -n "$c" ]; then adb shell input tap $c; echo "tapped '$1' at $c"; return 0; fi
  echo "NOT FOUND: '$1'"; return 1
}
tap_exact() {
  dump
  c=$(python3 -c "
import re,sys
x=open('/tmp/ui.xml',encoding='utf-8',errors='ignore').read()
for m in re.finditer(r'<node[^>]*?text=\"([^\"]*)\"[^>]*?bounds=\"\[(\d+),(\d+)\]\[(\d+),(\d+)\]\"',x):
    if m.group(1)==sys.argv[1]:
        print((int(m.group(2))+int(m.group(4)))//2,(int(m.group(3))+int(m.group(5)))//2);break
" "$1")
  if [ -n "$c" ]; then adb shell input tap $c; echo "tapped exact '$1' at $c"; return 0; fi
  echo "NOT FOUND exact: '$1'"; return 1
}
tap_desc() {
  dump
  c=$(python3 -c "
import re,sys
x=open('/tmp/ui.xml',encoding='utf-8',errors='ignore').read()
for m in re.finditer(r'<node[^>]*?content-desc=\"([^\"]*)\"[^>]*?bounds=\"\[(\d+),(\d+)\]\[(\d+),(\d+)\]\"',x):
    if m.group(1)==sys.argv[1]:
        print((int(m.group(2))+int(m.group(4)))//2,(int(m.group(3))+int(m.group(5)))//2);break
" "$1")
  if [ -n "$c" ]; then adb shell input tap $c; echo "tapped desc '$1' at $c"; return 0; fi
  echo "NOT FOUND desc: '$1'"; return 1
}
SW=$(adb shell wm size | awk -F'[x ]' '{print $3}'); SH=$(adb shell wm size | awk -F'[x ]' '{print $4}')
sc_dn() { adb shell input swipe $((SW/2)) $((SH*3/4)) $((SW/2)) $((SH/4)) 500 >/dev/null; sleep 1; }
has_text() { for i in 1 2 3; do dump; grep -q "$1" /tmp/ui.xml && return 0; sleep 2; done; return 1; }
tap_row() { local lbl="$1"; for i in 1 2 3 4 5; do
  dump
  y=$(python3 -c "
import re,sys
x=open('/tmp/ui.xml',encoding='utf-8',errors='ignore').read()
for m in re.finditer(r'<node[^>]*?text=\"([^\"]*)\"[^>]*?bounds=\"\[(\d+),(\d+)\]\[(\d+),(\d+)\]\"',x):
    if m.group(1)==sys.argv[1]:
        print((int(m.group(3))+int(m.group(5)))//2);break
" "$lbl")
  if [ -n "$y" ]; then
    if [ "$y" -gt $((SH*4/5)) ]; then
      adb shell input swipe $((SW/2)) $((SH/2)) $((SW/2)) $((SH/2 - SH/6)) 500 >/dev/null; sleep 1
    fi
    tap_exact "$lbl" && return 0
  fi
  sc_dn
done; return 1; }
has_desc() { for i in 1 2 3; do dump; grep -q "content-desc=\"$1\"" /tmp/ui.xml && return 0; sleep 2; done; return 1; }
# Verify the screen is what we think it is before capturing; on mismatch record a
# FAIL and relaunch the app so later shots don't cascade into wrong screens.
shot_at() { # $1 name, $2 desc|text, $3 marker, $4 pkg
  local ok=1
  if [ "$2" = desc ]; then has_desc "$3" && ok=0; else has_text "$3" && ok=0; fi
  if [ $ok -eq 0 ]; then
    echo "PASS shot_at $1" >> "$SHOTS/results.txt"
  else
    echo "FAIL shot_at $1 (missing $2 '$3')" | tee -a "$SHOTS/results.txt"
    if [ "$4" = "$PKG" ]; then adb shell am start -n $PKG/.MainActivity >/dev/null; else adb shell monkey -p $PKGL -c android.intent.category.LAUNCHER 1 >/dev/null; fi
    sleep 4
  fi
  shot "$1"
}
# After leaving a tools sub-page we must be back on the tools tab.
assert_tools() { if ! has_desc tools_settings && ! has_desc tools_settings; then
  echo "FAIL tools-context (tools_settings missing)" | tee -a "$SHOTS/results.txt"
  adb shell am start -n $PKG/.MainActivity >/dev/null; sleep 4; tap_desc tab_tools; sleep 2
fi; }
nocrash() { ! adb logcat -d | grep -q 'FATAL EXCEPTION'; }
check() { if "${@:2}"; then echo "PASS $1" | tee -a "$SHOTS/results.txt"; else echo "FAIL $1" | tee -a "$SHOTS/results.txt"; fi; }

set_theme() { # $1 = pkg, $2 = 1 light / 2 dark
cat > /tmp/prefs.xml <<XML
<?xml version='1.0' encoding='utf-8' standalone='yes' ?>
<map>
<boolean name="onboarded" value="true" />
<string name="lang">ar</string>
<int name="theme" value="$2" />
</map>
XML
adb push /tmp/prefs.xml /data/local/tmp/islamify-prefs.xml >/dev/null
adb shell run-as $1 cp /data/local/tmp/islamify-prefs.xml shared_prefs/islamify.xml
adb shell am force-stop $1
}

echo "== Visual sweep (API $(adb shell getprop ro.build.version.sdk | tr -d '\r'))"
adb install -r app/build/outputs/apk/debug/app-universal-debug.apk | tee -a "$SHOTS/results.txt"
adb install -r lite/build/outputs/apk/debug/lite-debug.apk | tee -a "$SHOTS/results.txt"

# ---- setup screens: gate against the lost-side-margins regression ----
# Onboarding pads itself 24/36/24/16dp plus system-bar insets and must keep those
# margins through state changes: picking a city opens a sheet, which re-dispatches
# insets, and the old edgePad listener answered a re-dispatch by REPLACING the padding
# and wiping the side margins. Seed each step, shoot it, and assert the primary
# button is never full-bleed.
launch_app() { if [ "$1" = "$PKG" ]; then adb shell am start -n $PKG/.MainActivity >/dev/null; else adb shell monkey -p $PKGL -c android.intent.category.LAUNCHER 1 >/dev/null; fi; }
LAT=$(python3 -c 'import struct; print(struct.unpack("<q", struct.pack("<d", 30.0444))[0])')
LON=$(python3 -c 'import struct; print(struct.unpack("<q", struct.pack("<d", 31.2357))[0])')
seed_ob() { # $1 pkg, $2 step, $3 with city (0/1)
  local CITY=""
  if [ "$3" = 1 ]; then CITY="<string name=\"city_name\">القاهرة</string>
<long name=\"city_lat\" value=\"$LAT\" />
<long name=\"city_lon\" value=\"$LON\" />
<string name=\"city_tz\">Africa/Cairo</string>"; fi
  cat > /tmp/prefs.xml <<XML
<?xml version='1.0' encoding='utf-8' standalone='yes' ?>
<map>
<string name="lang">ar</string>
<int name="ob_step" value="$2" />
$CITY
</map>
XML
  adb push /tmp/prefs.xml /data/local/tmp/islamify-prefs.xml >/dev/null
  # after pm clear the shared_prefs dir does not exist yet, so create it or the cp fails
  # silently and the first seeded step renders with defaults (English on the emulator)
  adb shell run-as $1 mkdir -p shared_prefs
  adb shell run-as $1 cp /data/local/tmp/islamify-prefs.xml shared_prefs/islamify.xml
  adb shell am force-stop $1
}
ob_gate() { # $1 name: the primary button must keep side margins (never full-bleed)
  dump
  python3 - "$1" "$SW" <<'PY' | tee -a "$SHOTS/results.txt"
import re, sys
name, sw = sys.argv[1], int(sys.argv[2])
x = open('/tmp/ui.xml', encoding='utf-8', errors='ignore').read()
hit = None
for m in re.finditer(r'<node[^>]*?text="([^"]*)"[^>]*?bounds="\[(\d+),(\d+)\]\[(\d+),(\d+)\]"', x):
    if m.group(1) in ("متابعة", "ابدأ", "Continue", "Start"):
        hit = (int(m.group(2)), int(m.group(4))); break
if hit is None:
    print(f"FAIL ob {name} (primary button not found)")
elif hit[0] < 24 or sw - hit[1] < 24:
    print(f"FAIL ob {name} (button full-bleed: left={hit[0]} right-margin={sw - hit[1]})")
else:
    print(f"PASS ob {name}")
PY
}
for P in "$PKG" "$PKGL"; do
  [ "$P" = "$PKG" ] && TAG=app || TAG=lite
  adb shell am force-stop $P; adb shell pm clear $P >/dev/null
  seed_ob $P 0 0; launch_app $P; sleep 4
  shot_at "$TAG-ob-0-lang.png" text "اختر لغتك" $P; ob_gate "$TAG-0-lang"
  seed_ob $P 1 0; launch_app $P; sleep 4
  shot_at "$TAG-ob-1-loc.png" text "مواقيت الصلاة" $P; ob_gate "$TAG-1-loc"
  if tap_text "اختيار مدينة"; then sleep 2; adb shell input keyevent 4; sleep 2; ob_gate "$TAG-1-loc-after-sheet"; fi
  seed_ob $P 1 1; launch_app $P; sleep 4
  shot_at "$TAG-ob-1b-loc-city.png" text "اليوم في" $P; ob_gate "$TAG-1b-loc-city"
  seed_ob $P 2 0; launch_app $P; sleep 4
  if [ "$P" = "$PKG" ]; then
    shot_at "$TAG-ob-2-notif.png" text "التذكيرات" $P; ob_gate "$TAG-2-notif"
    seed_ob $P 3 0; launch_app $P; sleep 4
    shot_at "$TAG-ob-3-app.png" text "اجعله على ذوقك" $P; ob_gate "$TAG-3-app"
  else
    shot_at "$TAG-ob-2-app.png" text "اجعله على ذوقك" $P; ob_gate "$TAG-2-app"
  fi
done

# skip onboarding once in English so shared_prefs exists, then preseed Arabic+theme
adb shell am force-stop $PKG; adb shell pm clear $PKG >/dev/null
adb shell am start -n $PKG/.MainActivity >/dev/null; sleep 4
tap_text "Continue"; sleep 1; tap_text "Skip"; sleep 1; tap_text "Skip"; sleep 1; tap_text "Start"; sleep 3

for T in 1 2; do
  [ $T -eq 1 ] && TH=light || TH=dark
  set_theme $PKG $T
  adb shell am start -n $PKG/.MainActivity >/dev/null; sleep 5
  shot_at "app-$TH-01-home.png" text "السلام" $PKG
  sc_dn; shot_at "app-$TH-02-home-scrolled.png" desc tab_home $PKG
  tap_desc tab_adhkar; sleep 2; shot_at "app-$TH-03-adhkar.png" text "أذكار الصباح" $PKG
  tap_text "أذكار الصباح"; sleep 2; shot_at "app-$TH-04-adhkar-reader.png" desc reader_back $PKG
  tap_desc reader_back; sleep 2
  # sleep session: count through to the two full-surah cards (Sajdah pos 14, Mulk pos 15)
  tap_row "أذكار النوم"; sleep 2; shot_at "app-$TH-04b-adhkar-sleep.png" desc reader_back $PKG
  for i in $(seq 1 19); do adb shell input tap $((SW/2)) $((SH/2)); sleep 1; done
  shot_at "app-$TH-04c-sleep-sajdah.png" text "سورة السجدة" $PKG
  adb shell input swipe $((SW/2)) $((SH*2/3)) $((SW/2)) $((SH/3)) 500; sleep 1
  shot_at "app-$TH-04d-sleep-sajdah-scrolled.png" desc reader_back $PKG
  adb shell input tap $((SW/2)) $((SH/2)); sleep 2
  shot_at "app-$TH-04e-sleep-mulk.png" text "سورة الملك" $PKG
  tap_desc reader_back; sleep 2
  # completion card: count through the wake-up set (4 cards, count 1) and shoot the done state
  tap_row "أذكار الاستيقاظ"; sleep 2
  for i in 1 2 3 4 5; do adb shell input tap $((SW/2)) $((SH/2)); sleep 1; done
  shot_at "app-$TH-04f-adhkar-done.png" text "أحسنت" $PKG
  tap_desc reader_back; sleep 2
  tap_desc tab_quran; sleep 2; shot_at "app-$TH-05-quran-list.png" text "الفاتحة" $PKG
  tap_text "الفاتحة"; sleep 3; shot_at "app-$TH-06-quran-reader.png" desc reader_back $PKG
  sc_dn; shot_at "app-$TH-07-quran-reader-mid.png" desc reader_back $PKG
  tap_desc reader_back; sleep 2
  tap_desc tab_tools; sleep 2; shot_at "app-$TH-08-tools.png" desc tools_settings $PKG
  sc_dn; shot_at "app-$TH-09-tools-scrolled.png" desc tab_tools $PKG
  adb shell input swipe $((SW/2)) $((SH/4)) $((SW/2)) $((SH*3/4)) 500 >/dev/null; sleep 1
  tap_desc tools_settings; sleep 2; shot_at "app-$TH-09b-settings.png" desc tools_back $PKG; tap_desc tools_back; sleep 1; assert_tools
  tap_row "اتجاه القبلة"; sleep 3; shot_at "app-$TH-10-qibla.png" desc tools_back $PKG; tap_desc tools_back; sleep 1; assert_tools
  # granted state: real compass with GPS/stored-city bearing
  adb shell pm grant $PKG android.permission.ACCESS_FINE_LOCATION >/dev/null 2>&1
  tap_row "اتجاه القبلة"; sleep 3; shot_at "app-$TH-10b-qibla-granted.png" desc tools_back $PKG; tap_desc tools_back; sleep 1; assert_tools
  tap_row "متتبع الصلاة"; sleep 2; shot_at "app-$TH-11-ptrack.png" desc tools_back $PKG; tap_desc tools_back; sleep 1; assert_tools
  tap_row "متتبع القرآن"; sleep 2; shot_at "app-$TH-12-qtrack.png" desc tools_back $PKG; tap_desc tools_back; sleep 1; assert_tools
  tap_row "متتبع الصيام"; sleep 2; shot_at "app-$TH-13-fasting.png" desc tools_back $PKG; tap_desc tools_back; sleep 1; assert_tools
  tap_row "الاستماع للقرآن"; sleep 3; shot_at "app-$TH-14-listen.png" desc tools_back $PKG
  # pinned player bar: start Baqarah, pause, resume, stop
  tap_desc ln_surah_2; sleep 7
  ln_ok=0; for i in $(seq 1 20); do adb shell run-as $PKG cat /data/data/$PKG/shared_prefs/islamify.xml 2>/dev/null | grep -q 'name="dbg_listen_state">playing<' && { ln_ok=1; break; }; sleep 3; done
  [ $ln_ok -eq 1 ] && echo "PASS listen playback started ($TH)" >> "$SHOTS/results.txt" || echo "FAIL listen playback started ($TH)" | tee -a "$SHOTS/results.txt"
  shot "app-$TH-14b-listen-player.png"
  adb shell am start -n $PKG/.MainActivity --es qa_listen pause >/dev/null; sleep 3; shot_at "app-$TH-14c-listen-paused.png" desc ln_play $PKG
  adb shell am start -n $PKG/.MainActivity --es qa_listen stop >/dev/null; sleep 2; shot_at "app-$TH-14d-listen-stopped.png" desc tools_back $PKG
  tap_desc tools_back; sleep 1; assert_tools
  tap_row "السبحة الإلكترونية"; sleep 2; shot_at "app-$TH-15-tasbih.png" desc tools_back $PKG; adb shell input swipe 160 500 160 200 500; sleep 1; shot_at "app-$TH-15b-tasbih-scrolled.png" desc tools_back $PKG
  # large font + display size: the title and dhikr chips must keep their margins (user report)
  adb shell settings put system font_scale 1.3 >/dev/null; sleep 1; launch_app $PKG; sleep 2
  tap_desc tab_tools; sleep 2; tap_row "السبحة الإلكترونية"; sleep 2
  shot_at "app-$TH-15c-tasbih-bigfont.png" desc tools_back $PKG
  adb shell settings put system font_scale 1.0 >/dev/null; sleep 1; launch_app $PKG; sleep 2
  tap_desc tab_tools; sleep 2; tap_row "السبحة الإلكترونية"; sleep 2
  # tap rules: ONLY the counter card counts (user requirement) - a tap outside the
  # card must leave the count alone, a tap on the card adds exactly one
  cnt0=$(adb shell run-as $PKG cat /data/data/$PKG/shared_prefs/islamify.xml 2>/dev/null | grep -o 'name="tb_count" value="[0-9]*"' | grep -o '[0-9]*$'); [ -z "$cnt0" ] && cnt0=0
  adb shell input tap 160 40 >/dev/null; sleep 1
  cntX=$(adb shell run-as $PKG cat /data/data/$PKG/shared_prefs/islamify.xml 2>/dev/null | grep -o 'name="tb_count" value="[0-9]*"' | grep -o '[0-9]*$'); [ -z "$cntX" ] && cntX=0
  [ "$cntX" = "$cnt0" ] && echo "PASS tasbih outside tap does not count ($TH)" >> "$SHOTS/results.txt" || echo "FAIL tasbih outside tap does not count ($TH: $cnt0 -> $cntX)" | tee -a "$SHOTS/results.txt"
  adb shell input tap 160 330 >/dev/null; sleep 1
  cnt1=$(adb shell run-as $PKG cat /data/data/$PKG/shared_prefs/islamify.xml 2>/dev/null | grep -o 'name="tb_count" value="[0-9]*"' | grep -o '[0-9]*$'); [ -z "$cnt1" ] && cnt1=0
  [ "$cnt1" = "$((cnt0+1))" ] && echo "PASS tasbih card tap counts once ($TH)" >> "$SHOTS/results.txt" || echo "FAIL tasbih card tap counts once ($TH: $cnt0 -> $cnt1)" | tee -a "$SHOTS/results.txt"
  shot "app-$TH-15d-tasbih-tapped.png"
  # dhikr tile opens the picker with exactly the 6 adhkar
  tap_row "سبحان الله"; sleep 2
  shot_at "app-$TH-15e-tasbih-picker.png" text "اللهم صل وسلم على سيدنا محمد" $PKG
  adb shell input keyevent 4 >/dev/null; sleep 1
  tap_desc tools_back; sleep 1; assert_tools
  tap_row "وضع الصلاة"; sleep 2; shot_at "app-$TH-16-pmode.png" desc tools_back $PKG
  tap_desc tgl_pmode; sleep 2; shot_at "app-$TH-16c-pmode-master-on.png" desc tools_back $PKG; tap_desc tgl_pmode; sleep 1
  adb shell input swipe 160 500 160 200 500; sleep 1; shot_at "app-$TH-16b-pmode-scrolled.png" desc tools_back $PKG; tap_desc tools_back; sleep 1; assert_tools
  tap_row "إضافات الشاشة"; sleep 2; shot_at "app-$TH-17-extras.png" desc tools_back $PKG; tap_desc tools_back; sleep 1; assert_tools
  tap_desc tools_settings; sleep 2; shot_at "app-$TH-18-settings.png" text "الإعدادات" $PKG
  sc_dn; shot_at "app-$TH-19-settings-scrolled.png" desc tools_back $PKG
  tap_row "تنبيهات الصيام"; sleep 2; shot_at "app-$TH-20-fasting-sheet.png" text "تنبيهات الصيام" $PKG
  adb shell input keyevent 4; sleep 1
  tap_desc tools_back; sleep 1; assert_tools
done
# DND access: Islamify must appear on the policy-access list (declares ACCESS_NOTIFICATION_POLICY)
adb shell am start -a android.settings.NOTIFICATION_POLICY_ACCESS_SETTINGS >/dev/null; sleep 3
shot "app-$(adb shell getprop ro.build.version.sdk | tr -d '\r')-dnd-access.png"
dump; check "Islamify listed in DND access (API $(adb shell getprop ro.build.version.sdk | tr -d '\r'))" grep -q Islamify /tmp/ui.xml
adb shell input keyevent 4; sleep 1
check "app no crash" nocrash

# Lite
adb shell am force-stop $PKGL; adb shell pm clear $PKGL >/dev/null
adb shell monkey -p $PKGL -c android.intent.category.LAUNCHER 1 >/dev/null; sleep 4
tap_text "Continue"; sleep 1; tap_text "Continue"; sleep 1; tap_text "Start"; sleep 3
for T in 1 2; do
  [ $T -eq 1 ] && TH=light || TH=dark
  set_theme $PKGL $T
  adb shell monkey -p $PKGL -c android.intent.category.LAUNCHER 1 >/dev/null; sleep 5
  shot_at "lite-$TH-01-home.png" text "السلام" $PKGL
  tap_desc tab_adhkar; sleep 2; shot_at "lite-$TH-02-adhkar.png" text "أذكار الصباح" $PKGL
  # completion card: Lite shows only morning/evening adhkar, and the morning set is 263
  # taps, so seed the set as finished today and open it - the done state is data-driven
  DAY=$(adb shell date +%F | tr -d '\r')
  adb shell run-as $PKGL cat /data/data/$PKGL/shared_prefs/islamify.xml > /tmp/lite-prefs.xml 2>/dev/null
  python3 - "$DAY" <<'PY'
import json, re, sys
d = json.load(open('app/src/main/assets/adhkar.json', encoding='utf-8'))
# all done except the last card (1 left): the reader opens at the first
# unfinished card, so one tap finishes the set and lands on the done page
cards = d['morning']
add = ''.join('<int name="r_morning_%s" value="%d" />' % (c['id'], 1 if c is cards[-1] else 0) for c in cards)
x = open('/tmp/lite-prefs.xml', encoding='utf-8').read()
x = re.sub(r'<string name="day">[^<]*</string>', '', x)
x = x.replace('</map>', '<string name="day">%s</string>%s</map>' % (sys.argv[1], add))
open('/tmp/lite-prefs.xml', 'w', encoding='utf-8').write(x)
PY
  adb push /tmp/lite-prefs.xml /data/local/tmp/lite-prefs.xml >/dev/null
  adb shell run-as $PKGL cp /data/local/tmp/lite-prefs.xml shared_prefs/islamify.xml
  adb shell am force-stop $PKGL; sleep 1; launch_app $PKGL; sleep 3
  tap_desc tab_adhkar; sleep 2
  tap_text "أذكار الصباح"; sleep 2
  adb shell input tap $((SW/2)) $((SH/2)); sleep 2
  shot_at "lite-$TH-02b-adhkar-done.png" text "أحسنت" $PKGL
  tap_desc reader_back; sleep 2
  tap_desc tab_quran; sleep 2; shot_at "lite-$TH-03-quran-list.png" text "الفاتحة" $PKGL
  tap_text "الفاتحة"; sleep 3; shot_at "lite-$TH-04-quran-reader.png" desc reader_back $PKGL
  tap_desc reader_back; sleep 2
  tap_desc tab_settings || tap_text "الإعدادات"; sleep 2; shot_at "lite-$TH-05-settings.png" text "الإعدادات" $PKGL
done
check "lite no crash" nocrash
echo DONE
! grep -q '^FAIL' "$SHOTS/results.txt"
