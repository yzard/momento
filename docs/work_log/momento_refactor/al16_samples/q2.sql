.timer on
SELECT retry_request_id FROM file_operation_retry_requests WHERE expires_at <= datetime('now') ORDER BY expires_at, retry_request_id LIMIT 256;
SELECT count(*) FROM (SELECT r.job_id FROM llm_result_receipts AS r JOIN file_operation_groups AS g ON g.id = r.journal_group_id WHERE r.state IN ('cleaned', 'discarded', 'failed') AND r.updated_at <= datetime('now', '-604800 seconds') AND g.state IN ('cleaned', 'rolled_back') ORDER BY r.updated_at, r.job_id LIMIT 64);
EXPLAIN QUERY PLAN SELECT r.job_id FROM llm_result_receipts AS r JOIN file_operation_groups AS g ON g.id = r.journal_group_id WHERE r.state IN ('cleaned', 'discarded', 'failed') AND r.updated_at <= datetime('now', '-604800 seconds') AND g.state IN ('cleaned', 'rolled_back') ORDER BY r.updated_at, r.job_id LIMIT 64;
SELECT count(*) FROM (SELECT id, state, version FROM file_operation_groups WHERE detail_level = 'full' AND state IN ('cleaned', 'rolled_back') AND terminal_at IS NOT NULL ORDER BY terminal_at, id LIMIT 32);
EXPLAIN QUERY PLAN SELECT id, state, version FROM file_operation_groups WHERE detail_level = 'full' AND state IN ('cleaned', 'rolled_back') AND terminal_at IS NOT NULL ORDER BY terminal_at, id LIMIT 32;
SELECT count(*) FROM (SELECT id FROM file_operation_groups WHERE detail_level = 'compacted' AND state IN ('cleaned', 'rolled_back') AND terminal_at <= datetime('now', '-604800 seconds') ORDER BY terminal_at, id LIMIT 32);
SELECT m.id, ma.deleted_at FROM media_access AS ma JOIN media AS m ON ma.media_id = m.id LEFT JOIN media_metadata AS mm ON m.id = mm.media_id WHERE ma.deleted_at IS NOT NULL AND ma.deleted_at < datetime('now','-30 days') ORDER BY ma.deleted_at, m.id, ma.user_id LIMIT 5;
SELECT min(deleted_at), max(deleted_at) FROM media_access WHERE deleted_at IS NOT NULL;
PRAGMA foreign_keys;
PRAGMA journal_mode;
PRAGMA page_size;
