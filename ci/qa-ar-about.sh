#!/usr/bin/env bash
# Islamify Arabic About-section QA: seed Arabic, open Settings, verify About strings are Arabic.
set -uo pipefail
SHOTS=./shots; mkdir -p "$SHOTS"; : > "$SHOTS/results.txt"
PKG=com.ctmhod.islamify
shot() { adb shell screencap -p /sdcard/s.png; adb pull /sdcard/s.png "$SHOTS/$1" >/dev/null; echo "shot $1"; }
dump() { adb shell uiautomator dump /sdcard/ui.xml >/dev/null 2>&1; adb pull /sdcard/ui.xml /tmp/ui.xml >/dev/null 2>&1; }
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
scroll_find() { for i in 1 2 3 4 5 6; do has_text "$1" && return 0; adb shell input swipe 540 1500 540 500 250; sleep 1; done; return 1; }
has_text() { dump; grep -qF "$1" /tmp/ui.xml; }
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
no_text() { ! has_text "$1"; }

seed() { # seed(lang)
  adb shell am force-stop $PKG; sleep 1
  printf '<?xml version="1.0" encoding="utf-8" standalone="yes" ?>\n<map><boolean name="onboarded" value="true" /><string name="lang">%s</string></map>\n' "$1" > /tmp/islamify.xml
  adb shell "run-as $PKG sh -c 'mkdir -p shared_prefs && cat > shared_prefs/islamify.xml'" < /tmp/islamify.xml
  adb shell "run-as $PKG cat shared_prefs/islamify.xml" | grep -q "onboarded" && echo "seed OK" || echo "SEED FAILED"
  adb shell am start -n $PKG/.MainActivity; sleep 4
}

adb wait-for-device
adb shell input keyevent 82 || true
adb install -r app/build/outputs/apk/debug/app-universal-debug.apk

# --- Arabic UI ---
seed ar
open_settings
check "arabic settings opens" has_text "اللغة"
check "About heading found after scroll" scroll_find "حول"
shot ar-01-about.png
check "check_updates is Arabic" has_text "التحقق من التحديثات"
check "source_code is Arabic" has_text "الشيفرة المصدرية"
check "report_issue is Arabic" scroll_find "الإبلاغ عن مشكلة"
shot ar-02-about-bottom.png
check "developer is Arabic" has_text "التواصل مع المطور"
check "no English Check updates left" no_text "Check updates"
check "no English Report issue left" no_text "Report issue"
check "no English Source code left" no_text "Source code"
check "no English Contact developer left" no_text "Contact developer"

# --- English UI regression ---
seed en
open_settings
check "english settings opens" has_text "Language"
check "English About heading found" scroll_find "About"
shot en-01-about.png
check "english check_updates intact" has_text "Check updates"
check "english source_code intact" has_text "Source code"
check "english report_issue intact" scroll_find "Report issue"
shot en-02-about-bottom.png
check "english developer intact" has_text "Contact developer"

echo "=== RESULTS ==="; cat "$SHOTS/results.txt"
