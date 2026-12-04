use crate::test_utils::{create_test_db, test_executor_handles_with_data_directory, QOI_FIXTURE};
use momento_api::config::MediaProcessConfig;
use momento_api::io::file::{NormalizedStoragePath, StorageRootId};
use momento_api::processor::thumbnails::{
    generate_image_preview, generate_image_thumbnail, generate_video_thumbnail_prepared,
    jpeg_thumbnail_decode_arguments, ArtifactPublicationOwner, StorageMediaFile,
};

fn test_media_runtime() -> (momento_api::runtime::ExecutorHandles, std::path::PathBuf) {
    let pool = create_test_db();
    momento_api::database::init_database(&pool.get().expect("schema connection")).expect("schema");
    test_executor_handles_with_data_directory(pool)
}

fn storage_file(storage_root: StorageRootId, path: &str) -> StorageMediaFile {
    StorageMediaFile {
        storage_root,
        path: NormalizedStoragePath::parse(path).expect("normalized storage path"),
    }
}

#[test]
fn jpeg_decode_hint_keeps_twice_the_thumbnail_resolution_without_overflow() {
    for (size, expected) in [
        (400, "jpeg:size=800x800"),
        (48, "jpeg:size=96x96"),
        (u32::MAX, "jpeg:size=8589934590x8589934590"),
    ] {
        let args = jpeg_thumbnail_decode_arguments(size);
        assert_eq!(args[0], "-define");
        assert_eq!(args[1], expected);
    }
}

#[tokio::test]
async fn thumbnail_decode_hint_preserves_crop_chain_and_full_resolution_preview() {
    let (executors, data_directory) = test_media_runtime();
    let config = MediaProcessConfig::default();
    for (name, width, height) in [
        ("panorama.jpg", 2400, 600),
        ("portrait.jpg", 600, 2400),
        ("non-jpeg.png", 2400, 600),
    ] {
        let original = data_directory.join("originals").join(name);
        image::RgbImage::from_fn(width, height, |x, y| {
            image::Rgb([(x % 251) as u8, (y % 251) as u8, 90])
        })
        .save(&original)
        .expect("source fixture");
        let original_bytes = std::fs::read(&original).unwrap();
        let source = storage_file(StorageRootId::Originals, name);
        let thumbnail = storage_file(StorageRootId::Thumbnails, &format!("{name}.jpg"));
        let tiny = storage_file(StorageRootId::TinyThumbnails, &format!("{name}.jpg"));
        generate_image_thumbnail(
            &executors,
            &source,
            &thumbnail,
            400,
            85,
            &config,
            ArtifactPublicationOwner::JournalGroup,
            None,
        )
        .await
        .expect("thumbnail");
        if name.ends_with(".jpg") {
            let expected = std::process::Command::new("magick")
                .args(["-define", "jpeg:size=800x800"])
                .arg(&original)
                .args([
                    "-auto-orient",
                    "-thumbnail",
                    "400x400^",
                    "-gravity",
                    "center",
                    "-extent",
                    "400x400",
                    "-strip",
                    "-quality",
                    "85",
                    "jpg:-",
                ])
                .env("MAGICK_TEMPORARY_PATH", data_directory.join("tmp"))
                .output()
                .expect("reference JPEG downsample");
            assert!(
                expected.status.success(),
                "{}",
                String::from_utf8_lossy(&expected.stderr)
            );
            let expected_pixels = image::load_from_memory(&expected.stdout).unwrap().to_rgb8();
            let actual_pixels = image::open(
                data_directory
                    .join("thumbnails")
                    .join(format!("{name}.jpg")),
            )
            .unwrap()
            .to_rgb8();
            assert_eq!(
                actual_pixels, expected_pixels,
                "thumbnail must use decoder hint before input"
            );
        }
        generate_image_thumbnail(
            &executors,
            &thumbnail,
            &tiny,
            48,
            85,
            &config,
            ArtifactPublicationOwner::JournalGroup,
            None,
        )
        .await
        .expect("tiny from thumbnail");
        for (directory, size) in [("thumbnails", 400), ("thumbnails_tiny", 48)] {
            let image =
                image::open(data_directory.join(directory).join(format!("{name}.jpg"))).unwrap();
            assert_eq!((image.width(), image.height()), (size, size));
        }
        let preview = storage_file(StorageRootId::Previews, &format!("{name}.jpg"));
        generate_image_preview(
            &executors,
            &source,
            &preview,
            width.max(height),
            85,
            &config,
            ArtifactPublicationOwner::JournalGroup,
            None,
        )
        .await
        .expect("full-resolution preview");
        let image =
            image::open(data_directory.join("previews").join(format!("{name}.jpg"))).unwrap();
        assert_eq!((image.width(), image.height()), (width, height));
        assert_eq!(std::fs::read(original).unwrap(), original_bytes);
    }
}

#[tokio::test]
async fn image_preview_preserves_aspect_ratio_within_the_size_bound() {
    let (executors, data_directory) = test_media_runtime();
    let source_file = storage_file(StorageRootId::Originals, "source.png");
    let output_file = storage_file(StorageRootId::Previews, "nested/place.jpg");
    let source = data_directory.join("originals/source.png");
    let output = data_directory.join("previews/nested/place.jpg");
    image::RgbImage::from_pixel(600, 400, image::Rgb([40, 80, 120]))
        .save(&source)
        .expect("source image");
    let process_config = MediaProcessConfig::default();

    generate_image_preview(
        &executors,
        &source_file,
        &output_file,
        300,
        85,
        &process_config,
        ArtifactPublicationOwner::JournalGroup,
        None,
    )
    .await
    .expect("image preview");

    let preview = image::open(output).expect("generated preview");
    assert_eq!((preview.width(), preview.height()), (300, 200));
}

#[tokio::test]
async fn image_preview_decodes_avif_without_changing_the_original() {
    let (executors, data_directory) = test_media_runtime();
    let source_png = data_directory.join("originals/source.png");
    let source_avif = data_directory.join("originals/source.avif");
    let output = data_directory.join("previews/preview.jpg");
    let source_file = storage_file(StorageRootId::Originals, "source.avif");
    let output_file = storage_file(StorageRootId::Previews, "preview.jpg");
    image::RgbImage::from_pixel(120, 80, image::Rgb([20, 40, 60]))
        .save(&source_png)
        .expect("source PNG");
    let conversion = std::process::Command::new("magick")
        .arg(&source_png)
        .arg(&source_avif)
        .output()
        .expect("AVIF fixture conversion");
    assert!(
        conversion.status.success(),
        "AVIF fixture conversion: {}",
        String::from_utf8_lossy(&conversion.stderr)
    );
    let original_bytes = std::fs::read(&source_avif).expect("AVIF original bytes");

    generate_image_preview(
        &executors,
        &source_file,
        &output_file,
        60,
        85,
        &MediaProcessConfig::default(),
        ArtifactPublicationOwner::JournalGroup,
        None,
    )
    .await
    .expect("AVIF preview");

    let preview = image::open(output).expect("generated AVIF preview");
    assert_eq!((preview.width(), preview.height()), (60, 40));
    assert_eq!(
        std::fs::read(source_avif).expect("unchanged AVIF original"),
        original_bytes
    );
}

#[tokio::test]
async fn image_preview_decodes_qoi_without_changing_the_original() {
    let (executors, data_directory) = test_media_runtime();
    let source = data_directory.join("originals/source.qoi");
    let output = data_directory.join("previews/preview.jpg");
    let source_file = storage_file(StorageRootId::Originals, "source.qoi");
    let output_file = storage_file(StorageRootId::Previews, "preview.jpg");
    std::fs::write(&source, QOI_FIXTURE).expect("QOI fixture");

    generate_image_preview(
        &executors,
        &source_file,
        &output_file,
        2,
        85,
        &MediaProcessConfig::default(),
        ArtifactPublicationOwner::JournalGroup,
        None,
    )
    .await
    .expect("QOI preview");

    let preview = image::open(output).expect("generated QOI preview");
    assert_eq!((preview.width(), preview.height()), (2, 1));
    assert_eq!(std::fs::read(source).expect("QOI original"), QOI_FIXTURE);
}

#[tokio::test]
async fn video_thumbnail_waits_for_ffmpeg_and_generates_square_output() {
    let (executors, data_directory) = test_media_runtime();
    let source = data_directory.join("originals/source.mp4");
    let output = data_directory.join("previews/preview.jpg");
    let source_file = storage_file(StorageRootId::Originals, "source.mp4");
    let output_file = storage_file(StorageRootId::Previews, "preview.jpg");
    let ffmpeg = std::process::Command::new("ffmpeg")
        .args([
            "-y",
            "-f",
            "lavfi",
            "-i",
            "color=c=blue:s=64x32:d=1",
            "-pix_fmt",
            "yuv420p",
        ])
        .arg(&source)
        .output()
        .expect("video fixture command");
    assert!(
        ffmpeg.status.success(),
        "video fixture: {}",
        String::from_utf8_lossy(&ffmpeg.stderr)
    );
    let process_config = MediaProcessConfig::default();

    generate_video_thumbnail_prepared(
        &executors,
        &source_file,
        &output_file,
        32,
        85,
        process_config.maximum_normalized_image_output_bytes as u64,
        &process_config,
        None,
    )
    .await
    .expect("video preview");

    let preview = image::open(output).expect("generated video preview");
    assert_eq!((preview.width(), preview.height()), (32, 32));
}

#[tokio::test]
async fn invalid_image_preview_reports_the_tool_input_and_cause() {
    let (executors, data_directory) = test_media_runtime();
    let source = data_directory.join("originals/broken-input.heic");
    let source_file = storage_file(StorageRootId::Originals, "broken-input.heic");
    let output_file = storage_file(StorageRootId::Previews, "preview.jpg");
    std::fs::write(&source, b"not an image").expect("invalid image fixture");

    let error = generate_image_preview(
        &executors,
        &source_file,
        &output_file,
        300,
        85,
        &MediaProcessConfig::default(),
        ArtifactPublicationOwner::JournalGroup,
        None,
    )
    .await
    .expect_err("invalid image must fail");

    assert!(error.contains("identify"), "{error}");
    assert!(error.contains("broken-input.heic"), "{error}");
    assert!(error.contains("exiftool"), "{error}");
}

#[tokio::test]
async fn image_preview_aborts_when_the_generated_file_exceeds_its_bound() {
    let (executors, data_directory) = test_media_runtime();
    let source_file = storage_file(StorageRootId::Originals, "bounded-source.png");
    let output_file = storage_file(StorageRootId::Previews, "bounded-preview.jpg");
    let source = data_directory.join("originals/bounded-source.png");
    let output = data_directory.join("previews/bounded-preview.jpg");
    image::RgbImage::from_pixel(600, 400, image::Rgb([40, 80, 120]))
        .save(&source)
        .expect("source image");
    let process_config = MediaProcessConfig {
        maximum_normalized_image_output_bytes: 64,
        ..MediaProcessConfig::default()
    };

    let error = generate_image_preview(
        &executors,
        &source_file,
        &output_file,
        300,
        85,
        &process_config,
        ArtifactPublicationOwner::JournalGroup,
        None,
    )
    .await
    .expect_err("oversized generated preview must fail");

    assert!(error.contains("magick"), "{error}");
    assert!(!output.exists(), "oversized output must not be published");
}

#[tokio::test]
async fn published_previews_reencode_the_first_frame_at_original_dimensions() {
    use crate::test_utils::{create_test_media, test_config};
    use momento_api::processor::metadata::generate_media_metadata;
    use std::process::Command;
    let pool = create_test_db();
    let (executors, directory) = test_executor_handles_with_data_directory(pool.clone());
    let db = pool.get().unwrap();
    for (name, args, width, height) in [
        (
            "orientation.jpg",
            vec![
                "-size",
                "2x3",
                "xc:white",
                "-fill",
                "black",
                "-draw",
                "rectangle 0,0 1,0",
                "-quality",
                "100",
            ],
            3,
            2,
        ),
        (
            "alpha.png",
            vec![
                "-size",
                "32x16",
                "xc:none",
                "-fill",
                "red",
                "-draw",
                "rectangle 16,0 31,15",
            ],
            32,
            16,
        ),
        (
            "animation.gif",
            vec!["-size", "32x16", "xc:red", "xc:blue", "xc:blue"],
            32,
            16,
        ),
        (
            "offset.gif",
            vec!["-size", "32x16", "xc:red", "-page", "40x20+3+2"],
            32,
            16,
        ),
        (
            "animation.webp",
            vec![
                "-size", "32x16", "xc:red", "xc:blue", "-delay", "10", "-loop", "0",
            ],
            32,
            16,
        ),
        ("image.avif", vec!["-size", "32x16", "xc:red"], 32, 16),
        ("image.bmp", vec!["-size", "32x16", "xc:red"], 32, 16),
        (
            "quality.jpg",
            vec![
                "-size",
                "32x16",
                "xc:red",
                "-sampling-factor",
                "4:4:4",
                "-quality",
                "99",
                "-interlace",
                "plane",
            ],
            32,
            16,
        ),
    ] {
        let original = directory.join("originals").join(name);
        assert!(Command::new("magick")
            .args(args)
            .arg(&original)
            .status()
            .unwrap()
            .success());
        if name == "orientation.jpg" {
            assert!(Command::new("exiftool")
                .args(["-overwrite_original", "-Orientation#=6"])
                .arg(&original)
                .status()
                .unwrap()
                .success());
        }
        let id = create_test_media(&pool, name);
        db.execute(
            "UPDATE media SET file_path=?1, mime_type=?2 WHERE id=?3",
            rusqlite::params![name, momento_api::constants::image_mime_type(&original), id],
        )
        .unwrap();
        db.execute(
            "INSERT INTO media_metadata_jobs(media_id,status) VALUES(?,'queued')",
            [id],
        )
        .unwrap();
        let claim = executors
            .sqlite
            .claim_metadata_job_durable(None)
            .await
            .unwrap()
            .unwrap();
        generate_media_metadata(&executors, id, &claim.claim_token, &test_config(), None)
            .await
            .unwrap();
        let path: String = db
            .query_row(
                "SELECT preview_path FROM media_metadata WHERE media_id=?",
                [id],
                |r| r.get(0),
            )
            .unwrap();
        assert!(path.ends_with("/preview.jpg"));
        let output = directory.join("previews").join(path);
        let bytes = std::fs::read(&output).unwrap();
        assert!(bytes.starts_with(&[0xff, 0xd8]));
        assert_ne!(bytes, std::fs::read(original).unwrap(), "{name}");
        let inspect = Command::new("magick")
            .args([
                "identify",
                "-format",
                "%m %w %h %n %Q %[interlace] %[jpeg:sampling-factor]|%[EXIF:*]%[profiles]",
            ])
            .arg(&output)
            .output()
            .unwrap();
        assert!(inspect.status.success());
        let info = String::from_utf8(inspect.stdout).unwrap();
        assert!(
            info.starts_with(&format!("JPEG {width} {height} 1 90 None ")),
            "{name}: {info}"
        );
        assert!(info.ends_with('|'), "{name}: {info}");
        let pixels = image::load_from_memory(&bytes).unwrap().to_rgb8();
        if name == "quality.jpg" {
            assert!(info.ends_with("2x2,1x1,1x1|"), "{info}");
        }
        if name == "orientation.jpg" {
            assert!(pixels.get_pixel(0, 0)[0] >= 250 && pixels.get_pixel(2, 0)[0] <= 5);
        } else if name == "alpha.png" {
            assert!(pixels.get_pixel(2, 2).0.iter().all(|&c| c >= 250));
        } else {
            let [r, g, b] = pixels.get_pixel(4, 4).0;
            assert!(r > 230 && g < 25 && b < 25, "{name}: {r},{g},{b}");
        }
    }
}
