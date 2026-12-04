import SwiftUI
import AVFoundation
import Vision

/// Kamera AVFoundation: pratinjau, jepret foto, kode QR, dan bingkai video untuk terjemahan realtime.
final class CameraModel: NSObject, ObservableObject, AVCaptureVideoDataOutputSampleBufferDelegate, AVCaptureMetadataOutputObjectsDelegate, AVCapturePhotoCaptureDelegate {
    let session = AVCaptureSession()
    private let photoOut = AVCapturePhotoOutput()
    private let videoOut = AVCaptureVideoDataOutput()
    private let metaOut = AVCaptureMetadataOutput()
    private let queue = DispatchQueue(label: "camera.session")
    private let frameQueue = DispatchQueue(label: "camera.frames")
    private var input: AVCaptureDeviceInput?
    private var photoDone: ((UIImage?) -> Void)?
    private let lock = NSLock()
    private var latest: CVPixelBuffer?

    @Published var available = true
    @Published var front = false
    @Published var torch = false
    @Published var code: String?
    var wantsCodes = false

    func start(front: Bool) {
        queue.async { [weak self] in self?.configure(front: front) }
    }

    func stop() { queue.async { [weak self] in self?.session.stopRunning() } }

    private func configure(front: Bool) {
        session.beginConfiguration()
        session.sessionPreset = .photo
        if let i = input { session.removeInput(i) }
        guard let dev = AVCaptureDevice.default(.builtInWideAngleCamera, for: .video, position: front ? .front : .back),
              let inp = try? AVCaptureDeviceInput(device: dev), session.canAddInput(inp) else {
            session.commitConfiguration()
            DispatchQueue.main.async { self.available = false }
            return
        }
        session.addInput(inp)
        input = inp
        if !session.outputs.contains(photoOut), session.canAddOutput(photoOut) { session.addOutput(photoOut) }
        if !session.outputs.contains(videoOut), session.canAddOutput(videoOut) {
            videoOut.alwaysDiscardsLateVideoFrames = true
            videoOut.videoSettings = [kCVPixelBufferPixelFormatTypeKey as String: kCVPixelFormatType_32BGRA]
            videoOut.setSampleBufferDelegate(self, queue: frameQueue)
            session.addOutput(videoOut)
        }
        if !session.outputs.contains(metaOut), session.canAddOutput(metaOut) {
            session.addOutput(metaOut)
            metaOut.setMetadataObjectsDelegate(self, queue: .main)
        }
        let types: [AVMetadataObject.ObjectType] = [.qr, .ean13, .ean8, .code128, .code39, .pdf417, .aztec, .dataMatrix, .upce]
        metaOut.metadataObjectTypes = types.filter { metaOut.availableMetadataObjectTypes.contains($0) }
        if let c = videoOut.connection(with: .video) {
            if c.isVideoOrientationSupported { c.videoOrientation = .portrait }
            if c.isVideoMirroringSupported { c.isVideoMirrored = front }
        }
        session.commitConfiguration()
        if !session.isRunning { session.startRunning() }
        DispatchQueue.main.async { self.available = true; self.front = front }
    }

    func setTorch(_ on: Bool) {
        guard let d = input?.device, d.hasTorch else { return }
        try? d.lockForConfiguration()
        d.torchMode = on ? .on : .off
        d.unlockForConfiguration()
        torch = on
    }

    func capture(_ done: @escaping (UIImage?) -> Void) {
        guard available, session.isRunning else { done(nil); return }
        photoDone = done
        let s = AVCapturePhotoSettings()
        if let c = photoOut.connection(with: .video), c.isVideoOrientationSupported { c.videoOrientation = .portrait }
        photoOut.capturePhoto(with: s, delegate: self)
    }

    func photoOutput(_ output: AVCapturePhotoOutput, didFinishProcessingPhoto photo: AVCapturePhoto, error: Error?) {
        var img = photo.fileDataRepresentation().flatMap { ImageUtils.load(data: $0, maxSide: 2600) }
        if front, let i = img { img = ImageUtils.flip(i, horizontal: true) }
        let done = photoDone
        photoDone = nil
        DispatchQueue.main.async { done?(img) }
    }

    func captureOutput(_ output: AVCaptureOutput, didOutput sampleBuffer: CMSampleBuffer, from connection: AVCaptureConnection) {
        guard let buf = CMSampleBufferGetImageBuffer(sampleBuffer) else { return }
        lock.lock(); latest = buf; lock.unlock()
    }

    /// Bingkai terbaru (portrait) untuk OCR langsung.
    func latestFrame() -> CVPixelBuffer? { lock.lock(); defer { lock.unlock() }; return latest }

    func metadataOutput(_ output: AVCaptureMetadataOutput, didOutput objs: [AVMetadataObject], from connection: AVCaptureConnection) {
        guard wantsCodes, code == nil, let o = objs.first as? AVMetadataMachineReadableCodeObject, let s = o.stringValue else { return }
        Haptics.tap()
        code = s
    }
}

struct CameraPreview: UIViewRepresentable {
    let session: AVCaptureSession
    final class PV: UIView {
        override class var layerClass: AnyClass { AVCaptureVideoPreviewLayer.self }
        var pl: AVCaptureVideoPreviewLayer { layer as! AVCaptureVideoPreviewLayer }
    }
    func makeUIView(context: Context) -> PV {
        let v = PV()
        v.pl.session = session
        v.pl.videoGravity = .resizeAspectFill
        v.backgroundColor = .black
        return v
    }
    func updateUIView(_ v: PV, context: Context) {}
}

/// Satu baris teks hasil OCR langsung + terjemahannya. box ternormalisasi (asal kiri-atas) pada bingkai portrait.
struct LiveLine: Identifiable { let id = UUID(); let box: CGRect; let text: String; var translated: String }

struct CameraScreen: View {
    let initialMode: CamMode
    @EnvironmentObject var router: Router
    @EnvironmentObject var store: DocStore
    @StateObject private var cam = CameraModel()
    @State private var mode: CamMode = .text
    @State private var now = Date()
    @State private var place: GeoStamp.Place?
    @State private var placeLoading = false
    @State private var lines: [LiveLine] = []
    @State private var frameSize = CGSize(width: 1080, height: 1920)
    @State private var frozen: UIImage?
    @State private var dst = "id"
    @State private var liveStatus = ""
    @State private var memo: [String: String] = [:]   // "dst|teks" -> terjemahan (hemat kuota)
    @State private var showAbout = false
    private let clock = Timer.publish(every: 1, on: .main, in: .common).autoconnect()

    var body: some View {
        ZStack {
            Color.black.ignoresSafeArea()
            GeometryReader { geo in
                ZStack {
                    if let frozen {
                        Image(uiImage: frozen).resizable().scaledToFill().frame(width: geo.size.width, height: geo.size.height).clipped()
                    } else if cam.available {
                        CameraPreview(session: cam.session)
                    } else {
                        VStack(spacing: 10) {
                            Image(systemName: "camera.fill").font(.system(size: 44))
                            Text("Kamera tidak tersedia.\nGunakan tombol Galeri.").multilineTextAlignment(.center)
                        }
                        .foregroundColor(.textSub)
                    }
                    if mode == .translate { translateOverlay(geo.size) }
                    if mode == .qr { qrFrame }
                    if mode == .idphoto { faceGuide }
                    if mode == .timestamp { stampOverlay }
                }
            }
            .ignoresSafeArea(edges: .bottom)
            VStack(spacing: 0) {
                topBar
                Spacer()
                if mode == .translate { translateBar }
                if let code = cam.code, mode == .qr { qrResult(code) }
                bottomBar
            }
        }
        .toolbar(.hidden, for: .navigationBar)
        .statusBarHidden(false)
        .onAppear {
            mode = initialMode
            cam.wantsCodes = initialMode == .qr
            cam.start(front: initialMode == .idphoto)
            if initialMode == .timestamp { loadPlace() }
        }
        .onDisappear { cam.stop() }
        .onChange(of: mode) { m in
            cam.wantsCodes = m == .qr
            cam.code = nil
            frozen = nil
            lines = []
            if m == .timestamp && place == nil { loadPlace() }
            if (m == .idphoto) != cam.front { cam.start(front: m == .idphoto) }
        }
        .onReceive(clock) { now = $0 }
        .task(id: mode) { if mode == .translate { await liveTranslateLoop() } }
        .alert(mode.label, isPresented: $showAbout) { Button("OK") {} } message: { Text(mode.about) }
    }

    // MARK: bilah

    private var topBar: some View {
        HStack {
            Button { router.pop() } label: { Image(systemName: "xmark").font(.system(size: 22)).padding(10) }
                .accessibilityIdentifier("back")
            Spacer()
            Text(mode.label).font(.system(size: 17, weight: .semibold))
            Spacer()
            Button { showAbout = true } label: { Image(systemName: "info.circle").font(.system(size: 20)).padding(8) }
            Button { cam.setTorch(!cam.torch) } label: { Image(systemName: cam.torch ? "bolt.fill" : "bolt.slash").font(.system(size: 20)).padding(8) }
        }
        .foregroundColor(.white)
        .padding(.horizontal, 6)
        .background(LinearGradient(colors: [.black.opacity(0.6), .clear], startPoint: .top, endPoint: .bottom))
    }

    private var bottomBar: some View {
        VStack(spacing: 14) {
            ScrollViewReader { proxy in
                ScrollView(.horizontal, showsIndicators: false) {
                    HStack(spacing: 22) {
                        ForEach(CamMode.allCases) { m in
                            Text(m.label).font(.system(size: 15, weight: mode == m ? .bold : .regular))
                                .foregroundColor(mode == m ? .brand : .white)
                                .id(m)
                                .onTapGesture { withAnimation { mode = m; proxy.scrollTo(m, anchor: .center) } }
                                .accessibilityIdentifier("mode_\(m.rawValue)")
                        }
                    }
                    .padding(.horizontal, 140)
                }
                .onAppear { proxy.scrollTo(initialMode, anchor: .center) }
            }
            HStack {
                Button { gallery() } label: {
                    Image(systemName: "photo.on.rectangle").font(.system(size: 24)).frame(width: 54, height: 54)
                }
                .accessibilityIdentifier("cam_gallery")
                Spacer()
                Button { shutter() } label: {
                    ZStack {
                        Circle().stroke(Color.white, lineWidth: 4).frame(width: 74, height: 74)
                        Circle().fill(mode == .translate && frozen != nil ? Color.brand : Color.white).frame(width: 60, height: 60)
                        if mode == .translate && frozen != nil { Image(systemName: "play.fill").foregroundColor(.white) }
                    }
                }
                .accessibilityIdentifier("shutter")
                Spacer()
                Button { cam.start(front: !cam.front) } label: {
                    Image(systemName: "arrow.triangle.2.circlepath.camera").font(.system(size: 24)).frame(width: 54, height: 54)
                }
            }
            .foregroundColor(.white)
            .padding(.horizontal, 30)
        }
        .padding(.top, 14).padding(.bottom, 10)
        .background(Color.black.opacity(0.75).ignoresSafeArea(edges: .bottom))
    }

    // MARK: lapisan per mode

    private var qrFrame: some View {
        RoundedRectangle(cornerRadius: 18).stroke(Color.brand, lineWidth: 3).frame(width: 250, height: 250)
            .overlay(Text("Arahkan ke kode QR / barcode").font(.system(size: 14)).foregroundColor(.white).offset(y: 150))
    }

    private var faceGuide: some View {
        Ellipse().stroke(Color.white.opacity(0.8), style: StrokeStyle(lineWidth: 2.5, dash: [8])).frame(width: 220, height: 290)
            .overlay(Text("Posisikan wajah di dalam bingkai").font(.system(size: 14)).foregroundColor(.white).offset(y: 175))
    }

    private var stampOverlay: some View {
        VStack(alignment: .leading, spacing: 3) {
            Spacer()
            Text(Stamp.date(now)).font(.system(size: 17, weight: .bold, design: .monospaced)).foregroundColor(Color(red: 1, green: 0.6, blue: 0))
            Text(Stamp.time(now)).font(.system(size: 26, weight: .bold, design: .monospaced)).foregroundColor(Color(red: 1, green: 0.6, blue: 0))
            if let p = place {
                if let a = p.address { Text(a).font(.system(size: 13, weight: .bold)).foregroundColor(.white).lineLimit(3) }
                Text(GeoStamp.coordText(p.lat, p.lon)).font(.system(size: 12, weight: .bold)).foregroundColor(.white)
            } else {
                Text(placeLoading ? "Mencari lokasi (OpenStreetMap)…" : "Lokasi tidak tersedia — izinkan akses lokasi")
                    .font(.system(size: 12)).foregroundColor(.white)
            }
        }
        .shadow(color: .black, radius: 2, x: 1, y: 1)
        .frame(maxWidth: .infinity, alignment: .leading)
        .padding(.horizontal, 16).padding(.bottom, 200)
    }

    private func translateOverlay(_ size: CGSize) -> some View {
        let src = frozen.map { ImageUtils.pixelSize($0) } ?? frameSize
        let s = max(size.width / src.width, size.height / src.height)
        let ox = (size.width - src.width * s) / 2, oy = (size.height - src.height * s) / 2
        return ZStack(alignment: .topLeading) {
            ForEach(lines) { l in
                let r = CGRect(x: ox + l.box.minX * src.width * s, y: oy + l.box.minY * src.height * s,
                               width: l.box.width * src.width * s, height: l.box.height * src.height * s)
                Text(l.translated.isEmpty ? l.text : l.translated)
                    .font(.system(size: max(9, r.height * 0.72), weight: .semibold))
                    .minimumScaleFactor(0.4)
                    .lineLimit(1)
                    .foregroundColor(.black)
                    .padding(.horizontal, 2)
                    .frame(width: max(r.width, 20), height: max(r.height, 12), alignment: .leading)
                    .background(Color.white.opacity(0.92))
                    .position(x: r.midX, y: r.midY)
            }
        }
        .frame(width: size.width, height: size.height)
        .allowsHitTesting(false)
    }

    private var translateBar: some View {
        HStack {
            Text("Otomatis →").foregroundColor(.white).font(.system(size: 14))
            Menu {
                ForEach(Translator.languages, id: \.0) { l in Button(l.1) { dst = l.0; lines = lines.map { LiveLine(box: $0.box, text: $0.text, translated: "") } } }
            } label: {
                Text(Translator.name(dst)).font(.system(size: 14, weight: .semibold)).foregroundColor(.white)
                    .padding(.horizontal, 12).padding(.vertical, 6).background(Capsule().fill(Color.brand))
            }
            Spacer()
            Text(liveStatus).font(.system(size: 11)).foregroundColor(.white.opacity(0.8)).lineLimit(1)
            if !lines.isEmpty {
                Button {
                    let all = lines.map { $0.translated.isEmpty ? $0.text : $0.translated }.joined(separator: "\n")
                    UIPasteboard.general.string = all
                    router.say("Terjemahan disalin")
                } label: { Image(systemName: "doc.on.doc").foregroundColor(.white) }
            }
        }
        .padding(.horizontal, 14).padding(.vertical, 8)
        .background(Color.black.opacity(0.6))
    }

    private func qrResult(_ code: String) -> some View {
        let isURL = URL(string: code).map { $0.scheme == "http" || $0.scheme == "https" } ?? false
        return VStack(alignment: .leading, spacing: 10) {
            Text("Hasil scan").font(.system(size: 13)).foregroundColor(.textSub)
            Text(code).font(.system(size: 16)).foregroundColor(.textMain).textSelection(.enabled).lineLimit(6)
                .accessibilityIdentifier("qr_result")
            HStack {
                if isURL, let u = URL(string: code) { Button("Buka") { UIApplication.shared.open(u) }.buttonStyle(.borderedProminent) }
                Button("Salin") { UIPasteboard.general.string = code; router.say("Disalin") }.buttonStyle(.bordered)
                Button("Bagikan") { router.show(.share([code])) }.buttonStyle(.bordered)
                Spacer()
                Button("Scan lagi") { cam.code = nil }
            }
            .tint(.brand)
        }
        .padding(16)
        .background(RoundedRectangle(cornerRadius: 14).fill(Color.card))
        .padding(12)
    }

    // MARK: aksi

    private func loadPlace() {
        placeLoading = true
        Task {
            GeoStamp.shared.requestPermission()
            place = await GeoStamp.shared.place()
            placeLoading = false
        }
    }

    private func gallery() {
        if mode == .qr {
            router.pickPhotos(1) { imgs in
                guard let i = imgs.first else { return }
                Task {
                    let c = await Task.detached { VisionTools.barcode(i) }.value
                    if let c { cam.code = c } else { router.say("Kode QR tidak ditemukan pada gambar") }
                }
            }
            return
        }
        router.pickPhotos(mode == .idphoto || mode == .translate ? 1 : 20) { imgs in handle(imgs) }
    }

    private func shutter() {
        if mode == .translate && frozen != nil { frozen = nil; lines = []; return }
        if mode == .qr { router.say("Arahkan kamera ke kode QR"); return }
        cam.capture { img in
            if let img { handle([img]) } else { gallery() }
        }
    }

    private func handle(_ imgs: [UIImage]) {
        guard !imgs.isEmpty else { return }
        switch mode {
        case .idphoto: router.show(.idPhoto(imgs[0]))
        case .translate:
            frozen = ImageUtils.normalize(imgs[0], maxSide: 2000)
            Task { await translateStill(frozen!) }
        case .timestamp:
            Task {
                router.busy = "Menambahkan stempel waktu & lokasi…"
                var p: GeoStamp.Place? = place
                if p == nil { p = await GeoStamp.shared.place() }
                let t = [Stamp.date(Date()), Stamp.time(Date())]
                var info: [String] = []
                if let p {
                    if let a = p.address { info.append(a) }
                    info.append(GeoStamp.coordText(p.lat, p.lon))
                    if p.address != nil { info.append("Alamat: © OpenStreetMap") }
                }
                let outs = await Task.detached { imgs.map { ImageFilters.stampInfo($0, timeLines: t, infoLines: info) } }.value
                for o in outs { UIImageWriteToSavedPhotosAlbum(o, nil, nil, nil) }
                let d = store.create(images: outs, name: store.defaultName("Stempel waktu"), tag: "photo")
                router.busy = nil
                router.say("Foto disimpan juga ke Foto")
                if let d { router.replaceTop(.doc(d.id, false)) }
            }
        case .text, .formula:
            Task {
                router.busy = "Memproses…"
                let outs = await Task.detached { imgs.map { ImageFilters.apply($0, .enhance) } }.value
                let d = store.create(images: outs, name: store.defaultName(mode == .text ? "Teks" : "Rumus"))
                router.busy = nil
                if let d { router.replaceTop(.ocr(d.id, mode == .text ? .text : .solve)) }
            }
        case .word:
            Task {
                let outs = await Task.detached { imgs.map { ImageFilters.apply($0, .enhance) } }.value
                if let d = store.create(images: outs, name: store.defaultName("Word")) {
                    router.replaceTop(.doc(d.id, false))
                    await router.exportOffice(d, "docx")
                }
            }
        case .qr: break
        }
    }

    // MARK: terjemahan realtime

    private static func ocrLines(_ cg: CGImage) -> [(CGRect, String)] {
        let req = VNRecognizeTextRequest()
        req.recognitionLevel = .accurate
        req.usesLanguageCorrection = true
        try? VNImageRequestHandler(cgImage: cg, options: [:]).perform([req])
        return (req.results ?? []).compactMap { o in
            guard let t = o.topCandidates(1).first, t.confidence > 0.3 else { return nil }
            let b = o.boundingBox
            return (CGRect(x: b.minX, y: 1 - b.maxY, width: b.width, height: b.height), t.string)
        }
    }

    private func translateLines(_ found: [(CGRect, String)]) async {
        let lang = dst
        var out = found.map { f in LiveLine(box: f.0, text: f.1, translated: memo["\(lang)|\(f.1)"] ?? "") }
        lines = out
        let todo = out.indices.filter { out[$0].translated.isEmpty }
        guard !todo.isEmpty else { return }
        let joined = todo.map { out[$0].text }.joined(separator: "\n")
        do {
            let (r, e) = try await Translator.translate(joined, from: Translator.auto, to: dst)
            let parts = r.components(separatedBy: "\n")
            if parts.count == todo.count {
                for (k, i) in todo.enumerated() { out[i].translated = parts[k] }
            } else {
                for i in todo {
                    if let r = try? await Translator.translate(out[i].text, from: Translator.auto, to: dst) { out[i].translated = r.0 }
                }
            }
            liveStatus = e == .none ? "Bahasa sama" : e.rawValue
            for i in todo where !out[i].translated.isEmpty { memo["\(lang)|\(out[i].text)"] = out[i].translated }
        } catch {
            liveStatus = "Gagal menerjemahkan (cek internet)"
        }
        lines = out
    }

    private func translateStill(_ img: UIImage) async {
        guard let cg = img.cgImage else { return }
        liveStatus = "Mengenali teks…"
        let found = await Task.detached { Self.ocrLines(cg) }.value
        lines = []
        await translateLines(found)
    }

    private func liveTranslateLoop() async {
        liveStatus = "Arahkan ke teks…"
        while !Task.isCancelled && mode == .translate {
            if frozen == nil, let buf = cam.latestFrame() {
                let ci = CIImage(cvPixelBuffer: buf)
                if let cg = ImageFilters.ci.createCGImage(ci, from: ci.extent) {
                    frameSize = CGSize(width: cg.width, height: cg.height)
                    let found = await Task.detached { Self.ocrLines(cg) }.value
                    if frozen == nil {
                        if found.isEmpty { lines = [] } else { await translateLines(found) }
                    }
                }
            }
            try? await Task.sleep(nanoseconds: 900_000_000)
        }
    }
}

enum Stamp {
    static func date(_ d: Date) -> String {
        let f = DateFormatter(); f.locale = Locale(identifier: "id_ID"); f.dateFormat = "EEEE, dd MMMM yyyy"
        return f.string(from: d)
    }
    static func time(_ d: Date) -> String {
        let f = DateFormatter(); f.locale = Locale(identifier: "en_US_POSIX"); f.dateFormat = "HH:mm:ss"
        let tz = TimeZone.current.abbreviation() ?? ""
        let names = ["GMT+7": "WIB", "GMT+8": "WITA", "GMT+9": "WIT"]
        return f.string(from: d) + " " + (names[tz] ?? tz)
    }
}
