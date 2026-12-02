#!/usr/bin/env bash
# Promo capture: short smooth screen recordings of the app's best states (dark, Arabic).
# One clip per scene under ./promo/. Runs on the CI emulator (API 36).
set -uo pipefail
OUT=./promo; mkdir -p "$OUT"
PKG=com.ctmhod.islamify

adb install -r app/build/outputs/apk/debug/app-universal-debug.apk

# onboarded, Arabic, dark
cat > /tmp/prefs.xml <<XML
<?xml version='1.0' encoding='utf-8' standalone='yes' ?>
<map>
<boolean name="onboarded" value="true" />
<string name="lang">ar</string>
<int name="theme" value="2" />
<long name="city_lat" value="4629149964472414529" />
<long name="city_lon" value="4629485285612169934" />
</map>
XML
adb shell run-as $PKG mkdir -p shared_prefs
adb push /tmp/prefs.xml /data/local/tmp/islamify-prefs.xml >/dev/null
adb shell run-as $PKG cp /data/local/tmp/islamify-prefs.xml shared_prefs/islamify.xml
adb shell am force-stop $PKG
adb shell pm grant $PKG android.permission.ACCESS_FINE_LOCATION 2>/dev/null || true
adb shell pm grant $PKG android.permission.POST_NOTIFICATIONS 2>/dev/null || true
adb emu geo fix 31.2357 30.0444 >/dev/null 2>&1 || true

SW=$(adb shell wm size | awk -F'[x ]' '{print $3}'); SH=$(adb shell wm size | awk -F'[x ]' '{print $4}')
echo "display ${SW}x${SH}"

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
  if [ -n "$c" ]; then adb shell input tap $c; echo "tapped '$1'"; return 0; fi
  echo "NOT FOUND '$1'"; return 1
}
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

rec() { # $1 clip name
  # screenrecord sometimes dies within its first second on the CI emulator; verify
  # it actually stayed up and retry, keeping its stderr for diagnosis
  for t in 1 2 3; do
    adb shell "screenrecord --size ${SW}x${SH} --bit-rate 12000000 /sdcard/$1.mp4 2>/sdcard/$1.err" &
    REC_PID=$!
    sleep 2
    if [ -n "$(adb shell pidof screenrecord | tr -d '\r')" ]; then echo "rec $1 alive (try $t)"; return 0; fi
    echo "rec $1 died on try $t: $(adb shell cat /sdcard/$1.err 2>/dev/null | tr -d '\r' | head -2)"
    wait $REC_PID 2>/dev/null; sleep 2
  done
  echo "REC-FAIL $1"
}
stop_rec() { # $1 clip name
  P=$(adb shell pidof screenrecord | tr -d '\r')
  [ -n "$P" ] && adb shell kill -2 $P 2>/dev/null
  wait $REC_PID 2>/dev/null
  sleep 2
  adb pull "/sdcard/$1.mp4" "$OUT/$1.mp4" >/dev/null 2>&1
  adb shell rm -f "/sdcard/$1.mp4" 2>/dev/null
  SZ=$(stat -c%s "$OUT/$1.mp4" 2>/dev/null || echo 0)
  if [ "$SZ" -lt 100000 ]; then
    echo "BADCLIP $1.mp4 ($SZ bytes): $(adb shell cat /sdcard/$1.err 2>/dev/null | tr -d '\r' | head -2)"
  fi
  adb shell rm -f "/sdcard/$1.err" 2>/dev/null
  ls -l "$OUT/$1.mp4" 2>/dev/null || echo "MISSING $1.mp4"
}
sw() { adb shell input swipe "$1" "$2" "$3" "$4" "$5" >/dev/null; } # smooth timed swipe
launch() { adb shell am start -n $PKG/.MainActivity >/dev/null; }

# ---- 1. home: prayer times, countdown, slow scroll
launch; sleep 5
rec 01-home
sw $((SW/2)) $((SH*2/3)) $((SW/2)) $((SH/3)) 900; sleep 2
sw $((SW/2)) $((SH/3)) $((SW/2)) $((SH*2/3)) 900; sleep 2
stop_rec 01-home

# ---- 2. tab bar: walk the four tabs
rec 02-tabs
tap_desc tab_adhkar; sleep 3
tap_desc tab_quran; sleep 3
tap_desc tab_tools; sleep 3
tap_desc tab_home; sleep 2
stop_rec 02-tabs

# ---- 3. listen player: start Al-Fatihah, let the bar run, pause, resume
tap_desc tab_tools; sleep 2
tap_text "الاستماع للقرآن"; sleep 3
tap_desc ln_surah_1; sleep 1
for i in $(seq 1 20); do
  adb shell run-as $PKG cat /data/data/$PKG/shared_prefs/islamify.xml 2>/dev/null | grep -q 'name="dbg_listen_state">playing<' && break
  sleep 3
done
sleep 2
rec 03-listen
sleep 8
tap_desc ln_pause; sleep 3
tap_desc ln_play; sleep 4
stop_rec 03-listen
adb shell am start -n $PKG/.MainActivity --es qa_listen stop >/dev/null; sleep 2
tap_desc tools_back; sleep 1

# ---- 4. tasbih: tap the counter card, count climbs
tap_text "السبحة الإلكترونية"; sleep 3
rec 04-tasbih
# tap the counter ring (its tb_of label sits inside it): only the card counts,
# and on the 1080x1920 skin the ring is well above screen center
for i in 1 2 3 4 5 6; do tap_text "من 33"; sleep 1; done
stop_rec 04-tasbih
tap_desc tools_back; sleep 1

# ---- 5. adhkar: morning set, count a card down and step to the next
tap_desc tab_adhkar; sleep 2
tap_text "أذكار الصباح"; sleep 3
rec 05-adhkar
sleep 2
for i in 1 2 3; do adb shell input tap $((SW/2)) $((SH/2)) >/dev/null; sleep 2; done
sleep 2
stop_rec 05-adhkar
tap_desc reader_back; sleep 1

# ---- 6. quran reader: Al-Fatihah with a slow scroll
tap_desc tab_quran; sleep 2
tap_text "الفاتحة"; sleep 4
rec 06-quran
sleep 2
sw $((SW/2)) $((SH*2/3)) $((SW/2)) $((SH/3)) 1200; sleep 2
stop_rec 06-quran
adb shell input keyevent 4 >/dev/null; sleep 1

# ---- 7. qibla compass: needle turning (virtual sensor sweep; best-effort on the emulator)
tap_desc tab_tools; sleep 2
tap_text "اتجاه القبلة"; sleep 3
adb emu geo fix 31.2357 30.0444 >/dev/null 2>&1 || true
rec 07-qibla
for az in 0 30 60 90 120 150 180 210 240 270 300 330; do
  adb emu sensor set orientation $az:0:0 >/dev/null 2>&1 || true
  adb emu sensor set magnetic-field 0:$((20 + az % 40)):-40 >/dev/null 2>&1 || true
  sleep 1
done
stop_rec 07-qibla
tap_desc tools_back; sleep 1

# ---- 8. reminders: the settings reminders section, slow scroll
tap_desc tools_settings; sleep 3
rec 08-reminders
sleep 1
sw $((SW/2)) $((SH*2/3)) $((SW/2)) $((SH/2)) 1000; sleep 1
sw $((SW/2)) $((SH/2)) $((SW/2)) $((SH/3)) 1000; sleep 2
stop_rec 08-reminders

# ---- repairs: screenrecord on this emulator is variable-frame-rate and sometimes
# dies within seconds; re-record any clip that came out broken, up to 3 tries.
# Repairs navigate by deep link (tab/tool/surah extras): the app restores the last
# tool screen on relaunch, so tap-based navigation inherits whatever page a broken
# earlier scene left open (a settings page swallowed the taps once already).
clip_ok() { # $1 clip
  [ -s "$OUT/$1.mp4" ] || return 1
  d=$(ffprobe -v error -show_entries format=duration -of csv=p=0 "$OUT/$1.mp4" 2>/dev/null || echo 0)
  n=$(ffprobe -v error -count_frames -select_streams v:0 -show_entries stream=nb_read_frames -of csv=p=0 "$OUT/$1.mp4" 2>/dev/null || echo 0)
  python3 -c "import sys; sys.exit(0 if float('$d' or 0) >= 3 and int('$n' or 0) >= 5 else 1)"
}

# burst capture: screenrecord keeps coming back empty on some scenes (VFR with
# stalled frames), so repairs capture a PNG burst with screencap, which never
# dies, and assemble the clip with ffmpeg (frame-doubled to 30fps for smooth cuts)
FR=/tmp/fr
burst_start() { rm -rf $FR; mkdir -p $FR; touch $FR.run; ( i=0; while [ -f $FR.run ]; do adb exec-out screencap -p > $FR/f$(printf %03d $i).png 2>/dev/null; i=$((i+1)); done ) & }
burst_stop() { # $1 clip
  rm -f $FR.run; wait
  n=$(ls $FR/*.png 2>/dev/null | wc -l)
  if [ "$n" -ge 4 ]; then
    ffmpeg -y -v error -framerate 2 -i $FR/f%03d.png -vf "scale=1080:1920:force_original_aspect_ratio=increase,crop=1080:1920" -r 30 -pix_fmt yuv420p -c:v libx264 -preset veryfast "$OUT/$1.mp4"
    echo "burst $1: $n frames"
  else
    echo "burst $1: only $n frames"
  fi
  rm -rf $FR
}

scene_04() { # tasbih: tap the counter card, count climbs
  adb shell am start -n $PKG/.MainActivity --ei tab 3 --es tool tasbih >/dev/null; sleep 3
  burst_start
  sleep 1
  for i in 1 2 3 4 5 6; do tap_text "من 33"; sleep 1; done
  burst_stop 04-tasbih
}
scene_06() { # quran reader: Al-Fatihah with a slow scroll
  adb shell am start -n $PKG/.MainActivity --ei tab 2 --ei surah 1 >/dev/null; sleep 4
  burst_start
  sleep 2; sw $((SW/2)) $((SH*2/3)) $((SW/2)) $((SH/3)) 1200; sleep 2
  burst_stop 06-quran
}
scene_07() { # qibla compass: needle turning (virtual sensor sweep)
  adb emu geo fix 31.2357 30.0444 >/dev/null 2>&1 || true
  adb shell am start -n $PKG/.MainActivity --ei tab 3 --es tool qibla >/dev/null; sleep 4
  burst_start
  for az in 0 45 90 135 180 225 270 315; do
    adb emu sensor set orientation $az:0:0 >/dev/null 2>&1 || true
    sleep 1
  done
  burst_stop 07-qibla
}
scene_08() { # reminders: the settings reminders section, slow scroll
  adb shell am start -n $PKG/.MainActivity --ei tab 3 --es tool settings >/dev/null; sleep 3
  burst_start
  sleep 1
  sw $((SW/2)) $((SH*2/3)) $((SW/2)) $((SH/2)) 1000; sleep 1
  sw $((SW/2)) $((SH/2)) $((SW/2)) $((SH/3)) 1000; sleep 2
  burst_stop 08-reminders
}

for clip in 04-tasbih 06-quran 07-qibla 08-reminders; do
  rt=1
  while ! clip_ok "$clip" && [ $rt -le 3 ]; do
    echo "repair $clip (try $rt)"
    scene_${clip%%-*}
    rt=$((rt+1))
  done
  clip_ok "$clip" && echo "clip $clip ok" || echo "clip $clip STILL BROKEN"
done

echo "== promo clips =="
ls -l "$OUT"
