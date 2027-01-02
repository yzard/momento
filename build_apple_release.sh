#!/bin/bash
set -euo pipefail
umask 022
mkdir -p build/tmp
export TMPDIR="$PWD/build/tmp" TEMP="$PWD/build/tmp" TMP="$PWD/build/tmp"
platform=${1:?Specify ios or mac}
case "$platform" in
    ios) destination='generic/platform=iOS'; identity='Apple Distribution'; extension=mobileprovision ;;
    mac) destination='generic/platform=macOS,variant=Mac Catalyst'; identity='Developer ID Application'; extension=provisionprofile ;;
    *) exit 2 ;;
esac
verify_build() {
    local app="$1" arch plist minimum_key sdk_prefix minimum sdk
    if [[ "$platform" == ios ]]; then
        plist="$app/Info.plist"
        minimum_key=MinimumOSVersion
        sdk_prefix=iphoneos27
    else
        plist="$app/Contents/Info.plist"
        minimum_key=LSMinimumSystemVersion
        sdk_prefix=macosx27
        for arch in arm64 x86_64; do
            xcrun lipo "$app/Contents/MacOS/Momento" -verify_arch "$arch"
            xcrun lipo "$app/Contents/PlugIns/Menu.bundle/Contents/MacOS/Menu" -verify_arch "$arch"
        done
    fi
    minimum=$(plutil -extract "$minimum_key" raw "$plist")
    sdk=$(plutil -extract DTSDKName raw "$plist")
    echo "$platform: SDK $sdk, minimum OS $minimum"
    if [[ "$sdk" != "$sdk_prefix".* || "$minimum" != 26.0 ]]; then
        echo "Expected $sdk_prefix.x and minimum OS 26.0" >&2
        return 1
    fi
}

xcodebuild -version
mkdir -p build/apple
xcodegen generate --spec src/ios/project.yml --project build/apple
args=(-project build/apple/Momento.xcodeproj -scheme Momento -configuration Release
      -destination "$destination" -derivedDataPath "build/apple-$platform")
case "${2:?Specify check or publish}" in
    check)
        xcodebuild "${args[@]}" CODE_SIGNING_ALLOWED=NO CODE_SIGNING_REQUIRED=NO build
        product=Release-iphoneos
        if [[ "$platform" == mac ]]; then product=Release-maccatalyst; fi
        verify_build "build/apple-$platform/Build/Products/$product/Momento.app"
        exit 0
        ;;
    publish) [[ ${GITHUB_REF:-} == refs/heads/main && ${GITHUB_ACTIONS:-} == true ]] || exit 2 ;;
    *) exit 2 ;;
esac
umask 077
scratch=$(mktemp -d "$RUNNER_TEMP/momento.XXXXXXXX")
keychain="$scratch/signing.keychain-db"
profile=""
cleanup() {
    security delete-keychain "$keychain" >/dev/null 2>&1 || true
    if [[ -n "$profile" ]]; then rm -f "$profile"; fi
    rm -rf "$scratch"
}
trap cleanup EXIT
printf '%s' "${SIGNING_P12_BASE64:?}" | base64 -D > "$scratch/signing.p12"
printf '%s' "${PROFILE_BASE64:?}" | base64 -D > "$scratch/profile"
api_key="$scratch/AuthKey_${ASC_KEY_ID:?}.p8"
printf '%s' "${ASC_KEY_BASE64:?}" | base64 -D > "$api_key"
unset SIGNING_P12_BASE64 PROFILE_BASE64 ASC_KEY_BASE64
password=$(openssl rand -hex 32)
security create-keychain -p "$password" "$keychain"
security set-keychain-settings -lut 21600 "$keychain"
security unlock-keychain -p "$password" "$keychain"
security import "$scratch/signing.p12" -k "$keychain" -P "${SIGNING_PASSWORD:?}" -T /usr/bin/codesign
unset SIGNING_PASSWORD
security set-key-partition-list -S apple-tool:,apple:,codesign: -s -k "$password" "$keychain" >/dev/null
security list-keychains -d user -s "$keychain" "$HOME/Library/Keychains/login.keychain-db"
security cms -D -i "$scratch/profile" > "$scratch/profile.plist"
uuid=$(plutil -extract UUID raw "$scratch/profile.plist")
[[ "$uuid" =~ ^[A-Fa-f0-9-]{36}$ ]]
profiles="$HOME/Library/Developer/Xcode/UserData/Provisioning Profiles"
mkdir -p "$profiles"
profile="$profiles/$uuid.$extension"
cp "$scratch/profile" "$profile"
# Only the private signing workspace and profile need owner-only permissions.
umask 022
bundle=io.github.yzard.momento.ios
domain=photos.zhuoyin.info
python3 src/ios/Build/prepare_autofill.py --domain "$domain" --app-id "$APPLE_TEAM_ID.$bundle" \
    --entitlements "$scratch/app.entitlements" --association "$scratch/association"
build_number="$((GITHUB_RUN_NUMBER / 100 + 1)).$((GITHUB_RUN_NUMBER % 100)).$GITHUB_RUN_ATTEMPT"
args+=(CODE_SIGN_STYLE=Manual DEVELOPMENT_TEAM="$APPLE_TEAM_ID" CODE_SIGN_IDENTITY="$identity"
       PROVISIONING_PROFILE="$uuid" CURRENT_PROJECT_VERSION="$build_number"
       MOMENTO_APP_ENTITLEMENTS="$scratch/app.entitlements" MOMENTO_AUTOFILL_DOMAIN="$domain"
       MOMENTO_DEFAULT_SERVER_ORIGIN="https://$domain")
if [[ $platform == ios ]]; then
    archive="$scratch/Momento.xcarchive"
    xcodebuild "${args[@]}" archive -archivePath "$archive"
    verify_build "$archive/Products/Applications/Momento.app"
    options="$scratch/export.plist"
    plutil -create xml1 "$options"
    plutil -insert method -string app-store-connect "$options"
    plutil -insert destination -string upload "$options"
    plutil -insert teamID -string "$APPLE_TEAM_ID" "$options"
    plutil -insert signingStyle -string manual "$options"
    plutil -insert manageAppVersionAndBuildNumber -bool NO "$options"
    plutil -insert provisioningProfiles -json "{\"$bundle\":\"$uuid\"}" "$options"
    xcodebuild -exportArchive -archivePath "$archive" -exportOptionsPlist "$options" \
        -exportPath "$scratch/export" -authenticationKeyPath "$api_key" \
        -authenticationKeyID "$ASC_KEY_ID" -authenticationKeyIssuerID "$ASC_ISSUER_ID"
else
    xcodebuild "${args[@]}" ENABLE_HARDENED_RUNTIME=YES CODE_SIGN_INJECT_BASE_ENTITLEMENTS=NO \
        OTHER_CODE_SIGN_FLAGS=--timestamp build
    app=build/apple-mac/Build/Products/Release-maccatalyst/Momento.app
    verify_build "$app"
    codesign --verify --deep --strict "$app"
    codesign -d --xml --entitlements - "$app" > "$scratch/signed.plist"
    python3 - "$scratch/signed.plist" "$domain" <<'PYTHON'
import plistlib
import sys
from pathlib import Path

entitlements = plistlib.loads(Path(sys.argv[1]).read_bytes())
if entitlements.get("com.apple.security.get-task-allow") or entitlements.get("get-task-allow"):
    sys.exit("Mac distribution build allows debugger attachment")
if "webcredentials:" + sys.argv[2] not in entitlements.get("com.apple.developer.associated-domains", []):
    sys.exit("Mac distribution build lost its AutoFill domain")
PYTHON
    image=build/Momento.dmg
    hdiutil create -ov -volname Momento -srcfolder "$app" -format UDZO "$image"
    codesign --timestamp --sign "$identity" "$image"
    xcrun notarytool submit "$image" --key "$api_key" --key-id "$ASC_KEY_ID" \
        --issuer "$ASC_ISSUER_ID" --wait --output-format json > "$scratch/result.json"
    status=$(plutil -extract status raw "$scratch/result.json")
    echo "Notarization $status"
    [[ "$status" == Accepted ]]
    xcrun stapler staple "$image"
    xcrun stapler validate "$image"
fi
