#!/bin/bash
set -euo pipefail
cd "$(git rev-parse --show-toplevel)"
mkdir -p build/tmp build/mac-project dist/mac
export TMPDIR="$PWD/build/tmp" TEMP="$PWD/build/tmp" TMP="$PWD/build/tmp"
export PATH="$PATH:/opt/homebrew/bin"
xcodegen generate --spec src/ios/project.yml --project build/mac-project
identity="$(security find-identity -v -p codesigning | awk '/Apple Development:/{print $2; exit}')"
if [[ -z "$identity" ]]; then echo "Apple Development identity required" >&2; exit 1; fi
args=(-project build/mac-project/Momento.xcodeproj -scheme Momento -destination 'platform=macOS,variant=Mac Catalyst' -derivedDataPath build/mac CODE_SIGN_IDENTITY="$identity" CODE_SIGN_STYLE=Manual "MOMENTO_DEFAULT_SERVER_ORIGIN=${MOMENTO_SERVER:-https://photos.zhuoyin.info}")
if [[ -n "${MOMENTO_AUTOFILL_DOMAIN:-}" ]]; then
    team="${MOMENTO_TEAM:?Set MOMENTO_TEAM for website AutoFill}"
    python3 src/ios/Build/prepare_autofill.py --domain "$MOMENTO_AUTOFILL_DOMAIN" \
        --app-id "$team.io.github.yzard.momento.ios" --entitlements build/tmp/mac-autofill.entitlements \
        --association build/tmp/mac-association
    args=(-project build/mac-project/Momento.xcodeproj -scheme Momento -destination 'platform=macOS,variant=Mac Catalyst'
        -derivedDataPath build/mac "DEVELOPMENT_TEAM=$team" CODE_SIGN_STYLE=Automatic -allowProvisioningUpdates -allowProvisioningDeviceRegistration
        "MOMENTO_APP_ENTITLEMENTS=$PWD/build/tmp/mac-autofill.entitlements"
        "MOMENTO_AUTOFILL_DOMAIN=$MOMENTO_AUTOFILL_DOMAIN"
        "MOMENTO_DEFAULT_SERVER_ORIGIN=https://$MOMENTO_AUTOFILL_DOMAIN")
fi
case "${1:-build}" in
  test) shift; exec xcodebuild "${args[@]}" test -only-testing:MomentoTests "$@" ;;
  build) xcodebuild "${args[@]}" -configuration Release build ;;
  *) exit 2 ;;
esac
app=dist/mac/Momento.app
# ditto merges bundles and can leave a stale provisioning profile behind.
staging=$(mktemp -d "$PWD/build/tmp/mac-export.XXXXXXXX")
trap 'rm -r -- "$staging"' EXIT
ditto build/mac/Build/Products/Release-maccatalyst/Momento.app "$staging/Momento.app"
codesign --verify --deep --strict "$staging/Momento.app"
if [[ -e "$app" ]]; then mv "$app" "$staging/previous.app"; fi
if ! mv "$staging/Momento.app" "$app"; then
    if [[ -e "$staging/previous.app" ]]; then mv "$staging/previous.app" "$app"; fi
    exit 1
fi
codesign --verify --deep --strict "$app"
if [[ -n "${MOMENTO_AUTOFILL_DOMAIN:-}" ]]; then
    codesign -d --entitlements - --xml "$app" 2>/dev/null |
        python3 -c 'import plistlib,sys
entitlements = plistlib.loads(sys.stdin.buffer.read())
if entitlements.get("com.apple.developer.associated-domains") != ["webcredentials:" + sys.argv[1]]:
    sys.exit("Missing signed AutoFill domain")' "$MOMENTO_AUTOFILL_DOMAIN"
fi
