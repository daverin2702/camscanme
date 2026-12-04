import UIKit
import Vision
import CoreImage
import CoreImage.CIFilterBuiltins

/// OCR, deteksi tepi dokumen, segmentasi orang & barcode memakai framework Vision (offline, di perangkat).
enum VisionTools {

    struct Line { let text: String; let box: CGRect }  // box dalam piksel, asal kiri-atas

    private static func cg(_ img: UIImage) -> CGImage? { ImageUtils.normalize(img, maxSide: 100_000).cgImage }

    static func recognizeLines(_ img: UIImage, fast: Bool = false) -> [Line] {
        guard let cg = cg(img) else { return [] }
        let req = VNRecognizeTextRequest()
        req.recognitionLevel = fast ? .fast : .accurate
        req.usesLanguageCorrection = !fast
        if #available(iOS 16.0, *) { req.automaticallyDetectsLanguage = true }
        let handler = VNImageRequestHandler(cgImage: cg, options: [:])
        try? handler.perform([req])
        let w = CGFloat(cg.width), h = CGFloat(cg.height)
        return (req.results ?? []).compactMap { o in
            guard let t = o.topCandidates(1).first?.string else { return nil }
            let b = o.boundingBox
            return Line(text: t, box: CGRect(x: b.minX * w, y: (1 - b.maxY) * h, width: b.width * w, height: b.height * h))
        }
    }

    /// Teks lengkap, baris diurutkan atas -> bawah, kiri -> kanan.
    static func recognize(_ img: UIImage) -> String {
        table(img).map { $0.joined(separator: "  ") }.joined(separator: "\n")
    }

    /// Susun hasil OCR jadi tabel: baris dikelompokkan berdasar posisi vertikal.
    static func table(_ img: UIImage) -> [[String]] {
        let lines = recognizeLines(img).sorted { $0.box.midY < $1.box.midY }
        var rows: [[Line]] = []
        for l in lines {
            if var last = rows.last {
                let cy = last.map { $0.box.midY }.reduce(0, +) / CGFloat(last.count)
                if abs(l.box.midY - cy) < l.box.height * 0.6 {
                    last.append(l)
                    rows[rows.count - 1] = last
                    continue
                }
            }
            rows.append([l])
        }
        return rows.map { $0.sorted { $0.box.minX < $1.box.minX }.map { $0.text } }
    }

    /// Deteksi tepi dokumen: 4 titik ternormalisasi (kiri-atas, kanan-atas, kanan-bawah, kiri-bawah), asal kiri-atas.
    static func detectQuad(_ img: UIImage) -> [CGPoint]? {
        guard let cg = cg(img) else { return nil }
        let req = VNDetectRectanglesRequest()
        req.maximumObservations = 1
        req.minimumConfidence = 0.5
        req.minimumAspectRatio = 0.2
        req.minimumSize = 0.2
        req.quadratureTolerance = 30
        try? VNImageRequestHandler(cgImage: cg, options: [:]).perform([req])
        guard let r = req.results?.first else { return nil }
        func f(_ p: CGPoint) -> CGPoint { CGPoint(x: p.x, y: 1 - p.y) }
        return [f(r.topLeft), f(r.topRight), f(r.bottomRight), f(r.bottomLeft)]
    }

    static let fullQuad = [CGPoint(x: 0, y: 0), CGPoint(x: 1, y: 0), CGPoint(x: 1, y: 1), CGPoint(x: 0, y: 1)]

    /// Koreksi perspektif 4 titik (ternormalisasi, asal kiri-atas).
    static func warp(_ img: UIImage, quad: [CGPoint]) -> UIImage {
        guard let cgimg = cg(img), quad.count == 4 else { return img }
        let input = CIImage(cgImage: cgimg)
        let W = CGFloat(cgimg.width), H = CGFloat(cgimg.height)
        func p(_ q: CGPoint) -> CGPoint { CGPoint(x: q.x * W, y: (1 - q.y) * H) } // CI: asal kiri-bawah
        let f = CIFilter.perspectiveCorrection()
        f.inputImage = input
        f.topLeft = p(quad[0]); f.topRight = p(quad[1]); f.bottomRight = p(quad[2]); f.bottomLeft = p(quad[3])
        guard let out = f.outputImage, let res = ImageFilters.ci.createCGImage(out, from: out.extent) else { return img }
        return UIImage(cgImage: res)
    }

    /// Masker orang (0..1) seukuran gambar, untuk ganti latar Pas Foto.
    static func personMask(_ img: UIImage) -> CIImage? {
        guard let cg = cg(img) else { return nil }
        let req = VNGeneratePersonSegmentationRequest()
        req.qualityLevel = .accurate
        req.outputPixelFormat = kCVPixelFormatType_OneComponent8
        try? VNImageRequestHandler(cgImage: cg, options: [:]).perform([req])
        guard let buf = req.results?.first?.pixelBuffer else { return nil }
        var mask = CIImage(cvPixelBuffer: buf)
        let sx = CGFloat(cg.width) / mask.extent.width, sy = CGFloat(cg.height) / mask.extent.height
        mask = mask.transformed(by: CGAffineTransform(scaleX: sx, y: sy))
        return mask
    }

    static func replaceBackground(_ img: UIImage, mask: CIImage, color: UIColor) -> UIImage {
        guard let cgimg = cg(img) else { return img }
        let input = CIImage(cgImage: cgimg)
        let bg = CIImage(color: CIColor(color: color)).cropped(to: input.extent)
        let f = CIFilter.blendWithMask()
        f.inputImage = input
        f.backgroundImage = bg
        f.maskImage = mask.cropped(to: input.extent)
        guard let out = f.outputImage, let res = ImageFilters.ci.createCGImage(out, from: input.extent) else { return img }
        return UIImage(cgImage: res)
    }

    /// Baca kode QR / barcode dari gambar diam.
    static func barcode(_ img: UIImage) -> String? {
        guard let cg = cg(img) else { return nil }
        let req = VNDetectBarcodesRequest()
        try? VNImageRequestHandler(cgImage: cg, options: [:]).perform([req])
        return req.results?.compactMap { $0.payloadStringValue }.first
    }
}
