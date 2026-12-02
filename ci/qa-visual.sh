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
has_text() { dump; grep -q "$1" /tmp/ui.xml; }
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

# skip onboarding once in English so shared_prefs exists, then preseed Arabic+theme
adb shell am force-stop $PKG; adb shell pm clear $PKG >/dev/null
adb shell am start -n $PKG/.MainActivity >/dev/null; sleep 4
tap_text "Continue"; sleep 1; tap_text "Skip"; sleep 1; tap_text "Skip"; sleep 1; tap_text "Start"; sleep 3

for T in 1 2; do
  [ $T -eq 1 ] && TH=light || TH=dark
  set_theme $PKG $T
  adb shell am start -n $PKG/.MainActivity >/dev/null; sleep 5
  shot "app-$TH-01-home.png"
  sc_dn; shot "app-$TH-02-home-scrolled.png"
  tap_desc tab_adhkar; sleep 2; shot "app-$TH-03-adhkar.png"
  tap_text "أذكار الصباح"; sleep 2; shot "app-$TH-04-adhkar-reader.png"
  tap_desc tab_quran; sleep 2; shot "app-$TH-05-quran-list.png"
  tap_text "الفاتحة"; sleep 3; shot "app-$TH-06-quran-reader.png"
  sc_dn; shot "app-$TH-07-quran-reader-mid.png"
  tap_desc tab_tools; sleep 2; shot "app-$TH-08-tools.png"
  sc_dn; shot "app-$TH-09-tools-scrolled.png"
  adb shell input swipe $((SW/2)) $((SH/4)) $((SW/2)) $((SH*3/4)) 500 >/dev/null; sleep 1
  tap_row "اتجاه القبلة"; sleep 3; shot "app-$TH-10-qibla.png"; tap_desc tools_back; sleep 1
  tap_row "متتبع الصلاة"; sleep 2; shot "app-$TH-11-ptrack.png"; tap_desc tools_back; sleep 1
  tap_row "متتبع القرآن"; sleep 2; shot "app-$TH-12-qtrack.png"; tap_desc tools_back; sleep 1
  tap_row "متتبع الصيام"; sleep 2; shot "app-$TH-13-fasting.png"; tap_desc tools_back; sleep 1
  tap_row "الاستماع للقرآن"; sleep 3; shot "app-$TH-14-listen.png"; tap_desc tools_back; sleep 1
  tap_row "السبحة الإلكترونية"; sleep 2; shot "app-$TH-15-tasbih.png"; adb shell input swipe 160 500 160 200 500; sleep 1; shot "app-$TH-15b-tasbih-scrolled.png"; tap_desc tools_back; sleep 1
  tap_row "وضع الصلاة"; sleep 2; shot "app-$TH-16-pmode.png"; adb shell input swipe 160 500 160 200 500; sleep 1; shot "app-$TH-16b-pmode-scrolled.png"; tap_desc tools_back; sleep 1
  tap_row "إضافات الشاشة"; sleep 2; shot "app-$TH-17-extras.png"; tap_desc tools_back; sleep 1
  tap_desc tools_settings; sleep 2; shot "app-$TH-18-settings.png"
  sc_dn; shot "app-$TH-19-settings-scrolled.png"
  tap_row "تنبيهات الصيام"; sleep 2; shot "app-$TH-20-fasting-sheet.png"
  adb shell input keyevent 4; sleep 1
  tap_desc tools_back; sleep 1
done
check "app no crash" nocrash

# Lite
adb shell am force-stop $PKGL; adb shell pm clear $PKGL >/dev/null
adb shell monkey -p $PKGL -c android.intent.category.LAUNCHER 1 >/dev/null; sleep 4
tap_text "Continue"; sleep 1; tap_text "Continue"; sleep 1; tap_text "Start"; sleep 3
for T in 1 2; do
  [ $T -eq 1 ] && TH=light || TH=dark
  set_theme $PKGL $T
  adb shell monkey -p $PKGL -c android.intent.category.LAUNCHER 1 >/dev/null; sleep 5
  shot "lite-$TH-01-home.png"
  tap_desc tab_adhkar; sleep 2; shot "lite-$TH-02-adhkar.png"
  tap_desc tab_quran; sleep 2; shot "lite-$TH-03-quran-list.png"
  tap_text "الفاتحة"; sleep 3; shot "lite-$TH-04-quran-reader.png"
  tap_desc tab_settings || tap_text "الإعدادات"; sleep 2; shot "lite-$TH-05-settings.png"
done
check "lite no crash" nocrash
echo DONE
! grep -q '^FAIL' "$SHOTS/results.txt"
