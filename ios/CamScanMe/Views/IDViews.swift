import SwiftUI

// MARK: - Kartu ID (salinan ukuran asli di A4)

struct IDCardView: View {
    @EnvironmentObject var router: Router
    @EnvironmentObject var store: DocStore
    @State private var type: IDType = .ktp
    @State private var images: [UIImage] = []
    @State private var preview: UIImage?
    @State private var wmOn = true
    @State private var wmText = "Hanya untuk keperluan …"
    @State private var help = false

    var body: some View {
        VStack(spacing: 0) {
            SimpleTopBar(title: preview == nil ? "Kartu ID" : "Salinan \(type.rawValue)") {
                Button { help = true } label: { Image(systemName: "questionmark.circle").padding(6) }
            }
            if let preview { result(preview) } else { chooser }
        }
        .background(Color.appBg.ignoresSafeArea())
        .toolbar(.hidden, for: .navigationBar)
        .alert("Tips salinan ID", isPresented: $help) { Button("Mengerti") {} } message: {
            Text("• Letakkan kartu di permukaan gelap dan rata.\n• Kartu dicetak seukuran aslinya pada kertas A4 (cetak skala 100%).\n• Tambahkan tanda air agar salinan tidak disalahgunakan.")
        }
        .task(id: "\(wmOn)|\(wmText)|\(images.count)") { await compose() }
    }

    private var chooser: some View {
        VStack(spacing: 14) {
            ScrollView(.horizontal, showsIndicators: false) {
                HStack(spacing: 8) {
                    ForEach(IDType.allCases) { t in
                        Button { type = t } label: {
                            Text(t.rawValue).font(.system(size: 15)).foregroundColor(type == t ? .white : .textMain)
                                .padding(.horizontal, 14).padding(.vertical, 8)
                                .background(Capsule().fill(type == t ? Color.brand : Color.card))
                        }
                        .accessibilityIdentifier("idtype_\(t.rawValue)")
                    }
                }
                .padding(.horizontal, 16)
            }
            .padding(.top, 12)
            SampleA4(type: type).padding(.horizontal, 50)
            Text(type.hint).font(.system(size: 14)).foregroundColor(.textSub).multilineTextAlignment(.center).padding(.horizontal, 24)
            if type.fixed {
                Text(String(format: "Ukuran asli %.1f × %.1f mm", type.mm.width, type.mm.height)).font(.system(size: 13)).foregroundColor(.brand)
            }
            Spacer()
            PrimaryButton(title: "Buat sekarang") {
                router.scan(limit: type.sides) { imgs in images = Array(imgs.prefix(type.sides)) }
            }
            .padding(.horizontal, 20)
            .accessibilityIdentifier("id_make")
            Button("Pilih foto dari Galeri") {
                router.pickPhotos(type.sides) { imgs in images = Array(imgs.prefix(type.sides)) }
            }
            .foregroundColor(.textSub).padding(.bottom, 16)
        }
    }

    private func result(_ img: UIImage) -> some View {
        VStack(spacing: 0) {
            ScrollView {
                Image(uiImage: img).resizable().scaledToFit().shadow(radius: 4).padding(20)
            }
            .background(Color(hex: 0x1E1F23))
            VStack(spacing: 12) {
                Toggle(isOn: $wmOn) {
                    VStack(alignment: .leading) {
                        Text("Tanda air").font(.system(size: 16, weight: .semibold))
                        Text("Mencegah salinan dipakai untuk keperluan lain").font(.system(size: 12)).foregroundColor(.textSub)
                    }
                }
                .tint(.brand)
                if wmOn {
                    TextField("Teks tanda air", text: $wmText).padding(10).background(RoundedRectangle(cornerRadius: 8).fill(Color.field))
                }
                HStack(spacing: 12) {
                    Button { images = []; preview = nil } label: {
                        Text("Ulangi").frame(maxWidth: .infinity).frame(height: 48)
                            .background(RoundedRectangle(cornerRadius: 10).stroke(Color.textSub))
                    }
                    Button {
                        if let d = store.create(images: [img], name: store.defaultName("Salinan \(type.rawValue)"), tag: "id") {
                            router.replaceTop(.doc(d.id, false))
                        }
                    } label: {
                        Text("Simpan").bold().foregroundColor(.white).frame(maxWidth: .infinity).frame(height: 48)
                            .background(RoundedRectangle(cornerRadius: 10).fill(Color.brand))
                    }
                    .accessibilityIdentifier("id_save")
                }
            }
            .foregroundColor(.textMain)
            .padding(16)
            .background(Color.header.ignoresSafeArea(edges: .bottom))
        }
    }

    private func compose() async {
        guard !images.isEmpty else { preview = nil; return }
        let imgs = images, t = type, w: String? = wmOn && !wmText.isEmpty ? wmText : nil
        router.busy = "Menyusun salinan…"
        preview = await Task.detached { Compose.idCopy(imgs, type: t, watermark: w) }.value
        router.busy = nil
    }
}

/// Contoh tata letak di kertas A4.
private struct SampleA4: View {
    let type: IDType
    var body: some View {
        GeometryReader { g in
            let w = g.size.width, k = w / 210
            let card = CGSize(width: type.mm.width * k, height: type.mm.height * k)
            ZStack {
                Color.white
                VStack(spacing: 12 * k) {
                    ForEach(0..<type.sides, id: \.self) { s in
                        RoundedRectangle(cornerRadius: type.rounded ? 3 * k : 0)
                            .fill(type == .bank ? Color(hex: 0x3D5A80) : type == .sim ? Color(hex: 0xF3E3A6) : Color(hex: 0xBFD8EE))
                            .frame(width: card.width, height: card.height)
                            .overlay(
                                VStack(alignment: .leading, spacing: 3 * k) {
                                    ForEach(0..<4, id: \.self) { _ in Capsule().fill(Color.black.opacity(0.2)).frame(height: 2.5 * k) }
                                }
                                .padding(8 * k)
                                .overlay(alignment: .trailing) {
                                    if s == 0 && type.fixed { RoundedRectangle(cornerRadius: 2).fill(Color.black.opacity(0.2)).frame(width: card.width * 0.25, height: card.height * 0.55).padding(6 * k) }
                                }
                            )
                    }
                }
            }
            .frame(width: w, height: w * 297 / 210)
        }
        .aspectRatio(210 / 297, contentMode: .fit)
        .shadow(radius: 3)
    }
}

// MARK: - Pas Foto

struct IDPhotoSheet: View {
    let source: UIImage
    @EnvironmentObject var router: Router
    @EnvironmentObject var store: DocStore
    @State private var size: Compose.PhotoSize = .s3x4
    @State private var bg: Compose.PhotoBg = .red
    @State private var zoom: CGFloat = 1
    @State private var offsetY: CGFloat = 0
    @State private var mask: CIImage?
    @State private var cut: [Compose.PhotoBg: UIImage] = [:]
    @State private var photo: UIImage?
    @State private var loading = true

    var body: some View {
        VStack(spacing: 0) {
            HStack {
                Button("Batal") { router.sheet = nil }
                Spacer()
                Text("Pas Foto").font(.headline)
                Spacer()
                Button("Simpan") { save() }.bold().disabled(photo == nil).accessibilityIdentifier("idphoto_save")
            }
            .padding()
            .background(Color.header)
            ZStack {
                Color(hex: 0x1E1F23)
                if let photo {
                    Image(uiImage: photo).resizable().scaledToFit().frame(maxHeight: 300).shadow(radius: 4)
                }
                if loading { ProgressView("Memisahkan latar…").tint(.white).foregroundColor(.white) }
            }
            .frame(maxHeight: .infinity)
            VStack(alignment: .leading, spacing: 12) {
                Text("Warna latar").font(.system(size: 13)).foregroundColor(.textSub)
                HStack(spacing: 14) {
                    ForEach(Compose.PhotoBg.allCases) { b in
                        VStack(spacing: 4) {
                            Circle().fill(b.color.map { Color($0) } ?? Color.gray).frame(width: 34, height: 34)
                                .overlay(Circle().stroke(Color.brand, lineWidth: bg == b ? 3 : 0).padding(-4))
                                .overlay(b == .original ? Image(systemName: "photo").foregroundColor(.white) : nil)
                            Text(b.rawValue).font(.system(size: 11))
                        }
                        .onTapGesture { bg = b }
                    }
                }
                Text("Ukuran").font(.system(size: 13)).foregroundColor(.textSub)
                ScrollView(.horizontal, showsIndicators: false) {
                    HStack(spacing: 8) {
                        ForEach(Compose.PhotoSize.allCases) { s in
                            Text(s.rawValue).font(.system(size: 13)).foregroundColor(size == s ? .white : .textMain)
                                .padding(.horizontal, 12).padding(.vertical, 7)
                                .background(Capsule().fill(size == s ? Color.brand : Color.card))
                                .onTapGesture { size = s }
                        }
                    }
                }
                HStack { Text("Perbesar").font(.system(size: 12)).frame(width: 64, alignment: .leading); Slider(value: $zoom, in: 1...2.5).tint(.brand) }
                HStack { Text("Geser").font(.system(size: 12)).frame(width: 64, alignment: .leading); Slider(value: $offsetY, in: -0.3...0.3).tint(.brand) }
            }
            .foregroundColor(.textMain)
            .padding(16)
            .background(Color.header.ignoresSafeArea(edges: .bottom))
        }
        .background(Color.appBg.ignoresSafeArea())
        .task { await prepare() }
        .task(id: "\(size.rawValue)|\(bg.rawValue)|\(zoom)|\(offsetY)|\(cut.count)") { await render() }
    }

    private func prepare() async {
        let src = ImageUtils.normalize(source, maxSide: 1600)
        let m = await Task.detached { VisionTools.personMask(src) }.value
        mask = m
        var out: [Compose.PhotoBg: UIImage] = [.original: src]
        for b in Compose.PhotoBg.allCases where b != .original {
            if let m, let c = b.color {
                out[b] = await Task.detached { VisionTools.replaceBackground(src, mask: m, color: c) }.value
            } else { out[b] = src }
        }
        cut = out
        loading = false
        if m == nil { router.say("Latar tidak bisa dipisahkan, memakai foto asli") }
    }

    private func render() async {
        guard let img = cut[bg] else { return }
        let s = size, z = zoom, o = offsetY
        photo = await Task.detached { Compose.idPhotoCrop(img, size: s, zoom: z, offsetY: o) }.value
    }

    private func save() {
        guard let photo else { return }
        let s = size
        Task {
            router.busy = "Membuat lembar cetak…"
            let sheet = await Task.detached { Compose.idPhotoSheet(photo, size: s) }.value
            let d = store.create(images: [photo, sheet], name: store.defaultName("Pas Foto"), tag: "idphoto")
            router.busy = nil
            router.sheet = nil
            if let d { router.openDoc(d.id) }
        }
    }
}

// MARK: - CountCam

struct CountView: View {
    let url: URL
    @EnvironmentObject var router: Router
    @State private var src: UIImage?
    @State private var result: Counter.Result?
    @State private var invert = false
    @State private var sensitivity = 0.5

    var body: some View {
        VStack(spacing: 0) {
            SimpleTopBar(title: "CountCam")
            ZStack {
                Color.black
                if let r = result { Image(uiImage: r.annotated).resizable().scaledToFit() }
                else if let src { Image(uiImage: src).resizable().scaledToFit().opacity(0.5); ProgressView().tint(.white) }
            }
            VStack(spacing: 12) {
                HStack(alignment: .firstTextBaseline) {
                    Text("Jumlah:").foregroundColor(.textSub)
                    Text("\(result?.total ?? 0)").font(.system(size: 40, weight: .bold)).foregroundColor(.brand)
                        .accessibilityIdentifier("count_total")
                    Spacer()
                    Button { if let r = result { router.show(.share([r.annotated])) } } label: { Image(systemName: "square.and.arrow.up") }
                }
                Toggle("Objek terang di latar gelap", isOn: $invert).tint(.brand)
                HStack {
                    Text("Kepekaan").font(.system(size: 13)).frame(width: 74, alignment: .leading)
                    Slider(value: $sensitivity, in: 0...1).tint(.brand)
                }
                Text("Untuk menghitung pipa, kayu, botol, koin, dll. Ambil foto dari depan dengan pencahayaan rata.")
                    .font(.system(size: 12)).foregroundColor(.textSub)
            }
            .foregroundColor(.textMain)
            .padding(16)
            .background(Color.header.ignoresSafeArea(edges: .bottom))
        }
        .background(Color.appBg.ignoresSafeArea())
        .toolbar(.hidden, for: .navigationBar)
        .task { src = await Task.detached { ImageUtils.load(url, maxSide: 1600) }.value }
        .task(id: "\(invert)|\(sensitivity)|\(src != nil)") {
            guard let s = src else { return }
            try? await Task.sleep(nanoseconds: 200_000_000)
            if Task.isCancelled { return }
            let inv = invert, sens = sensitivity
            result = await Task.detached { Counter.count(s, invert: inv, sensitivity: sens) }.value
        }
    }
}
