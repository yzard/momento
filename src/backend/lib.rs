#[cfg(test)]
#[path = "../../tests/backend/runtime/media_demand_fixture.rs"]
mod media_demand_fixture;
#[cfg(test)]
#[path = "../test_support/temporary.rs"]
mod temporary;

pub mod app;
pub mod auth;
pub mod config;
pub mod constants;
pub mod cronjob;
pub mod database;
pub mod error;
pub mod executor;
pub mod io;
pub mod logging;
pub mod models;
pub mod processor;
pub mod routes;
pub mod runtime;
pub mod utils;
pub mod webdav;

pub const VERSION: &str = env!("MOMENTO_VERSION");
