pub const INSERT_QUEUED: &str = r#"
INSERT INTO media_metadata_jobs (media_id, status, available_at)
VALUES (?, 'queued', datetime('now'))
ON CONFLICT(media_id) DO NOTHING
"#;

pub const REQUEST_RERUN: &str = r#"
INSERT INTO media_metadata_jobs (media_id, status, available_at)
VALUES (?, 'queued', datetime('now'))
ON CONFLICT(media_id) DO UPDATE SET
    status = CASE
        WHEN media_metadata_jobs.status IN ('processing', 'cancelling') THEN media_metadata_jobs.status
        ELSE 'queued'
    END
  , attempts = CASE
        WHEN media_metadata_jobs.status IN ('processing', 'cancelling') THEN media_metadata_jobs.attempts
        ELSE 0
    END
  , rerun_requested = CASE
        WHEN media_metadata_jobs.status IN ('processing', 'cancelling') THEN 1
        ELSE 0
    END
  , available_at = datetime('now')
  , claim_token = CASE
        WHEN media_metadata_jobs.status IN ('processing', 'cancelling') THEN media_metadata_jobs.claim_token
        ELSE NULL
    END
  , completed_at = NULL
  , last_error = NULL
  , updated_at = datetime('now')
"#;

pub const QUEUE_INCOMPLETE: &str = r#"
INSERT INTO media_metadata_jobs (media_id, status, available_at)
SELECT media.id
     , 'queued'
     , datetime('now')
  FROM media
  LEFT JOIN media_metadata ON media_metadata.media_id = media.id
 WHERE media.import_state = 'imported'
   AND (
        media_metadata.media_id IS NULL
        OR EXISTS (
            SELECT 1
              FROM media_metadata_jobs AS existing_job
             WHERE existing_job.media_id = media.id
               AND existing_job.status IN ('failed', 'cancelled')
        )
   )
ON CONFLICT(media_id) DO UPDATE SET
    status = CASE
        WHEN media_metadata_jobs.status IN ('failed', 'cancelled') THEN 'queued'
        ELSE media_metadata_jobs.status
    END
  , available_at = CASE
        WHEN media_metadata_jobs.status IN ('failed', 'cancelled') THEN datetime('now')
        ELSE media_metadata_jobs.available_at
    END
  , attempts = CASE
        WHEN media_metadata_jobs.status IN ('failed', 'cancelled') THEN 0
        ELSE media_metadata_jobs.attempts
    END
  , completed_at = CASE
        WHEN media_metadata_jobs.status IN ('failed', 'cancelled') THEN NULL
        ELSE media_metadata_jobs.completed_at
    END
  , last_error = CASE
        WHEN media_metadata_jobs.status IN ('failed', 'cancelled') THEN NULL
        ELSE media_metadata_jobs.last_error
    END
  , updated_at = datetime('now')
"#;

pub const QUEUE_COMPLETED_FOR_VIDEO_FRAME_REPAIR: &str = r#"
UPDATE media_metadata_jobs
   SET status = 'queued'
     , attempts = 0
     , available_at = datetime('now')
     , completed_at = NULL
     , last_error = NULL
     , updated_at = datetime('now')
 WHERE media_id = ?1 AND status = 'completed'
"#;

pub const QUEUE_PREVIEW_CONVERSION: &str = r#"
UPDATE media_metadata_jobs
   SET status = 'queued', attempts = 0, available_at = datetime('now'),
       completed_at = NULL, last_error = NULL, updated_at = datetime('now')
 WHERE media_id = ?1
   AND status = 'completed'
   AND NOT EXISTS (SELECT 1 FROM metadata_clean_operations)
   AND (SELECT COUNT(*) FROM media_metadata_jobs
         WHERE status IN ('queued','processing','cancelling')) < ?3
   AND EXISTS (
       SELECT 1 FROM media AS m
         JOIN media_access AS ma ON ma.media_id = m.id
         JOIN media_metadata AS mm ON mm.media_id = m.id
        WHERE m.id = ?1 AND m.media_type = 'image' AND m.import_state = 'imported'
          AND ma.user_id = ?2 AND ma.deleted_at IS NULL AND mm.preview_path IS NULL)
"#;

pub const SELECT_PREVIEW_BACKFILL_CAPACITY: &str = r#"
SELECT COUNT(*), EXISTS (SELECT 1 FROM metadata_clean_operations)
  FROM media_metadata_jobs WHERE status IN ('queued','processing','cancelling')
"#;

pub const SELECT_PREVIEW_BACKFILL_CANDIDATES: &str = r#"
SELECT m.id
  FROM media AS m
 CROSS JOIN media_metadata AS mm ON mm.media_id = m.id
 CROSS JOIN media_metadata_jobs AS j ON j.media_id = m.id
 WHERE m.import_state = 'imported' AND m.id > ?1
   AND m.media_type = 'image' AND mm.preview_path IS NULL AND j.status = 'completed'
   AND EXISTS (SELECT 1 FROM media_access AS ma
                WHERE ma.media_id = m.id AND ma.deleted_at IS NULL)
 ORDER BY m.id LIMIT ?2
"#;

pub const REQUEUE_COMPLETED_FOR_PREVIEW: &str = r#"
UPDATE media_metadata_jobs
   SET status = 'queued', attempts = 0, available_at = datetime('now'),
       completed_at = NULL, last_error = NULL, updated_at = datetime('now')
 WHERE media_id = ?1 AND status = 'completed'
   AND EXISTS (SELECT 1 FROM media_metadata WHERE media_id = ?1 AND preview_path IS NULL)
"#;

pub const QUEUE_MISSING_MEDIA_ARTIFACT: &str = r#"
UPDATE media_metadata_jobs
   SET status = 'queued'
     , attempts = 0
     , available_at = datetime('now')
     , completed_at = NULL
     , last_error = NULL
     , updated_at = datetime('now')
 WHERE media_id = ?1
   AND status = 'completed'
   AND NOT EXISTS (SELECT 1 FROM metadata_clean_operations)
   AND EXISTS (
       SELECT 1
         FROM media AS m
         JOIN media_access AS ma ON ma.media_id = m.id
         JOIN media_metadata AS mm ON mm.media_id = m.id
        WHERE m.id = ?1
          AND m.import_state = 'imported'
          AND ma.user_id = ?2
          AND ma.deleted_at IS NULL
          AND CASE ?3
                WHEN 'previews' THEN mm.preview_path
                WHEN 'thumbnails' THEN mm.thumbnail_path
                WHEN 'tiny_thumbnails' THEN mm.thumbnail_path
              END = ?4
   )
"#;

pub const CANCEL_ACTIVE: &str = r#"
UPDATE media_metadata_jobs
   SET status = CASE WHEN status = 'processing' THEN 'cancelling' ELSE 'cancelled' END
     , claim_token = CASE WHEN status = 'processing' THEN claim_token ELSE NULL END
     , rerun_requested = 0
     , claimed_at = CASE WHEN status = 'processing' THEN claimed_at ELSE NULL END
     , completed_at = CASE WHEN status = 'processing' THEN NULL ELSE datetime('now') END
     , last_error = NULL
     , updated_at = datetime('now')
 WHERE status IN ('queued', 'processing')
"#;

pub const SELECT_STATUS_COUNTS: &str = r#"
SELECT status
     , COUNT(*)
  FROM media_metadata_jobs
 GROUP BY status
UNION ALL
SELECT 'cleaning'
     , COUNT(*)
  FROM metadata_clean_operations
 HAVING COUNT(*) > 0
UNION ALL
SELECT 'waiting_for_rollback', COUNT(*)
  FROM media_metadata_jobs j
 WHERE j.status = 'queued'
   AND EXISTS (
       SELECT 1 FROM file_operation_groups g
        WHERE g.owner_kind = 'metadata_generation'
          AND g.owner_id = CAST(j.media_id AS TEXT)
          AND g.cancel_requested = 1
          AND g.state NOT IN ('cleaned', 'rolled_back')
   )
"#;

pub const SELECT_INPUT_PATHS: &str =
    "SELECT storage_root, file_path FROM media_ai_inputs WHERE media_id = ? AND task = ? ORDER BY sequence";
macro_rules! claim_sql {
    ($target:literal) => {
        concat!(
            r#"
UPDATE media_metadata_jobs
   SET status = 'processing'
     , claim_token = ?
     , claimed_at = datetime('now')
     , attempts = attempts + 1
     , updated_at = datetime('now')
 WHERE media_id = (
           SELECT media_id
             FROM media_metadata_jobs
            WHERE status = 'queued'
              AND available_at <= datetime('now')
              AND NOT EXISTS (SELECT 1 FROM metadata_clean_operations)
              AND NOT EXISTS (
                  SELECT 1 FROM file_operation_groups AS g
                   WHERE g.owner_kind = 'metadata_generation'
                     AND g.owner_id = CAST(media_metadata_jobs.media_id AS TEXT)
                     AND g.cancel_requested = 1
                     AND g.state NOT IN ('cleaned', 'rolled_back')
              )"#,
            $target,
            r#"
ORDER BY media_id
            LIMIT 1
       )
   AND status = 'queued'
RETURNING media_id, claim_token
"#
        )
    };
}
pub const CLAIM_NEXT_QUEUED: &str = claim_sql!("");
pub const CLAIM_DEMANDED_QUEUED: &str = claim_sql!(" AND media_id = ?2 ");
pub const NEXT_AVAILABLE_DELAY_SECONDS: &str = r#"
SELECT CAST(
           MAX(1, unixepoch(MIN(available_at)) - unixepoch('now'))
           AS INTEGER
       )
  FROM media_metadata_jobs
 WHERE status = 'queued'
   AND available_at > datetime('now')
   AND NOT EXISTS (SELECT 1 FROM metadata_clean_operations)
"#;
pub const MARK_COMPLETED: &str = r#"
UPDATE media_metadata_jobs
   SET status = CASE
           WHEN rerun_requested = 1 THEN 'queued'
           WHEN status = 'cancelling' THEN 'cancelled'
           ELSE 'completed'
       END
     , claim_token = NULL
     , attempts = CASE WHEN rerun_requested = 1 THEN 0 ELSE attempts END
     , rerun_requested = 0
     , available_at = CASE WHEN rerun_requested = 1 THEN datetime('now') ELSE available_at END
     , claimed_at = NULL
     , completed_at = CASE WHEN rerun_requested = 1 THEN NULL ELSE datetime('now') END
     , last_error = NULL
     , updated_at = datetime('now')
 WHERE media_id = ?
   AND claim_token = ?
   AND status IN ('processing', 'cancelling')
"#;
pub const MARK_FAILURE: &str = r#"
UPDATE media_metadata_jobs
   SET status = CASE
           WHEN rerun_requested = 1 THEN 'queued'
           WHEN status = 'cancelling' THEN 'cancelled'
           WHEN ?4 THEN 'queued'
           ELSE 'failed'
       END
     , claim_token = NULL
     , attempts = CASE WHEN rerun_requested = 1 THEN 0 ELSE attempts END
     , rerun_requested = 0
     , available_at = CASE
           WHEN rerun_requested = 1 THEN datetime('now')
           ELSE datetime('now', '+30 seconds')
       END
     , claimed_at = NULL
     , completed_at = CASE
           WHEN (status = 'cancelling' OR NOT ?4) AND rerun_requested = 0 THEN datetime('now')
           ELSE NULL
       END
     , last_error = CASE WHEN status = 'cancelling' OR rerun_requested = 1 THEN NULL ELSE ?1 END
     , updated_at = datetime('now')
 WHERE media_id = ?2
   AND claim_token = ?3
   AND status IN ('processing', 'cancelling')
"#;
pub const RECOVER_ORPHANED_CLAIMS: &str = r#"
UPDATE media_metadata_jobs
   SET status = CASE
           WHEN rerun_requested = 1 THEN 'queued'
           WHEN status = 'cancelling' THEN 'cancelled'
           ELSE 'queued'
       END
     , claim_token = NULL
     , attempts = CASE WHEN rerun_requested = 1 THEN 0 ELSE attempts END
     , rerun_requested = 0
     , available_at = datetime('now')
     , claimed_at = NULL
     , completed_at = CASE
           WHEN status = 'cancelling' AND rerun_requested = 0 THEN datetime('now')
           ELSE NULL
       END
     , last_error = CASE WHEN status = 'cancelling' OR rerun_requested = 1 THEN NULL ELSE last_error END
     , updated_at = datetime('now')
 WHERE status IN ('processing', 'cancelling')
   AND claim_token IS NOT NULL
"#;
pub const VERIFY_CLAIM: &str = r#"
SELECT 1
  FROM media_metadata_jobs
 WHERE media_id = ?
   AND claim_token = ?
   AND status = 'processing'
"#;
pub const SELECT_FAILURES: &str = r#"
SELECT last_error
  FROM media_metadata_jobs
 WHERE status = 'failed'
   AND last_error IS NOT NULL
 ORDER BY updated_at DESC
 LIMIT 100
"#;
pub const MARK_DEMAND_RELEASED: &str = "
UPDATE media_metadata_jobs SET status='queued', claim_token=NULL, attempts=attempts-1,
 available_at=datetime('now'), claimed_at=NULL, updated_at=datetime('now')
 WHERE media_id=?1 AND claim_token=?2 AND status='processing'";
pub const FINISH_CANCELLING: &str = "
UPDATE media_metadata_jobs SET status='cancelled', claim_token=NULL, claimed_at=NULL,
 completed_at=datetime('now'), rerun_requested=0, updated_at=datetime('now')
 WHERE media_id=?1 AND claim_token=?2 AND status='cancelling'";
