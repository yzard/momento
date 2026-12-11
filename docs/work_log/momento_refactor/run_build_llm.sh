#!/bin/bash
set -euo pipefail
ROOT=/home/zyin/dev/momento
TAG=20261130-5ad39f5
PLATFORM=$(docker version --format '{{.Server.Os}}/{{.Server.Arch}}')
echo "platform=$PLATFORM tag=$TAG builder=default (local image visible)"
echo "reusing local zhuoyin/momento-llm-service:rollback-20261130 as momento-llm-runtime"
# Default docker driver can see local images; the docker-container driver tried Docker Hub and failed.
docker buildx build --builder default --platform "$PLATFORM" --load --provenance=false \
  --build-arg "SOURCE_REPOSITORY=https://github.com/yzard/momento" \
  --build-context "momento-llm-runtime=docker-image://zhuoyin/momento-llm-service:rollback-20261130" \
  -f "$ROOT/docker/Dockerfile.llm" \
  -t "zhuoyin/momento-llm-service:${TAG}" \
  -t "zhuoyin/momento-llm-service:latest" \
  "$ROOT"
status=$?
echo "buildx exit=$status $(date -Is)"
echo $status > /home/zyin/dev/momento/docs/work_log/momento_refactor/logs/build_llm.exit
if [[ $status -eq 0 ]]; then
  docker images "zhuoyin/momento-llm-service" --format '{{.Repository}}:{{.Tag}} {{.ID}} {{.CreatedSince}} {{.Size}}'
fi
exit $status
