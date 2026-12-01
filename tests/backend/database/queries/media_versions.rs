use super::*;
use momento_api::models::map_media_response;
use rusqlite::{params, ToSql};

#[test]
fn listings_report_the_same_version_after_regeneration_or_a_missing_hash() {
    let pool = create_test_db();
    let user = create_test_user(&pool, "versions", "versions@example.org");
    let id = crate::test_utils::create_test_media_with_gps_and_date(
        &pool,
        "versions.jpg",
        40.,
        20.,
        "2026-01-01",
    );
    grant_media_access(&pool, id, user);
    let db = pool.get().unwrap();
    db.execute_batch(&format!("UPDATE media_metadata SET location_city='City',location_country='USA' WHERE media_id={id};
        INSERT INTO albums(id,user_id,name,cover_media_id) VALUES(1,{user},'Album',{id});
        INSERT OR IGNORE INTO album_access(album_id,user_id,access_level) VALUES(1,{user},2);
        INSERT INTO album_media(album_id,media_id) VALUES(1,{id});
        INSERT INTO media_faces(id,media_id,input_sequence,face_index,x,y,width,height,confidence,face_size_score,frontality_score,visibility_score,feature_clarity_score,embedding,crop_path)
        VALUES(1,{id},0,0,0,0,1,1,1,1,1,1,1,X'00','crop.jpg');
        INSERT INTO face_groups(id,manual_curated) VALUES(1,1);
        INSERT INTO face_group_members(face_group_id,face_id,manual_anchor) VALUES(1,1,1);
        INSERT INTO media_similarity_clusters(id,kind,representative_media_id) VALUES(1,'burst',{id});
        INSERT INTO media_similarity_cluster_members VALUES(1,{id},1,0);")).unwrap();
    for (hash, generation, expected) in [
        (Some("abc"), 0, Some("abc.0")),
        (Some("abc"), 1, Some("abc.1")),
        (None, 2, None),
    ] {
        db.execute(
            "UPDATE media SET content_hash=? WHERE id=?",
            params![hash, id],
        )
        .unwrap();
        db.execute(
            "UPDATE media_metadata SET artifact_version=? WHERE media_id=?",
            params![generation, id],
        )
        .unwrap();
        let media = |sql: &str, args: &[&dyn ToSql]| {
            let item = db
                .query_row(sql, args, map_media_response)
                .unwrap_or_else(|error| panic!("{error}: {sql}"));
            assert_eq!(item.asset_version.as_deref(), expected);
        };
        media(
            queries::timeline::SELECT_WINDOW,
            params![user, "0", "9", "", "", "", "", "", "", "", "9", 10],
        );
        media(queries::albums::SELECT_MEDIA, params![1, user]);
        media(
            queries::places::SELECT_MEDIA_PAGE,
            params![user, "City", None::<String>, "USA", 10, 0],
        );
        media(queries::faces::SELECT_GROUP_MEDIA, params![1, user]);
        media(
            &queries::deduplicate::build_visible_cluster_media_query(1),
            params![1, user],
        );
        media(&queries::media::build_select_by_ids(1), params![user, id]);
        media(
            &queries::map::build_media_query(0, queries::map::LONGITUDE_CLAUSE_STANDARD),
            params![user, 1, -90, 90, -180, 180],
        );
        let version = |sql: &str, args: &[&dyn ToSql], index| {
            let version: Option<String> = db.query_row(sql, args, |row| row.get(index)).unwrap();
            assert_eq!(version.as_deref(), expected);
        };
        version(
            &queries::map::build_clusters_query(15),
            params![user],
            5usize,
        );
        version(
            &queries::albums::select_all_for_user_query(),
            params![user, user],
            10,
        );
        version(
            &queries::albums::select_all_for_user_query(),
            params![user, user],
            11,
        );
        version(queries::albums::SELECT_BY_ID, params![user, 1], 6);
        db.execute(
            "UPDATE media_access SET deleted_at='now' WHERE media_id=?",
            [id],
        )
        .unwrap();
        version(queries::trash::SELECT_DELETED, params![user], 12);
        db.execute(
            "UPDATE media_access SET deleted_at=NULL WHERE media_id=?",
            [id],
        )
        .unwrap();
    }
}
