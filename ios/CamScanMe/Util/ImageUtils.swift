import UIKit
import ImageIO

enum ImageUtils {
    static func format(opaque: Bool = true) -> UIGraphicsImageRendererFormat {
        let f = UIGraphicsImageRendererFormat()
        f.scale = 1
        f.opaque = opaque
        return f
    }

    /// Muat gambar (orientasi EXIF sudah diterapkan) dengan sisi panjang maksimal.
    static func load(_ url: URL, maxSide: CGFloat) -> UIImage? {
        guard let src = CGImageSourceCreateWithURL(url as CFURL, nil) else { return nil }
        return thumb(src, maxSide)
    }

    static func load(data: Data, maxSide: CGFloat) -> UIImage? {
        guard let src = CGImageSourceCreateWithData(data as CFData, nil) else { return nil }
        return thumb(src, maxSide)
    }

    private static func thumb(_ src: CGImageSource, _ maxSide: CGFloat) -> UIImage? {
        let opts: [CFString: Any] = [
            kCGImageSourceCreateThumbnailFromImageAlways: true,
            kCGImageSourceCreateThumbnailWithTransform: true,
            kCGImageSourceThumbnailMaxPixelSize: Int(maxSide),
            kCGImageSourceShouldCacheImmediately: true,
        ]
        guard let cg = CGImageSourceCreateThumbnailAtIndex(src, 0, opts as CFDictionary) else { return nil }
        return UIImage(cgImage: cg)
    }

    static func pixelSize(_ img: UIImage) -> CGSize {
        if let cg = img.cgImage, img.imageOrientation == .up { return CGSize(width: cg.width, height: cg.height) }
        return CGSize(width: img.size.width * img.scale, height: img.size.height * img.scale)
    }

    /// Gambar tegak (orientasi .up), skala 1, sisi panjang maksimal maxSide.
    static func normalize(_ img: UIImage, maxSide: CGFloat) -> UIImage {
        let px = pixelSize(img)
        let s = min(1, maxSide / max(px.width, px.height, 1))
        let size = CGSize(width: max(1, (px.width * s).rounded()), height: max(1, (px.height * s).rounded()))
        if s == 1, img.imageOrientation == .up, img.scale == 1, img.cgImage != nil { return img }
        return UIGraphicsImageRenderer(size: size, format: format()).image { _ in
            img.draw(in: CGRect(origin: .zero, size: size))
        }
    }

    static func rotate(_ img: UIImage, degrees: Int) -> UIImage {
        let d = ((degrees % 360) + 360) % 360
        if d == 0 { return img }
        let src = normalize(img, maxSide: 100_000)
        let w = src.size.width, h = src.size.height
        let size = (d == 90 || d == 270) ? CGSize(width: h, height: w) : CGSize(width: w, height: h)
        return UIGraphicsImageRenderer(size: size, format: format()).image { ctx in
            let c = ctx.cgContext
            c.translateBy(x: size.width / 2, y: size.height / 2)
            c.rotate(by: CGFloat(d) * .pi / 180)
            src.draw(in: CGRect(x: -w / 2, y: -h / 2, width: w, height: h))
        }
    }

    static func flip(_ img: UIImage, horizontal: Bool) -> UIImage {
        let src = normalize(img, maxSide: 100_000)
        let size = src.size
        return UIGraphicsImageRenderer(size: size, format: format()).image { ctx in
            let c = ctx.cgContext
            if horizontal { c.translateBy(x: size.width, y: 0); c.scaleBy(x: -1, y: 1) }
            else { c.translateBy(x: 0, y: size.height); c.scaleBy(x: 1, y: -1) }
            src.draw(in: CGRect(origin: .zero, size: size))
        }
    }

    static func resized(_ img: UIImage, maxSide: CGFloat) -> UIImage { normalize(img, maxSide: maxSide) }

    static func blank(_ size: CGSize, color: UIColor = .white) -> UIImage {
        UIGraphicsImageRenderer(size: size, format: format()).image { ctx in
            color.setFill(); ctx.fill(CGRect(origin: .zero, size: size))
        }
    }
}
