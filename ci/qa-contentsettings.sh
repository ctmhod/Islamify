#!/usr/bin/env bash
# Content settings (إعدادات المحتوى): the general Settings page with its four rows, each of the four
# pages it opens, and the Fasting page. Screenshots only.
set -u
SHOTS=shots; mkdir -p "$SHOTS"; : > "$SHOTS/results.txt"
PKG=com.ctmhod.islamify
shot() { adb shell screencap -p /sdcard/s.png; adb pull /sdcard/s.png "$SHOTS/$1" >/dev/null; echo "shot $1"; }
dump() { adb shell rm -f /sdcard/ui.xml >/dev/null 2>&1; rm -f /tmp/ui.xml; adb shell uiautomator dump /sdcard/ui.xml >>"$SHOTS/dump.log" 2>&1; adb pull /sdcard/ui.xml /tmp/ui.xml >/dev/null 2>&1; }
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
tap_text() {
  dump
  c=$(python3 -c "
import re,sys
x=open('/tmp/ui.xml',encoding='utf-8',errors='ignore').read()
for m in re.finditer(r'<node[^>]*?text=\"([^\"]*)\"[^>]*?bounds=\"\[(\d+),(\d+)\]\[(\d+),(\d+)\]\"',x):
    if m.group(1)==sys.argv[1]:
        print((int(m.group(2))+int(m.group(4)))//2,(int(m.group(3))+int(m.group(5)))//2);break
" "$1")
  if [ -n "$c" ]; then adb shell input tap $c; echo "tapped '$1' at $c"; return 0; fi
  echo "NOT FOUND: '$1'"; return 1
}
SW=$(adb shell wm size | awk -F'[x ]' '{print $3}'); SH=$(adb shell wm size | awk -F'[x ]' '{print $4}')
sc_up() { adb shell input swipe $((SW/2)) $((SH/3)) $((SW/2)) $((SH*4/5)) 400 >/dev/null; sleep 1; }
sc_dn() { adb shell input swipe $((SW/2)) $((SH*4/5)) $((SW/2)) $((SH/3)) 400 >/dev/null; sleep 1; }
# A row deep in a scrolling page: scroll down until its content-desc is on screen, then tap it.
tap_desc_scroll() { local d="$1"; for i in 1 2 3 4 5 6; do
    dump
    if grep -q "content-desc=\"$d\"" /tmp/ui.xml; then tap_desc "$d" && return 0; fi
    sc_dn
  done; return 1; }
shot_named() { shot "$1"; echo "PASS shot $1" >> "$SHOTS/results.txt"; }

LAT=$(python3 -c 'import struct; print(struct.unpack("<q", struct.pack("<d", 30.0444))[0])')
LON=$(python3 -c 'import struct; print(struct.unpack("<q", struct.pack("<d", 31.2357))[0])')
seed() { # $1 lang, $2 theme (1 light, 2 dark)
cat > /tmp/prefs.xml <<XML
<?xml version='1.0' encoding='utf-8' standalone='yes' ?>
<map>
<boolean name="onboarded" value="true" />
<string name="lang">$1</string>
<int name="theme" value="$2" />
<boolean name="hindi" value="true" />
<string name="city_name">القاهرة</string>
<long name="city_lat" value="$LAT" />
<long name="city_lon" value="$LON" />
<string name="city_tz">Africa/Cairo</string>
<string name="city_method">MWL</string>
</map>
XML
adb push /tmp/prefs.xml /data/local/tmp/islamify-prefs.xml >/dev/null
adb shell run-as $PKG mkdir -p shared_prefs
adb shell run-as $PKG cp /data/local/tmp/islamify-prefs.xml shared_prefs/islamify.xml
adb shell am force-stop $PKG
}
launch() { adb shell am start -n $PKG/.MainActivity >/dev/null; sleep 4; }
open_settings() { adb shell am force-stop $PKG; launch; tap_desc tab_tools; sleep 2; tap_desc tools_settings; sleep 3; }
open_fasting() { adb shell am force-stop $PKG; launch; tap_desc tab_tools; sleep 2; tap_text "متتبع الصيام"; sleep 3; }

echo "== Content settings sweep (API $(adb shell getprop ro.build.version.sdk | tr -d '\r'))"
adb install -r app/build/outputs/apk/debug/app-universal-debug.apk | tee -a "$SHOTS/results.txt"

# ---------------- Arabic, light theme ----------------
adb shell pm clear $PKG >/dev/null; seed ar 1; open_settings
shot_named ar-01-settings-top.png
sc_dn; shot_named ar-02-settings-content.png
sc_dn; shot_named ar-03-settings-about.png

for id in adhkar quran prayer fast; do
  sc_up; sc_up; sc_up
  if tap_desc_scroll "cs_$id"; then
    sleep 2; shot_named "ar-04-cs-$id.png"
    if [ "$id" = "quran" ]; then
      # the size box and the preview verse sit below the fold
      sc_dn; shot_named ar-04b-cs-quran-preview.png
    fi
    if [ "$id" = "adhkar" ]; then
      # the last adhkar row must scroll clear of the tab bar
      sc_dn; sc_dn; sc_dn; shot_named ar-04b-cs-adhkar-bottom.png
    fi
    if [ "$id" = "prayer" ]; then
      # the custom mode lists the five prayers, each with its own sheet
      tap_text "مخصص" && sleep 2 && shot_named ar-05-cs-prayer-custom.png
      tap_desc "pp_fajr" && sleep 2 && shot_named ar-06-cs-prayer-fajr.png
      adb shell input keyevent 4; sleep 2
      tap_text "جميع الصلوات" && sleep 1
    fi
    tap_desc tools_back; sleep 2
  else
    echo "FAIL open cs_$id" | tee -a "$SHOTS/results.txt"
  fi
done

# the fasting page, light
open_fasting
shot_named ar-09-fasting-top.png
sc_dn; shot_named ar-10-fasting-more.png
sc_dn; shot_named ar-11-fasting-bottom.png

# ---------------- Arabic, dark theme ----------------
adb shell pm clear $PKG >/dev/null; seed ar 2; open_settings
sc_dn; shot_named ar-20-settings-content-dark.png
tap_desc_scroll cs_quran && sleep 2 && shot_named ar-21-cs-quran-dark.png
open_fasting
shot_named ar-22-fasting-dark-top.png
sc_dn; shot_named ar-23-fasting-dark-more.png

# ---------------- English, light theme ----------------
adb shell pm clear $PKG >/dev/null; seed en 1; open_settings
sc_dn; shot_named en-01-settings-content.png
tap_desc_scroll cs_quran && sleep 2 && shot_named en-02-cs-quran.png

nocrash() { ! adb logcat -d | grep -q 'FATAL EXCEPTION'; }
if nocrash; then echo "PASS no-crash" >> "$SHOTS/results.txt"; else echo "FAIL no-crash" | tee -a "$SHOTS/results.txt"; adb logcat -d | tail -60 >> "$SHOTS/results.txt"; fi
echo "== done"; ls "$SHOTS"
