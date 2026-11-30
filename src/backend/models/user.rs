use serde::{Deserialize, Serialize};

#[derive(Debug, Serialize)]
#[serde(rename_all = "camelCase")]
pub struct UserResponse {
    pub generation_concurrency: Option<usize>,
    pub effective_generation_concurrency: usize,
    pub id: i64,
    pub username: String,
    pub email: String,
    pub role: String,
    pub is_reserved: bool,
    pub must_change_password: bool,
    pub is_active: bool,
    pub created_at: String,
}

#[derive(Debug, Deserialize)]
#[serde(rename_all = "camelCase")]
pub struct UserCreateRequest {
    pub username: String,
    pub email: String,
    pub password: String,
    #[serde(default = "default_role")]
    pub role: String,
}

fn default_role() -> String {
    "user".to_string()
}

#[derive(Debug, Deserialize)]
#[serde(rename_all = "camelCase")]
pub struct UserUpdateRequest {
    pub user_id: i64,
    pub role: Option<String>,
    pub is_active: Option<bool>,
}

#[derive(Debug, Deserialize)]
#[serde(rename_all = "camelCase")]
pub struct UserDeleteRequest {
    pub user_id: i64,
}

#[derive(Debug, Serialize)]
#[serde(rename_all = "camelCase")]
pub struct UserListResponse {
    pub generation_concurrency_default: usize,
    pub generation_concurrency_maximum: usize,
    pub users: Vec<UserResponse>,
}

#[derive(Debug, Deserialize)]
#[serde(rename_all = "camelCase")]
pub struct GenerationConcurrencyRequest {
    pub user_id: i64,
    #[serde(deserialize_with = "Deserialize::deserialize")]
    pub generation_concurrency: Option<i64>,
}
