for i in $(seq 1 96); do
  ts=$(date -u +%FT%TZ); ny=$(TZ=America/New_York date +%T)
  t=$(awk '{print $14, $15}' /proc/184644/task/184894/stat)
  p=$(awk '{print $14, $15}' /proc/184644/stat)
  st=$(awk '{print $3}' /proc/184644/task/184894/stat)
  ds=$(docker stats --no-stream --format '{{.CPUPerc}}' momento-api)
  echo "$ts $ny sqlthread_ut_st=$t state=$st proc_ut_st=$p docker=$ds"
  sleep 4
done
