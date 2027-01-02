import Foundation

@MainActor final class MapTileStore {
    private typealias Rows = [MapTileID:[MapCluster]]
    private struct BoxResult: Sendable { let version: String; let rows: Rows }
    var onVersionChange: (() -> Void)?
    private let cache: MediaCache
    private let api: APIClient
    private let online: () -> Bool
    private var pending: [String: Task<BoxResult,Error>] = [:]
    private var lastCheck = Date.distantPast
    private var legacy = false
    private var generation = UUID()
    init(cache: MediaCache, api: APIClient, online: @escaping () -> Bool) {
        self.cache = cache
        self.api = api
        self.online = online
    }
    func close() {
        generation = UUID()
        onVersionChange = nil
        for task in pending.values { task.cancel() }
        pending.removeAll()
    }
    func check(throttled: Bool) async throws -> Bool {
        guard online(), !legacy, !throttled || Date().timeIntervalSince(lastCheck) >= 60 else { return false }
        lastCheck = Date()
        let token = generation
        let expected = await cache.currentMapVersion
        let next: String
        do {
            let response: MapVersionResponse = try await api.call("map/version",EmptyRequest())
            next = response.mapVersion
        } catch ClientError.http(404, _) { next = "legacy"; legacy = true }
        try Task.checkCancellation()
        guard token == generation, next != expected else { return false }
        return try await cache.deleteMapTiles(except:next,expected:expected) != expected
    }
    func load(_ bounds: BoundingBox, zoom: Int, afterCacheRead: () -> Void, show: ([MapCluster]) -> Void) async throws {
        let visible = MapTileGrid.visible(bounds, zoom: zoom)
        do {
            try await loadTiles(visible, bounds: bounds, zoom: zoom, afterCacheRead: afterCacheRead, show: show)
        } catch let error as URLError where error.code == .timedOut {
            // Retry only gaps still missing from the current viewport.
            try await Task.sleep(for: .milliseconds(350))
            try await loadTiles(visible, bounds: bounds, zoom: zoom, afterCacheRead: afterCacheRead, show: show)
        }
    }

    private func loadTiles(_ visible: Set<MapTileID>, bounds: BoundingBox, zoom: Int,
                           afterCacheRead: () -> Void, show: ([MapCluster]) -> Void) async throws {
        while true {
            try Task.checkCancellation()
            let expected = await cache.currentMapVersion
            var rows: Rows = [:]
            if let expected {
                for t in visible { rows[t] = await cache.readMapTile(version:expected,id:t.id,now:Date()) }
            }
            func result() -> [MapCluster] {
                var ids = Set<String>()
                return rows.values.flatMap { $0 }.filter { MapTileGrid.inside(bounds,$0) && ids.insert($0.id).inserted }
            }
            try Task.checkCancellation()
            // A cold zoom must retire the previous zoom's clickable markers even if the fetch fails.
            show(result())
            afterCacheRead()
            let gaps = visible.subtracting(rows.keys)
            guard !gaps.isEmpty, online() else { return }
            func key(_ t: MapTileID) -> String { t.id }
            let token = generation
            for box in MapTileGrid.boxes(gaps.filter { pending[key($0)] == nil }) {
                let keys = box.map(key)
                let task = Task { () throws -> BoxResult in
                    defer { if token == generation { for k in keys { pending.removeValue(forKey:k) } } }
                    let response: MapClustersResponse = try await api.call("map/clusters",MapClustersRequest(bounds:MapTileGrid.bounds(box),zoom:zoom))
                    try Task.checkCancellation()
                    let next = response.mapVersion ?? "legacy"
                    let previous = await cache.currentMapVersion
                    if previous != next {
                        guard try await cache.deleteMapTiles(except:next,expected:expected) == next else { return BoxResult(version:next,rows:[:]) }
                    }
                    let split = MapTileGrid.split(box,response.clusters)
                    for (t,clusters) in split {
                        try Task.checkCancellation()
                        try await cache.putMapTile(version:next,id:t.id,clusters:clusters,now:Date())
                    }
                    if previous != nil && previous != next { onVersionChange?() }
                    return BoxResult(version:next,rows:split)
                }
                for k in keys { pending[k] = task }
            }
            var assembled = expected
            // Each box owns one task even when several visible tiles wait on it.
            let tasks = Set(gaps.compactMap { pending[key($0)] })
            try await withThrowingTaskGroup(of:BoxResult.self) { group in
                for task in tasks { group.addTask { try await task.value } }
                for try await box in group {
                    try Task.checkCancellation()
                    let current = await cache.currentMapVersion
                    try Task.checkCancellation()
                    guard box.version == current else { continue }
                    if assembled != current { rows.removeAll(); assembled = current }
                    for (t,c) in box.rows where visible.contains(t) { rows[t] = c }
                    if !rows.isEmpty { show(result()) }
                }
            }
            let current = await cache.currentMapVersion
            if rows.count == visible.count && assembled == current { return }
        }
    }
}
