import Testing
@testable import Momento

struct FloatingGlassTests {
    @Test func visibleSizesKeepAccessibleHitAreas() {
        #expect(FloatingGlassSize.allCases.map(FloatingGlass.height) == [44, 48, 36])
        #expect(FloatingGlassSize.allCases.allSatisfy { FloatingGlass.hitSize($0) >= 44 })
    }
}
