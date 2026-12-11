end=$(date -u -d "2026-12-03T10:05:00Z" +%s)
prev=$(awk '{print $14+$15}' /proc/184644/task/184894/stat); i=0
while [ $(date -u +%s) -lt $end ]; do
  sleep 2; i=$((i+1))
  cur=$(awk '{print $14+$15}' /proc/184644/task/184894/stat)
  d=$((cur-prev)); prev=$cur
  if [ $d -gt 0 ] || [ $((i % 30)) -eq 0 ]; then
    echo "$(date -u +%FT%TZ) $(TZ=America/New_York date +%T) writer_d=$d writer_total=$cur $(awk '{print "ut="$14" st="$15}' /proc/184644/task/184894/stat)"
  fi
done
