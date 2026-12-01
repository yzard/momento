import XCTest
@testable import Momento

final class CacheUsageFormatTests: XCTestCase {
    func testBinaryThresholdsAndItemCounts() {
        let mib = 1048576
        let empty = CacheUsage(bytes:0,mediaItems:0,mapTiles:0, faceCrops:0,budgetBytes:512*mib)
        XCTAssertEqual(empty.primary,"0 MiB / 512 MiB")
        XCTAssertEqual(empty.secondary,"No cached items")
        for (value,label) in [(3.2,"3.2 MiB"),(10.0,"10 MiB"),(213.0,"213 MiB"),(1434.0,"1.4 GiB")] {
            let usage = CacheUsage(bytes:Int(value * Double(mib)),mediaItems:1,mapTiles:2, faceCrops:3,budgetBytes:2048*mib)
            XCTAssertEqual(usage.primary,label + " / 2 GiB")
            XCTAssertEqual(usage.secondary,"1 media · 2 map tiles · 3 faces")
        }
    }
}
