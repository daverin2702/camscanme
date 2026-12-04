import Foundation
import CoreLocation
import NaturalLanguage

// MARK: - Lokasi (GPS HP) + alamat OpenStreetMap

/// Lokasi untuk Stempel waktu: koordinat dari GPS HP, alamat dari OpenStreetMap (Nominatim), bukan Google Maps.
@MainActor
final class GeoStamp: NSObject, CLLocationManagerDelegate {
    static let shared = GeoStamp()

    struct Place { let lat: Double; let lon: Double; let address: String? }

    private let manager = CLLocationManager()
    private var waiters: [CheckedContinuation<CLLocation?, Never>] = []
    private var cache: [String: String] = [:]

    override init() {
        super.init()
        manager.delegate = self
        manager.desiredAccuracy = kCLLocationAccuracyBest
    }

    var authorized: Bool {
        let s = manager.authorizationStatus
        return s == .authorizedWhenInUse || s == .authorizedAlways
    }

    func requestPermission() {
        if manager.authorizationStatus == .notDetermined { manager.requestWhenInUseAuthorization() }
    }

    func currentLocation() async -> CLLocation? {
        requestPermission()
        if let l = manager.location, -l.timestamp.timeIntervalSinceNow < 120, l.horizontalAccuracy < 100 { return l }
        return await withCheckedContinuation { (c: CheckedContinuation<CLLocation?, Never>) in
            waiters.append(c)
            manager.requestLocation()
            Task { @MainActor [weak self] in
                try? await Task.sleep(nanoseconds: 20_000_000_000)
                self?.finish(self?.manager.location)
            }
        }
    }

    private func finish(_ l: CLLocation?) {
        let w = waiters
        waiters.removeAll()
        w.forEach { $0.resume(returning: l) }
    }

    nonisolated func locationManager(_ manager: CLLocationManager, didUpdateLocations locations: [CLLocation]) {
        let l = locations.last
        Task { @MainActor in self.finish(l) }
    }

    nonisolated func locationManager(_ manager: CLLocationManager, didFailWithError error: Error) {
        Task { @MainActor in self.finish(self.manager.location) }
    }

    nonisolated func locationManagerDidChangeAuthorization(_ manager: CLLocationManager) {}

    func reverse(lat: Double, lon: Double) async -> String? {
        let key = String(format: "%.4f,%.4f", lat, lon)
        if let c = cache[key] { return c }
        var comps = URLComponents(string: "https://nominatim.openstreetmap.org/reverse")!
        comps.queryItems = [
            URLQueryItem(name: "format", value: "jsonv2"), URLQueryItem(name: "zoom", value: "18"),
            URLQueryItem(name: "addressdetails", value: "1"), URLQueryItem(name: "accept-language", value: "id,en"),
            URLQueryItem(name: "lat", value: String(format: "%.7f", lat)), URLQueryItem(name: "lon", value: String(format: "%.7f", lon)),
        ]
        var req = URLRequest(url: comps.url!, timeoutInterval: 12)
        // Kebijakan Nominatim: wajib User-Agent yang jelas
        req.setValue("CamScanMe/1.0 (iOS; github.com/daverin2702/camscanme)", forHTTPHeaderField: "User-Agent")
        guard let (data, _) = try? await URLSession.shared.data(for: req),
              let o = try? JSONSerialization.jsonObject(with: data) as? [String: Any] else { return nil }
        var text: String?
        if let a = o["address"] as? [String: Any] {
            func g(_ keys: String...) -> String? {
                for k in keys { if let v = a[k] as? String, !v.isEmpty { return v } }
                return nil
            }
            let road = [g("road", "pedestrian", "footway", "path"), g("house_number")].compactMap { $0 }.joined(separator: " ")
            var parts: [String] = []
            for p in [g("amenity", "building", "shop", "office"), road.isEmpty ? nil : road, g("neighbourhood", "hamlet", "quarter"),
                      g("village", "suburb"), g("city_district", "district", "subdistrict", "municipality"),
                      g("city", "town", "county", "regency"), g("state", "province"), g("postcode"), g("country")] {
                if let p, !parts.contains(p) { parts.append(p) }
            }
            text = parts.joined(separator: ", ")
        } else {
            text = o["display_name"] as? String
        }
        if let t = text { cache[key] = t }
        return text
    }

    static func coordText(_ lat: Double, _ lon: Double) -> String { String(format: "Lat %.6f  Long %.6f", lat, lon) }

    func place() async -> Place? {
        guard let l = await currentLocation() else { return nil }
        let a = await reverse(lat: l.coordinate.latitude, lon: l.coordinate.longitude)
        return Place(lat: l.coordinate.latitude, lon: l.coordinate.longitude, address: a)
    }
}

// MARK: - Penerjemah gratis

/// Penerjemah gratis: Apple Translation di perangkat (iOS 18+, lewat TranslationHost) dengan cadangan MyMemory (online).
enum Translator {
    static let auto = "auto"
    static let languages: [(String, String)] = [
        ("id", "Indonesia"), ("en", "Inggris"), ("ms", "Melayu"), ("ar", "Arab"), ("zh", "Mandarin"), ("ja", "Jepang"),
        ("ko", "Korea"), ("nl", "Belanda"), ("de", "Jerman"), ("fr", "Prancis"), ("es", "Spanyol"), ("pt", "Portugis"),
        ("it", "Italia"), ("th", "Thailand"), ("vi", "Vietnam"), ("hi", "Hindi"), ("ru", "Rusia"), ("tr", "Turki"),
    ]

    static func name(_ code: String) -> String {
        code == auto ? "Deteksi otomatis" : languages.first { $0.0 == code }?.1 ?? code
    }

    static func detect(_ text: String) -> String {
        let r = NLLanguageRecognizer()
        r.processString(String(text.prefix(1000)))
        guard let l = r.dominantLanguage?.rawValue else { return "en" }
        return String(l.prefix(2))
    }

    enum Engine: String { case apple = "Apple (di perangkat)", mymemory = "MyMemory (online)", none = "-" }

    private static var cache: [String: String] = [:]
    private static let lock = NSLock()

    static func myMemory(_ text: String, from: String, to: String) async throws -> String {
        var chunks: [String] = []
        var cur = ""
        for line in text.components(separatedBy: "\n") {
            if cur.count + line.count > 450 && !cur.isEmpty { chunks.append(cur); cur = "" }
            if line.count > 450 {
                var s = Substring(line)
                while !s.isEmpty { chunks.append(String(s.prefix(450))); s = s.dropFirst(450) }
            } else {
                cur += (cur.isEmpty ? "" : "\n") + line
            }
        }
        if !cur.isEmpty { chunks.append(cur) }
        var out: [String] = []
        for c in chunks {
            if c.trimmingCharacters(in: .whitespacesAndNewlines).isEmpty { out.append(c); continue }
            var comps = URLComponents(string: "https://api.mymemory.translated.net/get")!
            comps.queryItems = [URLQueryItem(name: "q", value: c), URLQueryItem(name: "langpair", value: "\(from)|\(to)")]
            var req = URLRequest(url: comps.url!, timeoutInterval: 15)
            req.setValue("CamScanMe/1.0 (iOS)", forHTTPHeaderField: "User-Agent")
            let (data, _) = try await URLSession.shared.data(for: req)
            guard let o = try JSONSerialization.jsonObject(with: data) as? [String: Any] else { throw ToolError("Jawaban MyMemory tidak valid") }
            let status = (o["responseStatus"] as? Int) ?? Int("\(o["responseStatus"] ?? 200)") ?? 200
            let t = ((o["responseData"] as? [String: Any])?["translatedText"] as? String) ?? ""
            if status != 200 || t.isEmpty || t.uppercased().hasPrefix("MYMEMORY WARNING") || t.uppercased().hasPrefix("QUERY LENGTH") {
                throw ToolError("MyMemory: \(o["responseDetails"] as? String ?? t)")
            }
            out.append(decodeEntities(t))
        }
        return out.joined(separator: "\n")
    }

    private static func decodeEntities(_ s: String) -> String {
        var r = s
        for (a, b) in [("&amp;", "&"), ("&lt;", "<"), ("&gt;", ">"), ("&quot;", "\""), ("&#39;", "'"), ("&#039;", "'")] {
            r = r.replacingOccurrences(of: a, with: b)
        }
        return r
    }

    /// Terjemahkan: Apple Translation (bila tersedia) -> MyMemory.
    @MainActor
    static func translate(_ text: String, from: String, to: String) async throws -> (String, Engine) {
        if text.trimmingCharacters(in: .whitespacesAndNewlines).isEmpty { return (text, .none) }
        let src = from == auto ? detect(text) : from
        if src == to { return (text, .none) }
        let key = "\(src)>\(to):\(text)"
        lock.lock(); let cached = cache[key]; lock.unlock()
        if let cached { return (cached, .apple) }
        var errors: [String] = []
        // 1) Apple di perangkat (paket bahasa sudah terpasang)  2) MyMemory online  3) Apple + unduh paket bahasa
        if let r = await TranslationHost.shared.translate(text, from: src, to: to) {
            lock.lock(); cache[key] = r; lock.unlock()
            return (r, .apple)
        }
        do {
            let r = try await myMemory(text, from: src, to: to)
            lock.lock(); cache[key] = r; lock.unlock()
            return (r, .mymemory)
        } catch { errors.append(error.localizedDescription) }
        if let r = await TranslationHost.shared.translate(text, from: src, to: to, allowDownload: true) {
            lock.lock(); cache[key] = r; lock.unlock()
            return (r, .apple)
        } else { errors.append("Paket bahasa Apple belum diunduh") }
        throw ToolError(errors.joined(separator: "; "))
    }
}
