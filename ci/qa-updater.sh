#!/usr/bin/env bash
# Islamify emulator QA: install, launcher icon, home, morning/evening lists, counters, settings, rotation, persistence.
set -uo pipefail
SHOTS=./shots; mkdir -p "$SHOTS"; : > "$SHOTS/updater-results.txt"; N=0
PKG=com.ctmhod.islamify
shot() { adb shell screencap -p /sdcard/s.png; adb pull /sdcard/s.png "$SHOTS/$1" >/dev/null; echo "shot $1"; }
dump() { adb shell uiautomator dump /sdcard/ui.xml >/dev/null 2>&1; adb pull /sdcard/ui.xml /tmp/ui.xml >/dev/null 2>&1; }
# tap_text "label": tap center of first node whose text contains label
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
scroll_find() { for i in 1 2 3 4 5; do has_text "$1" && return 0; adb shell input swipe 540 1500 540 500 250; sleep 1; done; for i in 1 2 3 4 5 6 7 8 9 10; do has_text "$1" && return 0; adb shell input swipe 540 500 540 1500 250; sleep 1; done; return 1; }
has_text() { dump; grep -q "$1" /tmp/ui.xml; }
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



s() { N=$((N+1)); shot "u$(printf '%02d' $N)-$1.png"; }
ck() { if "${@:2}"; then echo "PASS $1" | tee -a "$SHOTS/updater-results.txt"; else echo "FAIL $1" | tee -a "$SHOTS/updater-results.txt"; fi; }
back() { adb shell input keyevent 4; sleep 1; }
infg() { dump; grep -q 'package="com.ctmhod.islamify"' /tmp/ui.xml; }
files() { adb shell run-as $PKG ls cache/update 2>/dev/null | tr -d '\r'; }
nfiles() { files | grep -c . ; }
focus() { adb shell dumpsys window | grep -E 'mCurrentFocus' | head -1; }
tosettings() { adb shell am force-stop $PKG; adb shell am start -n $PKG/.MainActivity >/dev/null; sleep 3; open_settings; for i in 1 2 3 4 5; do has_text "Check updates" && break; adb shell input swipe 540 1500 540 700 250; sleep 1; done; }
checkup() { for i in 1 2 3 4 5; do has_text "Check updates" && break; adb shell input swipe 540 1500 540 700 250; sleep 1; done; adb shell input swipe 540 1300 540 1000 300; sleep 1; tap_text "Check updates"; sleep 6; }
nopart() { ! files | grep -q part; }
noallow() { ! has_text "Allow installation"; }
nodl() { ! has_text "Downloading"; }
nofatal() { ! adb logcat -d | grep -q "FATAL EXCEPTION"; }
inst_or_allow() { has_text "Allow installation" || focus | grep -qi installer; }
adb wait-for-device
adb shell input keyevent 82 || true
adb install -r app/build/outputs/apk/debug/app-universal-debug.apk
adb shell pm clear $PKG >/dev/null; adb shell am start -n $PKG/.MainActivity >/dev/null; sleep 3
tap_text "Continue"; sleep 1; tap_text "Skip"; sleep 1; tap_text "Skip"; sleep 1; tap_text "Start"; sleep 3
adb logcat -c

echo "== U1 interrupted download then retry"
tosettings; checkup
s update-available
ck "U1.1 update dialog shown" has_text "A new version is available"
tap_text "Download"; sleep 1
adb shell input keyevent KEYCODE_HOME; sleep 1
adb shell am start -n $PKG/.MainActivity >/dev/null; sleep 2
s back-in-app-during-download
checkup
tap_text "Download"; sleep 1
tap_text "Download"; sleep 1
sleep 25
echo "cache files: $(files | tr '\n' ' ')"
ck "U1.2 only one file in cache after interrupted and repeated taps" bash -c "[ \"$(nfiles)\" -le 1 ]"
ck "U1.3 no leftover .part file" nopart
s after-repeated-taps
ck "U1.4 ends on the allow-installs sheet (one clear screen)" has_text "Allow installation"
tap_text "Cancel"; sleep 1
ck "U1.5 cancel closes the sheet" noallow

echo "== U2 reuse finished download"
ls1=$(files | tr '\n' ' ')
checkup; tap_text "Download"; sleep 3
s reuse-no-redownload
ck "U2.1 second attempt goes straight to install step (no downloading sheet)" has_text "Allow installation"
ck "U2.2 same single file reused" bash -c "[ \"$(files | tr '\n' ' ')\" = \"$ls1\" ]"

echo "== U3 unknown apps permission then install once"
tap_text "Open Settings"; sleep 3
s unknown-apps-settings
adb shell appops set $PKG REQUEST_INSTALL_PACKAGES allow; sleep 1
back; sleep 8
s after-allow-return
f1=$(focus); dump; grep -qi 'update this app' /tmp/ui.xml && f1="$f1 installer"
echo "focus: $f1"
ck "U3.1 system installer opens after allowing and returning" bash -c "echo \"$f1\" | grep -qi installer"
back; sleep 2
f2=$(focus); echo "focus after back: $f2"
s after-installer-back
nodlg() { dump; ! grep -qi 'update this app' /tmp/ui.xml; }
ck "U3.2 no second installer screen after closing the first" nodlg
ck "U3.3 app is usable after cancelling install" infg

echo "== U4 offline during download"
adb shell run-as $PKG rm -rf cache/update
tosettings; checkup
tap_text "Download"; adb shell svc wifi disable; adb shell svc data disable; sleep 12
s offline-mid-download
ck "U4.1 failure is reported (not stuck downloading)" nodl
ck "U4.2 no .part or partial file left" nopart
adb shell svc wifi enable; adb shell svc data enable; sleep 6
checkup
ck "U4.3 retry after reconnect shows update again" has_text "A new version is available"
tap_text "Download"; sleep 25
ck "U4.4 retry completes to install step" inst_or_allow
s retry-after-offline
echo "== U5 stale update files are deleted at launch"
adb shell am force-stop $PKG
adb shell run-as $PKG mkdir -p cache/update
for n in Islamify-0.0.1.apk Islamify-0.0.2.apk.part Islamify-9.9.9.apk; do adb shell "run-as $PKG sh -c 'echo x > cache/update/$n'"; done
echo "before: $(files | tr '\n' ' ')"
adb shell am start -n $PKG/.MainActivity >/dev/null; sleep 4
echo "after: $(files | tr '\n' ' ')"
nostale() { ! files | grep -qE "0\.0\.1\.apk|\.part"; }
keepnew() { files | grep -q "9.9.9"; }
report() { echo "files now: $(files | tr '\n' ' ')" | tee -a "$SHOTS/updater-results.txt"; }
report
ck "U5.1 installed-version and partial files deleted at launch" nostale
ck "U5.2 a newer downloaded file is kept" keepnew
ck "U4.5 no crash anywhere" nofatal
cat "$SHOTS/updater-results.txt"
