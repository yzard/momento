use crate::test_utils::{
    create_test_db, create_test_media, test_executor_handles_with_data_directory, QOI_FIXTURE,
};
use chrono::{TimeZone, Utc};
use momento_api::config::Config;
use momento_api::executor::ParsedSupplementalMetadata;
use momento_api::io::file::{NormalizedStoragePath, StorageRootId};
use momento_api::processor::metadata::{
    apply_supplemental_metadata, load_supplemental_metadata_storage, MediaMetadata,
};
use std::fs;

mod clean;
mod reverse_geocoding;

#[tokio::test]
async fn unsupported_decoder_fails_without_retry_but_explicit_generate_can_retry() {
    use momento_api::database::operations::FinishMetadataJob;
    use momento_api::processor::metadata::MetadataGenerationError;
    let pool = create_test_db();
    let media_id = create_test_media(&pool, "unsupported.dng");
    let (executors, _) = test_executor_handles_with_data_directory(pool.clone());
    pool.get()
        .unwrap()
        .execute(
            "UPDATE media SET import_state = 'imported' WHERE id = ?",
            [media_id],
        )
        .unwrap();
    let token = claim_metadata_job(&pool, &executors, media_id).await;
    assert!(!MetadataGenerationError::from(
        "magick: Unsupported file format or not RAW file @ error/dng.c/ReadDNGImage/555"
            .to_string()
    )
    .retryable());
    let error = MetadataGenerationError::from(
        "magick: Sorry, can not handle image with PhotometricInterpretation=32803. `/proc/self/fd/10' @ error/tiff.c/TIFFErrors/565.; embedded-preview fallback failed".to_string(),
    );
    assert!(!error.retryable());
    assert!(error.to_string().contains("decoder_unsupported"));
    executors
        .sqlite
        .finish_metadata_job_durable(FinishMetadataJob {
            media_id,
            claim_token: token,
            outcome: momento_api::database::operations::MetadataOutcome::Failed {
                error: error.to_string(),
                retryable: error.retryable(),
            },
        })
        .await
        .unwrap();
    let status = executors
        .sqlite
        .load_metadata_job_status_durable()
        .await
        .unwrap();
    assert!(status.counts.contains(&("failed".to_string(), 1)));
    assert!(executors
        .sqlite
        .claim_metadata_job_durable(None)
        .await
        .unwrap()
        .is_none());
    assert!(executors
        .sqlite
        .load_next_metadata_job_delay_durable()
        .await
        .unwrap()
        .is_none());
    pool.get()
        .unwrap()
        .execute(
            momento_api::database::queries::metadata_jobs::QUEUE_INCOMPLETE,
            [],
        )
        .unwrap();
    assert!(executors
        .sqlite
        .claim_metadata_job_durable(None)
        .await
        .unwrap()
        .is_some());
}

#[test]
fn transient_conversion_failures_remain_retryable() {
    use momento_api::processor::metadata::MetadataGenerationError;
    for detail in [
        "magick: time limit exceeded @ error/cache.c/GetImagePixelCache/1785",
        "magick: cache resources exhausted @ error/cache.c/1",
        "Database is busy",
        "Permission denied",
        "external process executor failed",
    ] {
        assert!(
            MetadataGenerationError::from(detail.to_string()).retryable(),
            "{detail}"
        );
    }
    for detail in [
        "magick: no decode delegate for this image format @ error/constitute.c/1",
        "magick: compression not supported @ error/tiff.c/1",
        "magick: Unsupported compression @ error/tiff.c/1",
        "ffmpeg exited with exit status: 1; stderr: Decoding requested, but no decoder found for: av1",
        "ffmpeg exited with exit status: 1; stderr: Decoder (codec av1) not found for input stream #0:0",
    ] {
        assert!(
            !MetadataGenerationError::from(detail.to_string()).retryable(),
            "{detail}"
        );
    }
}

#[tokio::test]
async fn metadata_quota_failure_uses_runtime_limit_and_stops_automatic_retry() {
    use momento_api::database::operations::FinishMetadataJob;
    use momento_api::processor::metadata::MetadataGenerationError;
    let pool = create_test_db();
    let media_id = create_test_media(&pool, "quota.qoi");
    let (executors, data_directory) = test_executor_handles_with_data_directory(pool.clone());
    fs::write(data_directory.join("originals/quota.qoi"), QOI_FIXTURE).unwrap();
    pool.get().unwrap().execute(
        "UPDATE media SET file_path = 'quota.qoi', mime_type = 'image/qoi', import_state = 'imported' WHERE id = ?",
        [media_id],
    ).unwrap();
    let token = claim_metadata_job(&pool, &executors, media_id).await;
    let mut config = crate::test_utils::test_config();
    config.server.data_dir = data_directory.clone();
    config.media_process.magick_memory_quota_bytes = 8 * 1024 * 1024 * 1024;
    config.metadata.thumbnails_max_size = 16000;
    let error = momento_api::processor::metadata::generate_media_metadata(
        &executors, media_id, &token, &config, None,
    )
    .await
    .unwrap_err();
    assert!(!error.retryable());
    match &error {
        MetadataGenerationError::MagickMemoryQuotaExceeded {
            source_path,
            requested_bytes,
            quota_bytes,
        } => {
            assert_eq!(
                source_path,
                &data_directory
                    .join("originals/quota.qoi")
                    .display()
                    .to_string()
            );
            assert_eq!(*quota_bytes, 4 * 1024 * 1024 * 1024);
            assert!(*requested_bytes > *quota_bytes);
        }
        _ => panic!("unexpected error: {error}"),
    }
    executors
        .sqlite
        .finish_metadata_job_durable(FinishMetadataJob {
            media_id,
            claim_token: token,
            outcome: momento_api::database::operations::MetadataOutcome::Failed {
                error: error.to_string(),
                retryable: error.retryable(),
            },
        })
        .await
        .unwrap();
    let connection = pool.get().unwrap();
    let (status, completed, detail): (String, bool, String) = connection.query_row(
        "SELECT status, completed_at IS NOT NULL, last_error FROM media_metadata_jobs WHERE media_id = ?",
        [media_id], |row| Ok((row.get(0)?, row.get(1)?, row.get(2)?)),
    ).unwrap();
    assert_eq!(status, "failed");
    assert!(completed);
    assert!(detail.contains("magick_memory_quota_exceeded"));
    drop(connection);
    assert!(executors
        .sqlite
        .claim_metadata_job_durable(None)
        .await
        .unwrap()
        .is_none());
    assert!(executors
        .sqlite
        .load_next_metadata_job_delay_durable()
        .await
        .unwrap()
        .is_none());
    pool.get()
        .unwrap()
        .execute(
            momento_api::database::queries::metadata_jobs::QUEUE_INCOMPLETE,
            [],
        )
        .unwrap();
    let retry = executors
        .sqlite
        .claim_metadata_job_durable(None)
        .await
        .unwrap()
        .unwrap();
    assert_eq!(retry.media_id, media_id);
}

#[tokio::test]
async fn permanent_metadata_failure_preserves_cancellation_and_rerun() {
    use momento_api::database::operations::FinishMetadataJob;
    for (initial, rerun, expected) in [
        ("processing", false, "failed"),
        ("cancelling", false, "cancelled"),
        ("processing", true, "queued"),
        ("cancelling", true, "queued"),
    ] {
        let pool = create_test_db();
        let media_id = create_test_media(&pool, "quota.jpg");
        pool.get().unwrap().execute(
            "INSERT INTO media_metadata_jobs (media_id, status, claim_token, rerun_requested) VALUES (?, ?, '00000000-0000-0000-0000-000000000042', ?)",
            rusqlite::params![media_id, initial, rerun],
        ).unwrap();
        let executors = crate::test_utils::test_executor_handles(pool.clone());
        executors
            .sqlite
            .finish_metadata_job_durable(FinishMetadataJob {
                media_id,
                claim_token: "00000000-0000-0000-0000-000000000042".into(),
                outcome: momento_api::database::operations::MetadataOutcome::Failed {
                    error: "quota exceeded".into(),
                    retryable: false,
                },
            })
            .await
            .unwrap();
        let status: String = pool
            .get()
            .unwrap()
            .query_row(
                "SELECT status FROM media_metadata_jobs WHERE media_id = ?",
                [media_id],
                |row| row.get(0),
            )
            .unwrap();
        assert_eq!(status, expected);
    }
}

async fn assert_tiny_is_derived_from_thumbnail(
    executors: &momento_api::runtime::ExecutorHandles,
    data_directory: &std::path::Path,
    thumbnail_path: &str,
    config: &Config,
) {
    use momento_api::processor::thumbnails::{
        generate_image_thumbnail, ArtifactPublicationOwner, StorageMediaFile,
    };
    let source = StorageMediaFile {
        storage_root: StorageRootId::Thumbnails,
        path: NormalizedStoragePath::parse(thumbnail_path).expect("thumbnail path"),
    };
    let output = StorageMediaFile {
        storage_root: StorageRootId::Previews,
        path: NormalizedStoragePath::parse("expected-tiny.jpg").expect("expected path"),
    };
    generate_image_thumbnail(
        executors,
        &source,
        &output,
        config.metadata.thumbnails_tiny_size,
        config.metadata.thumbnails_quality,
        &config.media_process,
        ArtifactPublicationOwner::JournalGroup,
        None,
    )
    .await
    .expect("reference tiny");
    assert_eq!(
        fs::read(data_directory.join("thumbnails_tiny").join(thumbnail_path)).expect("tiny"),
        fs::read(data_directory.join("previews/expected-tiny.jpg")).expect("reference tiny")
    );
}

#[tokio::test]
async fn tiny_thumbnail_reuses_the_normal_thumbnail_pixels() {
    for extension in ["png", "qoi"] {
        let filename = format!("pattern.{extension}");
        let pool = create_test_db();
        let media_id = create_test_media(&pool, &filename);
        let (executors, data_directory) = test_executor_handles_with_data_directory(pool.clone());
        image::RgbImage::from_fn(2400, 800, |x, y| {
            image::Rgb([
                ((x * 17 + y * 31) % 256) as u8,
                ((x * 47 + y * 13) % 256) as u8,
                ((x * 7 + y * 53) % 256) as u8,
            ])
        })
        .save(data_directory.join("originals/pattern.png"))
        .expect("pattern");
        if extension == "qoi" {
            let conversion = std::process::Command::new("magick")
                .arg(data_directory.join("originals/pattern.png"))
                .arg(data_directory.join("originals").join(&filename))
                .output()
                .expect("QOI fixture conversion");
            assert!(
                conversion.status.success(),
                "{}",
                String::from_utf8_lossy(&conversion.stderr)
            );
        }
        pool.get().expect("database").execute(
        "UPDATE media SET file_path = ?, mime_type = ?, import_state = 'imported' WHERE id = ?",
        rusqlite::params![filename, format!("image/{extension}"), media_id]).expect("media");
        let claim = claim_metadata_job(&pool, &executors, media_id).await;
        let config = crate::test_utils::test_config();
        momento_api::processor::metadata::generate_media_metadata(
            &executors, media_id, &claim, &config, None,
        )
        .await
        .expect("metadata");
        let thumbnail_path: String = pool
            .get()
            .expect("database")
            .query_row(
                "SELECT thumbnail_path FROM media_metadata WHERE media_id = ?",
                [media_id],
                |row| row.get(0),
            )
            .expect("thumbnail");
        assert_tiny_is_derived_from_thumbnail(
            &executors,
            &data_directory,
            &thumbnail_path,
            &config,
        )
        .await;
        let preview_path: Option<String> = pool
            .get()
            .expect("database")
            .query_row(
                "SELECT preview_path FROM media_metadata WHERE media_id = ?",
                [media_id],
                |row| row.get(0),
            )
            .expect("preview path");
        if extension == "png" {
            assert!(preview_path.is_none());
        } else {
            use momento_api::processor::thumbnails::{
                generate_image_thumbnail, ArtifactPublicationOwner, StorageMediaFile,
            };
            let preview_path = preview_path.expect("QOI preview");
            let preview = image::open(data_directory.join("previews").join(&preview_path))
                .expect("JPEG preview");
            assert_eq!((preview.width(), preview.height()), (2400, 800));
            generate_image_thumbnail(
                &executors,
                &StorageMediaFile {
                    storage_root: StorageRootId::Previews,
                    path: NormalizedStoragePath::parse(&preview_path).unwrap(),
                },
                &StorageMediaFile {
                    storage_root: StorageRootId::Previews,
                    path: NormalizedStoragePath::parse("expected-thumbnail.jpg").unwrap(),
                },
                config.metadata.thumbnails_max_size,
                config.metadata.thumbnails_quality,
                &config.media_process,
                ArtifactPublicationOwner::JournalGroup,
                None,
            )
            .await
            .expect("reference thumbnail");
            assert_eq!(
                fs::read(data_directory.join("thumbnails").join(&thumbnail_path)).unwrap(),
                fs::read(data_directory.join("previews/expected-thumbnail.jpg")).unwrap()
            );
        }
    }
}

async fn claim_metadata_job(
    pool: &momento_api::database::DbPool,
    executors: &momento_api::runtime::ExecutorHandles,
    media_id: i64,
) -> String {
    pool.get()
        .expect("database connection")
        .execute(
            "INSERT INTO media_metadata_jobs (media_id, status) VALUES (?, 'queued')",
            [media_id],
        )
        .expect("metadata job");
    let claim = executors
        .sqlite
        .claim_metadata_job_durable(None)
        .await
        .expect("metadata claim")
        .expect("claimed metadata job");
    assert_eq!(claim.media_id, media_id);
    claim.claim_token
}

#[tokio::test]
async fn qoi_original_is_preserved_for_every_photo_inference_task() {
    let pool = create_test_db();
    let media_id = create_test_media(&pool, "inference-source.qoi");
    let (executors, data_directory) = test_executor_handles_with_data_directory(pool.clone());
    let relative_path = format!("inference-source-{media_id}.qoi");
    let original_path = data_directory.join("originals").join(&relative_path);
    fs::create_dir_all(original_path.parent().expect("original parent")).expect("original parent");
    fs::write(&original_path, QOI_FIXTURE).expect("QOI original");
    pool.get()
        .expect("database connection")
        .execute(
            "UPDATE media SET file_path = ?, mime_type = 'image/qoi', import_state = 'imported' WHERE id = ?",
            rusqlite::params![relative_path, media_id],
        )
        .expect("QOI media");
    let claim_token = claim_metadata_job(&pool, &executors, media_id).await;
    let config = crate::test_utils::test_config();
    momento_api::processor::metadata::generate_media_metadata(
        &executors,
        media_id,
        &claim_token,
        &config,
        None,
    )
    .await
    .expect("QOI metadata generation");

    let connection = pool.get().expect("database connection");
    let inputs = connection
        .prepare("SELECT storage_root, file_path, mime_type FROM media_ai_inputs WHERE media_id = ? ORDER BY task")
        .expect("QOI input query")
        .query_map([media_id], |row| {
            Ok((
                row.get::<_, String>(0)?,
                row.get::<_, String>(1)?,
                row.get::<_, String>(2)?,
            ))
        })
        .expect("QOI input rows")
        .collect::<Result<Vec<_>, _>>()
        .expect("QOI inputs");
    assert_eq!(inputs.len(), 7);
    for (storage_root, input_path, mime_type) in inputs {
        assert_eq!(storage_root, "originals");
        assert_eq!(input_path, relative_path);
        assert_eq!(mime_type, "image/qoi");
    }
    let (thumbnail_path, preview_path, artifact_version): (String, Option<String>, i64) = connection
        .query_row(
            "SELECT thumbnail_path, preview_path, artifact_version FROM media_metadata WHERE media_id = ?",
            [media_id],
            |row| Ok((row.get(0)?, row.get(1)?, row.get(2)?)),
        )
        .expect("metadata artifact generation");
    assert_eq!(artifact_version, 1);
    assert!(thumbnail_path.contains(&format!("v1-{claim_token}")));
    let preview_path = preview_path.expect("QOI requires a JPEG preview");
    let preview =
        image::open(data_directory.join("previews").join(&preview_path)).expect("preview");
    let original_dimensions = (
        u32::from_be_bytes(QOI_FIXTURE[4..8].try_into().unwrap()),
        u32::from_be_bytes(QOI_FIXTURE[8..12].try_into().unwrap()),
    );
    assert_eq!((preview.width(), preview.height()), original_dimensions);
    for (root, path) in [
        ("thumbnails", thumbnail_path.as_str()),
        ("thumbnails_tiny", thumbnail_path.as_str()),
        ("previews", preview_path.as_str()),
    ] {
        assert!(
            data_directory.join(root).join(path).is_file(),
            "published metadata artifact {root}/{path}"
        );
    }
    let product_group: (String, Option<String>, i64) = connection
        .query_row(
            "SELECT state, product_target, entry_count FROM file_operation_groups WHERE kind = 'metadata_artifacts'",
            [],
            |row| Ok((row.get(0)?, row.get(1)?, row.get(2)?)),
        )
        .expect("metadata product group");
    assert_eq!(product_group, ("cleanup_pending".to_string(), None, 3));
    let reserved_artifact_bytes: i64 = connection
        .query_row(
            "SELECT r.reserved_peak_additional_bytes FROM data_dir_space_reservations AS r JOIN file_operation_groups AS g ON g.id = r.journal_group_id WHERE g.kind = 'metadata_artifacts'",
            [],
            |row| row.get(0),
        )
        .expect("metadata artifact reservation");
    let thumbnail_size = i64::from(config.metadata.thumbnails_max_size);
    let tiny_thumbnail_size = i64::from(config.metadata.thumbnails_tiny_size);
    let thumbnail_bound = thumbnail_size * thumbnail_size * 8 + 1_048_576;
    let tiny_thumbnail_bound = tiny_thumbnail_size * tiny_thumbnail_size * 8 + 1_048_576;
    assert_eq!(
        reserved_artifact_bytes,
        thumbnail_bound
            + tiny_thumbnail_bound
            + i64::from(original_dimensions.0) * i64::from(original_dimensions.1) * 16
            + 1_048_576
    );
    assert!(reserved_artifact_bytes < 512 * 1024 * 1024);
    drop(connection);
    momento_api::io::recovery::recover_generic_file_operations(&executors)
        .await
        .expect("metadata product cleanup");
    let terminal_state: String = pool
        .get()
        .expect("database after cleanup")
        .query_row(
            "SELECT state FROM file_operation_groups WHERE kind = 'metadata_artifacts'",
            [],
            |row| row.get(0),
        )
        .expect("terminal metadata product");
    assert_eq!(terminal_state, "cleaned");
}

#[tokio::test]
async fn metadata_references_the_canonical_original_for_every_photo_ai_task() {
    let pool = create_test_db();
    let photo_id = create_test_media(&pool, "classifier-preparation.jpg");
    let (executors, data_directory) = test_executor_handles_with_data_directory(pool.clone());
    let relative_path = format!("classifier-preparation-{photo_id}.jpg");
    let original_path = data_directory.join("originals").join(&relative_path);
    fs::create_dir_all(original_path.parent().expect("original parent")).expect("original parent");
    image::RgbImage::from_pixel(3000, 1000, image::Rgb([20, 40, 60]))
        .save(&original_path)
        .expect("photo fixture");
    let supplemental_path = original_path.with_file_name(format!(
        "{}.supplemental-metadata.json",
        original_path
            .file_name()
            .expect("filename")
            .to_string_lossy()
    ));
    fs::write(&supplemental_path, r#"{"description":"retained"}"#).expect("supplemental fixture");
    pool.get()
        .expect("database connection")
        .execute(
            "UPDATE media SET file_path = ?, import_state = 'imported' WHERE id = ?",
            rusqlite::params![relative_path, photo_id],
        )
        .expect("photo path");
    let claim_token = claim_metadata_job(&pool, &executors, photo_id).await;
    momento_api::processor::metadata::generate_media_metadata(
        &executors,
        photo_id,
        &claim_token,
        &crate::test_utils::test_config(),
        None,
    )
    .await
    .expect("metadata generation");

    let connection = pool.get().expect("database connection");
    let metadata_sources = connection
        .prepare("SELECT source_type, payload_json FROM media_metadata_sources WHERE media_id = ? ORDER BY source_type")
        .expect("metadata source query")
        .query_map([photo_id], |row| {
            Ok((row.get::<_, String>(0)?, row.get::<_, String>(1)?))
        })
        .expect("metadata source rows")
        .collect::<Result<Vec<_>, _>>()
        .expect("metadata sources");
    assert_eq!(metadata_sources.len(), 2);
    assert_eq!(metadata_sources[0].0, "exiftool");
    assert_eq!(metadata_sources[1].0, "supplemental_sidecar");
    assert!(metadata_sources[1].1.contains("retained"));
    let regenerated_content_hash: String = connection
        .query_row(
            "SELECT content_hash FROM media WHERE id = ?",
            [photo_id],
            |row| row.get(0),
        )
        .expect("regenerated content hash");
    assert_eq!(regenerated_content_hash.len(), 64);
    let ai_inputs = connection
        .prepare("SELECT task, storage_root, file_path, content_hash FROM media_ai_inputs WHERE media_id = ? ORDER BY task")
        .expect("AI input query")
        .query_map([photo_id], |row| {
            Ok((
                row.get::<_, String>(0)?,
                row.get::<_, String>(1)?,
                row.get::<_, String>(2)?,
                row.get::<_, String>(3)?,
            ))
        })
        .expect("AI input rows")
        .collect::<Result<Vec<_>, _>>()
        .expect("AI inputs");
    assert_eq!(ai_inputs.len(), 7);
    for (task, storage_root, input_path, content_hash) in ai_inputs {
        assert_eq!(storage_root, "originals", "{task} storage root");
        assert_eq!(input_path, relative_path, "{task} original path");
        assert_eq!(content_hash, regenerated_content_hash, "{task} hash");
    }
    assert!(supplemental_path.is_file());
}

#[tokio::test]
async fn video_preview_skips_unknown_first_audio_and_copies_default_aac() {
    let pool = create_test_db();
    let id = create_test_media(&pool, "multi-audio.bin");
    let (executors, directory) = test_executor_handles_with_data_directory(pool.clone());
    let original = directory.join("originals/multi-audio.bin");
    fs::create_dir_all(original.parent().unwrap()).unwrap();
    let generated = std::process::Command::new("ffmpeg")
        .args([
            "-y",
            "-f",
            "lavfi",
            "-i",
            "color=c=blue:s=64x32:d=1",
            "-f",
            "lavfi",
            "-i",
            "sine=frequency=440:duration=1",
            "-f",
            "lavfi",
            "-i",
            "sine=frequency=880:duration=1",
            "-map",
            "0:v",
            "-map",
            "1:a",
            "-map",
            "2:a",
            "-c:v",
            "libx265",
            "-x265-params",
            "pools=none:frame-threads=1:wpp=0:log-level=error",
            "-c:a:0",
            "pcm_s16le",
            "-c:a:1",
            "aac",
            "-ac:a:1",
            "2",
            "-disposition:a:0",
            "0",
            "-disposition:a:1",
            "default",
            "-f",
            "mov",
        ])
        .arg(&original)
        .output()
        .unwrap();
    assert!(
        generated.status.success(),
        "{}",
        String::from_utf8_lossy(&generated.stderr)
    );
    // Simulate an unsupported APAC sample entry without needing an APAC encoder.
    let mut bytes = fs::read(&original).unwrap();
    let entries = bytes
        .windows(4)
        .enumerate()
        .filter_map(|(i, b)| (b == b"sowt").then_some(i))
        .collect::<Vec<_>>();
    assert_eq!(entries.len(), 1);
    bytes[entries[0]..entries[0] + 4].copy_from_slice(b"apac");
    fs::write(&original, &bytes).unwrap();
    pool.get().unwrap().execute("UPDATE media SET file_path='multi-audio.bin', media_type='video', mime_type='application/octet-stream', import_state='imported' WHERE id=?", [id]).unwrap();
    let token = claim_metadata_job(&pool, &executors, id).await;
    momento_api::processor::metadata::generate_media_metadata(
        &executors,
        id,
        &token,
        &crate::test_utils::test_config(),
        None,
    )
    .await
    .unwrap();
    let path: String = pool
        .get()
        .unwrap()
        .query_row(
            "SELECT preview_path FROM media_metadata WHERE media_id=?",
            [id],
            |row| row.get(0),
        )
        .unwrap();
    let preview = directory.join("previews").join(path);
    let hashes = |path: &std::path::Path, selection: &str| {
        let output = std::process::Command::new("ffprobe")
            .args([
                "-v",
                "error",
                "-select_streams",
                selection,
                "-show_packets",
                "-show_data_hash",
                "sha256",
                "-show_entries",
                "packet=data_hash",
                "-of",
                "json",
            ])
            .arg(path)
            .output()
            .unwrap();
        assert!(output.status.success());
        let value: serde_json::Value = serde_json::from_slice(&output.stdout).unwrap();
        value["packets"]
            .as_array()
            .unwrap()
            .iter()
            .map(|p| p["data_hash"].as_str().unwrap().to_string())
            .collect::<Vec<_>>()
    };
    let audio = hashes(&original, "a:1");
    assert!(!audio.is_empty());
    assert_eq!(hashes(&preview, "a:0"), audio);
    assert!(hashes(&preview, "a:1").is_empty());
    assert_eq!(hashes(&preview, "v:0"), hashes(&original, "v:0"));
    assert_eq!(fs::read(&original).unwrap(), bytes);
}

#[tokio::test]
async fn video_preview_transcodes_incompatible_content_without_changing_original() {
    let pool = create_test_db();
    let media_id = create_test_media(&pool, "animation.MOV");
    let (executors, data_directory) = test_executor_handles_with_data_directory(pool.clone());
    let original_path = data_directory.join("originals/animation.mp4");
    fs::create_dir_all(original_path.parent().unwrap()).unwrap();
    let result = std::process::Command::new("ffmpeg")
        .args([
            "-y",
            "-f",
            "lavfi",
            "-i",
            "color=c=blue:s=64x32:d=1",
            "-c:v",
            "qtrle",
            "-threads",
            "1",
            "-f",
            "mov",
        ])
        .arg(&original_path)
        .output()
        .unwrap();
    assert!(
        result.status.success(),
        "{}",
        String::from_utf8_lossy(&result.stderr)
    );
    let original_bytes = fs::read(&original_path).unwrap();
    pool.get().unwrap().execute(
        "UPDATE media SET file_path = 'animation.mp4', media_type = 'video', mime_type = 'video/mp4', import_state = 'imported' WHERE id = ?",
        [media_id],
    ).unwrap();
    let token = claim_metadata_job(&pool, &executors, media_id).await;
    momento_api::processor::metadata::generate_media_metadata(
        &executors,
        media_id,
        &token,
        &crate::test_utils::test_config(),
        None,
    )
    .await
    .expect("incompatible content must be transcoded despite the MP4 name/MIME");
    assert_eq!(fs::read(&original_path).unwrap(), original_bytes);
    let preview: String = pool
        .get()
        .unwrap()
        .query_row(
            "SELECT preview_path FROM media_metadata WHERE media_id = ?",
            [media_id],
            |row| row.get(0),
        )
        .unwrap();
    let result = std::process::Command::new("ffprobe")
        .args(["-v", "error", "-show_streams", "-of", "json"])
        .arg(data_directory.join("previews").join(preview))
        .output()
        .unwrap();
    assert!(result.status.success());
    let value: serde_json::Value = serde_json::from_slice(&result.stdout).unwrap();
    assert_eq!(value["streams"][0]["codec_name"], "h264");
    assert_eq!(value["streams"][0]["pix_fmt"], "yuv420p");
    assert_eq!(value["streams"][0]["width"], 64);
    assert_eq!(value["streams"][0]["height"], 32);
}

#[tokio::test]
async fn metadata_reuses_one_unscaled_full_resolution_video_frame_for_ai() {
    assert_video_metadata(
        "mp4",
        "video/mp4",
        "mp4",
        "aac",
        "libx264",
        "yuv420p",
        false,
    )
    .await;
    assert_video_metadata(
        "MOV",
        "video/quicktime",
        "mov",
        "aac",
        "libx264",
        "yuv420p",
        true,
    )
    .await;
    assert_video_metadata("mp4", "video/mp4", "mov", "aac", "libx264", "yuv420p", true).await;
    assert_video_metadata(
        "MOV",
        "video/quicktime",
        "mp4",
        "aac",
        "libx264",
        "yuv420p",
        false,
    )
    .await;
    assert_video_metadata(
        "bin",
        "application/octet-stream",
        "mov",
        "pcm_s16le",
        "libx264",
        "yuv420p",
        true,
    )
    .await;
}

#[tokio::test]
async fn hevc_preview_copies_encoded_video_and_only_transcodes_pcm_audio() {
    assert_video_metadata(
        "bin",
        "application/octet-stream",
        "mov",
        "pcm_s16le",
        "libx265",
        "yuv420p",
        true,
    )
    .await;
    assert_video_metadata(
        "mp4",
        "video/mp4",
        "mov",
        "pcm_s16le",
        "libx265",
        "yuv420p10le",
        true,
    )
    .await;
    assert_video_metadata(
        "MOV",
        "video/quicktime",
        "mov",
        "aac",
        "libx265",
        "yuv420p",
        true,
    )
    .await;
    assert_video_metadata(
        "MOV",
        "video/quicktime",
        "mp4",
        "aac",
        "libx265",
        "yuv420p",
        false,
    )
    .await;
}

#[tokio::test]
async fn full_range_video_preview_preserves_packets_and_color_range() {
    for encoder in ["libx264", "libx265"] {
        assert_video_metadata(
            "bin",
            "application/octet-stream",
            "mov",
            "pcm_s16le",
            encoder,
            "yuvj420p",
            true,
        )
        .await;
        assert_video_metadata(
            "MOV",
            "video/quicktime",
            "mov",
            "aac",
            encoder,
            "yuvj420p",
            true,
        )
        .await;
        assert_video_metadata(
            "MOV",
            "video/quicktime",
            "mp4",
            "aac",
            encoder,
            "yuvj420p",
            false,
        )
        .await;
    }
}

async fn assert_video_metadata(
    extension: &str,
    mime: &str,
    container: &str,
    audio_codec: &str,
    video_encoder: &str,
    pixels: &str,
    expects_preview: bool,
) {
    let pool = create_test_db();
    let media_id = create_test_media(&pool, "full-resolution-frame.mp4");
    let (executors, data_directory) = test_executor_handles_with_data_directory(pool.clone());
    let ai_directory = data_directory
        .join("previews")
        .join("ai")
        .join(media_id.to_string());
    if ai_directory.exists() {
        fs::remove_dir_all(&ai_directory).expect("remove stale AI fixture directory");
    }
    let relative_path = format!("full-resolution-frame-{media_id}.{extension}");
    let original_path = data_directory.join("originals").join(&relative_path);
    fs::create_dir_all(original_path.parent().expect("original parent")).expect("original parent");
    let mut command = std::process::Command::new("ffmpeg");
    command.args([
        "-y",
        "-f",
        "lavfi",
        "-i",
        "color=c=blue:s=64x32:d=1",
        "-f",
        "lavfi",
        "-i",
        "sine=frequency=440:duration=1",
        "-pix_fmt",
        if pixels == "yuvj420p" {
            "yuv420p"
        } else {
            pixels
        },
        "-c:v",
        video_encoder,
        "-threads",
        "1",
        "-c:a",
        audio_codec,
        "-f",
        container,
    ]);
    if pixels == "yuvj420p" {
        command.args(["-color_range", "pc"]);
    }
    if video_encoder == "libx265" {
        command.args([
            "-x265-params",
            if pixels == "yuvj420p" {
                "pools=none:frame-threads=1:wpp=0:log-level=error:range=full"
            } else {
                "pools=none:frame-threads=1:wpp=0:log-level=error"
            },
        ]);
    }
    let ffmpeg = command
        .arg(&original_path)
        .output()
        .expect("video fixture command");
    assert!(
        ffmpeg.status.success(),
        "video fixture: {}",
        String::from_utf8_lossy(&ffmpeg.stderr)
    );
    pool.get()
        .expect("database connection")
        .execute(
            "UPDATE media SET file_path = ?, media_type = 'video', mime_type = ?, import_state = 'imported' WHERE id = ?",
            rusqlite::params![relative_path, mime, media_id],
        )
        .expect("video media");
    let claim_token = claim_metadata_job(&pool, &executors, media_id).await;
    momento_api::processor::metadata::generate_media_metadata(
        &executors,
        media_id,
        &claim_token,
        &crate::test_utils::test_config(),
        None,
    )
    .await
    .expect("video metadata generation");
    let preview: Option<String> = pool
        .get()
        .unwrap()
        .query_row(
            "SELECT preview_path FROM media_metadata WHERE media_id = ?",
            [media_id],
            |row| row.get(0),
        )
        .unwrap();
    if expects_preview {
        let preview = preview.expect("MOV requires MP4 playback preview");
        assert!(preview.ends_with("preview.mp4"));
        let preview_path = data_directory.join("previews").join(preview);
        let probe = std::process::Command::new("ffprobe")
            .args([
                "-v",
                "error",
                "-show_entries",
                "stream=codec_name,codec_tag_string,pix_fmt,color_range,width,height",
                "-of",
                "json",
            ])
            .arg(&preview_path)
            .output()
            .unwrap();
        assert!(probe.status.success());
        let info: serde_json::Value = serde_json::from_slice(&probe.stdout).unwrap();
        assert_eq!(
            info["streams"][0]["codec_name"],
            if video_encoder == "libx265" {
                "hevc"
            } else {
                "h264"
            }
        );
        assert_eq!(info["streams"][0]["pix_fmt"], pixels);
        if pixels == "yuvj420p" {
            assert_eq!(
                info["streams"][0]["color_range"], "pc",
                "stream copy must preserve full range"
            );
        }
        if video_encoder == "libx265" {
            assert_eq!(info["streams"][0]["codec_tag_string"], "hvc1");
        }
        assert_eq!(info["streams"][0]["width"], 64);
        assert_eq!(info["streams"][0]["height"], 32);
        assert_eq!(info["streams"][1]["codec_name"], "aac");
        // Same codecs/dimensions alone would also pass after lossy transcoding.
        // Compare every encoded audio/video packet to prove this is stream copy.
        let packet_hashes = |path: &std::path::Path| {
            let result = std::process::Command::new("ffprobe")
                .args([
                    "-v",
                    "error",
                    "-show_packets",
                    "-show_data_hash",
                    "sha256",
                    "-show_entries",
                    "packet=stream_index,data_hash",
                    "-of",
                    "json",
                ])
                .arg(path)
                .output()
                .unwrap();
            assert!(result.status.success());
            let value: serde_json::Value = serde_json::from_slice(&result.stdout).unwrap();
            (0..2)
                .map(|index| {
                    value["packets"]
                        .as_array()
                        .unwrap()
                        .iter()
                        .filter(|packet| packet["stream_index"] == index)
                        .map(|packet| packet["data_hash"].as_str().unwrap().to_string())
                        .collect::<Vec<_>>()
                })
                .collect::<Vec<_>>()
        };
        let original_packets = packet_hashes(&original_path);
        assert!(original_packets.iter().all(|packets| !packets.is_empty()));
        let preview_packets = packet_hashes(&preview_path);
        assert_eq!(
            preview_packets[0], original_packets[0],
            "compatible video must not be transcoded even when audio is"
        );
        if audio_codec == "aac" {
            assert_eq!(preview_packets[1], original_packets[1]);
        } else {
            assert!(!preview_packets[1].is_empty());
            assert_ne!(preview_packets[1], original_packets[1]);
        }
    } else {
        assert!(preview.is_none(), "MP4 must not be transcoded");
    }
    let canonical_original_hash: String = pool
        .get()
        .expect("database connection")
        .query_row(
            "SELECT content_hash FROM media WHERE id = ?",
            [media_id],
            |row| row.get(0),
        )
        .expect("video original hash");
    let video_dimensions: (i32, i32) = pool
        .get()
        .expect("database connection")
        .query_row(
            "SELECT width, height FROM media_metadata WHERE media_id = ?",
            [media_id],
            |row| Ok((row.get(0)?, row.get(1)?)),
        )
        .expect("video metadata dimensions");
    assert_eq!(video_dimensions, (64, 32));
    let thumbnail_path: String = pool
        .get()
        .expect("database")
        .query_row(
            "SELECT thumbnail_path FROM media_metadata WHERE media_id = ?",
            [media_id],
            |row| row.get(0),
        )
        .expect("video thumbnail");
    assert_tiny_is_derived_from_thumbnail(
        &executors,
        &data_directory,
        &thumbnail_path,
        &crate::test_utils::test_config(),
    )
    .await;

    momento_api::processor::metadata::generate_media_metadata(
        &executors,
        media_id,
        &claim_token,
        &crate::test_utils::test_config(),
        None,
    )
    .await
    .expect("repeated video metadata generation");

    let connection = pool.get().expect("database connection");
    let ffprobe_source_count: i64 = connection
        .query_row(
            "SELECT COUNT(*) FROM media_metadata_sources WHERE media_id = ? AND source_type = 'ffprobe' AND json_valid(payload_json)",
            [media_id],
            |row| row.get(0),
        )
        .expect("ffprobe source count");
    assert_eq!(ffprobe_source_count, 1);
    let inputs = connection
        .prepare("SELECT storage_root, file_path, mime_type, input_kind, frame_timestamp_ms FROM media_ai_inputs WHERE media_id = ? ORDER BY task")
        .expect("video AI input query")
        .query_map([media_id], |row| {
            Ok((
                row.get::<_, String>(0)?,
                row.get::<_, String>(1)?,
                row.get::<_, String>(2)?,
                row.get::<_, String>(3)?,
                row.get::<_, Option<i64>>(4)?,
            ))
        })
        .expect("video AI input rows")
        .collect::<Result<Vec<_>, _>>()
        .expect("video AI inputs");
    assert_eq!(inputs.len(), 5);
    let expected_relative_path = inputs
        .first()
        .map(|(_, file_path, _, _, _)| file_path.clone())
        .expect("shared video frame path");
    assert_eq!(
        expected_relative_path,
        format!("ai/{media_id}/frames/{canonical_original_hash}.png")
    );
    for (storage_root, file_path, mime_type, input_kind, timestamp) in inputs {
        assert_eq!(storage_root, "previews");
        assert_eq!(file_path, expected_relative_path);
        assert_eq!(mime_type, "image/png");
        assert_eq!(input_kind, "video_frame");
        assert_eq!(timestamp, Some(0));
    }
    let frame = image::open(data_directory.join("previews").join(expected_relative_path))
        .expect("video frame");
    assert_eq!((frame.width(), frame.height()), (64, 32));
    let frame_count = fs::read_dir(ai_directory.join("frames"))
        .expect("video frame directory")
        .filter_map(Result::ok)
        .filter(|entry| entry.path().is_file())
        .count();
    assert_eq!(frame_count, 1);
}

#[tokio::test]
async fn metadata_rejects_an_original_without_an_image_mime_type() {
    let pool = create_test_db();
    let media_id = create_test_media(&pool, "unsupported-original.jpg");
    let (executors, data_directory) = test_executor_handles_with_data_directory(pool.clone());
    let relative_path = format!("unsupported-original-{media_id}.jpg");
    let original_path = data_directory.join("originals").join(&relative_path);
    fs::create_dir_all(original_path.parent().expect("original parent")).expect("original parent");
    image::RgbImage::from_pixel(16, 16, image::Rgb([1, 2, 3]))
        .save(&original_path)
        .expect("photo fixture");
    pool.get()
        .expect("database connection")
        .execute(
            "UPDATE media SET file_path = ?, mime_type = 'application/octet-stream', import_state = 'imported' WHERE id = ?",
            rusqlite::params![relative_path, media_id],
        )
        .expect("unsupported media MIME");
    let claim_token = claim_metadata_job(&pool, &executors, media_id).await;
    let error = momento_api::processor::metadata::generate_media_metadata(
        &executors,
        media_id,
        &claim_token,
        &crate::test_utils::test_config(),
        None,
    )
    .await
    .expect_err("unsupported original should fail");

    assert!(
        error.to_string().contains("supported image MIME type"),
        "{error}"
    );
    let input_count: i64 = pool
        .get()
        .expect("database connection")
        .query_row(
            "SELECT COUNT(*) FROM media_ai_inputs WHERE media_id = ?",
            [media_id],
            |row| row.get(0),
        )
        .expect("AI input count");
    assert_eq!(input_count, 0);
    let persisted_metadata: (Option<i32>, Option<String>) = pool
        .get()
        .expect("database connection")
        .query_row(
            "SELECT width, thumbnail_path FROM media_metadata WHERE media_id = ?",
            [media_id],
            |row| Ok((row.get(0)?, row.get(1)?)),
        )
        .expect("persisted metadata");
    let source_count: i64 = pool
        .get()
        .expect("database connection")
        .query_row(
            "SELECT COUNT(*) FROM media_metadata_sources WHERE media_id = ?",
            [media_id],
            |row| row.get(0),
        )
        .expect("metadata source count");
    assert_eq!(persisted_metadata, (Some(1920), None));
    assert_eq!(source_count, 0, "sources must not commit without AI inputs");
}

async fn load_supplemental_fixture(
    media_path: &str,
    sidecars: &[(&str, &str)],
) -> Option<ParsedSupplementalMetadata> {
    let pool = create_test_db();
    momento_api::database::init_database(&pool.get().expect("schema connection")).expect("schema");
    let (executors, data_directory) = test_executor_handles_with_data_directory(pool);
    for (path, contents) in sidecars {
        let absolute = data_directory.join("originals").join(path);
        if let Some(parent) = absolute.parent() {
            fs::create_dir_all(parent).expect("sidecar parent");
        }
        fs::write(absolute, contents).expect("sidecar fixture");
    }
    load_supplemental_metadata_storage(
        &executors,
        StorageRootId::Originals,
        &NormalizedStoragePath::parse(media_path).expect("media path"),
    )
    .await
    .expect("load supplemental metadata")
}

#[tokio::test]
async fn loads_google_photos_supplemental_metadata() {
    let data = load_supplemental_fixture(
        "IMG_2373.HEIC",
        &[(
            "IMG_2373.HEIC.supplemental-metadata.json",
            r#"{
            "photoTakenTime": {"timestamp": "1530569813"},
            "geoData": {"latitude": 40.759, "longitude": -73.9859, "altitude": 303.0}
        }"#,
        )],
    )
    .await
    .expect("Sidecar should load");
    let mut metadata = MediaMetadata::default();
    apply_supplemental_metadata(&mut metadata, &data);

    assert_eq!(
        metadata.date_taken,
        Utc.timestamp_opt(1530569813, 0).single()
    );
    assert_eq!(metadata.gps_latitude, Some(40.759));
    assert_eq!(metadata.gps_longitude, Some(-73.9859));
    assert_eq!(metadata.gps_altitude, Some(303.0));
}

#[tokio::test]
async fn finds_numbered_supplemental_metadata_sidecar() {
    assert!(load_supplemental_fixture(
        "Snapseed(10).heic",
        &[("Snapseed.heic.supplemental-metadata(10).json", "{}")],
    )
    .await
    .is_some());
}

#[tokio::test]
async fn unnumbered_media_does_not_claim_a_numbered_sidecar() {
    assert!(load_supplemental_fixture(
        "Snapseed.heic",
        &[("Snapseed.heic.supplemental-metadata(10).json", "{}")],
    )
    .await
    .is_none());
}

#[tokio::test]
async fn numbered_and_unnumbered_media_load_their_own_sidecars() {
    let sidecars = [
        (
            "photo.jpg.supplemental-metadata.json",
            r#"{"description":"first"}"#,
        ),
        (
            "photo.jpg.supplemental-metadata(2).json",
            r#"{"description":"second"}"#,
        ),
    ];
    assert_eq!(
        load_supplemental_fixture("photo.jpg", &sidecars)
            .await
            .and_then(|value| value.description),
        Some("first".to_string())
    );
    assert_eq!(
        load_supplemental_fixture("photo(2).jpg", &sidecars)
            .await
            .and_then(|value| value.description),
        Some("second".to_string())
    );
}

#[tokio::test]
async fn finds_takeout_truncated_numbered_sidecar() {
    assert!(load_supplemental_fixture(
        "1234567890123456789012345678901234567890(2).jpg",
        &[(
            "1234567890123456789012345678901234567890.jpg.s(2).json",
            "{}",
        )],
    )
    .await
    .is_some());
}

#[tokio::test]
async fn does_not_find_sidecar_outside_media_directory() {
    assert!(load_supplemental_fixture(
        ".processing/IMG_2373.HEIC",
        &[("IMG_2373.HEIC.supplemental-metadata.json", "{}")],
    )
    .await
    .is_none());
}

#[test]
fn supplemental_metadata_overrides_present_embedded_values() {
    let data = supplemental_metadata(
        Utc.timestamp_opt(1530569813, 0).single(),
        Some(40.759),
        Some(-73.9859),
        Some(303.0),
        Some("updated keywords"),
    );
    let mut metadata = MediaMetadata {
        date_taken: Utc.timestamp_opt(1, 0).single(),
        gps_latitude: Some(1.0),
        gps_longitude: Some(2.0),
        gps_altitude: Some(3.0),
        location_city: Some("Old city".to_string()),
        location_state: Some("Old state".to_string()),
        location_country: Some("Old country".to_string()),
        keywords: Some("old keywords".to_string()),
        ..MediaMetadata::default()
    };

    apply_supplemental_metadata(&mut metadata, &data);

    assert_eq!(
        metadata.date_taken,
        Utc.timestamp_opt(1530569813, 0).single()
    );
    assert_eq!(metadata.gps_latitude, Some(40.759));
    assert_eq!(metadata.gps_longitude, Some(-73.9859));
    assert_eq!(metadata.gps_altitude, Some(303.0));
    assert_eq!(metadata.location_city, None);
    assert_eq!(metadata.location_state, None);
    assert_eq!(metadata.location_country, None);
    assert_eq!(metadata.keywords.as_deref(), Some("updated keywords"));
}

#[test]
fn supplemental_metadata_uses_geo_data_when_exif_coordinates_are_zero() {
    let data = supplemental_metadata(None, Some(40.759), Some(-73.9859), None, None);
    let mut metadata = MediaMetadata::default();

    apply_supplemental_metadata(&mut metadata, &data);

    assert_eq!(metadata.gps_latitude, Some(40.759));
    assert_eq!(metadata.gps_longitude, Some(-73.9859));
}

#[test]
fn supplemental_metadata_replaces_zero_embedded_coordinates() {
    let data = supplemental_metadata(None, Some(40.759), Some(-73.9859), None, None);
    let mut metadata = MediaMetadata {
        gps_latitude: Some(0.0),
        gps_longitude: Some(0.0),
        ..MediaMetadata::default()
    };

    apply_supplemental_metadata(&mut metadata, &data);

    assert_eq!(metadata.gps_latitude, Some(40.759));
    assert_eq!(metadata.gps_longitude, Some(-73.9859));
}

#[test]
fn zero_gps_coordinates_are_normalized_to_missing() {
    let mut metadata = MediaMetadata {
        gps_latitude: Some(0.0),
        gps_longitude: Some(0.0),
        ..MediaMetadata::default()
    };

    momento_api::processor::metadata::normalize_gps_coordinates(&mut metadata);

    assert_eq!(metadata.gps_latitude, None);
    assert_eq!(metadata.gps_longitude, None);
}

#[test]
fn supplemental_metadata_ignores_zero_coordinate_components() {
    let data = supplemental_metadata(None, None, None, None, None);
    let mut metadata = MediaMetadata::default();

    apply_supplemental_metadata(&mut metadata, &data);

    assert_eq!(metadata.gps_latitude, None);
    assert_eq!(metadata.gps_longitude, None);
}

fn supplemental_metadata(
    date_taken: Option<chrono::DateTime<Utc>>,
    gps_latitude: Option<f64>,
    gps_longitude: Option<f64>,
    gps_altitude: Option<f64>,
    description: Option<&str>,
) -> ParsedSupplementalMetadata {
    ParsedSupplementalMetadata {
        payload_json: "{}".to_string(),
        date_taken,
        gps_latitude,
        gps_longitude,
        gps_altitude,
        description: description.map(str::to_string),
    }
}

#[tokio::test]
async fn metadata_claims_are_exclusive_without_live_time_based_reclaim() {
    let pool = create_test_db();
    let media_id = create_test_media(&pool, "claim.jpg");
    let connection = pool.get().expect("connection");
    connection
        .execute(
            "INSERT INTO media_metadata_jobs (media_id, status) VALUES (?, 'queued')",
            [media_id],
        )
        .expect("job");
    drop(connection);
    let executors = crate::test_utils::test_executor_handles(pool.clone());
    assert_eq!(
        executors
            .sqlite
            .claim_metadata_job_durable(None)
            .await
            .expect("first claim")
            .map(|claim| claim.media_id),
        Some(media_id)
    );
    assert_eq!(
        executors
            .sqlite
            .claim_metadata_job_durable(None)
            .await
            .expect("second claim"),
        None
    );
    assert_eq!(
        executors
            .sqlite
            .claim_metadata_job_durable(None)
            .await
            .expect("still claimed"),
        None
    );
}

#[tokio::test]
async fn stale_metadata_claim_cannot_finish_a_new_owner() {
    let pool = create_test_db();
    let media_id = create_test_media(&pool, "stale-claim.jpg");
    pool.get()
        .expect("connection")
        .execute(
            "INSERT INTO media_metadata_jobs (media_id, status) VALUES (?, 'queued')",
            [media_id],
        )
        .expect("job");
    let executors = crate::test_utils::test_executor_handles(pool.clone());
    let first_claim = executors
        .sqlite
        .claim_metadata_job_durable(None)
        .await
        .expect("first claim")
        .expect("claimed job");
    assert_eq!(
        executors
            .sqlite
            .recover_metadata_claims_durable()
            .await
            .expect("recover claim"),
        1
    );
    let second_claim = executors
        .sqlite
        .claim_metadata_job_durable(None)
        .await
        .expect("second claim")
        .expect("reclaimed job");

    let stale = executors
        .sqlite
        .finish_metadata_job_durable(momento_api::database::operations::FinishMetadataJob {
            media_id,
            claim_token: first_claim.claim_token,
            outcome: momento_api::database::operations::MetadataOutcome::Completed,
        })
        .await;

    assert!(stale.is_err());
    let active_token: String = pool
        .get()
        .expect("connection")
        .query_row(
            "SELECT claim_token FROM media_metadata_jobs WHERE media_id = ? AND status = 'processing'",
            [media_id],
            |row| row.get(0),
        )
        .expect("active token");
    assert_eq!(active_token, second_claim.claim_token);
}

#[tokio::test]
async fn startup_recovery_settles_a_cancelling_metadata_claim_without_requeueing_it() {
    let pool = create_test_db();
    let media_id = create_test_media(&pool, "cancelling-claim.jpg");
    let claim_token = "00000000-0000-0000-0000-000000000043";
    pool.get()
        .expect("connection")
        .execute(
            "INSERT INTO media_metadata_jobs (media_id, status, claim_token, claimed_at) VALUES (?, 'cancelling', ?, datetime('now'))",
            rusqlite::params![media_id, claim_token],
        )
        .expect("cancelling job");
    let executors = crate::test_utils::test_executor_handles(pool.clone());

    assert_eq!(
        executors
            .sqlite
            .recover_metadata_claims_durable()
            .await
            .expect("recover cancelling claim"),
        1
    );
    assert_eq!(
        pool.get()
            .expect("connection")
            .query_row(
                "SELECT status FROM media_metadata_jobs WHERE media_id = ?",
                [media_id],
                |row| row.get::<_, String>(0),
            )
            .expect("recovered status"),
        "cancelled"
    );
    assert_eq!(
        executors
            .sqlite
            .claim_metadata_job_durable(None)
            .await
            .expect("claim after cancellation"),
        None
    );
}

#[tokio::test]
async fn startup_recovery_preserves_reruns_requested_after_cancellation() {
    let pool = create_test_db();
    let media_id = create_test_media(&pool, "recover-cancelled-rerun.jpg");
    let connection = pool.get().expect("connection");
    connection
        .execute(
            "INSERT INTO media_metadata_jobs (media_id, status, claim_token, claimed_at, attempts, last_error) VALUES (?, 'cancelling', ?, datetime('now'), 3, 'previous failure')",
            rusqlite::params![media_id, "00000000-0000-0000-0000-000000000045"],
        )
        .expect("cancelling job");
    connection
        .execute(
            momento_api::database::queries::metadata_jobs::REQUEST_RERUN,
            [media_id],
        )
        .expect("new generation request");
    drop(connection);

    let executors = crate::test_utils::test_executor_handles(pool.clone());
    assert_eq!(
        executors
            .sqlite
            .recover_metadata_claims_durable()
            .await
            .expect("recover"),
        1
    );
    let recovered = pool.get().expect("connection").query_row(
        "SELECT status, claim_token, rerun_requested, attempts, completed_at, last_error FROM media_metadata_jobs WHERE media_id = ?",
        [media_id],
        |row| Ok((
            row.get::<_, String>(0)?,
            row.get::<_, Option<String>>(1)?,
            row.get::<_, i64>(2)?,
            row.get::<_, i64>(3)?,
            row.get::<_, Option<String>>(4)?,
            row.get::<_, Option<String>>(5)?,
        )),
    ).expect("recovered job");
    assert_eq!(recovered, ("queued".to_string(), None, 0, 0, None, None));
    let claim = executors
        .sqlite
        .claim_metadata_job_durable(None)
        .await
        .expect("claim requested generation")
        .expect("queued generation");
    assert_eq!(claim.media_id, media_id);
}

#[tokio::test]
async fn a_new_rerun_request_after_cancellation_is_not_lost() {
    let pool = create_test_db();
    let media_id = create_test_media(&pool, "cancelled-rerun.jpg");
    let claim_token = "00000000-0000-0000-0000-000000000044";
    let connection = pool.get().expect("connection");
    connection
        .execute(
            "INSERT INTO media_metadata_jobs (media_id, status, claim_token, claimed_at) VALUES (?, 'cancelling', ?, datetime('now'))",
            rusqlite::params![media_id, claim_token],
        )
        .expect("cancelling job");
    connection
        .execute(
            momento_api::database::queries::metadata_jobs::REQUEST_RERUN,
            [media_id],
        )
        .expect("request rerun");
    drop(connection);
    let executors = crate::test_utils::test_executor_handles(pool.clone());

    executors
        .sqlite
        .finish_metadata_job_durable(momento_api::database::operations::FinishMetadataJob {
            media_id,
            claim_token: claim_token.to_string(),
            outcome: momento_api::database::operations::MetadataOutcome::Failed {
                error: "cancelled work stopped".to_string(),
                retryable: true,
            },
        })
        .await
        .expect("settle cancelled attempt");
    assert_eq!(
        pool.get()
            .expect("connection")
            .query_row(
                "SELECT status FROM media_metadata_jobs WHERE media_id = ?",
                [media_id],
                |row| row.get::<_, String>(0),
            )
            .expect("rerun status"),
        "queued"
    );
}

#[tokio::test]
async fn metadata_rerun_requested_during_processing_runs_after_current_attempt() {
    let pool = create_test_db();
    let media_id = create_test_media(&pool, "rerun-request.jpg");
    let connection = pool.get().expect("connection");
    connection
        .execute(
            "INSERT INTO media_metadata_jobs (media_id, status) VALUES (?, 'queued')",
            [media_id],
        )
        .expect("queued job");
    drop(connection);
    let executors = crate::test_utils::test_executor_handles(pool.clone());
    let claim = executors
        .sqlite
        .claim_metadata_job_durable(None)
        .await
        .expect("claim")
        .expect("claimed job");
    let connection = pool.get().expect("connection");
    connection
        .execute(
            momento_api::database::queries::metadata_jobs::REQUEST_RERUN,
            [media_id],
        )
        .expect("request rerun");
    let processing_state: (String, i64) = connection
        .query_row(
            "SELECT status, rerun_requested FROM media_metadata_jobs WHERE media_id = ?",
            [media_id],
            |row| Ok((row.get(0)?, row.get(1)?)),
        )
        .expect("processing state");
    assert_eq!(processing_state, ("processing".to_string(), 1));
    drop(connection);

    executors
        .sqlite
        .finish_metadata_job_durable(momento_api::database::operations::FinishMetadataJob {
            media_id,
            claim_token: claim.claim_token,
            outcome: momento_api::database::operations::MetadataOutcome::Completed,
        })
        .await
        .expect("finish current attempt");
    let queued_state: (String, i64, i64) = pool
        .get()
        .expect("connection")
        .query_row(
            "SELECT status, rerun_requested, attempts FROM media_metadata_jobs WHERE media_id = ?",
            [media_id],
            |row| Ok((row.get(0)?, row.get(1)?, row.get(2)?)),
        )
        .expect("queued state");
    assert_eq!(queued_state, ("queued".to_string(), 0, 0));
}

#[tokio::test]
async fn metadata_claims_drain_the_entire_eligible_queue() {
    let pool = create_test_db();
    let media_ids = (0..65)
        .map(|index| create_test_media(&pool, &format!("queued-{index}.jpg")))
        .collect::<Vec<_>>();
    let connection = pool.get().expect("connection");
    for media_id in &media_ids {
        connection
            .execute(
                "INSERT INTO media_metadata_jobs (media_id, status) VALUES (?, 'queued')",
                [media_id],
            )
            .expect("job");
    }
    drop(connection);
    let executors = crate::test_utils::test_executor_handles(pool.clone());

    let mut claimed_ids = Vec::new();
    while let Some(media_id) = executors
        .sqlite
        .claim_metadata_job_durable(None)
        .await
        .expect("claim")
    {
        claimed_ids.push(media_id.media_id);
    }

    assert_eq!(claimed_ids, media_ids);
}

#[tokio::test]
async fn transient_metadata_failures_retry_without_attempt_limit() {
    let pool = create_test_db();
    let media_id = create_test_media(&pool, "retry.jpg");
    let connection = pool.get().expect("connection");
    connection
        .execute(
            "INSERT INTO media_metadata_jobs (media_id, status) VALUES (?, 'queued')",
            [media_id],
        )
        .expect("job");
    drop(connection);
    let executors = crate::test_utils::test_executor_handles(pool.clone());
    let first_claim = executors
        .sqlite
        .claim_metadata_job_durable(None)
        .await
        .expect("claim")
        .expect("claimed job");
    executors
        .sqlite
        .finish_metadata_job_durable(momento_api::database::operations::FinishMetadataJob {
            media_id,
            claim_token: first_claim.claim_token,
            outcome: momento_api::database::operations::MetadataOutcome::Failed {
                error: "temporary failure".to_string(),
                retryable: true,
            },
        })
        .await
        .expect("retry");
    let connection = pool.get().expect("connection");
    let first_status: String = connection
        .query_row(
            "SELECT status FROM media_metadata_jobs WHERE media_id = ?",
            [media_id],
            |row| row.get(0),
        )
        .expect("status");
    assert_eq!(first_status, "queued");
    let retry_delay = executors
        .sqlite
        .load_next_metadata_job_delay_durable()
        .await
        .expect("metadata retry deadline")
        .expect("future metadata retry");
    assert!(retry_delay <= std::time::Duration::from_secs(30));
    assert!(retry_delay >= std::time::Duration::from_secs(1));
    connection
        .execute(
            "UPDATE media_metadata_jobs SET available_at = datetime('now') WHERE media_id = ?",
            [media_id],
        )
        .expect("make retry available");
    drop(connection);
    let second_claim = executors
        .sqlite
        .claim_metadata_job_durable(None)
        .await
        .expect("claim")
        .expect("claimed retry");
    executors
        .sqlite
        .finish_metadata_job_durable(momento_api::database::operations::FinishMetadataJob {
            media_id,
            claim_token: second_claim.claim_token,
            outcome: momento_api::database::operations::MetadataOutcome::Failed {
                error: "another temporary failure".to_string(),
                retryable: true,
            },
        })
        .await
        .expect("terminal");
    let connection = pool.get().expect("connection");
    let final_status: String = connection
        .query_row(
            "SELECT status FROM media_metadata_jobs WHERE media_id = ?",
            [media_id],
            |row| row.get(0),
        )
        .expect("status");
    assert_eq!(final_status, "queued");
}
