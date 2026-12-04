import UIKit

// MARK: - Kartu ID (ukuran asli di A4 + tanda air)

enum IDType: String, CaseIterable, Identifiable {
    case general = "Umum", ktp = "Kartu ID", sim = "SIM", passport = "Paspor", bank = "Kartu Bank"
    case npwp = "NPWP", student = "Kartu Pelajar", kk = "Kartu Keluarga", cert = "Sertifikat"
    var id: String { rawValue }

    var sides: Int { [.ktp, .sim, .bank, .student].contains(self) ? 2 : 1 }
    var fixed: Bool { ![.general, .kk, .cert].contains(self) }
    var rounded: Bool { [.ktp, .sim, .bank, .npwp, .student].contains(self) }
    var mm: CGSize {
        switch self {
        case .general: return CGSize(width: 180, height: 250)
        case .passport: return CGSize(width: 125, height: 88)
        case .kk: return CGSize(width: 190, height: 135)
        case .cert: return CGSize(width: 180, height: 255)
        default: return CGSize(width: 85.6, height: 53.98)
        }
    }
    var hint: String {
        switch self {
        case .general: return "Foto dokumen apa saja, ditempatkan rapi di kertas A4."
        case .ktp: return "Foto sisi depan, lalu sisi belakang KTP/kartu identitas."
        case .sim: return "Foto sisi depan, lalu sisi belakang SIM."
        case .passport: return "Foto halaman data paspor (halaman berfoto)."
        case .bank: return "Foto sisi depan dan belakang. Tutup nomor CVV sebelum dibagikan."
        case .npwp: return "Foto kartu NPWP."
        case .student: return "Foto sisi depan, lalu sisi belakang kartu."
        case .kk: return "Foto lembar Kartu Keluarga (posisi mendatar)."
        case .cert: return "Foto sertifikat / ijazah / akta."
        }
    }
}

enum Compose {
    static let pxPerMM: CGFloat = 10
    static let a4 = CGSize(width: 2100, height: 2970)

    private static func oriented(_ img: UIImage, landscape: Bool) -> UIImage {
        let s = ImageUtils.pixelSize(img)
        if (s.width > s.height) != landscape && s.width != s.height { return ImageUtils.rotate(img, degrees: 90) }
        return img
    }

    static func idCopy(_ images: [UIImage], type: IDType, watermark: String?) -> UIImage {
        let limit = type.fixed ? type.sides : 2
        let imgs = images.prefix(limit).map { type.fixed ? oriented($0, landscape: type.mm.width > type.mm.height) : $0 }
        return UIGraphicsImageRenderer(size: a4, format: ImageUtils.format()).image { ctx in
            UIColor.white.setFill()
            ctx.fill(CGRect(origin: .zero, size: a4))
            let rects: [CGSize] = imgs.map { img in
                if type.fixed { return CGSize(width: type.mm.width * pxPerMM, height: type.mm.height * pxPerMM) }
                let maxW = type.mm.width * pxPerMM
                let maxH = (imgs.count > 1 ? type.mm.height / 2 : type.mm.height) * pxPerMM
                let s = ImageUtils.pixelSize(img)
                let k = min(maxW / s.width, maxH / s.height)
                return CGSize(width: s.width * k, height: s.height * k)
            }
            let gap = 14 * pxPerMM
            let total = rects.reduce(0) { $0 + $1.height } + gap * CGFloat(max(0, rects.count - 1))
            let centerY = type.fixed ? a4.height * 0.36 : a4.height / 2
            var y = max(15 * pxPerMM, centerY - total / 2)
            for (i, img) in imgs.enumerated() {
                let r = CGRect(x: (a4.width - rects[i].width) / 2, y: y, width: rects[i].width, height: rects[i].height)
                ctx.cgContext.saveGState()
                if type.rounded { UIBezierPath(roundedRect: r, cornerRadius: 3.2 * pxPerMM).addClip() }
                img.draw(in: r)
                ctx.cgContext.restoreGState()
                y += r.height + gap
            }
            if let w = watermark, !w.isEmpty { ImageFilters.tiledWatermark(ctx.cgContext, size: a4, text: w) }
        }
    }

    // MARK: - Gabungkan Beberapa Gambar

    enum Template: String, CaseIterable, Identifiable {
        case passport = "Paspor", idcard = "Kartu ID", r2c1 = "2x1", r1c2 = "1x2", r1c3 = "1x3", r3c1 = "3x1"
        case r1c4 = "1x4", r4c1 = "4x1", r2c2 = "2x2", r2c3 = "2x3", r3c2 = "3x2"
        var id: String { rawValue }
        var rows: Int { switch self { case .passport: return 1; case .idcard: return 2; default: return Int(String(rawValue.first!))! } }
        var cols: Int { switch self { case .passport, .idcard: return 1; default: return Int(String(rawValue.last!))! } }
        var perPage: Int { rows * cols }
        var fixedMM: CGSize? { self == .passport ? CGSize(width: 125, height: 88) : self == .idcard ? CGSize(width: 85.6, height: 53.98) : nil }
    }

    enum Paper: String, CaseIterable, Identifiable {
        case a4 = "A4", f4 = "F4", letter = "Letter", legal = "Legal"
        var id: String { rawValue }
        var mm: CGSize {
            switch self {
            case .a4: return CGSize(width: 210, height: 297)
            case .f4: return CGSize(width: 215, height: 330)
            case .letter: return CGSize(width: 215.9, height: 279.4)
            case .legal: return CGSize(width: 215.9, height: 355.6)
            }
        }
    }

    static func collage(_ images: [UIImage], t: Template, paper: Paper, pxPerMM k: CGFloat, watermark: String?) -> UIImage {
        let size = CGSize(width: (paper.mm.width * k).rounded(), height: (paper.mm.height * k).rounded())
        return UIGraphicsImageRenderer(size: size, format: ImageUtils.format()).image { ctx in
            UIColor.white.setFill()
            ctx.fill(CGRect(origin: .zero, size: size))
            if let f = t.fixedMM {
                let cw = f.width * k, ch = f.height * k, gap = 12 * k
                let n = min(images.count, t.perPage)
                var y = max(12 * k, size.height * 0.36 - (ch * CGFloat(n) + gap * CGFloat(n - 1)) / 2)
                for i in 0..<n {
                    oriented(images[i], landscape: cw > ch).draw(in: CGRect(x: (size.width - cw) / 2, y: y, width: cw, height: ch))
                    y += ch + gap
                }
            } else {
                let m = 10 * k, gap = 5 * k
                let cw = (size.width - 2 * m - gap * CGFloat(t.cols - 1)) / CGFloat(t.cols)
                let ch = (size.height - 2 * m - gap * CGFloat(t.rows - 1)) / CGFloat(t.rows)
                for (i, img) in images.prefix(t.perPage).enumerated() {
                    let cell = CGRect(x: m + CGFloat(i % t.cols) * (cw + gap), y: m + CGFloat(i / t.cols) * (ch + gap), width: cw, height: ch)
                    let o = oriented(img, landscape: cw > ch)
                    let s = ImageUtils.pixelSize(o)
                    let sc = min(cell.width / s.width, cell.height / s.height)
                    let dw = s.width * sc, dh = s.height * sc
                    o.draw(in: CGRect(x: cell.midX - dw / 2, y: cell.midY - dh / 2, width: dw, height: dh))
                }
            }
            if let w = watermark, !w.isEmpty { ImageFilters.tiledWatermark(ctx.cgContext, size: size, text: w, fontSize: 46 * k / 10) }
        }
    }

    // MARK: - Pas Foto

    enum PhotoSize: String, CaseIterable, Identifiable {
        case s2x3 = "2 × 3", s3x4 = "3 × 4", s4x6 = "4 × 6", pasporRI = "Paspor RI 4 × 6", visaUS = "Visa AS 5 × 5"
        case schengen = "Schengen/Eropa 3,5 × 4,5", uk = "Inggris 3,5 × 4,5", japan = "Jepang 3,5 × 4,5"
        case korea = "Korea 3,5 × 4,5", australia = "Australia 3,5 × 4,5", china = "Tiongkok 3,3 × 4,8"
        case malaysia = "Malaysia 3,5 × 5", singapore = "Singapura 3,5 × 4,5", saudi = "Arab Saudi/Umrah 4 × 6"
        case canada = "Kanada 5 × 7", india = "India 5,1 × 5,1"
        var id: String { rawValue }
        var mm: CGSize {
            switch self {
            case .s2x3: return CGSize(width: 20, height: 30)
            case .s3x4: return CGSize(width: 30, height: 40)
            case .s4x6, .pasporRI, .saudi: return CGSize(width: 40, height: 60)
            case .visaUS, .india: return CGSize(width: 51, height: 51)
            case .china: return CGSize(width: 33, height: 48)
            case .malaysia: return CGSize(width: 35, height: 50)
            case .canada: return CGSize(width: 50, height: 70)
            default: return CGSize(width: 35, height: 45)
            }
        }
    }

    enum PhotoBg: String, CaseIterable, Identifiable {
        case red = "Merah", blue = "Biru", white = "Putih", original = "Asli"
        var id: String { rawValue }
        var color: UIColor? {
            switch self {
            case .red: return UIColor(red: 200 / 255, green: 16 / 255, blue: 30 / 255, alpha: 1)
            case .blue: return UIColor(red: 0, green: 82 / 255, blue: 165 / 255, alpha: 1)
            case .white: return .white
            case .original: return nil
            }
        }
    }

    /// Potong pas foto (300 dpi). zoom 1..2.2, offsetY -1..1.
    static func idPhotoCrop(_ img: UIImage, size: PhotoSize, zoom: CGFloat, offsetY: CGFloat) -> UIImage {
        let src = ImageUtils.normalize(img, maxSide: 100_000)
        let ratio = size.mm.width / size.mm.height
        var cw = src.size.width, ch = cw / ratio
        if ch > src.size.height { ch = src.size.height; cw = ch * ratio }
        cw /= zoom; ch /= zoom
        let freeY = src.size.height - ch
        let top = min(max(0, freeY * (0.35 + offsetY * 0.5)), max(0, freeY))
        let crop = CGRect(x: (src.size.width - cw) / 2, y: top, width: cw, height: ch)
        let out = CGSize(width: (size.mm.width / 25.4 * 300).rounded(), height: (size.mm.height / 25.4 * 300).rounded())
        return UIGraphicsImageRenderer(size: out, format: ImageUtils.format()).image { _ in
            let s = out.width / crop.width
            src.draw(in: CGRect(x: -crop.minX * s, y: -crop.minY * s, width: src.size.width * s, height: src.size.height * s))
        }
    }

    /// Lembar cetak A4 300 dpi berisi beberapa pas foto dengan garis potong.
    static func idPhotoSheet(_ photo: UIImage, size: PhotoSize) -> UIImage {
        let dpmm: CGFloat = 300 / 25.4
        let page = CGSize(width: (210 * dpmm).rounded(), height: (297 * dpmm).rounded())
        return UIGraphicsImageRenderer(size: page, format: ImageUtils.format()).image { ctx in
            UIColor.white.setFill()
            ctx.fill(CGRect(origin: .zero, size: page))
            let pw = size.mm.width * dpmm, ph = size.mm.height * dpmm
            let gap = 3 * dpmm, m = 10 * dpmm
            let cols = max(1, Int((page.width - 2 * m + gap) / (pw + gap)))
            let rows = max(1, Int((page.height / 2 - m + gap) / (ph + gap)))
            UIColor.lightGray.setStroke()
            for r in 0..<rows {
                for c in 0..<cols {
                    let rect = CGRect(x: m + CGFloat(c) * (pw + gap), y: m + CGFloat(r) * (ph + gap), width: pw, height: ph)
                    photo.draw(in: rect)
                    UIBezierPath(rect: rect).stroke()
                }
            }
        }
    }

    /// Semua halaman disambung vertikal jadi satu gambar.
    static func longImage(_ urls: [URL], width: CGFloat = 1240) -> UIImage? {
        let imgs = urls.compactMap { ImageUtils.load($0, maxSide: width * 2) }
        guard !imgs.isEmpty else { return nil }
        let gap: CGFloat = 12
        var heights = imgs.map { img -> CGFloat in let s = ImageUtils.pixelSize(img); return (s.height * width / s.width).rounded() }
        var w = width
        let total = heights.reduce(0, +) + gap * CGFloat(imgs.count - 1)
        if total > 30000 { let f = 30000 / total; w = (width * f).rounded(); heights = heights.map { ($0 * f).rounded() } }
        let H = heights.reduce(0, +) + gap * CGFloat(imgs.count - 1)
        return UIGraphicsImageRenderer(size: CGSize(width: w, height: H), format: ImageUtils.format()).image { ctx in
            UIColor(white: 0.9, alpha: 1).setFill()
            ctx.fill(CGRect(x: 0, y: 0, width: w, height: H))
            var y: CGFloat = 0
            for (i, img) in imgs.enumerated() {
                img.draw(in: CGRect(x: 0, y: y, width: w, height: heights[i]))
                y += heights[i] + gap
            }
        }
    }
}

// MARK: - CountCam

enum Counter {
    struct Result { let total: Int; let annotated: UIImage }

    static func count(_ src: UIImage, invert: Bool, sensitivity: Double) -> Result {
        let small = ImageUtils.normalize(src, maxSide: 900)
        guard let p = Pixels(small) else { return Result(total: 0, annotated: src) }
        let w = p.w, h = p.h, n = w * h
        var gray = [Int](repeating: 0, count: n)
        for i in 0..<n {
            let k = i * 4
            gray[i] = (Int(p.data[k]) * 77 + Int(p.data[k + 1]) * 150 + Int(p.data[k + 2]) * 29) >> 8
        }
        var hist = [Int](repeating: 0, count: 256)
        gray.forEach { hist[$0] += 1 }
        var sum = 0.0
        for i in 0..<256 { sum += Double(i * hist[i]) }
        var sumB = 0.0, wB = 0, best = 0.0, thr = 128
        for t in 0..<256 {
            wB += hist[t]
            if wB == 0 { continue }
            let wF = n - wB
            if wF == 0 { break }
            sumB += Double(t * hist[t])
            let mB = sumB / Double(wB), mF = (sum - sumB) / Double(wF)
            let between = Double(wB) * Double(wF) * (mB - mF) * (mB - mF)
            if between > best { best = between; thr = t }
        }
        var objDark = gray.filter { $0 <= thr }.count < n / 2
        if invert { objDark.toggle() }
        var fg = [Bool](repeating: false, count: n)
        for i in 0..<n { fg[i] = objDark ? gray[i] <= thr : gray[i] > thr }
        var er = [Bool](repeating: false, count: n)
        for y in 1..<(h - 1) { for x in 1..<(w - 1) {
            let i = y * w + x
            er[i] = fg[i] && fg[i - 1] && fg[i + 1] && fg[i - w] && fg[i + w]
        } }
        var label = [Int32](repeating: 0, count: n)
        var stack = [Int](); stack.reserveCapacity(4096)
        var comps: [(area: Int, sx: Int, sy: Int)] = []
        for s in 0..<n where er[s] && label[s] == 0 {
            let id = Int32(comps.count + 1)
            var area = 0, sx = 0, sy = 0
            stack.append(s); label[s] = id
            while let i = stack.popLast() {
                area += 1; sx += i % w; sy += i / w
                let x = i % w, y = i / w
                if x > 0, er[i - 1], label[i - 1] == 0 { label[i - 1] = id; stack.append(i - 1) }
                if x < w - 1, er[i + 1], label[i + 1] == 0 { label[i + 1] = id; stack.append(i + 1) }
                if y > 0, er[i - w], label[i - w] == 0 { label[i - w] = id; stack.append(i - w) }
                if y < h - 1, er[i + w], label[i + w] == 0 { label[i + w] = id; stack.append(i + w) }
            }
            comps.append((area, sx, sy))
        }
        let minArea = max(6, n / 40000)
        let big = comps.filter { $0.area >= minArea }
        let areas = big.map { $0.area }.sorted()
        let median = areas.isEmpty ? 1 : areas[areas.count / 2]
        let keepMin = Double(median) * (0.15 + 0.5 * (1 - sensitivity))
        let scale = ImageUtils.pixelSize(src).width / CGFloat(w)
        struct Blob { let cx: CGFloat; let cy: CGFloat; let r: CGFloat; let count: Int }
        let blobs: [Blob] = big.filter { Double($0.area) >= keepMin && $0.area < n / 4 }.map { c in
            let cnt = Double(c.area) > Double(median) * 1.7 ? max(1, Int((Double(c.area) / Double(median)).rounded())) : 1
            return Blob(cx: CGFloat(c.sx) / CGFloat(c.area) * scale, cy: CGFloat(c.sy) / CGFloat(c.area) * scale,
                        r: sqrt(CGFloat(c.area) / .pi) * scale, count: cnt)
        }
        let base = ImageUtils.normalize(src, maxSide: 1800)
        let bs = base.size
        let k = bs.width / ImageUtils.pixelSize(src).width
        let annotated = UIGraphicsImageRenderer(size: bs, format: ImageUtils.format()).image { ctx in
            base.draw(at: .zero)
            var num = 0
            for b in blobs.sorted(by: { Int($0.cy / 50) == Int($1.cy / 50) ? $0.cx < $1.cx : $0.cy < $1.cy }) {
                num += b.count
                let c = CGPoint(x: b.cx * k, y: b.cy * k)
                let r = max(b.r * k, bs.width / 80)
                let ring = UIBezierPath(ovalIn: CGRect(x: c.x - r, y: c.y - r, width: 2 * r, height: 2 * r))
                ring.lineWidth = max(3, bs.width / 300)
                UIColor.brandUI.setStroke(); ring.stroke()
                let tr = max(bs.width / 70, r * 0.45)
                UIColor.brandUI.withAlphaComponent(0.86).setFill()
                UIBezierPath(ovalIn: CGRect(x: c.x - tr, y: c.y - tr, width: 2 * tr, height: 2 * tr)).fill()
                let t = (b.count > 1 ? "\(num)*" : "\(num)") as NSString
                let attrs: [NSAttributedString.Key: Any] = [.font: UIFont.boldSystemFont(ofSize: tr * 1.1), .foregroundColor: UIColor.white]
                let ts = t.size(withAttributes: attrs)
                t.draw(at: CGPoint(x: c.x - ts.width / 2, y: c.y - ts.height / 2), withAttributes: attrs)
            }
            _ = ctx
        }
        return Result(total: blobs.reduce(0) { $0 + $1.count }, annotated: annotated)
    }
}
