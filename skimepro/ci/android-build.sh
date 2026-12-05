#!/usr/bin/env bash
set -euo pipefail
export JAVA_HOME="${JAVA_HOME_17_X64:?}"
export PATH="$JAVA_HOME/bin:$PATH"
sdk="${ANDROID_HOME:-${ANDROID_SDK_ROOT:-$HOME/Android/Sdk}}"
manager="$(find "$sdk/cmdline-tools" -path '*/bin/sdkmanager' -type f | sort | tail -1)"
test -n "$manager"
if [ ! -f "$sdk/platforms/android-37/android.jar" ] && [ ! -f "$sdk/platforms/android-37.0/android.jar" ]; then
  yes | "$manager" --sdk_root="$sdk" --licenses >/dev/null || true
  "$manager" --sdk_root="$sdk" "platforms;android-37.0"
fi
curl --fail --location --silent --show-error https://services.gradle.org/distributions/gradle-9.6.1-bin.zip -o "$RUNNER_TEMP/gradle.zip"
echo "9c0f7faeeb306cb14e4279a3e084ca6b596894089a0638e68a07c945a32c9e14  $RUNNER_TEMP/gradle.zip" | sha256sum --check
unzip -q "$RUNNER_TEMP/gradle.zip" -d "$RUNNER_TEMP/skimepro-gradle"
"$RUNNER_TEMP/skimepro-gradle/gradle-9.6.1/bin/gradle" -p skimepro/android --no-daemon :app:lintDebug :app:testDebugUnitTest :app:assembleDebug
mkdir -p artifacts
cp skimepro/android/app/build/outputs/apk/debug/app-debug.apk artifacts/SkimePro-debug.apk
(cd artifacts && sha256sum SkimePro-debug.apk > SkimePro-debug.apk.sha256)
