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
# non-exported, so adb shell cannot start them directly; UI Automator taps exercise the same
# in-app click listeners used by a rider.
find_ui_coordinates() {
  local target="$1"
  local xml_file="$2"
  python3 - "$target" "$xml_file" <<'PY'
import re
import sys
import xml.etree.ElementTree as ET

target = sys.argv[1].casefold()
root = ET.parse(sys.argv[2]).getroot()
for node in root.iter("node"):
    text = node.attrib.get("text", "").strip().casefold()
    description = node.attrib.get("content-desc", "").strip().casefold()
    if target not in text and target not in description:
        continue
    match = re.fullmatch(r"\[(\d+),(\d+)\]\[(\d+),(\d+)\]", node.attrib.get("bounds", ""))
    if match:
        left, top, right, bottom = map(int, match.groups())
        print((left + right) // 2, (top + bottom) // 2)
        break
else:
    raise SystemExit(1)
PY
}

dismiss_immersive_cling() {
  echo "Checking for Android immersive-mode confirmation" | tee -a smoke/progress.txt
  timeout 30s adb shell uiautomator dump /sdcard/moto-window.xml > smoke/uiautomator-immersive.txt
  timeout 30s adb shell cat /sdcard/moto-window.xml > smoke/ui-immersive.xml
  local coordinates
  coordinates="$(find_ui_coordinates "Got it" smoke/ui-immersive.xml || true)"
  if [[ -n "$coordinates" ]]; then
    local x y
    read -r x y <<< "$coordinates"
    echo "Dismissing immersive-mode confirmation at $x,$y" | tee -a smoke/progress.txt
    timeout 30s adb shell input tap "$x" "$y"
    sleep 2
  fi
}

open_dashboard_button() {
  local label="$1"
  local expected_activity="$2"
  local screen="$3"
  echo "Finding dashboard button: $label" | tee -a smoke/progress.txt
  timeout 30s adb shell uiautomator dump /sdcard/moto-window.xml > "smoke/uiautomator-$screen.txt"
  timeout 30s adb shell cat /sdcard/moto-window.xml > "smoke/ui-$screen.xml"
  local coordinates
  coordinates="$(find_ui_coordinates "$label" "smoke/ui-$screen.xml")" || {
    echo "Dashboard button not found in UI hierarchy: $label" >&2
    exit 1
  }
  local x y
  read -r x y <<< "$coordinates"
  echo "Tapping $label at $x,$y" | tee -a smoke/progress.txt
  timeout 30s adb shell input tap "$x" "$y"
  sleep 5
  timeout 60s adb shell dumpsys activity activities > "smoke/activities-$screen.txt"
  if ! grep -Fq "$expected_activity" "smoke/activities-$screen.txt"; then
    echo "$expected_activity did not appear after tapping $label." >&2
    exit 1
  fi
  echo "Moto $screen screen opened through the dashboard button." | tee -a smoke/progress.txt
}

dismiss_immersive_cling
open_dashboard_button "MUSIKPLAYER" "MotoMediaPlayerActivity" music
timeout 30s adb shell input keyevent 4
sleep 2
open_dashboard_button "INTERNET RADIO" "MotoRadioActivity" radio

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
