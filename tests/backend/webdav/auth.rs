use std::time::Duration;

use axum::http::{header, Method, StatusCode};
use axum_test::{TestServer, TestServerConfig};
use base64::Engine;
use futures::future::join_all;
use momento_api::{
    app::create_app, auth::hash_password, database::DbPool, webdav::WebDavAuthenticationCache,
};
use serde_json::json;

use crate::test_utils::{
    create_test_config_manager, create_test_db, create_test_user, lock_webdav_test,
    test_app_dependencies, test_config, test_executor_handles_with_data_directory,
};

fn basic_auth_header(username: &str, password: &str) -> String {
    let credentials =
        base64::engine::general_purpose::STANDARD.encode(format!("{username}:{password}"));
    format!("Basic {credentials}")
}

fn create_webdav_user_with_password(
    pool: &DbPool,
    username: &str,
    email: &str,
    password: &str,
    role: &str,
) -> i64 {
    let user_id = create_test_user(pool, username, email);
    let password_hash = hash_password(password).expect("password hash");
    pool.get()
        .expect("database")
        .execute(
            "UPDATE users SET hashed_password = ?1, role = ?2, must_change_password = 0, is_active = 1 WHERE id = ?3",
            rusqlite::params![password_hash, role, user_id],
        )
        .expect("update user");
    user_id
}

async fn login_jwt(server: &TestServer, username: &str, password: &str) -> String {
    let response = server
        .post("/api/v1/user/authenticate")
        .add_header(header::AUTHORIZATION, basic_auth_header(username, password))
        .await;
    response.assert_status_ok();
    let body: serde_json::Value = response.json();
    body["accessToken"]
        .as_str()
        .expect("access token")
        .to_string()
}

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

#[tokio::test]
async fn webdav_sequential_valid_requests_succeed_with_identity_limit_one() {
    let _webdav_test_guard = lock_webdav_test().await;
    let pool = create_test_db();
    let username = format!("webdav-seq-{}", uuid::Uuid::new_v4());
    let password = "valid-password-123";
    create_webdav_user_with_password(&pool, &username, "seq@example.com", password, "user");

    let (_, data_directory) = test_executor_handles_with_data_directory(pool.clone());
    let user_root = data_directory.join("webdav").join(&username);
    std::fs::create_dir_all(&user_root).expect("webdav user directory");
    std::fs::write(user_root.join("sample.txt"), b"hello").expect("sample file");

    let mut config = test_config();
    config.security.password_attempts_per_identity = 1;
    config.security.password_attempts_per_source = 20;
    let app = create_app(
        create_test_config_manager(config),
        test_app_dependencies(pool, None),
    );
    let server =
        TestServer::new_with_config(app, TestServerConfig::builder().http_transport().build())
            .expect("server");

    let authorization = basic_auth_header(&username, password);
    let propfind = Method::from_bytes(b"PROPFIND").expect("PROPFIND method");

    for index in 0..5 {
        let response = if index % 2 == 0 {
            server
                .method(propfind.clone(), "/webdav/")
                .add_header(header::AUTHORIZATION, authorization.clone())
                .add_header("depth", "0")
                .await
        } else {
            server
                .get("/webdav/sample.txt")
                .add_header(header::AUTHORIZATION, authorization.clone())
                .await
        };
        assert_ne!(response.status_code(), StatusCode::TOO_MANY_REQUESTS);
        assert!(
            response.status_code().is_success(),
            "request {index} returned {}",
            response.status_code()
        );
    }
}

#[tokio::test]
async fn webdav_concurrent_cold_burst_succeeds_with_identity_limit_one() {
    let _webdav_test_guard = lock_webdav_test().await;
    let pool = create_test_db();
    let username = format!("webdav-burst-{}", uuid::Uuid::new_v4());
    let password = "valid-password-123";
    create_webdav_user_with_password(&pool, &username, "burst@example.com", password, "user");

    let mut config = test_config();
    config.security.password_attempts_per_identity = 1;
    config.security.password_attempts_per_source = 20;
    let app = create_app(
        create_test_config_manager(config),
        test_app_dependencies(pool, None),
    );
    let server =
        TestServer::new_with_config(app, TestServerConfig::builder().http_transport().build())
            .expect("server");

    let authorization = basic_auth_header(&username, password);
    let options = Method::from_bytes(b"OPTIONS").expect("OPTIONS method");

    let requests = (0..8).map(|_| async {
        server
            .method(options.clone(), "/webdav/")
            .add_header(header::AUTHORIZATION, authorization.clone())
            .await
    });
    let responses = join_all(requests).await;

    for (index, response) in responses.into_iter().enumerate() {
        assert_eq!(
            response.status_code(),
            StatusCode::OK,
            "concurrent request {index} failed with {}",
            response.status_code()
        );
    }
}

#[tokio::test]
async fn webdav_wrong_password_after_cache_fill_is_counted_and_rate_limited() {
    let _webdav_test_guard = lock_webdav_test().await;
    let pool = create_test_db();
    let username = format!("webdav-wrong-{}", uuid::Uuid::new_v4());
    let password = "valid-password-123";
    create_webdav_user_with_password(&pool, &username, "wrong@example.com", password, "user");

    let mut config = test_config();
    config.security.password_attempts_per_identity = 1;
    config.security.password_attempts_per_source = 20;
    let app = create_app(
        create_test_config_manager(config),
        test_app_dependencies(pool, None),
    );
    let server =
        TestServer::new_with_config(app, TestServerConfig::builder().http_transport().build())
            .expect("server");

    let options = Method::from_bytes(b"OPTIONS").expect("OPTIONS method");
    let valid_auth = basic_auth_header(&username, password);
    let wrong_auth = basic_auth_header(&username, "wrong-password");

    server
        .method(options.clone(), "/webdav/")
        .add_header(header::AUTHORIZATION, valid_auth)
        .await
        .assert_status_ok();

    server
        .method(options.clone(), "/webdav/")
        .add_header(header::AUTHORIZATION, wrong_auth.clone())
        .await
        .assert_status_unauthorized();

    server
        .method(options, "/webdav/")
        .add_header(header::AUTHORIZATION, wrong_auth)
        .await
        .assert_status(StatusCode::TOO_MANY_REQUESTS);
}

#[tokio::test]
async fn webdav_password_change_invalidates_cached_credentials_within_ttl() {
    let _webdav_test_guard = lock_webdav_test().await;
    let pool = create_test_db();
    let username = format!("webdav-pwchange-{}", uuid::Uuid::new_v4());
    let old_password = "old-password-123";
    let new_password = "new-password-456";
    create_webdav_user_with_password(
        &pool,
        &username,
        "pwchange@example.com",
        old_password,
        "user",
    );

    let app = create_app(
        create_test_config_manager(test_config()),
        test_app_dependencies(pool, None),
    );
    let server =
        TestServer::new_with_config(app, TestServerConfig::builder().http_transport().build())
            .expect("server");

    let jwt = login_jwt(&server, &username, old_password).await;
    let options = Method::from_bytes(b"OPTIONS").expect("OPTIONS method");
    let old_auth = basic_auth_header(&username, old_password);
    let new_auth = basic_auth_header(&username, new_password);

    server
        .method(options.clone(), "/webdav/")
        .add_header(header::AUTHORIZATION, old_auth.clone())
        .await
        .assert_status_ok();

    server
        .post("/api/v1/user/change-password")
        .add_header(header::AUTHORIZATION, format!("Bearer {jwt}"))
        .json(&json!({
            "currentPassword": old_password,
            "newPassword": new_password,
        }))
        .await
        .assert_status_ok();

    server
        .method(options.clone(), "/webdav/")
        .add_header(header::AUTHORIZATION, old_auth)
        .await
        .assert_status_unauthorized();

    server
        .method(options, "/webdav/")
        .add_header(header::AUTHORIZATION, new_auth)
        .await
        .assert_status_ok();
}

#[tokio::test]
async fn webdav_auth_version_bump_via_logout_all_and_direct_sql_forces_miss() {
    let _webdav_test_guard = lock_webdav_test().await;
    let options = Method::from_bytes(b"OPTIONS").expect("OPTIONS method");

    // Variant 1: logout-all endpoint bumps auth_version and invalidates cache.
    {
        let pool = create_test_db();
        let username = format!("webdav-logout-{}", uuid::Uuid::new_v4());
        let password = "valid-password-123";
        create_webdav_user_with_password(&pool, &username, "logout@example.com", password, "user");

        let mut config = test_config();
        config.security.password_attempts_per_identity = 1;
        config.security.password_attempts_per_source = 20;
        let app = create_app(
            create_test_config_manager(config),
            test_app_dependencies(pool, None),
        );
        let server =
            TestServer::new_with_config(app, TestServerConfig::builder().http_transport().build())
                .expect("server");

        let jwt = login_jwt(&server, &username, password).await;
        let valid_auth = basic_auth_header(&username, password);
        let wrong_auth = basic_auth_header(&username, "wrong-password");

        server
            .method(options.clone(), "/webdav/")
            .add_header(header::AUTHORIZATION, valid_auth.clone())
            .await
            .assert_status_ok();

        // Fill identity bucket to limit (1).
        server
            .method(options.clone(), "/webdav/")
            .add_header(header::AUTHORIZATION, wrong_auth)
            .await
            .assert_status_unauthorized();

        // Cache hit skips the bucket and succeeds even while bucket is at limit.
        server
            .method(options.clone(), "/webdav/")
            .add_header(header::AUTHORIZATION, valid_auth.clone())
            .await
            .assert_status_ok();

        server
            .post("/api/v1/user/logout-all")
            .add_header(header::AUTHORIZATION, format!("Bearer {jwt}"))
            .await
            .assert_status_ok();

        // Must miss and run begin_password_attempt -> 429.
        server
            .method(options.clone(), "/webdav/")
            .add_header(header::AUTHORIZATION, valid_auth)
            .await
            .assert_status(StatusCode::TOO_MANY_REQUESTS);
    }

    // Variant 2: direct SQL auth_version bump (no explicit invalidate_user call).
    {
        let pool = create_test_db();
        let username = format!("webdav-sqlver-{}", uuid::Uuid::new_v4());
        let password = "valid-password-123";
        let user_id = create_webdav_user_with_password(
            &pool,
            &username,
            "sqlver@example.com",
            password,
            "user",
        );

        let mut config = test_config();
        config.security.password_attempts_per_identity = 1;
        config.security.password_attempts_per_source = 20;
        let app = create_app(
            create_test_config_manager(config),
            test_app_dependencies(pool.clone(), None),
        );
        let server =
            TestServer::new_with_config(app, TestServerConfig::builder().http_transport().build())
                .expect("server");

        let valid_auth = basic_auth_header(&username, password);
        let wrong_auth = basic_auth_header(&username, "wrong-password");

        server
            .method(options.clone(), "/webdav/")
            .add_header(header::AUTHORIZATION, valid_auth.clone())
            .await
            .assert_status_ok();

        server
            .method(options.clone(), "/webdav/")
            .add_header(header::AUTHORIZATION, wrong_auth)
            .await
            .assert_status_unauthorized();

        server
            .method(options.clone(), "/webdav/")
            .add_header(header::AUTHORIZATION, valid_auth.clone())
            .await
            .assert_status_ok();

        pool.get()
            .expect("database")
            .execute(
                "UPDATE users SET auth_version = auth_version + 1 WHERE id = ?1",
                [user_id],
            )
            .expect("bump auth_version");

        server
            .method(options, "/webdav/")
            .add_header(header::AUTHORIZATION, valid_auth)
            .await
            .assert_status(StatusCode::TOO_MANY_REQUESTS);
    }
}

#[tokio::test]
async fn webdav_deactivation_via_api_and_direct_sql_rejects_within_ttl() {
    let _webdav_test_guard = lock_webdav_test().await;
    let options = Method::from_bytes(b"OPTIONS").expect("OPTIONS method");

    // Variant 1: deactivate through /api/v1/user/update.
    {
        let pool = create_test_db();
        let admin_username = format!("webdav-admin-{}", uuid::Uuid::new_v4());
        let user_username = format!("webdav-deact-{}", uuid::Uuid::new_v4());
        let password = "valid-password-123";
        create_webdav_user_with_password(
            &pool,
            &admin_username,
            "admin-deact@example.com",
            password,
            "admin",
        );
        let user_id = create_webdav_user_with_password(
            &pool,
            &user_username,
            "user-deact@example.com",
            password,
            "user",
        );

        let app = create_app(
            create_test_config_manager(test_config()),
            test_app_dependencies(pool, None),
        );
        let server =
            TestServer::new_with_config(app, TestServerConfig::builder().http_transport().build())
                .expect("server");

        let admin_jwt = login_jwt(&server, &admin_username, password).await;
        let user_auth = basic_auth_header(&user_username, password);

        server
            .method(options.clone(), "/webdav/")
            .add_header(header::AUTHORIZATION, user_auth.clone())
            .await
            .assert_status_ok();

        server
            .post("/api/v1/user/update")
            .add_header(header::AUTHORIZATION, format!("Bearer {admin_jwt}"))
            .json(&json!({
                "userId": user_id,
                "isActive": false,
            }))
            .await
            .assert_status_ok();

        server
            .method(options.clone(), "/webdav/")
            .add_header(header::AUTHORIZATION, user_auth)
            .await
            .assert_status_unauthorized();
    }

    // Variant 2: deactivate by direct SQL (no explicit invalidate_user call).
    {
        let pool = create_test_db();
        let user_username = format!("webdav-sqldeact-{}", uuid::Uuid::new_v4());
        let password = "valid-password-123";
        let user_id = create_webdav_user_with_password(
            &pool,
            &user_username,
            "user-sqldeact@example.com",
            password,
            "user",
        );

        let app = create_app(
            create_test_config_manager(test_config()),
            test_app_dependencies(pool.clone(), None),
        );
        let server =
            TestServer::new_with_config(app, TestServerConfig::builder().http_transport().build())
                .expect("server");

        let user_auth = basic_auth_header(&user_username, password);

        server
            .method(options.clone(), "/webdav/")
            .add_header(header::AUTHORIZATION, user_auth.clone())
            .await
            .assert_status_ok();

        pool.get()
            .expect("database")
            .execute("UPDATE users SET is_active = 0 WHERE id = ?1", [user_id])
            .expect("deactivate user");

        server
            .method(options, "/webdav/")
            .add_header(header::AUTHORIZATION, user_auth)
            .await
            .assert_status_unauthorized();
    }
}

#[tokio::test]
async fn webdav_must_change_password_flag_rejects_cached_user_within_ttl() {
    let _webdav_test_guard = lock_webdav_test().await;
    let pool = create_test_db();
    let username = format!("webdav-mustchange-{}", uuid::Uuid::new_v4());
    let password = "valid-password-123";
    let user_id = create_webdav_user_with_password(
        &pool,
        &username,
        "mustchange@example.com",
        password,
        "user",
    );

    let app = create_app(
        create_test_config_manager(test_config()),
        test_app_dependencies(pool.clone(), None),
    );
    let server =
        TestServer::new_with_config(app, TestServerConfig::builder().http_transport().build())
            .expect("server");

    let options = Method::from_bytes(b"OPTIONS").expect("OPTIONS method");
    let auth = basic_auth_header(&username, password);

    server
        .method(options.clone(), "/webdav/")
        .add_header(header::AUTHORIZATION, auth.clone())
        .await
        .assert_status_ok();

    pool.get()
        .expect("database")
        .execute(
            "UPDATE users SET must_change_password = 1 WHERE id = ?1",
            [user_id],
        )
        .expect("set must_change_password");

    server
        .method(options, "/webdav/")
        .add_header(header::AUTHORIZATION, auth)
        .await
        .assert_status_unauthorized();
}

#[tokio::test]
async fn webdav_cache_ttl_expiry_forces_reverification_and_rate_limit_check() {
    let _webdav_test_guard = lock_webdav_test().await;
    let options = Method::from_bytes(b"OPTIONS").expect("OPTIONS method");
    let short_ttl = Duration::from_millis(300);

    // Variant 1: sleep past TTL, change hash via direct SQL without bumping auth_version -> 401.
    {
        let pool = create_test_db();
        let username = format!("webdav-ttl-hash-{}", uuid::Uuid::new_v4());
        let old_password = "old-password-123";
        let new_password = "new-password-456";
        let user_id = create_webdav_user_with_password(
            &pool,
            &username,
            "ttl-hash@example.com",
            old_password,
            "user",
        );

        let mut dependencies = test_app_dependencies(pool.clone(), None);
        dependencies.webdav_authentication_cache = WebDavAuthenticationCache::new(short_ttl);
        let app = create_app(create_test_config_manager(test_config()), dependencies);
        let server =
            TestServer::new_with_config(app, TestServerConfig::builder().http_transport().build())
                .expect("server");

        let old_auth = basic_auth_header(&username, old_password);
        server
            .method(options.clone(), "/webdav/")
            .add_header(header::AUTHORIZATION, old_auth.clone())
            .await
            .assert_status_ok();

        tokio::time::sleep(Duration::from_millis(350)).await;

        let new_hash = hash_password(new_password).expect("new hash");
        pool.get()
            .expect("database")
            .execute(
                "UPDATE users SET hashed_password = ?1 WHERE id = ?2",
                rusqlite::params![new_hash, user_id],
            )
            .expect("update password hash without bumping auth_version");

        server
            .method(options.clone(), "/webdav/")
            .add_header(header::AUTHORIZATION, old_auth)
            .await
            .assert_status_unauthorized();
    }

    // Variant 2: identity limit 1, fill cache, send one wrong password, sleep past TTL,
    // then send valid credentials -> 429 (proves expired entry runs begin_password_attempt).
    {
        let pool = create_test_db();
        let username = format!("webdav-ttl-limit-{}", uuid::Uuid::new_v4());
        let password = "valid-password-123";
        create_webdav_user_with_password(
            &pool,
            &username,
            "ttl-limit@example.com",
            password,
            "user",
        );

        let mut config = test_config();
        config.security.password_attempts_per_identity = 1;
        config.security.password_attempts_per_source = 20;
        let mut dependencies = test_app_dependencies(pool, None);
        dependencies.webdav_authentication_cache = WebDavAuthenticationCache::new(short_ttl);
        let app = create_app(create_test_config_manager(config), dependencies);
        let server =
            TestServer::new_with_config(app, TestServerConfig::builder().http_transport().build())
                .expect("server");

        let valid_auth = basic_auth_header(&username, password);
        let wrong_auth = basic_auth_header(&username, "wrong-password");

        server
            .method(options.clone(), "/webdav/")
            .add_header(header::AUTHORIZATION, valid_auth.clone())
            .await
            .assert_status_ok();

        server
            .method(options.clone(), "/webdav/")
            .add_header(header::AUTHORIZATION, wrong_auth)
            .await
            .assert_status_unauthorized();

        tokio::time::sleep(Duration::from_millis(350)).await;

        server
            .method(options, "/webdav/")
            .add_header(header::AUTHORIZATION, valid_auth)
            .await
            .assert_status(StatusCode::TOO_MANY_REQUESTS);
    }
}
