#!/usr/bin/env bash
set -euo pipefail
test_apk() {
  local apk="$1"
  adb uninstall com.example.matchdelay >/dev/null 2>&1 || true
  adb logcat -c
  adb install "$apk"
  adb shell pm grant com.example.matchdelay android.permission.POST_NOTIFICATIONS
  test -n "$(adb shell pm path com.example.matchdelay | tr -d '\r')"
  local launch_output
  launch_output="$(adb shell am start -W -n com.example.matchdelay/.MainActivity 2>&1 | tr -d '\r')"
  printf '%s\n' "$launch_output"
  grep -q 'Status: ok' <<< "$launch_output"
  grep -q 'Activity: com.example.matchdelay/.MainActivity' <<< "$launch_output"
  sleep 3
  test -n "$(adb shell pidof com.example.matchdelay | tr -d '\r')"
  if adb logcat -d -t 200 | grep -q 'FATAL EXCEPTION'; then
    echo "App crashed after launch: $apk" >&2
    exit 1
  fi
}
if [[ "$1" == "35" ]]; then
  original_apk="$(find original-failing-apk -type f -name '*.apk' -print -quit)"
  test -n "$original_apk"
  echo "Testing original artifact: $original_apk"
  test_apk "$original_apk"
fi
new_apk="$(find artifacts -name app-debug.apk -print -quit)"
test_apk "$new_apk"
adb shell pm grant com.example.matchdelay android.permission.POST_NOTIFICATIONS
test_apk_path="$(find artifacts -name app-debug-androidTest.apk -print -quit)"
test -n "$test_apk_path"
adb install -t "$test_apk_path"
result="$(adb shell am instrument -w com.example.matchdelay.test/androidx.test.runner.AndroidJUnitRunner | tr -d "\r")"
echo "$result"
grep -q "OK (1 test)" <<< "$result"
