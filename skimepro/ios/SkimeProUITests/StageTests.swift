import XCTest

final class StageTests: XCTestCase {
    @MainActor func testStageLaunch() {
        let app = XCUIApplication()
        app.launch()
        XCTAssertTrue(app.staticTexts["stageTitle"].waitForExistence(timeout: 20))
        XCTAssertTrue(app.staticTexts["Your stage is empty"].exists)
        let capture = XCTAttachment(screenshot: app.screenshot())
        capture.name = "Stage"
        capture.lifetime = .keepAlways
        add(capture)
    }
}
