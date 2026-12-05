#!/usr/bin/env bash
set -euo pipefail
mkdir -p artifacts/ios-screens
udid="$(xcrun simctl list devices available -j | python3 -c 'import json,sys; d=json.load(sys.stdin)["devices"]; p=[x for k,v in d.items() if "iOS" in k for x in v if x["name"].startswith("iPhone")]; print(next((x for x in p if x["state"]=="Booted"),p[-1])["udid"])')"
xcrun simctl boot "$udid" || true
xcrun simctl bootstatus "$udid" -b
project=skimepro/ios/SkimePro.xcodeproj
for mode in dark light; do
  xcrun simctl ui "$udid" appearance "$mode"
  result="$RUNNER_TEMP/skimepro-$mode.xcresult"
  xcodebuild -project "$project" -scheme SkimePro -destination "platform=iOS Simulator,id=$udid" -derivedDataPath "$RUNNER_TEMP/skimepro-sim" -parallel-testing-enabled NO -resultBundlePath "$result" CODE_SIGNING_ALLOWED=NO test
  xcrun xcresulttool export attachments --path "$result" --output-path "artifacts/ios-screens/$mode"
  find "artifacts/ios-screens/$mode" -type f -iname '*.png' | grep -q .
done
