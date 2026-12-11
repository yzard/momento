.timer on
EXPLAIN QUERY PLAN DELETE FROM llm_result_receipts WHERE job_id = 'x' AND state IN ('cleaned', 'discarded', 'failed') AND updated_at <= datetime('now', '-604800 seconds') AND journal_group_id IN (SELECT id FROM file_operation_groups WHERE state IN ('cleaned', 'rolled_back'));
SELECT count(*) FROM llm_result_receipts WHERE job_id = 'x' AND state IN ('cleaned', 'discarded', 'failed') AND updated_at <= datetime('now', '-604800 seconds') AND journal_group_id IN (SELECT id FROM file_operation_groups WHERE state IN ('cleaned', 'rolled_back'));
EXPLAIN QUERY PLAN SELECT 1 FROM llm_result_receipts WHERE job_id = 'x' AND state IN ('cleaned', 'discarded', 'failed') AND updated_at <= datetime('now', '-604800 seconds') AND journal_group_id IN (SELECT id FROM file_operation_groups WHERE state IN ('cleaned', 'rolled_back'));
SELECT 'expired receipts total', count(*) FROM llm_result_receipts AS r JOIN file_operation_groups AS g ON g.id = r.journal_group_id WHERE r.state IN ('cleaned', 'discarded', 'failed') AND r.updated_at <= datetime('now', '-604800 seconds') AND g.state IN ('cleaned', 'rolled_back');
SELECT 'receipts by state', state, count(*) FROM llm_result_receipts GROUP BY state;
SELECT 'compaction candidates', count(*) FROM file_operation_groups WHERE detail_level = 'full' AND state IN ('cleaned', 'rolled_back') AND terminal_at IS NOT NULL;
SELECT 'prune candidates', count(*) FROM file_operation_groups WHERE detail_level = 'compacted' AND state IN ('cleaned', 'rolled_back') AND terminal_at <= datetime('now', '-604800 seconds');
SELECT 'fog by kind', kind, state, count(*) FROM file_operation_groups GROUP BY kind, state;
SELECT 'fog last compacted', max(updated_at) FROM file_operation_groups WHERE detail_level='compacted';
SELECT 'fog oldest terminal full', min(terminal_at), max(terminal_at) FROM file_operation_groups WHERE detail_level='full';
