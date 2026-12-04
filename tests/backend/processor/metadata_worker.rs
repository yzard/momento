use super::drain_metadata_window;
use std::sync::atomic::{AtomicUsize, Ordering};
use tokio::sync::Notify;

#[test]
fn rollback_wait_logs_transitions_not_every_recovery_wakeup() {
    let mut previous = 0;
    assert!(!super::rollback_wait_changed(&mut previous, 0));
    assert!(super::rollback_wait_changed(&mut previous, 2));
    assert!(!super::rollback_wait_changed(&mut previous, 2));
    assert!(super::rollback_wait_changed(&mut previous, 1));
    assert!(super::rollback_wait_changed(&mut previous, 0));
    assert!(!super::rollback_wait_changed(&mut previous, 0));
}

#[tokio::test]
async fn work_notification_refills_idle_lanes_before_slow_job_finishes() {
    let available = AtomicUsize::new(1);
    let started = AtomicUsize::new(0);
    let finished = AtomicUsize::new(0);
    let wake = Notify::new();
    let wake = &wake;
    let release = Notify::new();
    let window = drain_metadata_window(
        3,
        0,
        || async {
            if available
                .fetch_update(Ordering::SeqCst, Ordering::SeqCst, |n| n.checked_sub(1))
                .is_err()
            {
                return Ok(false);
            }
            started.fetch_add(1, Ordering::SeqCst);
            release.notified().await;
            finished.fetch_add(1, Ordering::SeqCst);
            Ok(true)
        },
        |version| async move {
            wake.notified().await;
            version + 1
        },
    );
    tokio::pin!(window);
    assert!(
        tokio::time::timeout(std::time::Duration::from_millis(20), &mut window)
            .await
            .is_err()
    );
    assert_eq!(started.load(Ordering::SeqCst), 1);
    available.store(5, Ordering::SeqCst);
    wake.notify_one();
    assert!(
        tokio::time::timeout(std::time::Duration::from_millis(20), &mut window)
            .await
            .is_err()
    );
    assert_eq!(started.load(Ordering::SeqCst), 3);
    assert_eq!(finished.load(Ordering::SeqCst), 0);
    // One completion refills immediately even while the other two are slow.
    release.notify_one();
    assert!(
        tokio::time::timeout(std::time::Duration::from_millis(20), &mut window)
            .await
            .is_err()
    );
    assert_eq!(started.load(Ordering::SeqCst), 4);
    assert_eq!(finished.load(Ordering::SeqCst), 1);
    available.store(0, Ordering::SeqCst);
    release.notify_waiters();
    window.await.unwrap();
    assert_eq!(finished.load(Ordering::SeqCst), 4);
}

#[tokio::test]
async fn window_drains_active_work_before_returning_an_error() {
    let calls = AtomicUsize::new(0);
    let settled = AtomicUsize::new(0);
    let release = Notify::new();
    let window = drain_metadata_window(
        2,
        0,
        || async {
            if calls.fetch_add(1, Ordering::SeqCst) == 0 {
                return Err("claim failed".to_string());
            }
            release.notified().await;
            settled.fetch_add(1, Ordering::SeqCst);
            Ok(true)
        },
        |_| std::future::pending(),
    );
    tokio::pin!(window);
    assert!(
        tokio::time::timeout(std::time::Duration::from_millis(20), &mut window)
            .await
            .is_err()
    );
    release.notify_one();
    assert_eq!(window.await.unwrap_err(), "claim failed");
    assert_eq!(settled.load(Ordering::SeqCst), 1);
    assert_eq!(calls.load(Ordering::SeqCst), 2);
}

#[tokio::test]
async fn demand_claim_waiting_on_magick_releases_its_slot_and_rolls_back_artifacts() {
    use crate::media_demand_fixture::Fixture;
    use std::time::Duration;
    let f = Fixture::new();
    let db = f.pool.get().unwrap();
    for id in 1..=5 {
        db.execute("INSERT INTO media(id,filename,original_filename,file_path,media_type,mime_type) VALUES (?,'photo.ppm','photo.ppm','photo.ppm','image','image/x-portable-pixmap')",[id]).unwrap();
        db.execute("INSERT INTO media_metadata(media_id) VALUES (?)", [id])
            .unwrap();
        db.execute(
            "INSERT INTO media_metadata_jobs(media_id,status) VALUES (?,'queued')",
            [id],
        )
        .unwrap();
    }
    std::fs::write(
        f.directory.path().join("originals/photo.ppm"),
        b"P6\n2 1\n255\n\xff\x00\x00\x00\xff\x00",
    )
    .unwrap();
    f.handles
        .cpu
        .initialize_reverse_geocoder_durable()
        .await
        .unwrap();
    // Header inspection fits. The first image conversion must wait for the held bytes.
    let quota = f.handles.cpu.magick_test_budget();
    let reservation = quota
        .acquire(quota.maximum() - 512 * 1024 * 1024)
        .await
        .unwrap();
    let registry = f.handles.scheduler.media_demand();
    let session = uuid::Uuid::new_v4();
    for id in 2..=4 {
        registry.register(7, session, 1, id);
    }
    registry.register(8, session, 1, 5);
    let lane = || super::process_metadata_job(&f.manager, &f.handles, &f.handles.scheduler);
    let job = async { tokio::try_join!(lane(), lane()) };
    tokio::pin!(job);
    let prepared = async {
        loop {
            let groups:i64=db.query_row("SELECT COUNT(*) FROM file_operation_groups WHERE owner_kind='metadata_generation' AND owner_id='2'",[],|r|r.get(0)).unwrap();
            let other_claimed: bool = db
                .query_row(
                    "SELECT status = 'processing' FROM media_metadata_jobs WHERE media_id = 5",
                    [],
                    |row| row.get(0),
                )
                .unwrap();
            if groups > 0 && other_claimed {
                break;
            }
            tokio::time::sleep(Duration::from_millis(5)).await;
        }
    };
    tokio::select! {
        result=&mut job=>panic!("demand job completed before a staged conversion: {result:?}"),
        ()=prepared=>{},
        ()=tokio::time::sleep(Duration::from_secs(10))=>panic!("metadata did not reach staged conversion"),
    }
    let state = |id| {
        db.query_row(
            "SELECT status, attempts FROM media_metadata_jobs WHERE media_id=?",
            [id],
            |r| Ok((r.get::<_, String>(0)?, r.get::<_, i64>(1)?)),
        )
        .unwrap()
    };
    assert_eq!(state(1), ("queued".into(), 0));
    assert_eq!(state(2), ("processing".into(), 1));
    assert_eq!(state(3), ("queued".into(), 0));
    assert_eq!(state(4), ("queued".into(), 0));
    assert_eq!(state(5), ("processing".into(), 1));
    assert!(registry
        .lease_next(&f.manager.current().media_process)
        .is_none());
    assert_eq!(registry.end(7, session), 3);
    assert_eq!(registry.end(8, session), 1);
    registry.register(7, session, 2, 1);
    let next = registry
        .lease_next(&f.manager.current().media_process)
        .unwrap();
    assert_eq!(next.media_id, 1);
    assert_eq!(
        tokio::time::timeout(Duration::from_secs(5), &mut job)
            .await
            .unwrap()
            .unwrap(),
        (true, true)
    );
    assert_eq!(state(5), ("queued".into(), 0));
    assert_eq!(state(2), ("queued".into(), 0));
    crate::io::recovery::recover_generic_file_operations(&f.handles)
        .await
        .unwrap();
    let live:i64=db.query_row("SELECT COUNT(*) FROM file_operation_groups WHERE owner_id='2' AND state NOT IN ('cleaned','rolled_back')",[],|r|r.get(0)).unwrap();
    assert_eq!(live, 0);
    drop(reservation);
    f.runtime.shutdown().await.unwrap();
}

#[tokio::test]
async fn missing_image_preview_is_permanent_even_when_ai_is_disabled() {
    let f = crate::media_demand_fixture::Fixture::new();
    let db = f.pool.get().unwrap();
    db.execute("INSERT INTO media(id,filename,original_filename,file_path,media_type) VALUES(1,'x','x','x','image')",[]).unwrap();
    let mut config = (*f.manager.current()).clone();
    config.llm.enabled = false;
    let error = super::verify_ai_inputs(&f.handles, 1, &config)
        .await
        .unwrap_err();
    assert!(matches!(
        error,
        crate::processor::metadata::MetadataGenerationError::MissingImagePreview
    ));
    assert!(!error.retryable());
    drop(db);
    f.runtime.shutdown().await.unwrap();
}
