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

    private func openSample() {
        let row = app.descendants(matching: .any)["doc_Contoh Uji"].firstMatch
        XCTAssertTrue(row.waitForExistence(timeout: 10))
        row.tap()
        XCTAssertTrue(app.descendants(matching: .any)["page_0"].firstMatch.waitForExistence(timeout: 5))
    }

    private func el(_ id: String) -> XCUIElement { app.descendants(matching: .any)[id].firstMatch }

    private func waitGone(_ e: XCUIElement, _ t: TimeInterval = 15) {
        expectation(for: NSPredicate(format: "exists == false"), evaluatedWith: e)
        waitForExpectations(timeout: t)
    }

    /// Ketuk lewat koordinat (untuk Menu SwiftUI yang kadang tak bisa "scroll to visible").
    private func press(_ e: XCUIElement) {
        e.coordinate(withNormalizedOffset: CGVector(dx: 0.5, dy: 0.5)).tap()
    }

    func testEditFilterCropSign() {
        openSample()
        el("page_0").tap()
        XCTAssertTrue(el("ptool_filter").waitForExistence(timeout: 5))
        shot("pageedit")
        el("ptool_filter").tap()
        XCTAssertTrue(el("filter_Hitam Putih").waitForExistence(timeout: 15))
        el("filter_Hitam Putih").tap()
        sleep(2)
        shot("editor_bw")
        el("editor_save").tap()
        XCTAssertTrue(el("ptool_crop").waitForExistence(timeout: 15))
        el("ptool_crop").tap()
        XCTAssertTrue(el("crop_apply").waitForExistence(timeout: 10))
        sleep(2)
        shot("crop")
        el("crop_apply").tap()
        waitGone(el("crop_apply"))
        el("edit_Teks").tap()
        XCTAssertTrue(el("mark_text").waitForExistence(timeout: 5))
        el("mark_text").tap()
        el("mark_text").typeText("Disetujui")
        app.buttons["OK"].tap()
        shot("text_mark")
        el("editor_save").tap()
        XCTAssertTrue(el("ptool_reorder").waitForExistence(timeout: 15))
    }

    func testReorderAndCollage() {
        openSample()
        el("page_0").tap()
        XCTAssertTrue(el("ptool_reorder").waitForExistence(timeout: 5))
        el("psec_Halaman").tap()
        sleep(1)
        el("ptool_reorder").tap()
        XCTAssertTrue(el("reorder_save").waitForExistence(timeout: 5))
        shot("reorder")
        el("reorder_save").tap()
        XCTAssertTrue(el("ptool_collage").waitForExistence(timeout: 5))
        el("ptool_collage").tap()
        XCTAssertTrue(el("collage_save").waitForExistence(timeout: 5))
        sleep(3)
        shot("collage")
        el("collage_save").tap()
        XCTAssertTrue(el("page_0").waitForExistence(timeout: 20))
    }

    func testOcrAndTranslate() {
        openSample()
        XCTAssertTrue(el("doc_more").waitForExistence(timeout: 5))
        press(el("doc_more"))
        app.buttons["Ekstrak teks (OCR)"].tap()
        let tv = el("ocr_text")
        XCTAssertTrue(tv.waitForExistence(timeout: 30))
        let txt = (tv.value as? String) ?? ""
        print("UIOCR:", txt.prefix(120))
        XCTAssertTrue(txt.lowercased().contains("morning"))
        el("to_translate").tap()
        let tr = el("translated")
        XCTAssertTrue(tr.waitForExistence(timeout: 30))
        let ok = NSPredicate(format: "value CONTAINS[c] 'pagi'")
        expectation(for: ok, evaluatedWith: tr)
        waitForExpectations(timeout: 60)
        print("UITR:", (tr.value as? String ?? "").prefix(120))
        shot("translate")
    }

    func testIdCardAndCamera() {
        app.buttons["tool_idCard"].tap()
        XCTAssertTrue(el("id_make").waitForExistence(timeout: 5))
        el("idtype_SIM").tap()
        shot("idcard")
        el("back").tap()
        app.buttons["tool_qr"].tap()
        XCTAssertTrue(el("shutter").waitForExistence(timeout: 10))
        for m in ["translate", "word", "text", "timestamp", "idphoto"] {
            el("mode_\(m)").tap()
            sleep(1)
            shot("cam_\(m)")
        }
    }
}
