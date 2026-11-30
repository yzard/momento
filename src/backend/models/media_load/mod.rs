use serde::{Deserialize, Serialize};
#[derive(Debug, Deserialize)]
#[serde(rename_all = "camelCase")]
pub struct BeginLoadRequest {
    pub session_id: String,
    pub generation: i64,
}
#[derive(Debug, Deserialize)]
#[serde(rename_all = "camelCase")]
pub struct EndLoadRequest {
    pub session_id: String,
}
#[derive(Debug, Serialize)]
#[serde(rename_all = "camelCase")]
pub struct BeginLoadResponse {
    pub session_id: String,
    pub generation: i64,
    pub current: bool,
    pub cancelled: usize,
}
#[derive(Debug, Serialize)]
pub struct EndLoadResponse {
    pub cancelled: usize,
}
