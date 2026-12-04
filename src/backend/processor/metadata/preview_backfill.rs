use std::time::Duration;

use rusqlite::{params, Connection, TransactionBehavior};

use crate::config::ConfigManager;
use crate::database::queries::metadata_jobs;
use crate::executor::SqliteExecutorHandle;
use crate::runtime::{DurableSourceId, SchedulerAdmissionKind, SchedulerHandle};

const PREVIEW_BACKFILL_POLL: Duration = Duration::from_secs(1);
const PREVIEW_BACKFILL_IDLE_RECHECK: Duration = Duration::from_secs(3600);
const PREVIEW_BACKFILL_START_DELAY: Duration = Duration::from_secs(60);
const PREVIEW_BACKFILL_LOG_EVERY: u64 = 100;
pub(crate) const PREVIEW_ON_DEMAND_QUEUE_LIMIT: i64 = 8;

#[derive(Debug, PartialEq, Eq)]
pub(crate) enum Batch {
    Busy,
    Exhausted,
    Queued { ids: Vec<i64>, next_cursor: i64 },
}

pub(crate) fn queue_batch(
    connection: &mut Connection,
    cursor: i64,
    window: usize,
) -> rusqlite::Result<Batch> {
    let txn = connection.transaction_with_behavior(TransactionBehavior::Immediate)?;
    let (active, cleaning): (usize, bool) =
        txn.query_row(metadata_jobs::SELECT_PREVIEW_BACKFILL_CAPACITY, [], |row| {
            Ok((row.get(0)?, row.get(1)?))
        })?;
    let outcome = if active >= window || cleaning {
        Batch::Busy
    } else {
        let ids = txn
            .prepare_cached(metadata_jobs::SELECT_PREVIEW_BACKFILL_CANDIDATES)?
            .query_map(params![cursor, window - active], |row| row.get::<_, i64>(0))?
            .collect::<rusqlite::Result<Vec<_>>>()?;
        if let Some(&next_cursor) = ids.last() {
            for id in &ids {
                txn.execute(metadata_jobs::REQUEUE_COMPLETED_FOR_PREVIEW, [id])?;
            }
            Batch::Queued { ids, next_cursor }
        } else {
            Batch::Exhausted
        }
    };
    txn.commit()?;
    Ok(outcome)
}

pub async fn run(config: ConfigManager, scheduler: SchedulerHandle, sqlite: SqliteExecutorHandle) {
    tokio::time::sleep(PREVIEW_BACKFILL_START_DELAY).await;
    let mut cursor = 0;
    let mut queued_total = 0u64;
    loop {
        let Ok(permit) = scheduler
            .acquire_durable(
                DurableSourceId::Maintenance,
                SchedulerAdmissionKind::NewClaim,
            )
            .await
        else {
            return;
        };
        if config.reload_preview_backfill_limit().await.is_err() {
            tracing::warn!("Preview backfill configuration reload failed");
            drop(permit);
            tokio::time::sleep(PREVIEW_BACKFILL_POLL * 10).await;
            continue;
        }
        let window = config.current().metadata.preview_backfill_concurrency;
        if window == 0 {
            drop(permit);
            tokio::time::sleep(PREVIEW_BACKFILL_POLL * 10).await;
            continue;
        }
        let outcome = sqlite
            .queue_preview_backfill_batch_durable(cursor, window)
            .await;
        drop(permit);
        match outcome {
            Ok(Batch::Queued { ids, next_cursor }) => {
                scheduler.wake_metadata();
                cursor = next_cursor;
                let prior = queued_total;
                queued_total += ids.len() as u64;
                if queued_total / PREVIEW_BACKFILL_LOG_EVERY > prior / PREVIEW_BACKFILL_LOG_EVERY {
                    tracing::info!(queued_total, cursor, window, "Preview backfill progress");
                }
            }
            Ok(Batch::Exhausted) => {
                tracing::info!(queued_total, "Preview backfill pass finished");
                cursor = 0;
                queued_total = 0;
                tokio::time::sleep(PREVIEW_BACKFILL_IDLE_RECHECK).await;
                continue;
            }
            Ok(Batch::Busy) => {}
            Err(error) => tracing::warn!(%error,"Preview backfill pass deferred"),
        }
        tokio::time::sleep(PREVIEW_BACKFILL_POLL).await;
    }
}

#[cfg(test)]
#[path = "../../../../tests/backend/processor/metadata/preview_backfill.rs"]
mod tests;
