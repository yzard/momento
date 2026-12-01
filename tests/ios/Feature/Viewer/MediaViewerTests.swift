import Foundation
import Testing
@testable import Momento

struct MediaViewerTests {
    @Test func fitsUprightPreviewOnBothViewportOrientations() throws {
        let aspect = try #require(ViewerImageLayout.aspect(preview: CGSize(width: 30, height: 40), width: 4000, height: 3000))
        #expect(ViewerImageLayout.fit(aspect, in: CGSize(width: 1080, height: 2400)) == CGSize(width: 1080, height: 1440))
        #expect(ViewerImageLayout.fit(aspect, in: CGSize(width: 2400, height: 1080)) == CGSize(width: 810, height: 1080))
    }

    @Test func fitsLandscapePreviewWithoutMetadata() throws {
        let aspect = try #require(ViewerImageLayout.aspect(preview: CGSize(width: 4000, height: 3000), width: nil, height: nil))
        #expect(ViewerImageLayout.fit(aspect, in: CGSize(width: 1080, height: 2400)) == CGSize(width: 1080, height: 810))
    }

    @Test func placeholderNeedsValidMediaDimensions() {
        #expect(ViewerImageLayout.aspect(preview: nil, width: 3, height: 4) == 0.75)
        #expect(ViewerImageLayout.aspect(preview: nil, width: 0, height: 4) == nil)
    }
}
