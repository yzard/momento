SELECT 'groups since start by kind', kind, count(*) FROM file_operation_groups WHERE created_at >= '2026-12-01 10:49:00' GROUP BY kind;
SELECT 'receipts since start', count(*) FROM llm_result_receipts WHERE created_at >= '2026-12-01 10:49:00';
SELECT 'llm_jobs by status', status, count(*) FROM llm_jobs GROUP BY status;
SELECT 'llm_jobs updated since start by hour', substr(updated_at,1,13), count(*) FROM llm_jobs WHERE updated_at >= '2026-12-01 10:49:00' GROUP BY 2;
