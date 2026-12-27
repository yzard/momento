#!/bin/bash
set -euo pipefail
plugin="$TARGET_BUILD_DIR/$PLUGINS_FOLDER_PATH/Menu.bundle"
mkdir -p "$plugin/Contents/MacOS"
export SDKROOT="$(xcrun --sdk macosx --show-sdk-path)"
binaries=()
for arch in ${ARCHS:-$(uname -m)}; do
    binary="$DERIVED_FILE_DIR/Menu-$arch"
    xcrun --sdk macosx swiftc -target "$arch-apple-macos26.0" -swift-version 6 -emit-library \
        -Xlinker -install_name -Xlinker @rpath/Menu "$SRCROOT"/../../src/mac/*.swift -o "$binary"
    binaries+=("$binary")
done
xcrun lipo -create "${binaries[@]}" -output "$plugin/Contents/MacOS/Menu"
cp "$SRCROOT/../../src/mac/Info.plist" "$plugin/Contents/Info.plist"
if [[ "${CODE_SIGNING_ALLOWED:-YES}" != NO ]]; then
    codesign --force --options runtime -s "$EXPANDED_CODE_SIGN_IDENTITY" "$plugin"
fi
