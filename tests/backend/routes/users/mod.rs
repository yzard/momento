use axum::http::{header::AUTHORIZATION, StatusCode};
use axum_test::TestServer;
use momento_api::{auth::create_access_token, config::Config};
use serde_json::json;

use crate::test_utils::{create_test_app, create_test_user};

#[tokio::test]
async fn user_update_requires_the_target_user_id_in_the_json_body() {
    let (app, pool) = create_test_app();
    let admin_id = create_test_user(&pool, "update-admin", "update-admin@example.com");
    let target_user_id = create_test_user(&pool, "update-target", "update-target@example.com");
    pool.get()
        .expect("database")
        .execute("UPDATE users SET role = 'admin' WHERE id = ?", [admin_id])
        .expect("administrator role");
    let access_token = create_access_token(
        admin_id,
        0,
        "update-admin",
        "admin",
        &crate::test_utils::test_config(),
        None,
    )
    .expect("access token");
    let server = TestServer::new(app).expect("server");
    let authorization = format!("Bearer {access_token}");

    server
        .post("/api/v1/user/update?userId=999")
        .add_header(AUTHORIZATION, authorization.clone())
        .json(&json!({"isActive": false}))
        .await
        .assert_status_unprocessable_entity();
    let updated = server
        .post("/api/v1/user/update")
        .add_header(AUTHORIZATION, authorization)
        .json(&json!({"userId": target_user_id, "isActive": false}))
        .await;
    updated.assert_status_ok();
    assert_eq!(updated.json::<serde_json::Value>()["id"], target_user_id);
    assert_eq!(updated.json::<serde_json::Value>()["isActive"], false);
}

#[tokio::test]
async fn reserved_admin_cannot_be_deactivated_or_deleted_by_another_administrator() {
    let (app, pool) = create_test_app();
    let actor_id = create_test_user(&pool, "manager", "manager@example.com");
    let reserved_admin_id = create_test_user(&pool, "admin", "admin@example.com");
    let connection = pool.get().expect("database");
    connection
        .execute(
            "UPDATE users SET role = 'admin' WHERE id IN (?, ?)",
            [actor_id, reserved_admin_id],
        )
        .expect("administrator roles");
    drop(connection);

    let access_token = create_access_token(
        actor_id,
        0,
        "manager",
        "admin",
        &crate::test_utils::test_config(),
        None,
    )
    .expect("access token");
    let authorization = format!("Bearer {access_token}");
    let server = TestServer::new(app).expect("server");

    server
        .post("/api/v1/user/update")
        .add_header(AUTHORIZATION, authorization.clone())
        .json(&json!({"userId": reserved_admin_id, "isActive": false}))
        .await
        .assert_status(StatusCode::CONFLICT);
    server
        .post("/api/v1/user/delete")
        .add_header(AUTHORIZATION, authorization.clone())
        .json(&json!({"userId": reserved_admin_id}))
        .await
        .assert_status(StatusCode::CONFLICT);

    let listed = server
        .post("/api/v1/user/list")
        .add_header(AUTHORIZATION, authorization)
        .await
        .json::<serde_json::Value>();
    let reserved_admin = listed["users"]
        .as_array()
        .expect("users")
        .iter()
        .find(|user| user["id"] == reserved_admin_id)
        .expect("reserved admin");
    assert_eq!(reserved_admin["isReserved"], true);
    assert_eq!(reserved_admin["isActive"], true);
}

#[test]
fn database_rejects_direct_reserved_admin_deactivation_and_deletion() {
    let pool = crate::test_utils::create_test_db();
    let reserved_admin_id = create_test_user(&pool, "admin", "admin@example.com");
    let connection = pool.get().expect("database");

    let deactivation_error = connection
        .execute(
            "UPDATE users SET is_active = 0 WHERE id = ?",
            [reserved_admin_id],
        )
        .expect_err("reserved admin deactivation must fail");
    assert!(deactivation_error
        .to_string()
        .contains("reserved admin account cannot be deactivated"));

    let deletion_error = connection
        .execute("DELETE FROM users WHERE id = ?", [reserved_admin_id])
        .expect_err("reserved admin deletion must fail");
    assert!(deletion_error
        .to_string()
        .contains("reserved admin account cannot be deleted"));
}

#[tokio::test]
async fn concurrency_override_is_admin_only_and_can_be_cleared() {
    let pool = crate::test_utils::create_test_db();
    let manager = crate::test_utils::create_test_config_manager(crate::test_utils::test_config());
    let app = momento_api::app::create_app(
        manager.clone(),
        crate::test_utils::test_app_dependencies(pool.clone(), None),
    );
    let admin = create_test_user(&pool, "concurrency-admin", "admin@example.com");
    let target = create_test_user(&pool, "concurrency-target", "target@example.com");
    pool.get()
        .unwrap()
        .execute("UPDATE users SET role='admin' WHERE id=?", [admin])
        .unwrap();
    let auth = |id, role| {
        format!(
            "Bearer {}",
            create_access_token(id, 0, "test", role, &crate::test_utils::test_config(), None)
                .unwrap()
        )
    };
    let server = TestServer::new(app).unwrap();
    let path = "/api/v1/user/update-generation-concurrency";
    let body = json!({"userId":target,"generationConcurrency":1});
    server
        .post(path)
        .add_header(AUTHORIZATION, auth(target, "user"))
        .json(&body)
        .await
        .assert_status(StatusCode::FORBIDDEN);
    let listed = server
        .post("/api/v1/user/list")
        .add_header(AUTHORIZATION, auth(admin, "admin"))
        .await
        .json::<serde_json::Value>();
    let maximum = listed["generationConcurrencyMaximum"].as_i64().unwrap();
    let default = listed["generationConcurrencyDefault"].as_i64().unwrap();
    for n in [0, maximum + 1] {
        server
            .post(path)
            .add_header(AUTHORIZATION, auth(admin, "admin"))
            .json(&json!({"userId":target,"generationConcurrency":n}))
            .await
            .assert_status_bad_request();
    }
    server
        .post(path)
        .add_header(AUTHORIZATION, auth(admin, "admin"))
        .json(&json!({"userId":-1,"generationConcurrency":1}))
        .await
        .assert_status_not_found();
    for (limit, effective) in [(Some(1), 1), (None, default)] {
        let changed = server
            .post(path)
            .add_header(AUTHORIZATION, auth(admin, "admin"))
            .json(&json!({"userId":target,"generationConcurrency":limit}))
            .await;
        changed.assert_status_ok();
        let user = server
            .post("/api/v1/user/get")
            .add_header(AUTHORIZATION, auth(target, "user"))
            .await
            .json::<serde_json::Value>();
        assert_eq!(user["generationConcurrency"], json!(limit));
        assert_eq!(user["effectiveGenerationConcurrency"], effective);
    }
    server
        .post(path)
        .add_header(AUTHORIZATION, auth(admin, "admin"))
        .json(&body)
        .await
        .assert_status_ok();
    server
        .post("/api/v1/user/delete")
        .add_header(AUTHORIZATION, auth(admin, "admin"))
        .json(&json!({"userId":target}))
        .await
        .assert_status_ok();
    assert!(!manager
        .current()
        .media_process
        .user_generation_concurrency_overrides
        .contains_key(&target.to_string()));
}
