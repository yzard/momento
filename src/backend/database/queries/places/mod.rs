const COVER_ORDER: &str =
    "has_aesthetics DESC, cover_score DESC, COALESCE(date_taken, '') DESC, id ASC";
fn ranked_candidates() -> String {
    format!("ranked AS (SELECT *, ROW_NUMBER() OVER (PARTITION BY city, state, country ORDER BY {COVER_ORDER}) AS cover_rank FROM candidates)")
}
const SELECT_CANDIDATES: &str = r#"
  SELECT m.id
       , m.content_hash || '.' || COALESCE(mm.artifact_version, 0) AS asset_version
       , mm.location_city AS city
       , mm.location_state AS state
       , mm.location_country AS country
       , mm.date_taken
       , mm.thumbnail_path
       , m.file_path
       , CASE WHEN aesthetics.media_id IS NULL THEN 0 ELSE 1 END AS has_aesthetics
       , CASE
             WHEN aesthetics.media_id IS NOT NULL THEN
                 0.40 * aesthetics.aesthetic_score
               + 0.25 * aesthetics.scenic_score
               + 0.20 * aesthetics.simplicity_score
               + 0.10 * aesthetics.landscape_score
               + 0.05 * aesthetics.technical_quality_score
               - 0.15 * MIN(CAST(LENGTH(TRIM(COALESCE(ocr.string, ''))) AS REAL) / 200.0, 1.0)
               - CASE
                     WHEN COALESCE(faces.maximum_area, 0.0) >= 0.18 THEN 0.20
                     WHEN COALESCE(faces.maximum_area, 0.0) >= 0.08 THEN 0.10
                     ELSE 0.0
                 END
             ELSE CASE
                 WHEN mm.width IS NULL OR mm.height IS NULL OR mm.height <= 0 THEN 0.0
                 ELSE MIN(MAX(CAST(mm.width AS REAL) / mm.height - 1.0, 0.0) / 0.5, 1.0)
             END
         END AS cover_score
    FROM media AS m
    JOIN media_access AS access ON access.media_id = m.id
    JOIN media_metadata AS mm ON mm.media_id = m.id
    LEFT JOIN media_aesthetics AS aesthetics ON aesthetics.media_id = m.id
    LEFT JOIN media_text AS ocr
      ON ocr.media_id = m.id
     AND ocr.model_type = 'ocr'
    LEFT JOIN (
        SELECT media_id
             , MAX(width * height) AS maximum_area
          FROM media_faces
      GROUP BY media_id
    ) AS faces ON faces.media_id = m.id
   WHERE access.user_id = ?
     AND access.deleted_at IS NULL
  "#;

const SELECT_PAGE: &str = r#"
  SELECT city
       , state
       , country
       , COUNT(*) AS media_count
       , MAX(CASE WHEN cover_rank = 1 THEN id END)
       , MAX(CASE WHEN cover_rank = 1 THEN asset_version END)
    FROM ranked
GROUP BY city
       , state
       , country
   ORDER BY media_count DESC
          , city ASC
          , CASE WHEN state IS NULL THEN 0 ELSE 1 END ASC
          , state ASC
          , country ASC
   LIMIT ?
  OFFSET ?
  "#;

const SELECT_SUMMARY: &str = r#"
  SELECT city
       , state
       , country
       , COUNT(*) AS media_count
       , MAX(CASE WHEN cover_rank = 1 THEN id END)
       , MAX(CASE WHEN cover_rank = 1 THEN asset_version END)
    FROM ranked
  HAVING COUNT(*) > 0
  "#;

const SELECT_COVER: &str = r#"
  SELECT thumbnail_path
    FROM candidates

  "#;

pub fn select_page_query() -> String {
    format!(
          "WITH candidates AS ({SELECT_CANDIDATES} AND mm.location_city IS NOT NULL AND TRIM(mm.location_city) != '' AND mm.location_country IS NOT NULL AND TRIM(mm.location_country) != ''), {} {SELECT_PAGE}", ranked_candidates()
      )
}

pub fn select_summary_query() -> String {
    format!(
          "WITH candidates AS ({SELECT_CANDIDATES} AND mm.location_city = ? AND mm.location_state IS ? AND mm.location_country = ?), {} {SELECT_SUMMARY}", ranked_candidates()
      )
}

pub fn select_cover_query() -> String {
    format!(
          "WITH candidates AS ({SELECT_CANDIDATES} AND mm.location_city = ? AND mm.location_state IS ? AND mm.location_country = ?) {SELECT_COVER} ORDER BY {COVER_ORDER} LIMIT 1"
      )
}

pub const SELECT_MEDIA_PAGE: &str = concat!(
    "SELECT ",
    media_response_columns!(),
    r#"
       , m.created_at
    FROM media AS m
    JOIN media_access AS access ON access.media_id = m.id
    JOIN media_metadata AS mm ON mm.media_id = m.id
   WHERE access.user_id = ?
     AND access.deleted_at IS NULL
     AND mm.location_city = ?
     AND mm.location_state IS ?
     AND mm.location_country = ?
   ORDER BY COALESCE(mm.date_taken, '') DESC
          , m.id DESC
   LIMIT ?
  OFFSET ?
  "#
);
