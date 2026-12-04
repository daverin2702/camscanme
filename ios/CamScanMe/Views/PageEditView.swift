import SwiftUI
import UniformTypeIdentifiers

private struct PageTool: Identifiable { let label: String; let icon: String; let section: Int; let key: String; var id: String { key } }

private let pageTools: [PageTool] = [
    PageTool(label: "Potong", icon: "crop", section: 0, key: "crop"),
    PageTool(label: "Filter", icon: "camera.filters", section: 0, key: "filter"),
    PageTool(label: "Hapus\nCerdas", icon: "wand.and.stars", section: 0, key: "erase"),
    PageTool(label: "Putar", icon: "rotate.right", section: 0, key: "rotate"),
    PageTool(label: "Ambil Ulang", icon: "camera", section: 0, key: "retake"),
    PageTool(label: "Tanda\ntangani", icon: "signature", section: 1, key: "sign"),
    PageTool(label: "Tambahkan\nTeks", icon: "textformat", section: 1, key: "text"),
    PageTool(label: "Kuas", icon: "paintbrush.pointed", section: 1, key: "pen"),
    PageTool(label: "Mosaik", icon: "square.grid.3x3", section: 1, key: "mosaic"),
    PageTool(label: "Tambahkan\ntanda air", icon: "drop", section: 1, key: "watermark"),
    PageTool(label: "Urutkan Ulang\nHalaman", icon: "arrow.up.arrow.down", section: 2, key: "reorder"),
    PageTool(label: "Gabungkan\nBeberapa Gambar", icon: "square.grid.2x2", section: 2, key: "collage"),
    PageTool(label: "Judul\nHalaman", icon: "textformat.size", section: 2, key: "title"),
]
private let sectionNames = ["Gambar", "Tandai", "Halaman"]

/// Layar Edit: geser antar halaman, alat dikelompokkan Gambar / Tandai / Halaman.
struct PageEditView: View {
    let docId: String
    let startIndex: Int
    @EnvironmentObject var router: Router
    @EnvironmentObject var store: DocStore
    @State private var index = 0
    @State private var section = 0
    @State private var ready = false

    var body: some View {
        Group {
            if let doc = store.get(docId), !doc.pages.isEmpty {
                content(doc)
            } else {
                Color.appBg.onAppear { router.pop() }
            }
        }
        .toolbar(.hidden, for: .navigationBar)
        .onAppear {
            if !ready { index = startIndex; ready = true }
        }
    }

    private func content(_ doc: ScanDoc) -> some View {
        let i = min(index, doc.pages.count - 1)
        return VStack(spacing: 0) {
            HStack(spacing: 10) {
                Button { router.pop() } label: { Image(systemName: "xmark").font(.system(size: 24)).padding(8) }
                    .accessibilityIdentifier("back")
                Spacer()
                Button { router.sharePDF(doc.id) } label: {
                    Text("Bagikan").font(.system(size: 16)).padding(.horizontal, 16).padding(.vertical, 8)
                        .overlay(RoundedRectangle(cornerRadius: 6).stroke(Color.textSub))
                }
                Button { router.pop() } label: {
                    Text("Selesai").font(.system(size: 16, weight: .semibold)).foregroundColor(.white)
                        .padding(.horizontal, 16).padding(.vertical, 8)
                        .background(RoundedRectangle(cornerRadius: 6).fill(Color.brand))
                }
            }
            .foregroundColor(.textMain)
            .padding(.horizontal, 10).padding(.vertical, 6)
            .background(Color.header)

            TabView(selection: $index) {
                ForEach(Array(doc.pages.enumerated()), id: \.element) { k, p in
                    PageThumb(url: store.pageURL(doc.id, p), maxSide: 1600)
                        .aspectRatio(contentMode: .fit)
                        .overlay(alignment: .topLeading) {
                            Button {
                                router.confirm("Hapus halaman", "Hapus halaman \(k + 1)?") { store.deletePage(doc.id, k) }
                            } label: {
                                Image(systemName: "trash").foregroundColor(.white).frame(width: 40, height: 40)
                                    .background(Circle().fill(Color(white: 0.33, opacity: 0.6)))
                            }
                            .padding(12)
                        }
                        .padding(.horizontal, 14).padding(.vertical, 18)
                        .tag(k)
                }
            }
            .tabViewStyle(.page(indexDisplayMode: .never))

            if let t = doc.titles[doc.pages[i]] { Text(t).font(.system(size: 15)).foregroundColor(.textMain) }
            HStack(spacing: 0) {
                Button { withAnimation { index = max(0, i - 1) } } label: { Image(systemName: "arrowtriangle.left.fill").padding(12) }
                    .disabled(i == 0)
                Text("\(i + 1)/\(doc.pages.count)").font(.system(size: 18)).padding(.horizontal, 14)
                Button { withAnimation { index = min(doc.pages.count - 1, i + 1) } } label: { Image(systemName: "arrowtriangle.right.fill").padding(12) }
                    .disabled(i >= doc.pages.count - 1)
            }
            .foregroundColor(.white)
            .background(RoundedRectangle(cornerRadius: 8).fill(Color.card))
            .padding(.vertical, 10)

            VStack(alignment: .leading, spacing: 0) {
                ScrollViewReader { proxy in
                    HStack(spacing: 0) {
                        ForEach(sectionNames.indices, id: \.self) { s in
                            Button {
                                section = s
                                withAnimation { proxy.scrollTo(pageTools.first { $0.section == s }!.key, anchor: .leading) }
                            } label: {
                                VStack(spacing: 4) {
                                    Text(sectionNames[s]).font(.system(size: 19)).foregroundColor(section == s ? .brand : .textSub)
                                    Capsule().fill(section == s ? Color.brand : .clear).frame(width: 26, height: 3)
                                }
                                .padding(.horizontal, 12)
                            }
                            .accessibilityIdentifier("psec_\(sectionNames[s])")
                        }
                    }
                    .padding(.leading, 10).padding(.top, 12)
                    ScrollView(.horizontal, showsIndicators: false) {
                        HStack(spacing: 0) {
                            ForEach(Array(pageTools.enumerated()), id: \.element.id) { k, t in
                                if k > 0 && pageTools[k - 1].section != t.section {
                                    Rectangle().fill(Color.line).frame(width: 1, height: 40)
                                }
                                Button { onTool(t.key, doc, i) } label: {
                                    VStack(spacing: 6) {
                                        Image(systemName: t.icon).font(.system(size: 24)).frame(height: 30)
                                        Text(t.label).font(.system(size: 12)).multilineTextAlignment(.center).lineLimit(2)
                                    }
                                    .foregroundColor(.textMain)
                                    .frame(width: 86)
                                    .padding(.vertical, 6)
                                }
                                .id(t.key)
                                .accessibilityIdentifier("ptool_\(t.key)")
                            }
                        }
                    }
                    .padding(.vertical, 12)
                }
            }
            .background(UnevenRounded().fill(Color.header).ignoresSafeArea(edges: .bottom))
        }
        .background(Color(hex: 0x1E1F23).ignoresSafeArea())
    }

    private func onTool(_ key: String, _ doc: ScanDoc, _ i: Int) {
        switch key {
        case "crop": router.push(.editor(doc.id, i, "crop"))
        case "filter": router.push(.editor(doc.id, i, nil))
        case "erase", "sign", "text", "pen", "mosaic": router.push(.editor(doc.id, i, key))
        case "rotate":
            Task {
                router.busy = "Memutar…"
                await store.transformPages(doc.id, [i]) { ImageUtils.rotate($0, degrees: 90) }
                router.busy = nil
            }
        case "retake":
            router.scan(limit: 1) { imgs in if let f = imgs.first { store.replacePage(doc.id, i, f) } }
        case "watermark":
            router.choice = ChoiceItem(title: "Tambahkan tanda air", options: [
                ("Halaman ini saja", { askWatermark(doc, [i]) }),
                ("Semua halaman", { askWatermark(doc, Array(doc.pages.indices)) }),
            ])
        case "reorder": router.push(.reorder(doc.id))
        case "collage": router.push(.collage(doc.id))
        case "title":
            let p = doc.pages[i]
            router.ask("Judul Halaman \(i + 1)", message: "Kosongkan untuk menghapus judul.", initial: doc.titles[p] ?? "") { t in
                store.setPageTitle(doc.id, p, t); router.say("Judul disimpan")
            }
        default: break
        }
    }

    private func askWatermark(_ doc: ScanDoc, _ pages: [Int]) {
        router.ask("Teks tanda air", initial: "RAHASIA", confirm: "Terapkan") { t in
            guard !t.isEmpty else { return }
            Task {
                router.busy = "Menambahkan tanda air…"
                await store.transformPages(doc.id, pages, progress: { a, n in router.busy = "Menambahkan tanda air… \(a)/\(n)" }) { ImageFilters.watermark($0, t) }
                router.busy = nil
            }
        }
    }
}

private struct UnevenRounded: Shape {
    func path(in r: CGRect) -> Path { Path(roundedRect: CGRect(x: r.minX, y: r.minY, width: r.width, height: r.height + 40), cornerRadius: 20) }
}

// MARK: - Urutkan ulang (tahan & seret)

struct ReorderView: View {
    let docId: String
    @EnvironmentObject var router: Router
    @EnvironmentObject var store: DocStore
    @State private var pages: [String] = []
    @State private var selected = Set<String>()
    @State private var dragging: String?

    var body: some View {
        VStack(spacing: 0) {
            SimpleTopBar(title: "Urutkan Ulang Halaman") {
                Button("Simpan") {
                    store.setPageOrder(docId, pages)
                    router.say("Urutan disimpan")
                    router.pop()
                }
                .foregroundColor(.brand).font(.system(size: 17, weight: .semibold))
                .accessibilityIdentifier("reorder_save")
            }
            Text("Tahan lalu seret halaman untuk memindahkan. Ketuk untuk memilih.")
                .font(.system(size: 13)).foregroundColor(.textSub).padding(10)
            ScrollView {
                LazyVGrid(columns: Array(repeating: GridItem(.flexible(), spacing: 12), count: 3), spacing: 14) {
                    ForEach(Array(pages.enumerated()), id: \.element) { i, p in
                        VStack(spacing: 4) {
                            PageThumb(url: store.pageURL(docId, p), maxSide: 360)
                                .aspectRatio(0.72, contentMode: .fit)
                                .clipShape(RoundedRectangle(cornerRadius: 4))
                                .overlay(RoundedRectangle(cornerRadius: 4).stroke(selected.contains(p) ? Color.brand : .clear, lineWidth: 3))
                                .overlay(alignment: .topTrailing) {
                                    Image(systemName: selected.contains(p) ? "checkmark.circle.fill" : "circle")
                                        .foregroundColor(selected.contains(p) ? .brand : .gray).padding(5)
                                }
                                .opacity(dragging == p ? 0.4 : 1)
                            Text("\(i + 1)").font(.system(size: 13)).foregroundColor(.textMain)
                        }
                        .onTapGesture { if selected.contains(p) { selected.remove(p) } else { selected.insert(p) } }
                        .onDrag {
                            dragging = p
                            return NSItemProvider(object: p as NSString)
                        }
                        .onDrop(of: [UTType.text], delegate: PageDrop(item: p, pages: $pages, dragging: $dragging))
                    }
                }
                .padding(14)
            }
            HStack(spacing: 0) {
                bar("arrow.up.to.line", "Ke awal") { moveSelected(toStart: true) }
                bar("arrow.down.to.line", "Ke akhir") { moveSelected(toStart: false) }
                bar("arrow.left.arrow.right", "Balik urutan") { pages.reverse() }
                bar("trash", "Hapus") {
                    guard !selected.isEmpty else { router.say("Pilih halaman dulu"); return }
                    if selected.count == pages.count { router.say("Minimal sisakan satu halaman"); return }
                    pages.removeAll { selected.contains($0) }; selected = []
                }
            }
            .padding(.vertical, 8)
            .background(Color.header.ignoresSafeArea(edges: .bottom))
        }
        .background(Color.appBg.ignoresSafeArea())
        .toolbar(.hidden, for: .navigationBar)
        .onAppear { if pages.isEmpty { pages = store.get(docId)?.pages ?? [] } }
    }

    private func moveSelected(toStart: Bool) {
        guard !selected.isEmpty else { router.say("Pilih halaman dulu"); return }
        let sel = pages.filter { selected.contains($0) }
        let rest = pages.filter { !selected.contains($0) }
        pages = toStart ? sel + rest : rest + sel
    }

    private func bar(_ icon: String, _ label: String, _ a: @escaping () -> Void) -> some View {
        Button(action: a) {
            VStack(spacing: 4) { Image(systemName: icon).font(.system(size: 19)); Text(label).font(.system(size: 11)) }
                .foregroundColor(.textMain).frame(maxWidth: .infinity)
        }
    }
}

private struct PageDrop: DropDelegate {
    let item: String
    @Binding var pages: [String]
    @Binding var dragging: String?

    func dropEntered(info: DropInfo) {
        guard let d = dragging, d != item, let from = pages.firstIndex(of: d), let to = pages.firstIndex(of: item) else { return }
        withAnimation(.easeInOut(duration: 0.15)) {
            pages.move(fromOffsets: IndexSet(integer: from), toOffset: to > from ? to + 1 : to)
        }
    }
    func dropUpdated(info: DropInfo) -> DropProposal? { DropProposal(operation: .move) }
    func performDrop(info: DropInfo) -> Bool { dragging = nil; return true }
}

// MARK: - Gabungkan Beberapa Gambar (kolase)

struct CollageView: View {
    let docId: String
    @EnvironmentObject var router: Router
    @EnvironmentObject var store: DocStore
    @State private var sources: [URL] = []
    @State private var template: Compose.Template = .r2c1
    @State private var paper: Compose.Paper = .a4
    @State private var watermark = ""
    @State private var previews: [UIImage] = []
    @State private var showTemplates = true

    var body: some View {
        VStack(spacing: 0) {
            SimpleTopBar(title: "Gabungkan Beberapa Gambar") {
                Button("Simpan") { save() }.foregroundColor(.brand).font(.system(size: 17, weight: .semibold))
                    .accessibilityIdentifier("collage_save")
            }
            ScrollView {
                VStack(spacing: 16) {
                    if previews.isEmpty { ProgressView().padding(60) }
                    ForEach(Array(previews.enumerated()), id: \.offset) { i, img in
                        Image(uiImage: img).resizable().scaledToFit().shadow(radius: 3)
                            .overlay(alignment: .bottomTrailing) {
                                Text("\(i + 1)/\(previews.count)").font(.system(size: 12)).foregroundColor(.white)
                                    .padding(.horizontal, 8).padding(.vertical, 3)
                                    .background(Capsule().fill(Color.black.opacity(0.6))).padding(8)
                            }
                    }
                }
                .padding(20)
            }
            .background(Color(hex: 0x1E1F23))
            VStack(alignment: .leading, spacing: 10) {
                HStack {
                    Picker("Kertas", selection: $paper) { ForEach(Compose.Paper.allCases) { Text($0.rawValue).tag($0) } }
                        .pickerStyle(.segmented)
                    Button { router.pickPhotos(30) { imgs in addImages(imgs) } } label: { Image(systemName: "photo.badge.plus").font(.system(size: 20)) }
                        .padding(.leading, 8)
                }
                ScrollView(.horizontal, showsIndicators: false) {
                    HStack(spacing: 10) {
                        ForEach(Compose.Template.allCases) { t in
                            VStack(spacing: 4) {
                                templateIcon(t).frame(width: 46, height: 60)
                                    .overlay(RoundedRectangle(cornerRadius: 3).stroke(template == t ? Color.brand : Color.line, lineWidth: 2))
                                Text(t.rawValue).font(.system(size: 11)).foregroundColor(template == t ? .brand : .textMain)
                            }
                            .onTapGesture { template = t }
                        }
                    }
                }
                HStack {
                    Image(systemName: "drop").foregroundColor(.textSub)
                    TextField("Tanda air (opsional)", text: $watermark).foregroundColor(.textMain)
                }
                .padding(10).background(RoundedRectangle(cornerRadius: 8).fill(Color.field))
                Text("\(sources.count) gambar · \(template.perPage) per halaman").font(.system(size: 12)).foregroundColor(.textSub)
            }
            .padding(14)
            .background(Color.header.ignoresSafeArea(edges: .bottom))
        }
        .background(Color.appBg.ignoresSafeArea())
        .toolbar(.hidden, for: .navigationBar)
        .onAppear {
            if sources.isEmpty, let d = store.get(docId) { sources = d.pages.map { store.pageURL(docId, $0) } }
        }
        .task(id: "\(template.rawValue)|\(paper.rawValue)|\(watermark)|\(sources.count)") { await render() }
    }

    private func templateIcon(_ t: Compose.Template) -> some View {
        ZStack {
            Color.white
            if t.fixedMM != nil {
                VStack(spacing: 3) { ForEach(0..<t.rows, id: \.self) { _ in RoundedRectangle(cornerRadius: 1).fill(Color.gray).frame(width: 26, height: 15) } }
            } else {
                VStack(spacing: 2) {
                    ForEach(0..<t.rows, id: \.self) { _ in
                        HStack(spacing: 2) { ForEach(0..<t.cols, id: \.self) { _ in Rectangle().fill(Color.gray) } }
                    }
                }
                .padding(4)
            }
        }
    }

    private func addImages(_ imgs: [UIImage]) {
        for img in imgs {
            let u = Exports.url("kolase_\(UUID().uuidString.prefix(6))", "jpg")
            try? img.jpegData(compressionQuality: 0.9)?.write(to: u)
            sources.append(u)
        }
    }

    private func pages(_ k: CGFloat, _ maxSide: CGFloat) async -> [UIImage] {
        let src = sources, t = template, p = paper, w = watermark
        return await Task.detached {
            let imgs = src.compactMap { ImageUtils.load($0, maxSide: maxSide) }
            return stride(from: 0, to: imgs.count, by: t.perPage).map { i in
                Compose.collage(Array(imgs[i..<min(imgs.count, i + t.perPage)]), t: t, paper: p, pxPerMM: k, watermark: w.isEmpty ? nil : w)
            }
        }.value
    }

    private func render() async {
        try? await Task.sleep(nanoseconds: 250_000_000)
        if Task.isCancelled { return }
        previews = await pages(3.2, 700)
    }

    private func save() {
        guard !sources.isEmpty else { return }
        Task {
            router.busy = "Menyusun halaman…"
            let out = await pages(8, 2000)
            let name = (store.get(docId)?.name ?? "Dokumen") + " (gabungan)"
            let d = store.create(images: out, name: name, tag: "collage")
            router.busy = nil
            if let d { router.pop(); router.replaceTop(.doc(d.id, false)) }
        }
    }
}
