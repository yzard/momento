pub const COUNT_GROUPS: &str = "SELECT COUNT(*) FROM face_groups WHERE manual_curated = 1 OR automatic_generation_id = (SELECT active_generation_id FROM face_group_generation_state WHERE id = 1) OR (automatic_generation_id IS NULL AND NOT EXISTS (SELECT 1 FROM face_group_generation_state WHERE id = 1))";
pub const INSERT_GROUPING_RUN: &str = "INSERT INTO face_grouping_runs (status) VALUES ('running')";
pub const SELECT_ACTIVE_RUN: &str = "SELECT id, status FROM face_grouping_runs WHERE status IN ('running', 'cancelling') ORDER BY id DESC LIMIT 1";
pub const COUNT_PENDING_JOBS: &str = "SELECT COUNT(*) FROM llm_jobs WHERE face_grouping_run_id = ? AND task = 'face_detection' AND status IN ('queued', 'submitting', 'submitted')";
pub const COUNT_FAILED_JOBS: &str =
    "SELECT COUNT(*) FROM llm_jobs WHERE face_grouping_run_id = ? AND task = 'face_detection' AND status = 'failed'";
pub const MARK_RUN: &str = "UPDATE face_grouping_runs SET status = ?, completed_at = datetime('now'), error = ? WHERE id = ? AND status IN ('running', 'cancelling')";
pub const CANCEL_ACTIVE: &str = "UPDATE llm_jobs SET status = 'cancelled', state_version = state_version + 1, completed_at = datetime('now'), updated_at = datetime('now') WHERE task = 'face_detection' AND status IN ('queued', 'submitting', 'submitted')";
pub const SELECT_FINALIZATION_STATE: &str = r#"
SELECT generation_id
     , phase
     , manual_revision
     , face_snapshot_cursor
     , manual_snapshot_cursor
     , face_cursor
     , current_face_id
     , candidate_kind
     , candidate_cursor
     , best_group_id
     , best_similarity
     , group_cursor
     , current_group_id
     , representative_cursor
     , best_representative_face_id
     , best_representative_score
     , completion_error
  FROM face_group_finalizations
 WHERE run_id = ?
"#;
pub const INSERT_GENERATION: &str =
    "INSERT INTO face_group_generations (run_id, status) VALUES (?, 'building')";
pub const INSERT_FINALIZATION: &str = r#"
INSERT INTO face_group_finalizations
  ( run_id
  , generation_id
  , phase
  , manual_revision
  , completion_error
) VALUES (?, ?, 'face_snapshot', ?, ?)
"#;
pub const SELECT_MANUAL_REVISION: &str =
    "SELECT COALESCE((SELECT revision FROM face_group_manual_state WHERE id = 1), 0)";
pub const INCREMENT_MANUAL_REVISION: &str = r#"
INSERT INTO face_group_manual_state (id, revision)
VALUES (1, 1)
ON CONFLICT(id) DO UPDATE SET
    revision = revision + 1,
    updated_at = datetime('now')
"#;
pub const SELECT_FACE_SNAPSHOT_PAGE: &str = r#"
SELECT media_faces.id
     , media_faces.embedding
  FROM media_faces
 WHERE media_faces.id > ?
   AND NOT EXISTS (
           SELECT 1
             FROM face_group_members
            WHERE face_group_members.face_id = media_faces.id
              AND face_group_members.manual_anchor = 1
       )
 ORDER BY media_faces.id
 LIMIT ?
"#;
pub const INSERT_FINALIZATION_FACE: &str = r#"
INSERT INTO face_group_finalization_faces
  ( generation_id
  , face_id
  , embedding
) VALUES (?, ?, ?)
"#;
pub const ADVANCE_FACE_SNAPSHOT: &str =
    "UPDATE face_group_finalizations SET face_snapshot_cursor = ?, updated_at = datetime('now') WHERE run_id = ? AND phase = 'face_snapshot'";
pub const FINISH_FACE_SNAPSHOT: &str =
    "UPDATE face_group_finalizations SET phase = 'manual_snapshot', updated_at = datetime('now') WHERE run_id = ? AND phase = 'face_snapshot'";
pub const SELECT_MANUAL_SNAPSHOT_PAGE: &str = r#"
SELECT face_group_members.face_id
     , face_group_members.face_group_id
     , media_faces.embedding
  FROM face_group_members
  JOIN face_groups
    ON face_groups.id = face_group_members.face_group_id
  JOIN media_faces
    ON media_faces.id = face_group_members.face_id
 WHERE face_group_members.manual_anchor = 1
   AND face_groups.manual_curated = 1
   AND face_group_members.face_id > ?
 ORDER BY face_group_members.face_id
 LIMIT ?
"#;
pub const INSERT_FINALIZATION_MANUAL_ANCHOR: &str = r#"
INSERT INTO face_group_finalization_manual_anchors
  ( generation_id
  , face_id
  , face_group_id
  , embedding
) VALUES (?, ?, ?, ?)
"#;
pub const ADVANCE_MANUAL_SNAPSHOT: &str =
    "UPDATE face_group_finalizations SET manual_snapshot_cursor = ?, updated_at = datetime('now') WHERE run_id = ? AND phase = 'manual_snapshot'";
pub const FINISH_MANUAL_SNAPSHOT: &str =
    "UPDATE face_group_finalizations SET phase = 'grouping', updated_at = datetime('now') WHERE run_id = ? AND phase = 'manual_snapshot'";
pub const SELECT_NEXT_FINALIZATION_FACE: &str =
    "SELECT face_id FROM face_group_finalization_faces WHERE generation_id = ? AND face_id > ? ORDER BY face_id LIMIT 1";
pub const START_FINALIZATION_FACE: &str =
    "UPDATE face_group_finalizations SET current_face_id = ?, candidate_kind = 'manual', candidate_cursor = 0, best_group_id = NULL, best_similarity = NULL, updated_at = datetime('now') WHERE run_id = ? AND phase = 'grouping' AND current_face_id IS NULL";
pub const SELECT_FINALIZATION_FACE: &str =
    "SELECT embedding FROM face_group_finalization_faces WHERE generation_id = ? AND face_id = ?";
pub const SELECT_MANUAL_CANDIDATE_PAGE: &str = r#"
SELECT face_group_id
     , face_id
     , embedding
  FROM face_group_finalization_manual_anchors
 WHERE generation_id = ?
   AND face_id > ?
 ORDER BY face_id
 LIMIT ?
"#;
pub const SELECT_AUTOMATIC_CANDIDATE_PAGE: &str = r#"
SELECT face_groups.id
     , media_faces.id
     , media_faces.embedding
  FROM face_groups
  JOIN media_faces
    ON media_faces.id = face_groups.representative_face_id
 WHERE face_groups.automatic_generation_id = ?
   AND face_groups.id > ?
 ORDER BY face_groups.id
 LIMIT ?
"#;
pub const ADVANCE_COMPARISON_PAGE: &str = r#"
UPDATE face_group_finalizations
   SET candidate_cursor = ?
     , best_group_id = ?
     , best_similarity = ?
     , updated_at = datetime('now')
 WHERE run_id = ?
   AND generation_id = ?
   AND phase = 'grouping'
   AND current_face_id = ?
   AND candidate_kind = ?
"#;
pub const SWITCH_TO_AUTOMATIC_CANDIDATES: &str = r#"
UPDATE face_group_finalizations
   SET candidate_kind = 'automatic'
     , candidate_cursor = 0
     , best_group_id = NULL
     , best_similarity = NULL
     , updated_at = datetime('now')
 WHERE run_id = ?
   AND generation_id = ?
   AND phase = 'grouping'
   AND current_face_id = ?
   AND candidate_kind = 'manual'
"#;
pub const INSERT_GENERATION_GROUP: &str = r#"
INSERT INTO face_groups
  ( representative_face_id
  , manual_curated
  , automatic_generation_id
) VALUES (?, 0, ?)
"#;
pub const INSERT_GENERATION_MEMBER: &str = r#"
INSERT INTO face_group_members
  ( face_group_id
  , face_id
  , manual_anchor
  , automatic_generation_id
) VALUES (?, ?, 0, ?)
ON CONFLICT(automatic_generation_id, face_id)
    WHERE manual_anchor = 0
DO UPDATE SET
    face_group_id = excluded.face_group_id
"#;
pub const TRACK_FINALIZATION_GROUP: &str = r#"
INSERT INTO face_group_finalization_groups
  ( generation_id
  , face_group_id
) VALUES (?, ?)
ON CONFLICT(generation_id, face_group_id) DO NOTHING
"#;
pub const FINISH_FINALIZATION_FACE: &str = r#"
UPDATE face_group_finalizations
   SET face_cursor = ?
     , current_face_id = NULL
     , candidate_kind = 'manual'
     , candidate_cursor = 0
     , best_group_id = NULL
     , best_similarity = NULL
     , updated_at = datetime('now')
 WHERE run_id = ?
   AND generation_id = ?
   AND phase = 'grouping'
   AND current_face_id = ?
"#;
pub const FINISH_FACE_GROUPING: &str =
    "UPDATE face_group_finalizations SET phase = 'representatives', updated_at = datetime('now') WHERE run_id = ? AND phase = 'grouping' AND current_face_id IS NULL";
pub const SELECT_NEXT_FINALIZATION_GROUP: &str =
    "SELECT face_group_id FROM face_group_finalization_groups WHERE generation_id = ? AND complete = 0 AND face_group_id > ? ORDER BY face_group_id LIMIT 1";
pub const START_REPRESENTATIVE_GROUP: &str =
    "UPDATE face_group_finalizations SET current_group_id = ?, representative_cursor = 0, best_representative_face_id = NULL, best_representative_score = NULL, updated_at = datetime('now') WHERE run_id = ? AND phase = 'representatives' AND current_group_id IS NULL";
pub const SELECT_REPRESENTATIVE_CANDIDATE_PAGE: &str = r#"
SELECT media_faces.id
     , media_faces.crop_path
     , media_faces.x
     , media_faces.y
     , media_faces.width
     , media_faces.height
     , media_faces.confidence
     , media_faces.face_size_score
     , media_faces.frontality_score
     , media_faces.visibility_score
     , media_faces.feature_clarity_score
  FROM media_faces
 WHERE media_faces.id > ?
   AND (
           EXISTS (
               SELECT 1
                 FROM face_group_finalization_manual_anchors
                WHERE face_group_finalization_manual_anchors.generation_id = ?
                  AND face_group_finalization_manual_anchors.face_group_id = ?
                  AND face_group_finalization_manual_anchors.face_id = media_faces.id
           )
        OR EXISTS (
               SELECT 1
                 FROM face_group_members
                WHERE face_group_members.automatic_generation_id = ?
                  AND face_group_members.face_group_id = ?
                  AND face_group_members.face_id = media_faces.id
           )
       )
 ORDER BY media_faces.id
 LIMIT ?
"#;
pub const ADVANCE_REPRESENTATIVE_PAGE: &str = r#"
UPDATE face_group_finalizations
   SET representative_cursor = ?
     , best_representative_face_id = ?
     , best_representative_score = ?
     , updated_at = datetime('now')
 WHERE run_id = ?
   AND generation_id = ?
   AND phase = 'representatives'
   AND current_group_id = ?
"#;
pub const UPSERT_GENERATION_REPRESENTATIVE: &str = r#"
INSERT INTO face_group_representatives
  ( generation_id
  , face_group_id
  , face_id
) VALUES (?, ?, ?)
ON CONFLICT(generation_id, face_group_id) DO UPDATE SET
    face_id = excluded.face_id
"#;
pub const UPDATE_BUILDING_AUTOMATIC_REPRESENTATIVE: &str =
    "UPDATE face_groups SET representative_face_id = ? WHERE id = ? AND automatic_generation_id = ?";
pub const COMPLETE_FINALIZATION_GROUP: &str =
    "UPDATE face_group_finalization_groups SET representative_face_id = ?, representative_score = ?, complete = 1 WHERE generation_id = ? AND face_group_id = ? AND complete = 0";
pub const FINISH_REPRESENTATIVE_GROUP: &str =
    "UPDATE face_group_finalizations SET group_cursor = ?, current_group_id = NULL, representative_cursor = 0, best_representative_face_id = NULL, best_representative_score = NULL, updated_at = datetime('now') WHERE run_id = ? AND generation_id = ? AND phase = 'representatives' AND current_group_id = ?";
pub const FINISH_REPRESENTATIVES: &str =
    "UPDATE face_group_finalizations SET phase = 'publishing', updated_at = datetime('now') WHERE run_id = ? AND phase = 'representatives' AND current_group_id IS NULL";
pub const COUNT_INCOMPLETE_FINALIZATION_GROUPS: &str =
    "SELECT COUNT(*) FROM face_group_finalization_groups WHERE generation_id = ? AND complete = 0";
pub const RETIRE_ACTIVE_GENERATION: &str =
    "UPDATE face_group_generations SET status = 'retired' WHERE status = 'active' AND id <> ?";
pub const ACTIVATE_GENERATION: &str =
    "UPDATE face_group_generations SET status = 'active', published_at = datetime('now') WHERE id = ? AND status = 'building'";
pub const SWITCH_ACTIVE_GENERATION: &str = r#"
INSERT INTO face_group_generation_state
  ( id
  , active_generation_id
) VALUES (1, ?)
ON CONFLICT(id) DO UPDATE SET
    active_generation_id = excluded.active_generation_id,
    updated_at = datetime('now')
"#;
pub const ENTER_FINALIZATION_CLEANUP: &str =
    "UPDATE face_group_finalizations SET phase = 'cleanup', updated_at = datetime('now') WHERE run_id = ? AND phase = 'publishing'";
pub const ENTER_RESTART_CLEANUP: &str =
    "UPDATE face_group_finalizations SET phase = 'restart_cleanup', updated_at = datetime('now') WHERE run_id = ?";
pub const CANCEL_BUILDING_GENERATION: &str =
    "UPDATE face_group_generations SET status = 'cancelled' WHERE run_id = ? AND status = 'building'";
pub const SELECT_GENERATION_STATUS: &str = "SELECT status FROM face_group_generations WHERE id = ?";
pub const SELECT_FINALIZATION_CLEANUP: &str =
    "SELECT run_id, generation_id, phase FROM face_group_finalizations WHERE phase IN ('cleanup', 'restart_cleanup') ORDER BY run_id LIMIT 1";
pub const DELETE_FINALIZATION_FACE_PAGE: &str =
    "DELETE FROM face_group_finalization_faces WHERE rowid IN (SELECT rowid FROM face_group_finalization_faces WHERE generation_id = ? ORDER BY face_id LIMIT ?)";
pub const DELETE_FINALIZATION_MANUAL_PAGE: &str =
    "DELETE FROM face_group_finalization_manual_anchors WHERE rowid IN (SELECT rowid FROM face_group_finalization_manual_anchors WHERE generation_id = ? ORDER BY face_id LIMIT ?)";
pub const DELETE_FINALIZATION_GROUP_PAGE: &str =
    "DELETE FROM face_group_finalization_groups WHERE rowid IN (SELECT rowid FROM face_group_finalization_groups WHERE generation_id = ? ORDER BY face_group_id LIMIT ?)";
pub const DELETE_FINALIZATION: &str = "DELETE FROM face_group_finalizations WHERE run_id = ?";
pub const SELECT_RETIRED_GENERATION: &str = "SELECT id FROM face_group_generations WHERE status IN ('retired', 'cancelled') AND NOT EXISTS (SELECT 1 FROM face_group_finalizations WHERE face_group_finalizations.generation_id = face_group_generations.id) ORDER BY id LIMIT 1";
pub const DELETE_RETIRED_MEMBER_PAGE: &str =
    "DELETE FROM face_group_members WHERE id IN (SELECT id FROM face_group_members WHERE automatic_generation_id = ? ORDER BY id LIMIT ?)";
pub const DELETE_RETIRED_REPRESENTATIVE_PAGE: &str =
    "DELETE FROM face_group_representatives WHERE rowid IN (SELECT rowid FROM face_group_representatives WHERE generation_id = ? ORDER BY face_group_id LIMIT ?)";
pub const DELETE_RETIRED_GROUP_PAGE: &str =
    "DELETE FROM face_groups WHERE id IN (SELECT id FROM face_groups WHERE automatic_generation_id = ? ORDER BY id LIMIT ?)";
pub const DELETE_RETIRED_GENERATION: &str =
    "DELETE FROM face_group_generations WHERE id = ? AND status IN ('retired', 'cancelled')";
pub const INSERT_GROUP: &str = "INSERT INTO face_groups (manual_curated) VALUES (0)";
pub const INSERT_AUTOMATIC_MEMBER: &str = r#"
INSERT INTO face_group_members
  ( face_group_id
  , face_id
  , manual_anchor
) VALUES (?, ?, 0)
"#;
pub const INSERT_MANUAL_MEMBER: &str = r#"
INSERT INTO face_group_members
  ( face_group_id
  , face_id
  , manual_anchor
) VALUES (?, ?, 1)
ON CONFLICT(face_id)
    WHERE manual_anchor = 1
DO UPDATE SET
    face_group_id = excluded.face_group_id
"#;
pub const DELETE_AUTOMATIC_MEMBERSHIP_FOR_FACE: &str =
    "DELETE FROM face_group_members WHERE face_id = ? AND manual_anchor = 0";
pub const INSERT_FACE: &str = r#"
INSERT INTO media_faces
  ( media_id
  , input_sequence
  , face_index
  , x
  , y
  , width
  , height
  , confidence
  , face_size_score
  , frontality_score
  , visibility_score
  , feature_clarity_score
  , embedding
  , crop_path
  , frame_timestamp_ms
) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
"#;
pub const SELECT_GROUP_REPRESENTATIVE_CANDIDATES: &str = r#"
SELECT media_faces.id
     , media_faces.crop_path
     , media_faces.x
     , media_faces.y
     , media_faces.width
     , media_faces.height
     , media_faces.confidence
     , media_faces.face_size_score
     , media_faces.frontality_score
     , media_faces.visibility_score
     , media_faces.feature_clarity_score
 FROM face_group_members
  JOIN media_faces ON media_faces.id = face_group_members.face_id
 WHERE face_group_members.face_group_id = ?
   AND (
           face_group_members.manual_anchor = 1
        OR face_group_members.automatic_generation_id = (
               SELECT active_generation_id
                 FROM face_group_generation_state
                WHERE id = 1
           )
        OR (
               face_group_members.automatic_generation_id IS NULL
           AND NOT EXISTS (SELECT 1 FROM face_group_generation_state WHERE id = 1)
           )
       )
 ORDER BY media_faces.id
"#;
pub const SELECT_GROUP_REPRESENTATIVE_CANDIDATE_PAGE: &str = r#"
SELECT media_faces.id
     , media_faces.crop_path
     , media_faces.x
     , media_faces.y
     , media_faces.width
     , media_faces.height
     , media_faces.confidence
     , media_faces.face_size_score
     , media_faces.frontality_score
     , media_faces.visibility_score
     , media_faces.feature_clarity_score
  FROM face_group_members
  JOIN media_faces ON media_faces.id = face_group_members.face_id
 WHERE face_group_members.face_group_id = ?
   AND media_faces.id > ?
   AND (
           face_group_members.manual_anchor = 1
        OR face_group_members.automatic_generation_id = (
               SELECT active_generation_id
                 FROM face_group_generation_state
                WHERE id = 1
           )
        OR (
               face_group_members.automatic_generation_id IS NULL
           AND NOT EXISTS (SELECT 1 FROM face_group_generation_state WHERE id = 1)
           )
       )
 ORDER BY media_faces.id
 LIMIT ?
"#;
pub const SELECT_VISIBLE_GROUP_REPRESENTATIVE_CANDIDATES: &str = r#"
SELECT media_faces.id
     , media_faces.crop_path
     , media_faces.x
     , media_faces.y
     , media_faces.width
     , media_faces.height
     , media_faces.confidence
     , media_faces.face_size_score
     , media_faces.frontality_score
     , media_faces.visibility_score
     , media_faces.feature_clarity_score
     , media.content_hash
  FROM face_group_members
  JOIN media_faces ON media_faces.id = face_group_members.face_id
  JOIN media ON media.id = media_faces.media_id
  JOIN media_access ON media_access.media_id = media_faces.media_id
 WHERE face_group_members.face_group_id = ?
   AND media_access.user_id = ?
   AND media_access.deleted_at IS NULL
   AND (
           face_group_members.manual_anchor = 1
        OR face_group_members.automatic_generation_id = (
               SELECT active_generation_id
                 FROM face_group_generation_state
                WHERE id = 1
           )
        OR (
               face_group_members.automatic_generation_id IS NULL
           AND NOT EXISTS (SELECT 1 FROM face_group_generation_state WHERE id = 1)
           )
       )
 ORDER BY media_faces.id
"#;
macro_rules! visible_rep_joins {
    () => { r#"
      LEFT JOIN media_faces rep ON rep.id = (
          SELECT f.id FROM media_faces f
          JOIN media_access access ON access.media_id = f.media_id
           AND access.user_id = ?1 AND access.deleted_at IS NULL
          WHERE f.id = COALESCE((
              SELECT face_id FROM face_group_representatives
              WHERE generation_id = (SELECT active_generation_id FROM face_group_generation_state WHERE id = 1)
                AND face_group_id = fg.id
          ), fg.representative_face_id)
      )
      LEFT JOIN media source ON source.id = rep.media_id
    "# };
}
pub const SELECT_VISIBLE_STORED_REPRESENTATIVE_CROP: &str = concat!(
    "SELECT rep.id, rep.crop_path, source.content_hash FROM face_groups fg ",
    visible_rep_joins!(),
    " WHERE fg.id = ?2 AND rep.id IS NOT NULL AND (fg.manual_curated = 1 OR fg.automatic_generation_id = (SELECT active_generation_id FROM face_group_generation_state WHERE id = 1) OR (fg.automatic_generation_id IS NULL AND NOT EXISTS (SELECT 1 FROM face_group_generation_state WHERE id = 1)))"
);
pub const UPDATE_GROUP_REPRESENTATIVE_ID: &str =
    "UPDATE face_groups SET representative_face_id = ? WHERE id = ?";
pub const SELECT_NEXT_GROUP_ID: &str =
    "SELECT id FROM face_groups WHERE id > ? ORDER BY id LIMIT 1";
pub const SELECT_ALL_GROUP_IDS: &str = "SELECT id FROM face_groups ORDER BY id";
pub const DELETE_MEDIA_FACES: &str = "DELETE FROM media_faces WHERE media_id = ?";
pub const CANCEL_RECOVERED_CANCELLING_JOBS: &str = "UPDATE llm_jobs SET status = 'cancelled', state_version = state_version + 1, attempts = attempts + CASE WHEN status = 'submitting' THEN 1 ELSE 0 END, completed_at = datetime('now'), updated_at = datetime('now') WHERE task = 'face_detection' AND status IN ('queued', 'submitting', 'submitted') AND face_grouping_run_id IN (SELECT id FROM face_grouping_runs WHERE status = 'cancelling')";
pub const QUEUE_RECOVERED_CANCELLATION_SCOPE: &str = "INSERT OR IGNORE INTO llm_cancellation_scopes (scope, task) SELECT 'task', 'face_detection' WHERE EXISTS (SELECT 1 FROM face_grouping_runs WHERE status = 'cancelling')";
pub const QUEUE_RECOVERED_CANCELLATIONS: &str = "INSERT OR IGNORE INTO llm_job_cancellations (job_id, task) SELECT id, task FROM llm_jobs WHERE task = 'face_detection' AND status IN ('queued', 'submitting', 'submitted') AND face_grouping_run_id IN (SELECT id FROM face_grouping_runs WHERE status = 'cancelling')";
pub const FINALIZE_RECOVERED_CANCELLING_RUNS: &str = "UPDATE face_grouping_runs SET status = 'cancelled', completed_at = datetime('now'), error = NULL WHERE status = 'cancelling'";
pub const REQUEST_CANCEL_RUNS: &str =
    "UPDATE face_grouping_runs SET status = 'cancelling' WHERE status = 'running'";
pub const COUNT_ACTIVE_RUNS: &str =
    "SELECT COUNT(*) FROM face_grouping_runs WHERE status IN ('running', 'cancelling')";
pub const CLEAN_JOBS: &str = "DELETE FROM llm_jobs WHERE task = 'face_detection'";
pub const CLEAN_GENERATION_STATE: &str = "DELETE FROM face_group_generation_state";
pub const CLEAN_GROUPS: &str = "DELETE FROM face_groups";
pub const CLEAN_GENERATIONS: &str = "DELETE FROM face_group_generations";
pub const CLEAN_RUNS: &str = "DELETE FROM face_grouping_runs";
pub const CLEAN_MANUAL_STATE: &str = "DELETE FROM face_group_manual_state";
pub const CLEAN_FACES: &str = "DELETE FROM media_faces";
pub const CLEAN_RESULTS: &str = "DELETE FROM media_face_detection_results";
pub const SELECT_INPUT_CORRELATION: &str =
    "SELECT sequence, frame_timestamp_ms FROM llm_job_inputs WHERE job_id = ? ORDER BY sequence";
pub const SELECT_PREPARATION_INPUTS: &str = "SELECT sequence, frame_timestamp_ms, storage_root, file_path, byte_size, content_hash FROM llm_job_inputs WHERE job_id = ? ORDER BY sequence";
pub const SELECT_INPUT_PATH: &str = "SELECT storage_root, file_path, byte_size, content_hash FROM llm_job_inputs WHERE job_id = ? AND sequence = ?";
pub const SELECT_MEDIA_CROPS: &str = "SELECT crop_path FROM media_faces WHERE media_id = ?";
pub const UPSERT_RESULT: &str = "INSERT INTO media_face_detection_results (media_id, model_type, model_version) VALUES (?, 'face_detection', ?) ON CONFLICT(media_id) DO UPDATE SET model_type = excluded.model_type, model_version = excluded.model_version, completed_at = datetime('now')";
pub const LIST_GROUPS: &str = concat!(
    r#"
SELECT fg.id
     , COUNT(DISTINCT fgm.face_id)
     , COUNT(DISTINCT mf.media_id) AS media_count
     , rep.id, rep.crop_path, source.content_hash
  FROM face_groups AS fg
"#,
    visible_rep_joins!(),
    r#"
  JOIN face_group_members AS fgm ON fgm.face_group_id = fg.id
  JOIN media_faces AS mf ON mf.id = fgm.face_id
  JOIN media_access AS ma ON ma.media_id = mf.media_id
 WHERE ma.user_id = ?1
   AND ma.deleted_at IS NULL
   AND (fg.manual_curated = 1 OR fg.automatic_generation_id = (SELECT active_generation_id FROM face_group_generation_state WHERE id = 1) OR (fg.automatic_generation_id IS NULL AND NOT EXISTS (SELECT 1 FROM face_group_generation_state WHERE id = 1)))
   AND (fgm.manual_anchor = 1 OR fgm.automatic_generation_id = (SELECT active_generation_id FROM face_group_generation_state WHERE id = 1) OR (fgm.automatic_generation_id IS NULL AND NOT EXISTS (SELECT 1 FROM face_group_generation_state WHERE id = 1)))
 GROUP BY fg.id
 ORDER BY media_count DESC
        , fg.id ASC
 LIMIT ? OFFSET ?
"#
);
pub const COUNT_VISIBLE_GROUPS: &str = r#"
SELECT COUNT(*)
  FROM (
           SELECT fg.id
             FROM face_groups AS fg
             JOIN face_group_members AS fgm ON fgm.face_group_id = fg.id
             JOIN media_faces AS mf ON mf.id = fgm.face_id
             JOIN media_access AS ma ON ma.media_id = mf.media_id
            WHERE ma.user_id = ?
              AND ma.deleted_at IS NULL
              AND (fg.manual_curated = 1 OR fg.automatic_generation_id = (SELECT active_generation_id FROM face_group_generation_state WHERE id = 1) OR (fg.automatic_generation_id IS NULL AND NOT EXISTS (SELECT 1 FROM face_group_generation_state WHERE id = 1)))
              AND (fgm.manual_anchor = 1 OR fgm.automatic_generation_id = (SELECT active_generation_id FROM face_group_generation_state WHERE id = 1) OR (fgm.automatic_generation_id IS NULL AND NOT EXISTS (SELECT 1 FROM face_group_generation_state WHERE id = 1)))
            GROUP BY fg.id
       )
"#;
pub const SELECT_GROUP: &str = concat!(
    r#"
SELECT fg.id
     , COUNT(DISTINCT fgm.face_id)
     , COUNT(DISTINCT mf.media_id)
     , rep.id, rep.crop_path, source.content_hash
  FROM face_groups AS fg
"#,
    visible_rep_joins!(),
    r#"
  JOIN face_group_members AS fgm ON fgm.face_group_id = fg.id
  JOIN media_faces AS mf ON mf.id = fgm.face_id
  JOIN media_access AS ma ON ma.media_id = mf.media_id
 WHERE fg.id = ?2
   AND ma.user_id = ?1
   AND ma.deleted_at IS NULL
   AND (fg.manual_curated = 1 OR fg.automatic_generation_id = (SELECT active_generation_id FROM face_group_generation_state WHERE id = 1) OR (fg.automatic_generation_id IS NULL AND NOT EXISTS (SELECT 1 FROM face_group_generation_state WHERE id = 1)))
   AND (fgm.manual_anchor = 1 OR fgm.automatic_generation_id = (SELECT active_generation_id FROM face_group_generation_state WHERE id = 1) OR (fgm.automatic_generation_id IS NULL AND NOT EXISTS (SELECT 1 FROM face_group_generation_state WHERE id = 1)))
 GROUP BY fg.id
"#
);
pub const SELECT_GROUP_MEDIA: &str = concat!(
    "SELECT DISTINCT ",
    media_response_columns!(),
    r#"
     , m.created_at
  FROM media AS m
  JOIN media_faces AS mf ON mf.media_id = m.id
  JOIN face_group_members AS fgm ON fgm.face_id = mf.id
  JOIN face_groups AS fg ON fg.id = fgm.face_group_id
  JOIN media_access AS ma ON ma.media_id = m.id
  LEFT JOIN media_metadata AS mm ON mm.media_id = m.id
 WHERE fgm.face_group_id = ?
   AND ma.user_id = ?
   AND ma.deleted_at IS NULL
   AND (fg.manual_curated = 1 OR fg.automatic_generation_id = (SELECT active_generation_id FROM face_group_generation_state WHERE id = 1) OR (fg.automatic_generation_id IS NULL AND NOT EXISTS (SELECT 1 FROM face_group_generation_state WHERE id = 1)))
   AND (fgm.manual_anchor = 1 OR fgm.automatic_generation_id = (SELECT active_generation_id FROM face_group_generation_state WHERE id = 1) OR (fgm.automatic_generation_id IS NULL AND NOT EXISTS (SELECT 1 FROM face_group_generation_state WHERE id = 1)))
 ORDER BY m.id
"#
);
pub const SELECT_EXISTING_GROUPS: &str = "SELECT id FROM face_groups WHERE id IN (%s) AND (manual_curated = 1 OR automatic_generation_id = (SELECT active_generation_id FROM face_group_generation_state WHERE id = 1) OR (automatic_generation_id IS NULL AND NOT EXISTS (SELECT 1 FROM face_group_generation_state WHERE id = 1)))";
pub const SELECT_MERGE_MEMBERS: &str = "SELECT DISTINCT face_id FROM face_group_members WHERE face_group_id IN (%s) AND (manual_anchor = 1 OR automatic_generation_id = (SELECT active_generation_id FROM face_group_generation_state WHERE id = 1) OR (automatic_generation_id IS NULL AND NOT EXISTS (SELECT 1 FROM face_group_generation_state WHERE id = 1)))";
pub const UPDATE_MANUAL_GROUP: &str =
    "UPDATE face_groups SET manual_curated = 1, automatic_generation_id = NULL WHERE id = ?";
pub const DELETE_GENERATION_REPRESENTATIVES_FOR_GROUP: &str =
    "DELETE FROM face_group_representatives WHERE face_group_id = ?";
pub const DELETE_GROUP: &str = "DELETE FROM face_groups WHERE id = ?";
pub const COUNT_GROUP_MEMBERS: &str =
    "SELECT COUNT(*) FROM face_group_members WHERE face_group_id = ?";
pub const COUNT_GROUP_MEDIA: &str = "SELECT COUNT(DISTINCT media_faces.media_id) FROM face_group_members JOIN media_faces ON media_faces.id = face_group_members.face_id WHERE face_group_members.face_group_id = ?";

pub fn build_existing_groups_query(count: usize) -> String {
    SELECT_EXISTING_GROUPS.replace("%s", &placeholders(count))
}
pub fn build_merge_members_query(count: usize) -> String {
    SELECT_MERGE_MEMBERS.replace("%s", &placeholders(count))
}
fn placeholders(count: usize) -> String {
    std::iter::repeat_n("?", count)
        .collect::<Vec<_>>()
        .join(",")
}
