use std::collections::{HashMap, VecDeque};
use std::ops::{Deref, DerefMut};

use rusqlite::Connection;

use crate::database::operations::{MapClustersQuery, SpatialBounds};
use crate::database::queries::map::SELECT_CLUSTER_POINTS;
use crate::models::{Cluster, MapClustersResponse};

// Per pooled connection: sixteen user/level indexes, with a shared 32 MiB ceiling.
// Distance groups are sorted into latitude bands, then by longitude.
const MAX_INDEX_BYTES: usize = 32 * 1024 * 1024;
const MAX_INDEX_ENTRIES: usize = 16;
const MAX_RESPONSE_ROWS: usize = 4096;
pub(crate) const MAX_SELECTED_MEDIA: usize = 16_384;

/// Bump when the precision mapping, radius, or cluster SQL changes.
pub const MAP_CLUSTER_ALGORITHM: &str = "4";

/// Keep the existing tile precision keys. Each additional zoom level adds two bits.
pub fn cluster_precision_bits_for_zoom(zoom: u8) -> usize {
    (10 + usize::from(zoom.saturating_sub(5)) * 2).min(40)
}

pub(crate) const GEOHASH_ALPHABET: &str = "0123456789bcdefghjkmnpqrstuvwxyz";

/// Full prefixes and partial-bit cells share the existing opaque cluster ID transport.
/// Partial cells use the lowest child prefix followed by :1 through :4.
pub(crate) fn cluster_media_pattern(id: &str) -> Option<String> {
    let (prefix, partial) = match id.split_once(':') {
        Some((prefix, bits)) => (
            prefix,
            Some(match bits {
                "1" => 1,
                "2" => 2,
                "3" => 3,
                "4" => 4,
                _ => return None,
            }),
        ),
        None => (id, None),
    };
    if prefix.is_empty()
        || prefix.len() > 12
        || !prefix
            .bytes()
            .all(|byte| GEOHASH_ALPHABET.as_bytes().contains(&byte))
    {
        return None;
    }
    let Some(bits) = partial else {
        return Some(format!("{prefix}*"));
    };
    let start = GEOHASH_ALPHABET.find(prefix.chars().last()?)?;
    let width = 1 << (5 - bits);
    if start % width != 0 {
        return None;
    }
    Some(format!(
        "{}[{}]*",
        &prefix[..prefix.len() - 1],
        &GEOHASH_ALPHABET[start..start + width]
    ))
}

// Keep separate cities at camera zoom 5, then taper to a marker-sized radius.
// At zoom 12, 4 km spans about 105 logical pixels at the equator. Each
// subsequent zoom doubles the map scale, so halve the distance per step.
fn chord(precision: usize) -> f64 {
    let km = match precision {
        10..=11 => 480.0,
        12..=13 => 200.0,
        14..=15 => 80.0,
        16..=17 => 20.0,
        18..=19 => 18.0,
        20..=21 => 16.0,
        22..=23 => 14.0,
        24..=25 => 12.0,
        26..=27 => 10.0,
        28..=29 => 7.0,
        _ => 4.0 * 2.0_f64.powf((30.0 - precision as f64) / 2.0),
    };
    2.0 * (km / (2.0 * 6371.0)).sin()
}

fn point(lat: f64, lng: f64) -> [f64; 3] {
    let (sin_lat, cos_lat) = lat.to_radians().sin_cos();
    let (sin_lng, cos_lng) = lng.to_radians().sin_cos();
    [cos_lat * cos_lng, cos_lat * sin_lng, sin_lat]
}

struct Group {
    anchor: [f64; 3],
    cluster: Cluster,
    members: Vec<i64>,
}

type Bucket = [i32; 3];

// Buckets accelerate candidate lookup only. Check all adjacent buckets, including
// across the antimeridian. A fixed anchor prevents chains of points bridging cities.
fn nearest(
    buckets: &HashMap<Bucket, Vec<usize>>,
    groups: &[Group],
    bucket: Bucket,
    position: [f64; 3],
    radius: f64,
) -> Option<usize> {
    let [x, y, z] = bucket;
    let mut best = None;
    let mut limit = radius * radius;
    for a in x - 1..=x + 1 {
        for b in y - 1..=y + 1 {
            for c in z - 1..=z + 1 {
                let Some(indices) = buckets.get(&[a, b, c]) else {
                    continue;
                };
                for &index in indices {
                    let anchor = groups[index].anchor;
                    let distance = (0..3)
                        .map(|i| (position[i] - anchor[i]).powi(2))
                        .sum::<f64>();
                    if distance <= limit && (distance < limit || best.is_none_or(|old| index < old))
                    {
                        best = Some(index);
                        limit = distance;
                    }
                }
            }
        }
    }
    best
}

fn build_index(
    db: &Connection,
    user_id: i64,
    precision_bits: usize,
) -> rusqlite::Result<ClusterIndex> {
    let mut statement = db.prepare(SELECT_CLUSTER_POINTS)?;
    let mut rows = statement.query([user_id])?;
    let mut groups: Vec<Group> = Vec::new();
    let mut buckets: HashMap<Bucket, Vec<usize>> = HashMap::new();
    let radius = chord(precision_bits);
    let mut bytes = 0;
    while let Some(row) = rows.next()? {
        let id: i64 = row.get(0)?;
        let lat: f64 = row.get(1)?;
        let lng: f64 = row.get(2)?;
        let position = point(lat, lng);
        let bucket = position.map(|component| (component / radius).floor() as i32);
        bytes += 2 * std::mem::size_of::<i64>();
        if let Some(index) = nearest(&buckets, &groups, bucket, position, radius) {
            let group = &mut groups[index];
            group.members.push(id);
            let cluster = &mut group.cluster;
            cluster.count += 1;
            cluster.lat += (lat - cluster.lat) / cluster.count as f64;
            let delta = (lng - cluster.lng + 180.0).rem_euclid(360.0) - 180.0;
            cluster.lng =
                (cluster.lng + delta / cluster.count as f64 + 180.0).rem_euclid(360.0) - 180.0;
        } else {
            let cluster = Cluster {
                id: format!("r:{precision_bits}:{id}"),
                count: 1,
                lat,
                lng,
                representative_id: id,
                representative_asset_version: row.get(3)?,
            };
            bytes += 2
                * (std::mem::size_of::<Group>()
                    + cluster.id.capacity()
                    + cluster
                        .representative_asset_version
                        .as_ref()
                        .map_or(0, String::capacity)
                    + 64);
            buckets.entry(bucket).or_default().push(groups.len());
            groups.push(Group {
                anchor: position,
                cluster,
                members: vec![id],
            });
        }
        if bytes > MAX_INDEX_BYTES {
            return Err(index_error("per-user map index exceeds 32 MiB"));
        }
    }
    drop(buckets);
    groups.sort_unstable_by(|a, b| {
        latitude_band(a.cluster.lat)
            .cmp(&latitude_band(b.cluster.lat))
            .then_with(|| a.cluster.lng.total_cmp(&b.cluster.lng))
            .then_with(|| {
                a.cluster
                    .representative_id
                    .cmp(&b.cluster.representative_id)
            })
    });
    let (clusters, members) = groups
        .into_iter()
        .map(|group| (group.cluster, group.members))
        .unzip();
    Ok(ClusterIndex {
        user_id,
        precision_bits,
        clusters,
        members,
        bytes,
    })
}

pub(crate) fn distance_id(id: &str) -> Option<(usize, i64)> {
    let (bits, representative) = id.strip_prefix("r:")?.split_once(':')?;
    let precision: usize = bits.parse().ok()?;
    let media_id: i64 = representative.parse().ok()?;
    ((10..=40).contains(&precision) && media_id > 0 && id == format!("r:{precision}:{media_id}"))
        .then_some((precision, media_id))
}

struct ClusterIndex {
    user_id: i64,
    precision_bits: usize,
    clusters: Vec<Cluster>,
    members: Vec<Vec<i64>>,
    bytes: usize,
}

/// Cache lifetime is tied to one SQLite connection: data_version is connection-local.
/// Indexes never cross users, connections, or a changed database snapshot.
pub struct IndexedConnection {
    connection: Connection,
    revision: Option<(i64, i64)>,
    indexes: VecDeque<ClusterIndex>,
    versions: VecDeque<(i64, String)>,
}

fn snapshot_version(
    transaction: &Connection,
    user_id: i64,
    revision_cache: &mut Option<(i64, i64)>,
    indexes: &mut VecDeque<ClusterIndex>,
    versions: &mut VecDeque<(i64, String)>,
) -> rusqlite::Result<String> {
    use sha2::{Digest, Sha256};
    // Acquire one read snapshot for both invalidation and a possible index rebuild.
    let version =
        transaction.pragma_query_value(None, "data_version", |row| row.get::<_, i64>(0))?;
    let revision = (
        version,
        transaction.query_row(crate::database::queries::map::TOTAL_CHANGES, [], |row| {
            row.get::<_, i64>(0)
        })?,
    );
    if *revision_cache != Some(revision) {
        indexes.clear();
        versions.clear();
        *revision_cache = Some(revision);
    }

    let version = if let Some(i) = versions.iter().position(|(id, _)| *id == user_id) {
        versions.remove(i).unwrap().1
    } else {
        let mut hash = Sha256::new();
        hash.update(format!("momento-map\n{MAP_CLUSTER_ALGORITHM}\n"));
        let mut statement =
            transaction.prepare(crate::database::queries::map::SELECT_MAP_VERSION_ROWS)?;
        let mut rows = statement.query([user_id])?;
        while let Some(row) = rows.next()? {
            for i in 0..7 {
                use rusqlite::types::ValueRef::*;
                let number;
                let bytes = match row.get_ref(i)? {
                    Null => {
                        hash.update(u64::MAX.to_be_bytes());
                        continue;
                    }
                    Integer(n) => {
                        number = n.to_be_bytes();
                        &number[..]
                    }
                    Real(n) => {
                        number = n.to_bits().to_be_bytes();
                        &number[..]
                    }
                    Text(b) | Blob(b) => b,
                };
                hash.update((bytes.len() as u64).to_be_bytes());
                hash.update(bytes);
            }
        }
        format!(
            "m1-{:032x}",
            u128::from_be_bytes(hash.finalize()[..16].try_into().unwrap())
        )
    };
    if versions.len() >= 16 {
        versions.pop_front();
    }
    versions.push_back((user_id, version.clone()));
    Ok(version)
}

impl IndexedConnection {
    pub(crate) fn load_map_version(&mut self, user_id: i64) -> rusqlite::Result<String> {
        let transaction = self.connection.unchecked_transaction()?;
        let version = snapshot_version(
            &transaction,
            user_id,
            &mut self.revision,
            &mut self.indexes,
            &mut self.versions,
        )?;
        transaction.commit()?;
        Ok(version)
    }

    pub(crate) fn new(connection: Connection) -> Self {
        Self {
            connection,
            revision: None,
            versions: VecDeque::new(),
            indexes: VecDeque::new(),
        }
    }

    pub(crate) fn load_map_clusters(
        &mut self,
        request: MapClustersQuery,
    ) -> rusqlite::Result<MapClustersResponse> {
        let transaction = self.connection.unchecked_transaction()?;
        let map_version = snapshot_version(
            &transaction,
            request.user_id,
            &mut self.revision,
            &mut self.indexes,
            &mut self.versions,
        )?;
        let response = cached_index(
            &transaction,
            &mut self.indexes,
            request.user_id,
            request.precision_bits,
        )?
        .query(request.bounds, map_version);
        transaction.commit()?;
        response
    }

    pub(crate) fn selected_members(
        &mut self,
        user_id: i64,
        precision: usize,
        representatives: &std::collections::HashSet<i64>,
    ) -> rusqlite::Result<Vec<i64>> {
        let transaction = self.connection.unchecked_transaction()?;
        snapshot_version(
            &transaction,
            user_id,
            &mut self.revision,
            &mut self.indexes,
            &mut self.versions,
        )?;
        let index = cached_index(&transaction, &mut self.indexes, user_id, precision)?;
        let mut ids = Vec::new();
        for (cluster, members) in index.clusters.iter().zip(&index.members) {
            if representatives.contains(&cluster.representative_id) {
                if ids.len() + members.len() > MAX_SELECTED_MEDIA {
                    return Err(index_error("map selection exceeds 16384 rows"));
                }
                ids.extend_from_slice(members);
            }
        }
        transaction.commit()?;
        Ok(ids)
    }
}

fn cached_index<'a>(
    db: &Connection,
    indexes: &'a mut VecDeque<ClusterIndex>,
    user_id: i64,
    precision_bits: usize,
) -> rusqlite::Result<&'a ClusterIndex> {
    let index = if let Some(position) = indexes
        .iter()
        .position(|index| index.user_id == user_id && index.precision_bits == precision_bits)
    {
        indexes.remove(position).expect("existing map index")
    } else {
        build_index(db, user_id, precision_bits)?
    };
    while indexes.len() >= MAX_INDEX_ENTRIES
        || indexes.iter().map(|index| index.bytes).sum::<usize>() + index.bytes > MAX_INDEX_BYTES
    {
        indexes.pop_front();
    }
    indexes.push_back(index);
    Ok(indexes.back().expect("map index"))
}

impl ClusterIndex {
    fn query(
        &self,
        bounds: SpatialBounds,
        map_version: String,
    ) -> rusqlite::Result<MapClustersResponse> {
        let mut clusters = Vec::new();
        let mut total_count = 0;
        let longitude_ranges = if bounds.west <= bounds.east {
            vec![(bounds.west, bounds.east)]
        } else {
            vec![(bounds.west, 180.0), (-180.0, bounds.east)]
        };
        for band in latitude_band(bounds.south)..=latitude_band(bounds.north) {
            let start = self
                .clusters
                .partition_point(|cluster| latitude_band(cluster.lat) < band);
            let end = self
                .clusters
                .partition_point(|cluster| latitude_band(cluster.lat) <= band);
            let strip = &self.clusters[start..end];
            for &(west, east) in &longitude_ranges {
                let start = strip.partition_point(|cluster| cluster.lng < west);
                let end = strip.partition_point(|cluster| cluster.lng <= east);
                for cluster in &strip[start..end] {
                    if cluster.lat < bounds.south || cluster.lat > bounds.north {
                        continue;
                    }
                    if clusters.len() == MAX_RESPONSE_ROWS {
                        return Err(index_error("map viewport exceeds 4096 clusters"));
                    }
                    total_count += cluster.count;
                    clusters.push(cluster.clone());
                }
            }
        }
        Ok(MapClustersResponse {
            map_version,
            clusters,
            total_count,
        })
    }
}

fn latitude_band(latitude: f64) -> i32 {
    (latitude + 90.0) as i32
}

fn index_error(message: &str) -> rusqlite::Error {
    rusqlite::Error::ToSqlConversionFailure(Box::new(std::io::Error::other(message.to_string())))
}

impl Deref for IndexedConnection {
    type Target = Connection;
    fn deref(&self) -> &Connection {
        &self.connection
    }
}

impl DerefMut for IndexedConnection {
    fn deref_mut(&mut self) -> &mut Connection {
        &mut self.connection
    }
}

#[cfg(test)]
#[path = "../../../../tests/backend/database/map/mod.rs"]
mod tests;
