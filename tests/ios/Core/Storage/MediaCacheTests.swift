import UIKit
import Foundation
import Synchronization
import XCTest
@testable import Momento

final class CacheProtocol: URLProtocol, @unchecked Sendable {
    struct State {
        var requests: [URLRequest] = []
        var status = 200
        var data = Data(repeating: 7, count: 256)
        var length: Int?
        var holdBody = false
        var timeoutsRemaining = 0
    }
    static let state = Mutex([String: State]())
    override class func canInit(with request: URLRequest) -> Bool { true }
    override class func canonicalRequest(for request: URLRequest) -> URLRequest { request }
    override func startLoading() {
        let url = request.url!
        let response = Self.state.withLock { states in
            states[url.host!, default: State()].requests.append(request)
            let current = states[url.host!]!
            if current.timeoutsRemaining > 0 { states[url.host!]!.timeoutsRemaining -= 1 }
            return current
        }
        if response.timeoutsRemaining > 0 {
            client?.urlProtocol(self, didFailWithError: URLError(.timedOut))
            return
        }
        let data = url.path.contains("/media-load/") ? Data("{\"cancelled\":0}".utf8) : response.data
        let headers = ["Content-Length": String(response.length ?? data.count), "ETag": "fixture"]
        let http = HTTPURLResponse(url: url,statusCode: response.status,httpVersion: nil,headerFields: headers)!
        client?.urlProtocol(self,didReceive: http,cacheStoragePolicy: .notAllowed)
        if response.holdBody { return }
        client?.urlProtocol(self,didLoad: data)
        client?.urlProtocolDidFinishLoading(self)
    }
    override func stopLoading() {}
}

struct CacheFixture {
    let root: URL
    let session: SavedSession
    let cache: MediaCache
    let api: APIClient
    init(limit: Int = 65536) throws {
        let name = UUID().uuidString.lowercased()
        root = FileManager.default.temporaryDirectory.appending(path: name)
        var saved = APIClientTests.session()
        saved.origin = URL(string: "https://\(name).invalid")!
        session = saved
        cache = try MediaCache(root: root,origin: saved.origin,login: saved.namespace,limit: limit)
        let config = URLSessionConfiguration.ephemeral
        config.protocolClasses = [CacheProtocol.self]
        api = APIClient(transport: URLSession(configuration: config),session: saved)
    }
    var requests: [URLRequest] { CacheProtocol.state.withLock { $0[session.origin.host!]?.requests ?? [] } }
    func resetNetwork() { CacheProtocol.state.withLock { $0[session.origin.host!] = CacheProtocol.State() } }
    func cleanup() {
        try? FileManager.default.removeItem(at: root)
        _ = CacheProtocol.state.withLock { $0.removeValue(forKey: session.origin.host!) }
    }
}

final class MediaCacheTests: XCTestCase {
    func testLargePreviewIsBoundedAndKeptInMemory() async throws {
        let fixture = try CacheFixture(limit: 32 * 1024 * 1024)
        defer { fixture.cleanup() }
        let format = UIGraphicsImageRendererFormat()
        format.scale = 1
        format.opaque = true
        let size = CGSize(width: 6000, height: 4000)
        let jpeg = UIGraphicsImageRenderer(size: size, format: format).jpegData(withCompressionQuality: 0.8) {
            $0.fill(CGRect(origin: .zero, size: size))
        }
        let ref = MediaAssetRef(81, "large", .preview)
        let response = try XCTUnwrap(HTTPURLResponse(url: fixture.session.origin, statusCode: 200, httpVersion: nil, headerFields: nil))
        _ = try await fixture.cache.receive(ref, rep: .preview, generation: fixture.cache.epoch) { (jpeg, response) }
        let image = try await fixture.cache.viewerPreview(ref, api: fixture.api)
        XCTAssertEqual(image.cgImage?.width, 4096)
        XCTAssertTrue(image === fixture.cache.previewInMemory(ref))
    }

    func testPinnedPreviewSurvivesClearOfOtherEntries() throws {
        let entries = NSCache<NSString, UIImage>()
        let decoded = DecodedImages(budget: MediaCache.previewMemoryBytes, images: entries)
        let png = try XCTUnwrap(Data(base64Encoded: "iVBORw0KGgoAAAANSUhEUgAAAAEAAAABCAIAAACQd1PeAAAADElEQVR4nGP4z8AAAAMBAQDJ/pLvAAAAAElFTkSuQmCC"))
        decoded.pin(key: "focus")
        let image = try XCTUnwrap(decoded.decodePreview(png, key: "focus"))
        _ = decoded.decodePreview(png, key: "neighbor")
        entries.removeAllObjects()
        XCTAssertNil(decoded.get("neighbor"))
        XCTAssertTrue(decoded.get("focus") === image)
        decoded.pin(key: nil)
        XCTAssertNil(decoded.get("focus"))
    }

    func testTinyUsesLocalNormalThumbnailAndIsolatesItsDecodedPixels() async throws {
        let fixture = try CacheFixture()
        let other = try CacheFixture()
        defer { fixture.cleanup(); other.cleanup() }
        let normal = MediaAssetRef(41, "v1", .thumbnail)
        let tiny = MediaAssetRef(41, "v1", .tiny)
        let png = try XCTUnwrap(Data(base64Encoded: "iVBORw0KGgoAAAANSUhEUgAAAAEAAAABCAIAAACQd1PeAAAADElEQVR4nGP4z8AAAAMBAQDJ/pLvAAAAAElFTkSuQmCC"))
        let response = try XCTUnwrap(HTTPURLResponse(url: fixture.session.origin, statusCode: 200, httpVersion: nil, headerFields: nil))
        _ = try await fixture.cache.receive(normal, rep: .thumbnail, generation: fixture.cache.epoch) { (png, response) }
        let image = try await fixture.cache.tinyImage(tiny, api: fixture.api, priority: 2, displayScale: 3)
        XCTAssertTrue(image === fixture.cache.tinyInMemory(tiny))
        XCTAssertNil(other.cache.tinyInMemory(tiny))
        XCTAssertNil(fixture.cache.tinyInMemory(MediaAssetRef(41, "v2", .tiny)))
        let persisted = await fixture.cache.cached(tiny, rep: .tiny)
        XCTAssertNil(persisted)
        XCTAssertTrue(fixture.requests.isEmpty)
        try await fixture.cache.clear()
        XCTAssertNil(fixture.cache.tinyInMemory(tiny))
    }

    func testReceivedPreviewCommitsBeforeCancelledDeliveryAndReopensLocally() async throws {
        let f = try CacheFixture()
        defer { f.cleanup() }
        let ref = MediaAssetRef(1, "v", .preview)
        let png = try XCTUnwrap(Data(base64Encoded: "iVBORw0KGgoAAAANSUhEUgAAAAEAAAABCAIAAACQd1PeAAAADElEQVR4nGP4z8AAAAMBAQDJ/pLvAAAAAElFTkSuQmCC"))
        let generation = await f.cache.epoch
        let http = try XCTUnwrap(HTTPURLResponse(url: f.session.origin, statusCode: 200, httpVersion: nil, headerFields: nil))
        let download = Task {
            try await f.cache.receive(ref, rep: .preview, generation: generation) {
                withUnsafeCurrentTask { $0?.cancel() }
                return (png, http)
            }
        }
        do { _ = try await download.value; XCTFail("Expected delivery cancellation") }
        catch is CancellationError {}
        XCTAssertNil(f.cache.previewInMemory(ref))
        let first = try await f.cache.viewerPreview(ref, api: f.api)
        XCTAssertTrue(f.cache.previewInMemory(ref) === first)
        XCTAssertNil(f.cache.previewInMemory(MediaAssetRef(1, "next", .preview)))
        XCTAssertTrue(f.requests.isEmpty)
        f.cache.retainViewerPreview(ref)
        await f.cache.releaseMemory()
        XCTAssertNil(f.cache.previewInMemory(ref))
        _ = try await f.cache.viewerPreview(ref, api: f.api)
        XCTAssertTrue(f.requests.isEmpty)
        try await f.cache.clear()
        XCTAssertNil(f.cache.previewInMemory(ref))
    }

    func testPersistentHitsBypassOccupiedQueueAndDoNotOpenSession() async throws {
        let f = try CacheFixture()
        defer { f.cleanup() }
        for rep in [MediaRep.thumbnail,.preview] {
            _ = try await f.cache.data(ref: MediaAssetRef(1,"v",rep,trash: true),rep: rep,api: f.api,priority: 2)
        }
        let reopened = try MediaCache(root: f.root,origin: f.session.origin,login: f.session.namespace,limit: 65536)
        f.resetNetwork()
        await f.api.loads.configure(true)
        await f.api.loads.begin(api: f.api)
        let (started, ready) = AsyncStream<Void>.makeStream()
        let block = Task { try await f.api.loads.load(path: "occupied",priority: 0) {
            ready.yield(())
            try await Task.sleep(for: .seconds(20))
            return Data()
        } }
        defer { block.cancel() }
        var events = started.makeAsyncIterator()
        _ = await events.next()
        let local = expectation(description: "Focused preview bypassed occupied P0 slot")
        let read = Task {
            for rep in [MediaRep.thumbnail,.preview] {
                _ = try await reopened.data(ref: MediaAssetRef(1,"v",rep),rep: rep,api: f.api,priority: 0)
            }
            local.fulfill()
        }
        await fulfillment(of: [local],timeout: 2)
        read.cancel()
        await f.api.loads.end(api: f.api)
        XCTAssertEqual(f.requests.count,0)
    }

    func testWholeUnitLRUAndLateWriter() async throws {
        let f = try CacheFixture(limit: 8192)
        defer { f.cleanup() }
        func fetch(_ id: Int64,_ rep: MediaRep) async throws {
            _ = try await f.cache.data(ref: MediaAssetRef(id,"v",rep),rep: rep,api: f.api,priority: 2)
        }
        for id: Int64 in [1,2] { try await fetch(id,.thumbnail); try await fetch(id,.preview) }
        let evicted = MediaAssetRef(2,"v",.tiny)
        let ticket = try await f.cache.begin(evicted,rep: .tiny)
        _ = await f.cache.cached(MediaAssetRef(1,"v",.thumbnail),rep: .thumbnail)
        // Charge eleven partial units to evict the older two-representation unit first.
        for id: Int64 in 3...19 {
            try await fetch(id,.thumbnail)
            if await f.cache.cached(MediaAssetRef(2,"v",.preview),rep: .preview) == nil { break }
            _ = await f.cache.cached(MediaAssetRef(1,"v",.thumbnail),rep: .thumbnail)
            // Restore fixture order after inspecting the victim.
            for next in 3...id { _ = await f.cache.cached(MediaAssetRef(next,"v",.thumbnail),rep: .thumbnail) }
        }
        try await f.cache.store(evicted,rep: .tiny,data: Data([1]),contentType: nil,incarnation: ticket)
        for rep in MediaRep.allCases {
            let bytes = await f.cache.cached(MediaAssetRef(2,"v",rep),rep: rep)
            XCTAssertNil(bytes)
        }
        let retained = await f.cache.cached(MediaAssetRef(1,"v",.preview),rep: .preview)
        XCTAssertNotNil(retained)
    }

    func testPartialVersionChangeAndMemoryOnlyUnknownVersion() async throws {
        let f = try CacheFixture()
        defer { f.cleanup() }
        for (version,rep) in [("v1",MediaRep.thumbnail),("v1",.thumbnail),("v1",.preview),("v2",.thumbnail)] {
            _ = try await f.cache.data(ref: MediaAssetRef(1,version,rep),rep: rep,api: f.api,priority: 2)
        }
        XCTAssertEqual(f.requests.count,3)
        let unknown = MediaAssetRef(2,nil,.thumbnail)
        for _ in 0..<2 { _ = try await f.cache.data(ref: unknown,rep: .thumbnail,api: f.api,priority: 2) }
        XCTAssertEqual(f.requests.count,4)
        let reopened = try MediaCache(root: f.root,origin: f.session.origin,login: f.session.namespace,limit: 65536)
        let disk = await reopened.cached(unknown,rep: .thumbnail)
        XCTAssertNil(disk)
        let other = try MediaCache(root: f.root,origin: f.session.origin,login: "next-login",limit: 65536)
        let isolated = await other.cached(MediaAssetRef(1,"v1",.thumbnail),rep: .thumbnail)
        XCTAssertNil(isolated)
    }

    func testClearRejectsPendingWriterAndIncompleteBody() async throws {
        let f = try CacheFixture()
        defer { f.cleanup() }
        let ref = MediaAssetRef(1,"v",.preview)
        let ticket = try await f.cache.begin(ref,rep: .preview)
        try await f.cache.clear()
        try await f.cache.store(ref,rep: .preview,data: Data([1]),contentType: nil,incarnation: ticket)
        CacheProtocol.state.withLock { $0[f.session.origin.host!,default: .init()].length = 4096 }
        do {
            _ = try await f.cache.data(ref: ref,rep: .preview,api: f.api,priority: 0)
            XCTFail("Expected incomplete transfer")
        } catch {}
        let stored = await f.cache.cached(ref,rep: .preview)
        XCTAssertNil(stored)
    }

    func testCancelledBodyCannotPublishAndAnotherLoginCannotReadTheUnit() async throws {
        let f = try CacheFixture()
        defer { f.cleanup() }
        CacheProtocol.state.withLock { $0[f.session.origin.host!,default: .init()].holdBody = true }
        let ref = MediaAssetRef(4,"v",.preview)
        let waiting = Task { try await f.cache.data(ref: ref,rep: .preview,api: f.api,priority: 0) }
        for _ in 0..<100 where f.requests.isEmpty { try await Task.sleep(for: .milliseconds(10)) }
        XCTAssertEqual(f.requests.count,1)
        waiting.cancel()
        do { _ = try await waiting.value; XCTFail("Expected cancellation") } catch {}
        let local = await f.cache.cached(ref,rep: .preview)
        XCTAssertNil(local)
        let other = try MediaCache(root: f.root,origin: f.session.origin,login: "other",limit: 65536)
        do {
            _ = try await other.data(ref: ref,rep: .preview,api: f.api,priority: 0)
            XCTFail("Expected a namespace mismatch")
        } catch is CancellationError {}
        XCTAssertEqual(f.requests.count,1)
    }

    func testFaceAndPlaceHitsAndVersionChangesAcrossRestart() async throws {
        let f = try CacheFixture()
        defer { f.cleanup() }
        let legacy = f.root.appending(path: "aux")
        try FileManager.default.createDirectory(at: legacy, withIntermediateDirectories: true)
        try Data([1]).write(to: legacy.appending(path: "thumbnail"))
        let place = Place(coverMediaId: 1, coverAssetVersion: "A", placeId:"city",city:"city",country:"country",mediaCount:1)
        let group = FaceGroup(representativeFaceId:1, representativeCropVersion:"A",faceGroupId:2,faceCount:1,mediaCount:1)
        let canonical = MediaAssetRef(1,"A",.thumbnail)
        XCTAssertEqual(place.coverRef.unitKey(namespace:"login"),canonical.unitKey(namespace:"login"))
        await f.api.loads.configure(true)
        for ref in [group.coverRef, place.coverRef] {
            _ = try await f.cache.data(ref:ref,rep:.thumbnail,api:f.api,priority:2)
        }
        let ns = SHA256Key.value(f.session.origin.absoluteString + "\n" + f.session.namespace)
        let mediaKey = try XCTUnwrap(canonical.unitKey(namespace: ns))
        let manifest = f.root.appending(path: "units/\(mediaKey)/unit.json")
        var oldRecord = try XCTUnwrap(JSONSerialization.jsonObject(with: Data(contentsOf: manifest)) as? [String:Any])
        oldRecord.removeValue(forKey: "subject")
        try JSONSerialization.data(withJSONObject: oldRecord).write(to: manifest)
        let disk = try MediaCache(root:f.root,origin:f.session.origin,login:f.session.namespace,limit:65536)
        XCTAssertFalse(FileManager.default.fileExists(atPath: legacy.path))
        XCTAssertEqual(f.requests.map { $0.url?.path }, ["/api/v1/faces/detections/1/thumbnail", "/api/v1/media/1/thumbnail"])
        XCTAssertTrue(f.requests.allSatisfy { $0.value(forHTTPHeaderField:"Momento-Load-Session") != nil })
        for ref in [MediaAssetRef(faceCrop:1,version:"A"),canonical] {
            _ = try await disk.data(ref:ref,rep:.thumbnail,api:f.api,priority:2)
        }
        XCTAssertEqual(f.requests.count,2)
        let usage = await disk.usage
        XCTAssertEqual(usage.mediaItems,1)
        XCTAssertEqual(usage.faceCrops,1)
        let marker = Date(timeIntervalSince1970: 1000)
        let updated = [MediaAssetRef(faceCrop: 1, version: "B"), MediaAssetRef(1, "B", .thumbnail)]
        for (old, ref) in zip([group.coverRef, place.coverRef], updated) {
            let key = try XCTUnwrap(old.unitKey(namespace: ns))
            let oldManifest = f.root.appending(path: "units/\(key)/unit.json")
            try FileManager.default.setAttributes([.modificationDate: marker], ofItemAtPath: oldManifest.path)
            let expected = Data([UInt8(f.requests.count + 1)])
            CacheProtocol.state.withLock { $0[f.session.origin.host!,default:.init()].data = expected }
            for _ in 0..<2 {
                let bytes = try await disk.data(ref:ref,rep:.thumbnail,api:f.api,priority:2)
                XCTAssertEqual(bytes,expected)
            }
            let attributes = try FileManager.default.attributesOfItem(atPath: oldManifest.path)
            XCTAssertEqual(attributes[.modificationDate] as? Date, marker)
        }
        XCTAssertEqual(f.requests.count,4)
    }
}


extension MediaCacheTests {
    func testTileAndMediaRecencyAcrossRestart() async throws {
        for touch in [false,true] {
            let f = try CacheFixture()
            defer { f.cleanup() }
            _ = try await f.cache.deleteMapTiles(except:"v",expected:nil)
            try await f.cache.putMapTile(version:"v",id:"tile",clusters:[],now:Date())
            for id in 1...12 {
                _ = try await f.cache.data(ref:MediaAssetRef(Int64(id),"v",.tiny),rep:.tiny,api:f.api,priority:2)
            }
            if touch { _ = await f.cache.readMapTile(version:"v",id:"tile",now:Date()) }
            let disk = try MediaCache(root:f.root,origin:f.session.origin,login:f.session.namespace,limit:65536)
            let initial = await disk.usage
            try await disk.setLimit(initial.bytes-1)
            let tile = await disk.readMapTile(version:"v",id:"tile",now:Date())
            let unit = await disk.cached(MediaAssetRef(1,"v",.tiny),rep:.tiny)
            XCTAssertEqual(tile != nil,touch)
            XCTAssertEqual(unit != nil,!touch)
        }
    }
    @MainActor func testAppModelFollowsUsageAndClear() async throws {
        let f = try CacheFixture(limit:4096)
        defer { f.cleanup() }
        let model = AppModel()
        model.observeCache(f.cache)
        CacheProtocol.state.withLock { $0[f.session.origin.host!,default:.init()].data = Data(repeating:1,count:32) }
        _ = try await f.cache.deleteMapTiles(except:"v",expected:nil)
        _ = try await f.cache.data(ref:MediaAssetRef(1,"v",.tiny),rep:.tiny,api:f.api,priority:2)
        for i in 0..<4 { try await f.cache.putMapTile(version:"v",id:String(i),clusters:[],now:Date()) }
        let usage = await f.cache.usage
        XCTAssertEqual(usage.mapTiles,3)
        for _ in 0..<100 where model.cacheUsage != usage { try await Task.sleep(for:.milliseconds(10)) }
        XCTAssertEqual(model.cacheUsage,usage)
        XCTAssertEqual(model.cacheUsage.secondary,"1 media · 3 map tiles")
        try await f.cache.setLimit(8192)
        try await f.cache.clear()
        for _ in 0..<100 where model.cacheUsage.bytes != 0 { try await Task.sleep(for:.milliseconds(5)) }
        XCTAssertEqual(model.cacheUsage,CacheUsage(bytes:0,mediaItems:0,mapTiles:0, faceCrops:0,budgetBytes:8192))
    }
}
