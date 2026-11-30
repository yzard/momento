use axum::{
    body::Body,
    extract::{ConnectInfo, State},
    http::{header, Request, StatusCode},
    middleware::Next,
    response::{IntoResponse, Response},
};
use base64::Engine;
use std::net::SocketAddr;
use tracing::{error, warn};

use crate::auth::AppState;
use crate::database::operations::{UserAuthIdentifier, UserForAuthentication};
use crate::error::AppError;
use crate::executor::ExecutorErrorKind;

#[derive(Clone)]
pub struct WebDAVUser {
    pub id: i64,
    pub username: String,
}

pub async fn basic_auth_middleware(
    State(state): State<AppState>,
    mut request: Request<Body>,
    next: Next,
) -> Response {
    let config = state.config.current();
    let auth_header = request
        .headers()
        .get(header::AUTHORIZATION)
        .and_then(|h| h.to_str().ok());
    let peer_address = request
        .extensions()
        .get::<ConnectInfo<SocketAddr>>()
        .map(|peer| peer.0);
    let client_ip = state
        .authentication_protection
        .client_source(request.headers(), peer_address);

    let Some(auth_value) = auth_header else {
        warn!(
            "WebDAV auth failed: missing Authorization header from {}",
            client_ip
        );
        return unauthorized_response(&config.webdav.realm);
    };

    let Some(credentials) = auth_value.strip_prefix("Basic ") else {
        warn!(
            "WebDAV auth failed: unsupported auth scheme from {}",
            client_ip
        );
        return unauthorized_response(&config.webdav.realm);
    };

    let decoded = match base64::engine::general_purpose::STANDARD.decode(credentials) {
        Ok(d) => d,
        Err(_) => {
            warn!(
                "WebDAV auth failed: invalid base64 credentials from {}",
                client_ip
            );
            return unauthorized_response(&config.webdav.realm);
        }
    };

    let cred_str = match String::from_utf8(decoded) {
        Ok(s) => s,
        Err(_) => {
            warn!(
                "WebDAV auth failed: credentials not valid UTF-8 from {}",
                client_ip
            );
            return unauthorized_response(&config.webdav.realm);
        }
    };

    let Some((username, password)) = cred_str.split_once(':') else {
        warn!(
            "WebDAV auth failed: credentials missing separator from {}",
            client_ip
        );
        return unauthorized_response(&config.webdav.realm);
    };

    let initial_user = match state
        .executors
        .sqlite
        .load_user_for_authentication_request(UserAuthIdentifier::Username(username.to_string()))
        .await
    {
        Ok(user) => user,
        Err(error) if error.kind == ExecutorErrorKind::InvalidInput => None,
        Err(error) => {
            error!("WebDAV auth failed: database error: {}", error);
            return (StatusCode::INTERNAL_SERVER_ERROR, "Database error").into_response();
        }
    };

    let mut flight_guard = None;
    if let Some(user) = initial_user {
        let digest = match compute_webdav_digest(&state, &user, password).await {
            Ok(digest) => digest,
            Err(error) => return error.into_response(),
        };
        if digest
            .as_ref()
            .is_some_and(|digest| state.webdav_authentication_cache.lookup(user.id, digest))
        {
            return complete_cached_authentication(
                &state,
                &config.webdav.realm,
                &client_ip,
                user,
                request,
                next,
            )
            .await;
        }

        let guard = state
            .webdav_authentication_cache
            .acquire_flight(user.id)
            .await;

        let rechecked_user = match state
            .executors
            .sqlite
            .load_user_for_authentication_request(UserAuthIdentifier::Username(
                username.to_string(),
            ))
            .await
        {
            Ok(user) => user,
            Err(error) if error.kind == ExecutorErrorKind::InvalidInput => None,
            Err(error) => {
                error!("WebDAV auth failed: database error: {}", error);
                return (StatusCode::INTERNAL_SERVER_ERROR, "Database error").into_response();
            }
        };
        if let Some(rechecked_user) = rechecked_user {
            let rechecked_digest = if rechecked_user.id == user.id
                && rechecked_user.auth_version == user.auth_version
                && rechecked_user.hashed_password == user.hashed_password
            {
                digest
            } else {
                match compute_webdav_digest(&state, &rechecked_user, password).await {
                    Ok(digest) => digest,
                    Err(error) => return error.into_response(),
                }
            };
            if rechecked_digest.as_ref().is_some_and(|digest| {
                state
                    .webdav_authentication_cache
                    .lookup(rechecked_user.id, digest)
            }) {
                drop(guard);
                return complete_cached_authentication(
                    &state,
                    &config.webdav.realm,
                    &client_ip,
                    rechecked_user,
                    request,
                    next,
                )
                .await;
            }
        }
        flight_guard = Some(guard);
    }

    if let Err(error) = state
        .authentication_protection
        .begin_password_attempt(&client_ip, username)
        .await
    {
        return error.into_response();
    }

    let user_result = match state
        .executors
        .sqlite
        .load_user_for_authentication_request(UserAuthIdentifier::Username(username.to_string()))
        .await
    {
        Ok(user) => user,
        Err(error) => {
            error!("WebDAV auth failed: database error: {}", error);
            return (StatusCode::INTERNAL_SERVER_ERROR, "Database error").into_response();
        }
    };
    let verified = match state
        .authentication_protection
        .verify_password(
            password,
            user_result
                .as_ref()
                .map(|user| user.hashed_password.as_str()),
        )
        .await
    {
        Ok(verified) => verified,
        Err(error) => return error.into_response(),
    };

    let Some(user) = user_result else {
        warn!(
            "WebDAV auth failed: unknown user {} from {}",
            username, client_ip
        );
        return unauthorized_response(&config.webdav.realm);
    };

    if !user.is_active
        || !verified
        || user.must_change_password
        || state.admin_password_reset.requires_password_change(user.id)
    {
        warn!(
            "WebDAV auth failed: invalid or restricted credentials for user {} from {}",
            user.username, client_ip
        );
        return unauthorized_response(&config.webdav.realm);
    }
    if let Err(error) = state
        .authentication_protection
        .record_password_success(&client_ip, username)
        .await
    {
        return error.into_response();
    }

    match compute_webdav_digest(&state, &user, password).await {
        Ok(Some(digest)) => state.webdav_authentication_cache.insert(user.id, digest),
        Ok(None) => {}
        Err(error) => return error.into_response(),
    }
    drop(flight_guard);

    request.extensions_mut().insert(WebDAVUser {
        id: user.id,
        username: user.username,
    });

    next.run(request).await
}

async fn compute_webdav_digest(
    state: &AppState,
    user: &UserForAuthentication,
    password: &str,
) -> Result<Option<[u8; 32]>, AppError> {
    match state
        .webdav_authentication_cache
        .compute_digest(
            &state.executors.cpu,
            user.id,
            user.auth_version,
            &user.hashed_password,
            password,
        )
        .await
    {
        Ok(digest) => Ok(Some(digest)),
        Err(error) if error.kind == ExecutorErrorKind::InvalidInput => Ok(None),
        Err(error) => Err(AppError::from(error)),
    }
}

async fn complete_cached_authentication(
    state: &AppState,
    realm: &str,
    client_ip: &str,
    user: UserForAuthentication,
    mut request: Request<Body>,
    next: Next,
) -> Response {
    if !user.is_active
        || user.must_change_password
        || state.admin_password_reset.requires_password_change(user.id)
    {
        state.webdav_authentication_cache.invalidate_user(user.id);
        warn!(
            "WebDAV auth failed: invalid or restricted credentials for user {} from {}",
            user.username, client_ip
        );
        return unauthorized_response(realm);
    }

    request.extensions_mut().insert(WebDAVUser {
        id: user.id,
        username: user.username,
    });

    next.run(request).await
}

pub async fn path_guard_middleware(request: Request<Body>, next: Next) -> Response {
    let webdav_user = request.extensions().get::<WebDAVUser>().cloned();
    let client_ip = request
        .extensions()
        .get::<ConnectInfo<SocketAddr>>()
        .map_or_else(|| "unknown".to_string(), |peer| peer.ip().to_string());

    match webdav_user {
        Some(_) => next.run(request).await,
        None => {
            warn!(
                "WebDAV path guard denied unauthenticated request from {}",
                client_ip
            );
            (StatusCode::UNAUTHORIZED, "Not authenticated").into_response()
        }
    }
}

fn unauthorized_response(realm: &str) -> Response {
    (
        StatusCode::UNAUTHORIZED,
        [(
            header::WWW_AUTHENTICATE,
            format!("Basic realm=\"{}\"", realm),
        )],
        "Authentication required",
    )
        .into_response()
}
