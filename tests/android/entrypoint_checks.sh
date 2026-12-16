#!/usr/bin/env bash
set -euo pipefail

# Invoked inside the Docker SDK shell; fixtures never access the daemon or signing keys.
readonly source_root=$1
readonly checks_root=$(mktemp -d "${MOMENTO_BUILD_ROOT:?}/entrypoint-checks.XXXXXX")
mkdir -p "$checks_root/docker/lib" "$checks_root/src/android" "$checks_root/tests/android" "$checks_root/tests/docker"
cp "$source_root/build_android_client.sh" "$checks_root/"
cp "$source_root/docker/Dockerfile.android" "$source_root/docker/entrypoint_android.sh" "$checks_root/docker/"
cp "$source_root/docker/lib/build_lifecycle.sh" "$checks_root/docker/lib/"
cp "$source_root/src/android/version.txt" "$checks_root/src/android/"
cp "$source_root/tests/android/build_android_client.sh" "$source_root/tests/android/entrypoint_android.sh" "$checks_root/tests/android/"
cp "$source_root/tests/docker/fake_build_docker.sh" "$checks_root/tests/docker/"
bash "$checks_root/tests/android/entrypoint_android.sh"
bash "$checks_root/tests/android/build_android_client.sh"
