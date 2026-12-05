#!/usr/bin/env bash
set -euo pipefail
sdk="${ANDROID_HOME:-${ANDROID_SDK_ROOT:-$HOME/Android/Sdk}}"
manager="$(find "$sdk/cmdline-tools" -path '*/bin/sdkmanager' -type f | sort | tail -1)"
yes | "$manager" --sdk_root="$sdk" --licenses >/dev/null || true
"$manager" --sdk_root="$sdk" "platform-tools" "emulator" "system-images;android-35;default;x86_64"
echo 'KERNEL=="kvm", GROUP="kvm", MODE="0666", OPTIONS+="static_node=kvm"' | sudo tee /etc/udev/rules.d/99-kvm4all.rules
sudo udevadm control --reload-rules
sudo udevadm trigger --name-match=kvm
export ANDROID_AVD_HOME="$RUNNER_TEMP/skimepro-avd"
mkdir -p "$ANDROID_AVD_HOME" artifacts/android-screens
echo no | "$(dirname "$manager")/avdmanager" create avd -n skimepro -k "system-images;android-35;default;x86_64" -d pixel_7 --force
export ANDROID_SERIAL=emulator-5554
adb() { timeout 60 "$sdk/platform-tools/adb" "$@"; }
"$sdk/emulator/emulator" -avd skimepro -no-window -no-audio -no-boot-anim -no-snapshot -gpu swangle > artifacts/android-screens/emulator.log 2>&1 &
pid=$!
trap 'adb logcat -d -t 500 > artifacts/android-screens/logcat.txt || true; kill "$pid" 2>/dev/null || true' EXIT
ready=0
for i in $(seq 1 120); do
  kill -0 "$pid"
  if [[ "$(adb shell getprop sys.boot_completed 2>/dev/null | tr -d '\r' || true)" == 1 ]]; then ready=1; break; fi
  sleep 2
done
test "$ready" = 1
adb shell input keyevent 82
adb install -r artifacts/SkimePro-debug.apk
for mode in yes no; do
  adb shell cmd uimode night "$mode"
  adb shell am force-stop com.skime.pro
  adb shell am start -W -n com.skime.pro/.MainActivity
  ready=0
  for i in $(seq 1 40); do
    kill -0 "$pid"
    if adb shell uiautomator dump /sdcard/skimepro-window.xml >/dev/null && adb shell cat /sdcard/skimepro-window.xml | grep -q 'Your stage is empty'; then ready=1; break; fi
    sleep 1
  done
  test "$ready" = 1
  adb exec-out screencap -p > "artifacts/android-screens/night-$mode.png"
  test -s "artifacts/android-screens/night-$mode.png"
done
if cmp -s artifacts/android-screens/night-yes.png artifacts/android-screens/night-no.png; then exit 1; fi
