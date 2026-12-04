import Foundation
import CoreGraphics

// Dijalankan di CI (macOS) untuk memastikan file Office yang dihasilkan valid.
let out = URL(fileURLWithPath: CommandLine.arguments[1])
try! Office.docx(pages: ["Halo & <dunia>\nbaris 2", "Halaman dua"], title: "Judul").write(to: out.appendingPathComponent("t.docx"))
try! Office.xlsx(sheets: [("Hal 1", [["Nama", "Nilai"], ["Budi", "90.5"]]), ("Hal 2", [["x"]])]).write(to: out.appendingPathComponent("t.xlsx"))
let jpg = try! Data(contentsOf: out.appendingPathComponent("p.jpg"))
try! Office.pptx(jpegs: [jpg, jpg], sizes: [CGSize(width: 1200, height: 1700), CGSize(width: 1700, height: 1200)]).write(to: out.appendingPathComponent("t.pptx"))
print("office files written")
