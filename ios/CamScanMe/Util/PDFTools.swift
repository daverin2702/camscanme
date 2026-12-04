import UIKit
import PDFKit

enum PaperSize: String, CaseIterable, Identifiable {
    case a4 = "A4", f4 = "F4 / Folio", letter = "Letter", legal = "Legal", fit = "Sesuai gambar"
    var id: String { rawValue }
    /// ukuran dalam point (72 dpi)
    var points: CGSize {
        switch self {
        case .a4: return CGSize(width: 595, height: 842)
        case .f4: return CGSize(width: 609, height: 935)
        case .letter: return CGSize(width: 612, height: 792)
        case .legal: return CGSize(width: 612, height: 1008)
        case .fit: return CGSize(width: 595, height: 842)
        }
    }
}

enum PdfQuality: String, CaseIterable, Identifiable {
    case small = "Kecil (kompres)", normal = "Standar", high = "Tinggi (HD)"
    var id: String { rawValue }
    var maxSide: CGFloat { self == .small ? 1300 : self == .normal ? 1900 : 2600 }
    var jpeg: CGFloat { self == .small ? 0.5 : self == .normal ? 0.75 : 0.9 }
}

struct PdfOptions {
    var size: PaperSize = .a4
    var quality: PdfQuality = .normal
    var margin = true
    var pageNumbers = false
    var password: String? = nil

    static var defaults: PdfOptions {
        let u = UserDefaults.standard
        var o = PdfOptions()
        if let s = u.string(forKey: "pdf_size"), let v = PaperSize(rawValue: s) { o.size = v }
        if let q = u.string(forKey: "pdf_quality"), let v = PdfQuality(rawValue: q) { o.quality = v }
        if u.object(forKey: "pdf_margin") != nil { o.margin = u.bool(forKey: "pdf_margin") }
        o.pageNumbers = u.bool(forKey: "pdf_numbers")
        return o
    }

    func saveAsDefault() {
        let u = UserDefaults.standard
        u.set(size.rawValue, forKey: "pdf_size")
        u.set(quality.rawValue, forKey: "pdf_quality")
        u.set(margin, forKey: "pdf_margin")
        u.set(pageNumbers, forKey: "pdf_numbers")
    }
}

enum Exports {
    static var dir: URL {
        let d = FileManager.default.temporaryDirectory.appendingPathComponent("exports", isDirectory: true)
        try? FileManager.default.createDirectory(at: d, withIntermediateDirectories: true)
        return d
    }

    static func safeName(_ s: String) -> String {
        let bad = CharacterSet(charactersIn: "\\/:*?\"<>|")
        let r = s.components(separatedBy: bad).joined(separator: "_").trimmingCharacters(in: .whitespaces)
        return r.isEmpty ? "dokumen" : r
    }

    static func url(_ name: String, _ ext: String) -> URL {
        let u = dir.appendingPathComponent(safeName(name) + "." + ext)
        try? FileManager.default.removeItem(at: u)
        return u
    }

    static func clear() {
        try? FileManager.default.removeItem(at: dir)
    }
}

enum PDFTools {
    /// Buat PDF dari halaman-halaman (gambar JPEG dikompres), opsional kata sandi.
    static func make(pages: [URL], name: String, options: PdfOptions) -> URL? {
        let renderer = UIGraphicsPDFRenderer(bounds: CGRect(origin: .zero, size: options.size.points))
        let data = renderer.pdfData { ctx in
            for (i, url) in pages.enumerated() {
                autoreleasepool {
                    guard let src = ImageUtils.load(url, maxSide: options.quality.maxSide),
                          let jpg = src.jpegData(compressionQuality: options.quality.jpeg),
                          let img = UIImage(data: jpg) else { return }
                    let iw = img.size.width, ih = img.size.height
                    var page = options.size.points
                    if options.size == .fit {
                        page = CGSize(width: 595, height: 595 * ih / iw)
                    } else if iw > ih {
                        page = CGSize(width: page.height, height: page.width)
                    }
                    ctx.beginPage(withBounds: CGRect(origin: .zero, size: page), pageInfo: [:])
                    UIColor.white.setFill()
                    UIRectFill(CGRect(origin: .zero, size: page))
                    let m: CGFloat = options.margin && options.size != .fit ? 18 : 0
                    let bottom: CGFloat = options.pageNumbers ? 14 : 0
                    let aw = page.width - 2 * m, ah = page.height - 2 * m - bottom
                    let s = min(aw / iw, ah / ih)
                    let dw = iw * s, dh = ih * s
                    img.draw(in: CGRect(x: (page.width - dw) / 2, y: m + (ah - dh) / 2, width: dw, height: dh))
                    if options.pageNumbers {
                        let t = "\(i + 1) / \(pages.count)" as NSString
                        let attrs: [NSAttributedString.Key: Any] = [.font: UIFont.systemFont(ofSize: 9), .foregroundColor: UIColor.darkGray]
                        let sz = t.size(withAttributes: attrs)
                        t.draw(at: CGPoint(x: (page.width - sz.width) / 2, y: page.height - 12), withAttributes: attrs)
                    }
                }
            }
        }
        let out = Exports.url(name, "pdf")
        if let pw = options.password, !pw.isEmpty, let doc = PDFDocument(data: data) {
            let ok = doc.write(to: out, withOptions: [
                PDFDocumentWriteOption.userPasswordOption: pw,
                PDFDocumentWriteOption.ownerPasswordOption: pw,
            ])
            return ok ? out : nil
        }
        do { try data.write(to: out) } catch { return nil }
        return out
    }

    @MainActor
    static func make(doc: ScanDoc, options: PdfOptions) async -> URL? {
        let store = DocStore.shared
        let urls = doc.pages.map { store.pageURL(doc.id, $0) }
        let name = doc.name
        return await Task.detached(priority: .userInitiated) { make(pages: urls, name: name, options: options) }.value
    }

    /// Halaman PDF -> gambar (sisi panjang ±2200 px). Melempar error bila PDF terkunci.
    static func renderPages(_ url: URL, onPage: (Int, Int, UIImage) -> Void) throws {
        guard let doc = PDFDocument(url: url) else { throw ToolError("File PDF tidak bisa dibuka") }
        if doc.isLocked { throw ToolError("PDF ini dikunci kata sandi. Buka kuncinya dulu, lalu coba lagi.") }
        let n = doc.pageCount
        for i in 0..<n {
            guard let page = doc.page(at: i) else { continue }
            let box = page.bounds(for: .mediaBox)
            let rot = page.rotation % 180 != 0
            let w = rot ? box.height : box.width, h = rot ? box.width : box.height
            let s = 2200 / max(w, h)
            let size = CGSize(width: (w * s).rounded(), height: (h * s).rounded())
            let thumb = page.thumbnail(of: size, for: .mediaBox)
            // pastikan latar putih & skala 1
            let img = UIGraphicsImageRenderer(size: thumb.size, format: ImageUtils.format()).image { ctx in
                UIColor.white.setFill()
                ctx.fill(CGRect(origin: .zero, size: thumb.size))
                thumb.draw(at: .zero)
            }
            onPage(i, n, img)
        }
    }

    static func displayName(_ url: URL) -> String {
        url.deletingPathExtension().lastPathComponent
    }
}

struct ToolError: LocalizedError {
    let message: String
    init(_ m: String) { message = m }
    var errorDescription: String? { message }
}
