use std::time::Duration;

use momento_api::executor::ExecutorErrorKind;
use momento_api::webdav::WebDavAuthenticationCache;

use crate::test_utils::{create_test_db, test_executor_handles};

#[test]
fn lookup_after_insert_hits() {
    let cache = WebDavAuthenticationCache::new(Duration::from_secs(15));
    let digest = [0x42u8; 32];

    assert!(!cache.lookup(7, &digest));
    cache.insert(7, digest);
    assert!(cache.lookup(7, &digest));
}

#[test]
fn lookup_with_different_digest_misses_and_keeps_entry() {
    let cache = WebDavAuthenticationCache::new(Duration::from_secs(15));
    let valid_digest = [0x11u8; 32];
    let wrong_digest = [0x22u8; 32];

    cache.insert(9, valid_digest);
    assert!(!cache.lookup(9, &wrong_digest));
    assert!(cache.lookup(9, &valid_digest));
}

#[tokio::test]
async fn expired_entry_misses() {
    let cache = WebDavAuthenticationCache::new(Duration::from_millis(50));
    let digest = [0x33u8; 32];

    cache.insert(11, digest);
    assert!(cache.lookup(11, &digest));

    tokio::time::sleep(Duration::from_millis(80)).await;
    assert!(!cache.lookup(11, &digest));
}

#[test]
fn invalidate_user_removes_only_that_users_entry() {
    let cache = WebDavAuthenticationCache::new(Duration::from_secs(15));
    let first_digest = [0xAAu8; 32];
    let second_digest = [0xBBu8; 32];

    cache.insert(1, first_digest);
    cache.insert(2, second_digest);

    cache.invalidate_user(1);

    assert!(!cache.lookup(1, &first_digest));
    assert!(cache.lookup(2, &second_digest));
}

#[tokio::test]
async fn separate_caches_produce_different_digests_for_same_input() {
    let pool = create_test_db();
    let executors = test_executor_handles(pool);

    let first_cache = WebDavAuthenticationCache::new(Duration::from_secs(15));
    let second_cache = WebDavAuthenticationCache::new(Duration::from_secs(15));

    let first_digest = first_cache
        .compute_digest(&executors.cpu, 42, 1, "$argon2id$hash", "secret-password")
        .await
        .expect("first digest");
    let second_digest = second_cache
        .compute_digest(&executors.cpu, 42, 1, "$argon2id$hash", "secret-password")
        .await
        .expect("second digest");

    assert_ne!(first_digest, second_digest);

    let repeated_first_digest = first_cache
        .compute_digest(&executors.cpu, 42, 1, "$argon2id$hash", "secret-password")
        .await
        .expect("repeated first digest");
    assert_eq!(first_digest, repeated_first_digest);
}

#[tokio::test]
async fn compute_digest_rejects_oversized_input_as_invalid_input() {
    let pool = create_test_db();
    let executors = test_executor_handles(pool);
    let cache = WebDavAuthenticationCache::new(Duration::from_secs(15));

    let oversized_password = "a".repeat(4097);
    let error = cache
        .compute_digest(&executors.cpu, 1, 1, "$argon2id$hash", &oversized_password)
        .await
        .expect_err("oversized digest input should be rejected");
    assert_eq!(error.kind, ExecutorErrorKind::InvalidInput);
}
