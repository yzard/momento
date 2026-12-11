.bail on
.timeout 3000
.nullvalue NULL
BEGIN;
SELECT 'utc',datetime('now');
SELECT 'receipts',count(*) FROM llm_result_receipts;
SELECT 'terminal_full',count(*) FROM file_operation_groups WHERE detail_level='full' AND state IN ('cleaned','rolled_back');
SELECT 'compacted_latest',max(updated_at) FROM file_operation_groups WHERE detail_level='compacted';
SELECT 'expired_trash',count(*),count(DISTINCT media_id),min(deleted_at),max(deleted_at) FROM media_access WHERE deleted_at IS NOT NULL AND deleted_at < strftime('%Y-%m-%dT%H:%M:%S','now','-30 days');
SELECT 'media',count(*) FROM media;
END;
