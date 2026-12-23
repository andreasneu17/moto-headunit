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
if ! grep -Fq "MotoDashboardActivity" smoke/activities.txt; then
  echo "MotoDashboardActivity is not present in the activity stack." >&2
  exit 1
fi

# Open both screens through the actual dashboard buttons. The Activities are intentionally
# non-exported, so adb shell cannot start them directly. The CI AVD is fixed at 320x640
# portrait; fixed center taps avoid UIAutomator's idle wait, which never settles while the
# dashboard refreshes its clock and GPS status.
screen_size="$(timeout 30s adb shell wm size | tr -d '\r' | tail -n 1)"
if [[ "$screen_size" != "Physical size: 320x640" ]]; then
  echo "Unexpected emulator size: $screen_size (expected Physical size: 320x640)." >&2
  exit 1
fi

# Dismiss Android's first-run immersive-mode confirmation if it is present. On API 23,
# where the confirmation is absent, this lands on a non-clickable part of the speed panel.
echo "Dismissing immersive-mode confirmation if present" | tee -a smoke/progress.txt
timeout 30s adb shell input tap 260 205
sleep 2

open_dashboard_button() {
  local label="$1"
  local expected_activity="$2"
  local screen="$3"
  local x="$4"
  local y="$5"
  echo "Tapping dashboard button $label at $x,$y" | tee -a smoke/progress.txt
  timeout 30s adb shell input tap "$x" "$y"
  sleep 5
  timeout 60s adb shell dumpsys activity activities > "smoke/activities-$screen.txt"
  if ! grep -Fq "$expected_activity" "smoke/activities-$screen.txt"; then
    echo "$expected_activity did not appear after tapping $label." >&2
    exit 1
  fi
  echo "Moto $screen screen opened through the dashboard button." | tee -a smoke/progress.txt
}

open_dashboard_button "MUSIKPLAYER" "MotoMediaPlayerActivity" music 90 432
echo "Returning from music player to dashboard" | tee -a smoke/progress.txt
timeout 30s adb shell input tap 260 35
sleep 4
timeout 60s adb shell dumpsys activity activities > smoke/activities-after-music-back.txt
if ! grep -Fq "MotoDashboardActivity" smoke/activities-after-music-back.txt; then
  echo "Dashboard did not resume after leaving the music player." >&2
  exit 1
fi

open_dashboard_button "INTERNET RADIO" "MotoRadioActivity" radio 230 432
echo "Returning from radio to dashboard" | tee -a smoke/progress.txt
timeout 30s adb shell input tap 260 35
sleep 4
timeout 60s adb shell dumpsys activity activities > smoke/activities-after-radio-back.txt
if ! grep -Fq "MotoDashboardActivity" smoke/activities-after-radio-back.txt; then
  echo "Dashboard did not resume after leaving internet radio." >&2
  exit 1
fi

echo "Collecting process list" | tee -a smoke/progress.txt
timeout 30s adb shell ps > smoke/processes.txt
echo "Collecting logcat" | tee -a smoke/progress.txt
timeout 60s adb logcat -d -t 5000 > smoke/logcat.txt

if ! grep -Fq "$package" smoke/processes.txt; then
  echo "Moto app process is not running after startup." >&2
  exit 1
fi

if grep -B 4 -A 30 -E "FATAL EXCEPTION|Fatal signal" smoke/logcat.txt | grep -Fq "$package"; then
  echo "Moto app crashed during emulator startup; see smoke/logcat.txt." >&2
  exit 1
fi

echo "Moto dashboard, music player and internet radio started successfully on API ${API_LEVEL:-unknown}." | tee smoke/result.txt
