import SwiftUI

/// Layar sementara (tahap berikutnya).
struct ComingSoon: View {
    let title: String
    var body: some View {
        VStack(spacing: 0) {
            SimpleTopBar(title: title)
            Spacer()
            Text("Segera hadir").foregroundColor(.textSub)
            Spacer()
        }
        .background(Color.appBg.ignoresSafeArea())
        .toolbar(.hidden, for: .navigationBar)
    }
}

struct PageEditView: View { let docId: String; let startIndex: Int; var body: some View { ComingSoon(title: "Edit") } }
struct EditorView: View { let docId: String; let index: Int; let startTool: String?; var body: some View { ComingSoon(title: "Editor") } }
struct OCRView: View { let docId: String; let mode: OCRMode; var body: some View { ComingSoon(title: "Teks") } }
struct ReorderView: View { let docId: String; var body: some View { ComingSoon(title: "Urutkan Ulang") } }
struct CollageView: View { let docId: String; var body: some View { ComingSoon(title: "Gabungkan Gambar") } }
struct IDCardView: View { var body: some View { ComingSoon(title: "Kartu ID") } }
struct CameraScreen: View { let initialMode: CamMode; var body: some View { ComingSoon(title: initialMode.label) } }
struct CountView: View { let url: URL; var body: some View { ComingSoon(title: "CountCam") } }
struct IDPhotoSheet: View { let source: UIImage; var body: some View { ComingSoon(title: "Pas Foto") } }
