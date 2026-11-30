use axum::{extract::State, response::Response, routing::post, Router};

use crate::auth::{AppState, CurrentUser, RequireAdmin, RESERVED_ADMIN_USERNAME};
use crate::database::operations::{
    CreateUser, CreateUserOutcome, DeleteUserOutcome, UpdateUser, UpdateUserOutcome, UserRecord,
};
use crate::error::{AppError, AppResult};
use crate::models::{
    UserCreateRequest, UserDeleteRequest, UserListResponse, UserResponse, UserUpdateRequest,
};
use crate::routes::{render_json, render_message, CpuJson};

pub fn router() -> Router<AppState> {
    Router::new()
        .route("/user/create", post(create_user))
        .route("/user/list", post(list_users))
        .route("/user/get", post(get_user))
        .route(
            "/user/update-generation-concurrency",
            post(update_generation_concurrency),
        )
        .route("/user/update", post(update_user))
        .route("/user/delete", post(delete_user))
}

fn user_response(config: &crate::config::Config, record: UserRecord) -> UserResponse {
    let is_reserved = record.username == RESERVED_ADMIN_USERNAME;
    UserResponse {
        generation_concurrency: config
            .media_process
            .user_generation_concurrency_overrides
            .get(&record.id.to_string())
            .copied(),
        effective_generation_concurrency: config
            .media_process
            .effective_generation_concurrency(record.id),
        id: record.id,
        username: record.username,
        email: record.email,
        role: record.role,
        is_reserved,
        must_change_password: record.must_change_password,
        is_active: record.is_active,
        created_at: record.created_at,
    }
}

async fn create_user(
    State(state): State<AppState>,
    RequireAdmin(_): RequireAdmin,
    CpuJson(request): CpuJson<UserCreateRequest>,
) -> AppResult<Response> {
    if request.password.len() < 8 {
        return Err(AppError::BadRequest(
            "Password must be at least 8 characters".to_string(),
        ));
    }
    let hashed = state
        .authentication_protection
        .hash_password(&request.password)
        .await?;

    match state
        .executors
        .sqlite
        .create_user_request(CreateUser {
            username: request.username,
            email: request.email,
            password_hash: hashed,
            role: request.role,
        })
        .await?
    {
        CreateUserOutcome::Duplicate => Err(AppError::BadRequest(
            "Username or email already exists".to_string(),
        )),
        CreateUserOutcome::Created(user) => {
            render_json(&state, user_response(&state.config.current(), user)).await
        }
    }
}

async fn list_users(
    State(state): State<AppState>,
    RequireAdmin(_): RequireAdmin,
) -> AppResult<Response> {
    let config = state.config.current();
    let users = state
        .executors
        .sqlite
        .list_users_request()
        .await?
        .into_iter()
        .map(|u| user_response(&config, u))
        .collect();

    render_json(
        &state,
        UserListResponse {
            users,
            generation_concurrency_default: config.media_process.user_generation_concurrency,
            generation_concurrency_maximum: config.thread_pool.cpu_workers,
        },
    )
    .await
}

async fn get_user(State(state): State<AppState>, current_user: CurrentUser) -> AppResult<Response> {
    let mut user = user_response(
        &state.config.current(),
        state
            .executors
            .sqlite
            .load_user_record_request(current_user.id)
            .await?
            .ok_or_else(|| AppError::NotFound("User not found".to_string()))?,
    );
    user.must_change_password = current_user.must_change_password;

    render_json(&state, user).await
}

async fn update_user(
    State(state): State<AppState>,
    RequireAdmin(admin): RequireAdmin,
    CpuJson(request): CpuJson<UserUpdateRequest>,
) -> AppResult<Response> {
    let user_id = request.user_id;
    match state
        .executors
        .sqlite
        .update_user_request(UpdateUser {
            administrator_id: admin.id,
            user_id,
            role: request.role,
            is_active: request.is_active,
        })
        .await?
    {
        UpdateUserOutcome::NotFound => Err(AppError::NotFound("User not found".to_string())),
        UpdateUserOutcome::CannotDemoteSelf => {
            Err(AppError::BadRequest("Cannot demote yourself".to_string()))
        }
        UpdateUserOutcome::CannotDeactivateSelf => Err(AppError::BadRequest(
            "Cannot deactivate yourself".to_string(),
        )),
        UpdateUserOutcome::CannotDeactivateReservedAdmin => Err(AppError::Conflict(
            "The reserved admin account cannot be deactivated".to_string(),
        )),
        UpdateUserOutcome::Updated(user) => {
            state.webdav_authentication_cache.invalidate_user(user.id);
            render_json(&state, user_response(&state.config.current(), user)).await
        }
    }
}

async fn delete_user(
    State(state): State<AppState>,
    RequireAdmin(admin): RequireAdmin,
    CpuJson(request): CpuJson<UserDeleteRequest>,
) -> AppResult<Response> {
    if request.user_id == admin.id {
        return Err(AppError::BadRequest("Cannot delete yourself".to_string()));
    }

    match state
        .executors
        .sqlite
        .delete_user_request(request.user_id)
        .await?
    {
        DeleteUserOutcome::NotFound => {
            return Err(AppError::NotFound("User not found".to_string()));
        }
        DeleteUserOutcome::CannotDeleteReservedAdmin => {
            return Err(AppError::Conflict(
                "The reserved admin account cannot be deleted".to_string(),
            ));
        }
        DeleteUserOutcome::Deleted => {
            if state
                .config
                .current()
                .media_process
                .user_generation_concurrency_overrides
                .contains_key(&request.user_id.to_string())
            {
                if let Err(error) = state
                    .config
                    .set_generation_concurrency(request.user_id, None)
                    .await
                {
                    tracing::warn!(user=request.user_id,%error,"Could not prune concurrency override");
                }
            }
            state
                .webdav_authentication_cache
                .invalidate_user(request.user_id);
        }
    }

    render_message(&state, "User deleted successfully").await
}

async fn update_generation_concurrency(
    State(state): State<AppState>,
    RequireAdmin(_): RequireAdmin,
    CpuJson(request): CpuJson<crate::models::GenerationConcurrencyRequest>,
) -> AppResult<Response> {
    let maximum = state.config.current().thread_pool.cpu_workers as i64;
    if request
        .generation_concurrency
        .is_some_and(|n| !(1..=maximum).contains(&n))
    {
        return Err(AppError::BadRequest(format!(
            "Generation concurrency must be between 1 and {maximum}"
        )));
    }
    let record = state
        .executors
        .sqlite
        .load_user_record_request(request.user_id)
        .await?
        .ok_or_else(|| AppError::NotFound("User not found".into()))?;
    state
        .config
        .set_generation_concurrency(
            record.id,
            request.generation_concurrency.map(|n| n as usize),
        )
        .await
        .map_err(|e| AppError::Internal(e.to_string()))?;
    // A deletion can commit while the file writer waits. Prune in either operation order.
    if state
        .executors
        .sqlite
        .load_user_record_request(record.id)
        .await?
        .is_none()
    {
        if let Err(error) = state
            .config
            .set_generation_concurrency(record.id, None)
            .await
        {
            tracing::warn!(user=record.id, %error, "Could not prune concurrency override");
        }
        return Err(AppError::NotFound("User not found".into()));
    }
    render_json(&state, user_response(&state.config.current(), record)).await
}
