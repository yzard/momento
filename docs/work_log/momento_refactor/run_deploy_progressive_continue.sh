#!/bin/bash
set -euo pipefail
TAG=20261130-b263008
ROOT=/home/zyin/dev/momento
LOG=/home/zyin/dev/momento/docs/work_log/momento_refactor/logs/deploy_progressive_continue.log
cleanup() { echo $? > /home/zyin/dev/momento/docs/work_log/momento_refactor/logs/deploy_progressive_continue.exit; }
trap cleanup EXIT

{
  echo "=== $(date -Is) patch NAS config.toml via directory mount (file bind-mount os.replace was EBUSY) ==="
  scp /tmp/patch_momento_media_process.py nas:/tmp/patch_momento_media_process.py
  ssh nas 'docker run --rm --network none -v /data/docker/data/momento:/data -v /tmp/patch_momento_media_process.py:/patch.py:ro python:3.12-alpine python /patch.py'
  rm -f /tmp/patch_momento_media_process.py
  ssh nas 'rm -f /tmp/patch_momento_media_process.py'
  # confirm backup exists on the host without reading config body
  ssh nas 'docker run --rm --network none -v /data/docker/data/momento:/data python:3.12-alpine python -c "import os; p=\"/data/config.toml\"; b=\"/data/config.toml.bak-20261130-progressive\"; st=os.stat(p); print(\"config_mode=%o owner=%s:%s\" % (st.st_mode & 0o777, st.st_uid, st.st_gid)); print(\"backup_exists=\", os.path.exists(b)); print(\"backup_mode=%o\" % (os.stat(b).st_mode & 0o777) if os.path.exists(b) else \"backup_mode=missing\")"'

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
  ssh nas 'docker logs --tail 50 momento-api' 2>&1 | sed -E 's/(SECRET|API_KEY|TOKEN|PASSWORD|KEY)=[^ ]*/\1=<redacted>/gi'

  echo "=== $(date -Is) health checks ==="
  EXPECTED_APK_SHA256=1f310949925b92ccbe2782d96f66d3aadb85c0b3e69c34d96466b42bf69d0091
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
} 2>&1 | tee "$LOG"
