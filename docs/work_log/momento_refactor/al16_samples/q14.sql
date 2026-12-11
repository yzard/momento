.timer on
EXPLAIN QUERY PLAN UPDATE llm_jobs SET status = 'queued' WHERE deduplicate_run_id = 90 AND task = 'image_clustering' AND status = 'failed' AND last_error = 'missing prepared AI inputs' AND EXISTS (SELECT 1 FROM media_ai_inputs WHERE media_ai_inputs.media_id = llm_jobs.media_id AND media_ai_inputs.task = 'image_clustering');
SELECT count(*) FROM llm_jobs WHERE deduplicate_run_id = 90 AND task = 'image_clustering' AND status = 'failed' AND last_error = 'missing prepared AI inputs' AND EXISTS (SELECT 1 FROM media_ai_inputs WHERE media_ai_inputs.media_id = llm_jobs.media_id AND media_ai_inputs.task = 'image_clustering');
EXPLAIN QUERY PLAN SELECT llm_jobs.id FROM llm_jobs JOIN media_ai_inputs ON media_ai_inputs.media_id = llm_jobs.media_id AND media_ai_inputs.task = llm_jobs.task WHERE llm_jobs.status = 'queued';
SELECT count(*) FROM llm_jobs JOIN media_ai_inputs ON media_ai_inputs.media_id = llm_jobs.media_id AND media_ai_inputs.task = llm_jobs.task WHERE llm_jobs.status = 'queued';
EXPLAIN QUERY PLAN SELECT COUNT(*) FROM llm_jobs WHERE deduplicate_run_id = 90 AND status IN ('queued', 'submitting', 'submitted');
SELECT COUNT(*) FROM llm_jobs WHERE deduplicate_run_id = 90 AND status IN ('queued', 'submitting', 'submitted');
SELECT 'run90 jobs', count(*) FROM llm_jobs WHERE deduplicate_run_id = 90;
SELECT 'similarity_index', count(*) FROM media_similarity_index;
SELECT 'hash_bands', count(*) FROM media_similarity_hash_bands;
