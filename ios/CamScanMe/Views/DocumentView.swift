import SwiftUI

struct PageThumb: View {
    let url: URL
    var maxSide: CGFloat = 500
    @State private var img: UIImage?
    var body: some View {
        ZStack {
            Color.white
            if let img { Image(uiImage: img).resizable().scaledToFit() } else { ProgressView().tint(.gray) }
        }
        .task(id: url) { img = await Task.detached { ImageUtils.load(url, maxSide: maxSide) }.value }
    }
}

struct DocumentView: View {
    let docId: String
    let initialSelect: Bool
    @EnvironmentObject var router: Router
    @EnvironmentObject var store: DocStore
    @State private var selectMode = false
    @State private var selected = Set<Int>()
    @State private var grid = true
    @State private var unlocked = false

    var body: some View {
        Group {
            if let doc = store.get(docId) {
                if doc.locked && !store.unlockedDocs.contains(docId) && !unlocked {
                    lockedView(doc)
                } else {
                    content(doc)
                }
            } else {
                Color.appBg.onAppear { router.pop() }
            }
        }
        .toolbar(.hidden, for: .navigationBar)
        .onAppear { if initialSelect { selectMode = true } }
    }

    private func lockedView(_ doc: ScanDoc) -> some View {
        VStack(spacing: 16) {
            topBar(doc)
            Spacer()
            Image(systemName: "lock.fill").font(.system(size: 56)).foregroundColor(.textSub)
            Text("Dokumen terkunci").foregroundColor(.textMain)
            Button("Buka dengan kata sandi") {
                router.ask("Dokumen \"\(doc.name)\" terkunci", placeholder: "Kata sandi", confirm: "Buka", secure: true) { pw in
                    if store.checkLock(doc, pw) { store.unlockedDocs.insert(doc.id); unlocked = true } else { router.say("Kata sandi salah") }
                }
            }
            .buttonStyle(.borderedProminent)
            Spacer()
        }
        .background(Color.appBg.ignoresSafeArea())
    }

    private func topBar(_ doc: ScanDoc) -> some View {
        HStack(spacing: 6) {
            Button {
                if selectMode { selectMode = false; selected = [] } else { router.pop() }
            } label: { Image(systemName: selectMode ? "xmark" : "chevron.left").font(.system(size: 20)).padding(8) }
            .accessibilityIdentifier("back")
            if selectMode {
                Text("\(selected.count) halaman dipilih").font(.system(size: 18))
                Spacer()
                Button(selected.count == doc.pages.count ? "Batal pilih" : "Pilih semua") {
                    selected = selected.count == doc.pages.count ? [] : Set(doc.pages.indices)
                }
            } else {
                Button {
                    router.ask("Ganti nama", initial: doc.name) { store.rename(doc.id, $0) }
                } label: {
                    HStack(spacing: 6) {
                        Text(doc.name).font(.system(size: 18, weight: .semibold)).lineLimit(1)
                        Image(systemName: "pencil").font(.system(size: 15)).foregroundColor(.textSub)
                    }
                }
                Spacer()
                Button { grid.toggle() } label: { Image(systemName: grid ? "rectangle.grid.1x2" : "square.grid.2x2").padding(6) }
                moreMenu(doc)
            }
        }
        .foregroundColor(.textMain)
        .padding(.horizontal, 8).padding(.vertical, 6)
        .background(Color.header)
    }

    private func moreMenu(_ doc: ScanDoc) -> some View {
        Menu {
            Section {
                Button { savePDF(doc) } label: { Label("Simpan PDF ke File", systemImage: "square.and.arrow.down") }
                Button { shareJPG(doc) } label: { Label("Bagikan sebagai JPG", systemImage: "photo") }
                Button { addImport() } label: { Label("Impor gambar", systemImage: "photo.on.rectangle") }
                Button { insertPDF() } label: { Label("Sisipkan halaman dari PDF", systemImage: "doc.badge.plus") }
                Button { store.insertBlank(doc.id, at: doc.pages.count) } label: { Label("Tambah halaman kosong", systemImage: "doc") }
            }
            Section {
                Button { router.push(.ocr(doc.id, .text)) } label: { Label("Ekstrak teks (OCR)", systemImage: "text.viewfinder") }
                Button { router.run(.toWord, docId: doc.id) } label: { Label("Ke Word", systemImage: "doc.text") }
                Button { router.run(.toExcel, docId: doc.id) } label: { Label("Ke Excel", systemImage: "tablecells") }
                Button { router.run(.toPPT, docId: doc.id) } label: { Label("Ke PPT", systemImage: "rectangle.on.rectangle") }
                Button { router.run(.pdfToLong, docId: doc.id) } label: { Label("PDF ke Gambar Panjang", systemImage: "rectangle.split.1x2") }
                Button { router.run(.pdfToImg, docId: doc.id) } label: { Label("Simpan halaman ke Foto", systemImage: "photo.stack") }
            }
            Section {
                Button { router.run(.sign, docId: doc.id) } label: { Label("Tanda tangani", systemImage: "signature") }
                Button { router.run(.watermark, docId: doc.id) } label: { Label("Tambah Tanda Air", systemImage: "drop") }
                Button { router.run(.removeMarks, docId: doc.id) } label: { Label("Hapus Penanda", systemImage: "scribble") }
                Button { router.push(.reorder(doc.id)) } label: { Label("Urutkan Ulang Halaman", systemImage: "arrow.up.arrow.down") }
                Button { router.push(.collage(doc.id)) } label: { Label("Gabungkan Beberapa Gambar", systemImage: "square.grid.2x2") }
                Button { router.run(.lock, docId: doc.id) } label: { Label("Kunci PDF (kata sandi)", systemImage: "lock.doc") }
                Button { router.run(.compress, docId: doc.id) } label: { Label("Kompres PDF", systemImage: "arrow.down.right.and.arrow.up.left") }
                Button { router.run(.print, docId: doc.id) } label: { Label("Cetak", systemImage: "printer") }
            }
            Section {
                Button { selectMode = true } label: { Label("Pilih halaman", systemImage: "checkmark.circle") }
                Button {
                    if let d = store.duplicate(doc.id) { router.say("Disalin: \(d.name)") }
                } label: { Label("Duplikat dokumen", systemImage: "plus.square.on.square") }
                Button { router.show(.tags(doc.tags) { store.setTags([doc.id], $0) }) } label: { Label("Tag", systemImage: "tag") }
                Button { router.show(.folderPicker { store.moveToFolder([doc.id], $0); router.say("Dipindahkan") }) } label: { Label("Pindahkan ke folder", systemImage: "folder") }
                Button {
                    if doc.locked { store.setLock(doc.id, nil); router.say("Kunci dihapus") }
                    else {
                        router.ask("Kunci dokumen", message: "Kata sandi diminta setiap membuka dokumen ini di aplikasi.",
                                   placeholder: "Kata sandi (min. 4)", confirm: "Kunci", secure: true) { pw in
                            guard pw.count >= 4 else { router.say("Minimal 4 karakter"); return }
                            store.setLock(doc.id, pw); store.unlockedDocs.insert(doc.id); router.say("Dokumen dikunci")
                        }
                    }
                } label: { Label(doc.locked ? "Hapus kunci dokumen" : "Kunci dokumen", systemImage: doc.locked ? "lock.open" : "lock") }
                Button(role: .destructive) {
                    router.confirm("Hapus dokumen", "Pindahkan \"\(doc.name)\" ke Sampah?") { store.deleteDocs([doc.id]); router.pop() }
                } label: { Label("Hapus dokumen", systemImage: "trash") }
            }
        } label: { Image(systemName: "ellipsis.circle").font(.system(size: 20)).padding(6) }
        .accessibilityIdentifier("doc_more")
    }

    private func content(_ doc: ScanDoc) -> some View {
        VStack(spacing: 0) {
            topBar(doc)
            HStack {
                Text("\(formatDate(doc.updated)) · \(doc.pages.count) halaman · \(formatSize(store.totalSize(doc)))")
                if !doc.tags.isEmpty { Text("· " + doc.tags.joined(separator: ", ")).foregroundColor(.brand) }
                Spacer()
            }
            .font(.system(size: 13)).foregroundColor(.textSub)
            .padding(.horizontal, 16).padding(.vertical, 8)

            ScrollView {
                if doc.pages.isEmpty {
                    VStack(spacing: 10) {
                        Image(systemName: "doc").font(.system(size: 50)).foregroundColor(.textSub)
                        Text("Belum ada halaman").foregroundColor(.textSub)
                    }.padding(60)
                }
                LazyVGrid(columns: Array(repeating: GridItem(.flexible(), spacing: 14), count: grid ? 2 : 1), spacing: 16) {
                    ForEach(Array(doc.pages.enumerated()), id: \.element) { i, p in
                        pageCell(doc, i, p)
                    }
                    if !selectMode {
                        Button { addScan(doc) } label: {
                            VStack(spacing: 8) {
                                Image(systemName: "plus").font(.system(size: 30))
                                Text("Tambah halaman").font(.system(size: 14))
                            }
                            .foregroundColor(.brand)
                            .frame(maxWidth: .infinity)
                            .aspectRatio(grid ? 0.72 : 2.5, contentMode: .fit)
                            .background(RoundedRectangle(cornerRadius: 6).stroke(Color.brand, style: StrokeStyle(lineWidth: 1.5, dash: [6])))
                        }
                    }
                }
                .padding(16)
                Spacer(minLength: 80)
            }
            bottomBar(doc)
        }
        .background(Color.appBg.ignoresSafeArea())
    }

    private func pageCell(_ doc: ScanDoc, _ i: Int, _ p: String) -> some View {
        let checked = selected.contains(i)
        return VStack(spacing: 6) {
            PageThumb(url: store.pageURL(doc.id, p), maxSide: grid ? 500 : 1100)
                .aspectRatio(grid ? 0.72 : nil, contentMode: .fit)
                .frame(maxWidth: .infinity)
                .clipShape(RoundedRectangle(cornerRadius: 4))
                .overlay(RoundedRectangle(cornerRadius: 4).stroke(checked ? Color.brand : .clear, lineWidth: 3))
                .overlay(alignment: .topTrailing) {
                    if selectMode {
                        Image(systemName: checked ? "checkmark.circle.fill" : "circle")
                            .font(.system(size: 24)).foregroundColor(checked ? .brand : .gray).padding(6)
                    }
                }
                .overlay(alignment: .bottomLeading) {
                    Text("\(i + 1)").font(.system(size: 12, weight: .bold)).foregroundColor(.white)
                        .padding(.horizontal, 7).padding(.vertical, 2)
                        .background(Capsule().fill(Color.black.opacity(0.6))).padding(6)
                }
            HStack {
                Text(doc.titles[p] ?? "Halaman \(i + 1)").font(.system(size: 13)).foregroundColor(.textSub).lineLimit(1)
                Spacer()
                if !selectMode { pageMenu(doc, i, p) }
            }
        }
        .contentShape(Rectangle())
        .onTapGesture {
            if selectMode { if checked { selected.remove(i) } else { selected.insert(i) } }
            else { router.push(.pageEdit(doc.id, i)) }
        }
        .onLongPressGesture { selectMode = true; selected.insert(i) }
        .accessibilityIdentifier("page_\(i)")
    }

    private func pageMenu(_ doc: ScanDoc, _ i: Int, _ p: String) -> some View {
        Menu {
            Button { router.push(.editor(doc.id, i, nil)) } label: { Label("Edit / Filter", systemImage: "slider.horizontal.3") }
            Button { router.push(.editor(doc.id, i, "crop")) } label: { Label("Potong ulang", systemImage: "crop") }
            Button {
                Task { await store.transformPages(doc.id, [i]) { ImageUtils.rotate($0, degrees: 90) } }
            } label: { Label("Putar 90°", systemImage: "rotate.right") }
            Button {
                router.ask("Judul halaman", initial: doc.titles[p] ?? "") { store.setPageTitle(doc.id, p, $0) }
            } label: { Label("Judul halaman", systemImage: "textformat") }
            if i > 0 { Button { store.movePage(doc.id, from: i, to: i - 1) } label: { Label("Pindah ke depan", systemImage: "arrow.left") } }
            if i < doc.pages.count - 1 { Button { store.movePage(doc.id, from: i, to: i + 1) } label: { Label("Pindah ke belakang", systemImage: "arrow.right") } }
            Button { store.insertBlank(doc.id, at: i + 1) } label: { Label("Sisipkan halaman kosong", systemImage: "doc.badge.plus") }
            Button(role: .destructive) {
                router.confirm("Hapus halaman", "Hapus halaman \(i + 1)?") { store.deletePage(doc.id, i) }
            } label: { Label("Hapus halaman", systemImage: "trash") }
        } label: { Image(systemName: "ellipsis").foregroundColor(.textSub).padding(6) }
    }

    private func bottomBar(_ doc: ScanDoc) -> some View {
        HStack {
            if selectMode {
                let idx = selected.sorted()
                action("square.and.arrow.up", "Bagikan") {
                    guard !idx.isEmpty else { return }
                    router.show(.share(idx.map { store.pageURL(doc.id, doc.pages[$0]) }))
                }
                action("text.viewfinder", "Teks") {
                    guard let f = idx.first else { return }
                    _ = f; router.push(.ocr(doc.id, .text))
                }
                action("rotate.right", "Putar") {
                    Task { await store.transformPages(doc.id, idx) { ImageUtils.rotate($0, degrees: 90) } }
                }
                action("scissors", "Pisahkan") {
                    guard !idx.isEmpty else { router.say("Pilih halaman dulu"); return }
                    if let d = store.extract(doc.id, idx) {
                        selectMode = false; selected = []
                        router.say("Dokumen baru: \(d.name)")
                        router.openDoc(d.id)
                    }
                }
                action("trash", "Hapus") {
                    guard !idx.isEmpty else { return }
                    router.confirm("Hapus halaman", "Hapus \(idx.count) halaman?") {
                        for i in idx.reversed() { store.deletePage(doc.id, i) }
                        selected = []; selectMode = false
                    }
                }
            } else {
                action("camera.badge.ellipsis", "Tambah") { addScan(doc) }
                action("slider.horizontal.3", "Edit") { if !doc.pages.isEmpty { router.push(.pageEdit(doc.id, 0)) } }
                action("square.and.arrow.up", "Bagikan") { router.sharePDF(doc.id) }
                action("doc.text", "Ke Word") { router.run(.toWord, docId: doc.id) }
                action("signature", "Tanda tangani") { router.run(.sign, docId: doc.id) }
            }
        }
        .padding(.top, 8).padding(.bottom, 4)
        .background(Color.header.ignoresSafeArea(edges: .bottom))
    }

    private func action(_ icon: String, _ label: String, _ a: @escaping () -> Void) -> some View {
        Button(action: a) {
            VStack(spacing: 4) {
                Image(systemName: icon).font(.system(size: 20))
                Text(label).font(.system(size: 11))
            }
            .foregroundColor(.textMain)
            .frame(maxWidth: .infinity)
        }
        .accessibilityIdentifier("act_\(label)")
    }

    // MARK: aksi

    private func addScan(_ doc: ScanDoc) {
        router.choice = ChoiceItem(title: "Tambah halaman", options: [
            ("Scan dengan kamera", { router.scan { store.addPages(doc.id, $0) } }),
            ("Dari galeri", { addImport() }),
            ("Dari PDF", { insertPDF() }),
        ])
    }

    private func addImport() {
        router.pickPhotos(50) { store.addPages(docId, $0) }
    }

    private func insertPDF() {
        router.show(.files([.pdf]) { urls in
            Task {
                _ = await router.work("Membuka PDF…") {
                    var pages: [UIImage] = []
                    for u in urls { try PDFTools.renderPages(u) { _, _, img in pages.append(img) } }
                    store.addPages(docId, pages)
                    return pages.count
                }
            }
        })
    }

    private func savePDF(_ doc: ScanDoc) {
        router.show(.pdfOptions("Simpan PDF", doc.id, nil) { o in
            Task {
                let u = await router.work("Membuat PDF…") { await PDFTools.make(doc: doc, options: o) }
                if let u = u ?? nil { router.show(.exportFiles([u])) }
            }
        })
    }

    private func shareJPG(_ doc: ScanDoc) {
        let urls = doc.pages.enumerated().map { (i, p) -> URL in
            let out = Exports.url("\(doc.name)_\(i + 1)", "jpg")
            try? FileManager.default.removeItem(at: out)
            try? FileManager.default.copyItem(at: store.pageURL(doc.id, p), to: out)
            return out
        }
        router.show(.share(urls))
    }
}
