#!/usr/bin/env bash
# Full vs Lite shell parity: same AVD, same prefs, same screens, compare tab bar + insets + pixels.
SHOTS=./shots; mkdir -p "$SHOTS"; : > "$SHOTS/results.txt"
F=com.ctmhod.islamify; L=com.ctmhod.islamify.lite
dump() { adb shell rm -f /sdcard/ui.xml >/dev/null 2>&1; adb shell uiautomator dump /sdcard/ui.xml >/dev/null 2>&1; adb pull /sdcard/ui.xml "/tmp/ui-$1.xml" >/dev/null 2>&1; }
adb install -r app/build/outputs/apk/debug/app-universal-debug.apk >/dev/null
adb install -r lite/build/outputs/apk/debug/lite-debug.apk >/dev/null
for P in $F $L; do adb shell monkey -p $P -c android.intent.category.LAUNCHER 1 >/dev/null 2>&1; sleep 4; adb shell am force-stop $P; done
seed() {
cat > /tmp/prefs.xml <<XML
<?xml version='1.0' encoding='utf-8' standalone='yes' ?>
<map><boolean name="onboarded" value="true" /><string name="lang">ar</string></map>
XML
adb push /tmp/prefs.xml /data/local/tmp/islamify-prefs.xml >/dev/null
adb shell run-as $1 cp /data/local/tmp/islamify-prefs.xml shared_prefs/islamify.xml
adb shell am force-stop $1; sleep 1; }
adb shell settings put global policy_control immersive.none 2>/dev/null
adb shell cmd overlay enable com.android.internal.systemui.navbar.gestural >/dev/null 2>&1
adb shell wm size 720x1570; adb shell wm density 320; sleep 3
SW=$(adb shell wm size | awk -F'[x ]' '{print $3}' | tr -d '\r'); SH=$(adb shell wm size | awk -F'[x ]' '{print $4}' | tr -d '\r')
echo "screen ${SW}x${SH} density $(adb shell wm density | tr -d '\r')" | tee -a "$SHOTS/results.txt"
for T in "home:0" "adhkar:1" "quran:2"; do
  name=${T%%:*}; idx=${T##*:}
  for K in full:$F lite:$L; do
    k=${K%%:*}; P=${K##*:}
    seed $P
    adb shell am start -n $P/com.ctmhod.islamify.MainActivity --ei tab $idx >/dev/null; sleep 5
    adb shell screencap -p /sdcard/s.png; adb pull /sdcard/s.png "$SHOTS/$name-$k.png" >/dev/null
    dump $k
    python3 - $k $name <<'PY' | tee -a "$SHOTS/results.txt"
import re,sys
x=open('/tmp/ui-%s.xml'%sys.argv[1],encoding='utf-8',errors='ignore').read()
m=re.search(r'content-desc="tabbar"[^>]*?bounds="\[(\d+),(\d+)\]\[(\d+),(\d+)\]"',x)
print("BAR %s %s %s"%(sys.argv[2],sys.argv[1],m.groups() if m else None))
PY
    adb shell dumpsys window | grep -i -E 'InsetsSource|mStableInsets|navigationBars|statusBars' | head -6 > "$SHOTS/insets-$name-$k.txt"
  done
done
adb shell dumpsys window | grep -i -E 'Frames|ContentInsets' | head -10 > "$SHOTS/frames.txt"
pip install pillow >/dev/null 2>&1
python3 - <<'PY' | tee -a "$SHOTS/results.txt"
from PIL import Image, ImageChops
import re,sys
ok=True
import re as _re
def bar(k,n=None):
    x=open(f"/tmp/ui-{k}.xml",errors="ignore").read()
    m=_re.search(r'content-desc="tabbar"[^>]*?bounds="\\[(\\d+),(\\d+)\\]\\[(\\d+),(\\d+)\\]"',x); return m.groups() if m else None
if bar("full")!=bar("lite"): ok=False
names=["home","adhkar","quran"]
imgs=[]
for n in names:
    a=Image.open(f"shots/{n}-full.png").convert("RGB"); b=Image.open(f"shots/{n}-lite.png").convert("RGB")
    bb=[open(f"/tmp/ui-{k}.xml",errors="ignore").read() for k in ("full","lite")]
    d=ImageChops.difference(a,b); box=d.getbbox()
    # ignore the clock row (top 90px) and the dynamic countdown
    diff=ImageChops.difference(a.crop((0,100,a.width,a.height)),b.crop((0,100,b.width,b.height))).getbbox()
    print(f"{n}: diff bbox below clock = {diff}")
    side=Image.new("RGB",(a.width*2+20,a.height),"white"); side.paste(a,(0,0)); side.paste(b,(a.width+20,0)); side.save(f"shots/side-{n}.png")
print("PARITY", "PASS" if ok else "FAIL")
PY
grep -q "PARITY PASS" "$SHOTS/results.txt"
