import SwiftUI
import VisionKit
import PhotosUI
import UniformTypeIdentifiers

/// Pemindai dokumen bawaan iOS: deteksi tepi otomatis, koreksi perspektif, multi-halaman.
struct ScannerView: UIViewControllerRepresentable {
    let onDone: ([UIImage]) -> Void
    let onCancel: () -> Void

    func makeCoordinator() -> Coord { Coord(self) }

    func makeUIViewController(context: Context) -> VNDocumentCameraViewController {
        let vc = VNDocumentCameraViewController()
        vc.delegate = context.coordinator
        return vc
    }

    func updateUIViewController(_ vc: VNDocumentCameraViewController, context: Context) {}

    final class Coord: NSObject, VNDocumentCameraViewControllerDelegate {
        let parent: ScannerView
        init(_ p: ScannerView) { parent = p }

        func documentCameraViewController(_ controller: VNDocumentCameraViewController, didFinishWith scan: VNDocumentCameraScan) {
            var imgs: [UIImage] = []
            for i in 0..<scan.pageCount { imgs.append(scan.imageOfPage(at: i)) }
            parent.onDone(imgs)
        }

        func documentCameraViewControllerDidCancel(_ controller: VNDocumentCameraViewController) { parent.onCancel() }

        func documentCameraViewController(_ controller: VNDocumentCameraViewController, didFailWithError error: Error) {
            parent.onCancel()
        }
    }
}

/// Pilih foto dari galeri.
struct PhotoPicker: UIViewControllerRepresentable {
    let limit: Int
    let onDone: ([UIImage]) -> Void

    func makeCoordinator() -> Coord { Coord(self) }

    func makeUIViewController(context: Context) -> PHPickerViewController {
        var cfg = PHPickerConfiguration()
        cfg.filter = .images
        cfg.selectionLimit = limit
        cfg.selection = .ordered
        let vc = PHPickerViewController(configuration: cfg)
        vc.delegate = context.coordinator
        return vc
    }

    func updateUIViewController(_ vc: PHPickerViewController, context: Context) {}

    final class Coord: NSObject, PHPickerViewControllerDelegate {
        let parent: PhotoPicker
        init(_ p: PhotoPicker) { parent = p }

        func picker(_ picker: PHPickerViewController, didFinishPicking results: [PHPickerResult]) {
            if results.isEmpty { parent.onDone([]); return }
            var out = [UIImage?](repeating: nil, count: results.count)
            let lock = NSLock()
            let group = DispatchGroup()
            for (i, r) in results.enumerated() {
                group.enter()
                r.itemProvider.loadDataRepresentation(forTypeIdentifier: UTType.image.identifier) { data, _ in
                    if let data, let img = ImageUtils.load(data: data, maxSide: 2600) {
                        lock.lock(); out[i] = img; lock.unlock()
                    }
                    group.leave()
                }
            }
            group.notify(queue: .main) { self.parent.onDone(out.compactMap { $0 }) }
        }
    }
}

/// Pilih file (PDF / gambar) dari app File, iCloud, dll. File disalin ke tmp.
struct FilePicker: UIViewControllerRepresentable {
    let types: [UTType]
    var multiple = true
    let onDone: ([URL]) -> Void

    func makeCoordinator() -> Coord { Coord(self) }

    func makeUIViewController(context: Context) -> UIDocumentPickerViewController {
        let vc = UIDocumentPickerViewController(forOpeningContentTypes: types, asCopy: true)
        vc.allowsMultipleSelection = multiple
        vc.delegate = context.coordinator
        return vc
    }

    func updateUIViewController(_ vc: UIDocumentPickerViewController, context: Context) {}

    final class Coord: NSObject, UIDocumentPickerDelegate {
        let parent: FilePicker
        init(_ p: FilePicker) { parent = p }
        func documentPicker(_ controller: UIDocumentPickerViewController, didPickDocumentsAt urls: [URL]) { parent.onDone(urls) }
        func documentPickerWasCancelled(_ controller: UIDocumentPickerViewController) { parent.onDone([]) }
    }
}

/// Simpan file ke app File (Ekspor).
struct FileExporter: UIViewControllerRepresentable {
    let urls: [URL]
    let onDone: () -> Void

    func makeCoordinator() -> Coord { Coord(self) }

    func makeUIViewController(context: Context) -> UIDocumentPickerViewController {
        let vc = UIDocumentPickerViewController(forExporting: urls, asCopy: true)
        vc.delegate = context.coordinator
        return vc
    }

    func updateUIViewController(_ vc: UIDocumentPickerViewController, context: Context) {}

    final class Coord: NSObject, UIDocumentPickerDelegate {
        let parent: FileExporter
        init(_ p: FileExporter) { parent = p }
        func documentPicker(_ controller: UIDocumentPickerViewController, didPickDocumentsAt urls: [URL]) { parent.onDone() }
        func documentPickerWasCancelled(_ controller: UIDocumentPickerViewController) { parent.onDone() }
    }
}

/// Lembar Bagikan iOS.
struct ActivityView: UIViewControllerRepresentable {
    let items: [Any]
    func makeUIViewController(context: Context) -> UIActivityViewController {
        UIActivityViewController(activityItems: items, applicationActivities: nil)
    }
    func updateUIViewController(_ vc: UIActivityViewController, context: Context) {}
}

enum Haptics {
    static func tap() { UIImpactFeedbackGenerator(style: .light).impactOccurred() }
}

/// Kamera sistem (untuk satu foto: Pulihkan Foto, CountCam, dll.).
struct SystemCamera: UIViewControllerRepresentable {
    let onDone: (UIImage?) -> Void

    func makeCoordinator() -> Coord { Coord(self) }

    func makeUIViewController(context: Context) -> UIImagePickerController {
        let vc = UIImagePickerController()
        vc.sourceType = UIImagePickerController.isSourceTypeAvailable(.camera) ? .camera : .photoLibrary
        vc.delegate = context.coordinator
        return vc
    }

    func updateUIViewController(_ vc: UIImagePickerController, context: Context) {}

    final class Coord: NSObject, UIImagePickerControllerDelegate, UINavigationControllerDelegate {
        let parent: SystemCamera
        init(_ p: SystemCamera) { parent = p }
        func imagePickerController(_ picker: UIImagePickerController, didFinishPickingMediaWithInfo info: [UIImagePickerController.InfoKey: Any]) {
            parent.onDone(info[.originalImage] as? UIImage)
        }
        func imagePickerControllerDidCancel(_ picker: UIImagePickerController) { parent.onDone(nil) }
    }
}
