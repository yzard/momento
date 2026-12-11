#!/usr/bin/env bash
set -euo pipefail
logs=/home/zyin/dev/momento/docs/work_log/momento_refactor/t67u
repo=zhuoyin/momento
tag=$(cat "$logs/tag.txt")
new_id=$(awk '{print $2}' "$logs/release-image.txt")
old_id=sha256:e47452e6ae7b6037458dbf3a779f239edf3bddca6cd16f420446108e2ddf609f
old_tag=20261203-9f1c907
rollback="$repo:rollback-$old_tag"
[[ $tag = 20261203-ec9cd8f && $(docker image inspect --format '{{.Id}}' "$repo:$tag") = "$new_id" ]]
[[ $(docker image inspect --format '{{.Id}}' "$repo:latest") = "$new_id" ]]
[[ $(ssh nas "docker inspect --format '{{.Image}}' momento-api") = "$new_id" ]]
docker push "$repo:$tag" > "$logs/push-dated.log" 2>&1
docker push "$repo:latest" > "$logs/push-latest.log" 2>&1
for name in "$tag" latest "$old_tag" 20261203-cc91e02 20261203-8114e9f 20261201-adef50c 1.0.0; do
    docker buildx imagetools inspect "$repo:$name" > "$logs/hub-$name.txt"
    digest=$(awk '/^Digest:/ {print $2; exit}' "$logs/hub-$name.txt")
    [[ $digest =~ ^sha256:[a-f0-9]{64}$ ]]
    printf '%s %s\n' "$name" "$digest"
done > "$logs/hub-tags.txt"
dated=$(awk -v t="$tag" '$1==t{print $2}' "$logs/hub-tags.txt")
latest=$(awk '$1=="latest"{print $2}' "$logs/hub-tags.txt")
[[ $latest = "$dated" ]]
[[ $(ssh nas "docker image inspect --format '{{.Id}}' '$rollback'") = "$old_id" ]]
[[ $(ssh nas "docker image inspect --format '{{.Id}}' '$repo:$tag'") = "$new_id" ]]
ssh nas docker image rm "$repo:$tag" "$rollback" > "$logs/cleanup-nas.log"
if ssh nas docker image inspect --format '{{.Id}}' "$old_id" > /dev/null 2>&1; then
    ssh nas docker image rm "$old_id" >> "$logs/cleanup-nas.log"
fi
[[ $(docker image inspect --format '{{.Id}}' "$rollback") = "$old_id" ]]
[[ $(docker image inspect --format '{{.Id}}' "$repo:$old_tag") = "$old_id" ]]
docker image rm "$rollback" "$repo:$old_tag" > "$logs/cleanup-arch.log"
docker image ls --no-trunc --format '{{.Repository}}:{{.Tag}} {{.ID}}' --filter "reference=$repo:*" |sort > "$logs/arch-final.txt"
ssh nas "docker image ls --no-trunc --format '{{.Repository}}:{{.Tag}} {{.ID}}' --filter 'reference=$repo:*'" |sort > "$logs/nas-final.txt"
diff -u <(printf '%s %s\n' "$repo:$tag" "$new_id" "$repo:latest" "$new_id" |sort) "$logs/arch-final.txt"
diff -u <(printf '%s %s\n' "$repo:latest" "$new_id") "$logs/nas-final.txt"
