#!/usr/bin/env bash
set -euo pipefail

package="com.andrerinas.headunitrevived.moto"
activity="$package/com.andrerinas.openheadunit.moto.dashboard.MotoDashboardActivity"
mkdir -p smoke

mapfile -t apks < <(find apk -maxdepth 2 -type f -name "*.apk" -print)
if [ "${#apks[@]}" -ne 1 ]; then
  echo "Expected exactly one Moto APK in the downloaded artifact; found ${#apks[@]}." >&2
  printf '%s\n' "${apks[@]}"
  exit 1
fi

adb install -r "${apks[0]}" | tee smoke/install.txt
adb shell pm grant "$package" android.permission.ACCESS_FINE_LOCATION
adb shell am start -W -n "$activity" | tee smoke/start.txt
sleep 8

adb shell dumpsys activity activities > smoke/activities.txt
adb shell ps > smoke/processes.txt
adb logcat -d -t 3000 > smoke/logcat.txt

if ! grep -Fq "MotoDashboardActivity" smoke/activities.txt; then
  echo "MotoDashboardActivity is not present in the activity stack." >&2
  exit 1
fi

if ! grep -Fq "$package" smoke/processes.txt; then
  echo "Moto app process is not running after startup." >&2
  exit 1
fi

if grep -B 4 -A 30 -E "FATAL EXCEPTION|Fatal signal" smoke/logcat.txt | grep -Fq "$package"; then
  echo "Moto app crashed during emulator startup; see smoke/logcat.txt." >&2
  exit 1
fi

echo "MotoDashboardActivity started successfully on API ${API_LEVEL:-unknown}." | tee smoke/result.txt
