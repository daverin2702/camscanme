import SwiftUI
import UniformTypeIdentifiers
import VisionKit

enum OCRMode: String, Hashable { case text, translate, solve }

enum CamMode: String, CaseIterable, Identifiable, Hashable {
    case idphoto, timestamp, text, word, qr, translate, formula
    var id: String { rawValue }
    var label: String {
        switch self {
        case .idphoto: return "Pas Foto"
        case .timestamp: return "Stempel waktu"
        case .text: return "Ekstrak Teks"
        case .word: return "Ke Word"
        case .qr: return "Scan Kode QR"
        case .translate: return "Terjemahan"
        case .formula: return "Rumus"
        }
    }
    var about: String {
        switch self {
        case .idphoto: return "Foto wajah lalu buat pas foto (ukuran per negara) dengan latar merah, biru atau putih, plus lembar cetak A4."
        case .timestamp: return "Foto dengan tanggal, jam, alamat (OpenStreetMap) dan koordinat GPS tercetak di pojok."
        case .text: return "Foto dokumen lalu teksnya dikenali (OCR) tanpa internet: salin, edit, bagikan, simpan .txt."
        case .word: return "Foto dokumen lalu ubah menjadi file Word (.docx) berisi teks yang bisa diedit."
        case .qr: return "Arahkan kamera ke kode QR atau barcode, hasilnya langsung muncul."
        case .translate: return "Terjemahan langsung: terjemahan muncul menimpa teks asli secara realtime. Tekan jepret untuk membekukan gambar."
        case .formula: return "Foto soal hitungan atau persamaan x, lalu dapatkan jawaban beserta langkahnya."
        }
    }
}

enum Route: Hashable {
    case doc(String, Bool)
    case pageEdit(String, Int)
    case editor(String, Int, String?)
    case ocr(String, OCRMode)
    case pdfTools
    case reorder(String)
    case collage(String)
    case idCard
    case camera(CamMode)
    case count(URL)
}

enum SheetKind {
    case photos(Int, ([UIImage]) -> Void)
    case files([UTType], ([URL]) -> Void)
    case systemCamera((UIImage) -> Void)
    case share([Any])
    case exportFiles([URL])
    case docPicker(ToolID)
    case exportResult(URL)
    case pdfOptions(String, String, PdfQuality?, (PdfOptions) -> Void)
    case idPhoto(UIImage)
    case tags([String], ([String]) -> Void)
    case folderPicker((String) -> Void)
    case signaturePad((UIImage) -> Void)
}

struct SheetItem: Identifiable { let id = UUID(); let kind: SheetKind }
struct ScannerItem: Identifiable { let id = UUID(); let limit: Int; let done: ([UIImage]) -> Void }

struct AlertItem: Identifiable {
    let id = UUID()
    let title: String
    var message: String = ""
    var field: String? = nil
    var placeholder = ""
    var secure = false
    var confirm = "OK"
    var destructive = false
    var action: (String) -> Void = { _ in }
}

struct ChoiceItem: Identifiable {
    let id = UUID()
    let title: String
    let options: [(String, () -> Void)]
}

@MainActor
final class Router: ObservableObject {
    static let shared = Router()

    @Published var path: [Route] = []
    @Published var tab = 0
    @Published var busy: String?
    @Published var toast: String?
    @Published var sheet: SheetItem?
    @Published var scanner: ScannerItem?
    @Published var alert: AlertItem?
    @Published var choice: ChoiceItem?
    @Published var qrText: String?

    var store: DocStore { DocStore.shared }

    // MARK: navigasi

    func push(_ r: Route) { path.append(r) }
    func pop() { if !path.isEmpty { path.removeLast() } }
    func replaceTop(_ r: Route) { if path.isEmpty { path.append(r) } else { path[path.count - 1] = r } }
    func openDoc(_ id: String, select: Bool = false) { push(.doc(id, select)) }

    func show(_ k: SheetKind) {
        if sheet != nil {
            sheet = nil
            Task { @MainActor in
                try? await Task.sleep(nanoseconds: 450_000_000)
                self.sheet = SheetItem(kind: k)
            }
        } else {
            sheet = SheetItem(kind: k)
        }
    }

    func say(_ m: String) {
        toast = m
        Task { @MainActor in
            try? await Task.sleep(nanoseconds: 2_800_000_000)
            if self.toast == m { self.toast = nil }
        }
    }

    func work<T>(_ msg: String, _ op: () async throws -> T) async -> T? {
        busy = msg
        defer { busy = nil }
        do { return try await op() } catch {
            say("Gagal: \(error.localizedDescription)")
            return nil
        }
    }

    func ask(_ title: String, message: String = "", initial: String = "", placeholder: String = "", confirm: String = "Simpan",
             secure: Bool = false, _ action: @escaping (String) -> Void) {
        alert = AlertItem(title: title, message: message, field: initial, placeholder: placeholder, secure: secure, confirm: confirm, action: action)
    }

    func confirm(_ title: String, _ message: String, confirm: String = "Hapus", _ action: @escaping () -> Void) {
        alert = AlertItem(title: title, message: message, field: nil, confirm: confirm, destructive: true, action: { _ in action() })
    }

    func scan(limit: Int = 50, _ done: @escaping ([UIImage]) -> Void) {
        // Simulator / perangkat tanpa pemindai: pakai galeri
        if !VNDocumentCameraViewController.isSupported { pickPhotos(limit, done); return }
        scanner = ScannerItem(limit: limit, done: done)
    }
    func pickPhotos(_ limit: Int, _ done: @escaping ([UIImage]) -> Void) { show(.photos(limit, done)) }

    func photoSource(_ title: String, _ done: @escaping (UIImage) -> Void) {
        choice = ChoiceItem(title: title, options: [
            ("Kamera", { self.show(.systemCamera(done)) }),
            ("Galeri", { self.pickPhotos(1) { if let f = $0.first { done(f) } } }),
        ])
    }

    // MARK: impor

    func importOpened(_ url: URL) {
        let acc = url.startAccessingSecurityScopedResource()
        Task {
            let id = await importFiles([url])
            if acc { url.stopAccessingSecurityScopedResource() }
            if let id { path = []; openDoc(id) }
        }
    }

    func importFiles(_ urls: [URL]) async -> String? {
        var last: String?
        var images: [UIImage] = []
        for u in urls {
            let isPDF = u.pathExtension.lowercased() == "pdf" || (UTType(filenameExtension: u.pathExtension)?.conforms(to: .pdf) ?? false)
            if isPDF {
                let r: String? = await work("Membuka PDF…") {
                    let d = store.createEmpty(name: PDFTools.displayName(u), tag: "pdf")
                    var pages: [UIImage] = []
                    try PDFTools.renderPages(u) { i, n, img in
                        pages.append(img)
                        _ = (i, n)
                    }
                    store.addPages(d.id, pages)
                    return d.id
                }
                if let r { last = r }
            } else if let img = ImageUtils.load(u, maxSide: 2600) {
                images.append(img)
            }
        }
        if !images.isEmpty, let d = store.create(images: images, name: store.defaultName(store.namePrefix)) { last = d.id }
        return last
    }

    // MARK: alat

    func run(_ tool: ToolID, docId: String? = nil) {
        if let docId, tool.needsDoc, tool != .merge { onDoc(tool, docId); return }
        switch tool {
        case .scan:
            scan { imgs in
                if let d = self.store.create(images: imgs, name: self.store.defaultName(self.store.namePrefix)) { self.openDoc(d.id) }
            }
        case .pdfTools: push(.pdfTools)
        case .importImage:
            pickPhotos(50) { imgs in
                if let d = self.store.create(images: imgs, name: self.store.defaultName(self.store.namePrefix)) { self.openDoc(d.id) }
            }
        case .importFile:
            show(.files([.pdf, .image]) { urls in
                Task { if let id = await self.importFiles(urls) { self.openDoc(id) } }
            })
        case .idCard: push(.idCard)
        case .qr: push(.camera(.qr))
        case .all: path = []; tab = 2
        case .extractText: push(.camera(.text))
        case .formula, .solver: push(.camera(.formula))
        case .translate: push(.camera(.translate))
        case .timestamp: push(.camera(.timestamp))
        case .idPhoto: push(.camera(.idphoto))
        case .book:
            scan { imgs in
                Task {
                    let id: String? = await self.work("Memisahkan halaman buku…") {
                        let d = self.store.createEmpty(name: self.store.defaultName("Buku"), tag: "book")
                        for img in imgs {
                            let s = ImageUtils.pixelSize(img)
                            if s.width > s.height * 1.1, let cg = ImageUtils.normalize(img, maxSide: 100_000).cgImage {
                                let half = cg.width / 2
                                if let l = cg.cropping(to: CGRect(x: 0, y: 0, width: half, height: cg.height)),
                                   let r = cg.cropping(to: CGRect(x: half, y: 0, width: cg.width - half, height: cg.height)) {
                                    self.store.append(d.id, UIImage(cgImage: l))
                                    self.store.append(d.id, UIImage(cgImage: r))
                                }
                            } else {
                                self.store.append(d.id, img)
                            }
                        }
                        return d.id
                    }
                    if let id { self.openDoc(id) }
                }
            }
        case .slide: scanFiltered("Slide", .enhance)
        case .whiteboard: scanFiltered("Papan Tulis", .magic)
        case .restorePhoto:
            photoSource("Pulihkan Foto") { img in
                Task {
                    let out = await Task.detached { ImageFilters.restorePhoto(img) }.value
                    if let d = self.store.create(images: [out], name: self.store.defaultName("Foto Pulih"), tag: "photo") { self.openDoc(d.id) }
                }
            }
        case .count:
            photoSource("CountCam") { img in
                let u = Exports.url("countcam_\(Int(Date().timeIntervalSince1970))", "jpg")
                try? img.jpegData(compressionQuality: 0.92)?.write(to: u)
                self.push(.count(u))
            }
        default:
            if tool.needsDoc { show(.docPicker(tool)) }
        }
    }

    private func scanFiltered(_ prefix: String, _ f: ScanFilter) {
        scan { imgs in
            Task {
                let outs = await Task.detached { imgs.map { ImageFilters.apply($0, f) } }.value
                if let d = self.store.create(images: outs, name: self.store.defaultName(prefix)) { self.openDoc(d.id) }
            }
        }
    }

    /// Dipanggil setelah dokumen dipilih di Pilih Dokumen.
    func onDoc(_ tool: ToolID, _ id: String) {
        guard let doc = store.get(id) else { return }
        if doc.locked && !store.unlockedDocs.contains(id) {
            ask("Dokumen \"\(doc.name)\" terkunci", placeholder: "Kata sandi", confirm: "Buka", secure: true) { pw in
                if self.store.checkLock(doc, pw) { self.store.unlockedDocs.insert(id); self.onDoc(tool, id) }
                else { self.say("Kata sandi salah") }
            }
            return
        }
        switch tool {
        case .sign: push(.editor(id, 0, "sign"))
        case .smartErase: push(.editor(id, 0, "erase"))
        case .toWord: Task { await exportOffice(doc, "docx") }
        case .toExcel: Task { await exportOffice(doc, "xlsx") }
        case .toPPT: Task { await exportOffice(doc, "pptx") }
        case .pdfToImg:
            let urls = doc.pages.map { store.pageURL(id, $0) }
            Task {
                let n: Int? = await work("Menyimpan ke Foto…") {
                    for u in urls { if let img = ImageUtils.load(u, maxSide: 4000) { UIImageWriteToSavedPhotosAlbum(img, nil, nil, nil) } }
                    return urls.count
                }
                if let n { say("\(n) gambar disimpan ke Foto") }
            }
        case .pdfToLong:
            let urls = doc.pages.map { store.pageURL(id, $0) }
            Task {
                let u: URL? = await work("Menyambung halaman…") {
                    guard let img = await Task.detached(operation: { Compose.longImage(urls) }).value else { throw ToolError("Gagal membuat gambar") }
                    UIImageWriteToSavedPhotosAlbum(img, nil, nil, nil)
                    let u = Exports.url(doc.name + "_panjang", "jpg")
                    try img.jpegData(compressionQuality: 0.88)?.write(to: u)
                    return u
                }
                if let u { say("Gambar panjang disimpan ke Foto"); show(.exportResult(u)) }
            }
        case .watermark:
            ask("Tambah Tanda Air", initial: "RAHASIA", placeholder: "Teks tanda air", confirm: "Terapkan") { t in
                guard !t.isEmpty else { return }
                Task {
                    self.busy = "Menambahkan tanda air…"
                    await self.store.transformAll(id, progress: { i, n in self.busy = "Menambahkan tanda air… \(i)/\(n)" }) { ImageFilters.watermark($0, t) }
                    self.busy = nil
                    self.openDoc(id)
                }
            }
        case .removeMarks:
            Task {
                busy = "Menghapus coretan…"
                await store.transformAll(id, progress: { i, n in self.busy = "Menghapus coretan… \(i)/\(n)" }) { ImageFilters.removeMarks($0) }
                busy = nil
                openDoc(id)
            }
        case .split: say("Pilih halaman, lalu tekan Pisahkan"); openDoc(id, select: true)
        case .reorder: push(.reorder(id))
        case .lock:
            ask("Kunci PDF dengan kata sandi", message: "PDF hanya bisa dibuka dengan kata sandi ini. Simpan baik-baik.",
                placeholder: "Kata sandi (min. 4 karakter)", confirm: "Kunci", secure: true) { pw in
                guard pw.count >= 4 else { self.say("Kata sandi minimal 4 karakter"); return }
                Task {
                    var o = PdfOptions.defaults
                    o.password = pw
                    let u = await self.work("Mengunci PDF…") { await PDFTools.make(doc: doc, options: o) }
                    if let u = u ?? nil { self.show(.exportResult(u)) }
                }
            }
        case .compress:
            show(.pdfOptions("Kompres PDF", id, .small) { o in
                Task {
                    let u = await self.work("Membuat PDF…") { await PDFTools.make(doc: doc, options: o) }
                    if let u = u ?? nil {
                        let size = (try? FileManager.default.attributesOfItem(atPath: u.path)[.size] as? NSNumber)?.int64Value ?? 0
                        self.say("Ukuran PDF: \(formatSize(size)) (gambar asli \(formatSize(self.store.totalSize(doc))))")
                        self.show(.exportResult(u))
                    }
                }
            })
        case .print:
            Task {
                let u = await work("Menyiapkan cetak…") { await PDFTools.make(doc: doc, options: .defaults) }
                if let u = u ?? nil {
                    let pc = UIPrintInteractionController.shared
                    let info = UIPrintInfo(dictionary: nil)
                    info.jobName = doc.name
                    info.outputType = .general
                    pc.printInfo = info
                    pc.printingItem = u
                    pc.present(animated: true)
                }
            }
        default: openDoc(id)
        }
    }

    func mergeDocs(_ ids: [String]) {
        ask("Gabungkan File", initial: store.defaultName("Gabungan"), confirm: "Gabungkan") { name in
            if let d = self.store.merge(ids, name: name.isEmpty ? self.store.defaultName("Gabungan") : name) { self.openDoc(d.id) }
        }
    }

    func exportOffice(_ doc: ScanDoc, _ ext: String) async {
        let urls = doc.pages.map { store.pageURL(doc.id, $0) }
        let name = doc.name
        let msg = ext == "docx" ? "Mengenali teks & membuat Word…" : ext == "xlsx" ? "Mengenali tabel & membuat Excel…" : "Membuat PowerPoint…"
        let u: URL? = await work(msg) {
            try await Task.detached(priority: .userInitiated) { () throws -> URL in
                let out = Exports.url(name, ext)
                switch ext {
                case "docx":
                    let pages = urls.map { u in ImageUtils.load(u, maxSide: 2400).map { VisionTools.recognize($0) } ?? "" }
                    try Office.docx(pages: pages).write(to: out)
                case "xlsx":
                    let sheets = urls.enumerated().map { (i, u) in ("Halaman \(i + 1)", ImageUtils.load(u, maxSide: 2400).map { VisionTools.table($0) } ?? []) }
                    try Office.xlsx(sheets: sheets).write(to: out)
                default:
                    var jpgs: [Data] = [], sizes: [CGSize] = []
                    for u in urls {
                        if let img = ImageUtils.load(u, maxSide: 2000), let j = img.jpegData(compressionQuality: 0.85) {
                            jpgs.append(j); sizes.append(ImageUtils.pixelSize(img))
                        }
                    }
                    try Office.pptx(jpegs: jpgs, sizes: sizes).write(to: out)
                }
                return out
            }.value
        }
        if let u { show(.exportResult(u)) }
    }

    func sharePDF(_ id: String) {
        guard let doc = store.get(id) else { return }
        show(.pdfOptions("Bagikan PDF", id, nil) { o in
            Task {
                let u = await self.work("Membuat PDF…") { await PDFTools.make(doc: doc, options: o) }
                if let u = u ?? nil { self.show(.share([u])) }
            }
        })
    }
}
