import Foundation
import XCTest
@testable import Momento

@MainActor final class MapTileStoreTests: XCTestCase {
    func testGuangzhouZoomReplacesStaleGroupOnTimeout() async throws {
        let fixture = try CacheFixture()
        defer { fixture.cleanup() }
        let store = MapTileStore(cache: fixture.cache, api: fixture.api, online: { true })
        let bounds = BoundingBox(north: 23.121, south: 23.1208, east: 113.231, west: 113.2308)
        let marker = MapCluster(id: "r:36:8903", lat: 23.1209, lng: 113.2309, count: 42, representativeId: 8903)
        let body = try JSONEncoder().encode(MapClustersResponse(mapVersion: "v", clusters: [marker], totalCount: 42))
        let host = try XCTUnwrap(fixture.session.origin.host)
        CacheProtocol.state.withLock { $0[host] = .init(data: body, timeoutsRemaining: 1) }
        var shown = [74]
        var snapshots: [[Int]] = []
        try await store.load(bounds, zoom: 18, afterCacheRead: {}) { markers in
            shown = markers.map { Int($0.count) }
            snapshots.append(shown)
        }
        XCTAssertEqual(snapshots.first, [])
        XCTAssertEqual(shown, [42])
        XCTAssertEqual(fixture.requests.count, 2)
        fixture.resetNetwork()
        CacheProtocol.state.withLock { $0[host] = .init(data: body, timeoutsRemaining: 3) }
        do {
            try await store.load(bounds, zoom: 19, afterCacheRead: {}) { shown = $0.map { Int($0.count) } }
            XCTFail("Persistent timeout must surface")
        } catch let error as URLError {
            XCTAssertEqual(error.code, .timedOut)
        }
        XCTAssertTrue(shown.isEmpty)
        XCTAssertEqual(fixture.requests.count, 2)
    }

    func testGapFetchesSurviveReopenAndVersionChanges() async throws {
        let f = try CacheFixture()
        defer { f.cleanup() }
        let b = BoundingBox(north:3,south:1,east:3,west:1)
        func reply(_ version:String) throws {
            let marker = MapCluster(id:"one",lat:2,lng:2,count:1,representativeId:1)
            let body = try JSONEncoder().encode(MapClustersResponse(mapVersion:version,clusters:[marker],totalCount:1))
            CacheProtocol.state.withLock { $0[f.session.origin.host!,default:.init()].data = body }
        }
        var online = true
        var store = MapTileStore(cache:f.cache,api:f.api,online:{online})
        func requests() -> [URLRequest] { f.requests.filter { $0.url?.lastPathComponent == "clusters" } }
        try reply("a")
        var loaded: [String] = []
        try await store.load(b,zoom:5,afterCacheRead:{}) { loaded = $0.map(\.id) }
        XCTAssertEqual(loaded, ["one"])
        try await store.load(b,zoom:6,afterCacheRead:{}) { _ in }
        try await store.load(b,zoom:4,afterCacheRead:{}) { _ in }
        XCTAssertEqual(requests().count,2)
        store.close()
        let disk = try MediaCache(root:f.root,origin:f.session.origin,login:f.session.namespace,limit:65536)
        store = MapTileStore(cache:disk,api:f.api,online:{online})
        let changed = try await store.check(throttled:false)
        XCTAssertFalse(changed)
        online = false
        try await store.load(b,zoom:5,afterCacheRead:{}) { XCTAssertEqual($0.map(\.id),["one"]) }
        XCTAssertEqual(requests().count,2)
        online = true
        var pan = b
        pan.east = 92
        try await store.load(pan,zoom:5,afterCacheRead:{}) { _ in }
        try await store.load(pan,zoom:5,afterCacheRead:{}) { _ in }
        XCTAssertEqual(requests().count,3)
        try reply("b")
        let fresh = try await store.check(throttled:false)
        XCTAssertTrue(fresh)
        let purged = await disk.usage
        XCTAssertEqual(purged.mapTiles,0)
        try await store.load(b,zoom:5,afterCacheRead:{}) { _ in }
        try reply("c")
        try await store.load(b,zoom:7,afterCacheRead:{}) { _ in }
        let current = await disk.currentMapVersion
        XCTAssertEqual(current,"c")
        XCTAssertEqual(requests().count,5)
        XCTAssertTrue(requests().allSatisfy { r in !(r.allHTTPHeaderFields ?? [:]).keys.contains { $0.hasPrefix("Momento-Load-") } })
    }
    func testLegacyAgeAndEmptyTile() async throws {
        let f = try CacheFixture()
        defer { f.cleanup() }
        _ = try await f.cache.deleteMapTiles(except:"legacy",expected:nil)
        let time = Date()
        try await f.cache.putMapTile(version:"legacy",id:"10/1/1",clusters:[],now:time)
        let fresh = await f.cache.readMapTile(version:"legacy",id:"10/1/1",now:time.addingTimeInterval(599))
        let expired = await f.cache.readMapTile(version:"legacy",id:"10/1/1",now:time.addingTimeInterval(600))
        XCTAssertEqual(fresh?.count,0)
        XCTAssertNil(expired)
    }
}
