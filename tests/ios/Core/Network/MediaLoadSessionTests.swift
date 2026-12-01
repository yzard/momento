import XCTest
@testable import Momento

final class MediaLoadSessionTests: XCTestCase {
    func testOnlyAMissOpensTheSession() async throws {
        let f = try CacheFixture()
        defer { f.cleanup() }
        await f.api.loads.configure(true)
        await f.api.loads.begin(api: f.api)
        await f.api.loads.end(api: f.api)
        XCTAssertTrue(f.requests.isEmpty)
        _ = try await f.cache.data(ref: MediaAssetRef(1,"v",.thumbnail),rep: .thumbnail,api: f.api,priority: 2)
        XCTAssertNotNil(f.requests.first?.value(forHTTPHeaderField: "Momento-Load-Session"))
        await f.api.loads.begin(api: f.api)
        await f.api.loads.end(api: f.api)
        for _ in 0..<100 where f.requests.count < 3 { try await Task.sleep(for: .milliseconds(10)) }
        XCTAssertEqual(Set(f.requests.compactMap { $0.url?.lastPathComponent }),["thumbnail","begin","end"])
    }
}

