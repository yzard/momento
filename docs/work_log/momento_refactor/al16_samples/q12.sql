.timer on
SELECT 'claims', count(*) FROM file_operation_path_claims;
EXPLAIN QUERY PLAN SELECT 1 FROM file_operation_path_claims WHERE storage_root = 'originals' AND path_key = 'x' AND ('write' = 'write' OR mode = 'write') LIMIT 1;
EXPLAIN QUERY PLAN SELECT 1 FROM file_operation_path_claims WHERE storage_root = 'previews' AND path_key >= 'a' AND path_key < 'b' AND ('write' = 'write' OR mode = 'write') LIMIT 1;
EXPLAIN QUERY PLAN SELECT 1 WHERE EXISTS (SELECT 1 FROM media_metadata_jobs WHERE claim_token = 'x' AND status = 'processing') OR EXISTS (SELECT 1 FROM llm_result_receipts WHERE claim_token = 'x' AND state = 'processing') OR EXISTS (SELECT 1 FROM import_content_hash_claims WHERE claim_token = 'x');
SELECT name, tbl_name FROM sqlite_master WHERE type='trigger' AND tbl_name IN ('file_operation_groups','file_operation_entries','file_operation_path_claims','media','media_access','media_faces','llm_jobs','llm_result_receipts');
