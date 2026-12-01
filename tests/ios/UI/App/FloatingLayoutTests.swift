import XCTest

extension LaunchTests {
    @MainActor func verifyPeriodEnds(_ app: XCUIApplication) {
        let group = app.descendants(matching: .any)["timelinePeriodGroup"]
        let day = app.buttons["timelinePeriod.day"]
        let year = app.buttons["timelinePeriod.year"]
        day.tap()
        XCTAssertEqual(day.frame.minX, group.frame.minX, accuracy: 0.5)
        XCTAssertEqual(day.frame.height, group.frame.height, accuracy: 0.5)
        year.tap()
        XCTAssertEqual(year.frame.maxX, group.frame.maxX, accuracy: 0.5)
        XCTAssertEqual(year.frame.height, group.frame.height, accuracy: 0.5)
        day.tap()
    }

    @MainActor func verifyMapCorners(_ app: XCUIApplication) {
        let locate = app.buttons["mapLocate"]
        XCTAssertTrue(locate.waitForExistence(timeout: 5))
        let menu = app.buttons["shellLibrary"].frame
        XCTAssertEqual(locate.frame.width, menu.width, accuracy: 0.5)
        XCTAssertEqual(locate.frame.height, menu.height, accuracy: 0.5)
        XCTAssertEqual(locate.frame.maxY, menu.maxY, accuracy: 0.5)
        XCTAssertEqual(menu.minX - app.frame.minX, app.frame.maxX - locate.frame.maxX, accuracy: 0.5)
    }
}
