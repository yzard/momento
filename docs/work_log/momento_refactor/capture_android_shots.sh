#!/bin/bash
set -euo pipefail
# Runs inside the momento android-emulator toolchain image.
export HOME="${MOMENTO_BUILD_ROOT}/home"
export ANDROID_AVD_HOME="${MOMENTO_BUILD_ROOT}/android-avd"
mkdir -p "$HOME" "$ANDROID_AVD_HOME" /shots
if [[ ! -f "$ANDROID_AVD_HOME/momento-test.avd/config.ini" ]]; then
  printf 'no\n' | avdmanager create avd \
    --force \
    --name momento-test \
    --package 'system-images;android-35;google_apis;x86_64' \
    --device pixel_6
fi
emulator \
  -avd momento-test \
  -no-window -no-audio -no-boot-anim -no-metrics -no-snapshot -wipe-data \
  -gpu swiftshader_indirect -accel on \
  >"${MOMENTO_BUILD_ROOT}/emulator-shots.log" 2>&1 &
emulator_pid=$!
stop_emulator() {
  adb emu kill >/dev/null 2>&1 || true
  kill "$emulator_pid" 2>/dev/null || true
  wait "$emulator_pid" 2>/dev/null || true
}
trap stop_emulator EXIT INT TERM
sleep 1
kill -0 "$emulator_pid"
timeout 60 adb wait-for-device
for ((i=1; i<=90; i++)); do
  if [[ "$(adb shell getprop sys.boot_completed 2>/dev/null | tr -d '\r')" == 1 ]]; then
    break
  fi
  if (( i == 90 )); then
    echo "emulator did not boot" >&2
    exit 1
  fi
  sleep 2
done
# Animations off for stable shots; glass must still render (plan: no animator-scale gate).
adb shell settings put global window_animation_scale 0
adb shell settings put global transition_animation_scale 0
adb shell settings put global animator_duration_scale 0

APK=/apk/app-debug.apk
adb install -r "$APK"
pkg=io.github.yzard.momento
act=io.github.yzard.momento.app.MainActivity

capture() {
  local name=$1
  sleep 2
  adb exec-out screencap -p > "/shots/${name}.png"
  echo "captured $name $(wc -c < /shots/${name}.png) bytes"
}

adb shell cmd uimode night no
adb shell am force-stop "$pkg"
adb shell am start -n "$pkg/$act"
sleep 3
capture login-light

adb shell cmd uimode night yes
adb shell am force-stop "$pkg"
adb shell am start -n "$pkg/$act"
sleep 3
capture login-dark

echo SHOTS_OK
ls -l /shots
