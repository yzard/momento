set -e
DB=/tmp/al16_dbcopy/db.sqlite
cd /tmp/al16_dbcopy
ids=$(sqlite3 $DB "SELECT r.job_id FROM llm_result_receipts AS r JOIN file_operation_groups AS g ON g.id = r.journal_group_id WHERE r.state IN ('cleaned', 'discarded', 'failed') AND r.updated_at <= datetime('now', '-604800 seconds') AND g.state IN ('cleaned', 'rolled_back') ORDER BY r.updated_at, r.job_id LIMIT 64")
{
echo "PRAGMA foreign_keys=ON; PRAGMA cache_size=-8192; PRAGMA mmap_size=0; PRAGMA temp_store=MEMORY;"
echo ".timer on"
echo "BEGIN IMMEDIATE;"
echo ".print == 64 x DELETE_EXPIRED_LLM_RESULT_RECEIPT (current SQL)"
echo ".timer off"
echo "SELECT strftime('%f','now');"
for id in $ids; do
  echo "DELETE FROM llm_result_receipts WHERE job_id = '$id' AND state IN ('cleaned', 'discarded', 'failed') AND updated_at <= datetime('now', '-604800 seconds') AND journal_group_id IN (SELECT id FROM file_operation_groups WHERE state IN ('cleaned', 'rolled_back'));"
done
echo "SELECT changes(), total_changes();"
echo "ROLLBACK;"
echo "BEGIN IMMEDIATE;"
echo ".print == 64 x same delete rewritten with EXISTS"
for id in $ids; do
  echo "DELETE FROM llm_result_receipts AS r WHERE job_id = '$id' AND state IN ('cleaned', 'discarded', 'failed') AND updated_at <= datetime('now', '-604800 seconds') AND EXISTS (SELECT 1 FROM file_operation_groups AS g WHERE g.id = r.journal_group_id AND g.state IN ('cleaned', 'rolled_back'));"
done
echo "SELECT total_changes();"
echo "ROLLBACK;"
} > /tmp/al16_dbcopy/journal.sql
python3 - <<'PY' 2>/dev/null || true
PY
s=$(date +%s.%N); sqlite3 $DB < <(sed -n '1,/^ROLLBACK;$/p' /tmp/al16_dbcopy/journal.sql) >/dev/null; e=$(date +%s.%N); echo "current SQL x64: $(echo "$e - $s" | bc) s"
s=$(date +%s.%N); sqlite3 $DB < <( (head -1 /tmp/al16_dbcopy/journal.sql; sed -n '/EXISTS/,$p' /tmp/al16_dbcopy/journal.sql | sed '1i BEGIN IMMEDIATE;') ) ; e=$(date +%s.%N); echo "EXISTS SQL x64: $(echo "$e - $s" | bc) s"
