import UIKit
import CryptoKit

struct ScanDoc: Codable, Identifiable, Equatable, Hashable {
    var id: String
    var name: String
    var created: Double
    var updated: Double
    var pages: [String]
    var tag: String = ""
    var folder: String = ""
    var tags: [String] = []
    var lockHash: String = ""
    var deletedAt: Double = 0
    var titles: [String: String] = [:]

    var locked: Bool { !lockHash.isEmpty }
}

struct Folder: Codable, Identifiable, Equatable, Hashable {
    var id: String
    var name: String
    var created: Double
    var lockHash: String = ""
    var locked: Bool { !lockHash.isEmpty }
}

/// Penyimpanan dokumen lokal: setiap dokumen = folder berisi JPEG per halaman, daftar di index.json.
@MainActor
final class DocStore: ObservableObject {
    static let shared = DocStore()
    static let defaultTags = ["KTP/ID", "Kwitansi", "Kontrak", "Sekolah", "Pekerjaan", "Keuangan", "Kesehatan", "Pribadi"]

    @Published private(set) var all: [ScanDoc] = []
    @Published private(set) var folders: [Folder] = []
    /// Dokumen yang sudah dibuka kuncinya pada sesi ini.
    var unlockedDocs = Set<String>()
    var unlockedFolders = Set<String>()

    let root: URL

    var docs: [ScanDoc] { all.filter { $0.deletedAt == 0 } }
    var trash: [ScanDoc] { all.filter { $0.deletedAt > 0 }.sorted { $0.deletedAt > $1.deletedAt } }

    init() {
        root = FileManager.default.urls(for: .documentDirectory, in: .userDomainMask)[0]
            .appendingPathComponent("docs", isDirectory: true)
        try? FileManager.default.createDirectory(at: root, withIntermediateDirectories: true)
        load()
        let limit = Self.now() - 30 * 24 * 3600 * 1000
        let old = all.filter { $0.deletedAt > 0 && $0.deletedAt < limit }.map { $0.id }
        if !old.isEmpty { purge(old) }
    }

    static func now() -> Double { Date().timeIntervalSince1970 * 1000 }

    private var indexURL: URL { root.appendingPathComponent("index.json") }
    private var foldersURL: URL { root.appendingPathComponent("folders.json") }

    private func load() {
        if let d = try? Data(contentsOf: indexURL), let l = try? JSONDecoder().decode([ScanDoc].self, from: d) { all = l }
        if let d = try? Data(contentsOf: foldersURL), let l = try? JSONDecoder().decode([Folder].self, from: d) { folders = l }
    }

    private func persist() {
        if let d = try? JSONEncoder().encode(all) { try? d.write(to: indexURL, options: .atomic) }
    }

    private func persistFolders() {
        if let d = try? JSONEncoder().encode(folders) { try? d.write(to: foldersURL, options: .atomic) }
    }

    func dir(_ id: String) -> URL { root.appendingPathComponent(id, isDirectory: true) }
    func pageURL(_ docId: String, _ page: String) -> URL { dir(docId).appendingPathComponent(page) }
    func ocrURL(_ id: String) -> URL { dir(id).appendingPathComponent("ocr.txt") }
    func get(_ id: String) -> ScanDoc? { all.first { $0.id == id } }

    func image(_ docId: String, _ page: String, maxSide: CGFloat = 2600) -> UIImage? {
        ImageUtils.load(pageURL(docId, page), maxSide: maxSide)
    }

    func defaultName(_ prefix: String = "CamScanMe") -> String {
        let f = DateFormatter()
        f.locale = Locale(identifier: "id_ID")
        f.dateFormat = "yyyy-MM-dd HH.mm"
        return "\(prefix) \(f.string(from: Date()))"
    }

    var namePrefix: String {
        get { UserDefaults.standard.string(forKey: "name_prefix") ?? "CamScanMe" }
        set { UserDefaults.standard.set(newValue.isEmpty ? "CamScanMe" : newValue, forKey: "name_prefix"); objectWillChange.send() }
    }

    private func newPageName() -> String {
        "p_\(Int(Date().timeIntervalSince1970 * 1000))_\(UUID().uuidString.prefix(6)).jpg"
    }

    /// Simpan gambar sebagai halaman (JPEG, sisi panjang maks 2600 px). Mengembalikan nama file.
    func savePage(_ docId: String, _ img: UIImage) -> String {
        let name = newPageName()
        try? FileManager.default.createDirectory(at: dir(docId), withIntermediateDirectories: true)
        let n = ImageUtils.normalize(img, maxSide: 2600)
        if let data = n.jpegData(compressionQuality: 0.9) { try? data.write(to: pageURL(docId, name)) }
        return name
    }

    private func mutate(_ id: String, touch: Bool = true, _ f: (inout ScanDoc) -> Void) {
        guard let i = all.firstIndex(where: { $0.id == id }) else { return }
        var d = all[i]
        f(&d)
        if touch { d.updated = Self.now() }
        all[i] = d
        persist()
    }

    private func invalidateOCR(_ id: String) { try? FileManager.default.removeItem(at: ocrURL(id)) }

    // MARK: - Dokumen

    @discardableResult
    func create(images: [UIImage], name: String? = nil, tag: String = "") -> ScanDoc? {
        guard !images.isEmpty else { return nil }
        var d = createEmpty(name: name ?? defaultName(namePrefix), tag: tag)
        let pages = images.map { savePage(d.id, $0) }
        mutate(d.id) { $0.pages = pages }
        d.pages = pages
        return get(d.id)
    }

    @discardableResult
    func createEmpty(name: String, tag: String = "") -> ScanDoc {
        let id = UUID().uuidString
        try? FileManager.default.createDirectory(at: dir(id), withIntermediateDirectories: true)
        let now = Self.now()
        let d = ScanDoc(id: id, name: name, created: now, updated: now, pages: [], tag: tag)
        all.insert(d, at: 0)
        persist()
        return d
    }

    func append(_ docId: String, _ img: UIImage) {
        let n = savePage(docId, img)
        invalidateOCR(docId)
        mutate(docId) { $0.pages.append(n) }
    }

    func addPages(_ docId: String, _ imgs: [UIImage]) {
        let names = imgs.map { savePage(docId, $0) }
        invalidateOCR(docId)
        mutate(docId) { $0.pages += names }
    }

    func replacePage(_ docId: String, _ index: Int, _ img: UIImage) {
        guard let d = get(docId), d.pages.indices.contains(index) else { return }
        let old = d.pages[index]
        let n = savePage(docId, img)
        invalidateOCR(docId)
        mutate(docId) { doc in
            doc.pages[index] = n
            if let t = doc.titles[old] { doc.titles[old] = nil; doc.titles[n] = t }
        }
        try? FileManager.default.removeItem(at: pageURL(docId, old))
    }

    func deletePage(_ docId: String, _ index: Int) {
        guard let d = get(docId), d.pages.indices.contains(index) else { return }
        let old = d.pages[index]
        invalidateOCR(docId)
        mutate(docId) { $0.pages.remove(at: index) }
        try? FileManager.default.removeItem(at: pageURL(docId, old))
        if get(docId)?.pages.isEmpty == true { deleteDocs([docId]) }
    }

    func setPageOrder(_ docId: String, _ pages: [String]) {
        guard let d = get(docId) else { return }
        let removed = Set(d.pages).subtracting(pages)
        invalidateOCR(docId)
        mutate(docId) { doc in doc.pages = pages.filter { d.pages.contains($0) } }
        removed.forEach { try? FileManager.default.removeItem(at: pageURL(docId, $0)) }
    }

    func movePage(_ docId: String, from: Int, to: Int) {
        guard var p = get(docId)?.pages, p.indices.contains(from), p.indices.contains(to) else { return }
        let x = p.remove(at: from)
        p.insert(x, at: to)
        setPageOrder(docId, p)
    }

    func insertBlank(_ docId: String, at: Int) {
        let size = CGSize(width: 1654, height: 2339)
        let fmt = UIGraphicsImageRendererFormat()
        fmt.scale = 1
        let img = UIGraphicsImageRenderer(size: size, format: fmt).image { ctx in
            UIColor.white.setFill()
            ctx.fill(CGRect(origin: .zero, size: size))
        }
        let n = savePage(docId, img)
        invalidateOCR(docId)
        mutate(docId) { doc in doc.pages.insert(n, at: min(max(0, at), doc.pages.count)) }
    }

    func setPageTitle(_ docId: String, _ page: String, _ title: String) {
        let t = title.trimmingCharacters(in: .whitespaces)
        mutate(docId, touch: false) { $0.titles[page] = t.isEmpty ? nil : t }
    }

    func rename(_ id: String, _ name: String) {
        let n = name.trimmingCharacters(in: .whitespaces)
        guard !n.isEmpty else { return }
        mutate(id) { $0.name = n }
    }

    /// Pindahkan ke Sampah (bisa dipulihkan 30 hari).
    func deleteDocs(_ ids: [String]) {
        let now = Self.now()
        for i in all.indices where ids.contains(all[i].id) { all[i].deletedAt = now }
        persist()
    }

    func restore(_ ids: [String]) {
        for i in all.indices where ids.contains(all[i].id) { all[i].deletedAt = 0 }
        persist()
    }

    func purge(_ ids: [String]) {
        all.removeAll { ids.contains($0.id) }
        persist()
        ids.forEach { try? FileManager.default.removeItem(at: dir($0)) }
    }

    private func copyPages(from d: ScanDoc, _ pages: [String], to id: String) -> [String] {
        pages.map { p in
            let n = newPageName()
            try? FileManager.default.copyItem(at: pageURL(d.id, p), to: pageURL(id, n))
            return n
        }
    }

    func merge(_ ids: [String], name: String) -> ScanDoc? {
        let src = ids.compactMap { get($0) }
        guard src.count >= 2 else { return nil }
        let nd = createEmpty(name: name)
        var pages: [String] = []
        for d in src { pages += copyPages(from: d, d.pages, to: nd.id) }
        mutate(nd.id) { $0.pages = pages }
        return get(nd.id)
    }

    func duplicate(_ id: String) -> ScanDoc? {
        guard let d = get(id) else { return nil }
        let nd = createEmpty(name: d.name + " (salinan)", tag: d.tag)
        let pages = copyPages(from: d, d.pages, to: nd.id)
        mutate(nd.id) { $0.pages = pages; $0.tags = d.tags }
        return get(nd.id)
    }

    func extract(_ id: String, _ indices: [Int]) -> ScanDoc? {
        guard let d = get(id) else { return nil }
        let chosen = indices.sorted().compactMap { d.pages.indices.contains($0) ? d.pages[$0] : nil }
        guard !chosen.isEmpty else { return nil }
        let nd = createEmpty(name: d.name + " (bagian)")
        let pages = copyPages(from: d, chosen, to: nd.id)
        mutate(nd.id) { $0.pages = pages }
        return get(nd.id)
    }

    func totalSize(_ d: ScanDoc) -> Int64 {
        d.pages.reduce(Int64(0)) { acc, p in
            let s = (try? FileManager.default.attributesOfItem(atPath: pageURL(d.id, p).path)[.size] as? NSNumber)?.int64Value ?? 0
            return acc + s
        }
    }

    // MARK: - Organisasi

    var allTags: [String] {
        var seen = Set<String>()
        return (Self.defaultTags + all.flatMap { $0.tags }).filter { seen.insert($0).inserted }
    }

    func setTags(_ ids: [String], _ tags: [String]) {
        for i in all.indices where ids.contains(all[i].id) { all[i].tags = tags }
        persist()
    }

    func moveToFolder(_ ids: [String], _ folderId: String) {
        for i in all.indices where ids.contains(all[i].id) { all[i].folder = folderId }
        persist()
    }

    private func hash(_ salt: String, _ pw: String) -> String {
        SHA256.hash(data: Data("\(salt):\(pw)".utf8)).map { String(format: "%02x", $0) }.joined()
    }

    func setLock(_ id: String, _ password: String?) {
        mutate(id, touch: false) { d in d.lockHash = (password ?? "").isEmpty ? "" : hash(d.id, password!) }
    }

    func checkLock(_ d: ScanDoc, _ pw: String) -> Bool { d.lockHash == hash(d.id, pw) }

    func createFolder(_ name: String) -> Folder {
        let f = Folder(id: UUID().uuidString, name: name.isEmpty ? "Folder baru" : name, created: Self.now())
        folders.append(f)
        persistFolders()
        return f
    }

    func renameFolder(_ id: String, _ name: String) {
        guard !name.isEmpty, let i = folders.firstIndex(where: { $0.id == id }) else { return }
        folders[i].name = name
        persistFolders()
    }

    func setFolderLock(_ id: String, _ password: String?) {
        guard let i = folders.firstIndex(where: { $0.id == id }) else { return }
        folders[i].lockHash = (password ?? "").isEmpty ? "" : hash(id, password!)
        persistFolders()
    }

    func checkFolderLock(_ f: Folder, _ pw: String) -> Bool { f.lockHash == hash(f.id, pw) }

    func deleteFolder(_ id: String) {
        for i in all.indices where all[i].folder == id { all[i].folder = "" }
        persist()
        folders.removeAll { $0.id == id }
        persistFolders()
    }

    // MARK: - Ubah gambar

    func transformPages(_ docId: String, _ indices: [Int], progress: ((Int, Int) -> Void)? = nil,
                        _ fn: @escaping (UIImage) -> UIImage) async {
        guard let d = get(docId) else { return }
        for (k, i) in indices.sorted().enumerated() {
            progress?(k + 1, indices.count)
            guard let cur = get(docId), cur.pages.indices.contains(i) else { continue }
            let url = pageURL(docId, cur.pages[i])
            let out: UIImage? = await Task.detached(priority: .userInitiated) {
                guard let img = ImageUtils.load(url, maxSide: 2600) else { return nil }
                return fn(img)
            }.value
            if let out { replacePage(docId, i, out) }
        }
        _ = d
    }

    func transformAll(_ docId: String, progress: ((Int, Int) -> Void)? = nil, _ fn: @escaping (UIImage) -> UIImage) async {
        guard let d = get(docId) else { return }
        await transformPages(docId, Array(d.pages.indices), progress: progress, fn)
    }
}
