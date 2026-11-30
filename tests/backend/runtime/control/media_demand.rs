use super::*;

#[test]
fn fair_claims_and_hot_limits_do_not_preempt() {
    let registry = MediaDemandRegistry::default();
    let mut config = MediaProcessConfig {
        user_generation_concurrency: 1,
        ..Default::default()
    };
    let id = Uuid::new_v4();
    for u in 1..=3 {
        for m in 1..=3 {
            assert!(registry.register(u, id, 1, m));
        }
    }
    let held: Vec<_> = (0..3)
        .map(|_| registry.lease_next(&config).unwrap())
        .collect();
    assert_eq!(held.iter().map(|l| l.user).collect::<Vec<_>>(), [1, 2, 3]);
    assert!(registry.lease_next(&config).is_none());
    config
        .user_generation_concurrency_overrides
        .insert("2".into(), 2);
    let extra = registry.lease_next(&config).unwrap();
    assert_eq!(extra.user, 2);
    config.user_generation_concurrency_overrides.clear();
    assert!(!extra.token.is_cancelled());
    assert_eq!(registry.end(2, id), 3);
    assert!(extra.token.is_cancelled());
    assert!(!held[0].token.is_cancelled());
}
#[test]
fn reordered_generations_bounds_and_slot_reuse() {
    let registry = MediaDemandRegistry::default();
    let config = MediaProcessConfig {
        user_generation_concurrency: 1,
        ..Default::default()
    };
    let id = Uuid::new_v4();
    for m in 1..=64 {
        assert!(registry.register(1, id, 1, m));
    }
    assert!(!registry.register(1, id, 1, 65));
    let old = registry.lease_next(&config).unwrap();
    assert_eq!(registry.begin(1, id, 1), (true, 0));
    assert!(registry.register(1, id, 2, 1));
    assert!(old.token.is_cancelled());
    assert_eq!(registry.begin(1, id, 1), (false, 0));
    assert!(!registry.register(1, id, 1, 2));
    let replacement = registry.lease_next(&config).unwrap();
    drop(old);
    assert!(registry.register(1, id, 2, 2));
    assert!(registry.lease_next(&config).is_none());
    for _ in 0..4 {
        registry.begin(1, Uuid::new_v4(), 1);
    }
    assert!(replacement.token.is_cancelled());
    assert_eq!(registry.end(1, id), 0);
    registry.0.lock().unwrap().expire(Instant::now() + IDLE);
    assert!(registry.0.lock().unwrap().users.is_empty());
}

#[test]
fn idle_expiry_releases_leases_and_a_delayed_repair_cannot_revive_an_ended_generation() {
    let registry = MediaDemandRegistry::default();
    let id = Uuid::new_v4();
    registry.register(1, id, 1, 23);
    let lease = registry.lease_next(&MediaProcessConfig::default()).unwrap();
    registry.0.lock().unwrap().expire(Instant::now() + IDLE);
    assert!(lease.token.is_cancelled());
    assert!(!registry.register_current(1, id, 1, 23));
    registry.begin(1, id, 2);
    assert!(!registry.register_current(1, id, 1, 23));
    assert!(registry.register_current(1, id, 2, 23));
    assert_eq!(registry.end(1, id), 1);
}
