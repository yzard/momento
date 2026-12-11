.print == album_access.album_id -> albums (CASCADE)
EXPLAIN QUERY PLAN SELECT 1 FROM "album_access" WHERE "album_id" = 1;
SELECT "album_access rows", count(*) FROM "album_access";
.print == album_media.album_id -> albums (CASCADE)
EXPLAIN QUERY PLAN SELECT 1 FROM "album_media" WHERE "album_id" = 1;
SELECT "album_media rows", count(*) FROM "album_media";
.print == share_links.album_id -> albums (CASCADE)
EXPLAIN QUERY PLAN SELECT 1 FROM "share_links" WHERE "album_id" = 1;
SELECT "share_links rows", count(*) FROM "share_links";
.print == backup_asset_manifests.asset_id -> backup_assets (CASCADE)
EXPLAIN QUERY PLAN SELECT 1 FROM "backup_asset_manifests" WHERE "asset_id" = 1;
SELECT "backup_asset_manifests rows", count(*) FROM "backup_asset_manifests";
.print == backup_upload_sessions.asset_id -> backup_assets (CASCADE)
EXPLAIN QUERY PLAN SELECT 1 FROM "backup_upload_sessions" WHERE "asset_id" = 1;
SELECT "backup_upload_sessions rows", count(*) FROM "backup_upload_sessions";
.print == backup_assets.user_id -> backup_devices (CASCADE)
EXPLAIN QUERY PLAN SELECT 1 FROM "backup_assets" WHERE "user_id" = 1;
SELECT "backup_assets rows", count(*) FROM "backup_assets";
.print == llm_result_receipts.sqlite_reservation_id -> data_dir_space_reservations (RESTRICT)
EXPLAIN QUERY PLAN SELECT 1 FROM "llm_result_receipts" WHERE "sqlite_reservation_id" = 1;
SELECT "llm_result_receipts rows", count(*) FROM "llm_result_receipts";
.print == directory_copy_cursors.group_id -> directory_copy_constructions (CASCADE)
EXPLAIN QUERY PLAN SELECT 1 FROM "directory_copy_cursors" WHERE "group_id" = 1;
SELECT "directory_copy_cursors rows", count(*) FROM "directory_copy_cursors";
.print == face_group_finalization_faces.generation_id -> face_group_generations (CASCADE)
EXPLAIN QUERY PLAN SELECT 1 FROM "face_group_finalization_faces" WHERE "generation_id" = 1;
SELECT "face_group_finalization_faces rows", count(*) FROM "face_group_finalization_faces";
.print == face_group_finalization_groups.generation_id -> face_group_generations (CASCADE)
EXPLAIN QUERY PLAN SELECT 1 FROM "face_group_finalization_groups" WHERE "generation_id" = 1;
SELECT "face_group_finalization_groups rows", count(*) FROM "face_group_finalization_groups";
.print == face_group_finalization_manual_anchors.generation_id -> face_group_generations (CASCADE)
EXPLAIN QUERY PLAN SELECT 1 FROM "face_group_finalization_manual_anchors" WHERE "generation_id" = 1;
SELECT "face_group_finalization_manual_anchors rows", count(*) FROM "face_group_finalization_manual_anchors";
.print == face_group_finalizations.generation_id -> face_group_generations (CASCADE)
EXPLAIN QUERY PLAN SELECT 1 FROM "face_group_finalizations" WHERE "generation_id" = 1;
SELECT "face_group_finalizations rows", count(*) FROM "face_group_finalizations";
.print == face_group_generation_state.active_generation_id -> face_group_generations (NO ACTION)
EXPLAIN QUERY PLAN SELECT 1 FROM "face_group_generation_state" WHERE "active_generation_id" = 1;
SELECT "face_group_generation_state rows", count(*) FROM "face_group_generation_state";
.print == face_group_members.automatic_generation_id -> face_group_generations (CASCADE)
EXPLAIN QUERY PLAN SELECT 1 FROM "face_group_members" WHERE "automatic_generation_id" = 1;
SELECT "face_group_members rows", count(*) FROM "face_group_members";
.print == face_group_representatives.generation_id -> face_group_generations (CASCADE)
EXPLAIN QUERY PLAN SELECT 1 FROM "face_group_representatives" WHERE "generation_id" = 1;
SELECT "face_group_representatives rows", count(*) FROM "face_group_representatives";
.print == face_groups.automatic_generation_id -> face_group_generations (CASCADE)
EXPLAIN QUERY PLAN SELECT 1 FROM "face_groups" WHERE "automatic_generation_id" = 1;
SELECT "face_groups rows", count(*) FROM "face_groups";
.print == face_group_finalizations.run_id -> face_grouping_runs (CASCADE)
EXPLAIN QUERY PLAN SELECT 1 FROM "face_group_finalizations" WHERE "run_id" = 1;
SELECT "face_group_finalizations rows", count(*) FROM "face_group_finalizations";
.print == face_group_generations.run_id -> face_grouping_runs (CASCADE)
EXPLAIN QUERY PLAN SELECT 1 FROM "face_group_generations" WHERE "run_id" = 1;
SELECT "face_group_generations rows", count(*) FROM "face_group_generations";
.print == llm_jobs.face_grouping_run_id -> face_grouping_runs (CASCADE)
EXPLAIN QUERY PLAN SELECT 1 FROM "llm_jobs" WHERE "face_grouping_run_id" = 1;
SELECT "llm_jobs rows", count(*) FROM "llm_jobs";
.print == face_group_finalization_groups.face_group_id -> face_groups (CASCADE)
EXPLAIN QUERY PLAN SELECT 1 FROM "face_group_finalization_groups" WHERE "face_group_id" = 1;
SELECT "face_group_finalization_groups rows", count(*) FROM "face_group_finalization_groups";
.print == face_group_finalization_manual_anchors.face_group_id -> face_groups (CASCADE)
EXPLAIN QUERY PLAN SELECT 1 FROM "face_group_finalization_manual_anchors" WHERE "face_group_id" = 1;
SELECT "face_group_finalization_manual_anchors rows", count(*) FROM "face_group_finalization_manual_anchors";
.print == face_group_members.face_group_id -> face_groups (CASCADE)
EXPLAIN QUERY PLAN SELECT 1 FROM "face_group_members" WHERE "face_group_id" = 1;
SELECT "face_group_members rows", count(*) FROM "face_group_members";
.print == face_group_representatives.face_group_id -> face_groups (CASCADE)
EXPLAIN QUERY PLAN SELECT 1 FROM "face_group_representatives" WHERE "face_group_id" = 1;
SELECT "face_group_representatives rows", count(*) FROM "face_group_representatives";
.print == data_dir_space_reservations.journal_group_id -> file_operation_groups (CASCADE)
EXPLAIN QUERY PLAN SELECT 1 FROM "data_dir_space_reservations" WHERE "journal_group_id" = 1;
SELECT "data_dir_space_reservations rows", count(*) FROM "data_dir_space_reservations";
.print == directory_copy_constructions.group_id -> file_operation_groups (CASCADE)
EXPLAIN QUERY PLAN SELECT 1 FROM "directory_copy_constructions" WHERE "group_id" = 1;
SELECT "directory_copy_constructions rows", count(*) FROM "directory_copy_constructions";
.print == file_operation_entries.group_id -> file_operation_groups (CASCADE)
EXPLAIN QUERY PLAN SELECT 1 FROM "file_operation_entries" WHERE "group_id" = 1;
SELECT "file_operation_entries rows", count(*) FROM "file_operation_entries";
.print == file_operation_path_claims.group_id -> file_operation_groups (CASCADE)
EXPLAIN QUERY PLAN SELECT 1 FROM "file_operation_path_claims" WHERE "group_id" = 1;
SELECT "file_operation_path_claims rows", count(*) FROM "file_operation_path_claims";
.print == file_operation_retry_requests.group_id -> file_operation_groups (CASCADE)
EXPLAIN QUERY PLAN SELECT 1 FROM "file_operation_retry_requests" WHERE "group_id" = 1;
SELECT "file_operation_retry_requests rows", count(*) FROM "file_operation_retry_requests";
.print == llm_result_receipts.journal_group_id -> file_operation_groups (RESTRICT)
EXPLAIN QUERY PLAN SELECT 1 FROM "llm_result_receipts" WHERE "journal_group_id" = 1;
SELECT "llm_result_receipts rows", count(*) FROM "llm_result_receipts";
.print == metadata_clean_operations.cleanup_group_id -> file_operation_groups (RESTRICT)
EXPLAIN QUERY PLAN SELECT 1 FROM "metadata_clean_operations" WHERE "cleanup_group_id" = 1;
SELECT "metadata_clean_operations rows", count(*) FROM "metadata_clean_operations";
.print == import_job_errors.import_job_id -> import_jobs (CASCADE)
EXPLAIN QUERY PLAN SELECT 1 FROM "import_job_errors" WHERE "import_job_id" = 1;
SELECT "import_job_errors rows", count(*) FROM "import_job_errors";
.print == llm_job_inputs.job_id -> llm_jobs (CASCADE)
EXPLAIN QUERY PLAN SELECT 1 FROM "llm_job_inputs" WHERE "job_id" = 1;
SELECT "llm_job_inputs rows", count(*) FROM "llm_job_inputs";
.print == llm_result_receipts.job_id -> llm_jobs (CASCADE)
EXPLAIN QUERY PLAN SELECT 1 FROM "llm_result_receipts" WHERE "job_id" = 1;
SELECT "llm_result_receipts rows", count(*) FROM "llm_result_receipts";
.print == llm_result_staging.job_id -> llm_result_receipts (CASCADE)
EXPLAIN QUERY PLAN SELECT 1 FROM "llm_result_staging" WHERE "job_id" = 1;
SELECT "llm_result_staging rows", count(*) FROM "llm_result_staging";
.print == llm_result_staging.job_id -> llm_result_receipts (CASCADE)
EXPLAIN QUERY PLAN SELECT 1 FROM "llm_result_staging" WHERE "job_id" = 1;
SELECT "llm_result_staging rows", count(*) FROM "llm_result_staging";
.print == album_media.media_id -> media (CASCADE)
EXPLAIN QUERY PLAN SELECT 1 FROM "album_media" WHERE "media_id" = 1;
SELECT "album_media rows", count(*) FROM "album_media";
.print == albums.cover_media_id -> media (SET NULL)
EXPLAIN QUERY PLAN SELECT 1 FROM "albums" WHERE "cover_media_id" = 1;
SELECT "albums rows", count(*) FROM "albums";
.print == backup_assets.media_id -> media (SET NULL)
EXPLAIN QUERY PLAN SELECT 1 FROM "backup_assets" WHERE "media_id" = 1;
SELECT "backup_assets rows", count(*) FROM "backup_assets";
.print == llm_jobs.media_id -> media (CASCADE)
EXPLAIN QUERY PLAN SELECT 1 FROM "llm_jobs" WHERE "media_id" = 1;
SELECT "llm_jobs rows", count(*) FROM "llm_jobs";
.print == llm_result_receipts.media_id -> media (CASCADE)
EXPLAIN QUERY PLAN SELECT 1 FROM "llm_result_receipts" WHERE "media_id" = 1;
SELECT "llm_result_receipts rows", count(*) FROM "llm_result_receipts";
.print == media_access.media_id -> media (CASCADE)
EXPLAIN QUERY PLAN SELECT 1 FROM "media_access" WHERE "media_id" = 1;
SELECT "media_access rows", count(*) FROM "media_access";
.print == media_aesthetic_inputs.media_id -> media (CASCADE)
EXPLAIN QUERY PLAN SELECT 1 FROM "media_aesthetic_inputs" WHERE "media_id" = 1;
SELECT "media_aesthetic_inputs rows", count(*) FROM "media_aesthetic_inputs";
.print == media_aesthetics.media_id -> media (CASCADE)
EXPLAIN QUERY PLAN SELECT 1 FROM "media_aesthetics" WHERE "media_id" = 1;
SELECT "media_aesthetics rows", count(*) FROM "media_aesthetics";
.print == media_ai_inputs.media_id -> media (CASCADE)
EXPLAIN QUERY PLAN SELECT 1 FROM "media_ai_inputs" WHERE "media_id" = 1;
SELECT "media_ai_inputs rows", count(*) FROM "media_ai_inputs";
.print == media_document_classification_inputs.media_id -> media (CASCADE)
EXPLAIN QUERY PLAN SELECT 1 FROM "media_document_classification_inputs" WHERE "media_id" = 1;
SELECT "media_document_classification_inputs rows", count(*) FROM "media_document_classification_inputs";
.print == media_document_classifications.media_id -> media (CASCADE)
EXPLAIN QUERY PLAN SELECT 1 FROM "media_document_classifications" WHERE "media_id" = 1;
SELECT "media_document_classifications rows", count(*) FROM "media_document_classifications";
.print == media_face_detection_results.media_id -> media (CASCADE)
EXPLAIN QUERY PLAN SELECT 1 FROM "media_face_detection_results" WHERE "media_id" = 1;
SELECT "media_face_detection_results rows", count(*) FROM "media_face_detection_results";
.print == media_faces.media_id -> media (CASCADE)
EXPLAIN QUERY PLAN SELECT 1 FROM "media_faces" WHERE "media_id" = 1;
SELECT "media_faces rows", count(*) FROM "media_faces";
.print == media_metadata.media_id -> media (CASCADE)
EXPLAIN QUERY PLAN SELECT 1 FROM "media_metadata" WHERE "media_id" = 1;
SELECT "media_metadata rows", count(*) FROM "media_metadata";
.print == media_metadata_jobs.media_id -> media (CASCADE)
EXPLAIN QUERY PLAN SELECT 1 FROM "media_metadata_jobs" WHERE "media_id" = 1;
SELECT "media_metadata_jobs rows", count(*) FROM "media_metadata_jobs";
.print == media_metadata_sources.media_id -> media (CASCADE)
EXPLAIN QUERY PLAN SELECT 1 FROM "media_metadata_sources" WHERE "media_id" = 1;
SELECT "media_metadata_sources rows", count(*) FROM "media_metadata_sources";
.print == media_screenshot_classification_inputs.media_id -> media (CASCADE)
EXPLAIN QUERY PLAN SELECT 1 FROM "media_screenshot_classification_inputs" WHERE "media_id" = 1;
SELECT "media_screenshot_classification_inputs rows", count(*) FROM "media_screenshot_classification_inputs";
.print == media_screenshot_classifications.media_id -> media (CASCADE)
EXPLAIN QUERY PLAN SELECT 1 FROM "media_screenshot_classifications" WHERE "media_id" = 1;
SELECT "media_screenshot_classifications rows", count(*) FROM "media_screenshot_classifications";
.print == media_similarity_cluster_members.media_id -> media (CASCADE)
EXPLAIN QUERY PLAN SELECT 1 FROM "media_similarity_cluster_members" WHERE "media_id" = 1;
SELECT "media_similarity_cluster_members rows", count(*) FROM "media_similarity_cluster_members";
.print == media_similarity_clusters.representative_media_id -> media (CASCADE)
EXPLAIN QUERY PLAN SELECT 1 FROM "media_similarity_clusters" WHERE "representative_media_id" = 1;
SELECT "media_similarity_clusters rows", count(*) FROM "media_similarity_clusters";
.print == media_similarity_dirty.media_id -> media (CASCADE)
EXPLAIN QUERY PLAN SELECT 1 FROM "media_similarity_dirty" WHERE "media_id" = 1;
SELECT "media_similarity_dirty rows", count(*) FROM "media_similarity_dirty";
.print == media_similarity_edges.right_media_id -> media (CASCADE)
EXPLAIN QUERY PLAN SELECT 1 FROM "media_similarity_edges" WHERE "right_media_id" = 1;
SELECT "media_similarity_edges rows", count(*) FROM "media_similarity_edges";
.print == media_similarity_edges.left_media_id -> media (CASCADE)
EXPLAIN QUERY PLAN SELECT 1 FROM "media_similarity_edges" WHERE "left_media_id" = 1;
SELECT "media_similarity_edges rows", count(*) FROM "media_similarity_edges";
.print == media_similarity_finalization_dirty.media_id -> media (CASCADE)
EXPLAIN QUERY PLAN SELECT 1 FROM "media_similarity_finalization_dirty" WHERE "media_id" = 1;
SELECT "media_similarity_finalization_dirty rows", count(*) FROM "media_similarity_finalization_dirty";
.print == media_similarity_hash_bands.media_id -> media (CASCADE)
EXPLAIN QUERY PLAN SELECT 1 FROM "media_similarity_hash_bands" WHERE "media_id" = 1;
SELECT "media_similarity_hash_bands rows", count(*) FROM "media_similarity_hash_bands";
.print == media_similarity_index.media_id -> media (CASCADE)
EXPLAIN QUERY PLAN SELECT 1 FROM "media_similarity_index" WHERE "media_id" = 1;
SELECT "media_similarity_index rows", count(*) FROM "media_similarity_index";
.print == media_similarity_labels.media_id -> media (CASCADE)
EXPLAIN QUERY PLAN SELECT 1 FROM "media_similarity_labels" WHERE "media_id" = 1;
SELECT "media_similarity_labels rows", count(*) FROM "media_similarity_labels";
.print == media_text.media_id -> media (CASCADE)
EXPLAIN QUERY PLAN SELECT 1 FROM "media_text" WHERE "media_id" = 1;
SELECT "media_text rows", count(*) FROM "media_text";
.print == media_text_inputs.media_id -> media (CASCADE)
EXPLAIN QUERY PLAN SELECT 1 FROM "media_text_inputs" WHERE "media_id" = 1;
SELECT "media_text_inputs rows", count(*) FROM "media_text_inputs";
.print == share_links.media_id -> media (CASCADE)
EXPLAIN QUERY PLAN SELECT 1 FROM "share_links" WHERE "media_id" = 1;
SELECT "share_links rows", count(*) FROM "share_links";
.print == face_group_finalization_faces.face_id -> media_faces (CASCADE)
EXPLAIN QUERY PLAN SELECT 1 FROM "face_group_finalization_faces" WHERE "face_id" = 1;
SELECT "face_group_finalization_faces rows", count(*) FROM "face_group_finalization_faces";
.print == face_group_finalization_groups.representative_face_id -> media_faces (SET NULL)
EXPLAIN QUERY PLAN SELECT 1 FROM "face_group_finalization_groups" WHERE "representative_face_id" = 1;
SELECT "face_group_finalization_groups rows", count(*) FROM "face_group_finalization_groups";
.print == face_group_finalization_manual_anchors.face_id -> media_faces (CASCADE)
EXPLAIN QUERY PLAN SELECT 1 FROM "face_group_finalization_manual_anchors" WHERE "face_id" = 1;
SELECT "face_group_finalization_manual_anchors rows", count(*) FROM "face_group_finalization_manual_anchors";
.print == face_group_members.face_id -> media_faces (CASCADE)
EXPLAIN QUERY PLAN SELECT 1 FROM "face_group_members" WHERE "face_id" = 1;
SELECT "face_group_members rows", count(*) FROM "face_group_members";
.print == face_group_representatives.face_id -> media_faces (CASCADE)
EXPLAIN QUERY PLAN SELECT 1 FROM "face_group_representatives" WHERE "face_id" = 1;
SELECT "face_group_representatives rows", count(*) FROM "face_group_representatives";
.print == face_groups.representative_face_id -> media_faces (SET NULL)
EXPLAIN QUERY PLAN SELECT 1 FROM "face_groups" WHERE "representative_face_id" = 1;
SELECT "face_groups rows", count(*) FROM "face_groups";
.print == media_similarity_cluster_members.cluster_id -> media_similarity_clusters (CASCADE)
EXPLAIN QUERY PLAN SELECT 1 FROM "media_similarity_cluster_members" WHERE "cluster_id" = 1;
SELECT "media_similarity_cluster_members rows", count(*) FROM "media_similarity_cluster_members";
.print == media_similarity_clusters.generation_id -> media_similarity_generations (CASCADE)
EXPLAIN QUERY PLAN SELECT 1 FROM "media_similarity_clusters" WHERE "generation_id" = 1;
SELECT "media_similarity_clusters rows", count(*) FROM "media_similarity_clusters";
.print == media_similarity_finalizations.generation_id -> media_similarity_generations (CASCADE)
EXPLAIN QUERY PLAN SELECT 1 FROM "media_similarity_finalizations" WHERE "generation_id" = 1;
SELECT "media_similarity_finalizations rows", count(*) FROM "media_similarity_finalizations";
.print == media_similarity_generation_state.active_generation_id -> media_similarity_generations (NO ACTION)
EXPLAIN QUERY PLAN SELECT 1 FROM "media_similarity_generation_state" WHERE "active_generation_id" = 1;
SELECT "media_similarity_generation_state rows", count(*) FROM "media_similarity_generation_state";
.print == media_similarity_finalizations.source_media_id -> media_similarity_index (SET NULL)
EXPLAIN QUERY PLAN SELECT 1 FROM "media_similarity_finalizations" WHERE "source_media_id" = 1;
SELECT "media_similarity_finalizations rows", count(*) FROM "media_similarity_finalizations";
.print == llm_jobs.deduplicate_run_id -> media_similarity_runs (CASCADE)
EXPLAIN QUERY PLAN SELECT 1 FROM "llm_jobs" WHERE "deduplicate_run_id" = 1;
SELECT "llm_jobs rows", count(*) FROM "llm_jobs";
.print == media_similarity_edges.run_id -> media_similarity_runs (CASCADE)
EXPLAIN QUERY PLAN SELECT 1 FROM "media_similarity_edges" WHERE "run_id" = 1;
SELECT "media_similarity_edges rows", count(*) FROM "media_similarity_edges";
.print == media_similarity_finalization_dirty.run_id -> media_similarity_runs (CASCADE)
EXPLAIN QUERY PLAN SELECT 1 FROM "media_similarity_finalization_dirty" WHERE "run_id" = 1;
SELECT "media_similarity_finalization_dirty rows", count(*) FROM "media_similarity_finalization_dirty";
.print == media_similarity_finalizations.run_id -> media_similarity_runs (CASCADE)
EXPLAIN QUERY PLAN SELECT 1 FROM "media_similarity_finalizations" WHERE "run_id" = 1;
SELECT "media_similarity_finalizations rows", count(*) FROM "media_similarity_finalizations";
.print == media_similarity_generations.run_id -> media_similarity_runs (SET NULL)
EXPLAIN QUERY PLAN SELECT 1 FROM "media_similarity_generations" WHERE "run_id" = 1;
SELECT "media_similarity_generations rows", count(*) FROM "media_similarity_generations";
.print == media_similarity_labels.run_id -> media_similarity_runs (CASCADE)
EXPLAIN QUERY PLAN SELECT 1 FROM "media_similarity_labels" WHERE "run_id" = 1;
SELECT "media_similarity_labels rows", count(*) FROM "media_similarity_labels";
.print == album_access.user_id -> users (CASCADE)
EXPLAIN QUERY PLAN SELECT 1 FROM "album_access" WHERE "user_id" = 1;
SELECT "album_access rows", count(*) FROM "album_access";
.print == albums.user_id -> users (CASCADE)
EXPLAIN QUERY PLAN SELECT 1 FROM "albums" WHERE "user_id" = 1;
SELECT "albums rows", count(*) FROM "albums";
.print == backup_devices.user_id -> users (CASCADE)
EXPLAIN QUERY PLAN SELECT 1 FROM "backup_devices" WHERE "user_id" = 1;
SELECT "backup_devices rows", count(*) FROM "backup_devices";
.print == backup_upload_sessions.user_id -> users (CASCADE)
EXPLAIN QUERY PLAN SELECT 1 FROM "backup_upload_sessions" WHERE "user_id" = 1;
SELECT "backup_upload_sessions rows", count(*) FROM "backup_upload_sessions";
.print == media_access.user_id -> users (CASCADE)
EXPLAIN QUERY PLAN SELECT 1 FROM "media_access" WHERE "user_id" = 1;
SELECT "media_access rows", count(*) FROM "media_access";
.print == refresh_tokens.user_id -> users (CASCADE)
EXPLAIN QUERY PLAN SELECT 1 FROM "refresh_tokens" WHERE "user_id" = 1;
SELECT "refresh_tokens rows", count(*) FROM "refresh_tokens";
.print == share_links.user_id -> users (CASCADE)
EXPLAIN QUERY PLAN SELECT 1 FROM "share_links" WHERE "user_id" = 1;
SELECT "share_links rows", count(*) FROM "share_links";
.print == webdav_ready_files.user_id -> users (CASCADE)
EXPLAIN QUERY PLAN SELECT 1 FROM "webdav_ready_files" WHERE "user_id" = 1;
SELECT "webdav_ready_files rows", count(*) FROM "webdav_ready_files";
