target=$(date -u -d "2026-12-03T09:11:30Z" +%s); now=$(date -u +%s); [ $target -gt $now ] && sleep $((target-now))
end=$(( $(date -u +%s) + 420 ))
while [ $(date -u +%s) -lt $end ]; do
  ts=$(date -u +%FT%TZ); ny=$(TZ=America/New_York date +%T)
  w=$(awk '{print $14, $15}' /proc/184644/task/184894/stat)
  p=$(awk '{print $14, $15}' /proc/184644/stat)
  wal=$(stat -c %s /data/docker/data/momento/database.sqlite-wal)
  echo "$ts $ny writer_ut_st=$w proc_ut_st=$p wal=$wal"
  sleep 2
done
docker stats --no-stream --format '{{.CPUPerc}}' momento-api
