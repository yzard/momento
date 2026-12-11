#!/bin/bash
cd /home/zyin/dev/momento/docs/work_log/momento_refactor
while true; do
  out=$(ssh nas "docker logs --since 2026-12-03T14:14:45Z momento-api 2>&1 | grep -F -e 'Journal maintenance pass finished' -e DatabaseTimeout -e 'phase deferred' -e ' ERROR ' | tail -3 | cut -c1-300; echo CPU=\$(docker stats --no-stream --format '{{.CPUPerc}}' momento-api) W=\$(cut -d' ' -f14,15 /proc/1225756/task/1225883/stat 2>/dev/null); sqlite3 -readonly /data/docker/data/momento/database.sqlite \"select 'receipts',count(*) from llm_result_receipts; select 'full_terminal',count(*) from file_operation_groups where detail_level='full' and state in ('cleaned','rolled_back'); select 'compacted_latest',max(updated_at) from file_operation_groups where detail_level='compacted';\" | tr '\n' ' '" 2>&1)
  echo "$(date '+%H:%M:%S') $out" >> al16_drain_watch.txt
  if echo "$out" | grep -q 'Journal maintenance pass finished'; then echo "DRAIN_FINISHED_SEEN $(date +%T)" >> al16_drain_watch.txt; echo done > logs/al16_drain_done.flag; exit 0; fi
  sleep 300
done
