import Foundation
import Synchronization
import Testing
@testable import Momento

final class StubProtocol: URLProtocol, @unchecked Sendable {
    struct State {
        var requests: [URLRequest] = []
        var replies: [(Int, Data)] = []
        var headers: [String: String] = [:]
    }
    static let state = Mutex(State())
    override class func canInit(with request: URLRequest) -> Bool { true }
    override class func canonicalRequest(for request: URLRequest) -> URLRequest { request }
    override func startLoading() {
        let reply = Self.state.withLock { state in
            state.requests.append(request)
            return state.replies.isEmpty ? (500, Data()) : state.replies.removeFirst()
        }
        var headers = Self.state.withLock { $0.headers }
        if headers["Content-Type"] == nil { headers["Content-Type"] = "application/json" }
        let response = HTTPURLResponse(url: request.url!, statusCode: reply.0, httpVersion: nil, headerFields: headers)!
        client?.urlProtocol(self, didReceive: response, cacheStoragePolicy: .notAllowed)
        client?.urlProtocol(self, didLoad: reply.1)
        client?.urlProtocolDidFinishLoading(self)
    }
    override func stopLoading() {}
}

@Suite(.serialized) struct APIClientTests {
    static func session() -> SavedSession {
        SavedSession(origin: URL(string: "https://example.invalid")!, tokens: TokenPair(accessToken: "old", refreshToken: "refresh", tokenType: "bearer"),
            user: User(id: 7, username: "test", email: "test@example.invalid", role: "user", isReserved: false, mustChangePassword: false, isActive: true, createdAt: "2026-01-01"), namespace: "test-account")
    }
    private func client(_ replies: [(Int, String)]) -> APIClient {
        StubProtocol.state.withLock { $0 = StubProtocol.State(replies: replies.map { ($0.0, Data($0.1.utf8)) }) }
        let config = URLSessionConfiguration.ephemeral; config.protocolClasses = [StubProtocol.self]
        return APIClient(transport: URLSession(configuration: config), session: Self.session())
    }

    @Test(arguments: ["https://host/path", "https://user:password@host", "https://host?q=1", "https://host/#fragment", "ftp://host", "http://host"])
    func rejectsInvalidReleaseOrigins(_ value: String) {
        #expect(throws: (any Error).self) { try APIClient.origin(value, allowHTTP: false) }
    }
    @Test func acceptsLocalDebugOrigin() throws {
        #expect(try APIClient.origin(" http://192.168.1.2:8080/ ", allowHTTP: true).port == 8080)
    }
    @Test func normalizesServerIdentityForBackupIsolation() throws {
        #expect(try APIClient.origin("https://EXAMPLE.com:443/", allowHTTP: false) == APIClient.origin("https://example.com", allowHTTP: false))
    }
    @Test func sendsBearerAndTypedJSON() async throws {
        let api = client([(200, "{\"message\":\"ok\"}")])
        let result: MessageResponse = try await api.call("media/delete", MediaIdsRequest(mediaIds: [2, 3]))
        #expect(result.message == "ok")
        let request = try #require(StubProtocol.state.withLock { $0.requests.first })
        #expect(request.httpMethod == "POST")
        #expect(request.url?.path == "/api/v1/media/delete")
        #expect(request.value(forHTTPHeaderField: "Authorization") == "Bearer old")
        #expect(request.value(forHTTPHeaderField: "Content-Type") == "application/json")
    }
    #if targetEnvironment(macCatalyst)
    @Test func neverUsesCredentialsFromAnotherLogin() async throws {
        let api = client([(401, "{}"), (401, "{}")])
        var different = Self.session()
        different.namespace = "other-login"
        different.tokens.accessToken = "another"
        different.tokens.refreshToken = "another-refresh"
        let vault = SessionVault()
        try vault.write(different)
        defer { try? vault.clear() }
        do {
            let _: MessageResponse = try await api.call("backup/upload/batch/prepare", EmptyRequest())
            Issue.record("Expected an authentication error")
        } catch ClientError.http(401, _) {}
        let requests = StubProtocol.state.withLock { $0.requests }
        #expect(requests.map { $0.url?.lastPathComponent } == ["prepare", "refresh"])
        #expect(try vault.read()?.namespace == different.namespace)
    }

    @Test func staleInstanceRecoversOnlyMatchingRotatedSession() async throws {
        let api = client([(401, "{}"), (200, #"{"message":"ok"}"#)])
        var newer = Self.session()
        newer.tokens.accessToken = "other-instance"
        newer.tokens.refreshToken = "rotated"
        let vault = SessionVault()
        try vault.write(newer)
        defer { try? vault.clear() }
        let _: MessageResponse = try await api.call("backup/upload/batch/prepare", EmptyRequest())
        let requests = StubProtocol.state.withLock { $0.requests }
        #expect(requests.map { $0.url?.lastPathComponent } == ["prepare", "prepare"])
        #expect(requests.last?.value(forHTTPHeaderField: "Authorization") == "Bearer other-instance")
    }
    #endif

    @MainActor @Test func batchAuthenticationFailureKeepsOriginalsQueued() async throws {
        let api = client([(401, "{}"), (401, "{}")])
        let root = FileManager.default.temporaryDirectory.appending(path: UUID().uuidString)
        defer { try? FileManager.default.removeItem(at: root) }
        let controller = try BackupController(api: api, root: root)
        let batch = BackupBatchCapabilities(version: 1, maxBytes: 50000000, maxItems: 256, maxManifestBytes: 1048576)
        let caps = BackupCapabilities(enabled: true, protocolVersion: 2, maxUploadBytes: 50000000,
                                      maxChunkBytes: 8388608, sessionExpiryHours: 24, batch: batch)
        let group = ["016.jpg", "017.jpg", "019.jpg", "031.mp4"].map { name in
            BackupRecord(id: name, assetId: name, resourceIndex: 0, filename: name, mimeType: "application/octet-stream",
                         modifiedAt: "", operationId: UUID().uuidString, state: .queued, byteSize: 4,
                         uploadedSize: 0, contentHash: SHA256Key.value(name), metadata: [:])
        }
        for record in group { try await controller.store.save(record) }
        controller.records = group
        do {
            try await controller.flushBatch(group, device: "fixture", capabilities: caps, limits: batch)
            Issue.record("Expected an authentication error")
        } catch ClientError.http(401, _) {}
        let saved = try await controller.store.records()
        #expect(saved.count == 4 && saved.allSatisfy { $0.state == .queued && $0.error == nil })
    }

    @Test func refreshesAndReplaysOnlyOnce() async throws {
        let api = client([(401, "{\"detail\":\"expired\"}"), (200, "{\"accessToken\":\"new\",\"refreshToken\":\"rotated\",\"tokenType\":\"bearer\"}"), (200, "{\"message\":\"ok\"}")])
        let _: MessageResponse = try await api.call("user/get", EmptyRequest())
        let requests = StubProtocol.state.withLock { $0.requests }
        #expect(requests.count == 3)
        #expect(requests[1].url?.path == "/api/v1/user/refresh")
        #expect(requests[1].value(forHTTPHeaderField: "Authorization") == nil)
        #expect(requests[2].value(forHTTPHeaderField: "Authorization") == "Bearer new")
        try await api.forgetSession()
    }
    @Test func testPreviewNotReadyMapsToPreviewPending() async throws {
        let api = client([(409, #"{"code":"preview_not_ready"}"#)])
        StubProtocol.state.withLock { $0.headers["Retry-After"] = "2" }
        do {
            _ = try await api.asset(path: "media/7/preview", priority: 0)
            Issue.record("Expected a pending preview")
        } catch APIClient.AssetWait.previewPending(let delay) {
            #expect(delay == 2)
        }
    }

    @Test func testTilePreviewNotReadyIsTerminal() async throws {
        let api = client([(409, #"{"code":"preview_not_ready"}"#)])
        do {
            _ = try await api.asset(path: "media/7/preview", priority: 5)
            Issue.record("Expected a terminal tile error")
        } catch ClientError.message(let message) {
            #expect(message == "Preview is pending.")
        }
    }

    @Test func assetHintsRequireServerSupportAndRotateWithLogin() async throws {
        let api = client([(200, "a"), (200, "b"), (200, "c")])
        _ = try await api.asset(path: "media/7/thumbnail", priority: 2)
        await api.loads.configure(true)
        _ = try await api.asset(path: "media/7/preview", priority: 0)
        await api.loads.rotateIdentity()
        _ = try await api.asset(path: "media/8/thumbnail", priority: 1)
        let requests = StubProtocol.state.withLock { $0.requests }
        #expect(requests[0].value(forHTTPHeaderField: "Momento-Load-Session") == nil)
        let session = try #require(requests[1].value(forHTTPHeaderField: "Momento-Load-Session"))
        #expect(UUID(uuidString: session) != nil)
        #expect(requests[1].value(forHTTPHeaderField: "Momento-Load-Generation") == "1")
        #expect(requests[2].value(forHTTPHeaderField: "Momento-Load-Session") != session)
    }

    @Test func exposesServerDetail() async {
        let api = client([(403, "{\"detail\":\"Administrator required\"}")])
        do { let _: MessageResponse = try await api.call("ai/start", EmptyRequest()); Issue.record("Expected rejection") }
        catch { #expect(error.localizedDescription == "Administrator required") }
    }
    @Test func chunkUsesByteRangeHashAndMobilePolicy() async throws {
        let api = client([(200, "{}")])
        let _: Data = try await api.bytes(path: "backup/upload/chunk/id", method: "PUT", body: Data([1, 2]), contentType: "application/octet-stream",
            headers: ["Content-Range": "bytes 4-5/10", "X-Content-SHA256": "abc"], cellular: false)
        let request = try #require(StubProtocol.state.withLock { $0.requests.first })
        #expect(request.httpMethod == "PUT")
        #expect(request.value(forHTTPHeaderField: "Content-Range") == "bytes 4-5/10")
        #expect(request.value(forHTTPHeaderField: "X-Content-SHA256") == "abc")
        #expect(!request.allowsCellularAccess)
    }

    @Test func lostChunkAcknowledgementReconcilesWithoutResending() async throws {
        let response = "{\"uploadId\":\"u\",\"status\":\"uploading\",\"uploadedSize\":4,\"expectedSize\":8,\"contentHash\":\"original\"}"
        let api = client([(503, "{\"detail\":\"response lost\"}"), (200, response)])
        let result = try await BackupChunkTransfer.upload(api: api, uploadId: "u", offset: 0, total: 8, originalHash: "original", bytes: Data([1,2,3,4]), cellular: false, attempts: 2)
        #expect(result.uploadedSize == 4)
        #expect(StubProtocol.state.withLock { $0.requests.map(\.httpMethod) } == ["PUT", "POST"])
    }
    @Test func reconciliationRejectsWrongOriginal() async {
        let response = "{\"uploadId\":\"u\",\"status\":\"uploading\",\"uploadedSize\":4,\"expectedSize\":8,\"contentHash\":\"different\"}"
        let api = client([(503, "{\"detail\":\"lost\"}"), (200, response)])
        await #expect(throws: (any Error).self) {
            try await BackupChunkTransfer.upload(api: api, uploadId: "u", offset: 0, total: 8, originalHash: "original", bytes: Data([1,2,3,4]), cellular: false, attempts: 2)
        }
        #expect(StubProtocol.state.withLock { $0.requests.count } == 2)
    }
    @Test func authenticatedVideoRangesPreserveBounds() async throws {
        let api = client([(206, "abcd")])
        StubProtocol.state.withLock { $0.headers = ["Content-Range": "bytes 4-7/16", "Content-Type": "video/mp4"] }
        let range = try await api.mediaRange(path: "media/1/original", offset: 4, length: 4)
        #expect(range.total == 16)
        #expect(range.data == Data("abcd".utf8))
        #expect(range.mimeType == "video/mp4")
        #expect(StubProtocol.state.withLock { $0.requests.first?.value(forHTTPHeaderField: "Range") } == "bytes=4-7")
    }
    @Test func refusesUnboundedOrMismatchedVideoResponse() async {
        let api = client([(200, "full-file")])
        await #expect(throws: (any Error).self) { try await api.mediaRange(path: "media/1/original", offset: 0, length: 4) }
    }
}
