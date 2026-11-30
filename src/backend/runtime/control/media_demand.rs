use std::{
    collections::{HashMap, VecDeque},
    sync::{Arc, Mutex},
    time::{Duration, Instant},
};

use tokio::sync::watch;
use uuid::Uuid;

use crate::config::MediaProcessConfig;

const IDLE: Duration = Duration::from_secs(120);

#[derive(Clone, Debug)]
pub struct DemandCancellation(Arc<watch::Sender<bool>>);

impl DemandCancellation {
    fn new() -> Self {
        Self(Arc::new(watch::channel(false).0))
    }

    pub fn is_cancelled(&self) -> bool {
        *self.0.borrow()
    }

    pub async fn cancelled(&self) {
        let mut receiver = self.0.subscribe();
        let _ = receiver.wait_for(|cancelled| *cancelled).await;
    }
}

struct Session {
    id: Uuid,
    generation: u64,
    touched: Instant,
    pending: VecDeque<i64>,
    leases: HashMap<i64, DemandCancellation>,
}

impl Session {
    fn enqueue(&mut self, media: i64) -> bool {
        if self.pending.len() == 64
            || self.pending.contains(&media)
            || self.leases.contains_key(&media)
        {
            return false;
        }
        self.pending.push_back(media);
        true
    }
    fn cancel(self) -> usize {
        for token in self.leases.values() {
            token.0.send_replace(true);
        }
        self.pending.len() + self.leases.len()
    }
}

#[derive(Default)]
struct RegistryState {
    // Users rotate after admission. Sessions are ordered by last access.
    users: HashMap<i64, VecDeque<Session>>,
    rotation: VecDeque<i64>,
}

impl RegistryState {
    fn expire(&mut self, now: Instant) {
        self.users.retain(|_, sessions| {
            while sessions
                .front()
                .is_some_and(|s| now.duration_since(s.touched) >= IDLE)
            {
                sessions.pop_front().unwrap().cancel();
            }
            !sessions.is_empty()
        });
        self.rotation.retain(|id| self.users.contains_key(id));
    }

    fn touch(
        &mut self,
        user: i64,
        id: Uuid,
        generation: u64,
        now: Instant,
    ) -> (Option<&mut Session>, usize) {
        self.expire(now);
        let sessions = self.users.entry(user).or_insert_with(|| {
            self.rotation.push_back(user);
            VecDeque::new()
        });
        let mut cancelled = 0;
        if let Some(i) = sessions.iter().position(|s| s.id == id) {
            if sessions[i].generation > generation {
                return (None, 0);
            }
            let mut old = sessions.remove(i).unwrap();
            if old.generation == generation {
                old.touched = now;
                sessions.push_back(old);
                return (sessions.back_mut(), 0);
            }
            cancelled = old.cancel();
        } else if sessions.len() == 4 {
            cancelled = sessions.pop_front().unwrap().cancel();
        }
        sessions.push_back(Session {
            id,
            generation,
            touched: now,
            pending: VecDeque::new(),
            leases: HashMap::new(),
        });
        (sessions.back_mut(), cancelled)
    }
}

#[derive(Default, Clone)]
pub struct MediaDemandRegistry(Arc<Mutex<RegistryState>>);

impl MediaDemandRegistry {
    pub fn begin(&self, user: i64, id: Uuid, generation: u64) -> (bool, usize) {
        let mut state = self.0.lock().unwrap();
        let (session, count) = state.touch(user, id, generation, Instant::now());
        (session.is_some(), count)
    }
    pub fn register(&self, user: i64, id: Uuid, generation: u64, media: i64) -> bool {
        let mut state = self.0.lock().unwrap();
        let (Some(s), _) = state.touch(user, id, generation, Instant::now()) else {
            return false;
        };
        s.enqueue(media)
    }
    // A repair can finish after end or a newer generation. Never recreate that session.
    pub fn register_current(&self, user: i64, id: Uuid, generation: u64, media: i64) -> bool {
        let mut state = self.0.lock().unwrap();
        state.expire(Instant::now());
        state
            .users
            .get_mut(&user)
            .and_then(|sessions| {
                sessions
                    .iter_mut()
                    .find(|s| s.id == id && s.generation == generation)
            })
            .is_some_and(|s| s.enqueue(media))
    }
    pub fn end(&self, user: i64, id: Uuid) -> usize {
        let mut state = self.0.lock().unwrap();
        state.expire(Instant::now());
        let Some(sessions) = state.users.get_mut(&user) else {
            return 0;
        };
        let Some(j) = sessions.iter().position(|s| s.id == id) else {
            return 0;
        };
        let count = sessions.remove(j).unwrap().cancel();
        if sessions.is_empty() {
            state.users.remove(&user);
            state.rotation.retain(|id| *id != user);
        }
        count
    }
    pub fn expire(&self) {
        self.0.lock().unwrap().expire(Instant::now());
    }
    pub fn lease_next(&self, config: &MediaProcessConfig) -> Option<DemandLease> {
        let mut state = self.0.lock().unwrap();
        state.expire(Instant::now());
        let index = state.rotation.iter().position(|user| {
            let sessions = &state.users[user];
            sessions.iter().map(|s| s.leases.len()).sum::<usize>()
                < config.effective_generation_concurrency(*user)
                && sessions.iter().any(|s| !s.pending.is_empty())
        })?;
        let user = state.rotation.remove(index).unwrap();
        state.rotation.push_back(user);
        let sessions = state.users.get_mut(&user).unwrap();
        let session = sessions
            .iter_mut()
            .rev()
            .find(|s| !s.pending.is_empty())
            .unwrap();
        let media_id = session.pending.pop_front().unwrap();
        let token = DemandCancellation::new();
        session.leases.insert(media_id, token.clone());
        let lease = DemandLease {
            registry: self.clone(),
            user,
            session: session.id,
            media_id,
            token,
        };
        Some(lease)
    }
}

pub struct DemandLease {
    registry: MediaDemandRegistry,
    pub user: i64,
    pub session: Uuid,
    pub media_id: i64,
    pub token: DemandCancellation,
}

impl Drop for DemandLease {
    fn drop(&mut self) {
        let mut state = self.registry.0.lock().unwrap();
        if let Some(s) = state
            .users
            .get_mut(&self.user)
            .and_then(|ss| ss.iter_mut().find(|s| s.id == self.session))
        {
            if s.leases
                .get(&self.media_id)
                .is_some_and(|t| Arc::ptr_eq(&t.0, &self.token.0))
            {
                s.leases.remove(&self.media_id);
            }
        }
    }
}

#[cfg(test)]
#[path = "../../../../tests/backend/runtime/control/media_demand.rs"]
mod tests;
