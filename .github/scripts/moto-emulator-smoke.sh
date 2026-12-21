#!/usr/bin/env bash
set -euo pipefail

package="com.andrerinas.headunitrevived.moto"
activity="$package/com.andrerinas.openheadunit.moto.dashboard.MotoDashboardActivity"
music_activity="$package/com.andrerinas.openheadunit.moto.media.MotoMediaPlayerActivity"
radio_activity="$package/com.andrerinas.openheadunit.moto.radio.MotoRadioActivity"
mkdir -p smoke

mapfile -t apks < <(find apk -type f -name "*.apk" -print)
if [ "${#apks[@]}" -ne 1 ]; then
  echo "Expected exactly one Moto APK in the downloaded artifact; found ${#apks[@]}." >&2
  printf '%s\n' "${apks[@]}"
  exit 1
fi

echo "Installing APK" | tee -a smoke/progress.txt
timeout 120s adb install -r "${apks[0]}" | tee smoke/install.txt
echo "Granting location permission" | tee -a smoke/progress.txt
timeout 60s adb shell pm grant "$package" android.permission.ACCESS_FINE_LOCATION
echo "Starting MotoDashboardActivity" | tee -a smoke/progress.txt
timeout 120s adb shell am start -n "$activity" | tee smoke/start.txt
echo "Waiting for dashboard process" | tee -a smoke/progress.txt
sleep 8

echo "Collecting activity stack" | tee -a smoke/progress.txt
timeout 60s adb shell dumpsys activity activities > smoke/activities.txt
echo "Collecting process list" | tee -a smoke/progress.txt
timeout 30s adb shell ps > smoke/processes.txt
echo "Collecting logcat" | tee -a smoke/progress.txt
timeout 60s adb logcat -d -t 3000 > smoke/logcat.txt

if ! grep -Fq "MotoDashboardActivity" smoke/activities.txt; then
  echo "MotoDashboardActivity is not present in the activity stack." >&2
  exit 1
fi

# Exercise both Settings quick-access destinations on each supported emulator API.
# Explicit component launches validate the exact Activities used by the Settings click handlers.
for entry in "music:$music_activity:MotoMediaPlayerActivity" "radio:$radio_activity:MotoRadioActivity"; do
  IFS=: read -r label component expected_activity <<< "$entry"
  echo "Opening Moto $label screen" | tee -a smoke/progress.txt
  timeout 60s adb shell am start -n "$component" | tee "smoke/start-$label.txt"
  sleep 5
  timeout 60s adb shell dumpsys activity activities > "smoke/activities-$label.txt"
  if ! grep -Fq "$expected_activity" "smoke/activities-$label.txt"; then
    echo "$expected_activity did not appear in the activity stack." >&2
    exit 1
  fi
  echo "Moto $label screen started successfully." | tee -a smoke/progress.txt
done

if ! grep -Fq "$package" smoke/processes.txt; then
  echo "Moto app process is not running after startup." >&2
  exit 1
fi

if grep -B 4 -A 30 -E "FATAL EXCEPTION|Fatal signal" smoke/logcat.txt | grep -Fq "$package"; then
  echo "Moto app crashed during emulator startup; see smoke/logcat.txt." >&2
  exit 1
fi

echo "Moto dashboard, music player and internet radio started successfully on API ${API_LEVEL:-unknown}." | tee smoke/result.txt
