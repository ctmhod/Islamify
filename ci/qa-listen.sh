#!/usr/bin/env bash
# Listen QA (API 29 and API 36): the reciter list loads from mp3quran with the
# Murattal edition picked per reciter, a surah actually plays (MediaPlayer prepared,
# MEDIA stream), a per-surah download lands on disk and flips the row icon, and an
# empty reciter fetch is never cached so an offline first open can recover.
set -uo pipefail
SHOTS=./shots; mkdir -p "$SHOTS"; : > "$SHOTS/results.txt"; N=0
PKG=com.ctmhod.islamify
shot() { adb shell screencap -p /sdcard/s.png; adb pull /sdcard/s.png "$SHOTS/$1" >/dev/null; echo "shot $1"; }
dump() { adb shell rm -f /sdcard/ui.xml >/dev/null 2>&1; rm -f /tmp/ui.xml; adb shell uiautomator dump /sdcard/ui.xml >>"$SHOTS/dump.log" 2>&1; adb pull /sdcard/ui.xml /tmp/ui.xml >/dev/null 2>&1; }
tap_text() {
  dump
  c=$(python3 -c "
import re,sys
x=open('/tmp/ui.xml',encoding='utf-8',errors='ignore').read()
for m in re.finditer(r'<node[^>]*?text=\"([^\"]*)\"[^>]*?bounds=\"\[(\d+),(\d+)\]\[(\d+),(\d+)\]\"',x):
    if sys.argv[1] in m.group(1):
        print((int(m.group(2))+int(m.group(4)))//2,(int(m.group(3))+int(m.group(5)))//2);break
" "$1")
  if [ -n "$c" ]; then adb shell input tap $c; echo "tapped '$1' at $c"; return 0; fi
  echo "NOT FOUND '$1'"; return 1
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
  if [ -n "$c" ]; then adb shell input tap $c; echo "tapped desc '$1'"; return 0; fi
  echo "NOT FOUND desc '$1'"; return 1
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
  if [ -n "$c" ]; then adb shell input tap $c; echo "tapped exact '$1'"; return 0; fi
  echo "NOT FOUND exact '$1'"; return 1
}
# tap a row that may sit under the floating tab bar: slow-drag it clear first, never fling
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
has_text() { dump; grep -q "$1" /tmp/ui.xml; }
check() { if "${@:2}"; then echo "PASS $1" | tee -a "$SHOTS/results.txt"; else echo "FAIL $1" | tee -a "$SHOTS/results.txt"; fi; }
s() { N=$((N+1)); shot "d$(printf '%02d' $N)-$1.png"; }
back() { adb shell input keyevent 4; sleep 1; }
SW=$(adb shell wm size | awk -F'[x ]' '{print $3}'); SH=$(adb shell wm size | awk -F'[x ]' '{print $4}')
sc_dn() { adb shell input swipe $((SW/2)) $((SH*3/4)) $((SW/2)) $((SH/4)) >/dev/null; sleep 1; }
nocrash() { ! adb logcat -d | grep -q 'FATAL EXCEPTION'; }
pref() { adb shell run-as $PKG cat /data/data/$PKG/shared_prefs/islamify.xml 2>/dev/null | grep -q "$1"; }
wait_pref() { for i in $(seq 1 20); do pref "$1" && return 0; sleep 3; done; return 1; }
gms() {
  dump
  if grep -q 'NO THANKS' /tmp/ui.xml; then tap_text "NO THANKS"; sleep 2; fi
  adb shell am start -n $PKG/.MainActivity >/dev/null; sleep 3
}

echo "== Listen QA (API $(adb shell getprop ro.build.version.sdk | tr -d '\r'))"
adb install -r app/build/outputs/apk/debug/app-arm64-v8a-debug.apk 2>&1 | tee -a "$SHOTS/results.txt"

# reciter filter gate against the live feed: murattal-only, teaching mushaf rejected
check "L0 murattal-only reciter filter" python3 ci/validate-listen.py

adb shell am force-stop $PKG; adb shell pm clear $PKG >/dev/null
adb shell am start -n $PKG/.MainActivity >/dev/null; sleep 4
tap_text "Continue"; sleep 1; tap_text "Skip"; sleep 1; tap_text "Skip"; sleep 1; tap_text "Start"; sleep 3
gms

# open the listen page
tap_desc tab_tools; sleep 1
for i in 1 2 3 4 5; do tap_text "Listen to the Quran" && break; sc_dn; done; sleep 2
s listen-page
check "L1 listen page opens" has_text "Reciter"

# first open with a cold reciter cache: the default reciter (Alafasy) must play WITHOUT
# opening the reciter sheet first (regression: a failed synchronous fetch silently no-oped)
tap_desc ln_surah_1; sleep 3
check "L1b default reciter plays on cold cache" wait_pref 'name="dbg_listen_state">playing<'
# uiautomator cannot idle on the emulator while audio decodes; pause so the dump-driven
# reciter sheet and download steps below work, then playing resumes at L3
qa_listen() { adb shell am start -n $PKG/.MainActivity --es qa_listen "$1" >/dev/null; sleep 2; }
qa_listen pause

# reciter sheet loads real reciters from mp3quran (proves the fetch is not stuck on a cached failure)
tap_desc ln_reciter_pick; sleep 2
for i in $(seq 1 20); do dump; grep -q 'Mishary Alafasi' /tmp/ui.xml && break; sc_dn; sleep 2; done
s reciters
check "L2 reciter list loads" has_text 'Mishary Alafasi'
tap_text 'Mishary Alafasi'; sleep 2

# play surah 1: MediaPlayer must prepare and start on the Murattal edition
tap_desc ln_surah_1; sleep 3
check "L3 playback actually started" wait_pref 'name="dbg_listen_state">playing<'
check "L4 murattal edition picked" pref 'name="dbg_listen_moshaf">'
pref 'name="dbg_listen_moshaf">[^<]*مرتل[^<]*<' && echo "PASS L5 moshaf is murattal" | tee -a "$SHOTS/results.txt" || echo "FAIL L5 moshaf is murattal" | tee -a "$SHOTS/results.txt"
adb shell dumpsys audio > "$SHOTS/dumpsys-audio.txt" 2>&1
check "L6 playback on USAGE_MEDIA" grep -q 'usage=USAGE_MEDIA' "$SHOTS/dumpsys-audio.txt"
check "L7 playback not on USAGE_ALARM" sh -c '! grep -q "usage=USAGE_ALARM" "$SHOTS/dumpsys-audio.txt"'
s playing
# media notification player: posted on the listen_media channel as a MediaStyle notification
# with an active MediaSession, and the media buttons drive playback
adb shell dumpsys notification --noredact > "$SHOTS/dumpsys-notif.txt" 2>&1
check "L12 media notification posted" grep -q 'listen_media' "$SHOTS/dumpsys-notif.txt"
check "L13 notification is MediaStyle" grep -q 'MediaStyle' "$SHOTS/dumpsys-notif.txt"
adb shell dumpsys media_session > "$SHOTS/dumpsys-session.txt" 2>&1
check "L14 media session active and playing" sh -c "grep -A25 'Islamify' $SHOTS/dumpsys-session.txt | grep -Eq 'state=(PLAYING\\()?3'"
adb shell cmd statusbar expand-notifications >/dev/null 2>&1; sleep 2; s notification-shade
adb shell cmd statusbar collapse >/dev/null 2>&1; sleep 1
SDK=$(adb shell getprop ro.build.version.sdk | tr -d '\r')
if [ "$SDK" -lt 30 ]; then echo "SKIP L15/L17 media key dispatch does not reach the session on API 29 (emulator; notification buttons unaffected)" | tee -a "$SHOTS/results.txt"; else
adb shell cmd media_session dispatch pause >/dev/null 2>&1; sleep 2
adb shell dumpsys media_session > "$SHOTS/dumpsys-session-paused.txt" 2>&1
check "L15 media button pause pauses the player" sh -c "grep -A25 'Islamify' $SHOTS/dumpsys-session-paused.txt | grep -Eq 'state=(PAUSED\\()?2'"
adb shell cmd media_session dispatch play >/dev/null 2>&1; sleep 2
adb shell dumpsys media_session > "$SHOTS/dumpsys-session-resumed.txt" 2>&1
check "L16 media button play resumes the player" sh -c "grep -A25 'Islamify' $SHOTS/dumpsys-session-resumed.txt | grep -Eq 'state=(PLAYING\\()?3'"
adb shell cmd media_session dispatch next >/dev/null 2>&1; sleep 4
adb shell dumpsys media_session > "$SHOTS/dumpsys-session-next.txt" 2>&1
adb shell dumpsys notification --noredact > "$SHOTS/dumpsys-notif-next.txt" 2>&1
check "L17 next button advances the surah" grep -q 'Al-Baqara' "$SHOTS/dumpsys-notif-next.txt"
fi

# download surah 112 (a few seconds of audio; early surahs are far too large for CI):
# the file lands on disk and the row icon flips to the done state
qa_listen stop
for i in $(seq 1 40); do dump; grep -q 'ln_dl_112' /tmp/ui.xml && break; sc_dn; done
cp /tmp/ui.xml "$SHOTS/ui-dl.xml"
tap_desc ln_dl_112; sleep 3
# find, not a glob: adb shell re-parses arguments, so a quoted glob never reaches sh -c
ok=0; for i in $(seq 1 40); do
  if adb shell run-as $PKG find files/listen -name 112.mp3 2>/dev/null | grep -q 112.mp3; then ok=1; break; fi
  sleep 3
done
adb shell run-as $PKG find files/listen -type f > "$SHOTS/listen-files.txt" 2>&1
[ $ok -eq 1 ] && echo "PASS L8 download lands on disk" | tee -a "$SHOTS/results.txt" || echo "FAIL L8 download lands on disk" | tee -a "$SHOTS/results.txt"
# re-enter the page fresh via the tab bar (always visible; hardware back exits the app)
tap_desc tab_tools; sleep 1
tap_row "Listen to the Quran"; sleep 2
for i in $(seq 1 40); do dump; grep -q 'ln_done_112' /tmp/ui.xml && break; sc_dn; done
check "L9 downloaded row shows done icon" has_text 'ln_done_112'
s downloaded

# play the downloaded surah: source must be the local file
tap_desc ln_surah_112; sleep 3
check "L10 downloaded surah plays from file" wait_pref 'name="dbg_listen_src">file<'
qa_listen stop

check "L11 no crash" nocrash
echo "done"
! grep -q '^FAIL' "$SHOTS/results.txt"
