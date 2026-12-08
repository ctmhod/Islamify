#!/usr/bin/env bash
# Overlay permission QA: optional adhan screen; explanation, blocked-steps sheet, nothing requested at first launch.
set -uo pipefail
SHOTS=./shots; mkdir -p "$SHOTS"; : > "$SHOTS/results.txt"
PKG=com.ctmhod.islamify
shot() { adb shell screencap -p /sdcard/s.png; adb pull /sdcard/s.png "$SHOTS/$1.png" >/dev/null; adb shell uiautomator dump /sdcard/u.xml >/dev/null 2>&1; adb pull /sdcard/u.xml "$SHOTS/$1.xml" >/dev/null 2>&1; echo "shot $1"; }
chk() { # name file pattern want(1=present,0=absent)
  if grep -q "$3" "$SHOTS/$2.xml"; then [ "$4" = 1 ] && echo "PASS $1" || echo "FAIL $1"; else [ "$4" = 1 ] && echo "FAIL $1" || echo "PASS $1"; fi | tee -a "$SHOTS/results.txt"; }
tap() { # text or content-desc
  for i in 1 2 3; do adb shell uiautomator dump /sdcard/u.xml >/dev/null 2>&1 && adb pull /sdcard/u.xml /tmp/u.xml >/dev/null 2>&1 && break; sleep 2; done
  XY=$(T="$1" python3 - <<'PY'
import re,os
t=os.environ['T']; s=open('/tmp/u.xml',encoding='utf-8',errors='ignore').read()
for m in re.finditer(r'<node [^>]*>',s):
    n=m.group(0)
    if f'text="{t}"' in n or f'content-desc="{t}"' in n:
        b=re.search(r'bounds="\[(\d+),(\d+)\]\[(\d+),(\d+)\]"',n)
        print((int(b[1])+int(b[3]))//2,(int(b[2])+int(b[4]))//2); break
PY
)
  echo "tap '$1' at: $XY" | tee -a "$SHOTS/results.txt"; [ -n "$XY" ] && adb shell input tap $XY; sleep 2
}
APKF=app/build/outputs/apk/debug/app-arm64-v8a-debug.apk
adb install -r $APKF | tee -a "$SHOTS/results.txt"
adb shell wm dismiss-keyguard >/dev/null 2>&1 || true
adb shell pm grant $PKG android.permission.ACCESS_FINE_LOCATION >/dev/null 2>&1; adb shell pm grant $PKG android.permission.ACCESS_COARSE_LOCATION >/dev/null 2>&1
adb shell pm grant $PKG android.permission.POST_NOTIFICATIONS >/dev/null 2>&1 || true
adb shell settings put secure location_mode 3 >/dev/null 2>&1 || true
adb emu geo fix 31.2357 30.0444 >/dev/null 2>&1 || true
toplabel() { python3 - "$1" <<'PY'
import re,sys
s=open(sys.argv[1],encoding='utf-8',errors='ignore').read()
ys=[]
for m in re.finditer(r'<node [^>]*>',s):
    n=m.group(0)
    if 'com.android.systemui' in n: continue
    t=re.search(r' text="([^"]+)"',n); b=re.search(r'bounds="\[(\d+),(\d+)\]\[(\d+),(\d+)\]"',n)
    if t and b and int(b[2])>120: ys.append((int(b[2]),t.group(1)))
print(sorted(ys)[0] if ys else "none")
PY
}
adb shell pm clear $PKG >/dev/null 2>&1; adb shell pm grant $PKG android.permission.ACCESS_FINE_LOCATION >/dev/null 2>&1; adb shell pm grant $PKG android.permission.POST_NOTIFICATIONS >/dev/null 2>&1 || true
adb shell am start -n $PKG/.MainActivity >/dev/null; sleep 6; shot ob1
tap "Continue"; sleep 2; tap "Allow location"; sleep 10; shot ob-loc
tap "Continue"; sleep 2; shot ob-notif
tap "Skip"; sleep 2; shot ob-app
tap "Start"; sleep 4; shot launch1
adb shell am force-stop $PKG; adb shell am start -n $PKG/.MainActivity >/dev/null; sleep 6; shot launch2
adb shell am force-stop $PKG; adb shell am start -n $PKG/.MainActivity >/dev/null; sleep 6; shot launch3
for n in launch1 launch2 launch3; do echo "top text $n: $(toplabel $SHOTS/$n.xml)" | tee -a "$SHOTS/results.txt"; done
chk "launch2 keeps location (no Set your location card)" launch2 'Set your location' 0
chk "launch3 keeps location" launch3 'Set your location' 0
# skipped location: Home must ask, not show made-up times
adb shell pm clear $PKG >/dev/null 2>&1
adb shell am start -n $PKG/.MainActivity >/dev/null; sleep 6
tap "Continue"; sleep 2; tap "Skip"; sleep 2; tap "Skip"; sleep 2; tap "Start"; sleep 4; shot noloc-home
chk "no location: Home asks for location" noloc-home 'Set your location' 1
chk "no location: no default times" noloc-home '5:00 AM' 0
! grep -q '^FAIL' "$SHOTS/results.txt"
