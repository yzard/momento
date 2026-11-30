import Testing
@testable import Momento

struct ViewerLoadPlanTests {
    @Test func plansForwardFirstAndOnlyPrefetchesImagePreviews() {
        let items = (1...5).map { id in
            Media(id: Int64(id), filename: "asset", originalFilename: "asset", mediaType: id == 4 ? "video" : "image", createdAt: "")
        }
        let plan = ViewerLoadPlan(items: items, focus: 2, idle: true, metered: false)
        #expect(plan.entries.map(\.path) == ["media/3/preview", "media/3/thumbnail", "media/4/thumbnail",
            "media/2/thumbnail", "media/5/thumbnail", "media/1/thumbnail", "media/2/preview", "media/5/preview", "media/1/preview"])
        #expect(ViewerLoadPlan(items: items, focus: 2, idle: true, metered: true).entries.filter { $0.priority == 4 }.count == 1)
        #expect(ViewerLoadPlan(items: items, focus: -1, idle: false, metered: true).entries.isEmpty)
    }
}
