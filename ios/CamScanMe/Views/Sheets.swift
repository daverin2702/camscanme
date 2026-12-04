import SwiftUI
import PencilKit

/// Header gelap sederhana untuk sheet.
struct SheetHeader: View {
    let title: String
    var trailing: AnyView? = nil
    @Environment(\.dismiss) private var dismiss
    var body: some View {
        HStack {
            Button { dismiss() } label: { Image(systemName: "xmark").font(.system(size: 18)).foregroundColor(.textMain).padding(8) }
            Text(title).font(.system(size: 18, weight: .semibold)).foregroundColor(.textMain)
            Spacer()
            if let trailing { trailing }
        }
        .padding(.horizontal, 10).padding(.vertical, 8)
        .background(Color.header)
    }
}

// MARK: - Pilih Dokumen

struct DocPickerSheet: View {
    let tool: ToolID
    @EnvironmentObject var router: Router
    @EnvironmentObject var store: DocStore
    @State private var chosen: [String] = []
    @State private var query = ""

    var body: some View {
        let multi = tool == .merge
        let list = store.docs.sorted { $0.updated > $1.updated }.filter { query.isEmpty || $0.name.localizedCaseInsensitiveContains(query) }
        VStack(spacing: 0) {
            SheetHeader(title: multi ? "Pilih dokumen untuk digabung" : "Pilih Dokumen · \(tool.label)")
            VStack(spacing: 10) {
                SearchField(text: $query)
                HStack(spacing: 10) {
                    pickButton("Scan baru", "camera") {
                        router.sheet = nil
                        router.scan { imgs in
                            if let d = store.create(images: imgs, name: store.defaultName(store.namePrefix)) { router.onDoc(tool, d.id) }
                        }
                    }
                    pickButton("Impor PDF / gambar", "folder") {
                        router.show(.files([.pdf, .image]) { urls in
                            Task { if let id = await router.importFiles(urls) { router.onDoc(tool, id) } }
                        })
                    }
                }
            }
            .padding(14)
            .background(Color.header)
            ScrollView {
                LazyVStack(spacing: 0) {
                    if list.isEmpty { Text("Belum ada dokumen").foregroundColor(.textSub).padding(40) }
                    ForEach(list) { d in
                        let idx = chosen.firstIndex(of: d.id)
                        HStack(spacing: 14) {
                            DocThumb(doc: d).frame(width: 56, height: 56)
                            VStack(alignment: .leading, spacing: 3) {
                                Text(d.name).foregroundColor(.textMain).lineLimit(1)
                                Text("\(formatDate(d.updated)) · \(d.pages.count) hal").font(.system(size: 13)).foregroundColor(.textSub)
                            }
                            Spacer()
                            if multi {
                                ZStack {
                                    Circle().stroke(idx != nil ? Color.brand : Color.textSub, lineWidth: 1.5)
                                        .background(Circle().fill(idx != nil ? Color.brand : .clear))
                                    if let idx { Text("\(idx + 1)").font(.system(size: 13, weight: .bold)).foregroundColor(.white) }
                                }
                                .frame(width: 26, height: 26)
                            } else {
                                Image(systemName: "chevron.right").foregroundColor(.textSub)
                            }
                        }
                        .padding(.horizontal, 16).padding(.vertical, 9)
                        .contentShape(Rectangle())
                        .onTapGesture {
                            if multi {
                                if let idx { chosen.remove(at: idx) } else { chosen.append(d.id) }
                            } else {
                                router.sheet = nil
                                Task { @MainActor in
                                    try? await Task.sleep(nanoseconds: 400_000_000)
                                    router.onDoc(tool, d.id)
                                }
                            }
                        }
                        .accessibilityIdentifier("pick_\(d.name)")
                    }
                }
            }
            if multi {
                Button {
                    let ids = chosen
                    router.sheet = nil
                    Task { @MainActor in
                        try? await Task.sleep(nanoseconds: 400_000_000)
                        router.mergeDocs(ids)
                    }
                } label: {
                    Text(chosen.count < 2 ? "Pilih minimal 2 dokumen" : "Gabungkan (\(chosen.count))")
                        .font(.system(size: 17, weight: .semibold)).foregroundColor(.white)
                        .frame(maxWidth: .infinity).frame(height: 50)
                        .background(RoundedRectangle(cornerRadius: 10).fill(chosen.count < 2 ? Color.card : Color.brand))
                }
                .disabled(chosen.count < 2)
                .padding(14)
            }
        }
        .background(Color.appBg.ignoresSafeArea())
    }

    private func pickButton(_ t: String, _ icon: String, _ a: @escaping () -> Void) -> some View {
        Button(action: a) {
            Label(t, systemImage: icon).font(.system(size: 14)).foregroundColor(.textMain)
                .frame(maxWidth: .infinity).frame(height: 42)
                .background(RoundedRectangle(cornerRadius: 8).fill(Color.card))
        }
    }
}

// MARK: - Hasil ekspor

struct ExportResultSheet: View {
    let url: URL
    @EnvironmentObject var router: Router

    var body: some View {
        let size = (try? FileManager.default.attributesOfItem(atPath: url.path)[.size] as? NSNumber)?.int64Value ?? 0
        let ext = url.pathExtension.lowercased()
        let tint: Color = ext == "docx" ? .toolBlue : ext == "xlsx" ? .toolGreen : ext == "pptx" ? .toolOrange : ext == "pdf" ? .toolRed : .toolSky
        VStack(spacing: 16) {
            Capsule().fill(Color.line).frame(width: 40, height: 5).padding(.top, 8)
            HStack(spacing: 14) {
                Text(ext.uppercased()).font(.system(size: 14, weight: .bold)).foregroundColor(.white)
                    .frame(width: 54, height: 54).background(RoundedRectangle(cornerRadius: 10).fill(tint))
                VStack(alignment: .leading, spacing: 4) {
                    Text("Berhasil dibuat").font(.system(size: 14)).foregroundColor(.brand)
                    Text(url.lastPathComponent).font(.system(size: 16)).foregroundColor(.textMain).lineLimit(2)
                    Text(formatSize(size)).font(.system(size: 13)).foregroundColor(.textSub)
                }
                Spacer()
            }
            .padding(.horizontal, 20)
            VStack(spacing: 10) {
                big("Bagikan / Buka dengan…", "square.and.arrow.up", true) { router.show(.share([url])) }
                big("Simpan ke File", "folder", false) { router.show(.exportFiles([url])) }
            }
            .padding(.horizontal, 20)
            Spacer()
        }
        .frame(maxWidth: .infinity)
        .background(Color.appBg.ignoresSafeArea())
        .accessibilityIdentifier("export_result")
    }

    private func big(_ t: String, _ icon: String, _ primary: Bool, _ a: @escaping () -> Void) -> some View {
        Button(action: a) {
            Label(t, systemImage: icon).font(.system(size: 16, weight: .semibold))
                .foregroundColor(primary ? .white : .textMain)
                .frame(maxWidth: .infinity).frame(height: 50)
                .background(RoundedRectangle(cornerRadius: 10).fill(primary ? Color.brand : Color.card))
        }
    }
}

// MARK: - Opsi PDF

struct PdfOptionsSheet: View {
    let title: String
    let initialQuality: PdfQuality?
    let done: (PdfOptions) -> Void
    @EnvironmentObject var router: Router
    @State private var o = PdfOptions.defaults
    @State private var usePw = false
    @State private var pw = ""

    var body: some View {
        NavigationStack {
            Form {
                Section("Ukuran kertas") {
                    Picker("Ukuran", selection: $o.size) { ForEach(PaperSize.allCases) { Text($0.rawValue).tag($0) } }
                }
                Section("Kualitas") {
                    Picker("Kualitas", selection: $o.quality) { ForEach(PdfQuality.allCases) { Text($0.rawValue).tag($0) } }
                        .pickerStyle(.inline).labelsHidden()
                }
                Section {
                    Toggle("Margin halaman", isOn: $o.margin)
                    Toggle("Nomor halaman", isOn: $o.pageNumbers)
                    Toggle("Kunci dengan kata sandi", isOn: $usePw)
                    if usePw { SecureField("Kata sandi (min. 4)", text: $pw) }
                }
            }
            .scrollContentBackground(.hidden)
            .background(Color.appBg)
            .navigationTitle(title)
            .navigationBarTitleDisplayMode(.inline)
            .toolbar {
                ToolbarItem(placement: .cancellationAction) { Button("Batal") { router.sheet = nil } }
                ToolbarItem(placement: .confirmationAction) {
                    Button("Buat PDF") {
                        if usePw && pw.count < 4 { router.say("Kata sandi minimal 4 karakter"); return }
                        var r = o
                        r.password = usePw ? pw : nil
                        router.sheet = nil
                        Task { @MainActor in
                            try? await Task.sleep(nanoseconds: 450_000_000)
                            done(r)
                        }
                    }
                    .accessibilityIdentifier("make_pdf")
                }
            }
        }
        .onAppear { if let q = initialQuality { o.quality = q } }
        .presentationDetents([.large])
    }
}

// MARK: - Tag

struct TagSheet: View {
    let initial: [String]
    let done: ([String]) -> Void
    @EnvironmentObject var router: Router
    @EnvironmentObject var store: DocStore
    @State private var tags: [String] = []
    @State private var newTag = ""
    private let presets = ["Kerja", "Pribadi", "Struk", "Kuitansi", "Sekolah", "Kontrak", "Identitas"]

    var body: some View {
        let options = Array(Set(presets + store.allTags + tags)).sorted()
        NavigationStack {
            List {
                Section {
                    HStack {
                        TextField("Tag baru", text: $newTag)
                        Button("Tambah") {
                            let t = newTag.trimmingCharacters(in: .whitespaces)
                            if !t.isEmpty && !tags.contains(t) { tags.append(t) }
                            newTag = ""
                        }
                    }
                }
                Section("Pilih tag") {
                    ForEach(options, id: \.self) { t in
                        Button {
                            if let i = tags.firstIndex(of: t) { tags.remove(at: i) } else { tags.append(t) }
                        } label: {
                            HStack {
                                Text(t).foregroundColor(.textMain)
                                Spacer()
                                if tags.contains(t) { Image(systemName: "checkmark").foregroundColor(.brand) }
                            }
                        }
                    }
                }
            }
            .scrollContentBackground(.hidden)
            .background(Color.appBg)
            .navigationTitle("Tag")
            .navigationBarTitleDisplayMode(.inline)
            .toolbar {
                ToolbarItem(placement: .cancellationAction) { Button("Batal") { router.sheet = nil } }
                ToolbarItem(placement: .confirmationAction) { Button("Simpan") { done(tags); router.sheet = nil } }
            }
        }
        .onAppear { tags = initial }
    }
}

// MARK: - Pilih folder

struct FolderPickerSheet: View {
    let done: (String) -> Void
    @EnvironmentObject var router: Router
    @EnvironmentObject var store: DocStore

    var body: some View {
        NavigationStack {
            List {
                Button { done(""); router.sheet = nil } label: { Label("File (tanpa folder)", systemImage: "tray") }
                ForEach(store.folders) { f in
                    Button { done(f.id); router.sheet = nil } label: { Label(f.name, systemImage: "folder.fill") }
                }
                Button {
                    let f = store.createFolder("Folder \(store.folders.count + 1)")
                    done(f.id); router.sheet = nil
                } label: { Label("Folder baru", systemImage: "folder.badge.plus").foregroundColor(.brand) }
            }
            .scrollContentBackground(.hidden)
            .background(Color.appBg)
            .navigationTitle("Pindahkan ke")
            .navigationBarTitleDisplayMode(.inline)
            .toolbar { ToolbarItem(placement: .cancellationAction) { Button("Batal") { router.sheet = nil } } }
        }
        .presentationDetents([.medium, .large])
    }
}

// MARK: - Tanda tangan (PencilKit)

struct CanvasView: UIViewRepresentable {
    let canvas: PKCanvasView
    var color: UIColor
    var width: CGFloat

    func makeUIView(context: Context) -> PKCanvasView {
        canvas.drawingPolicy = .anyInput
        canvas.backgroundColor = .clear
        canvas.isOpaque = false
        canvas.tool = PKInkingTool(.pen, color: color, width: width)
        return canvas
    }

    func updateUIView(_ v: PKCanvasView, context: Context) {
        v.tool = PKInkingTool(.pen, color: color, width: width)
    }
}

struct SignaturePadSheet: View {
    let done: (UIImage) -> Void
    @EnvironmentObject var router: Router
    @State private var canvas = PKCanvasView()
    @State private var color = 0
    private let colors: [UIColor] = [.black, UIColor(red: 0.05, green: 0.2, blue: 0.7, alpha: 1), UIColor(red: 0.8, green: 0.1, blue: 0.1, alpha: 1)]

    var body: some View {
        VStack(spacing: 0) {
            HStack {
                Button("Batal") { router.sheet = nil }
                Spacer()
                Text("Tanda tangan").font(.headline)
                Spacer()
                Button("Selesai") {
                    let d = canvas.drawing
                    guard !d.bounds.isEmpty else { router.say("Tanda tangan masih kosong"); return }
                    let r = d.bounds.insetBy(dx: -10, dy: -10)
                    let img = d.image(from: r, scale: 3)
                    SignatureStore.save(img)
                    router.sheet = nil
                    done(img)
                }
                .accessibilityIdentifier("sign_done")
            }
            .padding()
            ZStack {
                Color.white
                Text("Tanda tangan di sini").foregroundColor(.gray.opacity(0.35)).font(.system(size: 26))
                Rectangle().fill(Color.gray.opacity(0.3)).frame(height: 1).padding(.horizontal, 30).offset(y: 40)
                CanvasView(canvas: canvas, color: colors[color], width: 4)
            }
            .frame(height: 300)
            .clipShape(RoundedRectangle(cornerRadius: 12))
            .padding(.horizontal)
            HStack(spacing: 18) {
                ForEach(colors.indices, id: \.self) { i in
                    Circle().fill(Color(colors[i])).frame(width: 30, height: 30)
                        .overlay(Circle().stroke(Color.brand, lineWidth: color == i ? 3 : 0).padding(-4))
                        .onTapGesture { color = i }
                }
                Spacer()
                Button { canvas.drawing = PKDrawing() } label: { Label("Hapus", systemImage: "trash") }
            }
            .padding()
            if !SignatureStore.saved.isEmpty {
                Text("Tanda tangan tersimpan").font(.system(size: 13)).foregroundColor(.textSub).frame(maxWidth: .infinity, alignment: .leading).padding(.horizontal)
                ScrollView(.horizontal) {
                    HStack {
                        ForEach(SignatureStore.saved, id: \.self) { u in
                            if let img = UIImage(contentsOfFile: u.path) {
                                Image(uiImage: img).resizable().scaledToFit().frame(height: 60).padding(6)
                                    .background(RoundedRectangle(cornerRadius: 8).fill(Color.white))
                                    .onTapGesture { router.sheet = nil; done(img) }
                            }
                        }
                    }.padding(.horizontal)
                }
            }
            Spacer()
        }
        .background(Color.appBg.ignoresSafeArea())
    }
}

enum SignatureStore {
    static var dir: URL {
        let d = FileManager.default.urls(for: .documentDirectory, in: .userDomainMask)[0].appendingPathComponent("signatures", isDirectory: true)
        try? FileManager.default.createDirectory(at: d, withIntermediateDirectories: true)
        return d
    }
    static var saved: [URL] {
        ((try? FileManager.default.contentsOfDirectory(at: dir, includingPropertiesForKeys: nil)) ?? [])
            .filter { $0.pathExtension == "png" }.sorted { $0.lastPathComponent > $1.lastPathComponent }.prefix(6).map { $0 }
    }
    static func save(_ img: UIImage) {
        try? img.pngData()?.write(to: dir.appendingPathComponent("sig_\(Int(Date().timeIntervalSince1970)).png"))
    }
}
