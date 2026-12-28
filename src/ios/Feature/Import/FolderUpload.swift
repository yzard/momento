import Foundation
import Observation
import UniformTypeIdentifiers

struct ImportFile: Hashable, Sendable {
    let url: URL
    let size: Int64
    let modified: Date
    let inode: UInt64

    init?(_ url: URL) throws {
        let attributes = try FileManager.default.attributesOfItem(atPath: url.path)
        guard attributes[.type] as? FileAttributeType == .typeRegular,
              let bytes = attributes[.size] as? NSNumber, bytes.int64Value > 0,
              let date = attributes[.modificationDate] as? Date,
              let number = attributes[.systemFileNumber] as? NSNumber else { return nil }
        self.url = url
        size = bytes.int64Value
        modified = date
        inode = number.uint64Value
    }

    @concurrent static func scan(_ folder: URL, extensions: Set<String>) async throws -> Set<ImportFile> {
        let root = folder.resolvingSymlinksInPath().path
        let prefix = root.hasSuffix("/") ? root : root + "/"
        var failure: Error?
        guard let files = FileManager.default.enumerator(at: folder, includingPropertiesForKeys: nil,
            options: [.skipsHiddenFiles, .skipsPackageDescendants], errorHandler: { _, error in
                failure = error
                return false
            }) else { throw CocoaError(.fileReadNoPermission) }
        var result = Set<ImportFile>()
        while let url = files.nextObject() as? URL {
            try Task.checkCancellation()
            guard extensions.contains("." + url.pathExtension.lowercased()),
                  url.resolvingSymlinksInPath().path.hasPrefix(prefix),
                  let file = try ImportFile(url) else { continue }
            result.insert(file)
        }
        if let failure { throw failure }
        return result
    }

    @concurrent func stage(at root: URL, maximum: Int64) async throws -> BackupRecord {
        guard size <= maximum else { throw ClientError.message("File exceeds the server upload limit.") }
        let operation = UUID().uuidString
        let copy = root.appending(path: operation + ".original")
        do {
            guard try ImportFile(url) == self else { throw ClientError.message("File is still changing.") }
            try FileManager.default.copyItem(at: url, to: copy)
            guard try ImportFile(copy) != nil, try ImportFile(url) == self else {
                throw ClientError.message("File changed during copy.")
            }
            let (hash, bytes) = try await SHA256Key.file(copy)
            guard bytes == size else { throw ClientError.message("Incomplete copy.") }
            return BackupRecord(id: hash, assetId: hash, resourceIndex: 0, filename: url.lastPathComponent,
                mimeType: UTType(filenameExtension: url.pathExtension)?.preferredMIMEType ?? "application/octet-stream",
                modifiedAt: modified.ISO8601Format(), operationId: operation, state: .queued,
                byteSize: size, uploadedSize: 0, contentHash: hash, metadata: [:])
        } catch {
            try? FileManager.default.removeItem(at: copy)
            throw error
        }
    }
}

@MainActor @Observable final class FolderUpload {
    let controller: BackupController
    let device: String
    private(set) var progress = FolderProgress()
    @ObservationIgnored private var scans = 0
    var hasScannedTwice: Bool { scans >= 2 }
    @ObservationIgnored private var previous = Set<ImportFile>()
    @ObservationIgnored private var fingerprints: [ImportFile: String] = [:]
    @ObservationIgnored private var finished = Set<ImportFile>()
    @ObservationIgnored private var known: [String: BackupRecord] = [:]
    @ObservationIgnored private var loaded = false

    init(controller: BackupController, device: String) {
        self.controller = controller
        self.device = device
        controller.onTransfer = { [weak self] record in self?.progress.update(record) }
    }

    func scan(folder: URL, capabilities: Capabilities) async throws -> String {
        controller.records = []
        controller.running = true
        controller.status = "Scanning…"
        defer { controller.running = false }
        let limits = capabilities.backup
        guard limits.enabled, limits.protocolVersion == 2, limits.maxChunkBytes > 0 else {
            throw ClientError.message("Server backup is unavailable.")
        }
        let files = try await ImportFile.scan(folder, extensions: Set(capabilities.supportedMediaExtensions))
        let stable = files.intersection(previous).subtracting(finished)
        scans += 1
        previous = files
        finished.formIntersection(files)
        if !loaded {
            for record in try await controller.store.records() { known[record.id] = record }
            loaded = true
        }
        fingerprints = fingerprints.filter { files.contains($0.key) }
        progress.reset(files: files, fingerprints: fingerprints, records: known)
        if !stable.isEmpty { controller.status = "Checking originals…" }
        var errors: [String] = []
        var group: [BackupRecord] = []
        let batch = limits.batch.flatMap {
            $0.version == 1 && $0.maxItems > 0 && $0.maxBytes > 0 && $0.maxManifestBytes > 0 ? $0 : nil
        }
        func flush() async throws {
            guard !group.isEmpty, let batch else { return }
            controller.records = group
            defer {
                for record in controller.records { known[record.id] = record }
                group.removeAll()
            }
            try await controller.flushBatch(group, device: device, capabilities: limits, limits: batch)
        }
        var registered = false
        for file in stable.sorted(by: { $0.url.path < $1.url.path }) {
            try Task.checkCancellation()
            do {
                if fingerprints[file] == nil { controller.status = "Checking " + file.url.lastPathComponent }
                var record = try await prepare(file, maximum: limits.maxUploadBytes)
                if group.contains(where: { $0.id == record.id }) { continue }
                try Task.checkCancellation()
                if record.state != .completed {
                    if !registered {
                        let response: BackupDeviceRegisterResponse = try await controller.api.call("backup/device/register",
                            BackupDeviceRegisterRequest(deviceId: device, deviceName: "Momento Folder"))
                        guard response.registered else { throw ClientError.message("Device registration failed.") }
                        registered = true
                    }
                    if let batch, record.uploadId == nil, record.byteSize <= batch.maxBytes {
                        if !backupBatchCanAppend(sizes: group.map(\.byteSize), next: record.byteSize, limits: batch) {
                            try await flush()
                        }
                        let manifests = try (group + [record]).map { try controller.uploadManifest($0, device: device) }
                        if try JSONEncoder().encode(BackupBatchPrepareRequest(uploads: manifests)).count <= batch.maxManifestBytes {
                            group.append(record)
                            continue
                        }
                    }
                    try await flush()
                    controller.status = "Uploading " + record.filename
                    defer { known[record.id] = record }
                    try await controller.transfer(&record, device: device, capabilities: limits, preparedOriginal: true)
                }
                if record.state == .completed { finished.insert(file) }
                if record.state == .terminalFailed { throw ClientError.message(record.error ?? "Upload failed.") }
            } catch is CancellationError { throw CancellationError() }
            catch {
                if case ClientError.http(401, _) = error { throw error }
                if error is URLError { throw error }
                errors.append(file.url.lastPathComponent + " — " + error.localizedDescription)
            }
        }
        try await flush()
        for file in stable {
            if let hash = fingerprints[file], known[hash]?.state == .completed { finished.insert(file) }
        }
        if let failure = controller.records.first(where: { $0.state == .failed || $0.state == .terminalFailed }) {
            return backupUploadFailure(filename: failure.filename, reason: failure.error ?? "Upload failed")
        }
        if let first = errors.first { return "\(errors.count) failed · " + first }
        if finished.count == files.count { return "Watching for changes" }
        return stable.isEmpty ? "Waiting for stable files…" : "Waiting for verification…"
    }

    private func prepare(_ file: ImportFile, maximum: Int64) async throws -> BackupRecord {
        if let hash = fingerprints[file], let existing = known[hash] { return existing }
        let record = try await file.stage(at: controller.store.root, maximum: maximum)
        if let existing = known[record.id] {
            let destination = await controller.store.snapshot(existing)
            if existing.state.active && !FileManager.default.fileExists(atPath: destination.path) {
                try FileManager.default.moveItem(at: await controller.store.snapshot(record), to: destination)
            } else {
                try await controller.store.removeSnapshot(record)
            }
        } else {
            try await controller.store.save(record)
            known[record.id] = record
        }
        fingerprints[file] = record.id
        let prepared = known[record.id] ?? record
        progress.include(prepared)
        return prepared
    }
}
