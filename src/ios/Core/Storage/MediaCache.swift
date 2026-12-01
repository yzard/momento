import Foundation

actor MediaCache {
    private struct StoredRep: Codable {
        let file: UUID
        let size: Int
        let contentType: String?
    }
    private struct UnitRecord: Codable {
        let mediaId: Int64
        let version: String
        let incarnation: UUID
        var reps: [String: StoredRep] = [:]
        var uncacheable: Set<MediaRep> = []
    }
    private struct Entry {
        var manifest: UnitRecord
        var metadataBytes: Int
        var accessed: Date
        var writers = 0
        // Each outstanding writer reserves space for its incarnation and representation record.
        var cost: Int { manifest.reps.values.reduce(metadataBytes + writers * 64) { $0 + $1.size } }
    }
    private struct AuxEntry: Codable {
        let data: Data
        var validated: Date
        let etag: String?
        let modified: String?
    }
    private let units: URL
    private let aux: URL
    private let namespace: String
    private let login: String
    private var limit: Int
    private var index: [String: Entry] = [:]
    private let recency = NSMutableOrderedSet()
    private var auxIndex: [URL: (cost: Int, accessed: Date)] = [:]
    private let memo = NSCache<NSString, NSData>()
    private var epoch = UUID()
    private static let protection: Data.WritingOptions = [.atomic, .completeFileProtectionUntilFirstUserAuthentication]

    init(root: URL, origin: URL, login: String, limit: Int) throws {
        units = root.appending(path: "units")
        aux = root.appending(path: "aux")
        self.login = login
        namespace = SHA256Key.value(origin.absoluteString + "\n" + login)
        self.limit = limit
        memo.totalCostLimit = min(limit, 48 * 1024 * 1024)
        let fm = FileManager.default
        for directory in [units, aux] { try fm.createDirectory(at: directory, withIntermediateDirectories: true) }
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
            index[directory.lastPathComponent] = Entry(manifest: record, metadataBytes: bytes.count, accessed: date)
        }
        for (key,_) in index.sorted(by: { $0.value.accessed < $1.value.accessed }) { recency.add(key) }
        for file in try fm.contentsOfDirectory(at: aux, includingPropertiesForKeys: [.fileSizeKey,.contentModificationDateKey]) {
            let info = try file.resourceValues(forKeys: [.fileSizeKey,.contentModificationDateKey])
            auxIndex[file] = (info.fileSize ?? 0,info.contentModificationDate ?? .distantPast)
        }
    }

    func setLimit(_ value: Int) throws {
        limit = value
        memo.totalCostLimit = min(limit,48 * 1024 * 1024)
        for key in index.compactMap({ $0.value.cost > limit / 8 ? $0.key : nil }) { try evict(unitKey: key) }
        try trim()
    }
    private func touch(_ key: String) {
        recency.remove(key)
        recency.add(key)
        index[key]?.accessed = Date()
    }
    private func trim(incoming: Int = 0) throws {
        var auxiliary = auxIndex.values.reduce(0) { $0 + $1.cost }
        for (file, entry) in auxIndex.sorted(by: { $0.value.accessed < $1.value.accessed }) where auxiliary > limit / 8 {
            try FileManager.default.removeItem(at: file)
            auxIndex.removeValue(forKey: file)
            auxiliary -= entry.cost
        }
        var total = index.values.reduce(auxiliary + incoming) { $0 + $1.cost }
        while total > limit, let key = recency.firstObject as? String, let entry = index[key] {
            try evict(unitKey: key)
            total -= entry.cost
        }
    }

    func evict(unitKey: String) throws {
        let directory = units.appending(path: unitKey)
        if FileManager.default.fileExists(atPath: directory.path) { try FileManager.default.removeItem(at: directory) }
        recency.remove(unitKey)
        index.removeValue(forKey: unitKey)
    }

    func cached(_ ref: MediaAssetRef, rep: MediaRep) -> Data? {
        guard let key = ref.unitKey(namespace: namespace) else { return memo.object(forKey: ref.path as NSString) as Data? }
        guard let record = index[key]?.manifest.reps[rep.rawValue] else { return nil }
        let dir = units.appending(path: key)
        guard let data = try? Data(contentsOf: dir.appending(path: record.file.uuidString)), data.count == record.size else { return nil }
        let now = Date()
        touch(key)
        try? FileManager.default.setAttributes([.modificationDate: now], ofItemAtPath: dir.appending(path: "unit.json").path)
        return data
    }

    func begin(_ ref: MediaAssetRef, rep: MediaRep) throws -> UUID? {
        guard let version = ref.assetVersion, let key = ref.unitKey(namespace: namespace) else { return nil }
        if index[key]?.manifest.uncacheable.contains(rep) == true || (index[key]?.cost ?? 0) + 64 > limit / 8 { return nil }
        if index[key] == nil {
            index[key] = Entry(manifest: UnitRecord(mediaId: ref.mediaId, version: version, incarnation: UUID()), metadataBytes: 0, accessed: Date())
        }
        index[key]?.writers += 1
        touch(key)
        try trim()
        return index[key]?.manifest.incarnation
    }

    private func finish(_ ref: MediaAssetRef, incarnation: UUID?) {
        guard let key = ref.unitKey(namespace: namespace), var entry = index[key], entry.manifest.incarnation == incarnation else { return }
        entry.writers -= 1
        if entry.writers == 0 && entry.manifest.reps.isEmpty && entry.manifest.uncacheable.isEmpty { recency.remove(key); index.removeValue(forKey: key) }
        else { index[key] = entry }
    }

    func store(_ ref: MediaAssetRef, rep: MediaRep, data: Data, contentType: String?, incarnation: UUID?) throws {
        guard let key = ref.unitKey(namespace: namespace), var entry = index[key], entry.manifest.incarnation == incarnation,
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
        guard index[key]?.manifest.incarnation == incarnation else { return }
        try FileManager.default.createDirectory(at: directory, withIntermediateDirectories: true)
        if fits { try data.write(to: file,options: Self.protection) }
        do { try metadata.write(to: directory.appending(path: "unit.json"), options: Self.protection) }
        catch { if fits { try? FileManager.default.removeItem(at: file) }; throw error }
        if fits, let previous { try? FileManager.default.removeItem(at: directory.appending(path: previous.file.uuidString)) }
        entry.metadataBytes = metadata.count
        entry.accessed = Date()
        index[key] = entry
        try trim()
    }

    func data(ref: MediaAssetRef, rep: MediaRep, api: APIClient, priority: Int) async throws -> Data {
        try Task.checkCancellation()
        guard await api.currentSession()?.namespace == login else { throw CancellationError() }
        if let hit = cached(ref,rep: rep) {
            if priority == 5 && hit.count > 8 * 1024 * 1024 { throw ClientError.message("Preview exceeds tile allowance.") }
            return hit
        }
        let incarnation = try begin(ref,rep: rep)
        let generation = epoch
        defer { finish(ref,incarnation: incarnation) }
        return try await api.loads.load(path: ref.loadKey(rep), priority: priority) {
            try await self.fetch(ref: ref,rep: rep,api: api,priority: priority,incarnation: incarnation,generation: generation)
        }
    }

    private func fetch(ref: MediaAssetRef, rep: MediaRep, api: APIClient, priority: Int, incarnation: UUID?, generation: UUID) async throws -> Data {
        guard await api.currentSession()?.namespace == login else { throw CancellationError() }
        do {
            let (data,http) = try await api.assetResponse(path: ref.path, priority: priority, headers: [:])
            try Task.checkCancellation()
            if epoch == generation && http.statusCode == 200 {
                if ref.assetVersion == nil { memo.setObject(data as NSData, forKey: ref.path as NSString,cost: data.count) }
                else { try? store(ref,rep: rep,data: data,contentType: http.mimeType,incarnation: incarnation) }
            }
            return data
        } catch ClientError.http(let status, let message) {
            if [401,403,404,410].contains(status), let key = ref.unitKey(namespace: namespace), index[key]?.manifest.incarnation == incarnation {
                try evict(unitKey: key)
            }
            throw ClientError.http(status,message)
        }
    }

    func auxiliary(path: String, api: APIClient) async throws -> Data {
        guard await api.currentSession()?.namespace == login else { throw CancellationError() }
        let parts = path.split(separator: "/")
        let place = parts.count == 3 && parts.first == "places"
        let face = parts.count == 4 && parts.first == "faces" && ["detections","groups"].contains(String(parts[1]))
        guard (place || face) && parts.last == "thumbnail" else { throw ClientError.message("Unknown auxiliary thumbnail.") }
        let file = aux.appending(path: SHA256Key.value(path))
        let generation = epoch
        let item = (try? Data(contentsOf: file)).flatMap { try? PropertyListDecoder().decode(AuxEntry.self,from: $0) }
        if let hit = item, Date().timeIntervalSince(hit.validated) < 300 {
            auxIndex[file]?.accessed = Date()
            try? FileManager.default.setAttributes([.modificationDate:Date()],ofItemAtPath:file.path)
            return hit.data
        }
        return try await api.loads.load(path: path,priority: 2) {
            try await self.refreshAuxiliary(path: path,file: file,previous: item,generation: generation,api: api)
        }
    }

    private func refreshAuxiliary(path: String,file: URL,previous: AuxEntry?,generation: UUID,api: APIClient) async throws -> Data {
        guard await api.currentSession()?.namespace == login else { throw CancellationError() }
        var item = previous
        var headers: [String:String] = [:]
        if let etag = item?.etag { headers["If-None-Match"] = etag }
        else if let modified = item?.modified { headers["If-Modified-Since"] = modified }
        let (bytes,http) = try await api.assetResponse(path: path,priority: 2,headers: headers)
        try Task.checkCancellation()
        if http.statusCode == 304 { item?.validated = Date() }
        else { item = AuxEntry(data: bytes,validated: Date(),etag: http.value(forHTTPHeaderField: "ETag"),modified: http.value(forHTTPHeaderField: "Last-Modified")) }
        guard let item else { throw ClientError.message("Missing cached thumbnail.") }
        if epoch == generation, let encoded = try? PropertyListEncoder().encode(item), encoded.count <= limit / 8 {
            try encoded.write(to: file,options: Self.protection)
            auxIndex[file] = (encoded.count,Date())
            try trim()
        }
        return item.data
    }

    func clear() throws {
        epoch = UUID()
        memo.removeAllObjects()
        for key in Array(index.keys) { try evict(unitKey:key) }
        for file in auxIndex.keys { try FileManager.default.removeItem(at:file) }
        auxIndex.removeAll()
    }
}
