import Foundation
import Testing
@testable import Momento

@MainActor struct FolderUploadTests {
    #if targetEnvironment(macCatalyst)
    @Test func menuBarModeDropsInterfaceStateAndKeepsSession() {
        let model = AppModel()
        let session = APIClientTests.session()
        model.session = session
        model.trashedMedia = [17]
        model.deletedAlbums = [23]
        model.closeInterface()
        #expect(model.inMenuBar)
        #expect(model.trashedMedia.isEmpty && model.deletedAlbums.isEmpty)
        #expect(model.session?.namespace == session.namespace)
        model.openInterface()
        #expect(!model.inMenuBar)
    }

    @Test func macStatusItemIsInstalled() throws {
        let menu = try #require(FolderWatcher.shared.menu)
        #expect(menu.value(forKey: "hasVisibleItem") as? Bool == true)
    }
    #endif

    @Test func folderCountsAcknowledgedBytesBeforeVerificationAndHandlesRetries() throws {
        let url = FileManager.default.temporaryDirectory.appending(path: UUID().uuidString)
        defer { try? FileManager.default.removeItem(at: url) }
        try Data([1, 2, 3, 4]).write(to: url)
        let file = try #require(try ImportFile(url))
        var record = BackupRecord(id: "id", assetId: "id", resourceIndex: 0, filename: "a.mp4",
            mimeType: "video/mp4", modifiedAt: "", operationId: "op", state: .uploading,
            byteSize: 4, uploadedSize: 2, metadata: [:])
        var progress = FolderProgress()
        progress.reset(files: [file], fingerprints: [:], records: [:])
        progress.include(record)
        #expect(progress.fraction == 0.5 && progress.sent == 0)
        record.state = .failed
        progress.update(record)
        #expect(progress.failed == 1)
        record.state = .serverProcessing
        record.uploadedSize = 4
        progress.update(record)
        progress.update(record)
        #expect(progress.sent == 1 && progress.verified == 0 && progress.failed == 0)
        record.state = .completed
        progress.update(record)
        #expect(progress.verified == 1 && progress.fraction == 1)
        progress.reset(files: [], fingerprints: [file: record.id], records: [record.id: record])
        #expect(progress.total == 0 && progress.uploaded == 0)
    }

    @Test func hashIncludesPartialFinalBlock() async throws {
        let url = FileManager.default.temporaryDirectory.appending(path: UUID().uuidString)
        defer { try? FileManager.default.removeItem(at: url) }
        let bytes = Data(repeating: 42, count: 2 * 1024 * 1024) + Data([1, 2, 3])
        try bytes.write(to: url)
        let (digest, size) = try await SHA256Key.file(url)
        #expect(size == Int64(bytes.count))
        #expect(digest == SHA256Key.digest(bytes))
    }

    @Test func onlyStableOriginalsWithinFolderAreEligible() async throws {
        let manager = FileManager.default
        let root = manager.temporaryDirectory.appending(path: UUID().uuidString)
        defer { try? manager.removeItem(at: root) }
        let folder = root.appending(path: "watch")
        let child = folder.appending(path: "nested")
        try manager.createDirectory(at: child, withIntermediateDirectories: true)
        let original = child.appending(path: "photo.PNG")
        for url in [original, folder.appending(path: ".hidden.png"), folder.appending(path: "photo.txt"), root.appending(path: "outside.png")] {
            try Data([1, 2]).write(to: url)
        }
        try manager.createSymbolicLink(at: folder.appending(path: "link.png"), withDestinationURL: root.appending(path: "outside.png"))
        let files = try await ImportFile.scan(folder, extensions: [".png"])
        #expect(files.count == 1)
        let file = try #require(files.first)
        try Data([3, 4, 5]).write(to: original)
        await #expect(throws: ClientError.self) { try await file.stage(at: root, maximum: 10) }
        #expect(try Data(contentsOf: original) == Data([3, 4, 5]))
    }

    @Test func verifiesOriginalAndReusesHistoryAfterRenameAndRestart() async throws {
        guard let address = ProcessInfo.processInfo.environment["MOMENTO_UI_TEST_ORIGIN"],
              address.hasPrefix("http://127.0.0.1:"), let origin = URL(string: address) else { return }
        var session = APIClientTests.session()
        session.origin = origin
        session.tokens.accessToken = "fixture-access"
        let api = APIClient(transport: URLSession(configuration: .ephemeral), session: session)
        var caps = try await api.capabilities()
        let batch = caps.backup.batch
        caps.backup.batch = nil
        let manager = FileManager.default
        let root = manager.temporaryDirectory.appending(path: UUID().uuidString)
        defer { try? manager.removeItem(at: root) }
        let folder = root.appending(path: "watch")
        try manager.createDirectory(at: folder, withIntermediateDirectories: true)
        let original = folder.appending(path: "test.MOV")
        let bytes = Data(0...100)
        try bytes.write(to: original)
        let controller = try BackupController(api: api, root: root.appending(path: "records"))
        let engine = FolderUpload(controller: controller, device: "folder-test")
        _ = try await engine.scan(folder: folder, capabilities: caps)
        #expect(try await controller.store.records().isEmpty)
        _ = try await engine.scan(folder: folder, capabilities: caps)
        let record = try #require(try await controller.store.records().first)
        #expect(record.state == .completed)
        #expect(record.serverHash == SHA256Key.digest(bytes))
        let renamed = folder.appending(path: "renamed.mov")
        try manager.moveItem(at: original, to: renamed)
        let restarted = FolderUpload(controller: controller, device: "folder-test")
        for _ in 0..<2 { _ = try await restarted.scan(folder: folder, capabilities: caps) }
        #expect(try await controller.store.records().map(\.operationId) == [record.operationId])
        #expect(try Data(contentsOf: renamed) == bytes)

        let partial = folder.appending(path: "partial.mov")
        let second = Data(1...101)
        try second.write(to: partial)
        let source = try #require(try ImportFile(partial))
        var started = try await source.stage(at: controller.store.root, maximum: 1000)
        let creation: BackupUploadResponse = try await api.call("backup/upload/create",
            controller.uploadManifest(started, device: "folder-test"))
        try started.accept(creation)
        try await controller.store.save(started)
        _ = try await BackupChunkTransfer.upload(api: api, uploadId: creation.uploadId, offset: 0,
            total: started.byteSize, originalHash: SHA256Key.digest(second), bytes: second.prefix(32), cellular: true, attempts: 1)
        let resumed = FolderUpload(controller: controller, device: "folder-test")
        for _ in 0..<2 { _ = try await resumed.scan(folder: folder, capabilities: caps) }
        let completed = try #require(try await controller.store.records().first { $0.id == started.id })
        #expect(completed.uploadId == creation.uploadId)
        #expect(completed.state == .completed)
        caps.backup.batch = batch
        try Data([1, 2]).write(to: folder.appending(path: "a.png"))
        try Data([2, 3]).write(to: folder.appending(path: "b.png"))
        for _ in 0..<2 { _ = try await resumed.scan(folder: folder, capabilities: caps) }
        #expect(try await controller.store.records().filter { $0.state == .completed }.count == 4)
    }
}
