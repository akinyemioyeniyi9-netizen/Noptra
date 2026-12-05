#!/usr/bin/env bash
set -euo pipefail
xcodebuild -version
swift --version
swift build --package-path skimepro/ios/Modules
git clone --depth 1 --branch 2.46.0 https://github.com/yonaskolb/XcodeGen.git "$RUNNER_TEMP/xcodegen-src"
swift build --package-path "$RUNNER_TEMP/xcodegen-src" -c release --product xcodegen
gen="$RUNNER_TEMP/xcodegen-src/.build/release/xcodegen"
"$gen" --version
(cd skimepro/ios && "$gen" generate)
project=skimepro/ios/SkimePro.xcodeproj
xcodebuild -project "$project" -scheme SkimePro -configuration Debug -sdk iphoneos -derivedDataPath "$RUNNER_TEMP/skimepro-device" CODE_SIGNING_ALLOWED=NO build
mkdir -p artifacts "$RUNNER_TEMP/skimepro-package/Payload"
cp -R "$RUNNER_TEMP/skimepro-device/Build/Products/Debug-iphoneos/SkimePro.app" "$RUNNER_TEMP/skimepro-package/Payload/"
plutil -lint "$RUNNER_TEMP/skimepro-package/Payload/SkimePro.app/Info.plist"
lipo "$RUNNER_TEMP/skimepro-package/Payload/SkimePro.app/SkimePro" -verify_arch arm64
(cd "$RUNNER_TEMP/skimepro-package" && zip -qr "$GITHUB_WORKSPACE/artifacts/SkimePro-unsigned.ipa" Payload)
unzip -t artifacts/SkimePro-unsigned.ipa
(cd artifacts && shasum -a 256 SkimePro-unsigned.ipa > SkimePro-unsigned.ipa.sha256)
