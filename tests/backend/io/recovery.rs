use momento_api::io::recovery::{
    discard_incomplete_file_products_after_restart, recover_generic_file_operations,
    recover_startup_critical_file_operations,
};
use sha2::Digest;

#[test]
fn rollback_fifo_is_independent_of_cleanup_backlog_and_respects_retry_time() {
    use momento_api::database::queries::file_operations;
    let pool = crate::test_utils::create_test_db();
    let connection = pool.get().unwrap();
    for index in 1..1001 {
        connection.execute("INSERT INTO file_operation_groups(id,kind,owner_kind,owner_id,state,entry_count,recovery_order) VALUES (?,'test','test','1','cleanup_pending',1,?)", rusqlite::params![format!("cleanup-{index}"), index]).unwrap();
    }
    for (id, order, retry_at) in [
        ("rollback-later", 1002, 0),
        ("rollback-first", 1001, 0),
        ("rollback-delayed", 1000, i64::MAX),
    ] {
        connection.execute("INSERT INTO file_operation_groups(id,kind,owner_kind,owner_id,state,cancel_requested,entry_count,recovery_order,retry_at) VALUES (?,'test','test','1','rollback_pending',1,1,?,?)", rusqlite::params![id, order, retry_at]).unwrap();
    }
    let next = |query, active| {
        connection
            .query_row(query, [active], |row| row.get::<_, String>(0))
            .unwrap()
    };
    assert_eq!(
        next(file_operations::SELECT_NEXT_BLOCKING_RECOVERY_GROUP, "[]"),
        "rollback-first"
    );
    assert_eq!(
        next(
            file_operations::SELECT_NEXT_BLOCKING_RECOVERY_GROUP,
            "[\"rollback-first\"]"
        ),
        "rollback-later"
    );
    assert_eq!(
        next(file_operations::SELECT_NEXT_CLEANUP_RECOVERY_GROUP, "[]"),
        "cleanup-1"
    );
    connection
        .execute(
            "UPDATE file_operation_groups SET state='cleanup_pending' WHERE id='rollback-first'",
            [],
        )
        .unwrap();
    assert_eq!(
        next(file_operations::SELECT_NEXT_BLOCKING_RECOVERY_GROUP, "[]"),
        "rollback-first"
    );
    assert_eq!(
        next(file_operations::SELECT_NEXT_CLEANUP_RECOVERY_GROUP, "[]"),
        "cleanup-1"
    );
}

#[tokio::test]
async fn background_recovery_serves_rollback_before_draining_older_cleanup() {
    let pool = crate::test_utils::create_test_db();
    let (executors, _) = crate::test_utils::test_executor_handles_with_data_directory(pool.clone());
    let connection = pool.get().unwrap();
    connection.execute_batch("CREATE TABLE recovery_observations(sequence INTEGER PRIMARY KEY, group_id TEXT); CREATE TRIGGER observe_recovery AFTER UPDATE OF state ON file_operation_groups WHEN NEW.state IN ('cleaned','rolled_back') AND OLD.state <> NEW.state BEGIN INSERT INTO recovery_observations(group_id) VALUES (NEW.id); END;").unwrap();
    for index in 1..21 {
        let group = format!("old-cleanup-{index}");
        connection.execute("INSERT INTO file_operation_groups(id,kind,owner_kind,owner_id,state,entry_count,recovery_order) VALUES (?,'test','test','1','cleanup_pending',1,?)", rusqlite::params![group, index]).unwrap();
        connection.execute("INSERT INTO file_operation_entries(group_id,sequence,action,storage_root,source_path) VALUES (?,0,'cleanup','journal',?)", rusqlite::params![group, format!("missing-{index}")]).unwrap();
    }
    connection.execute("INSERT INTO file_operation_groups(id,kind,owner_kind,owner_id,state,cancel_requested,entry_count,recovery_order) VALUES ('new-rollback','test','test','1','rollback_pending',1,1,21)", []).unwrap();
    connection.execute("INSERT INTO file_operation_entries(group_id,sequence,action,storage_root,temporary_path,destination_path) VALUES ('new-rollback',0,'publish','thumbnails','partial','unused')", []).unwrap();
    drop(connection);
    recover_generic_file_operations(&executors).await.unwrap();
    let connection = pool.get().unwrap();
    let rollback_order: i64 = connection
        .query_row(
            "SELECT MIN(sequence) FROM recovery_observations WHERE group_id='new-rollback'",
            [],
            |row| row.get(0),
        )
        .unwrap();
    assert!(
        rollback_order < 21,
        "rollback must not wait for all older cleanup: {rollback_order}"
    );
    let cleanups: i64 = connection.query_row("SELECT COUNT(*) FROM file_operation_groups WHERE id LIKE 'old-cleanup-%' AND state='cleaned'", [], |row| row.get(0)).unwrap();
    assert_eq!(cleanups, 20, "ordinary cleanup must also drain");
}

#[tokio::test]
async fn thumbnail_reconciliation_cleans_history_without_touching_live_or_active_files() {
    use momento_api::io::file::NormalizedStoragePath;
    use momento_api::io::recovery::reconcile_unreferenced_thumbnails;
    let pool = crate::test_utils::create_test_db();
    let media_id = crate::test_utils::create_test_media(&pool, "original.jpg");
    let (executors, directory) =
        crate::test_utils::test_executor_handles_with_data_directory(pool.clone());
    for root in ["thumbnails", "thumbnails_tiny"] {
        std::fs::create_dir_all(directory.join(root).join("nested")).unwrap();
        for name in ["current.jpg", "active.jpg", "published-old.jpg"] {
            std::fs::write(directory.join(root).join(name), b"preserve or retire").unwrap();
        }
        // One file per directory exercises full batches and the final partial batch.
        for index in 0..70 {
            let nested = directory.join(root).join(format!("nested/{index}"));
            std::fs::create_dir_all(&nested).unwrap();
            std::fs::write(nested.join("old.jpg"), b"old").unwrap();
        }
    }
    std::fs::write(directory.join("originals/untouched.jpg"), b"original").unwrap();
    std::fs::write(directory.join("previews/untouched.jpg"), b"preview").unwrap();
    let connection = pool.get().unwrap();
    connection.execute("INSERT INTO media_metadata(media_id,thumbnail_path) VALUES (?,'current.jpg') ON CONFLICT(media_id) DO UPDATE SET thumbnail_path='current.jpg'", [media_id]).unwrap();
    for root in ["thumbnails", "tiny_thumbnails"] {
        for (name, published) in [("active.jpg", false), ("published-old.jpg", true)] {
            let group = format!("{root}-{name}");
            connection.execute("INSERT INTO file_operation_groups(id,kind,owner_kind,owner_id,state,completion_outcome,entry_count) VALUES (?,'metadata_artifacts','metadata_generation',?,?,?,1)",
                rusqlite::params![group, media_id.to_string(), if published {"cleanup_pending"} else {"prepared"}, if published {Some("published")} else {None}]).unwrap();
            connection.execute("INSERT INTO file_operation_entries(group_id,sequence,action,storage_root,temporary_path,destination_path,state) VALUES (?,0,'publish',?,'temporary.jpg',?,?)",
                rusqlite::params![group, root, name, if published {"committed"} else {"prepared"}]).unwrap();
            connection.execute("INSERT INTO file_operation_path_claims(group_id,sequence,storage_root,relative_path,path_key,mode,scope,role) VALUES (?,0,?,?,?,'write','exact','metadata_artifact_destination')",
                rusqlite::params![group, root, name, NormalizedStoragePath::parse(name).unwrap().path_key()]).unwrap();
        }
    }
    drop(connection);
    assert_eq!(
        reconcile_unreferenced_thumbnails(&executors).await.unwrap(),
        142
    );
    // Active cleanup claims prevent duplicate work before deletion has completed.
    assert_eq!(
        reconcile_unreferenced_thumbnails(&executors).await.unwrap(),
        0
    );
    recover_generic_file_operations(&executors).await.unwrap();
    for root in ["thumbnails", "thumbnails_tiny"] {
        assert!(directory.join(root).join("current.jpg").is_file());
        assert!(directory.join(root).join("active.jpg").is_file());
        assert!(!directory.join(root).join("published-old.jpg").exists());
        for index in 0..70 {
            assert!(!directory
                .join(root)
                .join(format!("nested/{index}/old.jpg"))
                .exists());
        }
    }
    assert!(directory.join("originals/untouched.jpg").is_file());
    assert!(directory.join("previews/untouched.jpg").is_file());
    assert_eq!(
        reconcile_unreferenced_thumbnails(&executors).await.unwrap(),
        0
    );
}

#[tokio::test]
async fn independent_cleanup_uses_a_bounded_rolling_window() {
    use momento_api::runtime::{DurableSourceId, ExecutorRuntime, RuntimeSizing};
    let directory = crate::temporary::tempdir().unwrap();
    let sizing = RuntimeSizing::validate_worker_counts(
        &momento_api::config::ThreadPoolConfig {
            cpu_workers: 2,
            network_io_workers: 2,
            storage_io_workers: 4,
            sqlite_workers: 2,
        },
        4 * 1024 * 1024 * 1024,
    )
    .unwrap();
    let pool = momento_api::database::create_pool_at(
        &directory.path().join("database.sqlite"),
        sizing.sqlite_workers,
    )
    .unwrap();
    momento_api::database::init_database(&pool.get().unwrap()).unwrap();
    let config_path = directory.path().join("config.toml");
    crate::test_utils::write_test_config(&config_path, "# test config\n");
    let identity = momento_api::config::load_config_with_identity(&config_path)
        .unwrap()
        .identity;
    let (runtime, executors) = ExecutorRuntime::start(
        &sizing,
        pool.clone(),
        identity,
        directory.path().to_path_buf(),
        None,
    )
    .unwrap();
    assert_eq!(executors.scheduler.journal_recovery_capacity(), 3);
    {
        let mut connection = pool.get().unwrap();
        let transaction = connection.transaction().unwrap();
        for index in 1..=40 {
            let group = format!("independent-{index}");
            transaction.execute("INSERT INTO file_operation_groups (id, kind, owner_kind, owner_id, state, completion_outcome, entry_count, recovery_order) VALUES (?, 'test', 'test', '1', 'cleanup_pending', 'published', 2, ?)", rusqlite::params![group, index]).unwrap();
            for sequence in 0..2 {
                let path = format!("{group}-{sequence}");
                std::fs::write(directory.path().join("journal").join(&path), b"cleanup").unwrap();
                transaction.execute("INSERT INTO file_operation_entries (group_id, sequence, action, storage_root, source_path) VALUES (?, ?, 'cleanup', 'journal', ?)", rusqlite::params![group, sequence, path]).unwrap();
            }
        }
        transaction.commit().unwrap();
    }
    let recovery = recover_generic_file_operations(&executors);
    tokio::pin!(recovery);
    let observe_parallel = async {
        loop {
            let active = executors
                .scheduler
                .active_durable_for(DurableSourceId::JournalRecovery);
            assert!(active <= 3, "recovery exceeded the storage writer window");
            if active >= 2 {
                break;
            }
            tokio::task::yield_now().await;
        }
    };
    tokio::select! {
        result = &mut recovery => panic!("recovery was never parallel: {result:?}"),
        () = observe_parallel => {},
    }
    assert_eq!(
        tokio::time::timeout(std::time::Duration::from_secs(10), &mut recovery)
            .await
            .unwrap()
            .unwrap(),
        80
    );
    assert_eq!(
        executors
            .scheduler
            .active_durable_for(DurableSourceId::JournalRecovery),
        0
    );
    let remaining: i64 = pool
        .get()
        .unwrap()
        .query_row(
            "SELECT COUNT(*) FROM file_operation_groups WHERE state != 'cleaned'",
            [],
            |row| row.get(0),
        )
        .unwrap();
    assert_eq!(remaining, 0);
    assert_eq!(
        recover_generic_file_operations(&executors).await.unwrap(),
        0
    );
    runtime.shutdown().await.unwrap();
}

#[tokio::test]
async fn interrupted_import_rolls_back_only_owned_partial_files() {
    for (owned, temporary, role, can_rollback) in [
        (
            true,
            ".importing/.importing-interrupted",
            "temporary_original",
            true,
        ),
        (
            true,
            ".importing/sidecar-interrupted",
            "temporary_sidecar",
            true,
        ),
        (
            false,
            ".importing/.importing-interrupted",
            "temporary_original",
            false,
        ),
        (true, "unrelated-file", "temporary_original", false),
    ] {
        let pool = crate::test_utils::create_test_db();
        let (executors, directory) =
            crate::test_utils::test_executor_handles_with_data_directory(pool.clone());
        std::fs::create_dir_all(directory.join("originals/.importing")).unwrap();
        std::fs::write(directory.join("originals").join(temporary), b"partial").unwrap();
        std::fs::write(directory.join("imports/source.mp4"), b"complete original").unwrap();
        std::fs::write(
            directory.join("originals/canonical.mp4"),
            b"existing canonical",
        )
        .unwrap();
        let connection = pool.get().unwrap();
        connection.execute("INSERT INTO file_operation_groups (id, kind, owner_kind, owner_id, state, entry_count) VALUES ('partial-import', 'import_media_publication', 'import', '1', 'prepared', 1)", []).unwrap();
        connection.execute("INSERT INTO file_operation_entries (group_id, sequence, action, storage_root, temporary_path, destination_path, expected_size, expected_sha256) VALUES ('partial-import', 0, 'publish', 'originals', ?, 'canonical.mp4', 1000, zeroblob(32))", [temporary]).unwrap();
        if owned {
            connection.execute("INSERT INTO file_operation_path_claims (group_id, sequence, storage_root, relative_path, path_key, mode, scope, role) VALUES ('partial-import', 0, 'originals', ?, ?, 'write', 'exact', ?)", rusqlite::params![temporary, temporary, role]).unwrap();
        }
        drop(connection);
        momento_api::io::recovery::rollback_prepared_file_operations_after_restart(&executors)
            .await
            .unwrap();
        let recovery = recover_startup_critical_file_operations(&executors).await;
        if can_rollback {
            assert_eq!(recovery.unwrap(), 1);
            assert!(!directory.join("originals").join(temporary).exists());
            assert_eq!(
                recover_startup_critical_file_operations(&executors)
                    .await
                    .unwrap(),
                0
            );
        } else {
            assert!(recovery.is_err());
            assert!(directory.join("originals").join(temporary).exists());
        }
        assert_eq!(
            std::fs::read(directory.join("imports/source.mp4")).unwrap(),
            b"complete original"
        );
        assert_eq!(
            std::fs::read(directory.join("originals/canonical.mp4")).unwrap(),
            b"existing canonical"
        );
    }
}

#[tokio::test]
async fn busy_journal_head_is_deferred_without_blocking_following_cleanup() {
    let pool = crate::test_utils::create_test_db();
    let (executors, directory) =
        crate::test_utils::test_executor_handles_with_data_directory(pool.clone());
    for (id, position) in [("busy", 1), ("ready", 2)] {
        std::fs::write(directory.join("journal").join(id), b"cleanup").unwrap();
        let connection = pool.get().unwrap();
        connection.execute("INSERT INTO file_operation_groups (id, kind, owner_kind, owner_id, state, completion_outcome, entry_count, recovery_order) VALUES (?, 'test', 'test', '1', 'cleanup_pending', 'published', 1, ?)", rusqlite::params![id, position]).unwrap();
        connection.execute("INSERT INTO file_operation_entries (group_id, sequence, action, storage_root, source_path) VALUES (?, 0, 'cleanup', 'journal', ?)", rusqlite::params![id, id]).unwrap();
    }
    let held = executors
        .file_io
        .reserve_journal_mutation("busy", 1)
        .unwrap();
    let grant = executors
        .sqlite
        .verify_file_operation_cleanup_durable(&held, 1)
        .await
        .unwrap()
        .unwrap();
    let held = held.acquire(grant).unwrap();
    assert_eq!(
        recover_generic_file_operations(&executors).await.unwrap(),
        1
    );
    assert!(directory.join("journal/busy").exists());
    assert!(!directory.join("journal/ready").exists());
    let version: i64 = pool
        .get()
        .unwrap()
        .query_row(
            "SELECT version FROM file_operation_groups WHERE id='busy'",
            [],
            |row| row.get(0),
        )
        .unwrap();
    assert_eq!(version, 2);
    let delay = executors
        .sqlite
        .journal_retry_delay()
        .await
        .unwrap()
        .unwrap();
    drop(held);
    tokio::time::sleep(delay).await;
    assert_eq!(
        recover_generic_file_operations(&executors).await.unwrap(),
        1
    );
    assert!(!directory.join("journal/busy").exists());
    assert!(executors
        .sqlite
        .journal_retry_delay()
        .await
        .unwrap()
        .is_none());
}

#[tokio::test]
async fn source_cleanup_permission_failure_is_logged_without_losing_the_source() {
    use std::os::unix::fs::PermissionsExt;
    use tracing::instrument::WithSubscriber;

    let pool = crate::test_utils::create_test_db();
    let (executors, directory) =
        crate::test_utils::test_executor_handles_with_data_directory(pool.clone());
    let parent = directory.join("imports/locked");
    std::fs::create_dir(&parent).unwrap();
    let source = parent.join("photo.jpg");
    std::fs::write(&source, b"original").unwrap();
    std::fs::set_permissions(&parent, std::fs::Permissions::from_mode(0o555)).unwrap();
    pool.get().unwrap().execute("INSERT INTO file_operation_groups (id, kind, owner_kind, owner_id, state, completion_outcome, entry_count, version) VALUES ('permission-cleanup', 'import_source_cleanup', 'import', '1', 'cleanup_pending', 'published', 1, 2)", []).unwrap();
    pool.get().unwrap().execute("INSERT INTO file_operation_entries (group_id, sequence, action, storage_root, source_path) VALUES ('permission-cleanup', 0, 'cleanup', 'imports', 'locked/photo.jpg')", []).unwrap();
    let buffer = crate::test_utils::LogBuffer::default();
    let writer = buffer.clone();
    let subscriber = std::sync::Arc::new(
        tracing_subscriber::fmt()
            .without_time()
            .with_ansi(false)
            .with_writer(move || writer.clone())
            .finish(),
    );
    let recovered = recover_generic_file_operations(&executors)
        .with_subscriber(subscriber.clone())
        .await;
    // Restore fixture access before asserting so a failed test can clean up.
    std::fs::set_permissions(&parent, std::fs::Permissions::from_mode(0o755)).unwrap();
    recovered.unwrap();
    assert_eq!(std::fs::read(&source).unwrap(), b"original");
    let state: String = pool
        .get()
        .unwrap()
        .query_row(
            "SELECT state FROM file_operation_groups WHERE id='permission-cleanup'",
            [],
            |row| row.get(0),
        )
        .unwrap();
    assert_eq!(state, "cleanup_failed");
    // A failed group must not be selected and logged again on every sweep.
    assert_eq!(
        recover_generic_file_operations(&executors)
            .with_subscriber(subscriber.clone())
            .await
            .unwrap(),
        0
    );
    let log = String::from_utf8(buffer.0.lock().unwrap().clone()).unwrap();
    for text in [
        "WARN",
        "Journal cleanup failed",
        "permission-cleanup",
        "locked/photo.jpg",
        "Imports",
        "FilePermission",
        "Permission denied",
    ] {
        assert!(log.contains(text), "missing {text}: {log}");
    }
    assert_eq!(log.matches("Journal cleanup failed").count(), 1);
}

#[tokio::test]
async fn completed_result_cleanup_does_not_block_startup() {
    let pool = crate::test_utils::create_test_db();
    let (executors, directory) =
        crate::test_utils::test_executor_handles_with_data_directory(pool.clone());
    let connection = pool.get().unwrap();
    connection.execute("INSERT INTO file_operation_groups (id, kind, owner_kind, owner_id, state, completion_outcome, entry_count, version) VALUES ('finished', 'llm_result_receive', 'llm_result', '1', 'cleanup_pending', 'discarded', 1, 2)", []).unwrap();
    connection.execute("INSERT INTO file_operation_entries (group_id, sequence, action, storage_root, source_path) VALUES ('finished', 0, 'cleanup', 'journal', 'finished.records')", []).unwrap();
    drop(connection);
    std::fs::write(directory.join("journal/finished.records"), b"processed").unwrap();
    assert_eq!(
        recover_startup_critical_file_operations(&executors)
            .await
            .unwrap(),
        0
    );
    assert!(directory.join("journal/finished.records").exists());
    let metadata_version = executors.scheduler.metadata_work_version();
    let result_version = executors.scheduler.llm_result_work_version();
    assert_eq!(
        recover_generic_file_operations(&executors).await.unwrap(),
        1
    );
    assert!(!directory.join("journal/finished.records").exists());
    assert_eq!(
        executors.scheduler.metadata_work_version(),
        metadata_version
    );
    assert!(executors.scheduler.llm_result_work_version() > result_version);
}

#[tokio::test]
async fn failed_discard_keeps_metadata_queued_until_cleanup_can_retry() {
    let pool = crate::test_utils::create_test_db();
    let media_id = crate::test_utils::create_test_media(&pool, "retry.jpg");
    let (executors, directory) =
        crate::test_utils::test_executor_handles_with_data_directory(pool.clone());
    let connection = pool.get().unwrap();
    connection
        .execute(
            "INSERT INTO media_metadata_jobs (media_id, status) VALUES (?, 'queued')",
            [media_id],
        )
        .unwrap();
    connection.execute("INSERT INTO file_operation_groups (id, kind, owner_kind, owner_id, state, product_target, product_version, entry_count, version) VALUES ('retry', 'metadata_artifacts', 'metadata_generation', ?, 'publishing', 'metadata_artifacts', 1, 1, 2)", [media_id.to_string()]).unwrap();
    connection.execute("INSERT INTO file_operation_entries (group_id, sequence, action, storage_root, temporary_path, destination_path) VALUES ('retry', 0, 'publish', 'thumbnails', 'partial', 'parent/derived')", []).unwrap();
    drop(connection);
    std::fs::write(directory.join("thumbnails/partial"), b"broken").unwrap();
    std::fs::write(directory.join("thumbnails/parent"), b"obstruction").unwrap();
    discard_incomplete_file_products_after_restart(&executors)
        .await
        .unwrap();
    assert_eq!(
        recover_generic_file_operations(&executors).await.unwrap(),
        0
    );
    assert!(executors
        .sqlite
        .claim_metadata_job_durable(None)
        .await
        .unwrap()
        .is_none());
    assert!(executors
        .sqlite
        .load_metadata_job_status_durable()
        .await
        .unwrap()
        .counts
        .contains(&("waiting_for_rollback".to_string(), 1)));
    let state: String = pool
        .get()
        .unwrap()
        .query_row(
            "SELECT state FROM file_operation_groups WHERE id = 'retry'",
            [],
            |row| row.get(0),
        )
        .unwrap();
    assert_eq!(state, "cleanup_pending");
    assert!(!directory.join("thumbnails/partial").exists());
    std::fs::remove_file(directory.join("thumbnails/parent")).unwrap();
    std::fs::create_dir(directory.join("thumbnails/parent")).unwrap();
    std::fs::write(directory.join("thumbnails/parent/derived"), b"broken").unwrap();
    tokio::time::sleep(
        executors
            .sqlite
            .journal_retry_delay()
            .await
            .unwrap()
            .unwrap(),
    )
    .await;
    assert_eq!(
        recover_generic_file_operations(&executors).await.unwrap(),
        1
    );
    assert!(executors
        .sqlite
        .claim_metadata_job_durable(None)
        .await
        .unwrap()
        .is_some());
    assert!(!directory.join("thumbnails/parent/derived").exists());
}

#[tokio::test]
async fn recovery_verifies_only_the_entry_it_will_apply() {
    let pool = crate::test_utils::create_test_db();
    let (executors, directory) =
        crate::test_utils::test_executor_handles_with_data_directory(pool.clone());
    let connection = pool.get().unwrap();
    connection.execute("INSERT INTO file_operation_groups (id, kind, owner_kind, owner_id, state, entry_count, version) VALUES ('ordered', 'test', 'test', '1', 'publishing', 2, 2)", []).unwrap();
    for sequence in 0..2 {
        let hash = if sequence == 0 {
            sha2::Sha256::digest(b"valid").to_vec()
        } else {
            vec![0; 32]
        };
        connection.execute("INSERT INTO file_operation_entries (group_id, sequence, action, storage_root, temporary_path, destination_path, expected_sha256) VALUES ('ordered', ?, 'publish', 'thumbnails', ?, ?, ?)", rusqlite::params![sequence, format!("pending-{sequence}"), format!("final-{sequence}"), hash]).unwrap();
        std::fs::write(
            directory.join(format!("thumbnails/pending-{sequence}")),
            b"valid",
        )
        .unwrap();
    }
    drop(connection);
    assert_eq!(
        recover_generic_file_operations(&executors).await.unwrap(),
        1
    );
    assert!(directory.join("thumbnails/final-0").exists());
    assert!(!directory.join("thumbnails/final-1").exists());
    let failed_sequence: i64 = pool.get().unwrap().query_row("SELECT sequence FROM file_operation_entries WHERE group_id = 'ordered' AND last_error IS NOT NULL", [], |row| row.get(0)).unwrap();
    assert_eq!(failed_sequence, 1);
}

#[tokio::test]
async fn thumbnail_rollback_preserves_the_metadata_workers_failure() {
    use momento_api::database::operations::FinishMetadataJob;

    for finish_before_rollback in [false, true] {
        let pool = crate::test_utils::create_test_db();
        let media_id = crate::test_utils::create_test_media(&pool, "unsupported.dng");
        let (executors, directory) =
            crate::test_utils::test_executor_handles_with_data_directory(pool.clone());
        pool.get()
            .unwrap()
            .execute(
                "INSERT INTO media_metadata_jobs (media_id, status) VALUES (?, 'queued')",
                [media_id],
            )
            .unwrap();
        let job = executors
            .sqlite
            .claim_metadata_job_durable(None)
            .await
            .unwrap()
            .unwrap();
        let connection = pool.get().unwrap();
        connection.execute(
            "INSERT INTO file_operation_groups (id, kind, owner_kind, owner_id, claim_token, state, product_target, product_version, entry_count)
             VALUES ('failed-thumbnail', 'metadata_artifacts', 'metadata_generation', ?, ?, 'prepared', 'metadata_artifacts', 1, 1)",
            rusqlite::params![media_id.to_string(), job.claim_token],
        ).unwrap();
        connection.execute(
            "INSERT INTO file_operation_entries (group_id, sequence, action, storage_root, temporary_path, destination_path)
             VALUES ('failed-thumbnail', 0, 'publish', 'thumbnails', 'partial.jpg', 'final.jpg')",
            [],
        ).unwrap();
        drop(connection);
        let partial = directory.join("thumbnails/partial.jpg");
        std::fs::write(&partial, b"partial").unwrap();
        momento_api::io::recovery::cancel_generic_file_operation(
            &executors,
            "failed-thumbnail".to_string(),
            1,
        )
        .await
        .unwrap();

        let finish = || {
            executors
                .sqlite
                .finish_metadata_job_durable(FinishMetadataJob {
                    media_id,
                    claim_token: job.claim_token.clone(),
                    outcome: momento_api::database::operations::MetadataOutcome::Failed {
                        error: "decoder_unsupported: test fixture".to_string(),
                        retryable: false,
                    },
                })
        };
        if finish_before_rollback {
            finish().await.unwrap();
        }
        recover_generic_file_operations(&executors).await.unwrap();
        if !finish_before_rollback {
            finish().await.unwrap();
        }

        assert!(!partial.exists());
        let status = executors
            .sqlite
            .load_metadata_job_status_durable()
            .await
            .unwrap();
        assert!(status.counts.contains(&("failed".to_string(), 1)));
        assert!(executors
            .sqlite
            .claim_metadata_job_durable(None)
            .await
            .unwrap()
            .is_none());
        assert!(executors
            .sqlite
            .load_next_metadata_job_delay_durable()
            .await
            .unwrap()
            .is_none());
    }
}

#[tokio::test]
async fn discarded_metadata_is_requeued_only_after_cleanup_and_preserves_successful_generation() {
    for succeeded in [false, true] {
        let pool = crate::test_utils::create_test_db();
        let media_id = crate::test_utils::create_test_media(&pool, "rerun.jpg");
        let (executors, directory) =
            crate::test_utils::test_executor_handles_with_data_directory(pool.clone());
        let connection = pool.get().unwrap();
        connection
            .execute(
                "INSERT INTO media_metadata_jobs (media_id, status) VALUES (?, ?)",
                rusqlite::params![media_id, if succeeded { "completed" } else { "failed" }],
            )
            .unwrap();
        if succeeded {
            connection
                .execute(
                    "UPDATE media_metadata SET artifact_version = 1, thumbnail_path = 'derived' WHERE media_id = ?",
                    [media_id],
                )
                .unwrap();
        }
        connection.execute("INSERT INTO file_operation_groups (id, kind, owner_kind, owner_id, state, product_target, product_version, entry_count, version) VALUES ('rerun', 'metadata_artifacts', 'metadata_generation', ?, 'publication_failed', 'metadata_artifacts', 1, 1, 2)", [media_id.to_string()]).unwrap();
        connection.execute("INSERT INTO file_operation_entries (group_id, sequence, action, storage_root, temporary_path, destination_path) VALUES ('rerun', 0, 'publish', 'thumbnails', 'partial', 'derived')", []).unwrap();
        std::fs::write(directory.join("thumbnails/partial"), b"broken").unwrap();
        std::fs::write(directory.join("thumbnails/derived"), b"published").unwrap();
        drop(connection);
        discard_incomplete_file_products_after_restart(&executors)
            .await
            .unwrap();
        assert!(executors
            .sqlite
            .claim_metadata_job_durable(None)
            .await
            .unwrap()
            .is_none());
        recover_startup_critical_file_operations(&executors)
            .await
            .unwrap();
        let job = executors
            .sqlite
            .claim_metadata_job_durable(None)
            .await
            .unwrap();
        assert_eq!(job.is_some(), !succeeded);
        assert!(!directory.join("thumbnails/partial").exists());
        assert_eq!(directory.join("thumbnails/derived").exists(), succeeded);
    }
}

#[tokio::test]
async fn interrupted_products_discard_corrupt_partial_files_without_the_expired_owner() {
    for (kind, owner, target) in [
        (
            "metadata_artifacts",
            "metadata_generation",
            "metadata_artifacts",
        ),
        (
            "llm_result_artifacts",
            "llm_result",
            "llm_result_face_crops",
        ),
        ("llm_result_receive", "llm_result", "llm_result_inbox"),
    ] {
        for detached in [false, true] {
            let pool = crate::test_utils::create_test_db();
            let (executors, directory) =
                crate::test_utils::test_executor_handles_with_data_directory(pool.clone());
            let connection = pool.get().unwrap();
            connection.execute(
                "INSERT INTO file_operation_groups (id, kind, owner_kind, owner_id, claim_token, state, product_target, cancel_requested, entry_count, version) VALUES ('interrupted', ?, ?, '1', '00000000-0000-0000-0000-000000000091', 'publishing', ?, ?, 4, 6)",
                rusqlite::params![kind, owner, if detached { None } else { Some(target) }, detached],
            ).unwrap();
            let roots = ["thumbnails", "tiny_thumbnails", "previews", "previews"];
            for (sequence, root) in roots.iter().enumerate() {
                connection.execute(
                    "INSERT INTO file_operation_entries (group_id, sequence, action, storage_root, temporary_path, destination_path, state, expected_size, expected_sha256) VALUES ('interrupted', ?, 'publish', ?, ?, ?, ?, 500, zeroblob(32))",
                    rusqlite::params![sequence, root, format!("partial-{sequence}"), format!("derived-{sequence}"), if sequence < 3 { "committed" } else { "prepared" }],
                ).unwrap();
                // Both paths may exist after an interrupted publication. Neither
                // the partial size nor hash need match to discard owned output.
                let root = momento_api::io::file::StorageRootId::try_from(*root)
                    .unwrap()
                    .directory_name();
                std::fs::write(
                    directory.join(format!("{root}/partial-{sequence}")),
                    b"broken",
                )
                .unwrap();
                std::fs::write(
                    directory.join(format!("{root}/derived-{sequence}")),
                    b"broken",
                )
                .unwrap();
            }
            std::fs::write(directory.join("originals/original.jpg"), b"original").unwrap();
            std::fs::write(directory.join("thumbnails/successful.jpg"), b"published").unwrap();
            drop(connection);

            assert_eq!(
                discard_incomplete_file_products_after_restart(&executors)
                    .await
                    .unwrap(),
                1
            );
            let recovered = tokio::time::timeout(
                std::time::Duration::from_secs(10),
                recover_startup_critical_file_operations(&executors),
            )
            .await
            .unwrap()
            .unwrap();
            assert_eq!(recovered, 4);
            assert_eq!(
                recover_generic_file_operations(&executors).await.unwrap(),
                0
            );
            let state: (String, String, String) = pool.get().unwrap().query_row(
                "SELECT state, completion_outcome, finalization_error_kind FROM file_operation_groups WHERE id = 'interrupted'", [],
                |row| Ok((row.get(0)?, row.get(1)?, row.get(2)?)),
            ).unwrap();
            assert_eq!(
                state,
                (
                    "cleaned".into(),
                    "discarded".into(),
                    "InterruptedProduct".into()
                )
            );
            for (sequence, root) in roots.iter().enumerate() {
                let root = momento_api::io::file::StorageRootId::try_from(*root)
                    .unwrap()
                    .directory_name();
                assert!(!directory
                    .join(format!("{root}/partial-{sequence}"))
                    .exists());
                assert!(!directory
                    .join(format!("{root}/derived-{sequence}"))
                    .exists());
            }
            assert_eq!(
                std::fs::read(directory.join("originals/original.jpg")).unwrap(),
                b"original"
            );
            assert_eq!(
                std::fs::read(directory.join("thumbnails/successful.jpg")).unwrap(),
                b"published"
            );
        }
    }
}

#[tokio::test]
async fn interrupted_video_frame_cleanup_preserves_current_and_snapshotted_inputs() {
    for reference in ["none", "media", "job"] {
        for state in [
            "publishing",
            "publication_failed",
            "files_committed",
            "finalize_failed",
        ] {
            let pool = crate::test_utils::create_test_db();
            let media_id = crate::test_utils::create_test_media(&pool, "video.mp4");
            let (executors, directory) =
                crate::test_utils::test_executor_handles_with_data_directory(pool.clone());
            let connection = pool.get().unwrap();
            connection
                .execute(
                    "INSERT INTO media_metadata_jobs (media_id, status) VALUES (?, 'completed')",
                    [media_id],
                )
                .unwrap();
            connection.execute("INSERT INTO file_operation_groups (id, kind, owner_kind, owner_id, claim_token, state, entry_count, version) VALUES ('frame', 'video_ai_frame', 'generated_artifact', 'frame', '00000000-0000-0000-0000-000000000091', ?, 1, 2)", [state]).unwrap();
            connection.execute("INSERT INTO file_operation_entries (group_id, sequence, action, storage_root, temporary_path, destination_path, expected_size, expected_sha256) VALUES ('frame', 0, 'publish', 'previews', 'partial-frame', 'frame.png', 500, zeroblob(32))", []).unwrap();
            if reference == "media" {
                connection.execute("INSERT INTO media_ai_inputs (media_id, task, sequence, input_kind, storage_root, file_path, filename, mime_type, byte_size, content_hash) VALUES (?, 'ocr', 0, 'video_frame', 'previews', 'frame.png', 'frame.png', 'image/png', 5, 'hash')", [media_id]).unwrap();
            } else if reference == "job" {
                connection.execute("INSERT INTO llm_jobs (id, media_id, task, status) VALUES ('job', ?, 'ocr', 'submitted')", [media_id]).unwrap();
                connection.execute("INSERT INTO llm_job_inputs (job_id, sequence, input_kind, storage_root, file_path, filename, mime_type, byte_size, content_hash) VALUES ('job', 0, 'video_frame', 'previews', 'frame.png', 'frame.png', 'image/png', 5, 'hash')", []).unwrap();
            }
            drop(connection);
            std::fs::write(directory.join("previews/partial-frame"), b"partial").unwrap();
            std::fs::write(directory.join("previews/frame.png"), b"valid").unwrap();
            std::fs::write(directory.join("originals/video.mp4"), b"original").unwrap();
            assert_eq!(
                discard_incomplete_file_products_after_restart(&executors)
                    .await
                    .unwrap(),
                1
            );
            assert_eq!(
                recover_startup_critical_file_operations(&executors)
                    .await
                    .unwrap(),
                1
            );
            assert_eq!(
                recover_startup_critical_file_operations(&executors)
                    .await
                    .unwrap(),
                0
            );
            assert!(!directory.join("previews/partial-frame").exists());
            assert_eq!(
                directory.join("previews/frame.png").exists(),
                reference != "none"
            );
            if reference != "none" {
                assert_eq!(
                    std::fs::read(directory.join("previews/frame.png")).unwrap(),
                    b"valid"
                );
            }
            assert_eq!(
                std::fs::read(directory.join("originals/video.mp4")).unwrap(),
                b"original"
            );
            let connection = pool.get().unwrap();
            let status: String = connection
                .query_row(
                    "SELECT status FROM media_metadata_jobs WHERE media_id = ?",
                    [media_id],
                    |row| row.get(0),
                )
                .unwrap();
            assert_eq!(status, "completed");
            let status: String = connection
                .query_row(
                    "SELECT state FROM file_operation_groups WHERE id = 'frame'",
                    [],
                    |row| row.get(0),
                )
                .unwrap();
            assert_eq!(status, "cleaned");
        }
    }
}

#[tokio::test]
async fn background_recovery_leaves_video_frame_publication_to_the_live_metadata_claim() {
    use momento_api::database::operations::FinishMetadataJob;

    for state in ["publishing", "files_committed"] {
        let pool = crate::test_utils::create_test_db();
        let media_id = crate::test_utils::create_test_media(&pool, "video.mp4");
        let (executors, directory) =
            crate::test_utils::test_executor_handles_with_data_directory(pool.clone());
        let connection = pool.get().unwrap();
        connection
            .execute(
                "INSERT INTO media_metadata_jobs (media_id, status) VALUES (?, 'queued')",
                [media_id],
            )
            .unwrap();
        let claim = executors
            .sqlite
            .claim_metadata_job_durable(None)
            .await
            .unwrap()
            .unwrap();
        connection.execute(
            "INSERT INTO file_operation_groups (id, kind, owner_kind, owner_id, claim_token, state, entry_count, version)
             VALUES ('live-frame','video_ai_frame','generated_artifact','live-frame',?,?,1,2)",
            rusqlite::params![claim.claim_token,state],
        ).unwrap();
        connection.execute(
            "INSERT INTO file_operation_entries (group_id,sequence,action,storage_root,temporary_path,destination_path)
             VALUES ('live-frame',0,'publish','previews','partial-frame','frame.png')", [],
        ).unwrap();
        let visible = directory.join("previews/frame.png");
        std::fs::write(&visible, b"unsettled frame").unwrap();

        assert_eq!(
            recover_generic_file_operations(&executors).await.unwrap(),
            0
        );
        assert_eq!(executors.sqlite.journal_retry_delay().await.unwrap(), None);
        let version: i64 = connection
            .query_row(
                "SELECT version FROM file_operation_groups WHERE id='live-frame'",
                [],
                |row| row.get(0),
            )
            .unwrap();
        assert_eq!(version, 2);
        assert!(visible.is_file());
        drop(connection);

        executors
            .sqlite
            .finish_metadata_job_durable(FinishMetadataJob {
                media_id,
                claim_token: claim.claim_token,
                outcome: momento_api::database::operations::MetadataOutcome::Failed {
                    error: "publication interrupted".to_string(),
                    retryable: true,
                },
            })
            .await
            .unwrap();
        assert_eq!(
            recover_generic_file_operations(&executors).await.unwrap(),
            1
        );
        assert!(!visible.exists());
    }
}

#[tokio::test]
async fn background_recovery_discards_a_video_frame_after_its_owner_claim_expires() {
    let pool = crate::test_utils::create_test_db();
    let (executors, directory) =
        crate::test_utils::test_executor_handles_with_data_directory(pool.clone());
    let connection = pool.get().unwrap();
    connection.execute("INSERT INTO file_operation_groups (id, kind, owner_kind, owner_id, claim_token, state, entry_count, version) VALUES ('stale-frame', 'video_ai_frame', 'generated_artifact', 'stale-frame', '00000000-0000-0000-0000-000000000091', 'publishing', 1, 2)", []).unwrap();
    connection.execute("INSERT INTO file_operation_entries (group_id, sequence, action, storage_root, temporary_path, destination_path) VALUES ('stale-frame', 0, 'publish', 'previews', 'partial-frame', 'frame.png')", []).unwrap();
    drop(connection);
    std::fs::write(directory.join("previews/partial-frame"), b"partial").unwrap();
    std::fs::write(directory.join("previews/frame.png"), b"unreferenced").unwrap();

    assert_eq!(
        recover_generic_file_operations(&executors).await.unwrap(),
        1
    );
    assert_eq!(
        recover_generic_file_operations(&executors).await.unwrap(),
        0
    );
    assert!(!directory.join("previews/partial-frame").exists());
    assert!(!directory.join("previews/frame.png").exists());
    let (state, outcome, version): (String, String, i64) = pool
        .get()
        .unwrap()
        .query_row(
            "SELECT state, completion_outcome, version FROM file_operation_groups WHERE id = 'stale-frame'",
            [],
            |row| Ok((row.get(0)?, row.get(1)?, row.get(2)?)),
        )
        .unwrap();
    assert_eq!(state, "cleaned");
    assert_eq!(outcome, "discarded");
    assert_eq!(version, 5);
}

#[tokio::test]
async fn unknown_stale_owner_does_not_spin_or_delete_originals() {
    let pool = crate::test_utils::create_test_db();
    let (executors, directory) =
        crate::test_utils::test_executor_handles_with_data_directory(pool.clone());
    pool.get().unwrap().execute(
        "INSERT INTO file_operation_groups (id, kind, owner_kind, owner_id, claim_token, state, entry_count, version) VALUES ('stale', 'import_media_publication', 'import', '1', '00000000-0000-0000-0000-000000000091', 'publishing', 1, 2)", [],
    ).unwrap();
    std::fs::write(directory.join("originals/original.jpg"), b"original").unwrap();
    let result = tokio::time::timeout(
        std::time::Duration::from_secs(10),
        recover_startup_critical_file_operations(&executors),
    )
    .await
    .unwrap();
    assert!(result
        .unwrap_err()
        .to_string()
        .contains("journal recovery made no progress: stale version 2"));
    assert!(directory.join("originals/original.jpg").exists());
}
