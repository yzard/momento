use std::collections::HashMap;
use std::sync::{Arc, Mutex, Weak};
use std::time::{Duration, Instant};

use rand::rngs::OsRng;
use rand::RngCore;
use subtle::ConstantTimeEq;

use crate::executor::{CpuExecutorHandle, ExecutorError};

pub const WEBDAV_AUTHENTICATION_CACHE_TTL: Duration = Duration::from_secs(15);

struct CacheEntry {
    digest: [u8; 32],
    expires_at: Instant,
}

struct WebDavAuthenticationCacheInner {
    key: [u8; 32],
    ttl: Duration,
    entries: Mutex<HashMap<i64, CacheEntry>>,
    flights: Mutex<HashMap<i64, Weak<tokio::sync::Mutex<()>>>>,
}

#[derive(Clone)]
pub struct WebDavAuthenticationCache {
    inner: Arc<WebDavAuthenticationCacheInner>,
}

pub(crate) struct WebDavFlightGuard {
    cache: Arc<WebDavAuthenticationCacheInner>,
    user_id: i64,
    permit: Option<tokio::sync::OwnedMutexGuard<()>>,
}

impl Drop for WebDavFlightGuard {
    fn drop(&mut self) {
        self.permit.take();
        let mut flights = self
            .cache
            .flights
            .lock()
            .unwrap_or_else(std::sync::PoisonError::into_inner);
        if flights
            .get(&self.user_id)
            .is_some_and(|weak| weak.strong_count() == 0)
        {
            flights.remove(&self.user_id);
        }
    }
}

impl WebDavAuthenticationCache {
    pub fn new(ttl: Duration) -> Self {
        let mut key = [0u8; 32];
        OsRng.fill_bytes(&mut key);
        Self {
            inner: Arc::new(WebDavAuthenticationCacheInner {
                key,
                ttl,
                entries: Mutex::new(HashMap::new()),
                flights: Mutex::new(HashMap::new()),
            }),
        }
    }

    pub async fn compute_digest(
        &self,
        cpu: &CpuExecutorHandle,
        user_id: i64,
        auth_version: i64,
        password_hash: &str,
        password: &str,
    ) -> Result<[u8; 32], ExecutorError> {
        cpu.webdav_credential_digest_request(
            self.inner.key,
            user_id,
            auth_version,
            password_hash.to_string(),
            password.to_string(),
        )
        .await
    }

    pub fn lookup(&self, user_id: i64, digest: &[u8; 32]) -> bool {
        let now = Instant::now();
        let mut entries = self
            .inner
            .entries
            .lock()
            .unwrap_or_else(std::sync::PoisonError::into_inner);
        let Some(entry) = entries.get(&user_id) else {
            return false;
        };
        if now >= entry.expires_at {
            entries.remove(&user_id);
            return false;
        }
        bool::from(entry.digest.ct_eq(digest))
    }

    pub fn insert(&self, user_id: i64, digest: [u8; 32]) {
        let now = Instant::now();
        let mut entries = self
            .inner
            .entries
            .lock()
            .unwrap_or_else(std::sync::PoisonError::into_inner);
        entries.retain(|_, entry| entry.expires_at > now);
        if let Some(expires_at) = now.checked_add(self.inner.ttl) {
            if expires_at > now {
                entries.insert(user_id, CacheEntry { digest, expires_at });
            }
        }
    }

    pub fn invalidate_user(&self, user_id: i64) {
        let mut entries = self
            .inner
            .entries
            .lock()
            .unwrap_or_else(std::sync::PoisonError::into_inner);
        entries.remove(&user_id);
    }

    pub(crate) async fn acquire_flight(&self, user_id: i64) -> WebDavFlightGuard {
        let mutex = {
            let mut flights = self
                .inner
                .flights
                .lock()
                .unwrap_or_else(std::sync::PoisonError::into_inner);
            flights.retain(|_, weak| weak.strong_count() > 0);
            if let Some(existing) = flights.get(&user_id).and_then(Weak::upgrade) {
                existing
            } else {
                let created = Arc::new(tokio::sync::Mutex::new(()));
                flights.insert(user_id, Arc::downgrade(&created));
                created
            }
        };
        let permit = mutex.lock_owned().await;
        WebDavFlightGuard {
            cache: Arc::clone(&self.inner),
            user_id,
            permit: Some(permit),
        }
    }
}
