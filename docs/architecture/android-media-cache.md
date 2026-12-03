# Android media cache

Settings → Media cache offers 256 MiB, 512 MiB, 1 GiB, and 2 GiB. The default is 512 MiB.
The limit covers media units, map tiles, face crops, auxiliary entries, and reservations for active writes.

## Media units

A unit holds the normal thumbnail, tiny thumbnail, and image or video preview for one media ID and asset version.
The key includes the server origin and a random login namespace. Token refresh preserves the namespace. Each login creates a new namespace.
The API supplies the opaque version in media listings, map representatives, album covers, and trash.
Trash and library URLs read and fill the same unit. A new version causes a miss. Items without a version use session memory only.

The client checks decoded bitmaps and local files before it enters the progressive load queue.
A hit sends zero network requests. It needs no validator, load header, or load-session call.
A miss uses the normal priority, retry, and cancellation rules. Its first load header opens the session.
Navigation cancels obsolete work locally and sends a begin request only for an open session.

The cache interceptor runs before load headers and authentication. It consumes the local `Momento-Cache-Unit` header.
Coil reads local image files with its disk and memory caches disabled.
Media3 can read a cached video preview as a complete response or a byte range. Unknown-length probes keep their range on a miss.
The server can return a complete video in a single range. A partial range only feeds playback.
An access denial or missing media response from a miss evicts its unit.

## Disk ownership

The first open removes the old `media-cache-v1` directory. The new cache stores unit manifests and immutable representation files under `media-cache-v2/units`.
The cache publishes a manifest after a complete transfer. Startup discards incomplete files and checks representation lengths.
A partial unit can serve every representation it already holds.

A read or write of any representation refreshes the whole unit. Each unit can use up to one eighth of the selected limit.
Eviction removes all its files and reservations and invalidates its writers. A late completion still supplies the viewer with bytes.
Shrinking the limit trims the least recently used entries. Large previews can stream when they exceed the unit cap.
Grid preview upgrades retain their 8 MiB limit and their session download allowance of one quarter of the budget.

## Face crops

A crop key hashes the namespace, the literal `face`, the detection ID, and its crop version, separated by newlines.
Its manifest records `subject=faceCrop`. Older manifests describe media units.
Group avatars use the representative detection. Place covers use the selected media thumbnail.
A local hit skips the queue and the network. The first open clears old auxiliary images and snapshots and writes the `aux-images-v1` marker.

## Auxiliary entries

The auxiliary pool under `media-cache-v2/aux` holds offline JSON snapshots.
Its cap is one eighth of the budget. It evicts its own least-recently-used entries when it exceeds that cap.
Media units, face crops, and map tiles share the remaining space.

The auxiliary pool keeps offline snapshots for map/media.
Other browsing snapshots use the complete request body as part of their key and prefer the server while online.
Offline browsing can use previously fetched listings and their cached versions.
Originals, APKs, uploads, authentication, and mutations bypass persistent media storage.

The [client media cache design](../client_media_cache_design.md) describes the shared key, budgets, and client-specific playback behavior.


## Map tiles and live usage

Map clusters use versioned tile files in `media-cache-v2/tiles`. The first open removes the old auxiliary cluster snapshots.
Tiles, face crops, and media units share one recency list. When tiles exceed one quarter of the total budget, the cache evicts the oldest tiles first.
Each tile costs its serialized cluster bytes plus 256 bytes. Marker thumbnails use the existing media units.
Settings shows the accounted bytes, the selected limit, and `N media · M map tiles · K faces`. It omits the face count when zero.
A cache clear updates the displayed usage immediately.

The viewer centers the largest frame that fits the available space and preserves the upright preview’s aspect ratio.
Zoom and pan apply to the fitted image. The viewer displays a decoded preview immediately.
During loading, a centered indicator appears on black. Only the filmstrip uses thumbnails in the photo viewer.
The decoded preview cache holds 160 MiB and pins the focused photo. The long edge is at most 4096 pixels.
