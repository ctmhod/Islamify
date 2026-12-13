#!/usr/bin/env bash
# Islamify About QA: the six rows in his order in both languages, the seventh (Error log) absent
# with developer options off, no version number, and the Privacy policy sheet opens.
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

order() {
  dump
  python3 - "$@" <<'PY'
import re,sys
x=open('/tmp/ui.xml',encoding='utf-8',errors='ignore').read()
want=sys.argv[1:]
found={}
for m in re.finditer(r'<node[^>]*?text="([^"]*)"[^>]*?bounds="\[(\d+),(\d+)\]\[(\d+),(\d+)\]"',x):
    for w in want:
        if w in m.group(1) and w not in found:
            found[w]=(int(m.group(3))+int(m.group(5)))//2
for w in want:
    print(f"  {w}: y={found.get(w,'MISSING')}")
ys=[found[w] for w in want if w in found]
ok = len(ys)==len(want) and ys==sorted(ys)
print("ORDER", "PASS" if ok else "FAIL")
PY
}

seed() {
  adb shell am force-stop $PKG; sleep 1
  printf '<?xml version="1.0" encoding="utf-8" standalone="yes" ?>\n<map><boolean name="onboarded" value="true" /><string name="lang">%s</string></map>\n' "$1" > /tmp/islamify.xml
  adb shell "run-as $PKG sh -c 'mkdir -p shared_prefs && cat > shared_prefs/islamify.xml'" < /tmp/islamify.xml
  adb shell "run-as $PKG cat shared_prefs/islamify.xml" | grep -q "onboarded" && echo "seed OK" || echo "SEED FAILED"
  adb shell am start -n $PKG/.MainActivity; sleep 4
}

adb wait-for-device
adb shell input keyevent 82 || true
# the emulator is x86_64; Islamify splits by ABI, so install that split
APK=$(ls app/build/outputs/apk/debug/app-x86_64-debug.apk 2>/dev/null || ls app/build/outputs/apk/debug/app-arm64-v8a-debug.apk 2>/dev/null || ls app/build/outputs/apk/debug/*.apk | head -1)
echo "installing $APK"
adb install -r "$APK"

# --- Arabic UI ---
seed ar
open_settings
check "arabic settings opens" has_text "اللغة"
check "About heading found after scroll" scroll_find "حول"
shot ar-01-about.png
check "check for updates is Arabic" has_text "التحقق من التحديثات"
check "source code is Arabic" has_text "الشيفرة المصدرية"
check "report an issue is Arabic" scroll_find "الإبلاغ عن مشكلة"
check "contact developer is Arabic" has_text "التواصل مع المطور"
check "share the app is Arabic" scroll_find "مشاركة التطبيق"
check "privacy policy is Arabic" scroll_find "سياسة الخصوصية"
shot ar-02-about-bottom.png
check "no version line" no_text "لديك الإصدار"
check "no Error log row with developer options off" no_text "سجل الأخطاء"
echo "--- Arabic order ---" | tee -a "$SHOTS/results.txt"
order "التحقق من التحديثات" "الشيفرة المصدرية" "الإبلاغ عن مشكلة" "التواصل مع المطور" "مشاركة التطبيق" "سياسة الخصوصية" | tee -a "$SHOTS/results.txt"
check "privacy sheet opens" tap_text "سياسة الخصوصية"
sleep 1
check "privacy sheet has the policy text" has_text "لا يجمع إسلاميفاي"
shot ar-03-privacy.png
adb shell input keyevent 4; sleep 1

# --- English UI ---
seed en
open_settings
check "english settings opens" has_text "Language"
check "English About heading found" scroll_find "About"
shot en-01-about.png
check "Check for updates" has_text "Check for updates"
check "Source code" has_text "Source code"
check "Report an issue" scroll_find "Report an issue"
check "Contact developer" has_text "Contact developer"
check "Share the app" scroll_find "Share the app"
check "Privacy policy" scroll_find "Privacy policy"
shot en-02-about-bottom.png
check "no version number" no_text "You have version"
check "no Error log row" no_text "Error log"
check "no old Check updates wording" no_text "Check updates"
check "no old Report issue wording" no_text "Report issue"
echo "--- English order ---" | tee -a "$SHOTS/results.txt"
order "Check for updates" "Source code" "Report an issue" "Contact developer" "Share the app" "Privacy policy" | tee -a "$SHOTS/results.txt"
check "english privacy sheet opens" tap_text "Privacy policy"
sleep 1
check "english privacy text" has_text "Islamify collects nothing about you"
shot en-03-privacy.png

echo "=== RESULTS ==="; cat "$SHOTS/results.txt"
