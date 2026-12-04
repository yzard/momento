use super::{queue_batch, Batch};
use crate::database::queries::metadata_jobs;
use rusqlite::Connection;

fn candidates() -> Connection {
    let db = Connection::open_in_memory().unwrap();
    crate::database::init_database(&db).unwrap();
    db.execute("INSERT INTO users(id,username,email,hashed_password) VALUES(1,'fixture','fixture@example.invalid','fixture')",[]).unwrap();
    for id in 1..=12 {
        db.execute("INSERT INTO media(id,filename,original_filename,file_path,media_type) VALUES(?1,'a','a','a','image')",[id]).unwrap();
        db.execute("INSERT INTO media_metadata(media_id) VALUES(?)", [id])
            .unwrap();
        db.execute(
            "INSERT INTO media_access(media_id,user_id,access_level) VALUES(?,1,1)",
            [id],
        )
        .unwrap();
        db.execute(
            "INSERT INTO media_metadata_jobs(media_id,status) VALUES(?,'completed')",
            [id],
        )
        .unwrap();
    }
    db.execute_batch(
        "UPDATE media SET media_type='video' WHERE id=8;
        UPDATE media_metadata SET preview_path='ready.jpg' WHERE media_id=9;
        UPDATE media_metadata_jobs SET status='failed' WHERE media_id=10;
        UPDATE media_metadata_jobs SET status='cancelled' WHERE media_id=11;
        UPDATE media_access SET deleted_at=datetime('now') WHERE media_id=12;",
    )
    .unwrap();
    db
}

#[test]
fn backfill_bounds_requeues_and_resumes_from_zero_after_claim_recovery() {
    let mut db = candidates();
    assert_eq!(queue_batch(&mut db, 0, 0).unwrap(), Batch::Busy);
    assert_eq!(
        queue_batch(&mut db, 0, 2).unwrap(),
        Batch::Queued {
            ids: vec![1, 2],
            next_cursor: 2
        }
    );
    assert_eq!(queue_batch(&mut db, 2, 2).unwrap(), Batch::Busy);
    db.execute_batch(
        "UPDATE media_metadata SET preview_path='ready' WHERE media_id<=2;
        UPDATE media_metadata_jobs SET status='completed' WHERE media_id<=2;",
    )
    .unwrap();
    assert_eq!(
        queue_batch(&mut db, 2, 2).unwrap(),
        Batch::Queued {
            ids: vec![3, 4],
            next_cursor: 4
        }
    );
    db.execute(
        "UPDATE media_metadata_jobs SET status='processing',claim_token=? WHERE media_id=3",
        [uuid::Uuid::new_v4().to_string()],
    )
    .unwrap();
    db.execute(metadata_jobs::RECOVER_ORPHANED_CLAIMS, [])
        .unwrap();
    assert_eq!(queue_batch(&mut db, 0, 2).unwrap(), Batch::Busy);
    assert_eq!(
        queue_batch(&mut db, 0, 5).unwrap(),
        Batch::Queued {
            ids: vec![5, 6, 7],
            next_cursor: 7
        }
    );
    assert_eq!(queue_batch(&mut db, 7, 6).unwrap(), Batch::Exhausted);
}

#[test]
fn clean_blocks_backfill_and_candidate_page_uses_index_order() {
    let mut db = candidates();
    db.execute_batch("INSERT INTO file_operation_groups(id,kind,owner_kind,owner_id,state,entry_count) VALUES('clean','test','test','test','prepared',1);
        INSERT INTO metadata_clean_operations(id,cleanup_group_id,phase,media_count) VALUES(1,'clean','metadata_jobs',0);").unwrap();
    assert_eq!(queue_batch(&mut db, 0, 2).unwrap(), Batch::Busy);
    let plan = db
        .prepare(&format!(
            "EXPLAIN QUERY PLAN {}",
            metadata_jobs::SELECT_PREVIEW_BACKFILL_CANDIDATES
        ))
        .unwrap()
        .query_map([0, 2], |row| row.get::<_, String>(3))
        .unwrap()
        .collect::<Result<Vec<_>, _>>()
        .unwrap()
        .join(" ");
    assert!(!plan.contains("TEMP B-TREE"), "{plan}");
}

#[tokio::test]
async fn backfilling_completed_metadata_preserves_ai_results_and_jobs() {
    use crate::database::operations::{FinishMetadataJob, MetadataOutcome};
    use crate::database::queries::ai::jobs::insert_eligible;
    let f = crate::media_demand_fixture::Fixture::new();
    let mut db = f.pool.get().unwrap();
    db.execute_batch("INSERT INTO users(id,username,email,hashed_password) VALUES(1,'fixture','fixture@example.invalid','fixture');
        INSERT INTO media(id,filename,original_filename,file_path,media_type,mime_type) VALUES(1,'photo.ppm','photo.ppm','photo.ppm','image','image/x-portable-pixmap');
        INSERT INTO media_access(media_id,user_id,access_level) VALUES(1,1,1);
        INSERT INTO media_metadata(media_id,artifact_version) VALUES(1,1);
        INSERT INTO media_metadata_jobs(media_id,status) VALUES(1,'completed');
        INSERT INTO media_text(media_id,model_type,model_version,string) VALUES(1,'image_tagging','v1','tree');
        INSERT INTO llm_jobs(id,media_id,task,status,attempts) VALUES('fixture',1,'image_tagging','completed',3);").unwrap();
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
    assert_eq!(
        queue_batch(&mut db, 0, 2).unwrap(),
        Batch::Queued {
            ids: vec![1],
            next_cursor: 1
        }
    );
    let claim = f
        .handles
        .sqlite
        .claim_metadata_job_durable(None)
        .await
        .unwrap()
        .unwrap();
    super::super::generate_media_metadata(
        &f.handles,
        1,
        &claim.claim_token,
        &f.manager.current(),
        None,
    )
    .await
    .unwrap();
    f.handles
        .sqlite
        .finish_metadata_job_durable(FinishMetadataJob {
            media_id: 1,
            claim_token: claim.claim_token,
            outcome: MetadataOutcome::Completed,
        })
        .await
        .unwrap();
    let (version, path): (i64, String) = db
        .query_row(
            "SELECT artifact_version,preview_path FROM media_metadata WHERE media_id=1",
            [],
            |r| Ok((r.get(0)?, r.get(1)?)),
        )
        .unwrap();
    assert_eq!(version, 2);
    assert!(path.ends_with("/preview.jpg"));
    assert_eq!(
        db.execute(
            &insert_eligible("image_tagging").unwrap(),
            rusqlite::params!["image_tagging", None::<i64>]
        )
        .unwrap(),
        0
    );
    assert_eq!(db.query_row("SELECT COUNT(*) FROM llm_jobs WHERE id='fixture' AND status='completed' AND attempts=3",[],|r|r.get::<_,i64>(0)).unwrap(),1);
    assert_eq!(
        db.query_row(
            "SELECT COUNT(*) FROM media_text WHERE string='tree' AND model_version='v1'",
            [],
            |r| r.get::<_, i64>(0)
        )
        .unwrap(),
        1
    );
    drop(db);
    f.runtime.shutdown().await.unwrap();
}

#[tokio::test]
async fn manual_configuration_edit_pauses_and_resumes_without_restart() {
    let f = crate::media_demand_fixture::Fixture::new();
    let path = f.directory.path().join("config.toml");
    let mut config = (*f.manager.current()).clone();
    config.security.secret_key = "fixture".repeat(10);
    config.metadata.preview_backfill_concurrency = 1;
    let initial = toml::to_string(&config).unwrap();
    std::fs::write(&path, &initial).unwrap();
    let manager = crate::config::ConfigManager::new(
        crate::config::load_config_with_identity(&path).unwrap(),
        &f.handles,
    );
    for limit in [0, 1] {
        std::fs::write(
            &path,
            initial.replace(
                "preview_backfill_concurrency = 1",
                &format!("preview_backfill_concurrency = {limit}"),
            ),
        )
        .unwrap();
        manager.reload_preview_backfill_limit().await.unwrap();
        assert_eq!(
            manager.current().metadata.preview_backfill_concurrency,
            limit
        );
    }
    f.runtime.shutdown().await.unwrap();
}
