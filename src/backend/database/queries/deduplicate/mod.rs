pub const COUNT_ENSEMBLED_MEDIA: &str =
    "SELECT COUNT(*) FROM media_similarity_index WHERE processing_status = 1";
pub const COUNT_INDEXES_FROM_OTHER_MODEL: &str =
    "SELECT COUNT(*) FROM media_similarity_index WHERE processing_status = 1 AND model_version != ?";
pub const DELETE_HASH_BANDS_FROM_OTHER_MODEL: &str = "DELETE FROM media_similarity_hash_bands WHERE media_id IN (SELECT media_id FROM media_similarity_index WHERE processing_status = 1 AND model_version != ?)";
pub const DELETE_INDEXES_FROM_OTHER_MODEL: &str =
    "DELETE FROM media_similarity_index WHERE processing_status = 1 AND model_version != ?";
pub const RECOVER_SUBMITTING_JOBS: &str = "UPDATE llm_jobs SET status = 'queued', state_version = state_version + 1, claimed_at = NULL, updated_at = datetime('now') WHERE task = 'image_clustering' AND status = 'submitting'";
pub const CANCEL_SUBMITTED_JOBS: &str = "UPDATE llm_jobs SET status = 'cancelled', state_version = state_version + 1, completed_at = datetime('now'), updated_at = datetime('now') WHERE task = 'image_clustering' AND status = 'submitted'";
pub const FAIL_INTERRUPTED_RUNS: &str = "UPDATE media_similarity_runs SET status = 'failed', completed_at = datetime('now'), error = 'deduplicate inference was interrupted during restart' WHERE status = 'running' AND EXISTS (SELECT 1 FROM llm_jobs WHERE llm_jobs.deduplicate_run_id = media_similarity_runs.id AND llm_jobs.status = 'cancelled')";
pub const REQUEUE_MISSING_INPUT_JOBS: &str = "UPDATE llm_jobs SET status = 'queued', state_version = state_version + 1, last_error = NULL, claimed_at = NULL, completed_at = NULL, available_at = datetime('now'), updated_at = datetime('now') WHERE deduplicate_run_id = ? AND task = 'image_clustering' AND status = 'failed' AND last_error = 'missing prepared AI inputs' AND EXISTS (SELECT 1 FROM media_ai_inputs WHERE media_ai_inputs.media_id = llm_jobs.media_id AND media_ai_inputs.task = 'image_clustering')";
pub const SELECT_ACTIVE_RUNS: &str =
    "SELECT id, status FROM media_similarity_runs WHERE status IN ('running', 'cancelling')";
pub const CANCEL_UNSUBMITTED_JOBS: &str = "UPDATE llm_jobs SET status = 'cancelled', state_version = state_version + 1, completed_at = datetime('now'), updated_at = datetime('now') WHERE deduplicate_run_id = ? AND status IN ('queued', 'submitting')";
pub const MARK_RUN_CANCELLED: &str = "UPDATE media_similarity_runs SET status = 'cancelled', completed_at = datetime('now') WHERE id = ?";
pub const COUNT_PENDING_JOBS: &str = "SELECT COUNT(*) FROM llm_jobs WHERE deduplicate_run_id = ? AND status IN ('queued', 'submitting', 'submitted')";
pub const COUNT_FAILED_JOBS: &str =
    "SELECT COUNT(*) FROM llm_jobs WHERE deduplicate_run_id = ? AND status = 'failed'";
pub const INTERRUPT_RUNNING: &str = r#"
UPDATE media_similarity_runs
   SET status = 'interrupted'
     , completed_at = datetime('now')
     , error = 'momento-api restarted while the scan was running'
 WHERE status IN ('running', 'cancelling')
"#;

pub const INSERT_RUN: &str = r#"
INSERT INTO media_similarity_runs (
    trigger
  , status
  , scheduled_for
) VALUES (?, 'running', ?)
"#;

pub const SELECT_LATEST_RUN: &str = r#"
SELECT id
     , trigger
     , status
     , scheduled_for
     , started_at
     , completed_at
     , indexed_media
     , processed_media
     , candidate_comparisons
     , clusters_created
     , error
  FROM media_similarity_runs
 ORDER BY id DESC
 LIMIT 1
"#;

pub const SELECT_LAST_SCHEDULED_FOR: &str = r#"
SELECT COALESCE(scheduled_for, started_at)
  FROM media_similarity_runs
 WHERE status = 'completed'
 ORDER BY id DESC
 LIMIT 1
"#;

pub const SELECT_LATEST_RUN_STATUS: &str = r#"
SELECT status
  FROM media_similarity_runs
 ORDER BY id DESC
 LIMIT 1
"#;

pub const REQUEST_CANCEL: &str = r#"
UPDATE media_similarity_runs
   SET status = 'cancelling'
 WHERE id = ?
   AND status = 'running'
"#;

pub const SELECT_RUN_ACCEPTS_JOBS: &str = r#"
SELECT status = 'running'
   AND NOT EXISTS (SELECT 1 FROM media_similarity_finalizations WHERE run_id = ?1)
  FROM media_similarity_runs
 WHERE id = ?1
"#;

pub const LOCK_RUN_FOR_REPLACEMENT: &str = r#"
UPDATE media_similarity_runs
   SET status = status
 WHERE id = ?
   AND status = 'running'
"#;

pub const COMPLETE_RUN: &str = r#"
UPDATE media_similarity_runs
   SET status = ?
     , completed_at = datetime('now')
     , error = ?
 WHERE id = ?
"#;

pub const UPDATE_RUN_PROGRESS: &str = r#"
UPDATE media_similarity_runs
   SET indexed_media = indexed_media + ?
     , processed_media = processed_media + ?
     , candidate_comparisons = candidate_comparisons + ?
     , clusters_created = clusters_created + ?
 WHERE id = ?
"#;

pub const SELECT_INDEX_PAGE: &str = r#"
SELECT media.id
     , media.file_path
     , media.media_type
     , media.content_hash
     , media_metadata.date_taken
  FROM media
   LEFT JOIN media_metadata ON media_metadata.media_id = media.id
   LEFT JOIN media_similarity_index ON media_similarity_index.media_id = media.id
 WHERE media.id > ?
   AND media.content_hash IS NOT NULL
   AND media_similarity_index.media_id IS NULL
 ORDER BY media.id
 LIMIT ?
"#;

pub const UPSERT_FAILED_INDEX: &str = r#"
INSERT INTO media_similarity_index (
    media_id
  , content_hash
  , model_version
  , preprocessing_version
  , embedding
  , perceptual_hash
  , indexed_at
  , processing_status
  , processing_error
) VALUES (?, ?, 'unavailable', 'unavailable', X'', -1, datetime('now'), -1, ?)
ON CONFLICT(media_id) DO UPDATE SET
    content_hash = excluded.content_hash
  , model_version = excluded.model_version
  , preprocessing_version = excluded.preprocessing_version
  , embedding = excluded.embedding
  , perceptual_hash = excluded.perceptual_hash
  , capture_time_seconds = NULL
  , indexed_at = excluded.indexed_at
  , processing_status = excluded.processing_status
  , processing_error = excluded.processing_error
"#;

pub const UPSERT_INDEX: &str = r#"
INSERT INTO media_similarity_index (
    media_id
  , content_hash
  , model_version
  , preprocessing_version
  , embedding
  , perceptual_hash
  , capture_time_seconds
  , indexed_at
  , processing_status
  , processing_error
) VALUES (?, ?, ?, ?, ?, ?, ?, datetime('now'), 1, NULL)
ON CONFLICT(media_id) DO UPDATE SET
    content_hash = excluded.content_hash
  , model_version = excluded.model_version
  , preprocessing_version = excluded.preprocessing_version
  , embedding = excluded.embedding
  , perceptual_hash = excluded.perceptual_hash
  , capture_time_seconds = excluded.capture_time_seconds
  , indexed_at = excluded.indexed_at
  , processing_status = 1
  , processing_error = NULL
"#;

pub const DELETE_BANDS: &str = r#"
DELETE FROM media_similarity_hash_bands
 WHERE media_id = ?
"#;

pub const INSERT_BAND: &str = r#"
INSERT INTO media_similarity_hash_bands (
    media_id
  , band_index
  , band_value
) VALUES (?, ?, ?)
"#;

pub const MARK_DIRTY: &str = r#"
INSERT INTO media_similarity_dirty (media_id, marked_at)
VALUES (?, datetime('now'))
ON CONFLICT(media_id) DO UPDATE SET marked_at = excluded.marked_at
"#;

pub const SELECT_DIRTY_PAGE: &str = r#"
SELECT dirty.media_id
     , similarity_index.embedding
     , similarity_index.perceptual_hash
     , similarity_index.capture_time_seconds
     , media_metadata.date_taken
  FROM media_similarity_dirty AS dirty
  JOIN media_similarity_index AS similarity_index ON similarity_index.media_id = dirty.media_id
  LEFT JOIN media_metadata ON media_metadata.media_id = dirty.media_id
 WHERE dirty.media_id > ?
   AND similarity_index.processing_status = 1
 ORDER BY dirty.media_id
 LIMIT ?
"#;

pub const SELECT_CURRENT_INDEX_BY_MEDIA_ID: &str = r#"
SELECT media_id
     , embedding
     , perceptual_hash
     , capture_time_seconds
  FROM media_similarity_index
 WHERE media_id = ?
   AND processing_status = 1
"#;

pub const UPDATE_CAPTURE_TIME: &str = r#"
UPDATE media_similarity_index
   SET capture_time_seconds = ?
 WHERE media_id = ?
"#;

pub const SELECT_BAND_CANDIDATE_PAGE: &str = r#"
SELECT candidate.media_id
     , candidate.embedding
     , candidate.perceptual_hash
     , candidate.capture_time_seconds
  FROM media_similarity_index AS candidate
 WHERE candidate.media_id IN (
        SELECT candidate_band.media_id
          FROM media_similarity_hash_bands AS source_band
          JOIN media_similarity_hash_bands AS candidate_band
            ON candidate_band.band_index = source_band.band_index
           AND candidate_band.band_value = source_band.band_value
         WHERE source_band.media_id = ?1
           AND candidate_band.media_id < ?1
           AND candidate_band.media_id > ?2
   )
   AND candidate.processing_status = 1
 ORDER BY candidate.media_id
 LIMIT ?3
"#;

// Keep the range lookup on capture time while filtering the media-ID cursor.
pub const SELECT_TIME_CANDIDATE_PAGE: &str = r#"
SELECT media_id
     , embedding
     , perceptual_hash
     , capture_time_seconds
  FROM media_similarity_index
 WHERE capture_time_seconds BETWEEN ? AND ?
   AND +media_id < ?
   AND +media_id > ?
   AND processing_status = 1
 ORDER BY media_id
 LIMIT ?
"#;

pub const SELECT_FINALIZATION_CLEANUP: &str = r#"
SELECT run_id
  FROM media_similarity_finalizations
 WHERE phase = 'cleanup'
 ORDER BY run_id
 LIMIT 1
"#;

pub const SELECT_RETIRED_GENERATION: &str = r#"
SELECT id
  FROM media_similarity_generations
 WHERE status = 'retiring'
UNION ALL
SELECT -1
 WHERE EXISTS (SELECT 1 FROM media_similarity_generation_state WHERE singleton = 1)
   AND EXISTS (SELECT 1 FROM media_similarity_clusters WHERE generation_id IS NULL)
 ORDER BY id
 LIMIT 1
"#;

pub const SELECT_FINALIZATION_STATE: &str = r#"
SELECT generation_id
     , phase
     , source_media_id
     , source_cursor
     , candidate_kind
     , candidate_cursor
     , label_kind
     , label_media_cursor
     , label_edge_left_cursor
     , label_edge_right_cursor
     , label_pass_changed
     , group_kind
     , group_label_cursor
     , group_member_cursor
     , group_cluster_id
     , completion_error
     , dirty_cursor
  FROM media_similarity_finalizations
 WHERE run_id = ?
"#;

pub const SELECT_NEXT_INDEX_ID: &str = r#"
SELECT media_id
  FROM media_similarity_index
 WHERE media_id > ?
   AND processing_status = 1
 ORDER BY media_id
 LIMIT 1
"#;

pub const SELECT_LABEL_INITIALIZATION_PAGE: &str = r#"
SELECT media_id
  FROM media_similarity_index
 WHERE media_id > ?
   AND processing_status = 1
 ORDER BY media_id
 LIMIT ?
"#;

pub const SELECT_EDGE_PAGE: &str = r#"
SELECT left_media_id
     , right_media_id
  FROM media_similarity_edges
 WHERE run_id = ?
   AND kind = ?
   AND (
        left_media_id > ?
     OR (left_media_id = ? AND right_media_id > ?)
   )
 ORDER BY left_media_id
        , right_media_id
 LIMIT ?
"#;

pub const SELECT_NEXT_COMPONENT: &str = r#"
SELECT component_label
  FROM media_similarity_labels
 WHERE run_id = ?
   AND kind = ?
   AND component_label > ?
 GROUP BY component_label
HAVING COUNT(*) >= 2
 ORDER BY component_label
 LIMIT 1
"#;

pub const SELECT_COMPONENT_MEMBER_PAGE: &str = r#"
SELECT similarity_index.media_id
     , similarity_index.embedding
     , similarity_index.perceptual_hash
     , similarity_index.capture_time_seconds
  FROM media_similarity_labels AS labels
  JOIN media_similarity_index AS similarity_index ON similarity_index.media_id = labels.media_id
 WHERE labels.run_id = ?
   AND labels.kind = ?
   AND labels.component_label = ?
   AND labels.media_id > ?
 ORDER BY labels.media_id
 LIMIT ?
"#;

pub const SELECT_COMPONENT_COUNT: &str = r#"
SELECT COUNT(*)
  FROM media_similarity_labels
 WHERE run_id = ?
   AND kind = ?
   AND component_label = ?
"#;

pub const SELECT_NEAR_COMPONENT_LABEL: &str = r#"
SELECT component_label
  FROM media_similarity_labels
 WHERE run_id = ?
   AND kind = 'near_duplicate'
   AND media_id = ?
"#;

pub const COUNT_COMPONENT_MEMBERS_OUTSIDE_NEAR_LABEL: &str = r#"
SELECT COUNT(*)
  FROM media_similarity_labels AS burst_labels
 WHERE burst_labels.run_id = ?
   AND burst_labels.kind = 'burst'
   AND burst_labels.component_label = ?
   AND NOT EXISTS (
        SELECT 1
          FROM media_similarity_labels AS near_labels
         WHERE near_labels.run_id = burst_labels.run_id
           AND near_labels.kind = 'near_duplicate'
           AND near_labels.component_label = ?
           AND near_labels.media_id = burst_labels.media_id
   )
"#;

pub const DELETE_FINALIZATION_EDGES_PAGE: &str = r#"
DELETE FROM media_similarity_edges
 WHERE rowid IN (
    SELECT rowid
      FROM media_similarity_edges
     WHERE run_id = ?
     ORDER BY kind
            , left_media_id
            , right_media_id
     LIMIT ?
 )
"#;

pub const DELETE_FINALIZATION_LABELS_PAGE: &str = r#"
DELETE FROM media_similarity_labels
 WHERE rowid IN (
    SELECT rowid
      FROM media_similarity_labels
     WHERE run_id = ?
     ORDER BY kind
            , media_id
     LIMIT ?
 )
"#;

pub const DELETE_FINALIZATION_DIRTY_PAGE: &str = r#"
DELETE FROM media_similarity_finalization_dirty
 WHERE rowid IN (
    SELECT rowid
      FROM media_similarity_finalization_dirty
     WHERE run_id = ?
     ORDER BY media_id
     LIMIT ?
 )
"#;

pub const CLEAR_FINALIZATION_DIRTY_PAGE: &str = r#"
DELETE FROM media_similarity_dirty
 WHERE (media_id, marked_at) IN (
    SELECT media_id
         , marked_at
      FROM media_similarity_finalization_dirty AS snapshot
     WHERE snapshot.run_id = ?
     ORDER BY snapshot.media_id
     LIMIT ?
 )
"#;

pub const DELETE_RETIRED_MEMBERS_PAGE: &str = r#"
DELETE FROM media_similarity_cluster_members
 WHERE rowid IN (
    SELECT members.rowid
      FROM media_similarity_cluster_members AS members
      JOIN media_similarity_clusters AS clusters ON clusters.id = members.cluster_id
     WHERE COALESCE(clusters.generation_id, -1) = ?
     ORDER BY members.cluster_id
            , members.media_id
     LIMIT ?
 )
"#;

pub const DELETE_RETIRED_CLUSTERS_PAGE: &str = r#"
DELETE FROM media_similarity_clusters
 WHERE id IN (
    SELECT id
      FROM media_similarity_clusters
     WHERE COALESCE(generation_id, -1) = ?
     ORDER BY id
     LIMIT ?
 )
"#;

pub const DELETE_RETIRED_GENERATION: &str = r#"
DELETE FROM media_similarity_generations
 WHERE id = ?
   AND status = 'retiring'
   AND NOT EXISTS (
        SELECT 1
          FROM media_similarity_clusters
         WHERE generation_id = media_similarity_generations.id
   )
"#;

pub const DELETE_FINALIZATION: &str = r#"
DELETE FROM media_similarity_finalizations
 WHERE run_id = ?
   AND phase = 'cleanup'
   AND NOT EXISTS (SELECT 1 FROM media_similarity_edges WHERE run_id = ?)
   AND NOT EXISTS (SELECT 1 FROM media_similarity_labels WHERE run_id = ?)
   AND NOT EXISTS (SELECT 1 FROM media_similarity_finalization_dirty WHERE run_id = ?)
"#;

pub const INSERT_GENERATION: &str = r#"
INSERT INTO media_similarity_generations (
    run_id
  , status
) VALUES (?, 'building')
"#;

pub const INSERT_FINALIZATION_DIRTY: &str = r#"
INSERT INTO media_similarity_finalization_dirty (
    run_id
  , media_id
  , marked_at
) VALUES (?, ?, ?)
"#;

pub const SELECT_FINALIZATION_DIRTY_SOURCE_PAGE: &str = r#"
SELECT media_id
     , marked_at
  FROM media_similarity_dirty
 WHERE media_id > ?
 ORDER BY media_id
 LIMIT ?
"#;

pub const ADVANCE_FINALIZATION_DIRTY_CURSOR: &str = r#"
UPDATE media_similarity_finalizations
   SET dirty_cursor = ?
 WHERE run_id = ?
   AND phase = 'dirty_snapshot'
"#;

pub const FINISH_FINALIZATION_DIRTY_SNAPSHOT: &str = r#"
UPDATE media_similarity_finalizations
   SET phase = 'comparison'
     , source_cursor = 0
 WHERE run_id = ?
   AND phase = 'dirty_snapshot'
"#;

pub const INSERT_FINALIZATION: &str = r#"
INSERT INTO media_similarity_finalizations (
    run_id
  , generation_id
  , phase
  , completion_error
) VALUES (?, ?, 'dirty_snapshot', ?)
"#;

pub const START_COMPARISON_SOURCE: &str = r#"
UPDATE media_similarity_finalizations
   SET source_media_id = ?
     , candidate_kind = 'near_duplicate'
     , candidate_cursor = 0
 WHERE run_id = ?
   AND phase = 'comparison'
   AND source_media_id IS NULL
"#;

pub const FINISH_COMPARISONS: &str = r#"
UPDATE media_similarity_finalizations
   SET phase = 'label_initialization'
     , label_kind = 'near_duplicate'
     , label_media_cursor = 0
 WHERE run_id = ?
   AND phase = 'comparison'
   AND source_media_id IS NULL
"#;

pub const INSERT_EDGE: &str = r#"
INSERT OR REPLACE INTO media_similarity_edges (
    run_id
  , kind
  , left_media_id
  , right_media_id
  , cosine_similarity
  , perceptual_hash_distance
) VALUES (?, ?, ?, ?, ?, ?)
"#;

pub const ADVANCE_COMPARISON_PAGE: &str = r#"
UPDATE media_similarity_finalizations
   SET candidate_cursor = ?
 WHERE run_id = ?
   AND phase = 'comparison'
   AND source_media_id = ?
   AND candidate_kind = ?
   AND candidate_cursor < ?
"#;

pub const ADVANCE_COMPARISON_KIND: &str = r#"
UPDATE media_similarity_finalizations
   SET candidate_kind = 'burst'
     , candidate_cursor = 0
 WHERE run_id = ?
   AND phase = 'comparison'
   AND source_media_id = ?
   AND candidate_kind = 'near_duplicate'
"#;

pub const FINISH_COMPARISON_SOURCE: &str = r#"
UPDATE media_similarity_finalizations
   SET source_cursor = ?
     , source_media_id = NULL
     , candidate_kind = 'near_duplicate'
     , candidate_cursor = 0
 WHERE run_id = ?
   AND phase = 'comparison'
   AND source_media_id = ?
   AND candidate_kind = 'burst'
"#;

pub const INSERT_LABEL: &str = r#"
INSERT OR IGNORE INTO media_similarity_labels (
    run_id
  , kind
  , media_id
  , component_label
) VALUES (?, ?, ?, ?)
"#;

pub const ADVANCE_LABEL_INITIALIZATION: &str = r#"
UPDATE media_similarity_finalizations
   SET label_media_cursor = ?
 WHERE run_id = ?
   AND phase = 'label_initialization'
   AND label_kind = ?
"#;

pub const SWITCH_LABEL_INITIALIZATION_KIND: &str = r#"
UPDATE media_similarity_finalizations
   SET label_kind = 'burst'
     , label_media_cursor = 0
 WHERE run_id = ?
   AND phase = 'label_initialization'
   AND label_kind = 'near_duplicate'
"#;

pub const FINISH_LABEL_INITIALIZATION: &str = r#"
UPDATE media_similarity_finalizations
   SET phase = 'label_propagation'
     , label_kind = 'near_duplicate'
     , label_media_cursor = 0
     , label_edge_left_cursor = 0
     , label_edge_right_cursor = 0
     , label_pass_changed = 0
 WHERE run_id = ?
   AND phase = 'label_initialization'
   AND label_kind = 'burst'
"#;

pub const SELECT_LABEL: &str = r#"
SELECT component_label
  FROM media_similarity_labels
 WHERE run_id = ?
   AND kind = ?
   AND media_id = ?
"#;

pub const LOWER_LABEL: &str = r#"
UPDATE media_similarity_labels
   SET component_label = ?
 WHERE run_id = ?
   AND kind = ?
   AND media_id = ?
   AND component_label > ?
"#;

pub const ADVANCE_LABEL_EDGE_PAGE: &str = r#"
UPDATE media_similarity_finalizations
   SET label_edge_left_cursor = ?
     , label_edge_right_cursor = ?
     , label_pass_changed = CASE WHEN label_pass_changed = 1 OR ? = 1 THEN 1 ELSE 0 END
 WHERE run_id = ?
   AND phase = 'label_propagation'
   AND label_kind = ?
"#;

pub const RESTART_LABEL_PASS: &str = r#"
UPDATE media_similarity_finalizations
   SET label_edge_left_cursor = 0
     , label_edge_right_cursor = 0
     , label_pass_changed = 0
 WHERE run_id = ?
   AND phase = 'label_propagation'
   AND label_kind = ?
   AND label_pass_changed = 1
"#;

pub const SWITCH_LABEL_PROPAGATION_KIND: &str = r#"
UPDATE media_similarity_finalizations
   SET label_kind = 'burst'
     , label_edge_left_cursor = 0
     , label_edge_right_cursor = 0
     , label_pass_changed = 0
 WHERE run_id = ?
   AND phase = 'label_propagation'
   AND label_kind = 'near_duplicate'
   AND label_pass_changed = 0
"#;

pub const FINISH_LABEL_PROPAGATION: &str = r#"
UPDATE media_similarity_finalizations
   SET phase = 'grouping'
     , group_kind = 'near_duplicate'
     , group_label_cursor = 0
     , group_member_cursor = 0
     , group_cluster_id = NULL
 WHERE run_id = ?
   AND phase = 'label_propagation'
   AND label_kind = 'burst'
   AND label_pass_changed = 0
"#;

pub const INSERT_GENERATION_CLUSTER: &str = r#"
INSERT INTO media_similarity_clusters (
    generation_id
  , kind
  , representative_media_id
) VALUES (?, ?, ?)
"#;

pub const START_GROUP: &str = r#"
UPDATE media_similarity_finalizations
   SET group_label_cursor = ?
     , group_cluster_id = ?
     , group_member_cursor = 0
 WHERE run_id = ?
   AND phase = 'grouping'
   AND group_kind = ?
   AND group_label_cursor < ?
   AND group_cluster_id IS NULL
"#;

pub const SKIP_GROUP: &str = r#"
UPDATE media_similarity_finalizations
   SET group_label_cursor = ?
     , group_member_cursor = 0
     , group_cluster_id = NULL
 WHERE run_id = ?
   AND phase = 'grouping'
   AND group_kind = ?
   AND group_cluster_id IS NULL
"#;

pub const INSERT_GENERATION_MEMBER: &str = r#"
INSERT OR REPLACE INTO media_similarity_cluster_members (
    cluster_id
  , media_id
  , cosine_similarity
  , perceptual_hash_distance
) VALUES (?, ?, ?, ?)
"#;

pub const ADVANCE_GROUP_MEMBER_PAGE: &str = r#"
UPDATE media_similarity_finalizations
   SET group_member_cursor = ?
 WHERE run_id = ?
   AND phase = 'grouping'
   AND group_cluster_id = ?
   AND group_kind = ?
"#;

pub const FINISH_GROUP: &str = r#"
UPDATE media_similarity_finalizations
   SET group_label_cursor = ?
     , group_member_cursor = 0
     , group_cluster_id = NULL
 WHERE run_id = ?
   AND phase = 'grouping'
   AND group_cluster_id = ?
   AND group_kind = ?
"#;

pub const SWITCH_GROUP_KIND: &str = r#"
UPDATE media_similarity_finalizations
   SET group_kind = 'burst'
     , group_label_cursor = 0
     , group_member_cursor = 0
     , group_cluster_id = NULL
 WHERE run_id = ?
   AND phase = 'grouping'
   AND group_kind = 'near_duplicate'
"#;

pub const FINISH_GROUPING: &str = r#"
UPDATE media_similarity_finalizations
   SET phase = 'publishing'
 WHERE run_id = ?
   AND phase = 'grouping'
   AND group_kind = 'burst'
   AND group_cluster_id IS NULL
"#;

pub const COUNT_GENERATION_CLUSTERS: &str = r#"
SELECT COUNT(*)
  FROM media_similarity_clusters
 WHERE generation_id = ?
"#;

pub const RETIRE_ACTIVE_GENERATION: &str = r#"
UPDATE media_similarity_generations
   SET status = 'retiring'
 WHERE id = (
    SELECT active_generation_id
      FROM media_similarity_generation_state
     WHERE singleton = 1
 )
   AND id <> ?
"#;

pub const ACTIVATE_GENERATION: &str = r#"
UPDATE media_similarity_generations
   SET status = 'active'
     , published_at = datetime('now')
 WHERE id = ?
   AND status = 'building'
"#;

pub const SWITCH_ACTIVE_GENERATION: &str = r#"
INSERT INTO media_similarity_generation_state (
    singleton
  , active_generation_id
) VALUES (1, ?)
ON CONFLICT(singleton) DO UPDATE
   SET active_generation_id = excluded.active_generation_id
"#;

pub const ENTER_FINALIZATION_CLEANUP: &str = r#"
UPDATE media_similarity_finalizations
   SET phase = 'cleanup'
 WHERE run_id = ?
   AND phase = 'publishing'
"#;

pub const CANCEL_BUILDING_GENERATION: &str = r#"
UPDATE media_similarity_generations
   SET status = 'retiring'
 WHERE id = (
    SELECT generation_id
      FROM media_similarity_finalizations
     WHERE run_id = ?
 )
   AND status = 'building'
"#;

pub const CANCEL_FINALIZATION: &str = r#"
UPDATE media_similarity_finalizations
   SET phase = 'cleanup'
 WHERE run_id = ?
"#;

pub const INSERT_CLUSTER: &str = r#"
INSERT INTO media_similarity_clusters (
    kind
  , representative_media_id
) VALUES (?, ?)
"#;

pub const INSERT_CLUSTER_MEMBER: &str = r#"
INSERT OR IGNORE INTO media_similarity_cluster_members (
    cluster_id
  , media_id
  , cosine_similarity
  , perceptual_hash_distance
) VALUES (?, ?, ?, ?)
"#;

pub const SELECT_VISIBLE_CLUSTER_PAGE: &str = r#"
WITH ordered_visible_members AS (
    SELECT members.cluster_id
         , members.media_id
      FROM media_similarity_cluster_members AS members
      JOIN media_similarity_clusters AS clusters ON clusters.id = members.cluster_id
      LEFT JOIN media_similarity_generation_state AS generation_state
        ON generation_state.singleton = 1
      JOIN media_access ON media_access.media_id = members.media_id
     WHERE media_access.user_id = ?
       AND media_access.deleted_at IS NULL
       AND (
            generation_state.active_generation_id = clusters.generation_id
         OR (generation_state.active_generation_id IS NULL AND clusters.generation_id IS NULL)
       )
     GROUP BY members.cluster_id
            , members.media_id
     ORDER BY members.cluster_id
            , members.media_id
), visible_clusters AS (
    SELECT cluster_id
         , group_concat(media_id, ',') AS media_ids
      FROM ordered_visible_members
     GROUP BY cluster_id
    HAVING COUNT(*) >= 2
), canonical_clusters AS (
    SELECT MIN(cluster_id) AS cluster_id
         , media_ids
      FROM visible_clusters
     GROUP BY media_ids
), cluster_page AS (
    SELECT cluster_id
      FROM canonical_clusters
     WHERE cluster_id > ?
     ORDER BY cluster_id
     LIMIT ?
), totals AS (
    SELECT COUNT(*) AS total_groups
      FROM canonical_clusters
), media_totals AS (
    SELECT COUNT(DISTINCT members.media_id) AS total_media
      FROM ordered_visible_members AS members
      JOIN canonical_clusters AS clusters ON clusters.cluster_id = members.cluster_id
)
SELECT cluster_page.cluster_id
     , totals.total_groups
     , media_totals.total_media
  FROM totals
  CROSS JOIN media_totals
  LEFT JOIN cluster_page ON TRUE
 ORDER BY cluster_page.cluster_id
"#;

const SELECT_VISIBLE_CLUSTER_MEDIA_BATCH: &str = concat!(
    "SELECT ",
    media_response_columns!(),
    r#"
     , m.created_at
     , members.cluster_id
   FROM media_similarity_cluster_members AS members
  JOIN media AS m ON m.id = members.media_id
  JOIN media_access ON media_access.media_id = m.id
  LEFT JOIN media_metadata AS mm ON mm.media_id = m.id
 WHERE members.cluster_id IN (%s)
   AND media_access.user_id = ?
   AND media_access.deleted_at IS NULL
 ORDER BY members.cluster_id
        , m.id
"#
);

pub fn build_visible_cluster_media_query(cluster_count: usize) -> String {
    let placeholders = std::iter::repeat_n("?", cluster_count)
        .collect::<Vec<_>>()
        .join(",");
    SELECT_VISIBLE_CLUSTER_MEDIA_BATCH.replace("%s", &placeholders)
}

pub const CLEAN_CLUSTERS: &str = "DELETE FROM media_similarity_clusters";
pub const CLEAN_FINALIZATION_DIRTY: &str = "DELETE FROM media_similarity_finalization_dirty";
pub const CLEAN_EDGES: &str = "DELETE FROM media_similarity_edges";
pub const CLEAN_LABELS: &str = "DELETE FROM media_similarity_labels";
pub const CLEAN_FINALIZATIONS: &str = "DELETE FROM media_similarity_finalizations";
pub const CLEAN_GENERATION_STATE: &str = "DELETE FROM media_similarity_generation_state";
pub const CLEAN_GENERATIONS: &str = "DELETE FROM media_similarity_generations";
pub const CLEAN_JOBS: &str = "DELETE FROM llm_jobs WHERE task = 'image_clustering'";
pub const CLEAN_BANDS: &str = "DELETE FROM media_similarity_hash_bands";
pub const CLEAN_INDEX: &str = "DELETE FROM media_similarity_index";
pub const CLEAN_DIRTY: &str = "DELETE FROM media_similarity_dirty";
pub const CLEAN_RUNS: &str = "DELETE FROM media_similarity_runs";
pub const LOCK_RUNS: &str = r#"
UPDATE media_similarity_runs
   SET status = status
 WHERE status IN ('running', 'cancelling')
"#;
pub const COUNT_ACTIVE_RUNS: &str = r#"
SELECT COUNT(*)
  FROM media_similarity_runs
 WHERE status IN ('running', 'cancelling')
"#;
pub const MARK_ALL_DIRTY: &str = r#"
INSERT OR IGNORE INTO media_similarity_dirty (media_id)
SELECT id
  FROM media
"#;
