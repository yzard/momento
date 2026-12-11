.timer on
EXPLAIN QUERY PLAN SELECT 1 FROM llm_result_receipts WHERE job_id = 'x';
EXPLAIN QUERY PLAN SELECT 1 FROM llm_job_inputs WHERE job_id = 'x';
SELECT 'llm_job_inputs', count(*) FROM llm_job_inputs;
EXPLAIN QUERY PLAN SELECT 1 FROM llm_jobs WHERE media_id = 1;
SELECT 'media_access ma media of candidates', count(*) FROM media_access WHERE media_id IN (SELECT media_id FROM media_access WHERE deleted_at IS NOT NULL AND deleted_at < strftime('%Y-%m-%dT%H:%M:%S', 'now', '-30 days')) ;
SELECT 'llm_result_receipts table pages', count(*) FROM llm_result_receipts WHERE media_id = -2;
