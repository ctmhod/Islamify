#!/usr/bin/env bash
mkdir -p out; R=out/report.txt; : > $R
PKG=com.ctmhod.islamify
log(){ echo "$*" | tee -a $R; }
SZ=$(adb shell wm size | grep -o '[0-9]*x[0-9]*' | tail -1); W=${SZ%x*}; H=${SZ#*x}
log "API $(adb shell getprop ro.build.version.sdk | tr -d '\r') screen $SZ"
shot(){ adb exec-out screencap -p > out/$1.png; }
dump(){ for i in 1 2 3; do adb shell uiautomator dump /sdcard/u.xml >/dev/null 2>&1 && adb pull /sdcard/u.xml /tmp/u.xml >/dev/null 2>&1 && [ -s /tmp/u.xml ] && return 0; sleep 2; done; }
has(){ dump; grep -q "$1" /tmp/u.xml; }
tap(){ dump; c=$(python3 - "$1" <<'PY'
import re,sys
x=open('/tmp/u.xml',encoding='utf-8',errors='ignore').read()
for m in re.finditer(r'<node[^>]*?text="([^"]*)"[^>]*?bounds="\[(\d+),(\d+)\]\[(\d+),(\d+)\]"',x):
    if sys.argv[1] in m.group(1):
        print((int(m.group(2))+int(m.group(4)))//2,(int(m.group(3))+int(m.group(5)))//2);break
PY
); [ -n "$c" ] && adb shell input tap $c; }
to_check(){ # $1 = row label
  adb shell am force-stop $PKG; adb shell am start -n $PKG/.MainActivity >/dev/null; sleep 12
  for t in 1 2 3 4 5; do
    tap "Settings" || tap "الإعدادات"; sleep 3
    for i in 1 2 3 4 5 6 7 8; do has "$1" && break 2; adb shell input swipe $((W/2)) $((H*3/4)) $((W/2)) $((H/4)) 300; sleep 1; done
  done
  tap "$1"; sleep 8
}
grant(){ adb shell pm grant $PKG android.permission.POST_NOTIFICATIONS >/dev/null 2>&1; }
onboard(){ adb shell pm clear $PKG >/dev/null; adb shell am start -n $PKG/.MainActivity >/dev/null; sleep 8; tap "Continue"; sleep 2; tap "Skip"; sleep 2; tap "Skip"; sleep 2; tap "Start"; sleep 4; }
log "=== A: fresh install 0.3.12 on API 29, up to date (English)"
adb uninstall $PKG >/dev/null 2>&1; adb install -r cur/app-universal-debug.apk 2>&1 | tee -a $R; grant; adb logcat -c
onboard; to_check "Check updates"; shot latest-en
has "You are on the latest version" && log "PASS latest text (EN)" || log "FAIL latest text (EN)"
grep -q 'text="Check updates"' /tmp/u.xml && log "PASS title" || log "FAIL title"
grep -q 'text="Close"' /tmp/u.xml && log "PASS Close button" || log "FAIL Close button"
tap "Close"; sleep 1
log "=== B: Arabic"
adb shell am force-stop $PKG; adb shell am start -n $PKG/.MainActivity >/dev/null; sleep 5
tap "Settings"; sleep 3; tap "Language"; sleep 2; shot lang; tap "العربية"; sleep 2; dump; shot after-lang
to_check "التحقق من التحديثات"; shot latest-ar
has "أنت على أحدث إصدار" && log "PASS latest text (AR)" || log "FAIL latest text (AR)"
tap "إغلاق"; sleep 1
log "=== C: 0.0.1 build, update available then download"
adb install -r old1/app-universal-debug.apk 2>&1 | tee -a $R; grant
to_check "التحقق من التحديثات"; shot available-ar
has "يتوفر إصدار جديد" && log "PASS available text (AR)" || log "FAIL available text (AR)"
tap "إغلاق"; sleep 1
adb shell am force-stop $PKG; adb shell am start -n $PKG/.MainActivity >/dev/null; sleep 5
tap "الإعدادات"; sleep 3; tap "اللغة"; sleep 2; tap "English"; sleep 2
to_check "Check updates"; shot available-en
has "A new version is available" && log "PASS available text (EN)" || log "FAIL available text (EN)"
tap "Download"; sleep 2; shot downloading
for i in $(seq 1 20); do sleep 4; dump; grep -qiE "Allow installation|Do you want to|package-installer|packageinstaller" /tmp/u.xml && break; done
shot after-download
if grep -qiE "Do you want to|package-installer|packageinstaller" /tmp/u.xml; then log "PASS straight to Android installer"; elif grep -q "Allow installation" /tmp/u.xml; then log "PASS allow-installation sheet shown"; grep -q "To install the update, allow Islamify" /tmp/u.xml && log "PASS permission text EN" || log "FAIL permission text EN"; shot perm-sheet; tap "Open Settings"; sleep 4; dump; shot settings-opened; grep -qiE "unknown|install other|Allow from this source" /tmp/u.xml && log "PASS Open Settings opens allow-installs screen" || log "FAIL settings not opened"; else log "FAIL did not reach installer"; fi
adb logcat -d > out/logcat.txt
grep -q "FATAL EXCEPTION" out/logcat.txt && log "FATAL" || log "NO FATAL"
