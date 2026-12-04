import XCTest
import UIKit
@testable import CamScanMe

final class CamScanMeTests: XCTestCase {

    private func sample() -> UIImage {
        let size = CGSize(width: 1000, height: 1400)
        return UIGraphicsImageRenderer(size: size, format: ImageUtils.format()).image { ctx in
            UIColor(white: 0.85, alpha: 1).setFill(); ctx.fill(CGRect(origin: .zero, size: size))
            let a: [NSAttributedString.Key: Any] = [.font: UIFont.systemFont(ofSize: 60, weight: .bold), .foregroundColor: UIColor.black]
            ("HELLO WORLD 2026" as NSString).draw(at: CGPoint(x: 80, y: 300), withAttributes: a)
        }
    }

    func testSolver() {
        let r = Solver.solveAll("2+3*4\n2x+3=7")
        print("SOLVER:", r.map { "\($0.input) => \($0.answer)" })
        XCTAssertTrue(r.contains { $0.answer.contains("14") })
        XCTAssertTrue(r.contains { $0.answer.contains("2") && $0.input.contains("x") })
    }

    func testOfficeZips() {
        let d = Office.docx(pages: ["Halo dunia", "Halaman dua"])
        XCTAssertEqual(Array(d.prefix(2)), [0x50, 0x4B])
        let x = Office.xlsx(sheets: [("Halaman 1", [["a", "1"], ["b", "2"]])])
        XCTAssertEqual(Array(x.prefix(2)), [0x50, 0x4B])
    }

    func testFiltersAndOCR() {
        let img = sample()
        for f in ScanFilter.allCases {
            let out = ImageFilters.apply(img, f)
            XCTAssertGreaterThan(ImageUtils.pixelSize(out).width, 100, "filter \(f.rawValue)")
        }
        let text = VisionTools.recognize(img)
        print("OCR:", text)
        XCTAssertTrue(text.uppercased().contains("HELLO"))
    }

    @MainActor
    func testStoreAndPDF() async throws {
        let store = DocStore.shared
        let d = try XCTUnwrap(store.create(images: [sample(), sample()], name: "UnitTest"))
        XCTAssertEqual(store.get(d.id)?.pages.count, 2)
        var o = PdfOptions(); o.password = "abcd"
        let u = try XCTUnwrap(PDFTools.make(pages: d.pages.map { store.pageURL(d.id, $0) }, name: "t", options: o))
        XCTAssertGreaterThan((try FileManager.default.attributesOfItem(atPath: u.path)[.size] as? NSNumber)?.intValue ?? 0, 1000)
        let plain = try XCTUnwrap(PDFTools.make(pages: d.pages.map { store.pageURL(d.id, $0) }, name: "t2", options: PdfOptions()))
        var n = 0
        try PDFTools.renderPages(plain) { _, _, _ in n += 1 }
        XCTAssertEqual(n, 2)
        store.purge([d.id])
    }

    @MainActor
    func testNominatim() async throws {
        let s = await GeoStamp.shared.reverse(lat: -6.2383, lon: 106.9756)
        print("OSMTEST:", s ?? "nil")
        if s == nil { throw XCTSkip("Jaringan tidak tersedia") }
    }

    func testMyMemory() async throws {
        do {
            let r = try await Translator.myMemory("Good morning, where is the train station?", from: "en", to: "id")
            print("TRTEST:", r)
            XCTAssertFalse(r.isEmpty)
        } catch { throw XCTSkip("Jaringan: \(error)") }
    }
}
