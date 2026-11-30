pub(crate) mod hint;
use crate::{
    auth::{AppState, CurrentUser},
    error::AppResult,
    models::*,
    routes::{render_json, CpuJson},
};
use axum::{extract::State, response::Response, routing::post, Router};

pub fn router() -> Router<AppState> {
    Router::new()
        .route("/media-load/begin", post(begin))
        .route("/media-load/end", post(end))
}
async fn begin(
    State(state): State<AppState>,
    user: CurrentUser,
    CpuJson(request): CpuJson<BeginLoadRequest>,
) -> AppResult<Response> {
    let hint = hint::LoadHint::new(&request.session_id, request.generation)?;
    let (current, cancelled) =
        state
            .scheduler
            .media_demand()
            .begin(user.id, hint.session, hint.generation);
    render_json(
        &state,
        BeginLoadResponse {
            session_id: request.session_id,
            generation: request.generation,
            current,
            cancelled,
        },
    )
    .await
}
async fn end(
    State(state): State<AppState>,
    user: CurrentUser,
    CpuJson(request): CpuJson<EndLoadRequest>,
) -> AppResult<Response> {
    let cancelled = state
        .scheduler
        .media_demand()
        .end(user.id, hint::session_id(&request.session_id)?);
    render_json(&state, EndLoadResponse { cancelled }).await
}
