import SwiftUI

enum PenKind: String, CaseIterable { case pen = "Pena", highlight = "Stabilo", whiteout = "Tip-Ex", erase = "Hapus Cerdas", mosaic = "Mosaik" }

/// Coretan. Titik ternormalisasi 0..1; tebal relatif terhadap lebar gambar.
struct Ink { var points: [CGPoint]; var color: UIColor; var widthFrac: CGFloat; var kind: PenKind }
/// Teks. pos = kiri-atas (0..1); sizeFrac = tinggi huruf relatif lebar gambar.
struct TextMark { var text: String; var pos: CGPoint; var sizeFrac: CGFloat; var color: UIColor; var bold: Bool }

let penColors: [UIColor] = [.black, UIColor(red: 0.08, green: 0.27, blue: 0.79, alpha: 1), UIColor(red: 0.83, green: 0.18, blue: 0.18, alpha: 1), UIColor(red: 0.18, green: 0.49, blue: 0.2, alpha: 1)]
let highlightColors: [UIColor] = [UIColor(red: 1, green: 0.92, blue: 0.23, alpha: 1), UIColor(red: 0.46, green: 1, blue: 0.01, alpha: 1), UIColor(red: 0.09, green: 1, blue: 1, alpha: 1), UIColor(red: 1, green: 0.5, blue: 0.67, alpha: 1)]

enum Annotate {
    /// Gambar coretan, teks, dan tanda tangan ke gambar ukuran penuh.
    static func apply(_ src: UIImage, inks: [Ink], texts: [TextMark], sig: UIImage?, sigPos: CGPoint, sigFrac: CGFloat) -> UIImage {
        if inks.isEmpty && texts.isEmpty && sig == nil { return src }
        let img = ImageUtils.normalize(src, maxSide: 100_000)
        let W = img.size.width, H = img.size.height
        let mosaic = inks.contains { $0.kind == .mosaic } ? ImageFilters.pixelate(img) : nil
        let fills: [UIColor?] = inks.map { ink in
            guard ink.kind == .erase, !ink.points.isEmpty else { return nil }
            let pad = ink.widthFrac * W * 1.5
            let xs = ink.points.map { $0.x * W }, ys = ink.points.map { $0.y * H }
            let r = CGRect(x: xs.min()! - pad, y: ys.min()! - pad, width: xs.max()! - xs.min()! + pad * 2, height: ys.max()! - ys.min()! + pad * 2)
            return ImageFilters.sampleBackground(img, rect: r)
        }
        return UIGraphicsImageRenderer(size: img.size, format: ImageUtils.format()).image { ctx in
            img.draw(at: .zero)
            let c = ctx.cgContext
            for (k, ink) in inks.enumerated() where !ink.points.isEmpty {
                let path = UIBezierPath()
                path.move(to: CGPoint(x: ink.points[0].x * W, y: ink.points[0].y * H))
                for p in ink.points.dropFirst() { path.addLine(to: CGPoint(x: p.x * W, y: p.y * H)) }
                if ink.points.count == 1 { path.addLine(to: CGPoint(x: ink.points[0].x * W + 0.5, y: ink.points[0].y * H)) }
                path.lineWidth = ink.widthFrac * W
                path.lineJoinStyle = .round
                path.lineCapStyle = ink.kind == .highlight || ink.kind == .whiteout ? .square : .round
                switch ink.kind {
                case .pen: ink.color.setStroke(); path.stroke()
                case .highlight: ink.color.withAlphaComponent(0.38).setStroke(); path.stroke(with: .multiply, alpha: 1)
                case .whiteout: UIColor.white.setStroke(); path.stroke()
                case .erase: (fills[k] ?? .white).setStroke(); path.stroke()
                case .mosaic:
                    guard let mosaic else { continue }
                    c.saveGState()
                    let outline = path.cgPath.copy(strokingWithWidth: path.lineWidth, lineCap: .round, lineJoin: .round, miterLimit: 10)
                    c.addPath(outline); c.clip()
                    mosaic.draw(in: CGRect(origin: .zero, size: img.size))
                    c.restoreGState()
                }
            }
            for t in texts {
                let font = t.bold ? UIFont.boldSystemFont(ofSize: t.sizeFrac * W) : UIFont.systemFont(ofSize: t.sizeFrac * W)
                (t.text as NSString).draw(at: CGPoint(x: t.pos.x * W, y: t.pos.y * H), withAttributes: [.font: font, .foregroundColor: t.color])
            }
            if let sig {
                let w = sigFrac * W, h = w * sig.size.height / sig.size.width
                sig.draw(in: CGRect(x: sigPos.x * W, y: sigPos.y * H, width: w, height: h))
            }
        }
    }
}

struct EditorView: View {
    let docId: String
    @State var index: Int
    let startTool: String?
    @EnvironmentObject var router: Router
    @EnvironmentObject var store: DocStore

    init(docId: String, index: Int, startTool: String?) {
        self.docId = docId
        self._index = State(initialValue: index)
        self.startTool = startTool
    }

    @State private var base: UIImage?
    @State private var previewBase: UIImage?
    @State private var preview: UIImage?
    @State private var mosaicPreview: UIImage?
    @State private var params = EditParams()
    @State private var thumbs: [ScanFilter: UIImage] = [:]
    @State private var tab = 0
    @State private var boxSize: CGSize = .zero

    @State private var inks: [Ink] = []
    @State private var current: [CGPoint] = []
    @State private var texts: [TextMark] = []
    @State private var history: [String] = []
    @State private var drawMode = false
    @State private var penKind: PenKind = .pen
    @State private var penColor: UIColor = .black
    @State private var penWidth: CGFloat = 0.006

    @State private var signature: UIImage?
    @State private var sigPos = CGPoint(x: 0.55, y: 0.78)
    @State private var sigFrac: CGFloat = 0.3
    @State private var dragStart: CGPoint?

    @State private var textEdit: Int? = nil   // -1 = baru
    @State private var cropping = false
    @State private var started = false

    private var pageName: String? { store.get(docId)?.pages[safe: index] }

    var body: some View {
        ZStack {
            Color(hex: 0x22282C).ignoresSafeArea()
            VStack(spacing: 0) {
                topBar
                canvas
                if drawMode { penPanel } else if signature != nil { sigPanel } else { bottomPanel }
            }
            if cropping, let base {
                CropView(image: base, onCancel: { cropping = false }) { out in
                    cropping = false
                    replaceBase(out)
                }
            }
            if let textEdit { textDialog(textEdit) }
        }
        .toolbar(.hidden, for: .navigationBar)
        .task(id: pageName) { await load() }
        .onChange(of: params) { _ in Task { await renderPreview() } }
    }

    private func textDialog(_ k: Int) -> some View {
        var del: (() -> Void)? = nil
        if k >= 0 { del = { texts.remove(at: k); textEdit = nil } }
        return TextMarkDialog(initial: k >= 0 ? texts[k] : nil, onCancel: { textEdit = nil }, onDelete: del) { t in
            if k >= 0 {
                texts[k].text = t.text; texts[k].sizeFrac = t.sizeFrac; texts[k].color = t.color; texts[k].bold = t.bold
            } else {
                texts.append(t); history.append("text")
            }
            textEdit = nil
        }
    }

    // MARK: memuat

    private func load() async {
        guard let name = pageName else { router.pop(); return }
        inks = []; texts = []; history = []; signature = nil; params = EditParams(); thumbs = [:]
        let url = store.pageURL(docId, name)
        let b = await Task.detached { ImageUtils.load(url, maxSide: 2600) }.value
        base = b
        guard let b else { return }
        await setPreviewBase(b)
        if !started {
            started = true
            switch startTool {
            case "sign": startSign()
            case "erase": drawMode = true; penKind = .erase; penWidth = 0.035
            case "pen": drawMode = true; penKind = .pen; penColor = penColors[0]; penWidth = 0.006
            case "mosaic": drawMode = true; penKind = .mosaic; penWidth = 0.05
            case "text": textEdit = -1
            case "crop": cropping = true
            case "adjust": tab = 1
            default: break
            }
        }
    }

    private func setPreviewBase(_ b: UIImage) async {
        let pb = await Task.detached { ImageUtils.normalize(b, maxSide: 1400) }.value
        previewBase = pb
        await renderPreview()
        let small = await Task.detached { ImageUtils.normalize(pb, maxSide: 220) }.value
        for f in ScanFilter.allCases {
            thumbs[f] = await Task.detached { ImageFilters.apply(small, f) }.value
        }
    }

    private func renderPreview() async {
        guard let pb = previewBase else { return }
        let p = params
        let out = await Task.detached { ImageFilters.render(pb, p) }.value
        preview = out
        mosaicPreview = await Task.detached { ImageFilters.pixelate(out) }.value
    }

    private func replaceBase(_ img: UIImage) {
        base = img
        Task { await setPreviewBase(img) }
    }

    private var hasEdits: Bool { !inks.isEmpty || !texts.isEmpty || signature != nil || params != EditParams() }

    // MARK: atas

    private var topBar: some View {
        let count = store.get(docId)?.pages.count ?? 0
        return HStack(spacing: 4) {
            Button { router.pop() } label: { Image(systemName: "chevron.left").font(.system(size: 20)).padding(8) }
                .accessibilityIdentifier("back")
            Spacer()
            Button { go(-1) } label: { Image(systemName: "chevron.left.circle") }.disabled(index == 0)
            Text("\(index + 1) / \(count)").font(.system(size: 16))
            Button { go(1) } label: { Image(systemName: "chevron.right.circle") }.disabled(index >= count - 1)
            Spacer()
            Button { undo() } label: { Image(systemName: "arrow.uturn.backward").padding(6) }.disabled(history.isEmpty && signature == nil)
            Button { save() } label: {
                Text("Simpan").font(.system(size: 16, weight: .semibold)).foregroundColor(.white)
                    .padding(.horizontal, 14).padding(.vertical, 7)
                    .background(RoundedRectangle(cornerRadius: 6).fill(Color.brand))
            }
            .accessibilityIdentifier("editor_save")
        }
        .foregroundColor(.white)
        .padding(.horizontal, 8).padding(.vertical, 6)
        .background(Color.header)
    }

    private func go(_ d: Int) {
        if hasEdits { router.say("Simpan dulu sebelum pindah halaman"); return }
        index += d
    }

    private func undo() {
        if let last = history.popLast() {
            if last == "ink" { _ = inks.popLast() } else { _ = texts.popLast() }
        } else if signature != nil { signature = nil }
    }

    // MARK: kanvas

    private func fitted(_ img: UIImage, in size: CGSize) -> CGRect {
        let s = min(size.width / img.size.width, size.height / img.size.height)
        let w = img.size.width * s, h = img.size.height * s
        return CGRect(x: (size.width - w) / 2, y: (size.height - h) / 2, width: w, height: h)
    }

    private var canvas: some View {
        GeometryReader { geo in
            let size = geo.size
            ZStack {
                if let preview {
                    let r = fitted(preview, in: size)
                    Image(uiImage: preview).resizable().frame(width: r.width, height: r.height).position(x: r.midX, y: r.midY)
                    Canvas { ctx, _ in
                        func pt(_ p: CGPoint) -> CGPoint { CGPoint(x: r.minX + p.x * r.width, y: r.minY + p.y * r.height) }
                        let all = inks + (current.isEmpty ? [] : [Ink(points: current, color: penColor, widthFrac: penWidth, kind: penKind)])
                        for ink in all where !ink.points.isEmpty {
                            var path = Path()
                            path.move(to: pt(ink.points[0]))
                            for p in ink.points.dropFirst() { path.addLine(to: pt(p)) }
                            let lw = ink.widthFrac * r.width
                            let style = StrokeStyle(lineWidth: lw, lineCap: ink.kind == .highlight || ink.kind == .whiteout ? .square : .round, lineJoin: .round)
                            switch ink.kind {
                            case .pen: ctx.stroke(path, with: .color(Color(ink.color)), style: style)
                            case .highlight: ctx.stroke(path, with: .color(Color(ink.color).opacity(0.38)), style: style)
                            case .whiteout: ctx.stroke(path, with: .color(.white), style: style)
                            case .erase: ctx.stroke(path, with: .color(Color(white: 0.96)), style: style)
                            case .mosaic:
                                if let m = mosaicPreview {
                                    var c2 = ctx
                                    c2.clip(to: path.strokedPath(style))
                                    c2.draw(Image(uiImage: m), in: r)
                                }
                            }
                        }
                        for t in texts {
                            let fs = t.sizeFrac * r.width
                            let txt = Text(t.text).font(.system(size: fs, weight: t.bold ? .bold : .regular)).foregroundColor(Color(t.color))
                            ctx.draw(txt, at: pt(t.pos), anchor: .topLeading)
                        }
                    }
                    .allowsHitTesting(false)
                    if let sig = signature {
                        let w = sigFrac * r.width, h = w * sig.size.height / sig.size.width
                        Image(uiImage: sig).resizable().frame(width: w, height: h)
                            .overlay(Rectangle().stroke(Color.brand, style: StrokeStyle(lineWidth: 1.5, dash: [5])))
                            .position(x: r.minX + sigPos.x * r.width + w / 2, y: r.minY + sigPos.y * r.height + h / 2)
                            .gesture(DragGesture().onChanged { v in
                                if dragStart == nil { dragStart = sigPos }
                                let s = dragStart!
                                sigPos = CGPoint(x: min(max(0, s.x + v.translation.width / r.width), 1 - sigFrac),
                                                 y: min(max(0, s.y + v.translation.height / r.height), 0.97))
                            }.onEnded { _ in dragStart = nil })
                    }
                } else {
                    ProgressView().tint(.white)
                }
            }
            .frame(width: size.width, height: size.height)
            .contentShape(Rectangle())
            .gesture(drawMode ? drawGesture(size) : nil)
            .simultaneousGesture(!drawMode && signature == nil ? SpatialTapGesture().onEnded { v in tapText(v.location, size) } : nil)
        }
        .padding(10)
    }

    private func norm(_ p: CGPoint, _ size: CGSize) -> CGPoint? {
        guard let preview else { return nil }
        let r = fitted(preview, in: size)
        return CGPoint(x: (p.x - r.minX) / r.width, y: (p.y - r.minY) / r.height)
    }

    private func drawGesture(_ size: CGSize) -> some Gesture {
        DragGesture(minimumDistance: 0)
            .onChanged { v in if let p = norm(v.location, size) { current.append(p) } }
            .onEnded { _ in
                if !current.isEmpty {
                    inks.append(Ink(points: current, color: penColor, widthFrac: penWidth, kind: penKind))
                    history.append("ink")
                }
                current = []
            }
    }

    private func tapText(_ loc: CGPoint, _ size: CGSize) {
        guard let preview, let p = norm(loc, size) else { return }
        let r = fitted(preview, in: size)
        for i in texts.indices.reversed() {
            let t = texts[i]
            let fs = t.sizeFrac * r.width
            let w = (t.text as NSString).size(withAttributes: [.font: UIFont.systemFont(ofSize: fs, weight: t.bold ? .bold : .regular)]).width
            let x = t.pos.x * r.width, y = t.pos.y * r.height
            let px = p.x * r.width, py = p.y * r.height
            if px > x - 12 && px < x + w + 12 && py > y - 12 && py < y + fs * 1.3 + 12 { textEdit = i; return }
        }
    }

    // MARK: panel bawah

    private var bottomPanel: some View {
        VStack(spacing: 0) {
            ScrollView(.horizontal, showsIndicators: false) {
                HStack(spacing: 2) {
                    toolButton("crop", "Potong") { cropping = true }
                    toolButton("rotate.right", "Putar") { params.rotation = (params.rotation + 90) % 360 }
                    toolButton("arrow.left.and.right.righttriangle.left.righttriangle.right", "Balik") { params.flipH.toggle() }
                    toolButton("signature", "Tanda tangan") { startSign() }
                    toolButton("textformat", "Teks") { textEdit = -1 }
                    toolButton("paintbrush.pointed", "Kuas") { drawMode = true; penKind = .pen; penColor = penColors[0]; penWidth = 0.006 }
                    toolButton("highlighter", "Stabilo") { drawMode = true; penKind = .highlight; penColor = highlightColors[0]; penWidth = 0.025 }
                    toolButton("square.grid.3x3", "Mosaik") { drawMode = true; penKind = .mosaic; penWidth = 0.05 }
                    toolButton("wand.and.stars", "Hapus Cerdas") { drawMode = true; penKind = .erase; penWidth = 0.035 }
                    toolButton("text.viewfinder", "Ekstrak Teks") { router.push(.ocr(docId, .text)) }
                }
                .padding(.horizontal, 6)
            }
            .padding(.vertical, 6)
            Picker("", selection: $tab) { Text("Filter").tag(0); Text("Penyesuaian").tag(1) }
                .pickerStyle(.segmented).padding(.horizontal, 16)
            if tab == 0 {
                ScrollView(.horizontal, showsIndicators: false) {
                    HStack(spacing: 10) {
                        ForEach(ScanFilter.allCases) { f in
                            VStack(spacing: 4) {
                                ZStack {
                                    Color.white
                                    if let t = thumbs[f] { Image(uiImage: t).resizable().scaledToFill() } else { ProgressView() }
                                }
                                .frame(width: 66, height: 80).clipped()
                                .overlay(RoundedRectangle(cornerRadius: 4).stroke(params.filter == f ? Color.brand : .clear, lineWidth: 3))
                                Text(f.rawValue).font(.system(size: 11)).foregroundColor(params.filter == f ? .brand : .white).lineLimit(1)
                            }
                            .frame(width: 72)
                            .onTapGesture { params.filter = f }
                            .accessibilityIdentifier("filter_\(f.rawValue)")
                        }
                    }
                    .padding(12)
                }
            } else {
                VStack(spacing: 6) {
                    slider("Kecerahan", $params.brightness, -100...100)
                    slider("Kontras", $params.contrast, 0.5...2)
                    Button("Atur ulang") { params.brightness = 0; params.contrast = 1 }.font(.system(size: 14))
                }
                .padding(12)
            }
        }
        .foregroundColor(.white)
        .background(Color.header.ignoresSafeArea(edges: .bottom))
    }

    private func slider(_ label: String, _ v: Binding<Double>, _ r: ClosedRange<Double>) -> some View {
        HStack {
            Text(label).font(.system(size: 13)).frame(width: 80, alignment: .leading)
            Slider(value: v, in: r).tint(.brand)
        }
    }

    private func toolButton(_ icon: String, _ label: String, _ a: @escaping () -> Void) -> some View {
        Button(action: a) {
            VStack(spacing: 5) {
                Image(systemName: icon).font(.system(size: 21)).frame(height: 26)
                Text(label).font(.system(size: 11)).lineLimit(1)
            }
            .frame(width: 74)
            .foregroundColor(.white)
        }
        .accessibilityIdentifier("edit_\(label)")
    }

    private var penPanel: some View {
        VStack(alignment: .leading, spacing: 10) {
            HStack {
                ForEach([PenKind.pen, .highlight, .whiteout, .erase, .mosaic], id: \.self) { k in
                    Button {
                        penKind = k
                        switch k {
                        case .pen: penColor = penColors[0]; penWidth = 0.006
                        case .highlight: penColor = highlightColors[0]; penWidth = 0.025
                        case .whiteout: penWidth = 0.03
                        case .erase: penWidth = 0.035
                        case .mosaic: penWidth = 0.05
                        }
                    } label: {
                        Text(k.rawValue).font(.system(size: 13)).foregroundColor(penKind == k ? .white : .textSub)
                            .padding(.horizontal, 9).padding(.vertical, 6)
                            .background(Capsule().fill(penKind == k ? Color.brand : Color.card))
                    }
                }
                Spacer()
                Button("Selesai") { drawMode = false }.font(.system(size: 16, weight: .bold)).foregroundColor(.brand)
            }
            if penKind == .pen || penKind == .highlight {
                HStack(spacing: 14) {
                    ForEach(Array((penKind == .pen ? penColors : highlightColors).enumerated()), id: \.offset) { _, c in
                        Circle().fill(Color(c)).frame(width: 28, height: 28)
                            .overlay(Circle().stroke(Color.white, lineWidth: penColor == c ? 3 : 0))
                            .onTapGesture { penColor = c }
                    }
                }
            } else {
                Text(penKind == .mosaic ? "Usap bagian yang ingin disamarkan (nomor, wajah, data pribadi)."
                     : penKind == .erase ? "Usap bagian yang ingin dihapus (noda, tulisan, cap). Diisi warna kertas di sekitarnya."
                     : "Tutup tulisan lama dengan warna putih")
                    .font(.system(size: 12)).foregroundColor(Color(hex: 0x9FB3BA))
            }
            HStack {
                Text("Tebal").font(.system(size: 12)).frame(width: 44, alignment: .leading)
                Slider(value: Binding(get: { Double(penWidth) }, set: { penWidth = CGFloat($0) }), in: 0.002...0.08).tint(.brand)
            }
        }
        .foregroundColor(.white)
        .padding(14)
        .background(Color.header.ignoresSafeArea(edges: .bottom))
    }

    private var sigPanel: some View {
        VStack(spacing: 8) {
            HStack {
                Text("Seret tanda tangan ke posisinya").font(.system(size: 13)).foregroundColor(.textSub)
                Spacer()
                Button("Ganti") { router.show(.signaturePad { signature = $0 }) }.foregroundColor(.brand)
                Button("Hapus") { signature = nil }.foregroundColor(.toolRed)
            }
            HStack {
                Text("Ukuran").font(.system(size: 12)).frame(width: 50, alignment: .leading)
                Slider(value: Binding(get: { Double(sigFrac) }, set: { sigFrac = CGFloat($0) }), in: 0.1...0.8).tint(.brand)
            }
        }
        .foregroundColor(.white)
        .padding(14)
        .background(Color.header.ignoresSafeArea(edges: .bottom))
    }

    private func startSign() {
        if let u = SignatureStore.saved.first, let img = UIImage(contentsOfFile: u.path) {
            signature = img
        } else {
            router.show(.signaturePad { signature = $0 })
        }
    }

    // MARK: simpan

    private func save() {
        guard let b = base else { return }
        let p = params, i = inks, t = texts, s = signature, sp = sigPos, sf = sigFrac, idx = index
        Task {
            router.busy = "Menyimpan…"
            let out = await Task.detached { Annotate.apply(ImageFilters.render(b, p), inks: i, texts: t, sig: s, sigPos: sp, sigFrac: sf) }.value
            store.replacePage(docId, idx, out)
            router.busy = nil
            router.say("Halaman disimpan")
            router.pop()
        }
    }
}

extension Array {
    subscript(safe i: Int) -> Element? { indices.contains(i) ? self[i] : nil }
}

// MARK: - Dialog teks

struct TextMarkDialog: View {
    let initial: TextMark?
    let onCancel: () -> Void
    let onDelete: (() -> Void)?
    let onDone: (TextMark) -> Void
    @State private var text = ""
    @State private var size: Double = 0.04
    @State private var color = 0
    @State private var bold = false
    private let colors: [UIColor] = [.black, penColors[1], penColors[2], .white]

    var body: some View {
        ZStack {
            Color.black.opacity(0.5).ignoresSafeArea().onTapGesture(perform: onCancel)
            VStack(alignment: .leading, spacing: 14) {
                Text(initial == nil ? "Tambahkan Teks" : "Edit Teks").font(.headline)
                TextField("Teks", text: $text).textFieldStyle(.roundedBorder).accessibilityIdentifier("mark_text")
                Text("Ukuran huruf").font(.system(size: 13))
                Slider(value: $size, in: 0.015...0.12).tint(.brand)
                HStack(spacing: 14) {
                    ForEach(colors.indices, id: \.self) { i in
                        Circle().fill(Color(colors[i])).frame(width: 28, height: 28)
                            .overlay(Circle().stroke(Color.brand, lineWidth: color == i ? 3 : 0).padding(-3))
                            .overlay(Circle().stroke(Color.gray, lineWidth: 0.5))
                            .onTapGesture { color = i }
                    }
                    Spacer()
                    Toggle("Tebal", isOn: $bold).fixedSize()
                }
                HStack {
                    if let onDelete { Button("Hapus", role: .destructive, action: onDelete) }
                    Spacer()
                    Button("Batal", action: onCancel)
                    Button("OK") {
                        let t = text.trimmingCharacters(in: .whitespaces)
                        guard !t.isEmpty else { onCancel(); return }
                        onDone(TextMark(text: t, pos: initial?.pos ?? CGPoint(x: 0.1, y: 0.45), sizeFrac: size, color: colors[color], bold: bold))
                    }
                    .bold()
                }
            }
            .foregroundColor(.textMain)
            .padding(20)
            .background(RoundedRectangle(cornerRadius: 16).fill(Color.card))
            .padding(24)
        }
        .onAppear {
            if let i = initial {
                text = i.text; size = Double(i.sizeFrac); bold = i.bold
                color = colors.firstIndex(of: i.color) ?? 0
            }
        }
    }
}

// MARK: - Potong (4 sudut + koreksi perspektif)

struct CropView: View {
    let image: UIImage
    let onCancel: () -> Void
    let onDone: (UIImage) -> Void
    @State private var quad = VisionTools.fullQuad
    @State private var dragStart: [CGPoint]?
    @State private var detecting = true

    var body: some View {
        VStack(spacing: 0) {
            HStack {
                Button("Batal", action: onCancel)
                Spacer()
                Text("Potong").font(.headline)
                Spacer()
                Button("Terapkan") {
                    let q = quad, img = image
                    Task {
                        let out = await Task.detached { VisionTools.warp(img, quad: q) }.value
                        onDone(out)
                    }
                }
                .bold()
                .accessibilityIdentifier("crop_apply")
            }
            .foregroundColor(.white)
            .padding()
            .background(Color.header)
            GeometryReader { geo in
                let s = min(geo.size.width / image.size.width, geo.size.height / image.size.height)
                let w = image.size.width * s, h = image.size.height * s
                let r = CGRect(x: (geo.size.width - w) / 2, y: (geo.size.height - h) / 2, width: w, height: h)
                let pts = quad.map { CGPoint(x: r.minX + $0.x * w, y: r.minY + $0.y * h) }
                ZStack {
                    Image(uiImage: image).resizable().frame(width: w, height: h).position(x: r.midX, y: r.midY)
                    Path { p in p.addLines(pts); p.closeSubpath() }
                        .fill(Color.brand.opacity(0.15))
                    Path { p in p.addLines(pts); p.closeSubpath() }
                        .stroke(Color.brand, lineWidth: 2.5)
                    ForEach(0..<4, id: \.self) { i in
                        Circle().fill(Color.white).frame(width: 26, height: 26)
                            .overlay(Circle().stroke(Color.brand, lineWidth: 3))
                            .position(pts[i])
                            .gesture(DragGesture().onChanged { v in
                                if dragStart == nil { dragStart = quad }
                                let s0 = dragStart![i]
                                quad[i] = CGPoint(x: min(max(0, s0.x + v.translation.width / w), 1),
                                                  y: min(max(0, s0.y + v.translation.height / h), 1))
                            }.onEnded { _ in dragStart = nil })
                    }
                    if detecting { ProgressView().tint(.white) }
                }
            }
            .padding(20)
            HStack(spacing: 30) {
                Button { quad = VisionTools.fullQuad } label: { Label("Semua", systemImage: "arrow.up.left.and.arrow.down.right") }
                Button {
                    detecting = true
                    let img = image
                    Task {
                        let q = await Task.detached { VisionTools.detectQuad(img) }.value
                        detecting = false
                        if let q { quad = q }
                    }
                } label: { Label("Deteksi Tepi", systemImage: "viewfinder") }
            }
            .foregroundColor(.white)
            .padding(.bottom, 20)
        }
        .background(Color.black.ignoresSafeArea())
        .task {
            let img = image
            let q = await Task.detached { VisionTools.detectQuad(img) }.value
            detecting = false
            if let q { quad = q }
        }
    }
}
