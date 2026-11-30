use axum::http::StatusCode;
use axum_test::TestServer;
use serde_json::Value;

use crate::test_utils::{
    create_test_app, create_test_media, create_test_user, grant_media_access, test_data_directory,
};

#[tokio::test]
async fn shared_thumbnail_distinguishes_readiness_from_access_and_missing_files() {
    let (app, pool) = create_test_app();
    let user_id = create_test_user(&pool, "public-thumbnail", "public-thumbnail@example.com");
    let media_id = create_test_media(&pool, "pending.jpg");
    let other_id = create_test_media(&pool, "other.jpg");
    grant_media_access(&pool, media_id, user_id);
    pool.get()
        .unwrap()
        .execute(
            "INSERT INTO share_links (user_id, media_id, token) VALUES (?, ?, 'thumbnail-test')",
            rusqlite::params![user_id, media_id],
        )
        .unwrap();
    let server = TestServer::new(app).expect("server");
    let url = format!("/api/v1/public/share/thumbnail-test/thumbnail/{media_id}");
    for has_metadata in [true, false] {
        if !has_metadata {
            pool.get()
                .unwrap()
                .execute("DELETE FROM media_metadata WHERE media_id = ?", [media_id])
                .unwrap();
        }
        let response = server.get(&url).await;
        response.assert_status(StatusCode::CONFLICT);
        response.assert_header("cache-control", "no-store");
        assert_eq!(response.json::<Value>()["code"], "thumbnail_not_ready");
    }
    server
        .get(&format!(
            "/api/v1/public/share/thumbnail-test/thumbnail/{other_id}"
        ))
        .await
        .assert_status(StatusCode::FORBIDDEN);
    server
        .get(&format!(
            "/api/v1/public/share/invalid-token/thumbnail/{media_id}"
        ))
        .await
        .assert_status_not_found();
    pool.get().unwrap().execute(
        "INSERT INTO media_metadata (media_id, thumbnail_path) VALUES (?, '../database.sqlite')", [media_id],
    ).unwrap();
    server.get(&url).await.assert_status_not_found();
    pool.get()
        .unwrap()
        .execute(
            "UPDATE media_metadata SET thumbnail_path = 'public-ready.jpg' WHERE media_id = ?",
            [media_id],
        )
        .unwrap();
    server.get(&url).await.assert_status_not_found();
    std::fs::write(
        test_data_directory(&pool).join("thumbnails/public-ready.jpg"),
        b"thumbnail",
    )
    .unwrap();
    let response = server.get(&url).await;
    response.assert_status_ok();
    assert_eq!(response.as_bytes().as_ref(), b"thumbnail");
}

#[tokio::test]
async fn public_share_enforces_trash_state_sharer_active_and_album_media_access() {
    let (app, pool) = create_test_app();
    let sharer_id = create_test_user(&pool, "public-sharer", "public-sharer@example.com");
    let coeditor_id = create_test_user(&pool, "public-coeditor", "public-coeditor@example.com");

    let shared_photo = create_test_media(&pool, "shared-photo.jpg");
    let album_visible = create_test_media(&pool, "album-visible.jpg");
    let album_trashed = create_test_media(&pool, "album-trashed.jpg");
    let album_coeditor_only = create_test_media(&pool, "album-coeditor.jpg");

    grant_media_access(&pool, shared_photo, sharer_id);
    grant_media_access(&pool, album_visible, sharer_id);
    grant_media_access(&pool, album_trashed, sharer_id);
    grant_media_access(&pool, album_coeditor_only, coeditor_id);

    let data_dir = test_data_directory(&pool);
    for (media_id, name) in [
        (shared_photo, "shared-photo.jpg"),
        (album_visible, "album-visible.jpg"),
        (album_trashed, "album-trashed.jpg"),
        (album_coeditor_only, "album-coeditor.jpg"),
    ] {
        let orig = data_dir.join("originals").join(name);
        let thumb = data_dir.join("thumbnails").join(name);
        std::fs::write(&orig, name.as_bytes()).expect("original");
        std::fs::write(&thumb, b"thumb").expect("thumbnail");
        let conn = pool.get().expect("conn");
        conn.execute(
            "UPDATE media SET file_path = ? WHERE id = ?",
            rusqlite::params![name, media_id],
        )
        .expect("file_path");
        conn.execute(
            "UPDATE media_metadata SET thumbnail_path = ? WHERE media_id = ?",
            rusqlite::params![name, media_id],
        )
        .expect("thumb_path");
    }

    {
        let conn = pool.get().expect("conn");
        conn.execute(
            "INSERT INTO share_links (user_id, media_id, token) VALUES (?, ?, 'single-share')",
            rusqlite::params![sharer_id, shared_photo],
        )
        .expect("single share");
        conn.execute(
            "INSERT INTO albums (id, user_id, name) VALUES (901, ?, 'Mixed Album')",
            [sharer_id],
        )
        .expect("album");
        conn.execute(
            "INSERT INTO album_access (album_id, user_id, access_level) VALUES (901, ?, 2), (901, ?, 2)",
            rusqlite::params![sharer_id, coeditor_id],
        )
        .expect("album access");
        conn.execute(
            "INSERT INTO album_media (album_id, media_id, position) VALUES (901, ?, 0), (901, ?, 1), (901, ?, 2)",
            rusqlite::params![album_visible, album_trashed, album_coeditor_only],
        )
        .expect("album media");
        conn.execute(
            "UPDATE media_access SET deleted_at = datetime('now') WHERE media_id = ? AND user_id = ?",
            rusqlite::params![album_trashed, sharer_id],
        )
        .expect("trash album item");
        conn.execute(
            "INSERT INTO share_links (user_id, album_id, token) VALUES (?, 901, 'album-share')",
            [sharer_id],
        )
        .expect("album share");
    }

    let server = TestServer::new(app).expect("server");

    // 1. Mixed-owner album only exposes sharer's active media.
    let album_resp = server.get("/api/v1/public/share/album-share").await;
    album_resp.assert_status_ok();
    let album_media_ids: Vec<i64> = album_resp.json::<Value>()["media"]
        .as_array()
        .expect("media array")
        .iter()
        .map(|item| item["id"].as_i64().expect("id"))
        .collect();
    assert_eq!(album_media_ids, vec![album_visible]);

    server
        .get(&format!(
            "/api/v1/public/share/album-share/media/{album_visible}"
        ))
        .await
        .assert_status_ok();
    server
        .get(&format!(
            "/api/v1/public/share/album-share/media/{album_trashed}"
        ))
        .await
        .assert_status(StatusCode::FORBIDDEN);
    server
        .get(&format!(
            "/api/v1/public/share/album-share/thumbnail/{album_trashed}"
        ))
        .await
        .assert_status(StatusCode::FORBIDDEN);
    server
        .get(&format!(
            "/api/v1/public/share/album-share/media/{album_coeditor_only}"
        ))
        .await
        .assert_status(StatusCode::FORBIDDEN);
    server
        .get(&format!(
            "/api/v1/public/share/album-share/thumbnail/{album_coeditor_only}"
        ))
        .await
        .assert_status(StatusCode::FORBIDDEN);

    // 2. Single-media share stops serving metadata, original, and thumbnail after trashing.
    server
        .get("/api/v1/public/share/single-share")
        .await
        .assert_status_ok();
    server
        .get(&format!(
            "/api/v1/public/share/single-share/media/{shared_photo}"
        ))
        .await
        .assert_status_ok();

    pool.get()
        .expect("conn")
        .execute(
            "UPDATE media_access SET deleted_at = datetime('now') WHERE media_id = ? AND user_id = ?",
            rusqlite::params![shared_photo, sharer_id],
        )
        .expect("trash single photo");

    server
        .get("/api/v1/public/share/single-share")
        .await
        .assert_status_not_found();
    server
        .get(&format!(
            "/api/v1/public/share/single-share/media/{shared_photo}"
        ))
        .await
        .assert_status_not_found();
    server
        .get(&format!(
            "/api/v1/public/share/single-share/thumbnail/{shared_photo}"
        ))
        .await
        .assert_status_not_found();

    // 3. Revoking sharer's album access hides the album share.
    pool.get()
        .expect("conn")
        .execute(
            "DELETE FROM album_access WHERE album_id = 901 AND user_id = ?",
            [sharer_id],
        )
        .expect("revoke album access");
    server
        .get("/api/v1/public/share/album-share")
        .await
        .assert_status_not_found();
    server
        .get(&format!(
            "/api/v1/public/share/album-share/media/{album_visible}"
        ))
        .await
        .assert_status(StatusCode::FORBIDDEN);

    // Restore single photo + album access, then deactivate sharer: all links return 404.
    {
        let conn = pool.get().expect("conn");
        conn.execute(
            "UPDATE media_access SET deleted_at = NULL WHERE media_id = ? AND user_id = ?",
            rusqlite::params![shared_photo, sharer_id],
        )
        .expect("restore single photo");
        conn.execute(
            "INSERT INTO album_access (album_id, user_id, access_level) VALUES (901, ?, 2)",
            [sharer_id],
        )
        .expect("restore album access");
        conn.execute("UPDATE users SET is_active = 0 WHERE id = ?", [sharer_id])
            .expect("deactivate sharer");
    }

    server
        .get("/api/v1/public/share/single-share")
        .await
        .assert_status_not_found();
    server
        .get(&format!(
            "/api/v1/public/share/single-share/media/{shared_photo}"
        ))
        .await
        .assert_status_not_found();
    server
        .get("/api/v1/public/share/album-share")
        .await
        .assert_status_not_found();
    server
        .get(&format!(
            "/api/v1/public/share/album-share/media/{album_visible}"
        ))
        .await
        .assert_status_not_found();
}
