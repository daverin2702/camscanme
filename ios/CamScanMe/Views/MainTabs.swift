import SwiftUI

/// Indeks teks (OCR) di latar belakang agar kolom Cari juga menemukan isi dokumen.
@MainActor
final class SearchIndex: ObservableObject {
    static let shared = SearchIndex()
    @Published private(set) var texts: [String: String] = [:]
    @Published private(set) var progress: String?
    @AppStorage("ocr_index") var enabled = true
    private var running = false

    func kick() {
        guard !running else { return }
        running = true
        Task {
            let store = DocStore.shared
            for d in store.docs {
                if let t = try? String(contentsOf: store.ocrURL(d.id), encoding: .utf8) { texts[d.id] = t }
            }
            if enabled {
                let pending = store.docs.filter { !FileManager.default.fileExists(atPath: store.ocrURL($0.id).path) && !$0.pages.isEmpty && !$0.locked }
                for (i, d) in pending.enumerated() {
                    progress = "Mengindeks teks \(i + 1)/\(pending.count)"
                    let urls = d.pages.map { store.pageURL(d.id, $0) }
                    let text = await Task.detached(priority: .background) {
                        urls.compactMap { ImageUtils.load($0, maxSide: 2000).map { VisionTools.recognize($0) } }.joined(separator: "\n\n")
                    }.value
                    try? text.write(to: store.ocrURL(d.id), atomically: true, encoding: .utf8)
                    texts[d.id] = text
                }
            }
            progress = nil
            running = false
        }
    }

    /// (cocok?, potongan teks)
    func match(_ d: ScanDoc, _ q: String) -> (Bool, String?) {
        if q.isEmpty { return (true, nil) }
        if d.name.localizedCaseInsensitiveContains(q) || d.tags.contains(where: { $0.localizedCaseInsensitiveContains(q) }) { return (true, nil) }
        guard let t = texts[d.id], let r = t.range(of: q, options: .caseInsensitive) else { return (false, nil) }
        let start = t.index(r.lowerBound, offsetBy: -25, limitedBy: t.startIndex) ?? t.startIndex
        let end = t.index(r.upperBound, offsetBy: 35, limitedBy: t.endIndex) ?? t.endIndex
        return (true, "…" + t[start..<end].replacingOccurrences(of: "\n", with: " ") + "…")
    }
}

struct MainTabs: View {
    @EnvironmentObject var router: Router
    @EnvironmentObject var store: DocStore
    @StateObject private var index = SearchIndex.shared
    @State private var selected = Set<String>()

    private let tabs: [(String, String)] = [("Beranda", "house.fill"), ("File", "doc.text.fill"), ("Alat", "square.grid.2x2.fill"), ("Saya", "person.fill")]

    var body: some View {
        VStack(spacing: 0) {
            Group {
                switch router.tab {
                case 0: HomeTab(selected: $selected)
                case 1: FilesTab(selected: $selected)
                case 2: ToolsTab()
                default: MeTab()
                }
            }
            .frame(maxWidth: .infinity, maxHeight: .infinity)
            if !selected.isEmpty && router.tab <= 1 { selectionBar }
            HStack {
                ForEach(Array(tabs.enumerated()), id: \.offset) { i, t in
                    Button { router.tab = i } label: {
                        VStack(spacing: 4) {
                            Image(systemName: t.1).font(.system(size: 20))
                            Text(t.0).font(.system(size: 12))
                        }
                        .foregroundColor(router.tab == i ? .brand : .textSub)
                        .frame(maxWidth: .infinity)
                    }
                    .accessibilityIdentifier("tab_\(t.0)")
                }
            }
            .padding(.top, 8).padding(.bottom, 4)
            .background(Color.header.ignoresSafeArea(edges: .bottom))
        }
        .background(Color.appBg.ignoresSafeArea())
        .onAppear { index.kick() }
        .onChange(of: store.all.count) { _ in index.kick() }
    }

    private var selectionBar: some View {
        HStack(spacing: 18) {
            Button { selected = [] } label: { Image(systemName: "xmark") }
            Text("\(selected.count) dipilih").foregroundColor(.textMain)
            Spacer()
            Button {
                if selected.count == 1, let id = selected.first { router.sharePDF(id) } else { router.say("Pilih satu dokumen untuk dibagikan") }
            } label: { Image(systemName: "square.and.arrow.up") }
            Button {
                if selected.count < 2 { router.say("Pilih minimal 2 dokumen"); return }
                let ids = store.docs.filter { selected.contains($0.id) }.map { $0.id }
                selected = []
                router.mergeDocs(ids)
            } label: { Image(systemName: "square.stack.3d.up") }
            Button {
                let ids = Array(selected)
                router.show(.folderPicker { fid in store.moveToFolder(ids, fid); router.say("\(ids.count) dokumen dipindahkan") })
                selected = []
            } label: { Image(systemName: "folder") }
            Button {
                let ids = Array(selected)
                let first = store.get(ids.first ?? "")?.tags ?? []
                router.show(.tags(first) { t in store.setTags(ids, t) })
                selected = []
            } label: { Image(systemName: "tag") }
            Button {
                let ids = Array(selected)
                router.confirm("Hapus dokumen", "Pindahkan \(ids.count) dokumen ke Sampah? Bisa dipulihkan selama 30 hari.") {
                    store.deleteDocs(ids)
                }
                selected = []
            } label: { Image(systemName: "trash") }
        }
        .font(.system(size: 19))
        .foregroundColor(.textMain)
        .padding(.horizontal, 16).padding(.vertical, 12)
        .background(Color.card)
    }
}

// MARK: - Komponen

struct SearchField: View {
    @Binding var text: String
    var hint = "Cari"
    var body: some View {
        HStack(spacing: 10) {
            Image(systemName: "magnifyingglass").foregroundColor(.textSub)
            TextField("", text: $text, prompt: Text(hint).foregroundColor(.textSub))
                .foregroundColor(.textMain)
                .autocorrectionDisabled()
                .accessibilityIdentifier("search")
            if !text.isEmpty {
                Button { text = "" } label: { Image(systemName: "xmark.circle.fill").foregroundColor(.textSub) }
            }
        }
        .padding(.horizontal, 14)
        .frame(height: 48)
        .background(RoundedRectangle(cornerRadius: 12).fill(Color.field))
    }
}

struct DocThumb: View {
    let doc: ScanDoc
    @EnvironmentObject var store: DocStore
    @State private var img: UIImage?

    var body: some View {
        ZStack(alignment: .topLeading) {
            Rectangle().fill(doc.locked ? Color.card : Color.white)
            if doc.locked {
                Image(systemName: "lock.fill").font(.system(size: 24)).foregroundColor(.textSub)
                    .frame(maxWidth: .infinity, maxHeight: .infinity)
            } else if let img {
                Image(uiImage: img).resizable().scaledToFill()
                    .frame(maxWidth: .infinity, maxHeight: .infinity).clipped()
            }
            if doc.tag == "pdf" {
                Image(systemName: "doc.richtext.fill")
                    .font(.system(size: 12)).foregroundColor(.white)
                    .frame(width: 22, height: 22)
                    .background(RoundedRectangle(cornerRadius: 4).fill(Color.toolRed))
                    .padding(5)
            }
        }
        .clipShape(RoundedRectangle(cornerRadius: 3))
        .task(id: doc.pages.first) {
            guard let p = doc.pages.first, !doc.locked else { img = nil; return }
            let u = store.pageURL(doc.id, p)
            img = await Task.detached { ImageUtils.load(u, maxSide: 300) }.value
        }
    }
}

struct DocRow: View {
    let doc: ScanDoc
    let checked: Bool
    var snippet: String? = nil
    let onTap: () -> Void
    let onCheck: () -> Void

    var body: some View {
        HStack(spacing: 16) {
            DocThumb(doc: doc).frame(width: 78, height: 78)
            VStack(alignment: .leading, spacing: 5) {
                Text(doc.name).font(.system(size: 17)).foregroundColor(.textMain).lineLimit(1)
                if let snippet { Text(snippet).font(.system(size: 13)).foregroundColor(.brand).lineLimit(2) }
                if !doc.tags.isEmpty {
                    HStack(spacing: 4) {
                        ForEach(doc.tags.prefix(3), id: \.self) { t in
                            Text(t).font(.system(size: 11)).foregroundColor(.brand)
                                .padding(.horizontal, 6).padding(.vertical, 1)
                                .background(RoundedRectangle(cornerRadius: 4).fill(Color.brandLight))
                        }
                    }
                }
                HStack(spacing: 6) {
                    Text(formatDate(doc.updated))
                    if doc.pages.count > 1 {
                        Text("|").foregroundColor(.line)
                        Image(systemName: "rectangle.portrait").font(.system(size: 11))
                        Text("\(doc.pages.count)")
                    }
                }
                .font(.system(size: 14)).foregroundColor(.textSub)
            }
            Spacer(minLength: 0)
            Button(action: onCheck) {
                RoundedRectangle(cornerRadius: 4)
                    .stroke(checked ? Color.brand : Color.textSub, lineWidth: 1.5)
                    .background(RoundedRectangle(cornerRadius: 4).fill(checked ? Color.brand : .clear))
                    .overlay(checked ? Image(systemName: "checkmark").font(.system(size: 14, weight: .bold)).foregroundColor(.white) : nil)
                    .frame(width: 26, height: 26)
            }
            .buttonStyle(.plain)
        }
        .padding(.horizontal, 16).padding(.vertical, 10)
        .background(checked ? Color.brandLight : Color.clear)
        .contentShape(Rectangle())
        .onTapGesture(perform: onTap)
        .onLongPressGesture(perform: onCheck)
        .accessibilityIdentifier("doc_\(doc.name)")
    }
}

private func toggle(_ s: inout Set<String>, _ id: String) { if s.contains(id) { s.remove(id) } else { s.insert(id) } }

// MARK: - Beranda

struct HomeTab: View {
    @EnvironmentObject var router: Router
    @EnvironmentObject var store: DocStore
    @ObservedObject var index = SearchIndex.shared
    @Binding var selected: Set<String>
    @State private var query = ""

    var body: some View {
        let shown: [ScanDoc] = query.isEmpty
            ? Array(store.docs.sorted { $0.updated > $1.updated }.prefix(20))
            : store.docs.filter { index.match($0, query).0 }
        ZStack(alignment: .bottomTrailing) {
            ScrollView {
                VStack(spacing: 0) {
                    VStack(spacing: 10) {
                        SearchField(text: $query)
                        LazyVGrid(columns: Array(repeating: GridItem(.flexible()), count: 4), spacing: 6) {
                            ForEach(homeTools) { t in ToolCell(tool: t) { router.run(t) } }
                        }
                    }
                    .padding(.horizontal, 16).padding(.top, 10).padding(.bottom, 18)
                    .background(Color.header)

                    HStack {
                        Text(query.isEmpty ? "Terkini" : "Hasil pencarian").font(.system(size: 22)).foregroundColor(.textMain)
                        Spacer()
                        Button { router.tab = 1 } label: {
                            HStack(spacing: 2) { Text("Lihat Semua"); Image(systemName: "chevron.right") }
                                .font(.system(size: 15)).foregroundColor(.textSub)
                        }
                    }
                    .padding(.horizontal, 18).padding(.top, 18).padding(.bottom, 6)
                    .background(UnevenTop().fill(Color.appBg))
                    .background(Color.header)

                    if shown.isEmpty {
                        VStack(spacing: 8) {
                            Image(systemName: "doc.text").font(.system(size: 54)).foregroundColor(.textSub)
                            Text(query.isEmpty ? "Belum ada dokumen" : "Tidak ditemukan").foregroundColor(.textSub)
                            if query.isEmpty { Text("Tekan tombol kamera untuk memindai").font(.system(size: 13)).foregroundColor(.textSub) }
                        }
                        .padding(.top, 50)
                    }
                    ForEach(Array(shown.enumerated()), id: \.element.id) { i, d in
                        DocRow(doc: d, checked: selected.contains(d.id), snippet: query.isEmpty ? nil : index.match(d, query).1,
                               onTap: { if selected.isEmpty { router.openDoc(d.id) } else { toggle(&selected, d.id) } },
                               onCheck: { toggle(&selected, d.id) })
                        if i == 0 && selected.isEmpty && query.isEmpty {
                            HStack(spacing: 14) {
                                QuickButton(label: "Bagikan") { router.sharePDF(d.id) }
                                QuickButton(label: "Ke Word", sparkle: true) { router.run(.toWord, docId: d.id) }
                                QuickButton(label: "Lihat") { router.openDoc(d.id) }
                            }
                            .padding(.horizontal, 16).padding(.vertical, 4)
                            Rectangle().fill(Color.line).frame(height: 1).padding(.horizontal, 16).padding(.vertical, 10)
                        }
                    }
                    Spacer(minLength: 110)
                }
            }
            .background(Color.appBg)
            Button { router.run(.scan) } label: {
                Image(systemName: "camera.fill").font(.system(size: 30)).foregroundColor(.white)
                    .frame(width: 72, height: 72)
                    .background(Circle().fill(Color.brand))
                    .shadow(radius: 6)
            }
            .padding(22)
            .accessibilityIdentifier("fab_scan")
        }
    }
}

private struct UnevenTop: Shape {
    func path(in r: CGRect) -> Path {
        Path(roundedRect: CGRect(x: r.minX, y: r.minY, width: r.width, height: r.height + 30), cornerRadius: 22)
    }
}

private struct QuickButton: View {
    let label: String
    var sparkle = false
    let action: () -> Void
    var body: some View {
        Button(action: action) {
            HStack(spacing: 6) {
                if sparkle { Text("✦").foregroundColor(.brand) }
                Text(label).foregroundColor(.textMain)
            }
            .font(.system(size: 16))
            .frame(maxWidth: .infinity).frame(height: 46)
            .background(RoundedRectangle(cornerRadius: 8).fill(Color.card))
        }
        .buttonStyle(.plain)
    }
}

// MARK: - File

struct FilesTab: View {
    @EnvironmentObject var router: Router
    @EnvironmentObject var store: DocStore
    @ObservedObject var index = SearchIndex.shared
    @Binding var selected: Set<String>
    @State private var query = ""
    @State private var sort = 0
    @State private var grid = false
    @State private var folderId: String?
    @State private var tagFilter: String?
    @State private var showTrash = false

    private let sorts = ["Terbaru", "Terlama", "Nama A-Z", "Jumlah halaman"]

    var body: some View {
        let folder = store.folders.first { $0.id == folderId }
        let searching = !query.isEmpty
        var snippets: [String: String] = [:]
        let shown: [ScanDoc] = store.docs.filter { d in
            let okTag = tagFilter == nil || d.tags.contains(tagFilter!)
            let okFolder = searching || tagFilter != nil || d.folder == (folderId ?? "")
            let m = index.match(d, query)
            if let s = m.1 { snippets[d.id] = s }
            return okTag && okFolder && m.0
        }.sorted { a, b in
            switch sort {
            case 1: return a.updated < b.updated
            case 2: return a.name.lowercased() < b.name.lowercased()
            case 3: return a.pages.count > b.pages.count
            default: return a.updated > b.updated
            }
        }
        let usedTags = Array(Set(store.docs.flatMap { $0.tags })).sorted()

        VStack(spacing: 0) {
            VStack(alignment: .leading, spacing: 10) {
                HStack {
                    if folderId != nil || showTrash {
                        Button { if showTrash { showTrash = false } else { folderId = nil } } label: { Image(systemName: "chevron.left") }
                    }
                    Text(showTrash ? "Sampah" : folder?.name ?? "File").font(.system(size: 28, weight: .bold)).lineLimit(1)
                    Spacer()
                    if !showTrash {
                        if folderId == nil {
                            Button {
                                router.ask("Folder baru", placeholder: "Nama folder", confirm: "Buat") { n in _ = store.createFolder(n) }
                            } label: { Image(systemName: "folder.badge.plus") }
                        }
                        Menu {
                            ForEach(sorts.indices, id: \.self) { i in
                                Button { sort = i } label: { Label(sorts[i], systemImage: sort == i ? "checkmark" : "") }
                            }
                        } label: { Image(systemName: "arrow.up.arrow.down") }
                        Button { grid.toggle() } label: { Image(systemName: grid ? "list.bullet" : "square.grid.2x2") }
                    } else if !store.trash.isEmpty {
                        Button("Kosongkan") {
                            let ids = store.trash.map { $0.id }
                            router.confirm("Kosongkan Sampah", "Hapus permanen \(ids.count) dokumen?") { store.purge(ids) }
                        }.foregroundColor(.toolRed)
                    }
                }
                .font(.system(size: 20)).foregroundColor(.textMain)
                if !showTrash {
                    SearchField(text: $query, hint: "Cari nama, tag, atau isi teks")
                    if !usedTags.isEmpty {
                        ScrollView(.horizontal, showsIndicators: false) {
                            HStack(spacing: 8) {
                                chip("Semua", on: tagFilter == nil) { tagFilter = nil }
                                ForEach(usedTags, id: \.self) { t in chip(t, on: tagFilter == t) { tagFilter = t } }
                            }
                        }
                    }
                } else {
                    Text("Dokumen di Sampah dihapus permanen setelah 30 hari.").font(.system(size: 13)).foregroundColor(.textSub)
                }
            }
            .padding(.horizontal, 16).padding(.vertical, 10)
            .background(Color.header)

            ScrollView {
                LazyVStack(spacing: 0) {
                    if showTrash {
                        if store.trash.isEmpty { Text("Sampah kosong").foregroundColor(.textSub).padding(40) }
                        ForEach(store.trash) { d in
                            HStack(spacing: 12) {
                                DocThumb(doc: d).frame(width: 60, height: 60)
                                VStack(alignment: .leading) {
                                    Text(d.name).foregroundColor(.textMain).lineLimit(1)
                                    Text("Dihapus permanen dalam \(30 - Int((DocStore.now() - d.deletedAt) / 86_400_000)) hari")
                                        .font(.system(size: 12)).foregroundColor(.textSub)
                                }
                                Spacer()
                                Button("Pulihkan") { store.restore([d.id]) }.foregroundColor(.brand)
                                Button { store.purge([d.id]) } label: { Image(systemName: "trash.slash").foregroundColor(.toolRed) }
                            }
                            .padding(.horizontal, 16).padding(.vertical, 10)
                        }
                    } else {
                        if folderId == nil && !searching && tagFilter == nil {
                            ForEach(store.folders) { f in folderRow(f) }
                        }
                        if shown.isEmpty {
                            VStack(spacing: 6) {
                                Image(systemName: "doc.text").font(.system(size: 54)).foregroundColor(.textSub)
                                Text(searching ? "Tidak ditemukan" : "Belum ada dokumen").foregroundColor(.textSub)
                            }.padding(.top, 50)
                        }
                        if grid {
                            LazyVGrid(columns: Array(repeating: GridItem(.flexible(), spacing: 12), count: 3), spacing: 14) {
                                ForEach(shown) { d in
                                    VStack(alignment: .leading, spacing: 4) {
                                        DocThumb(doc: d).aspectRatio(0.75, contentMode: .fit)
                                            .overlay(alignment: .topTrailing) {
                                                if selected.contains(d.id) {
                                                    Image(systemName: "checkmark.square.fill").foregroundColor(.brand).padding(4)
                                                }
                                            }
                                        Text(d.name).font(.system(size: 12)).foregroundColor(.textMain).lineLimit(2)
                                    }
                                    .onTapGesture { if selected.isEmpty { router.openDoc(d.id) } else { toggle(&selected, d.id) } }
                                    .onLongPressGesture { toggle(&selected, d.id) }
                                }
                            }
                            .padding(14)
                        } else {
                            ForEach(shown) { d in
                                DocRow(doc: d, checked: selected.contains(d.id), snippet: snippets[d.id],
                                       onTap: { if selected.isEmpty { router.openDoc(d.id) } else { toggle(&selected, d.id) } },
                                       onCheck: { toggle(&selected, d.id) })
                            }
                        }
                        if folderId == nil && !searching && tagFilter == nil {
                            Button { showTrash = true } label: {
                                HStack {
                                    Image(systemName: "trash")
                                    Text("Sampah")
                                    Spacer()
                                    Text("\(store.trash.count)")
                                    Image(systemName: "chevron.right")
                                }
                                .foregroundColor(.textSub).padding(20)
                            }
                        }
                    }
                    Spacer(minLength: 60)
                }
            }
        }
        .background(Color.appBg)
    }

    private func chip(_ t: String, on: Bool, _ a: @escaping () -> Void) -> some View {
        Button(action: a) {
            Text(t).font(.system(size: 14)).foregroundColor(on ? .white : .textMain)
                .padding(.horizontal, 12).padding(.vertical, 6)
                .background(Capsule().fill(on ? Color.brand : Color.card))
        }
    }

    private func folderRow(_ f: Folder) -> some View {
        let count = store.docs.filter { $0.folder == f.id }.count
        return HStack(spacing: 16) {
            ZStack {
                Image(systemName: "folder.fill").font(.system(size: 50)).foregroundColor(Color(hex: 0xF5B942))
                if f.locked { Image(systemName: "lock.fill").font(.system(size: 16)).foregroundColor(Color(hex: 0x3A2A00)).offset(y: 3) }
            }
            .frame(width: 60, height: 60)
            VStack(alignment: .leading) {
                Text(f.name).font(.system(size: 18)).foregroundColor(.textMain).lineLimit(1)
                Text("\(count) dokumen").font(.system(size: 13)).foregroundColor(.textSub)
            }
            Spacer()
            Menu {
                Button("Ganti nama") {
                    router.ask("Ganti nama folder", initial: f.name) { store.renameFolder(f.id, $0) }
                }
                Button(f.locked ? "Buka kunci folder" : "Kunci folder") {
                    if f.locked {
                        router.ask("Hapus kunci \"\(f.name)\"", placeholder: "Kata sandi", confirm: "Hapus kunci", secure: true) { pw in
                            if store.checkFolderLock(f, pw) { store.setFolderLock(f.id, nil) } else { router.say("Kata sandi salah") }
                        }
                    } else {
                        router.ask("Kunci folder \"\(f.name)\"", message: "Kata sandi diminta setiap membuka folder ini.",
                                   placeholder: "Kata sandi", confirm: "Kunci", secure: true) { pw in
                            if pw.count >= 4 { store.setFolderLock(f.id, pw) } else { router.say("Minimal 4 karakter") }
                        }
                    }
                }
                Button("Hapus folder (isi tetap ada)", role: .destructive) { store.deleteFolder(f.id) }
            } label: { Image(systemName: "ellipsis").foregroundColor(.textSub).padding(10) }
        }
        .padding(.horizontal, 16).padding(.vertical, 8)
        .contentShape(Rectangle())
        .onTapGesture {
            if f.locked && !store.unlockedFolders.contains(f.id) {
                router.ask("Folder \"\(f.name)\" terkunci", placeholder: "Kata sandi", confirm: "Buka", secure: true) { pw in
                    if store.checkFolderLock(f, pw) { store.unlockedFolders.insert(f.id); folderId = f.id } else { router.say("Kata sandi salah") }
                }
            } else { folderId = f.id }
        }
    }
}

// MARK: - Alat

struct ToolsTab: View {
    @EnvironmentObject var router: Router
    @State private var current = 0
    @State private var searching = false
    @State private var query = ""
    @State private var showNew = false

    var body: some View {
        VStack(spacing: 0) {
            VStack(alignment: .leading, spacing: 8) {
                HStack {
                    Text("Alat").font(.system(size: 32, weight: .bold)).foregroundColor(.textMain)
                    Spacer()
                    Button { showNew = true } label: {
                        Label("Yang Baru", systemImage: "sparkles").font(.system(size: 15)).foregroundColor(.brand)
                            .padding(.horizontal, 12).padding(.vertical, 8)
                            .background(RoundedRectangle(cornerRadius: 8).fill(Color.brandLight))
                    }
                    Button { searching.toggle(); query = "" } label: {
                        Image(systemName: searching ? "xmark" : "magnifyingglass").font(.system(size: 20)).foregroundColor(.textMain).padding(8)
                    }
                }
                if searching { SearchField(text: $query, hint: "Cari alat") }
            }
            .padding(.horizontal, 20).padding(.top, 10).padding(.bottom, 6)
            .background(Color.header)

            if searching {
                let found = ToolID.allCases.filter { $0 != .all && (query.isEmpty || $0.label.localizedCaseInsensitiveContains(query)) }
                ScrollView { ToolGrid(tools: found) { router.run($0) }.padding(.top, 12) }
            } else {
                ScrollViewReader { proxy in
                    HStack(spacing: 26) {
                        ForEach(Array(toolSections.enumerated()), id: \.offset) { i, s in
                            Button {
                                current = i
                                withAnimation { proxy.scrollTo(s.id, anchor: .top) }
                            } label: {
                                VStack(spacing: 6) {
                                    Text(s.title).font(.system(size: 19)).foregroundColor(current == i ? .brand : .textSub)
                                    Capsule().fill(current == i ? Color.brand : .clear).frame(width: 34, height: 4)
                                }
                            }
                        }
                        Spacer()
                    }
                    .padding(.horizontal, 20).padding(.top, 6)
                    .background(Color.header)
                    ScrollView {
                        VStack(alignment: .leading, spacing: 0) {
                            ForEach(toolSections) { s in
                                Text(s.title).font(.system(size: 22)).foregroundColor(.textMain)
                                    .padding(.leading, 20).padding(.top, 22).padding(.bottom, 12)
                                    .id(s.id)
                                ToolGrid(tools: s.tools) { router.run($0) }
                            }
                            Spacer(minLength: 260)
                        }
                    }
                }
            }
        }
        .background(Color.appBg)
        .alert("Yang Baru", isPresented: $showNew) {
            Button("OK") {}
        } message: {
            Text("• Versi iPhone CamScanMe\n• Pemindai dengan deteksi tepi otomatis\n• Ke Word, Excel, PPT\n• Kunci PDF, Kompres, Cetak\n• Pas Foto, Kartu ID, Stempel waktu + lokasi OpenStreetMap\n• Terjemahan realtime di kamera")
        }
    }
}

// MARK: - Saya

struct MeTab: View {
    @EnvironmentObject var router: Router
    @EnvironmentObject var store: DocStore
    @ObservedObject var index = SearchIndex.shared
    @State private var pdf = PdfOptions.defaults

    var body: some View {
        let total = store.docs.reduce(Int64(0)) { $0 + store.totalSize($1) }
        let pages = store.docs.reduce(0) { $0 + $1.pages.count }
        ScrollView {
            VStack(alignment: .leading, spacing: 0) {
                VStack(alignment: .leading, spacing: 18) {
                    HStack(spacing: 16) {
                        Image(systemName: "person.fill").font(.system(size: 34)).foregroundColor(.brand)
                            .frame(width: 64, height: 64).background(Circle().fill(Color.brandLight))
                        VStack(alignment: .leading) {
                            Text("Pengguna CamScanMe").font(.system(size: 20, weight: .semibold)).foregroundColor(.textMain)
                            Text("Semua fitur gratis · tersimpan offline di iPhone").font(.system(size: 13)).foregroundColor(.textSub)
                        }
                    }
                    HStack {
                        stat("\(store.docs.count)", "Dokumen")
                        stat("\(pages)", "Halaman")
                        stat(formatSize(total), "Penyimpanan")
                    }
                }
                .padding(20)
                .background(Color.header)

                section("Pengaturan PDF")
                Menu {
                    ForEach(PaperSize.allCases) { s in Button(s.rawValue) { pdf.size = s; pdf.saveAsDefault() } }
                } label: { row("Ukuran halaman default", pdf.size.rawValue) }
                Menu {
                    ForEach(PdfQuality.allCases) { q in Button(q.rawValue) { pdf.quality = q; pdf.saveAsDefault() } }
                } label: { row("Kualitas default", pdf.quality.rawValue) }
                Button { pdf.margin.toggle(); pdf.saveAsDefault() } label: { row("Margin halaman", pdf.margin ? "Ya" : "Tidak") }
                Button { pdf.pageNumbers.toggle(); pdf.saveAsDefault() } label: { row("Nomor halaman", pdf.pageNumbers ? "Ya" : "Tidak") }

                section("Pencarian")
                Button {
                    index.enabled.toggle()
                    if index.enabled { index.kick() }
                } label: { row("Cari isi teks dokumen (indeks OCR)", index.enabled ? "Aktif" : "Mati") }
                Text(index.progress ?? "\(index.texts.count) dari \(store.docs.count) dokumen sudah terindeks")
                    .font(.system(size: 12)).foregroundColor(.textSub).padding(.horizontal, 20)

                section("Umum")
                Button {
                    router.ask("Awalan nama dokumen", initial: store.namePrefix) { store.namePrefix = $0 }
                } label: { row("Awalan nama dokumen", store.namePrefix) }
                Button { Exports.clear(); router.say("Cache dibersihkan") } label: { row("Bersihkan cache ekspor", "") }
                Button {
                    let v = Bundle.main.infoDictionary?["CFBundleShortVersionString"] as? String ?? "-"
                    let b = Bundle.main.infoDictionary?["CFBundleVersion"] as? String ?? "-"
                    router.alert = AlertItem(title: "CamScanMe \(v) (\(b))", message: "Pemindai dokumen offline. Semua dokumen disimpan di iPhone Anda, tidak diunggah ke server mana pun.")
                } label: { row("Tentang aplikasi", "") }
                Spacer(minLength: 40)
            }
        }
        .background(Color.appBg)
    }

    private func stat(_ v: String, _ l: String) -> some View {
        VStack {
            Text(v).font(.system(size: 20, weight: .bold)).foregroundColor(.textMain)
            Text(l).font(.system(size: 12)).foregroundColor(.textSub)
        }.frame(maxWidth: .infinity)
    }

    private func section(_ t: String) -> some View {
        Text(t).font(.system(size: 14, weight: .semibold)).foregroundColor(.brand)
            .padding(.leading, 20).padding(.top, 20).padding(.bottom, 6)
    }

    private func row(_ t: String, _ v: String) -> some View {
        HStack {
            Text(t).font(.system(size: 16)).foregroundColor(.textMain).multilineTextAlignment(.leading)
            Spacer()
            if !v.isEmpty { Text(v).font(.system(size: 14)).foregroundColor(.textSub) }
            Image(systemName: "chevron.right").foregroundColor(.textSub)
        }
        .padding(.horizontal, 20).padding(.vertical, 15)
        .contentShape(Rectangle())
    }
}
