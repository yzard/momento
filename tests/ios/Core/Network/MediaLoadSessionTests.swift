import XCTest
import Synchronization
import UIKit
@testable import Momento

final class MediaLoadSessionTests: XCTestCase {
    func testPreviewPendingPollsBeyondSixAttempts() async throws {
        let attempts = Mutex(0)
        let session = MediaLoadSession()
        let pixels = try XCTUnwrap(Data(base64Encoded: "iVBORw0KGgoAAAANSUhEUgAAAAEAAAABCAIAAACQd1PeAAAADElEQVR4nGP4z8AAAAMBAQDJ/pLvAAAAAElFTkSuQmCC"))
        let job = Task {
            try await session.load(path: "photo/preview", priority: 0) {
                let attempt = attempts.withLock { $0 += 1; return $0 }
                if attempt <= 10 { throw APIClient.AssetWait.previewPending(1) }
                return pixels
            }
        }
        for _ in 0..<100 where attempts.withLock({ $0 }) == 0 { try await Task.sleep(for: .milliseconds(10)) }
        guard case .loading = ViewerContent.state(image: nil, error: nil) else { return XCTFail("Expected loader") }
        let bytes = try await job.value
        guard case .image = ViewerContent.state(image: UIImage(data: bytes), error: nil) else { return XCTFail("Expected preview") }
        XCTAssertEqual(attempts.withLock { $0 }, 11)
    }

    func testCancelStopsPreviewPolling() async throws {
        let session = MediaLoadSession()
        let attempts = Mutex(0)
        let job = Task {
            try await session.load(path: "neighbor/preview", priority: 4) {
                attempts.withLock { $0 += 1 }
                throw APIClient.AssetWait.previewPending(1)
            }
        }
        for _ in 0..<100 where attempts.withLock({ $0 }) == 0 { try await Task.sleep(for: .milliseconds(10)) }
        await session.rotateIdentity()
        do { _ = try await job.value; XCTFail("Expected cancellation") } catch is CancellationError {}
        try await Task.sleep(for: .milliseconds(1200))
        XCTAssertEqual(attempts.withLock { $0 }, 1)
    }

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

