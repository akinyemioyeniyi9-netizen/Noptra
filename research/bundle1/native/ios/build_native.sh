#!/bin/bash
# Build actual iOS device/simulator binaries using the verified official XCFramework release.
set -euo pipefail
src="$(cd "$(dirname "$0")" && pwd)"
root="$(cd "$src/../../../.." && pwd)"
platform="$1"; arch="$2"; out="$3"
mkdir -p "$out"
case "$platform" in
 iphoneos) target="$arch-apple-ios17.0"; variant=device ;;
 iphonesimulator) target="$arch-apple-ios17.0-simulator"; variant=simulator ;;
 *) exit 2 ;;
esac
sdk="$(xcrun --sdk "$platform" --show-sdk-path)"
tmp="$(mktemp -d)";trap 'rm -rf "$tmp"' EXIT
cache="${RUNNER_TEMP:-$tmp}/skime-filament-1.81.0"
mkdir -p "$cache"
archive="$cache/filament.tgz"
if ! test -f "$archive"; then
  curl --fail --location --retry 2 --silent --show-error https://github.com/google/filament/releases/download/v1.81.0/filament-v1.81.0-ios.tgz -o "$archive"
fi
echo "faf99a72eb07b68f095d166f39722f7ebcd3ec5d1748e072f4ea5da9900a8f11  $archive" | shasum -a 256 -c
tar -xzf "$archive" -C "$tmp"
header="$(find "$tmp" -path '*/include/filament/Engine.h' -print -quit)"
test -n "$header"
dist="${header%/include/filament/Engine.h}"
command -v ffmpeg >/dev/null || brew install ffmpeg
python3 "$root/design/generate_launch_sound.py" "$out/launch_signature.mp3"
python3 "$root/design/generate_prism_glb.py" "$out/prism.glb"
python3 "$root/design/generate_audio_glb.py" "$out"
# Select correct slices by XCFramework metadata rather than guessing archive layout.
python3 - "$dist" "$variant" "$arch" > "$tmp/libs" <<'PY'
import pathlib,plistlib,sys
root=pathlib.Path(sys.argv[1]);variant,arch=sys.argv[2:]
names="gltfio_core dracodec uberarchive stb ktxreader basis_transcoder image uberzlib zstd filamat shaders smol-v filament backend filabridge filaflat ibl geometry utils".split()
for name in names:
    xc=root/"lib"/("lib"+name+".xcframework")
    if not xc.exists():raise SystemExit("Missing "+str(xc))
    info=plistlib.loads((xc/"Info.plist").read_bytes())
    opts=[a for a in info["AvailableLibraries"] if a["SupportedPlatform"]=="ios" and a.get("SupportedPlatformVariant","device")==variant and arch in a["SupportedArchitectures"]]
    if not opts:raise SystemExit("Missing "+variant+"/"+arch+" slice in "+name)
    a=opts[0];p=xc/a["LibraryIdentifier"]/a["LibraryPath"]
    if p.suffix==".framework":p=p/p.stem
    if not p.is_file():raise SystemExit("Missing binary "+str(p))
    print(p)
PY
libs=()
while IFS= read -r lib; do libs+=("-Xlinker" "$lib");done < "$tmp/libs"
xcrun --sdk "$platform" clang++ -target "$target" -isysroot "$sdk" -std=c++20 -fobjc-arc -I "$dist/include" -c "$src/PrismFilamentSurface.mm" -o "$tmp/prism.o"
xcrun --sdk "$platform" swiftc -target "$target" -sdk "$sdk" -parse-as-library -D SKIME_FILAMENT -import-objc-header "$src/PrismFilamentSurface.h" \
 "$src/TorchCapability.swift" "$src/LabPolicy.swift" "$src/BrandMotion.swift" "$src/BrandUI.swift" "$src/PrismGpu.swift" "$src/OpticalLab.swift" "$src/ProjectionPolicy.swift" "$src/DocumentPolicy.swift" "$src/DocumentPreview.swift" "$src/PlaybackPolicy.swift" "$src/PlaybackUI.swift" "$src/AudioVisuals.swift" "$src/StudioMedia.swift" "$src/SkimeTokens.swift" "$src/ProjectionUI.swift" "$src/ExternalStage.swift" "$src/ProjectionLab.swift" "$src/GlowLab.swift" "$src/ProbeApp.swift" "$tmp/prism.o" \
 "${libs[@]}" -lc++ -lz -framework Metal -framework MetalKit -framework QuartzCore -framework CoreVideo -framework CoreGraphics -framework CoreFoundation -framework IOSurface -framework IOKit -framework CoreMedia -framework OpenGLES -o "$out/SkimeProbe"
mkdir -p "$out/ThirdPartyLicenses"
cp "$dist/LICENSE" "$out/ThirdPartyLicenses/Filament-LICENSE"
echo "Filament 1.81.0, $platform/$arch, official archive SHA-256 verified."
