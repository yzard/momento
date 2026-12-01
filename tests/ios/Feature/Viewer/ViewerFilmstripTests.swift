import UIKit
import XCTest
@testable import Momento

final class ViewerFilmstripTests: XCTestCase {
    @MainActor func testFirstRenderUsesDecodedTinyWithoutAnImageTask() async throws {
        let fixture = try CacheFixture()
        defer { fixture.cleanup() }
        let ref = MediaAssetRef(52, "v", .tiny)
        let image = UIGraphicsImageRenderer(size: CGSize(width: 4, height: 4)).image { _ in
            UIColor.red.setFill()
            UIRectFill(CGRect(x: 0, y: 0, width: 4, height: 4))
        }
        let png = try XCTUnwrap(image.pngData())
        CacheProtocol.state.withLock { $0[fixture.session.origin.host!, default: CacheProtocol.State()].data = png }
        let decoded = try await fixture.cache.tinyImage(ref, api: fixture.api, priority: 2, displayScale: 2)
        XCTAssertTrue(RemoteImage.displayedImage(held: nil, ref: ref, rep: .tiny, cache: fixture.cache) === decoded)
        XCTAssertTrue(RemoteImage.displayedImage(held: image, ref: ref, rep: .tiny, cache: fixture.cache) === image)
    }
}
