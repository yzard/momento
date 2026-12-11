.timer on
.print == llm_result_receipts
EXPLAIN QUERY PLAN SELECT 1 FROM llm_result_receipts WHERE media_id = 17799;
SELECT count(*) FROM llm_result_receipts WHERE media_id = 17799;
.print == media_similarity_edges left
EXPLAIN QUERY PLAN SELECT 1 FROM media_similarity_edges WHERE left_media_id = 17799;
SELECT count(*) FROM media_similarity_edges WHERE left_media_id = 17799;
.print == media_similarity_edges right
EXPLAIN QUERY PLAN SELECT 1 FROM media_similarity_edges WHERE right_media_id = 17799;
SELECT count(*) FROM media_similarity_edges;
.print == media_similarity_labels
EXPLAIN QUERY PLAN SELECT 1 FROM media_similarity_labels WHERE media_id = 17799;
SELECT count(*) FROM media_similarity_labels;
.print == media_similarity_clusters
EXPLAIN QUERY PLAN SELECT 1 FROM media_similarity_clusters WHERE representative_media_id = 17799;
SELECT count(*) FROM media_similarity_clusters;
.print == album_media
EXPLAIN QUERY PLAN SELECT 1 FROM album_media WHERE media_id = 17799;
.print == share_links
EXPLAIN QUERY PLAN SELECT 1 FROM share_links WHERE media_id = 17799;
.print == backup_assets
EXPLAIN QUERY PLAN SELECT 1 FROM backup_assets WHERE media_id = 17799;
SELECT count(*) FROM backup_assets;
.print == media_metadata_jobs
EXPLAIN QUERY PLAN SELECT 1 FROM media_metadata_jobs WHERE media_id = 17799;
SELECT count(*) FROM media_metadata_jobs;
.print == others
EXPLAIN QUERY PLAN SELECT 1 FROM media_metadata WHERE media_id = 17799;
EXPLAIN QUERY PLAN SELECT 1 FROM media_aesthetics WHERE media_id = 17799;
EXPLAIN QUERY PLAN SELECT 1 FROM media_document_classifications WHERE media_id = 17799;
EXPLAIN QUERY PLAN SELECT 1 FROM media_screenshot_classifications WHERE media_id = 17799;
EXPLAIN QUERY PLAN SELECT 1 FROM media_face_detection_results WHERE media_id = 17799;
EXPLAIN QUERY PLAN SELECT 1 FROM media_similarity_dirty WHERE media_id = 17799;
EXPLAIN QUERY PLAN SELECT 1 FROM media_similarity_finalization_dirty WHERE media_id = 17799;
EXPLAIN QUERY PLAN SELECT 1 FROM media_similarity_index WHERE media_id = 17799;
.print == llm_result_staging attempt
EXPLAIN QUERY PLAN SELECT 1 FROM llm_result_staging WHERE job_id='x' AND attempt = 1;
SELECT count(*) FROM llm_result_staging;
