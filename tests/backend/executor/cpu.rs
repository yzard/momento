use std::sync::Arc;
use std::time::Duration;

use super::*;

#[test]
fn child_process_admission_leaves_one_worker_for_short_cpu_work() {
    assert_eq!(ChildProcessAdmission::new(1).maximum, 1);
    assert_eq!(ChildProcessAdmission::new(2).maximum, 1);
    assert_eq!(ChildProcessAdmission::new(8).maximum, 7);
}

#[tokio::test]
async fn child_process_admission_releases_capacity_when_a_process_finishes() {
    let admission = Arc::new(ChildProcessAdmission::new(2));
    let first = admission.acquire().await;

    assert!(
        tokio::time::timeout(Duration::from_millis(20), admission.acquire())
            .await
            .is_err(),
        "a second child process must wait while the only child slot is occupied"
    );

    drop(first);
    tokio::time::timeout(Duration::from_secs(1), admission.acquire())
        .await
        .expect("released child slot must wake the next waiter");
}

#[tokio::test]
async fn dropping_queued_child_releases_its_quota_and_skips_dispatch() {
    let (ingress, receive) = SchedulerIngress::deferred_cpu_for_test();
    let limit = crate::executor::process::magick_memory_requirement(64);
    let cpu = CpuExecutorHandle::new(ingress, 2, limit);
    let spec = ChildProcessSpec::new(
        crate::executor::process::MediaTool::ImageMagick { pixels: 64 },
        vec![],
        0,
        0,
        vec![],
    )
    .unwrap();
    let mut submission = Box::pin(cpu.supervise_child_process_durable(spec, None));
    let command = tokio::select! {
        command = receive => command,
        _ = &mut submission => panic!("child completed before dispatch"),
    };
    assert_eq!(
        cpu.child_process_admission.active.load(Ordering::Acquire),
        1
    );
    drop(submission);
    assert_eq!(
        cpu.child_process_admission.active.load(Ordering::Acquire),
        0
    );
    tokio::time::timeout(Duration::from_secs(1), cpu.magick_memory.acquire(limit))
        .await
        .unwrap()
        .unwrap();
    let Err(error) = execute(command.operation) else {
        panic!("dispatched a dropped child")
    };
    assert!(error.to_string().contains("queued submission dropped"));
}

#[tokio::test]
async fn cancelling_dispatched_magick_leaves_its_child_and_memory_with_the_executor() {
    use std::io::Write;
    use std::os::unix::fs::OpenOptionsExt;
    let fixture = crate::media_demand_fixture::Fixture::new();
    let fifo = fixture.directory.path().join("image.ppm");
    let name = std::ffi::CString::new(fifo.as_os_str().as_encoded_bytes()).unwrap();
    assert_eq!(unsafe { libc::mkfifo(name.as_ptr(), 0o600) }, 0);
    let spec = ChildProcessSpec::new(
        crate::executor::process::MediaTool::ImageMagick { pixels: 2 },
        vec![format!("ppm:{}", fifo.display()).into(), "null:".into()],
        1024,
        2048,
        vec![],
    )
    .unwrap();
    let registry = fixture.handles.scheduler.media_demand();
    let session = uuid::Uuid::new_v4();
    registry.register(1, session, 1, 42);
    let lease = registry
        .lease_next(&fixture.manager.current().media_process)
        .unwrap();
    let cpu = &fixture.handles.cpu;
    let process = cpu.supervise_child_process_durable(spec, Some(&lease.token));
    tokio::pin!(process);
    let connected = async {
        loop {
            match std::fs::OpenOptions::new()
                .write(true)
                .custom_flags(libc::O_NONBLOCK)
                .open(&fifo)
            {
                Ok(writer) => break writer,
                Err(error) if error.raw_os_error() == Some(libc::ENXIO) => {
                    tokio::time::sleep(Duration::from_millis(2)).await
                }
                Err(error) => panic!("{error}"),
            }
        }
    };
    let mut writer = tokio::select! {
        _=&mut process=>panic!("child exited before opening its input"),
        w=tokio::time::timeout(Duration::from_secs(5),connected)=>w.unwrap(),
    };
    registry.end(1, session);
    registry.register(1, session, 2, 43);
    let next = registry
        .lease_next(&fixture.manager.current().media_process)
        .unwrap();
    assert_eq!(next.media_id, 43);
    assert!(
        tokio::time::timeout(Duration::from_millis(20), &mut process)
            .await
            .is_err()
    );
    assert!(tokio::time::timeout(
        Duration::from_millis(20),
        cpu.magick_memory.acquire(cpu.magick_memory.maximum())
    )
    .await
    .is_err());
    writer
        .write_all(b"P6\n2 1\n255\n\xff\x00\x00\x00\xff\x00")
        .unwrap();
    drop(writer);
    let completion = tokio::time::timeout(Duration::from_secs(5), &mut process)
        .await
        .unwrap()
        .unwrap();
    assert!(completion.result.unwrap().status.success());
    cpu.magick_memory
        .acquire(cpu.magick_memory.maximum())
        .await
        .unwrap();
    fixture.runtime.shutdown().await.unwrap();
}
