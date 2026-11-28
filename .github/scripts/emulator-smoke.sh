#!/usr/bin/env bash
set -euxo pipefail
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
new_apk="$(find artifacts -name app-debug.apk -print -quit)"
test_apk "$new_apk"
adb shell pm grant com.example.matchdelay android.permission.POST_NOTIFICATIONS
test_apk_path="$(find artifacts -name app-debug-androidTest.apk -print -quit)"
test -n "$test_apk_path"
adb install -t "$test_apk_path"
result="$(adb shell am instrument -w com.example.matchdelay.test/androidx.test.runner.AndroidJUnitRunner | tr -d "\r")"
echo "$result"
grep -q "OK (1 test)" <<< "$result"

# Exercise the real notification listener using Android's shell package as the source.
# run-as keeps the test settings scoped to this debuggable APK and does not touch
# device-wide state beyond the listener grant that this isolated emulator needs.
adb shell am force-stop com.example.matchdelay
prefs_file="$(mktemp)"
trap 'rm -f "$prefs_file"' EXIT
cat > "$prefs_file" <<'EOF'
<map>
  <boolean name="delay_enabled" value="true" />
  <int name="global_delay" value="5" />
  <set name="selected_apps"><string>com.android.shell</string></set>
  <int name="delay_com.android.shell" value="5" />
</map>
EOF
adb push "$prefs_file" /data/local/tmp/match-delay-prefs.xml >/dev/null
adb shell run-as com.example.matchdelay cp /data/local/tmp/match-delay-prefs.xml shared_prefs/match_delay_settings.xml
adb shell rm /data/local/tmp/match-delay-prefs.xml
adb shell am start -W -n com.example.matchdelay/.MainActivity >/dev/null
adb shell cmd notification allow_listener com.example.matchdelay/com.example.matchdelay.DelayNotificationListener
listener_component='com.example.matchdelay/com.example.matchdelay.DelayNotificationListener'
listener_settings="$(adb shell settings get secure enabled_notification_listeners | tr -d '\r')"
echo "Enabled listeners: $listener_settings"
grep -Eq 'com\.example\.matchdelay/([[:alnum:]_.]+)?DelayNotificationListener' <<< "$listener_settings"

# Confirm the listener service connected before posting the sample notification.
listener_ready=false
for _ in {1..15}; do
  if adb shell dumpsys notification --noredact | grep -Eq 'com\.example\.matchdelay/.*DelayNotificationListener'; then
    listener_ready=true
    break
  fi
  sleep 1
done
if [[ "$listener_ready" != true ]]; then
  echo "Notification listener did not bind after its grant" >&2
  adb shell dumpsys notification | tail -n 100 >&2
  exit 1
fi

unique_text="match-delay-e2e-$(date +%s)-$RANDOM"
adb shell cmd notification post -t 'Match Delay smoke test' match-delay-smoke "$unique_text"
sleep 2

# Count active NotificationRecord blocks containing our payload. The shell's
# source notification must be cancelled immediately and the app copy must not
# exist until the configured five-second delay expires.
notification_count() {
  local app_only="${1:-false}"
  adb shell dumpsys notification --noredact | tr -d '\r' | awk -v token="$unique_text" -v app_only="$app_only" '
    /NotificationRecord\(/ {
      if (seen && hit && (app_only != "true" || is_app)) count++
      seen = 1
      hit = 0
      is_app = index($0, "pkg=com.example.matchdelay") > 0
    }
    seen && index($0, token) { hit = 1 }
    END {
      if (seen && hit && (app_only != "true" || is_app)) count++
      print count + 0
    }
  '
}
early_count="$(notification_count)"
if [[ "$early_count" != 0 ]]; then
  echo "Notification appeared before the five-second delay (active records: $early_count)" >&2
  exit 1
fi

sleep 4
delivered_count="$(notification_count true)"
all_delivered_count="$(notification_count)"
if [[ "$delivered_count" != 1 || "$all_delivered_count" != 1 ]]; then
  echo "Expected one Match Delay notification and no source notification; found app=$delivered_count total=$all_delivered_count" >&2
  adb shell dumpsys notification --noredact | tail -n 160 >&2
  exit 1
fi

# If the app's own notification were reprocessed, another active record would
# appear. Wait beyond the delay again and confirm the original remains singular.
sleep 6
final_count="$(notification_count true)"
all_final_count="$(notification_count)"
if [[ "$final_count" != 1 || "$all_final_count" != 1 ]]; then
  echo "Delayed notification recursed or disappeared (active records: $final_count)" >&2
  adb shell dumpsys notification --noredact | tail -n 160 >&2
  exit 1
fi
echo "Verified shell notification is delayed and delivered once: $unique_text"
