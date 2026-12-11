#!/bin/bash
set -euo pipefail
TAG=20261130-e215ae1
ROLLBACK=rollback-20261130-612fde0
KEYSTORE=/home/zyin/signs/momento-client-signing
ROOT=/home/zyin/dev/momento
cleanup() { echo $? > /home/zyin/dev/momento/docs/work_log/momento_refactor/logs/deploy_gradient_api.exit; }
trap cleanup EXIT

{
  echo "=== $(date -Is) rollback tag $ROLLBACK of current 69913fd382e8 (no DB backup) ==="
  docker tag zhuoyin/momento:latest "zhuoyin/momento:${ROLLBACK}"
  ssh nas "docker tag zhuoyin/momento:latest zhuoyin/momento:${ROLLBACK}"
  echo "local:"
  docker images zhuoyin/momento --format '{{.Repository}}:{{.Tag}} {{.ID}}'
  echo "NAS:"
  ssh nas 'docker images zhuoyin/momento --format "{{.Repository}}:{{.Tag}} {{.ID}}"'

  echo "=== $(date -Is) signed APK 1.0.15 + API image TAG=$TAG (skip llm) ==="
  WRAP=/home/zyin/dev/momento/docs/work_log/momento_refactor/build_docker_api_only.sh
  # Keep the official Android release step; only pin ROOT_DIR and skip LLM.
  sed -e 's|^ROOT_DIR=.*|ROOT_DIR=/home/zyin/dev/momento|' \
      -e 's/^BUILD_LLM=true$/BUILD_LLM=false/' \
      "$ROOT/build_docker.sh" > "$WRAP"
  chmod +x "$WRAP"
  cd "$ROOT"
  TAG="$TAG" bash "$WRAP" "$KEYSTORE"

  APK=$(ls -1 "$ROOT/dist/android/"*.apk)
  echo "=== signed APK ==="
  ls -l "$APK"
  sha256sum "$APK"
  EXPECTED_APK_SHA256=$(sha256sum "$APK" | awk '{print $1}')

  echo "=== $(date -Is) local images ==="
  docker images zhuoyin/momento --format '{{.Repository}}:{{.Tag}} {{.ID}} {{.CreatedSince}} {{.Size}}'

  echo "=== $(date -Is) load onto NAS and recreate momento-api ==="
  docker save "zhuoyin/momento:${TAG}" zhuoyin/momento:latest | ssh nas docker load
  ssh nas 'docker compose -f /data/docker/6_photo.yaml up -d --pull never --force-recreate --no-deps momento-api'

  echo "=== $(date -Is) wait for API startup ==="
  for ((i=1; i<=60; i++)); do
    status=$(ssh nas 'docker inspect momento-api --format "{{.State.Status}} {{.State.Running}} rc={{.RestartCount}} image={{.Image}} started={{.State.StartedAt}}"')
    echo "inspect $i: $status"
    if ssh nas 'docker logs momento-api 2>&1' | rg -q 'Starting Momento API on 0.0.0.0:8000'; then
      echo "API started"
      break
    fi
    if (( i == 60 )); then
      echo "API did not start in time" >&2
      ssh nas 'docker logs --tail 80 momento-api' 2>&1 | sed -E 's/(SECRET|API_KEY|TOKEN|PASSWORD|KEY)=[^ ]*/\1=<redacted>/gi'
      exit 1
    fi
    sleep 5
  done

  ssh nas 'docker inspect momento-api --format "Status={{.State.Status}} Running={{.State.Running}} RestartCount={{.RestartCount}} Image={{.Config.Image}} ImageID={{.Image}} Started={{.State.StartedAt}} Exit={{.State.ExitCode}} Error={{.State.Error}}"'
  ssh nas 'docker logs --tail 40 momento-api' 2>&1 | sed -E 's/(SECRET|API_KEY|TOKEN|PASSWORD|KEY)=[^ ]*/\1=<redacted>/gi'

  echo "=== $(date -Is) health checks ==="
  for path in / /login /momento-android.apk; do
    curl -sS -o /tmp/momento_hc -D /tmp/momento_hc.hdr -w "GET https://photos.zhuoyin.info$path -> %{http_code} type=%{content_type} time=%{time_total} bytes=%{size_download}\n" --max-time 60 "https://photos.zhuoyin.info$path" || echo "curl fail $path"
  done
  curl -sS --max-time 120 -o /tmp/momento-android.apk "https://photos.zhuoyin.info/momento-android.apk"
  echo "downloaded sha256:"
  sha256sum /tmp/momento-android.apk
  echo "expected $EXPECTED_APK_SHA256"
  got=$(sha256sum /tmp/momento-android.apk | awk '{print $1}')
  if [[ "$got" != "$EXPECTED_APK_SHA256" ]]; then
    echo "APK hash mismatch" >&2
    exit 1
  fi
  AAPT=/home/zyin/.local/share/receipt-master-android/build-tools/36.0.0/aapt
  if [[ -x "$AAPT" ]]; then
    "$AAPT" dump badging /tmp/momento-android.apk | rg 'package: name='
  fi
  echo DEPLOY_OK
} 2>&1 | tee /home/zyin/dev/momento/docs/work_log/momento_refactor/logs/deploy_gradient_api.log
