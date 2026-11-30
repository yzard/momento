use axum::http::HeaderMap;
use uuid::Uuid;

use crate::error::AppError;

#[derive(Clone, Copy)]
pub(crate) struct LoadHint {
    pub session: Uuid,
    pub generation: u64,
}

pub(super) fn session_id(raw: &str) -> Result<Uuid, AppError> {
    Uuid::parse_str(raw)
        .ok()
        .filter(|id| {
            raw.len() == 36
                && id.get_version_num() == 4
                && id.get_variant() == uuid::Variant::RFC4122
        })
        .ok_or_else(|| AppError::BadRequest("sessionId must be a UUIDv4".into()))
}

impl LoadHint {
    pub fn new(id: &str, generation: i64) -> Result<Self, AppError> {
        if !(1..=9_007_199_254_740_991).contains(&generation) {
            return Err(AppError::BadRequest(
                "generation is outside the supported range".into(),
            ));
        }
        Ok(Self {
            session: session_id(id)?,
            generation: generation as u64,
        })
    }
    pub fn parse(headers: &HeaderMap) -> Option<Self> {
        let raw = headers.get("momento-load-generation")?.to_str().ok()?;
        if !raw.bytes().all(|b| b.is_ascii_digit()) {
            return None;
        }
        Self::new(
            headers.get("momento-load-session")?.to_str().ok()?,
            raw.parse().ok()?,
        )
        .ok()
    }
    pub fn register(self, state: &crate::auth::AppState, user: i64, media: i64) {
        if state
            .scheduler
            .media_demand()
            .register(user, self.session, self.generation, media)
        {
            state.scheduler.wake_metadata();
        }
    }
}
