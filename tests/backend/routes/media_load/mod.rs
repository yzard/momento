use crate::test_utils::{
    create_test_app, create_test_media_with_gps_and_date, create_test_user, grant_media_access,
    test_config,
};
use axum::http::{header::AUTHORIZATION, StatusCode};
use axum_test::TestServer;
use momento_api::auth::create_access_token;
use serde_json::{json, Value};

#[tokio::test]
async fn hinted_get_supersedes_work_and_only_its_owner_can_end_it() {
    let (app, pool) = create_test_app();
    let owner = create_test_user(&pool, "hint-owner", "owner@example.com");
    let other = create_test_user(&pool, "hint-other", "other@example.com");
    let media =
        create_test_media_with_gps_and_date(&pool, "pending.jpg", 40., -74., "2024-01-15T10:30:00");
    grant_media_access(&pool, media, owner);
    let auth = |id| {
        format!(
            "Bearer {}",
            create_access_token(id, 0, "user", "user", &test_config(), None).unwrap()
        )
    };
    let server = TestServer::new(app).unwrap();
    let id = uuid::Uuid::new_v4().to_string();
    let begin = "/api/v1/media-load/begin";
    let end = "/api/v1/media-load/end";
    let start = json!({"sessionId":id,"generation":1});
    server
        .post(begin)
        .json(&start)
        .await
        .assert_status(StatusCode::UNAUTHORIZED);
    for bad in [
        json!({"sessionId":"bad","generation":1}),
        json!({"sessionId":id,"generation":0}),
        json!({"sessionId":id,"generation":9007199254740992_i64}),
        json!({"sessionId":id,"generation":"1"}),
    ] {
        server
            .post(begin)
            .add_header(AUTHORIZATION, auth(owner))
            .json(&bad)
            .await
            .assert_status_bad_request();
    }
    let response = server
        .post(begin)
        .add_header(AUTHORIZATION, auth(owner))
        .json(&start)
        .await;
    response.assert_status_ok();
    assert_eq!(
        response.json::<Value>(),
        json!({"sessionId":id,"generation":1,"current":true,"cancelled":0})
    );
    let path = format!("/api/v1/media/{media}/thumbnail");
    for generation in ["bad", "2"] {
        let result = server
            .get(&path)
            .add_header(AUTHORIZATION, auth(owner))
            .add_header("momento-load-session", id.clone())
            .add_header("momento-load-generation", generation)
            .await;
        result.assert_status(StatusCode::CONFLICT);
        result.assert_header("retry-after", "2");
    }
    let stale = server
        .post(begin)
        .add_header(AUTHORIZATION, auth(owner))
        .json(&start)
        .await;
    assert_eq!(stale.json::<Value>()["current"], false);
    for (user, count) in [(other, 0), (owner, 1), (owner, 0)] {
        let result = server
            .post(end)
            .add_header(AUTHORIZATION, auth(user))
            .json(&json!({"sessionId":id}))
            .await;
        assert_eq!(result.json::<Value>(), json!({"cancelled":count}));
    }
}
