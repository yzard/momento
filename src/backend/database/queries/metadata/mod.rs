// Both thumbnail roots use this column. AI inputs and other products
// cannot reference files in either thumbnail root.
pub const SELECT_REFERENCED_THUMBNAIL_PATHS: &str = r#"
    SELECT thumbnail_path
      FROM media_metadata
     WHERE thumbnail_path IN (SELECT value FROM json_each(?1))
"#;
pub const SELECT_ARTIFACT_PATHS: &str =
    "SELECT thumbnail_path, preview_path FROM media_metadata WHERE media_id = ?";
// Published destinations are immutable products. Normal cleanup of these
// groups touches only their temporary paths, so retirement can take ownership.
pub const RELEASE_RETIRED_DESTINATION_CLAIM: &str = r#"
DELETE FROM file_operation_path_claims
 WHERE storage_root = ?1 AND path_key = ?2
   AND role = 'metadata_artifact_destination'
   AND EXISTS (
       SELECT 1 FROM file_operation_groups g
       JOIN file_operation_entries e ON e.group_id = g.id
        WHERE g.owner_kind = 'metadata_generation' AND (?3 IS NULL OR g.owner_id = ?3)
          AND g.id = file_operation_path_claims.group_id
          AND g.product_target IS NULL AND g.completion_outcome = 'published'
          AND g.cancel_requested = 0
          AND g.state IN ('cleanup_pending', 'cleaned', 'completed')
          AND e.action = 'publish' AND e.state = 'committed'
          AND e.storage_root = ?1 AND e.destination_path = ?4
   )
"#;
pub const SELECT_IMPORTED_MEDIA: &str = r#"
SELECT media.file_path
     , media.media_type
     , media.content_hash
     , media.original_filename
     , media.mime_type
     , COALESCE(media_metadata.artifact_version, 0)
     , media_metadata.thumbnail_path
     , media_metadata.preview_path
  FROM media
  LEFT JOIN media_metadata ON media_metadata.media_id = media.id
 WHERE media.id = ?
   AND media.import_state = 'imported'
"#;
pub const DELETE_RTREE_FOR_MEDIA: &str = "DELETE FROM media_rtree WHERE media_id = ?";
pub const FINALIZE_ARTIFACT_GROUP: &str = r#"
UPDATE file_operation_groups
   SET product_target = NULL
     , state = 'cleanup_pending'
     , completion_outcome = 'published'
     , version = version + 1
     , recovery_order = (SELECT COALESCE(MAX(recovery_order), 0) + 1 FROM file_operation_groups)
     , updated_at = datetime('now')
     , terminal_at = NULL
 WHERE id = ?
   AND version = ?
   AND state = 'files_committed'
   AND owner_kind = 'metadata_generation'
   AND product_target = 'metadata_artifacts'
   AND product_version = ?
   AND claim_token = ?
   AND EXISTS (
           SELECT 1
             FROM media_metadata_jobs
            WHERE media_metadata_jobs.claim_token = file_operation_groups.claim_token
              AND media_metadata_jobs.status = 'processing'
       )
"#;
pub const INSERT_RTREE: &str =
    "INSERT INTO media_rtree (media_id, min_lat, max_lat, min_lon, max_lon) VALUES (?, ?, ?, ?, ?)";
pub const UPSERT_GEOHASH: &str = "INSERT INTO media_metadata (media_id, geohash) VALUES (?, ?) ON CONFLICT(media_id) DO UPDATE SET geohash = excluded.geohash";
pub const DELETE_AI_INPUTS_FOR_TASK: &str =
    "DELETE FROM media_ai_inputs WHERE media_id = ? AND task = ?";
pub const DELETE_AI_INPUTS_FOR_MEDIA: &str = "DELETE FROM media_ai_inputs WHERE media_id = ?";
pub const INSERT_AI_INPUT: &str = "INSERT INTO media_ai_inputs (media_id, task, sequence, input_kind, storage_root, file_path, filename, mime_type, byte_size, content_hash, frame_timestamp_ms) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)";
pub const DELETE_SOURCES_FOR_MEDIA: &str = "DELETE FROM media_metadata_sources WHERE media_id = ?";
pub const INSERT_SOURCE: &str = r#"
INSERT INTO media_metadata_sources (
    media_id
  , source_type
  , schema_version
  , payload_json
) VALUES (?, ?, ?, ?)
"#;
pub const SELECT_THUMBNAILS: &str = r#"
SELECT m.id
     , mm.thumbnail_path
  FROM media AS m
  LEFT JOIN media_metadata AS mm ON m.id = mm.media_id
"#;

pub const CLEAR_METADATA: &str = r#"
DELETE FROM media_metadata
 WHERE media_id = ?
"#;

pub const SELECT_MISSING_METADATA: &str = r#"
SELECT m.id
     , -1 as user_id
     , m.file_path
     , mm.thumbnail_path
     , m.media_type
     , mm.width
     , mm.height
     , mm.duration_seconds
     , mm.date_taken
     , mm.gps_latitude
     , mm.gps_longitude
     , mm.gps_altitude
     , mm.camera_make
     , mm.camera_model
     , mm.lens_make
     , mm.lens_model
     , mm.iso
     , mm.exposure_time
     , mm.f_number
     , mm.focal_length
     , mm.focal_length_35mm
     , mm.location_city
     , mm.location_state
     , mm.location_country
     , mm.video_codec
     , mm.keywords
  FROM media AS m
  LEFT JOIN media_metadata AS mm ON m.id = mm.media_id
  WHERE mm.media_id IS NULL
     OR mm.thumbnail_path IS NULL
     OR mm.width IS NULL
     OR mm.height IS NULL
     OR (mm.gps_latitude = 0 AND mm.gps_longitude = 0)
  ORDER BY m.id
"#;

pub const UPDATE_METADATA: &str = r#"
INSERT INTO media_metadata (
    media_id
  , width
  , height
  , date_taken
  , gps_latitude
  , gps_longitude
  , gps_altitude
  , camera_make
  , camera_model
  , lens_make
  , lens_model
  , iso
  , exposure_time
  , f_number
  , focal_length
  , focal_length_35mm
  , location_city
  , location_state
  , location_country
  , video_codec
  , keywords
  , duration_seconds
) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
ON CONFLICT(media_id) DO UPDATE SET
    width = excluded.width
  , height = excluded.height
  , date_taken = excluded.date_taken
  , gps_latitude = excluded.gps_latitude
  , gps_longitude = excluded.gps_longitude
  , gps_altitude = excluded.gps_altitude
  , camera_make = excluded.camera_make
  , camera_model = excluded.camera_model
  , lens_make = excluded.lens_make
  , lens_model = excluded.lens_model
  , iso = excluded.iso
  , exposure_time = excluded.exposure_time
  , f_number = excluded.f_number
  , focal_length = excluded.focal_length
  , focal_length_35mm = excluded.focal_length_35mm
  , location_city = excluded.location_city
  , location_state = excluded.location_state
  , location_country = excluded.location_country
  , video_codec = excluded.video_codec
  , keywords = excluded.keywords
  , duration_seconds = excluded.duration_seconds
"#;

pub const UPDATE_ARTIFACT_GENERATION: &str = r#"
INSERT INTO media_metadata (thumbnail_path, preview_path, artifact_version, media_id)
VALUES (?, ?, ?, ?)
ON CONFLICT(media_id) DO UPDATE SET
    thumbnail_path = excluded.thumbnail_path
  , preview_path = excluded.preview_path
  , artifact_version = excluded.artifact_version
"#;
