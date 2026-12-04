import UIKit
import CoreImage
import CoreImage.CIFilterBuiltins

enum ScanFilter: String, CaseIterable, Identifiable {
    case original = "Asli", magic = "Warna Ajaib", enhance = "Tingkatkan", gray = "Abu-abu", bw = "Hitam Putih"
    case eco = "Hemat Tinta", noShadow = "Hapus Bayangan", noMarks = "Hapus Penanda", restore = "Pulihkan Foto"
    var id: String { rawValue }
}

struct EditParams: Equatable {
    var rotation = 0
    var filter: ScanFilter = .original
    var brightness: Double = 0   // -100..100
    var contrast: Double = 1     // 0.5..2
    var watermark = ""
    var flipH = false
    var flipV = false
}

/// Penyangga piksel RGBX 8-bit untuk olahan cepat.
final class Pixels {
    let w: Int
    let h: Int
    var data: [UInt8]

    init?(_ img: UIImage) {
        let n = ImageUtils.normalize(img, maxSide: 100_000)
        guard let cg = n.cgImage else { return nil }
        w = cg.width
        h = cg.height
        data = [UInt8](repeating: 255, count: w * h * 4)
        let ok: Bool = data.withUnsafeMutableBytes { ptr -> Bool in
            guard let ctx = CGContext(data: ptr.baseAddress, width: w, height: h, bitsPerComponent: 8, bytesPerRow: w * 4,
                                      space: CGColorSpaceCreateDeviceRGB(),
                                      bitmapInfo: CGImageAlphaInfo.noneSkipLast.rawValue) else { return false }
            ctx.draw(cg, in: CGRect(x: 0, y: 0, width: w, height: h))
            return true
        }
        if !ok { return nil }
    }

    func image() -> UIImage {
        let provider = CGDataProvider(data: Data(data) as CFData)!
        let cg = CGImage(width: w, height: h, bitsPerComponent: 8, bitsPerPixel: 32, bytesPerRow: w * 4,
                         space: CGColorSpaceCreateDeviceRGB(),
                         bitmapInfo: CGBitmapInfo(rawValue: CGImageAlphaInfo.noneSkipLast.rawValue),
                         provider: provider, decode: nil, shouldInterpolate: true, intent: .defaultIntent)!
        return UIImage(cgImage: cg)
    }
}

enum ImageFilters {
    static let ci = CIContext(options: [.useSoftwareRenderer: false])

    static func render(_ ciImage: CIImage, like src: UIImage) -> UIImage {
        guard let cg = ci.createCGImage(ciImage, from: ciImage.extent) else { return src }
        return UIImage(cgImage: cg)
    }

    static func ciImage(_ img: UIImage) -> CIImage? {
        let n = ImageUtils.normalize(img, maxSide: 100_000)
        if let cg = n.cgImage { return CIImage(cgImage: cg) }
        return CIImage(image: n)
    }

    static func colorControls(_ img: UIImage, brightness: Double = 0, contrast: Double = 1, saturation: Double = 1) -> UIImage {
        guard let input = ciImage(img) else { return img }
        let f = CIFilter.colorControls()
        f.inputImage = input
        f.brightness = Float(brightness)
        f.contrast = Float(contrast)
        f.saturation = Float(saturation)
        guard let out = f.outputImage else { return img }
        return render(out.cropped(to: input.extent), like: img)
    }

    static func render(_ src: UIImage, _ p: EditParams) -> UIImage {
        var img = ImageUtils.rotate(src, degrees: p.rotation)
        if p.flipH { img = ImageUtils.flip(img, horizontal: true) }
        if p.flipV { img = ImageUtils.flip(img, horizontal: false) }
        img = apply(img, p.filter)
        if p.brightness != 0 || p.contrast != 1 {
            img = colorControls(img, brightness: p.brightness / 255, contrast: p.contrast)
        }
        if !p.watermark.trimmingCharacters(in: .whitespaces).isEmpty { img = watermark(img, p.watermark) }
        return img
    }

    static func apply(_ img: UIImage, _ f: ScanFilter) -> UIImage {
        switch f {
        case .original: return img
        case .enhance: return colorControls(img, brightness: 0.04, contrast: 1.3, saturation: 1.25)
        case .gray: return colorControls(img, brightness: 0.03, contrast: 1.15, saturation: 0)
        case .magic: return normalizeBackground(img, keepColor: true, boost: 1.2)
        case .noShadow: return normalizeBackground(img, keepColor: true, boost: 1.0)
        case .bw: return adaptiveThreshold(img, ratio: 0.88)
        case .eco:
            let g = normalizeBackground(img, keepColor: false, boost: 1.0)
            return colorControls(g, brightness: 0.23, contrast: 0.75, saturation: 0)
        case .noMarks: return removeMarks(img)
        case .restore: return restorePhoto(img)
        }
    }

    // MARK: - Rata-rata lokal (latar kertas)

    private struct LocalMean {
        let sw: Int, sh: Int, step: Int
        let mean: [Int32]
        func at(_ x: Int, _ y: Int) -> Int32 { mean[min(sh - 1, y / step) * sw + min(sw - 1, x / step)] }
    }

    private static func localMean(_ p: Pixels, useMaxBg: Bool) -> LocalMean {
        let w = p.w, h = p.h
        let step = max(4, max(w, h) / 300)
        let sw = (w + step - 1) / step, sh = (h + step - 1) / step
        var small = [Int32](repeating: 0, count: sw * sh)
        p.data.withUnsafeBufferPointer { d in
            for sy in 0..<sh {
                for sx in 0..<sw {
                    var sum: Int32 = 0, n: Int32 = 0, mx: Int32 = 0
                    var yy = sy * step
                    while yy < min(h, sy * step + step) {
                        var xx = sx * step
                        while xx < min(w, sx * step + step) {
                            let i = (yy * w + xx) * 4
                            let l = (Int32(d[i]) * 77 + Int32(d[i + 1]) * 150 + Int32(d[i + 2]) * 29) >> 8
                            sum += l; n += 1
                            if l > mx { mx = l }
                            xx += 2
                        }
                        yy += 2
                    }
                    let avg = sum / max(1, n)
                    small[sy * sw + sx] = useMaxBg ? (avg + mx) / 2 : avg
                }
            }
        }
        let r = max(3, max(sw, sh) / 24)
        var integ = [Int64](repeating: 0, count: (sw + 1) * (sh + 1))
        for y in 0..<sh {
            var row: Int64 = 0
            for x in 0..<sw {
                row += Int64(small[y * sw + x])
                integ[(y + 1) * (sw + 1) + x + 1] = integ[y * (sw + 1) + x + 1] + row
            }
        }
        var mean = [Int32](repeating: 0, count: sw * sh)
        for y in 0..<sh {
            let y1 = max(0, y - r), y2 = min(sh, y + r + 1)
            for x in 0..<sw {
                let x1 = max(0, x - r), x2 = min(sw, x + r + 1)
                let s = integ[y2 * (sw + 1) + x2] - integ[y1 * (sw + 1) + x2] - integ[y2 * (sw + 1) + x1] + integ[y1 * (sw + 1) + x1]
                mean[y * sw + x] = Int32(s / Int64((y2 - y1) * (x2 - x1)))
            }
        }
        return LocalMean(sw: sw, sh: sh, step: step, mean: mean)
    }

    /// "Warna Ajaib" / Hapus Bayangan: kertas jadi putih bersih, tinta tetap tajam.
    static func normalizeBackground(_ img: UIImage, keepColor: Bool, boost: Float) -> UIImage {
        guard let p = Pixels(img) else { return img }
        let lm = localMean(p, useMaxBg: true)
        let w = p.w
        p.data.withUnsafeMutableBufferPointer { d in
            for y in 0..<p.h {
                for x in 0..<w {
                    let i = (y * w + x) * 4
                    let bg = Float(max(40, lm.at(x, y)))
                    let k = 248 / bg
                    var r = Float(d[i]) * k, g = Float(d[i + 1]) * k, b = Float(d[i + 2]) * k
                    if !keepColor { let l = r * 0.3 + g * 0.59 + b * 0.11; r = l; g = l; b = l }
                    if boost != 1 {
                        let l = r * 0.3 + g * 0.59 + b * 0.11
                        r = l + (r - l) * boost; g = l + (g - l) * boost; b = l + (b - l) * boost
                        r = (r - 128) * boost + 138; g = (g - 128) * boost + 138; b = (b - 128) * boost + 138
                    }
                    d[i] = UInt8(max(0, min(255, r))); d[i + 1] = UInt8(max(0, min(255, g))); d[i + 2] = UInt8(max(0, min(255, b)))
                }
            }
        }
        return p.image()
    }

    /// Hitam putih tajam (adaptive threshold).
    static func adaptiveThreshold(_ img: UIImage, ratio: Float) -> UIImage {
        guard let p = Pixels(img) else { return img }
        let lm = localMean(p, useMaxBg: false)
        let w = p.w
        p.data.withUnsafeMutableBufferPointer { d in
            for y in 0..<p.h {
                for x in 0..<w {
                    let i = (y * w + x) * 4
                    let l = (Int32(d[i]) * 77 + Int32(d[i + 1]) * 150 + Int32(d[i + 2]) * 29) >> 8
                    let v: UInt8 = Float(l) < Float(lm.at(x, y)) * ratio ? 0 : 255
                    d[i] = v; d[i + 1] = v; d[i + 2] = v
                }
            }
        }
        return p.image()
    }

    /// Hapus Penanda: buang coretan pena berwarna & stabilo, teks hitam tetap.
    static func removeMarks(_ img: UIImage) -> UIImage {
        let clean = normalizeBackground(img, keepColor: true, boost: 1)
        guard let p = Pixels(clean) else { return img }
        p.data.withUnsafeMutableBufferPointer { d in
            var i = 0
            while i < d.count {
                let r = Int(d[i]), g = Int(d[i + 1]), b = Int(d[i + 2])
                let sat = max(r, g, b) - min(r, g, b)
                if sat > 45 { d[i] = 255; d[i + 1] = 255; d[i + 2] = 255 }
                else { let l = UInt8((r * 77 + g * 150 + b * 29) >> 8); d[i] = l; d[i + 1] = l; d[i + 2] = l }
                i += 4
            }
        }
        return p.image()
    }

    /// Pulihkan Foto: koreksi otomatis Core Image + warna lebih hidup + penajaman.
    static func restorePhoto(_ img: UIImage) -> UIImage {
        guard var input = ciImage(img) else { return img }
        let ext = input.extent
        for f in input.autoAdjustmentFilters(options: [.redEye: false]) {
            f.setValue(input, forKey: kCIInputImageKey)
            if let o = f.outputImage { input = o }
        }
        let cc = CIFilter.colorControls()
        cc.inputImage = input
        cc.saturation = 1.15
        cc.contrast = 1.05
        let sharp = CIFilter.sharpenLuminance()
        sharp.inputImage = cc.outputImage
        sharp.sharpness = 0.5
        guard let out = sharp.outputImage else { return img }
        return render(out.cropped(to: ext), like: img)
    }

    static func pixelate(_ img: UIImage) -> UIImage {
        guard let input = ciImage(img) else { return img }
        let f = CIFilter.pixellate()
        f.inputImage = input.clampedToExtent()
        f.scale = Float(max(6, input.extent.width / 45))
        f.center = CGPoint(x: 0, y: 0)
        guard let out = f.outputImage else { return img }
        return render(out.cropped(to: input.extent), like: img)
    }

    /// Warna kertas di sekitar area (persentil 70 dari tepi kotak) untuk Hapus Cerdas.
    static func sampleBackground(_ img: UIImage, rect: CGRect) -> UIColor {
        guard let p = Pixels(img) else { return .white }
        let l = max(0, min(p.w - 1, Int(rect.minX))), r = max(0, min(p.w - 1, Int(rect.maxX)))
        let t = max(0, min(p.h - 1, Int(rect.minY))), b = max(0, min(p.h - 1, Int(rect.maxY)))
        var rs: [Int] = [], gs: [Int] = [], bs: [Int] = []
        func add(_ x: Int, _ y: Int) {
            let i = (y * p.w + x) * 4
            rs.append(Int(p.data[i])); gs.append(Int(p.data[i + 1])); bs.append(Int(p.data[i + 2]))
        }
        let sx = max(1, (r - l) / 40), sy = max(1, (b - t) / 40)
        var x = l
        while x <= r { add(x, t); add(x, b); x += sx }
        var y = t
        while y <= b { add(l, y); add(r, y); y += sy }
        if rs.isEmpty { return .white }
        rs.sort(); gs.sort(); bs.sort()
        let k = min(rs.count - 1, Int(Double(rs.count) * 0.7))
        return UIColor(red: CGFloat(rs[k]) / 255, green: CGFloat(gs[k]) / 255, blue: CGFloat(bs[k]) / 255, alpha: 1)
    }

    // MARK: - Teks di atas gambar

    static func watermark(_ img: UIImage, _ text: String) -> UIImage {
        let src = ImageUtils.normalize(img, maxSide: 100_000)
        let size = src.size
        return UIGraphicsImageRenderer(size: size, format: ImageUtils.format()).image { ctx in
            src.draw(at: .zero)
            let diag = sqrt(size.width * size.width + size.height * size.height)
            var font = UIFont.boldSystemFont(ofSize: 10)
            let tw = (text as NSString).size(withAttributes: [.font: font]).width
            font = UIFont.boldSystemFont(ofSize: min(10 * diag * 0.7 / max(tw, 1), size.width * 0.25))
            let attrs: [NSAttributedString.Key: Any] = [.font: font, .foregroundColor: UIColor(white: 0.47, alpha: 0.28)]
            let ts = (text as NSString).size(withAttributes: attrs)
            let c = ctx.cgContext
            c.translateBy(x: size.width / 2, y: size.height / 2)
            c.rotate(by: -atan2(size.height, size.width))
            (text as NSString).draw(at: CGPoint(x: -ts.width / 2, y: -ts.height / 2), withAttributes: attrs)
        }
    }

    /// Tanda air miring berulang (dipakai Kartu ID & Kolase).
    static func tiledWatermark(_ c: CGContext, size: CGSize, text: String, fontSize: CGFloat = 46) {
        let attrs: [NSAttributedString.Key: Any] = [
            .font: UIFont.boldSystemFont(ofSize: fontSize),
            .foregroundColor: UIColor(white: 0.43, alpha: 0.24),
        ]
        let tw = (text as NSString).size(withAttributes: attrs).width + fontSize * 3
        let stepY = fontSize * 5
        c.saveGState()
        c.translateBy(x: size.width / 2, y: size.height / 2)
        c.rotate(by: -30 * .pi / 180)
        c.translateBy(x: -size.width / 2, y: -size.height / 2)
        let diag = size.width + size.height
        var row = 0
        var y = -diag / 2
        while y < size.height + diag / 2 {
            var x = -diag / 2 + (row % 2 == 0 ? 0 : tw / 2)
            while x < size.width + diag / 2 {
                UIGraphicsPushContext(c)
                (text as NSString).draw(at: CGPoint(x: x, y: y), withAttributes: attrs)
                UIGraphicsPopContext()
                x += tw
            }
            y += stepY
            row += 1
        }
        c.restoreGState()
    }

    /// Stempel waktu + lokasi di kanan bawah (waktu oranye, alamat/koordinat putih).
    static func stampInfo(_ img: UIImage, timeLines: [String], infoLines: [String]) -> UIImage {
        let src = ImageUtils.normalize(img, maxSide: 100_000)
        let size = src.size
        let base = max(size.width, size.height) * 0.030
        let margin = base * 0.8
        let maxW = size.width * 0.88
        let shadow = NSShadow()
        shadow.shadowColor = UIColor.black
        shadow.shadowBlurRadius = base * 0.15
        shadow.shadowOffset = CGSize(width: base * 0.05, height: base * 0.05)
        let timeAttrs: [NSAttributedString.Key: Any] = [
            .font: UIFont.monospacedSystemFont(ofSize: base, weight: .bold),
            .foregroundColor: UIColor(red: 1, green: 0.6, blue: 0, alpha: 1), .shadow: shadow,
        ]
        let infoAttrs: [NSAttributedString.Key: Any] = [
            .font: UIFont.boldSystemFont(ofSize: base * 0.72), .foregroundColor: UIColor.white, .shadow: shadow,
        ]
        func wrap(_ text: String, _ attrs: [NSAttributedString.Key: Any]) -> [String] {
            var res: [String] = [], cur = ""
            for w in text.split(separator: " ").map(String.init) {
                let t = cur.isEmpty ? w : cur + " " + w
                if (t as NSString).size(withAttributes: attrs).width > maxW && !cur.isEmpty { res.append(cur); cur = w } else { cur = t }
            }
            if !cur.isEmpty { res.append(cur) }
            return res
        }
        var rows: [(String, [NSAttributedString.Key: Any])] = []
        timeLines.forEach { l in wrap(l, timeAttrs).forEach { rows.append(($0, timeAttrs)) } }
        infoLines.forEach { l in wrap(l, infoAttrs).forEach { rows.append(($0, infoAttrs)) } }
        let lineH: ([NSAttributedString.Key: Any]) -> CGFloat = { a in ((a[.font] as? UIFont)?.pointSize ?? base) * 1.3 }
        let total = rows.reduce(CGFloat(0)) { $0 + lineH($1.1) }
        return UIGraphicsImageRenderer(size: size, format: ImageUtils.format()).image { ctx in
            src.draw(at: .zero)
            let top = size.height - total - margin * 3
            let colors = [UIColor.clear.cgColor, UIColor(white: 0, alpha: 0.6).cgColor] as CFArray
            if let g = CGGradient(colorsSpace: CGColorSpaceCreateDeviceRGB(), colors: colors, locations: [0, 1]) {
                ctx.cgContext.drawLinearGradient(g, start: CGPoint(x: 0, y: top), end: CGPoint(x: 0, y: size.height), options: [])
            }
            var y = size.height - margin
            for (text, attrs) in rows.reversed() {
                let h = lineH(attrs)
                let ts = (text as NSString).size(withAttributes: attrs)
                (text as NSString).draw(at: CGPoint(x: size.width - margin - ts.width, y: y - h), withAttributes: attrs)
                y -= h
            }
        }
    }
}
