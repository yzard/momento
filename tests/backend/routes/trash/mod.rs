use crate::test_utils::{
    create_test_app, create_test_media_with_gps_and_date, create_test_user, grant_media_access,
    test_data_directory,
};
use axum::http::header::AUTHORIZATION;
use axum_test::TestServer;
use momento_api::auth::create_access_token;
use momento_api::config::Config;
use serde_json::{json, Value};

fn access_token(user_id: i64) -> String {
    create_access_token(
        user_id,
        0,
        "testuser",
        "user",
        &crate::test_utils::test_config(),
        None,
    )
    .expect("access token")
}

#[tokio::test]
async fn trash_thumbnail_requires_matching_deleted_media_access() {
    let (app, pool) = create_test_app();
    let owner_id = create_test_user(&pool, "trash-owner", "trash-owner@example.com");
    let other_id = create_test_user(&pool, "trash-other", "trash-other@example.com");
    let media_id = create_test_media_with_gps_and_date(
        &pool,
        "trash-thumbnail.jpg",
        40.0,
        -74.0,
        "2026-08-23T10:30:00",
    );
    grant_media_access(&pool, media_id, owner_id);
    let relative_path = format!("trash-route-tests/{media_id}.jpg");
    let thumbnail = test_data_directory(&pool)
        .join("thumbnails")
        .join(&relative_path);
    std::fs::create_dir_all(thumbnail.parent().expect("thumbnail parent"))
        .expect("thumbnail directory");
    std::fs::write(&thumbnail, b"normal").expect("thumbnail bytes");
    pool.get()
        .expect("database")
        .execute(
            "UPDATE media_metadata SET thumbnail_path = ? WHERE media_id = ?",
            rusqlite::params![relative_path, media_id],
        )
        .expect("thumbnail path");
    let server = TestServer::new(app).expect("server");
    let owner_authorization = format!("Bearer {}", access_token(owner_id));

    server
        .post("/api/v1/media/delete")
        .add_header(AUTHORIZATION, owner_authorization.clone())
        .json(&json!({"mediaIds": [media_id]}))
        .await
        .assert_status_ok();
    server
        .post("/api/v1/trash/thumbnails/get")
        .add_header(AUTHORIZATION, owner_authorization.clone())
        .json(&json!({"mediaIds": [media_id, 999999], "size": "tiny"}))
        .await
        .assert_status_not_found();

    let response = server
        .get(&format!("/api/v1/trash/{media_id}/thumbnail"))
        .add_header(AUTHORIZATION, owner_authorization)
        .await;
    response.assert_status_ok();
    assert_eq!(response.as_bytes().as_ref(), b"normal");
    server
        .get(&format!("/api/v1/trash/{media_id}/thumbnail"))
        .add_header(AUTHORIZATION, format!("Bearer {}", access_token(other_id)))
        .await
        .assert_status_not_found();
    server
        .get(&format!("/api/v1/media/{media_id}/thumbnail/tiny"))
        .add_header(AUTHORIZATION, format!("Bearer {}", access_token(owner_id)))
        .await
        .assert_status_not_found();
}

#[tokio::test]
async fn trash_list_and_restore_use_bounded_owned_database_results() {
    let (app, pool) = create_test_app();
    let user_id = create_test_user(&pool, "trash-restore", "trash-restore@example.com");
    let media_id = create_test_media_with_gps_and_date(
        &pool,
        "trash-restore.jpg",
        40.0,
        -74.0,
        "2026-08-23T10:30:00",
    );
    grant_media_access(&pool, media_id, user_id);
    let server = TestServer::new(app).expect("server");
    let authorization = format!("Bearer {}", access_token(user_id));

    server
        .post("/api/v1/media/delete")
        .add_header(AUTHORIZATION, authorization.clone())
        .json(&json!({"mediaIds": [media_id]}))
        .await
        .assert_status_ok();
    let listed = server
        .post("/api/v1/trash/list")
        .add_header(AUTHORIZATION, authorization.clone())
        .await;
    listed.assert_status_ok();
    let listed: Value = listed.json();
    assert_eq!(listed["totalCount"], 1);
    assert_eq!(listed["items"][0]["id"], media_id);

    let restored = server
        .post("/api/v1/trash/restore")
        .add_header(AUTHORIZATION, authorization.clone())
        .json(&json!({"mediaIds": [media_id, media_id]}))
        .await;
    restored.assert_status_ok();
    assert_eq!(restored.json::<Value>()["affectedCount"], 1);

    let oversized = (1..=501).collect::<Vec<_>>();
    server
        .post("/api/v1/trash/restore")
        .add_header(AUTHORIZATION, authorization)
        .json(&json!({"mediaIds": oversized}))
        .await
        .assert_status_bad_request();
}

#[tokio::test]
async fn trash_empty_skips_conflicting_row_via_savepoint_and_deletes_other_rows() {
    let (app, pool) = create_test_app();
    let user_id = create_test_user(&pool, "trash-savepoint", "trash-savepoint@example.com");
    let blocked_id = create_test_media_with_gps_and_date(
        &pool,
        "trash-blocked.jpg",
        40.0,
        -74.0,
        "2026-08-23T10:30:00",
    );
    let clean_id = create_test_media_with_gps_and_date(
        &pool,
        "trash-clean.jpg",
        40.0,
        -74.0,
        "2026-08-23T10:31:00",
    );
    grant_media_access(&pool, blocked_id, user_id);
    grant_media_access(&pool, clean_id, user_id);

    let server = TestServer::new(app).expect("server");
    let authorization = format!("Bearer {}", access_token(user_id));

    server
        .post("/api/v1/media/delete")
        .add_header(AUTHORIZATION, authorization.clone())
        .json(&json!({"mediaIds": [blocked_id, clean_id]}))
        .await
        .assert_status_ok();

    {
        let connection = pool.get().expect("database");
        let blocked_path: String = connection
            .query_row(
                "SELECT file_path FROM media WHERE id = ?",
                [blocked_id],
                |row| row.get(0),
            )
            .expect("blocked file_path");
        let normalized = momento_api::io::file::NormalizedStoragePath::parse(&blocked_path)
            .expect("normalized blocked path");
        connection
            .execute(
                "INSERT INTO file_operation_groups (id, kind, owner_kind, owner_id, state, entry_count)
                 VALUES ('active-conflict-group', 'test_op', 'test', '1', 'prepared', 1)",
                [],
            )
            .expect("insert conflicting file_operation_group");
        connection
            .execute(
                "INSERT INTO file_operation_path_claims (group_id, sequence, storage_root, relative_path, path_key, mode, scope, role)
                 VALUES ('active-conflict-group', 0, 'originals', ?, ?, 'write', 'exact', 'original')",
                rusqlite::params![normalized.relative_path(), normalized.path_key()],
            )
            .expect("insert conflicting path claim");
    }

    let first_empty = server
        .post("/api/v1/trash/empty")
        .add_header(AUTHORIZATION, authorization.clone())
        .await;
    first_empty.assert_status_ok();
    assert_eq!(first_empty.json::<Value>()["affectedCount"], 1);

    let listed = server
        .post("/api/v1/trash/list")
        .add_header(AUTHORIZATION, authorization.clone())
        .await;
    listed.assert_status_ok();
    let listed: Value = listed.json();
    assert_eq!(listed["totalCount"], 1);
    assert_eq!(listed["items"][0]["id"], blocked_id);

    let second_empty = server
        .post("/api/v1/trash/empty")
        .add_header(AUTHORIZATION, authorization)
        .await;
    second_empty.assert_status(axum::http::StatusCode::CONFLICT);

    pool.get()
        .unwrap()
        .execute(
            "UPDATE media_access SET deleted_at='2000-01-01T00:00:00Z' WHERE media_id=?",
            [blocked_id],
        )
        .unwrap();
    let executors = crate::test_utils::test_executor_handles(pool.clone());
    let error = momento_api::routes::cleanup_expired_trash(
        &executors.sqlite,
        &executors.scheduler,
        momento_api::runtime::SchedulerAdmissionKind::NewClaim,
    )
    .await
    .unwrap_err();
    assert!(matches!(error, momento_api::error::AppError::Conflict(_)));
    let retained: bool = pool.get().unwrap().query_row(
        "SELECT EXISTS (SELECT 1 FROM media_access WHERE media_id=? AND user_id=? AND deleted_at IS NOT NULL)",
        [blocked_id,user_id], |r| r.get(0)).unwrap();
    assert!(retained);
}

#[tokio::test]
async fn expired_cleanup_commits_eight_at_a_time_and_preserves_shared_access() {
    use crate::test_utils::{create_test_db, create_test_media, test_executor_handles};
    use momento_api::routes::cleanup_expired_trash;
    use momento_api::runtime::SchedulerAdmissionKind;

    let pool = create_test_db();
    let owner = create_test_user(&pool, "owner", "owner@example.com");
    let viewer = create_test_user(&pool, "viewer", "viewer@example.com");
    let executors = test_executor_handles(pool.clone());
    let db = pool.get().unwrap();
    let mut ids = Vec::new();
    for i in 0..20 {
        let id = create_test_media(&pool, &format!("expired-{i}.jpg"));
        grant_media_access(&pool, id, owner);
        ids.push(id);
    }
    db.execute(
        "UPDATE media_access SET deleted_at='2000-01-01T00:00:00Z' WHERE user_id=?",
        [owner],
    )
    .unwrap();
    grant_media_access(&pool, ids[18], viewer);
    db.execute(
        "UPDATE media_access SET deleted_at=datetime('now') WHERE media_id=?",
        [ids[19]],
    )
    .unwrap();
    db.execute_batch(
        "CREATE TRIGGER fail_second_page BEFORE DELETE ON media WHEN OLD.filename='expired-8.jpg'
                      BEGIN SELECT RAISE(ABORT,'second page'); END;",
    )
    .unwrap();
    assert!(cleanup_expired_trash(
        &executors.sqlite,
        &executors.scheduler,
        SchedulerAdmissionKind::RecoveryHandoff
    )
    .await
    .is_err());
    let cleanup_count = || {
        db.query_row(
        "SELECT COUNT(*) FROM file_operation_groups WHERE kind='media_delete_cleanup' AND state='cleanup_pending'",
        [], |r| r.get::<_,usize>(0)).unwrap()
    };
    assert_eq!(cleanup_count(), 8);
    db.execute_batch("DROP TRIGGER fail_second_page").unwrap();
    assert_eq!(
        cleanup_expired_trash(
            &executors.sqlite,
            &executors.scheduler,
            SchedulerAdmissionKind::NewClaim
        )
        .await
        .unwrap(),
        11
    );
    assert_eq!(cleanup_count(), 18);
    let remaining = db
        .prepare(
            "SELECT m.id,ma.user_id,ma.deleted_at IS NULL FROM media m
        JOIN media_access ma ON ma.media_id=m.id ORDER BY m.id",
        )
        .unwrap()
        .query_map([], |r| {
            Ok((
                r.get::<_, i64>(0)?,
                r.get::<_, i64>(1)?,
                r.get::<_, bool>(2)?,
            ))
        })
        .unwrap()
        .collect::<Result<Vec<_>, _>>()
        .unwrap();
    assert_eq!(
        remaining,
        [(ids[18], viewer, true), (ids[19], owner, false)]
    );
}
