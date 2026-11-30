use axum::{
    body::Body,
    http::{header, Method, Request, StatusCode},
};
use axum_test::{TestServer, TestServerConfig};
use base64::Engine;
use momento_api::{app::create_app, auth::hash_password, config::Config};
use tower::ServiceExt;

use crate::test_utils::{
    create_test_config_manager, create_test_db, create_test_user, lock_webdav_test,
    test_executor_handles_with_data_directory,
};

#[tokio::test]
async fn webdav_password_authentication_is_rate_limited() {
    let _webdav_test_guard = lock_webdav_test().await;
    let pool = create_test_db();
    let mut config = crate::test_utils::test_config();
    config.security.password_attempts_per_identity = 1;
    config.security.password_attempts_per_source = 10;
    let app = create_app(
        create_test_config_manager(config),
        crate::test_utils::test_app_dependencies(pool, None),
    );
    let server =
        TestServer::new_with_config(app, TestServerConfig::builder().http_transport().build())
            .expect("server");
    let credentials = base64::engine::general_purpose::STANDARD.encode("missing-user:wrong");
    let authorization = format!("Basic {credentials}");

    server
        .get("/webdav/")
        .add_header(header::AUTHORIZATION, authorization.clone())
        .await
        .assert_status_unauthorized();
    server
        .get("/webdav/")
        .add_header(header::AUTHORIZATION, authorization)
        .await
        .assert_status(StatusCode::TOO_MANY_REQUESTS);
}

#[tokio::test]
async fn test_authenticated_non_default_mount_enforces_limit_and_stages_upload() {
    let _webdav_test_guard = lock_webdav_test().await;
    let pool = create_test_db();
    let username = format!("webdav-{}", uuid::Uuid::new_v4());
    let user_id = create_test_user(&pool, &username, "webdav@example.com");
    let password = "photo-sync-password";
    let password_hash = hash_password(password).expect("password hash");
    pool.get()
        .expect("database")
        .execute(
            "UPDATE users SET hashed_password = ?1 WHERE id = ?2",
            rusqlite::params![password_hash, user_id],
        )
        .expect("update password");

    let (_, data_directory) = test_executor_handles_with_data_directory(pool.clone());
    let user_root = data_directory.join("webdav").join(&username);

    let mut config = crate::test_utils::test_config();
    config.server.api_request_body_max_bytes = 1;
    config.webdav.mount_path = "/photos".to_string();
    config.webdav.max_upload_bytes = 11;
    let config_manager = create_test_config_manager(config);
    let readiness_pool = pool.clone();
    let app = create_app(
        config_manager,
        crate::test_utils::test_app_dependencies(pool, None),
    );
    let direct_app = app.clone();
    let server =
        TestServer::new_with_config(app, TestServerConfig::builder().http_transport().build())
            .expect("server");

    let options = Method::from_bytes(b"OPTIONS").expect("OPTIONS method");
    server
        .method(options.clone(), "/photos/")
        .await
        .assert_status_unauthorized();

    let credentials =
        base64::engine::general_purpose::STANDARD.encode(format!("{username}:{password}"));
    let authorization = format!("Basic {credentials}");
    let options_response = server
        .method(options, "/photos/")
        .add_header(header::AUTHORIZATION, authorization.clone())
        .await;
    options_response.assert_status_ok();
    assert!(options_response.headers().contains_key("dav"));

    server
        .put("/photos/oversized.jpg")
        .add_header(header::AUTHORIZATION, authorization.clone())
        .add_header(header::CONTENT_LENGTH, "12")
        .bytes(axum::body::Bytes::from_static(b"twelve bytes"))
        .await
        .assert_status(StatusCode::PAYLOAD_TOO_LARGE);
    assert!(!user_root.join("oversized.jpg").exists());

    server
        .put("/photos/photo.jpg")
        .add_header(header::AUTHORIZATION, authorization.clone())
        .add_header(header::CONTENT_LENGTH, "11")
        .bytes(axum::body::Bytes::from_static(b"photo bytes"))
        .await
        .assert_status(StatusCode::CREATED);
    assert_eq!(
        std::fs::read(user_root.join("photo.jpg")).expect("staged upload"),
        b"photo bytes"
    );

    let chunked_video = Request::builder()
        .method(Method::PUT)
        .uri("/photos/video.mp4")
        .header(header::AUTHORIZATION, authorization.clone())
        .header(header::TRANSFER_ENCODING, "chunked")
        .body(Body::from("video bytes"))
        .expect("chunked video request");
    let chunked_video_response = direct_app
        .clone()
        .oneshot(chunked_video)
        .await
        .expect("chunked video response");
    assert_eq!(chunked_video_response.status(), StatusCode::CREATED);
    assert_eq!(
        std::fs::read(user_root.join("video.mp4")).expect("staged video"),
        b"video bytes"
    );
    drop(chunked_video_response);
    let ready_files = readiness_pool
        .get()
        .expect("database")
        .prepare("SELECT file_path FROM webdav_ready_files WHERE user_id = ? ORDER BY file_path")
        .expect("ready file query")
        .query_map([user_id], |row| row.get::<_, String>(0))
        .expect("ready file rows")
        .collect::<Result<Vec<_>, _>>()
        .expect("ready files");
    assert_eq!(ready_files, vec!["photo.jpg", "video.mp4"]);

    let oversized_chunked_video = Request::builder()
        .method(Method::PUT)
        .uri("/photos/oversized-video.mp4")
        .header(header::AUTHORIZATION, authorization)
        .header(header::TRANSFER_ENCODING, "chunked")
        .body(Body::from("twelve bytes"))
        .expect("oversized chunked video request");
    let oversized_chunked_response = direct_app
        .oneshot(oversized_chunked_video)
        .await
        .expect("oversized chunked response");
    assert_eq!(
        oversized_chunked_response.status(),
        StatusCode::PAYLOAD_TOO_LARGE
    );
    assert!(!user_root.join("oversized-video.mp4").exists());
    let oversized_ready_count: i64 = readiness_pool
        .get()
        .expect("database")
        .query_row(
            "SELECT COUNT(*) FROM webdav_ready_files WHERE user_id = ? AND file_path = 'oversized-video.mp4'",
            [user_id],
            |row| row.get(0),
        )
        .expect("oversized readiness");
    assert_eq!(oversized_ready_count, 0);
}

#[tokio::test]
async fn webdav_rejects_users_with_pending_password_change_or_admin_reset() {
    let _webdav_test_guard = lock_webdav_test().await;
    let pool = create_test_db();
    let must_change_user = create_test_user(&pool, "webdav-force", "webdav-force@example.com");
    let reset_admin = create_test_user(&pool, "webdav-admin", "webdav-admin@example.com");
    let password = "valid-password-123";
    let password_hash = hash_password(password).expect("password hash");
    {
        let conn = pool.get().expect("database");
        conn.execute(
            "UPDATE users SET hashed_password = ?1, must_change_password = 1 WHERE id = ?2",
            rusqlite::params![password_hash, must_change_user],
        )
        .expect("update must_change_password user");
        conn.execute(
            "UPDATE users SET hashed_password = ?1, role = 'admin', must_change_password = 0 WHERE id = ?2",
            rusqlite::params![password_hash, reset_admin],
        )
        .expect("update reset admin");
    }

    let mut dependencies = crate::test_utils::test_app_dependencies(pool, None);
    dependencies.admin_password_reset_user_id = Some(reset_admin);
    let app = create_app(
        create_test_config_manager(crate::test_utils::test_config()),
        dependencies,
    );
    let server =
        TestServer::new_with_config(app, TestServerConfig::builder().http_transport().build())
            .expect("server");

    let options = Method::from_bytes(b"OPTIONS").expect("OPTIONS method");
    for username in ["webdav-force", "webdav-admin"] {
        let credentials =
            base64::engine::general_purpose::STANDARD.encode(format!("{username}:{password}"));
        server
            .method(options.clone(), "/webdav/")
            .add_header(header::AUTHORIZATION, format!("Basic {credentials}"))
            .await
            .assert_status_unauthorized();
    }
}
