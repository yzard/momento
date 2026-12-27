#!/usr/bin/env bash
set -euo pipefail

readonly repository_root="$(cd "$(dirname "${BASH_SOURCE[0]}")/../.." && pwd)"
mkdir -p "$repository_root/build/tmp"
readonly test_root="$(mktemp -d "$repository_root/build/tmp/android-entrypoint.XXXXXX")"
trap 'rm -rf "$test_root"' EXIT

fail() {
    printf 'Test failure: %s\n' "$1" >&2
    exit 1
}

expect_failure() {
    local expected_message="$1"
    shift
    local output
    if output="$("$@" 2>&1)"; then
        fail "expected command to fail: $*"
    fi
    [[ "$output" == *"$expected_message"* ]] || fail "expected '$expected_message', got '$output'"
}

mkdir -p \
    "$test_root/source/src/android/app" \
    "$test_root/source/tests/android" \
    "$test_root/source/tests/common" \
    "$test_root/build" \
    "$test_root/dist" \
    "$test_root/signing" \
    "$test_root/tools"

cat > "$test_root/source/src/android/gradlew" <<'GRADLE'
#!/usr/bin/env bash
set -euo pipefail
printf '%s\n' "$*" >> "$MOMENTO_TEST_GRADLE_LOG"
if [[ "$*" != *":app:assembleRelease"* ]]; then
    [[ -z "${ORG_GRADLE_PROJECT_momentoReleaseStoreFile:-}" ]]
fi
if [[ "$*" == *":app:assembleDebug"* ]]; then
    mkdir -p app/build/outputs/apk/debug
    : > app/build/outputs/apk/debug/app-debug.apk
fi
if [[ "$*" == *":app:assembleRelease"* ]]; then
    if [[ "$*" == *"-PmomentoUnsignedRelease=true"* ]]; then
        [[ -z "${ORG_GRADLE_PROJECT_momentoReleaseStoreFile:-}" ]]
        mkdir -p app/build/outputs/apk/release app/build/outputs/bundle/release
        echo apk > app/build/outputs/apk/release/app-release-unsigned.apk
        echo aab > app/build/outputs/bundle/release/app-release.aab
        exit 0
    fi
    [[ -n "${ORG_GRADLE_PROJECT_momentoReleaseStoreFile:-}" ]]
    mkdir -p app/build/outputs/apk/release app/build/outputs/bundle/release
    : > app/build/outputs/apk/release/app-release.apk
    : > app/build/outputs/bundle/release/app-release.aab
fi
GRADLE
chmod +x "$test_root/source/src/android/gradlew"
printf '1.0.0\n' > "$test_root/source/src/android/version.txt"
: > "$test_root/signing/Momento-Release.jks"
printf 'secret\n' > "$test_root/signing/password.txt"
: > "$test_root/gradle-invocations"

cat > "$test_root/tools/keytool" <<'KEYTOOL'
#!/usr/bin/env bash
if [[ "${FAKE_KEYTOOL_MODE:-single}" == two ]]; then
    printf 'Alias name: first\nEntry type: PrivateKeyEntry\nAlias name: second\nEntry type: PrivateKeyEntry\n'
else
    printf 'Alias name: release\nEntry type: PrivateKeyEntry\n'
fi
KEYTOOL
cat > "$test_root/tools/apksigner" <<'APKSIGNER'
#!/usr/bin/env bash
if [[ $1 == sign ]]; then cp "${@: -1}" "${@: -2:1}"; exit $?; fi
echo 'Verified using v2 scheme (APK Signature Scheme v2): true'
echo 'Verified using v3 scheme (APK Signature Scheme v3): true'
echo 'Number of signers: 1'
echo "Signer #1 certificate SHA-256 digest: ${FAKE_SIGNER:-fixture}"
APKSIGNER
cat > "$test_root/tools/aapt" <<'AAPT'
#!/usr/bin/env bash
echo "package: name='io.github.yzard.momento' versionCode='1000000' versionName='1.0.0'"
AAPT
cat > "$test_root/tools/jarsigner" <<'JARSIGNER'
#!/usr/bin/env bash
if [[ $1 != -verify ]]; then cp "${@: -2:1}" "${@: -3:1}"; exit $?; fi
exit 0
JARSIGNER
cat > "$test_root/tools/avdmanager" <<'AVDMANAGER'
#!/usr/bin/env bash
set -euo pipefail
mkdir -p "$ANDROID_AVD_HOME/momento-test.avd"
: > "$ANDROID_AVD_HOME/momento-test.avd/config.ini"
AVDMANAGER
cat > "$test_root/tools/adb" <<'ADB'
#!/usr/bin/env bash
set -euo pipefail
if [[ "$*" == *"getprop sys.boot_completed"* ]]; then
    printf '1\n'
fi
if [[ ${1:-} == pull && ${MOMENTO_TEST_MISSING_SCREENSHOT:-false} != true ]]; then
    mkdir -p "${@: -1}"
    printf 'timeline-png\n' > "${@: -1}/android-timeline.png"
    printf 'places-png\n' > "${@: -1}/android-places.png"
fi
ADB
cat > "$test_root/tools/emulator" <<'EMULATOR'
#!/usr/bin/env bash
while true; do
    sleep 60
done
EMULATOR
chmod +x "$test_root/tools"/*

run_entrypoint() {
    PATH="$test_root/tools:$PATH" \
    MOMENTO_SOURCE_ROOT="$test_root/source" \
    MOMENTO_BUILD_ROOT="$test_root/build" \
    MOMENTO_DISTRIBUTION_ROOT="$test_root/dist" \
    MOMENTO_SIGNING_ROOT="$test_root/signing" \
    MOMENTO_TEST_GRADLE_LOG="$test_root/gradle-invocations" \
    /bin/bash "$repository_root/docker/entrypoint_android.sh" "$@"
}

help_output=$(/bin/bash "$repository_root/docker/entrypoint_android.sh" --help)
[[ "$help_output" == *"Signing environment"* ]] || fail "entrypoint help did not explain release signing"
expect_failure "unsupported Android container command" run_entrypoint unknown

: > "$test_root/gradle-invocations"
run_entrypoint verify
verify_tasks=$(<"$test_root/gradle-invocations")
[[ "$verify_tasks" == *":app:assembleDebug"* ]] || fail "verify did not assemble debug"
[[ "$verify_tasks" == *":app:testDebugUnitTest"* ]] || fail "verify did not run JVM tests"
[[ "$verify_tasks" == *":app:lintDebug"* ]] || fail "verify did not run lint"

: > "$test_root/gradle-invocations"
run_entrypoint assemble-debug
[[ -f "$test_root/dist/debug/momento-android-1.0.0-debug.apk" ]] || fail "entrypoint did not export the debug APK"

: > "$test_root/gradle-invocations"
run_entrypoint instrumented-test
instrumented_tasks=$(<"$test_root/gradle-invocations")
[[ "$instrumented_tasks" == *":app:connectedDebugAndroidTest"* ]] || fail "entrypoint did not run connected tests"
[[ "$instrumented_tasks" == *"notClass=io.github.yzard.momento.app.ReadmeScreenshotsInstrumentedTest"* ]] || fail "regular tests included documentation capture"

: > "$test_root/gradle-invocations"
run_entrypoint capture-screenshots
[[ "$(<"$test_root/gradle-invocations")" == *"class=io.github.yzard.momento.app.ReadmeScreenshotsInstrumentedTest"* ]] || fail "capture ran unrelated tests"
[[ -s "$test_root/dist/screenshots/android-timeline.png" && -s "$test_root/dist/screenshots/android-places.png" ]] || fail "capture lost its final screenshots"
MOMENTO_TEST_MISSING_SCREENSHOT=true expect_failure 'did not export both native pages' run_entrypoint capture-screenshots
[[ $(<"$test_root/dist/screenshots/android-timeline.png") == timeline-png ]] || fail "failed capture erased the previous deliverable"

run_entrypoint shell </dev/null
[[ -d "$test_root/build/workspace/src/android" ]] || fail "shell did not stage the Android workspace"

if FAKE_KEYTOOL_MODE=two run_entrypoint release >/dev/null 2>&1; then
    fail "multiple private-key aliases should fail"
fi

echo fixture > "$test_root/signing/signer-sha256.txt"
run_entrypoint unsigned-release
: > "$test_root/gradle-invocations"
run_entrypoint sign-release
[[ ! -s "$test_root/gradle-invocations" ]] || fail "signing invoked Gradle"
FAKE_SIGNER=changed expect_failure "APK signer changed" run_entrypoint sign-release
if FAKE_SIGNER=changed run_entrypoint release >/dev/null 2>&1; then
    fail "a different APK signer was accepted"
fi
run_entrypoint release
[[ -f "$test_root/dist/Momento-Release-1.0.0.apk" ]] || fail "entrypoint did not copy the versioned APK"
[[ -f "$test_root/dist/Momento-Release-1.0.0.aab" ]] || fail "entrypoint did not copy the versioned AAB"

printf 'entrypoint_android.sh tests passed\n'
