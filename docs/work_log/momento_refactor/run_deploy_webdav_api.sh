#!/bin/bash
set -euo pipefail
TAG=20261130-4721a45
KEYSTORE=/home/zyin/signs/momento-client-signing
ROOT=/home/zyin/dev/momento
REPORT=/home/zyin/dev/momento/docs/work_log/momento_refactor/logs/deploy_webdav_api.report
cleanup() {
  local status=$?
  echo $status > /home/zyin/dev/momento/docs/work_log/momento_refactor/logs/deploy_webdav_api.exit
  exit $status
}
trap cleanup EXIT

{
  echo "=== $(date -Is) API image build TAG=$TAG (reuse existing APK, skip llm) ==="
  WRAP=/home/zyin/dev/momento/docs/work_log/momento_refactor/build_docker_api_only.sh
  sed -e 's|^ROOT_DIR=.*|ROOT_DIR=/home/zyin/dev/momento|' \
      -e 's/^BUILD_LLM=true$/BUILD_LLM=false/' \
      -e 's|"\$ROOT_DIR/build_android_client.sh" release --keystore-dir "\$KEYSTORE_DIR"|printf "Reusing existing signed APK (Android client unchanged)\\n"|' \
      "$ROOT/build_docker.sh" > "$WRAP"
  chmod +x "$WRAP"
  cd "$ROOT"
  TAG="$TAG" bash "$WRAP" "$KEYSTORE"

  echo "=== $(date -Is) local images ==="
  docker images zhuoyin/momento --format '{{.Repository}}:{{.Tag}} {{.ID}} {{.CreatedSince}} {{.Size}}'

  echo "=== $(date -Is) load onto NAS and recreate momento-api ==="
  docker save "zhuoyin/momento:${TAG}" zhuoyin/momento:latest | ssh nas docker load
  ssh nas 'docker compose -f /data/docker/6_photo.yaml up -d --pull never --force-recreate --no-deps momento-api'
  sleep 8
  ssh nas 'docker inspect momento-api --format "Status={{.State.Status}} Running={{.State.Running}} RestartCount={{.RestartCount}} Image={{.Config.Image}} ImageID={{.Image}} Started={{.State.StartedAt}} Exit={{.State.ExitCode}} Error={{.State.Error}}"'
  ssh nas 'docker logs --tail 40 momento-api' 2>&1 | sed -E 's/(SECRET|API_KEY|TOKEN|PASSWORD|KEY)=[^ ]*/\1=<redacted>/gi'

  echo "=== $(date -Is) health checks ==="
  for path in / /login; do
    curl -sS -o /tmp/momento_hc -w "GET https://photos.zhuoyin.info$path -> %{http_code} time=%{time_total} bytes=%{size_download}\n" --max-time 20 "https://photos.zhuoyin.info$path" || echo "curl fail $path"
  done
  echo -n "login title: "
  curl -sS --max-time 20 'https://photos.zhuoyin.info/login' | rg -o '<title>[^<]+</title>' || true
  echo
  echo DEPLOY_OK
} 2>&1 | tee -a /home/zyin/dev/momento/docs/work_log/momento_refactor/logs/deploy_webdav_api.log
