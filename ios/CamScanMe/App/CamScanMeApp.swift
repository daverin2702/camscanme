import SwiftUI

@main
struct CamScanMeApp: App {
    @StateObject private var store = DocStore.shared
    @StateObject private var router = Router.shared

    var body: some Scene {
        WindowGroup {
            RootView()
                .environmentObject(store)
                .environmentObject(router)
                .preferredColorScheme(.dark)
                .tint(.brand)
                .onOpenURL { url in router.importOpened(url) }
                .onAppear { seedForUITests() }
        }
    }

    /// Untuk UI test: buat dokumen contoh agar layar dokumen bisa diuji tanpa kamera.
    private func seedForUITests() {
        guard ProcessInfo.processInfo.arguments.contains("UITEST_SEED"), store.docs.isEmpty else { return }
        let size = CGSize(width: 1240, height: 1754)
        let img = UIGraphicsImageRenderer(size: size, format: ImageUtils.format()).image { ctx in
            UIColor.white.setFill(); ctx.fill(CGRect(origin: .zero, size: size))
            let a: [NSAttributedString.Key: Any] = [.font: UIFont.systemFont(ofSize: 64, weight: .bold), .foregroundColor: UIColor.black]
            ("Good morning, where is the train station?" as NSString).draw(in: CGRect(x: 80, y: 200, width: 1080, height: 400), withAttributes: a)
            ("12 + 30 * 2" as NSString).draw(at: CGPoint(x: 80, y: 700), withAttributes: a)
        }
        _ = store.create(images: [img, img], name: "Contoh Uji")
    }
}
