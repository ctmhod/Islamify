#!/usr/bin/env bash
# Widget QA (API 29 and API 36): the full app registers the 8 home-screen widget providers and
# the tick receiver, and they show up in dumpsys appwidget after install; Lite ships none of them.
set -uo pipefail
SHOTS=./shots; mkdir -p "$SHOTS"; : > "$SHOTS/results.txt"
check() { if "${@:2}"; then echo "PASS $1" | tee -a "$SHOTS/results.txt"; else echo "FAIL $1" | tee -a "$SHOTS/results.txt"; fi; }
APK_APP=app/build/outputs/apk/debug/app-universal-debug.apk
APK_LITE=lite/build/outputs/apk/debug/lite-debug.apk
PKG=com.ctmhod.islamify
PKG_LITE=com.ctmhod.islamify.lite
AAPT=$(find "$ANDROID_HOME/build-tools" -name aapt | sort -V | tail -1)

echo "== Widget QA (API $(adb shell getprop ro.build.version.sdk | tr -d '\r'))"

"$AAPT" dump xmltree "$APK_APP" AndroidManifest.xml > "$SHOTS/manifest-app.txt" 2>&1
"$AAPT" dump xmltree "$APK_LITE" AndroidManifest.xml > "$SHOTS/manifest-lite.txt" 2>&1
check "W1 full app declares 8 widget providers" sh -c "grep -c 'android.appwidget.action.APPWIDGET_UPDATE' '$SHOTS/manifest-app.txt' | grep -q '^8$'"
check "W2 full app declares the tick receiver" grep -q 'WidgetTick' "$SHOTS/manifest-app.txt"
check "W3 lite declares no widget providers" sh -c '! grep -q APPWIDGET_UPDATE "$SHOTS/manifest-lite.txt"'
unzip -l "$APK_LITE" > "$SHOTS/lite-apk-files.txt" 2>&1
check "W4 lite ships no widget resources" sh -c '! grep -q "res/layout/widget_" "$SHOTS/lite-apk-files.txt"'

adb install -r "$APK_APP" | tee -a "$SHOTS/results.txt"
# the appwidget service ingests a newly installed package asynchronously; poll until all 8 show up
for i in $(seq 1 20); do
  adb shell dumpsys appwidget > "$SHOTS/appwidget-app.txt" 2>&1
  missing=0
  for w in TodayWidget NextWidget SlimWidget TrackerWidget FastWidget BestWidget DhikrWidget WirdWidget; do
    grep -q "$w" "$SHOTS/appwidget-app.txt" || missing=1
  done
  [ "$missing" = 0 ] && break
  sleep 3
done
for w in TodayWidget NextWidget SlimWidget TrackerWidget FastWidget BestWidget DhikrWidget WirdWidget; do
  check "W5 $w registered with the system" grep -q "$w" "$SHOTS/appwidget-app.txt"
done
adb shell logcat -d 2>/dev/null | grep -i "appwidget" > "$SHOTS/appwidget-logcat.txt" || true

adb uninstall $PKG >/dev/null 2>&1
adb install -r "$APK_LITE" | tee -a "$SHOTS/results.txt"
adb shell dumpsys appwidget > "$SHOTS/appwidget-lite.txt" 2>&1
check "W6 lite registers no widgets" sh -c '! grep -q "Widget" "$SHOTS/appwidget-lite.txt"'

echo "done"
! grep -q '^FAIL' "$SHOTS/results.txt"
