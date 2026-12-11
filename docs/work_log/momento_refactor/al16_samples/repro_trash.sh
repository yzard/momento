DB=/tmp/al16_dbcopy/db.sqlite
cutoff=$(date -u -d '30 days ago' +%Y-%m-%dT%H:%M:%S.000000000+00:00)
rows=$(sqlite3 $DB "SELECT m.id||' '||ma.user_id FROM media_access AS ma JOIN media AS m ON ma.media_id = m.id LEFT JOIN media_metadata AS mm ON m.id = mm.media_id WHERE ma.deleted_at IS NOT NULL AND ma.deleted_at < '$cutoff' ORDER BY ma.deleted_at, m.id, ma.user_id LIMIT 128" | tr ' ' ':')
echo "candidates: $(echo $rows | wc -w)"
mk() { # $1 = 1 to add index
{
echo "PRAGMA foreign_keys=ON; PRAGMA cache_size=-8192; PRAGMA mmap_size=0; PRAGMA temp_store=MEMORY;"
echo "BEGIN IMMEDIATE;"
[ "$1" = 1 ] && echo "CREATE INDEX tmp_idx_llm_result_receipts_media ON llm_result_receipts(media_id);"
for r in $rows; do m=${r%%:*}; u=${r##*:}
 echo "DELETE FROM media_access WHERE media_id=$m AND user_id=$u;"
 echo "DELETE FROM media WHERE id=$m;"
done
echo "DELETE FROM face_groups WHERE NOT EXISTS (SELECT 1 FROM face_group_members WHERE face_group_members.face_group_id = face_groups.id);"
echo "SELECT 'changes', total_changes();"
echo "ROLLBACK;"
} }
s=$(date +%s.%N); mk 0 | sqlite3 $DB | tail -1; e=$(date +%s.%N); echo "trash deletes, current schema: $(echo "$e - $s" | bc) s"
s=$(date +%s.%N); mk 1 | sqlite3 $DB | tail -1; e=$(date +%s.%N); echo "trash deletes, with llm_result_receipts(media_id) index (incl. index build): $(echo "$e - $s" | bc) s"
