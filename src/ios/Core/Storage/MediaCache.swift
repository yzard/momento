import Foundation
import UIKit

final class DecodedImages: @unchecked Sendable {
    private let images: NSCache<NSString, UIImage>
    private let budget: Int
    private let lock = NSLock()
    private var pinnedKey: String?
    private var pinned: UIImage?

    init(budget: Int, images: NSCache<NSString, UIImage> = NSCache()) {
        self.budget = budget
        self.images = images
        images.totalCostLimit = budget
    }

    func pin(key: String?) {
        lock.withLock {
            guard key != pinnedKey else { return }
            pinnedKey = key
            pinned = key.flatMap { images.object(forKey: $0 as NSString) }
        }
    }

    func get(_ key: String) -> UIImage? {
        lock.withLock { key == pinnedKey ? pinned : images.object(forKey: key as NSString) }
    }

    private func store(_ image: UIImage?, key: String) -> UIImage? {
        guard let image, let bitmap = image.cgImage else { return image }
        let cost = bitmap.bytesPerRow * bitmap.height
        if cost <= budget {
            lock.withLock {
                images.setObject(image, forKey: key as NSString, cost: cost)
                if key == pinnedKey { pinned = image }
            }
        }
        return image
    }

    func decode(_ data: Data, key: String, fitting size: CGSize?) -> UIImage? {
        guard let original = UIImage(data: data) else { return nil }
        return store(size.flatMap { original.preparingThumbnail(of: $0) } ?? original.preparingForDisplay() ?? original, key: key)
    }

    func decodePreview(_ data: Data, key: String) -> UIImage? {
        guard let original = UIImage(data: data) else { return nil }
        let size = original.size
        let edge = max(size.width, size.height) * original.scale
        if edge > MediaCache.viewerPreviewMaxEdge {
            let ratio = MediaCache.viewerPreviewMaxEdge / max(size.width, size.height)
            let fitted = CGSize(width: max(1, (size.width * ratio).rounded()),
                                height: max(1, (size.height * ratio).rounded()))
            return store(original.preparingThumbnail(of: fitted), key: key)
        }
        return store(original.preparingForDisplay() ?? original, key: key)
    }

    func clear() {
        lock.withLock {
            pinnedKey = nil
            pinned = nil
            images.removeAllObjects()
        }
    }
}

actor MediaCache {
    private struct StoredRep: Codable {
        let file: UUID
        let size: Int
        let contentType: String?
    }
    private struct UnitRecord: Codable {
        let subject: MediaAssetRef.Subject
        var isFace: Bool { subject == .faceCrop }
        let mediaId: Int64
        let version: String
        let incarnation: UUID
        var reps: [String: StoredRep] = [:]
        var uncacheable: Set<MediaRep> = []

        init(subject: MediaAssetRef.Subject, mediaId: Int64, version: String, incarnation: UUID) {
            self.subject = subject
            self.mediaId = mediaId
            self.version = version
            self.incarnation = incarnation
        }

        init(from decoder: Decoder) throws {
            let fields = try decoder.container(keyedBy: CodingKeys.self)
            subject = try fields.decodeIfPresent(MediaAssetRef.Subject.self, forKey: .subject) ?? .media
            mediaId = try fields.decode(Int64.self, forKey: .mediaId)
            version = try fields.decode(String.self, forKey: .version)
            incarnation = try fields.decode(UUID.self, forKey: .incarnation)
            reps = try fields.decode([String: StoredRep].self, forKey: .reps)
            uncacheable = try fields.decode(Set<MediaRep>.self, forKey: .uncacheable)
        }
    }
    private struct Entry {
        var manifest: UnitRecord
        var metadataBytes: Int
        var writers = 0
        // Each outstanding writer reserves space for its incarnation and representation record.
        var cost: Int { manifest.reps.values.reduce(metadataBytes + writers * 64) { $0 + $1.size } }
    }
    private struct TileMetadata: Codable {
        let version: String
        let id: String
        let fetchedAt: Date
        let cost: Int
    }
    private struct TileFile: Codable {
        let metadata: TileMetadata
        let clusters: [MapCluster]
    }
    // Reopening the index decodes only the metadata. The first tile read loads its centers.
    private struct StoredTile: Decodable {
        let metadata: TileMetadata
        var clusters: [MapCluster]? = nil
        private enum CodingKeys: String, CodingKey { case metadata }
    }
    private let tiles: URL
    private let versionFile: URL
    private enum CacheEntry {
        case media(Entry)
        case tile(StoredTile)
        var media: Entry? { if case .media(let unit) = self { return unit }; return nil }
        var tile: StoredTile? { if case .tile(let tile) = self { return tile }; return nil }
    }
    private var tileCount = 0
    private subscript(media key: String) -> Entry? {
        get { index[key]?.media }
        set {
            if index[key]?.media?.manifest.isFace == true { faceCount -= 1 }
            if newValue?.manifest.isFace == true { faceCount += 1 }
            unitBytes += (newValue?.cost ?? 0) - (index[key]?.media?.cost ?? 0)
            index[key] = newValue.map(CacheEntry.media)
        }
    }
    private var unitBytes = 0
    private var tileBytes = 0
    private var faceCount = 0
    private var listeners: [UUID: AsyncStream<CacheUsage>.Continuation] = [:]
    private var usageTask: Task<Void,Never>?
    private(set) var currentMapVersion: String?
    private let units: URL
    private let namespace: String
    private let login: String
    private var limit: Int
    private var index: [String: CacheEntry] = [:]
    private let recency = NSMutableOrderedSet()
    private let memo = NSCache<NSString, NSData>()
    static let previewMemoryBytes = 160 * 1024 * 1024
    static let viewerPreviewMaxEdge: CGFloat = 4096
    private let decoded = DecodedImages(budget: MediaCache.previewMemoryBytes)
    private let tinies = DecodedImages(budget: 8 * 1024 * 1024)

    nonisolated func tinyInMemory(_ ref: MediaAssetRef) -> UIImage? {
        tinies.get(ref.loadKey(.tiny))
    }

    func tinyImage(_ ref: MediaAssetRef, api: APIClient, priority: Int, displayScale: CGFloat) async throws -> UIImage {
        guard await api.currentSession()?.namespace == login else { throw CancellationError() }
        if let hit = tinyInMemory(ref) { return hit }
        let generation = epoch
        let bytes: Data
        var size: CGSize?
        if let tiny = cached(ref, rep: .tiny) {
            bytes = tiny
        } else if ref.assetVersion != nil, let normal = cached(ref, rep: .thumbnail) {
            bytes = normal
            let slot = ViewerChrome.thumbnail(compact: false, selected: true)
            size = CGSize(width: slot.width * displayScale, height: slot.height * displayScale)
        } else {
            bytes = try await data(ref: ref, rep: .tiny, api: api, priority: priority)
        }
        guard generation == epoch else { throw CancellationError() }
        if let hit = tinyInMemory(ref) { return hit }
        guard let image = tinies.decode(bytes, key: ref.loadKey(.tiny), fitting: size) else {
            throw ClientError.message("This image could not be decoded.")
        }
        return image
    }
    private(set) var epoch = UUID()

    nonisolated func previewInMemory(_ ref: MediaAssetRef) -> UIImage? {
        decoded.get(ref.loadKey(.preview))
    }

    nonisolated func retainViewerPreview(_ ref: MediaAssetRef?) {
        decoded.pin(key: ref?.loadKey(.preview))
    }

    private func localPreview(_ ref: MediaAssetRef) -> UIImage? {
        if let hit = previewInMemory(ref) {
            if let key = ref.unitKey(namespace: namespace), self[media:key] != nil { touch(key) }
            return hit
        }
        guard let bytes = cached(ref, rep: .preview) else { return nil }
        return decoded.decodePreview(bytes, key: ref.loadKey(.preview))
    }

    func viewerPreview(_ ref: MediaAssetRef, api: APIClient) async throws -> UIImage {
        if let local = localPreview(ref) { return local }
        try Task.checkCancellation()
        return try await previewImage(ref, api: api, priority: 0)
    }

    func previewImage(_ ref: MediaAssetRef, api: APIClient, priority: Int) async throws -> UIImage {
        let generation = epoch
        let bytes = try await data(ref: ref, rep: .preview, api: api, priority: priority)
        guard generation == epoch else { throw CancellationError() }
        if let image = previewInMemory(ref) { return image }
        guard let image = decoded.decodePreview(bytes, key: ref.loadKey(.preview)) else {
            throw ClientError.message("This image could not be decoded.")
        }
        return image
    }

    private static let protection: Data.WritingOptions = [.atomic, .completeFileProtectionUntilFirstUserAuthentication]

    init(root: URL, origin: URL, login: String, limit: Int) throws {
        tiles = root.appending(path: "tiles")
        versionFile = root.appending(path: "map-version")
        currentMapVersion = try? String(contentsOf: versionFile,encoding: .utf8)
        units = root.appending(path: "units")
        let legacyAux = root.appending(path: "aux")
        self.login = login
        namespace = SHA256Key.value(origin.absoluteString + "\n" + login)
        self.limit = limit
        memo.totalCostLimit = min(limit, 48 * 1024 * 1024)
        let fm = FileManager.default
        for directory in [units, tiles] { try fm.createDirectory(at: directory, withIntermediateDirectories: true) }
        if fm.fileExists(atPath: legacyAux.path) { try fm.removeItem(at: legacyAux) }
        var access: [String:Date] = [:]
        for directory in try fm.contentsOfDirectory(at: units, includingPropertiesForKeys: nil) {
            let file = directory.appending(path: "unit.json")
            guard let bytes = try? Data(contentsOf: file),
                  var record = try? JSONDecoder().decode(UnitRecord.self, from: bytes) else {
                try fm.removeItem(at: directory)
                continue
            }
            record.reps = record.reps.filter { _, rep in
                let path = directory.appending(path: rep.file.uuidString)
                return (try? path.resourceValues(forKeys: [.fileSizeKey]).fileSize) == rep.size
            }
            let names = Set(record.reps.values.map { $0.file.uuidString } + ["unit.json"])
            for orphan in try fm.contentsOfDirectory(at: directory, includingPropertiesForKeys: nil) where !names.contains(orphan.lastPathComponent) {
                try fm.removeItem(at: orphan)
            }
            let date = try file.resourceValues(forKeys: [.contentModificationDateKey]).contentModificationDate ?? .distantPast
            let unit = Entry(manifest: record, metadataBytes: bytes.count)
            index[directory.lastPathComponent] = .media(unit)
            if record.isFace { faceCount += 1 }
            unitBytes += unit.cost
            access[directory.lastPathComponent] = date
        }
        for file in try fm.contentsOfDirectory(at: tiles, includingPropertiesForKeys: [.contentModificationDateKey]) {
            guard let data = try? Data(contentsOf: file),
                  let tile = try? JSONDecoder().decode(StoredTile.self, from: data),
                  tile.metadata.version == currentMapVersion else { try fm.removeItem(at: file); continue }
            let key = file.lastPathComponent
            index[key] = .tile(tile)
            tileCount += 1
            tileBytes += tile.metadata.cost
            access[key] = try file.resourceValues(forKeys: [.contentModificationDateKey]).contentModificationDate ?? .distantPast
        }
        for (key,_) in access.sorted(by: { $0.value < $1.value }) { recency.add(key) }
    }

    var usage: CacheUsage {
        CacheUsage(bytes: unitBytes + tileBytes, mediaItems: index.count - tileCount - faceCount, mapTiles: tileCount, faceCrops: faceCount, budgetBytes: limit)
    }
    func usageUpdates() -> AsyncStream<CacheUsage> {
        let id = UUID()
        let (stream, continuation) = AsyncStream<CacheUsage>.makeStream(bufferingPolicy: .bufferingNewest(1))
        listeners[id] = continuation
        continuation.yield(usage)
        continuation.onTermination = { [weak self] _ in Task { await self?.unsubscribe(id) } }
        return stream
    }
    private func unsubscribe(_ id: UUID) { listeners.removeValue(forKey: id) }
    private func publishUsage() {
        usageTask = nil
        for listener in listeners.values { listener.yield(usage) }
    }
    private func changed() {
        guard usageTask == nil, !listeners.isEmpty else { return }
        usageTask = Task {
            do { try await Task.sleep(for: .milliseconds(250)); publishUsage() } catch {}
        }
    }
    private func tileKey(_ version: String, _ id: String) -> String {
        SHA256Key.value("\(namespace)\nmap\n\(version)\n\(id)")
    }
    func deleteMapTiles(except version: String, expected: String?) throws -> String {
        if let currentMapVersion, currentMapVersion != expected { return currentMapVersion }
        try Data(version.utf8).write(to: versionFile,options: Self.protection)
        currentMapVersion = version
        for (key,entry) in index { if let tile = entry.tile, tile.metadata.version != version { try evict(unitKey:key) } }
        return version
    }
    func readMapTile(version: String, id: String, now: Date) -> [MapCluster]? {
        let key = tileKey(version,id)
        guard version == currentMapVersion, var tile = index[key]?.tile,
              version != "legacy" || now.timeIntervalSince(tile.metadata.fetchedAt) < 600 else { return nil }
        let file = tiles.appending(path:key)
        if tile.clusters == nil {
            guard let data = try? Data(contentsOf:file),
                  let payload = try? JSONDecoder().decode(TileFile.self,from:data) else {
                try? evict(unitKey:key)
                return nil
            }
            tile.clusters = payload.clusters
            index[key] = .tile(tile)
        }
        touch(key)
        try? FileManager.default.setAttributes([.modificationDate: now], ofItemAtPath: file.path)
        return tile.clusters
    }
    func putMapTile(version: String, id: String, clusters: [MapCluster], now: Date) throws {
        guard version == currentMapVersion else { return }
        let key = tileKey(version,id)
        let cost = try JSONEncoder().encode(clusters).count + 256
        let metadata = TileMetadata(version:version,id:id,fetchedAt:now,cost:cost)
        let tile = StoredTile(metadata:metadata,clusters:clusters)
        try JSONEncoder().encode(TileFile(metadata:metadata,clusters:clusters))
            .write(to:tiles.appending(path:key),options:Self.protection)
        let previous = index.updateValue(.tile(tile),forKey:key)?.tile
        if previous == nil { tileCount += 1 }
        tileBytes += tile.metadata.cost - (previous?.metadata.cost ?? 0)
        touch(key)
        try trim()
    }

    func setLimit(_ value: Int) throws {
        limit = value
        memo.totalCostLimit = min(limit,48 * 1024 * 1024)
        for key in index.compactMap({ ($0.value.media?.cost ?? 0) > limit / 8 ? $0.key : nil }) { try evict(unitKey: key) }
        try trim()
    }
    private func touch(_ key: String) {
        recency.remove(key)
        recency.add(key)
    }
    private func trim(incoming: Int = 0) throws {
        defer { changed() }
        while tileBytes > limit / 4, let key = recency.array.lazy.compactMap({ $0 as? String }).first(where: { self.index[$0]?.tile != nil }) {
            try evict(unitKey: key)
        }
        while usage.bytes + incoming > limit, let key = recency.firstObject as? String { try evict(unitKey:key) }
    }

    func evict(unitKey: String) throws {
        if let tile = index[unitKey]?.tile {
            try FileManager.default.removeItem(at: tiles.appending(path:unitKey))
            tileBytes -= tile.metadata.cost
            tileCount -= 1
            index.removeValue(forKey:unitKey)
            recency.remove(unitKey)
            changed()
            return
        }
        let directory = units.appending(path: unitKey)
        if FileManager.default.fileExists(atPath: directory.path) { try FileManager.default.removeItem(at: directory) }
        recency.remove(unitKey)
        self[media:unitKey] = nil
        changed()
    }

    func cached(_ ref: MediaAssetRef, rep: MediaRep) -> Data? {
        guard let key = ref.unitKey(namespace: namespace) else { return memo.object(forKey: ref.path as NSString) as Data? }
        guard let record = self[media:key]?.manifest.reps[rep.rawValue] else { return nil }
        let dir = units.appending(path: key)
        guard let data = try? Data(contentsOf: dir.appending(path: record.file.uuidString)), data.count == record.size else { return nil }
        let now = Date()
        touch(key)
        try? FileManager.default.setAttributes([.modificationDate: now], ofItemAtPath: dir.appending(path: "unit.json").path)
        return data
    }

    func begin(_ ref: MediaAssetRef, rep: MediaRep) throws -> UUID? {
        guard let version = ref.assetVersion, let key = ref.unitKey(namespace: namespace) else { return nil }
        if self[media:key]?.manifest.uncacheable.contains(rep) == true || (self[media:key]?.cost ?? 0) + 64 > limit / 8 { return nil }
        if self[media:key] == nil {
            self[media:key] = Entry(manifest: UnitRecord(subject: ref.subject, mediaId: ref.mediaId, version: version, incarnation: UUID()), metadataBytes: 0)
        }
        self[media:key]?.writers += 1
        touch(key)
        try trim()
        return self[media:key]?.manifest.incarnation
    }

    private func finish(_ ref: MediaAssetRef, incarnation: UUID?) {
        guard let key = ref.unitKey(namespace: namespace), var entry = self[media:key], entry.manifest.incarnation == incarnation else { return }
        changed()
        entry.writers -= 1
        if entry.writers == 0 && entry.manifest.reps.isEmpty && entry.manifest.uncacheable.isEmpty { recency.remove(key); self[media:key] = nil }
        else { self[media:key] = entry }
    }

    func store(_ ref: MediaAssetRef, rep: MediaRep, data: Data, contentType: String?, incarnation: UUID?) throws {
        guard let key = ref.unitKey(namespace: namespace), var entry = self[media:key], entry.manifest.incarnation == incarnation,
              !entry.manifest.uncacheable.contains(rep) else { return }
        let oldCost = entry.cost
        let directory = units.appending(path: key)
        let previous = entry.manifest.reps[rep.rawValue]
        let record = StoredRep(file: UUID(), size: data.count, contentType: contentType)
        entry.manifest.reps[rep.rawValue] = record
        var metadata = try JSONEncoder().encode(entry.manifest)
        entry.metadataBytes = metadata.count
        let fits = entry.cost <= limit / 8
        let file = directory.appending(path: record.file.uuidString)
        if !fits {
            entry.manifest.reps[rep.rawValue] = previous
            entry.manifest.uncacheable.insert(rep)
            metadata = try JSONEncoder().encode(entry.manifest)
        }
        entry.metadataBytes = metadata.count
        if entry.cost > limit / 8 { try evict(unitKey: key); return }
        touch(key)
        try trim(incoming: max(0,entry.cost - oldCost))
        guard self[media:key]?.manifest.incarnation == incarnation else { return }
        try FileManager.default.createDirectory(at: directory, withIntermediateDirectories: true)
        if fits { try data.write(to: file,options: Self.protection) }
        do { try metadata.write(to: directory.appending(path: "unit.json"), options: Self.protection) }
        catch { if fits { try? FileManager.default.removeItem(at: file) }; throw error }
        if fits, let previous { try? FileManager.default.removeItem(at: directory.appending(path: previous.file.uuidString)) }
        entry.metadataBytes = metadata.count
        self[media:key] = entry
        try trim()
    }

    func data(ref: MediaAssetRef, rep: MediaRep, api: APIClient, priority: Int) async throws -> Data {
        try Task.checkCancellation()
        guard await api.currentSession()?.namespace == login else { throw CancellationError() }
        if let hit = cached(ref,rep: rep) {
            if priority == 5 && hit.count > 8 * 1024 * 1024 { throw ClientError.message("Preview exceeds tile allowance.") }
            return hit
        }
        let generation = epoch
        return try await api.loads.load(path: ref.loadKey(rep), priority: priority) {
            try await self.receive(ref, rep: rep, generation: generation) {
                guard await api.currentSession()?.namespace == self.login else { throw CancellationError() }
                return try await api.assetResponse(path: ref.path, priority: priority, headers: [:])
            }
        }
    }

    func receive(_ ref: MediaAssetRef, rep: MediaRep, generation: UUID,
                 read: @Sendable () async throws -> (Data, HTTPURLResponse)) async throws -> Data {
        guard generation == epoch else { throw CancellationError() }
        let incarnation = try begin(ref, rep: rep)
        defer { finish(ref, incarnation: incarnation) }
        do {
            let (data, http) = try await read()
            if epoch == generation && http.statusCode == 200 {
                if ref.assetVersion == nil { memo.setObject(data as NSData, forKey: ref.path as NSString,cost: data.count) }
                else { try? store(ref,rep: rep,data: data,contentType: http.mimeType,incarnation: incarnation) }
            }
            try Task.checkCancellation()
            return data
        } catch ClientError.http(let status, let message) {
            if [401,403,404,410].contains(status), let key = ref.unitKey(namespace: namespace), self[media:key]?.manifest.incarnation == incarnation {
                try evict(unitKey: key)
            }
            throw ClientError.http(status,message)
        }
    }

    func releaseMemory() {
        tinies.clear()
        decoded.clear()
        memo.removeAllObjects()
    }

    func clear() throws {
        epoch = UUID()
        releaseMemory()
        for key in Array(index.keys) { try evict(unitKey:key) }
        usageTask?.cancel()
        publishUsage()
    }
}
