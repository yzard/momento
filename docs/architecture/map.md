# Stable per-user map clustering

`POST /api/v1/map/clusters` groups the requesting user's active geotagged media
by physical distance. Process newest capture first, breaking ties by descending
media ID. A point joins its nearest existing anchor within the radius, or starts a
group as its permanent anchor and representative. Ties prefer the newer anchor.
Camera zooms 2 and below, 3, 4, 5, 6 and 7 use radii of 480, 460, 440, 300,
180 and 120 km respectively. From zoom 8 the radius starts at 64 km and halves
per step through camera zoom 17, then stays at 125 m. This gives markers
roughly 105 logical pixels of separation between anchors at the equator at
zooms 8–17. The same distance rule applies worldwide.
Compare chords on a sphere of radius 6,371 km. Spatial buckets
only accelerate lookup. Search all 26 neighbours and the home bucket, so a grid
boundary or the date line cannot split nearby points on its own.

Markers show the mean location of members with wrapped longitude. Viewport bounds
filter completed centers, never the input members. Membership and centers stay
stable while panning. A marker disappears when its center leaves the requested bounds.

Each pooled SQLite connection lazily caches up to sixteen indexes keyed by user ID and
precision. Index construction runs in the scheduled protected SQLite reader lane.
The index sorts centers into one-degree latitude bands and orders each band by longitude.
Viewport lookup uses binary range searches on both bands and
longitudes, then applies the exact latitude bounds. Antimeridian viewports use two
longitude ranges. No client clusters the returned viewport subset again.

A single read transaction ties cache validation and rebuilding to one database
snapshot. SQLite's connection-local `data_version` detects commits on other
connections; `total_changes()` detects writes through the same connection. Any write
invalidates that connection's cached indexes on its next map query. This deliberately
includes unrelated writes, favoring immediate access correctness over selective
invalidation. No cached index crosses connections or users. Restart, connection
retirement, and least-recently-used eviction discard derived indexes; the next request
rebuilds them. No database schema change or data-directory reset is required.

Index storage is capped at 32 MiB per pooled connection, including conservative
allocation overhead. The existing 4,096-row viewport response bound remains; the
global index is not subject to that response-row limit. Opening a distance group
allows up to 16,384 media items and 16 MiB of output. Exceeding an index or response
bound returns an explicit error, never a silently incomplete cluster set. Initial
construction can scan the user's complete geotagged library; cache hits avoid that
scan. Frequent database writes may cause rebuilding on subsequent requests.

`POST /api/v1/map/media` accepts opaque group IDs in the existing `geohashPrefixes`
field. IDs of the form `r:<precision>:<representative>` resolve through the user's
index at one precision. The SQL read rechecks active access and returns the whole
group regardless of the viewport. Old cached geohash IDs remain readable during
the upgrade. Without IDs this remains a viewport query. Response limits still apply.

## Map version and client tile cache

An authenticated POST to `/api/v1/map/version` accepts `{}` and returns `{ "mapVersion": "m1-…" }`.
The clusters response includes the version of its own SQLite read snapshot.
The digest covers each visible geotagged media ID in ascending order.
It includes the geohash, coordinates, effective capture time, content hash, and artifact version.
The server hashes length-prefixed fields with SHA-256 and encodes coordinates from their floating-point bits.
The domain prefix is `momento-map\n{MAP_CLUSTER_ALGORITHM}\n`.
The result starts with `m1-` followed by the first 16 digest bytes in hexadecimal.
Change `MAP_CLUSTER_ALGORITHM` when the precision mapping, radius, or cluster SQL changes.
Each connection caches up to sixteen user versions under the same revision as its cluster indexes.
An unrelated write can trigger a scan and still produce the same version.

Web, Android, iOS and Mac request cluster zoom `min(20, cameraZoom + 3)` before
looking up tiles. At camera zoom 5 this selects a 300 km radius at precision 16.
The camera and saved viewport keep their actual zoom. Both cache keys and API requests
use the same cluster zoom. Tile boundaries partition the resulting centers only.
They render available tiles first, request missing tiles after a 250 ms camera delay, and filter completed centers to the viewport.
A version change replaces the tiles for that login. Older servers use a ten-minute lifetime for each tile.
Map tiles share recency and storage space with media units. Markers read the representative's tiny or normal thumbnail from its unit.

Native maps and the mobile web layout omit zoom buttons. Pinch zoom and Locate me remain available.
Desktop web also offers zoom buttons.

## Device location

Opening the map requests one location fix. The map can use a fix from the last two minutes.
The request times out after ten seconds. Clusters render while the request runs.
A distinct blue marker and accuracy area show the device position. The marker opens no media.

A successful fix centers the map once at zoom 12 or closer. A prior pan or zoom keeps the user's viewport.
The locate button requests another fix. If permission or a fix is unavailable, the current viewport stays visible.
Web geolocation requires a secure context and same-origin geolocation permission.
The clients keep the device fix locally. Cluster queries continue to use the visible map bounds.

## Apple map coordinates

Media GPS, tile keys, cluster centers and membership use WGS84 throughout the API
and caches. The Apple client projects the displayed mainland China and Hong Kong markers to
GCJ-02 for the Amap basemap. It expands the GPS query to include the original
centers even when the displacement exceeds a street-level viewport. A saved
camera is already in map coordinates. Macau, Taiwan and other regions outside
the projected area retain their original coordinates.

The offline mask in `src/ios/Resources/MainlandBoundary.json` uses the CHN
exterior rings of [Natural Earth 1:10m Admin 0 Countries](https://github.com/nvkelso/natural-earth-vector/blob/master/geojson/ne_10m_admin_0_countries.geojson)
(public domain). Each ring is a flat list of alternating longitude and latitude
rounded to five decimal places. The mask approximates coastlines and borders.
Hong Kong also uses a bounding box covering the harbour, islands and reclaimed airport land.
After a cold cache read Apple clients remove the previous zoom’s markers, even if the
network request fails. A timed-out viewport fetch retries missing tiles once.
