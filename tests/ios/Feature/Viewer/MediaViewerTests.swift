import UIKit
import Foundation
import Testing
@testable import Momento

struct MediaViewerTests {
    @Test func testViewerContentStateNeverOffersThumbnail() {
        let preview = UIImage()
        guard case .loading = ViewerContent.state(image: nil, error: nil),
              case .failed("Failed") = ViewerContent.state(image: nil, error: "Failed"),
              case .image(let shown) = ViewerContent.state(image: preview, error: "Failed") else {
            Issue.record("Expected loading, failure, and the available preview")
            return
        }
        #expect(shown === preview)
    }

    @Test func chromeUsesLocalDateAndOnlyWidensTheSelectedThumbnail() {
        let date = Date(timeIntervalSince1970: 0)
        let day = date.formatted(date: .abbreviated, time: .omitted)
        let time = date.formatted(date: .omitted, time: .shortened)
        let heading = ViewerChrome.heading(place: "Boston", date: date)
        #expect(heading.title == "Boston")
        #expect(heading.subtitle == day + "  " + time)
        #expect(ViewerChrome.heading(place: nil, date: date).title == day)
        #expect(ViewerChrome.heading(place: nil, date: nil).title == "Unknown date")
        for compact in [true, false] {
            let selected = ViewerChrome.thumbnail(compact: compact, selected: true)
            let neighbor = ViewerChrome.thumbnail(compact: compact, selected: false)
            #expect(selected.width == selected.height)
            #expect(neighbor.height == selected.height)
            #expect(neighbor.width == (compact ? 20 : 30))
            #expect(selected.width == (compact ? 30 : 44))
        }
    }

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
