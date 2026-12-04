import XCTest

final class CamScanMeUITests: XCTestCase {
    var app: XCUIApplication!

    override func setUp() {
        continueAfterFailure = false
        app = XCUIApplication()
        app.launchArguments = ["UITEST_SEED"]
        app.launch()
    }

    private func shot(_ name: String) {
        let a = XCTAttachment(screenshot: app.screenshot()); a.name = name; a.lifetime = .keepAlways; add(a)
    }

    func testTabs() {
        XCTAssertTrue(app.buttons["tab_Beranda"].waitForExistence(timeout: 10))
        app.buttons["tab_File"].tap()
        app.buttons["tab_Alat"].tap()
        XCTAssertTrue(app.buttons["tool_idCard"].waitForExistence(timeout: 5))
        app.buttons["tab_Saya"].tap()
        XCTAssertTrue(app.staticTexts["Pengaturan PDF"].waitForExistence(timeout: 5))
        shot("saya")
    }

    func testPdfToolsAndDocPicker() {
        app.buttons["tool_pdfTools"].tap()
        XCTAssertTrue(app.buttons["tool_compress"].waitForExistence(timeout: 5))
        app.buttons["tool_compress"].tap()
        XCTAssertTrue(app.otherElements["pick_Contoh Uji"].waitForExistence(timeout: 5) || app.buttons["pick_Contoh Uji"].exists || app.staticTexts["Contoh Uji"].exists)
        shot("docpicker")
    }

    func testOpenDocument() {
        let row = app.descendants(matching: .any)["doc_Contoh Uji"].firstMatch
        XCTAssertTrue(row.waitForExistence(timeout: 10))
        row.tap()
        XCTAssertTrue(app.descendants(matching: .any)["page_0"].firstMatch.waitForExistence(timeout: 5))
        shot("document")
        app.buttons["act_Ke Word"].tap()
        XCTAssertTrue(app.descendants(matching: .any)["export_result"].firstMatch.waitForExistence(timeout: 30))
        shot("word")
    }

    func testAllToolsOpen() {
        app.buttons["tab_Alat"].tap()
        for t in ["idCard", "extractText", "idPhoto", "formula", "translate", "timestamp"] {
            let b = app.buttons["tool_\(t)"]
            XCTAssertTrue(b.waitForExistence(timeout: 5), t)
            b.tap()
            XCTAssertTrue(app.buttons["back"].waitForExistence(timeout: 5), t)
            shot(t)
            app.buttons["back"].tap()
        }
    }
}
