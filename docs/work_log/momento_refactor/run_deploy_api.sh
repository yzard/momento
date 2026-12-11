#!/bin/bash
set -euo pipefail
echo "saving and loading zhuoyin/momento:20261130-5ad39f5 and :latest"
docker save zhuoyin/momento:20261130-5ad39f5 zhuoyin/momento:latest | ssh nas docker load
echo "images on NAS after load:"
ssh nas 'docker images zhuoyin/momento --format "{{.Repository}}:{{.Tag}} {{.ID}} {{.CreatedSince}} {{.Size}}"'
# Recreate without pulling from a registry (must keep the just-loaded local latest)
ssh nas 'docker compose -f /data/docker/6_photo.yaml up -d --pull never --force-recreate --no-deps momento-api'
echo "container after recreate:"
ssh nas 'docker ps --filter name=momento-api --format "{{.Names}} {{.Image}} {{.Status}} {{.ID}}"'
ssh nas 'docker inspect momento-api --format "Status={{.State.Status}} Running={{.State.Running}} Image={{.Config.Image}} ImageID={{.Image}} Started={{.State.StartedAt}}"'
echo 0 > /home/zyin/dev/momento/docs/work_log/momento_refactor/logs/deploy_api.exit
