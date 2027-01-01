use super::*;

fn prepare(connection: &Connection) {
    connection.execute_batch("CREATE TABLE media(id INTEGER PRIMARY KEY, created_at TEXT, content_hash TEXT); CREATE TABLE media_access(media_id INTEGER, user_id INTEGER, deleted_at TEXT); CREATE TABLE media_metadata(media_id INTEGER, gps_latitude REAL, gps_longitude REAL, geohash TEXT, date_taken TEXT, artifact_version INTEGER DEFAULT 0);
        INSERT INTO media(id, created_at) VALUES (1, '2026-01-01'), (2, '2026-01-02'), (3, '2026-01-03');
        INSERT INTO media_access VALUES (1, 10, NULL), (2, 10, NULL), (2, 20, NULL), (3, 10, NULL);
        INSERT INTO media_metadata(media_id,gps_latitude,gps_longitude,geohash,date_taken) VALUES (1, 40.1, -74.1, 'dr5abc', NULL), (2, 40.3, -74.3, 'dr5def', NULL), (3, -30, 120, 'q7abc', NULL); UPDATE media SET content_hash = 'representative' WHERE id = 2;").unwrap();
}

fn query(user_id: i64, south: f64, north: f64) -> MapClustersQuery {
    MapClustersQuery {
        user_id,
        precision_bits: 15,
        bounds: SpatialBounds {
            north,
            south,
            west: -180.,
            east: 180.,
        },
    }
}

#[test]
fn panning_keeps_whole_cell_centers_counts_and_representatives_and_reuses_index() {
    let connection = Connection::open_in_memory().unwrap();
    prepare(&connection);
    let mut indexed = IndexedConnection::new(connection);
    indexed.pragma_update(None, "query_only", true).unwrap();
    let first = indexed.load_map_clusters(query(10, 40., 40.25)).unwrap();
    assert_eq!(first.clusters.len(), 1);
    assert_eq!(first.clusters[0].count, 2);
    assert_eq!(first.clusters[0].representative_id, 2);
    assert_eq!(
        first.clusters[0].representative_asset_version.as_deref(),
        Some("representative.0")
    );
    assert!((first.clusters[0].lat - 40.2).abs() < 1e-9);
    let storage = indexed.indexes[0].clusters.as_ptr();
    let panned = indexed.load_map_clusters(query(10, 40.15, 40.4)).unwrap();
    assert_eq!(first.clusters[0].lat, panned.clusters[0].lat);
    assert_eq!(first.clusters[0].lng, panned.clusters[0].lng);
    assert_eq!(storage, indexed.indexes[0].clusters.as_ptr());
    assert_eq!(
        indexed
            .load_map_clusters(query(10, 50., 60.))
            .unwrap()
            .total_count,
        0
    );
}

#[test]
fn indexes_are_isolated_by_user_and_precision() {
    let connection = Connection::open_in_memory().unwrap();
    prepare(&connection);
    let mut indexed = IndexedConnection::new(connection);
    indexed.load_map_clusters(query(10, -90., 90.)).unwrap();
    let other = indexed.load_map_clusters(query(20, -90., 90.)).unwrap();
    assert_eq!(other.total_count, 1);
    assert_eq!(other.clusters[0].lat, 40.3);
    let mut detailed = query(10, -90., 90.);
    detailed.precision_bits = 30;
    assert_eq!(
        indexed.load_map_clusters(detailed).unwrap().clusters.len(),
        3
    );
    assert_eq!(indexed.indexes.len(), 3);
}

#[test]
fn same_connection_writes_invalidate_access_locations_and_representatives() {
    let connection = Connection::open_in_memory().unwrap();
    prepare(&connection);
    let mut indexed = IndexedConnection::new(connection);
    indexed.load_map_clusters(query(10, -90., 90.)).unwrap();
    indexed
        .execute(
            "UPDATE media_access SET deleted_at = 'deleted' WHERE media_id = 2 AND user_id = 10",
            [],
        )
        .unwrap();
    let updated = indexed.load_map_clusters(query(10, 40., 41.)).unwrap();
    assert_eq!(updated.clusters[0].count, 1);
    assert_eq!(updated.clusters[0].representative_id, 1);
    indexed
        .execute(
            "UPDATE media_metadata SET gps_latitude = 45 WHERE media_id = 1",
            [],
        )
        .unwrap();
    assert_eq!(
        indexed
            .load_map_clusters(query(10, 40., 41.))
            .unwrap()
            .total_count,
        0
    );
    assert_eq!(
        indexed
            .load_map_clusters(query(10, 44., 46.))
            .unwrap()
            .total_count,
        1
    );
    indexed
        .execute(
            "UPDATE media_access SET deleted_at = NULL WHERE media_id = 2",
            [],
        )
        .unwrap();
    assert_eq!(
        indexed
            .load_map_clusters(query(10, -90., 90.))
            .unwrap()
            .total_count,
        3
    );
}

#[test]
fn commits_on_other_connections_invalidate_cached_access() {
    let directory = crate::temporary::tempdir().unwrap();
    let path = directory.path().join("map.sqlite");
    let writer = Connection::open(&path).unwrap();
    prepare(&writer);
    let mut indexed = IndexedConnection::new(Connection::open(&path).unwrap());
    assert_eq!(
        indexed
            .load_map_clusters(query(10, -90., 90.))
            .unwrap()
            .total_count,
        3
    );
    writer
        .execute("DELETE FROM media_access WHERE user_id = 10", [])
        .unwrap();
    assert_eq!(
        indexed
            .load_map_clusters(query(10, -90., 90.))
            .unwrap()
            .total_count,
        0
    );
}

#[test]
fn viewport_query_handles_antimeridian_and_does_not_return_global_index() {
    let connection = Connection::open_in_memory().unwrap();
    prepare(&connection);
    connection.execute_batch("UPDATE media_metadata SET gps_longitude = 179, geohash = 'xb1' WHERE media_id = 1; UPDATE media_metadata SET gps_longitude = -179, geohash = '801' WHERE media_id = 2;").unwrap();
    let mut indexed = IndexedConnection::new(connection);
    let mut crossing = query(10, -90., 90.);
    crossing.precision_bits = cluster_precision_bits_for_zoom(11);
    crossing.bounds.west = 170.;
    crossing.bounds.east = -170.;
    let response = indexed.load_map_clusters(crossing).unwrap();
    assert_eq!(response.clusters.len(), 2);
    assert_eq!(response.total_count, 2);
    assert_eq!(indexed.indexes[0].clusters.len(), 3);
}

#[test]
fn index_cache_evicts_least_recently_used_user_without_leaking_results() {
    let connection = Connection::open_in_memory().unwrap();
    prepare(&connection);
    let mut indexed = IndexedConnection::new(connection);
    for user_id in 10..(11 + MAX_INDEX_ENTRIES as i64) {
        indexed
            .load_map_clusters(query(user_id, -90., 90.))
            .unwrap();
    }
    assert_eq!(indexed.indexes.len(), MAX_INDEX_ENTRIES);
    assert!(!indexed.indexes.iter().any(|index| index.user_id == 10));
    assert_eq!(
        indexed
            .load_map_clusters(query(20, -90., 90.))
            .unwrap()
            .total_count,
        1
    );
    assert_eq!(
        indexed
            .load_map_clusters(query(10, -90., 90.))
            .unwrap()
            .total_count,
        3
    );
}

#[test]
fn small_viewport_can_query_an_index_larger_than_the_response_limit() {
    let connection = Connection::open_in_memory().unwrap();
    prepare(&connection);
    connection.execute_batch("WITH RECURSIVE n(i) AS (SELECT 100 UNION ALL SELECT i+1 FROM n WHERE i<5099) INSERT INTO media(id, created_at) SELECT i, '2026-01-01' FROM n; INSERT INTO media_access SELECT id, 10, NULL FROM media WHERE id>=100; INSERT INTO media_metadata(media_id,gps_latitude,gps_longitude,geohash,date_taken) SELECT id, 50, 50 + id * 0.01, PRINTF('%08d', id), NULL FROM media WHERE id>=100;").unwrap();
    let mut indexed = IndexedConnection::new(connection);
    let mut request = query(10, 40., 41.);
    request.precision_bits = 40;
    let response = indexed.load_map_clusters(request).unwrap();
    assert_eq!(response.clusters.len(), 2);
    assert!(indexed.indexes[0].clusters.len() > MAX_RESPONSE_ROWS);
}

#[test]
fn wider_zoom_cells_reduce_markers_without_losing_members_or_panning_stability() {
    let connection = Connection::open_in_memory().unwrap();
    prepare(&connection);
    let mut indexed = IndexedConnection::new(connection);
    let mut request = query(10, 40., 41.);
    request.precision_bits = cluster_precision_bits_for_zoom(13);
    let finer = indexed.load_map_clusters(request).unwrap();
    assert_eq!(finer.clusters.len(), 2);

    let mut request = query(10, 40., 41.);
    request.precision_bits = cluster_precision_bits_for_zoom(7);
    let wider = indexed.load_map_clusters(request).unwrap();
    assert_eq!(wider.clusters.len(), 1);
    assert_eq!(wider.total_count, finer.total_count);
    assert_eq!(wider.clusters[0].representative_id, 2);

    let mut request = query(10, 40.15, 40.25);
    request.precision_bits = cluster_precision_bits_for_zoom(7);
    let panned = indexed.load_map_clusters(request).unwrap();
    assert_eq!(panned.clusters[0].lat, wider.clusters[0].lat);
    assert_eq!(panned.clusters[0].lng, wider.clusters[0].lng);
    assert_eq!(panned.total_count, wider.total_count);
}

#[test]
fn broad_views_merge_nearby_regions_before_city_detail() {
    let connection = Connection::open_in_memory().unwrap();
    prepare(&connection);
    let mut db = IndexedConnection::new(connection);
    for (delta, split_zoom) in [(4.2, 6), (4.0, 7), (3.0, 8), (1.9, 9), (1.3, 10), (0.8, 11)] {
        db.execute(
            "UPDATE media_metadata SET gps_latitude=40+(media_id-1)*?, gps_longitude=-74 WHERE media_id IN (1, 2)",
            [delta],
        )
        .unwrap();
        for (zoom, groups) in [(split_zoom - 1, 1), (split_zoom, 2)] {
            let mut request = query(10, 39., 45.);
            request.precision_bits = cluster_precision_bits_for_zoom(zoom);
            let result = db.load_map_clusters(request).unwrap();
            assert_eq!(result.total_count, 2);
            assert_eq!(result.clusters.len(), groups, "zoom {zoom}, delta {delta}");
        }
    }
}

#[test]
fn changsha_city_view_groups_close_photos_until_street_zoom() {
    let connection = Connection::open_in_memory().unwrap();
    prepare(&connection);
    connection.execute_batch(
        "UPDATE media_metadata SET gps_latitude=28.2, gps_longitude=112.98+0.025*(media_id-1) WHERE media_id IN (1,2)"
    ).unwrap();
    let mut db = IndexedConnection::new(connection);
    for (camera_zoom, expected) in [(10, 1), (11, 1), (12, 1), (13, 2), (14, 2)] {
        let mut request = query(10, 28., 29.);
        request.precision_bits = cluster_precision_bits_for_zoom(camera_zoom + 3);
        let result = db.load_map_clusters(request).unwrap();
        assert_eq!(result.total_count, 2);
        assert_eq!(result.clusters.len(), expected, "camera zoom {camera_zoom}");
    }
}

#[test]
fn regional_groups_use_distance_not_geohash_boundaries() {
    let connection = Connection::open_in_memory().unwrap();
    prepare(&connection);
    connection
        .execute_batch("DELETE FROM media; DELETE FROM media_access; DELETE FROM media_metadata;")
        .unwrap();
    for (id, lat, lng, hash) in [
        (1, 28.2, 113.0, "wt0"),
        (2, 31.2, 121.47, "wtw"),
        (3, 23.13, 113.29, "ws0"),
        (4, 22.55, 114.05, "ws1"),
        (5, 22.29, 114.16, "wec"),
        (6, 22.499, 114.05, "wec"),
        (7, 22.501, 114.05, "ws1"),
        (8, 10.0, 179.99, "xcz"),
        (9, 10.0, -179.99, "81b"),
    ] {
        connection
            .execute(
                "INSERT INTO media(id,created_at) VALUES (?, '2026-01-01')",
                [id],
            )
            .unwrap();
        connection
            .execute("INSERT INTO media_access VALUES (?, 10, NULL)", [id])
            .unwrap();
        connection.execute("INSERT INTO media_metadata(media_id,gps_latitude,gps_longitude,geohash) VALUES (?,?,?,?)",rusqlite::params![id,lat,lng,hash]).unwrap();
    }
    let mut db = IndexedConnection::new(connection);
    for zoom in 5..=8 {
        let mut request = query(10, 21., 33.);
        request.precision_bits = cluster_precision_bits_for_zoom(zoom);
        let result = db.load_map_clusters(request).unwrap();
        assert_eq!(result.total_count, 7);
        assert!(result
            .clusters
            .iter()
            .any(|c| c.representative_id == 1 && c.count == 1));
        assert!(result
            .clusters
            .iter()
            .any(|c| c.representative_id == 2 && c.count == 1));
    }
    // At overview scale the Pearl River Delta is a single group.
    let mut overview = query(10, 21., 33.);
    overview.precision_bits = cluster_precision_bits_for_zoom(7);
    let groups = db.load_map_clusters(overview).unwrap();
    assert_eq!(groups.clusters.len(), 3);
    assert!(groups
        .clusters
        .iter()
        .any(|c| c.count == 5 && c.representative_id == 7));

    let mut request = query(10, -90., 90.);
    request.precision_bits = 26;
    let result = db.load_map_clusters(request).unwrap();
    assert_eq!(result.total_count, 9);
    let group = result
        .clusters
        .iter()
        .find(|c| c.representative_id == 7)
        .unwrap();
    assert_eq!(group.count, 3);
    assert_eq!(distance_id(&group.id), Some((26, 7)));
    assert_eq!(db.selected_members(10, 26, &[7].into()).unwrap(), [7, 6, 4]);
    assert!(db.selected_members(20, 26, &[7].into()).unwrap().is_empty());
    assert!(result
        .clusters
        .iter()
        .any(|c| c.representative_id == 3 && c.count == 1));
    assert!(result
        .clusters
        .iter()
        .any(|c| c.count == 2 && c.lng.abs() > 179.9));
    db.execute("DELETE FROM media_access WHERE media_id=4", [])
        .unwrap();
    assert_eq!(db.selected_members(10, 26, &[7].into()).unwrap(), [7, 6]);
}

#[test]
fn chains_do_not_bridge_distant_locations() {
    let connection = Connection::open_in_memory().unwrap();
    prepare(&connection);
    connection
        .execute_batch("UPDATE media_metadata SET gps_latitude=10, gps_longitude=20+media_id*0.12")
        .unwrap();
    let mut db = IndexedConnection::new(connection);
    let mut request = query(10, 1., 20.);
    request.precision_bits = 26;
    let response = db.load_map_clusters(request).unwrap();
    assert_eq!(response.clusters.len(), 2);
    assert_eq!(response.total_count, 3);
    for id in ["r:16:0", "r:41:1", "r:10:-1", "r:10:1:2", "r:10:01"] {
        assert!(distance_id(id).is_none());
    }
}

#[test]
fn cluster_selection_rejects_wildcards_and_noncanonical_partial_cells() {
    for id in [
        "", "%", "dr*", "dr[01]", "dr0:0", "dr0:5", "dr1:1", "dr0:2:3", "é",
    ] {
        assert!(cluster_media_pattern(id).is_none(), "{id}");
    }
    assert_eq!(
        cluster_media_pattern("dr0:2").as_deref(),
        Some("dr[01234567]*")
    );
    assert_eq!(cluster_media_pattern("dr5").as_deref(), Some("dr5*"));
}

#[test]
fn map_version_tracks_only_visible_cluster_inputs() {
    let connection = Connection::open_in_memory().unwrap();
    prepare(&connection);
    let mut db = IndexedConnection::new(connection);
    let empty = db.load_map_version(0).unwrap();
    let initial = db.load_map_version(10).unwrap();
    assert!(initial.starts_with("m1-") && initial.len() == 35);
    assert_ne!(db.load_map_version(20).unwrap(), initial);
    assert_eq!(
        db.load_map_clusters(query(10, -90., 90.))
            .unwrap()
            .map_version,
        initial
    );
    db.execute_batch("CREATE TABLE albums(name TEXT); INSERT INTO albums VALUES ('first'); UPDATE albums SET name='second';
        INSERT INTO media VALUES (4,'today','new'); INSERT INTO media_access VALUES(4,10,NULL);
        INSERT INTO media_metadata VALUES(4,NULL,NULL,NULL,'today',0); UPDATE media_metadata SET date_taken='yesterday' WHERE media_id=4;
        INSERT INTO media VALUES(5,'today','other'); INSERT INTO media_access VALUES(5,20,NULL); INSERT INTO media_metadata VALUES(5,30,40,'abc','today',0);").unwrap();
    assert_eq!(db.load_map_version(10).unwrap(), initial);
    let mut previous = initial;
    for sql in [
        "UPDATE media_metadata SET gps_latitude=42 WHERE media_id=1",
        "UPDATE media_metadata SET gps_longitude=-77 WHERE media_id=1",
        "UPDATE media_metadata SET geohash='dr6' WHERE media_id=1",
        "UPDATE media_metadata SET date_taken='tomorrow' WHERE media_id=1",
        "UPDATE media SET content_hash='changed' WHERE id=1",
        "UPDATE media_metadata SET artifact_version=2 WHERE media_id=1",
        "UPDATE media_access SET deleted_at='today' WHERE media_id=1",
        "UPDATE media_access SET deleted_at=NULL WHERE media_id=1",
        "INSERT INTO media_access VALUES (5,10,NULL)",
        "DELETE FROM media_access WHERE media_id=5 AND user_id=10",
    ] {
        db.execute_batch(sql).unwrap();
        let version = db.load_map_version(10).unwrap();
        assert_ne!(previous, version, "{sql}");
        previous = version;
    }
    assert_eq!(db.load_map_version(0).unwrap(), empty);
}

#[test]
fn versioned_precision_table() {
    for (zoom, expected) in [
        10, 10, 10, 10, 10, 10, 12, 14, 16, 18, 20, 22, 24, 26, 28, 30, 32, 34, 36, 38, 40, 40,
    ]
    .into_iter()
    .enumerate()
    {
        assert_eq!(
            cluster_precision_bits_for_zoom(zoom as u8),
            expected,
            "Update MAP_CLUSTER_ALGORITHM when changing precision"
        );
    }
}
