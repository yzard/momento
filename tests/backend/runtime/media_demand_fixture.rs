use crate::config::{Config, ConfigManager, LoadedConfig, ThreadPoolConfig};
use crate::database::{create_pool_at, DbPool};
use crate::runtime::{ExecutorHandles, ExecutorRuntime, RuntimeSizing};

pub(crate) struct Fixture {
    pub directory: tempfile::TempDir,
    pub pool: DbPool,
    pub handles: ExecutorHandles,
    pub manager: ConfigManager,
    pub runtime: ExecutorRuntime,
}

impl Fixture {
    pub fn new() -> Self {
        let directory = crate::temporary::tempdir().unwrap();
        let root = directory.path();
        let pool = create_pool_at(&root.join("database.sqlite"), 5).unwrap();
        let path = root.join("config.toml");
        std::fs::write(&path, "# disposable fixture").unwrap();
        let identity = crate::runtime::config_bootstrap::read_existing_config(&path)
            .unwrap()
            .identity;
        let mut config = Config::default();
        config.server.data_dir = root.to_owned();
        config.media_process.user_generation_concurrency = 1;
        config.thread_pool = ThreadPoolConfig {
            cpu_workers: 2,
            network_io_workers: 2,
            storage_io_workers: 2,
            sqlite_workers: 2,
        };
        let sizing =
            RuntimeSizing::validate_worker_counts(&config.thread_pool, 1024 * 1024 * 1024).unwrap();
        let (runtime, handles) = ExecutorRuntime::start(
            &sizing,
            pool.clone(),
            identity.clone(),
            root.to_owned(),
            None,
        )
        .unwrap();
        let manager = ConfigManager::new(LoadedConfig { config, identity }, &handles);
        Self {
            directory,
            pool,
            handles,
            manager,
            runtime,
        }
    }
}
