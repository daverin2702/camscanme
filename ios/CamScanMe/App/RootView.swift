import SwiftUI

struct RootView: View {
    @EnvironmentObject var router: Router
    @EnvironmentObject var store: DocStore
    @State private var alertText = ""

    var body: some View {
        NavigationStack(path: $router.path) {
            MainTabs()
                .toolbar(.hidden, for: .navigationBar)
                .navigationDestination(for: Route.self) { r in destination(r) }
        }
        .background(TranslationHostView())
        .overlay { if let b = router.busy { BusyOverlay(message: b) } }
        .overlay(alignment: .bottom) {
            if let t = router.toast {
                Text(t)
                    .font(.system(size: 14))
                    .foregroundColor(.white)
                    .padding(.horizontal, 16).padding(.vertical, 10)
                    .background(Capsule().fill(Color.black.opacity(0.85)))
                    .padding(.bottom, 90)
                    .transition(.opacity)
                    .accessibilityIdentifier("toast")
            }
        }
        .fullScreenCover(item: $router.scanner) { item in
            ScannerView(onDone: { imgs in
                router.scanner = nil
                item.done(Array(imgs.prefix(item.limit)))
            }, onCancel: { router.scanner = nil })
            .ignoresSafeArea()
        }
        .sheet(item: $router.sheet) { item in sheetView(item.kind) }
        .alert(router.alert?.title ?? "", isPresented: Binding(
            get: { router.alert != nil },
            set: { if !$0 { router.alert = nil } }
        ), presenting: router.alert) { a in
            if a.field != nil {
                if a.secure { SecureField(a.placeholder, text: $alertText) }
                else { TextField(a.placeholder, text: $alertText) }
            }
            Button(a.confirm, role: a.destructive ? .destructive : nil) {
                let t = alertText
                Task { @MainActor in
                    try? await Task.sleep(nanoseconds: 350_000_000)
                    a.action(t)
                }
            }
            Button("Batal", role: .cancel) {}
        } message: { a in
            if !a.message.isEmpty { Text(a.message) }
        }
        .onChange(of: router.alert?.id) { _ in alertText = router.alert?.field ?? "" }
        .confirmationDialog(router.choice?.title ?? "", isPresented: Binding(
            get: { router.choice != nil },
            set: { if !$0 { router.choice = nil } }
        ), titleVisibility: .visible, presenting: router.choice) { c in
            ForEach(Array(c.options.enumerated()), id: \.offset) { _, o in
                Button(o.0) {
                    Task { @MainActor in
                        try? await Task.sleep(nanoseconds: 350_000_000)
                        o.1()
                    }
                }
            }
            Button("Batal", role: .cancel) {}
        }
    }

    @ViewBuilder
    private func destination(_ r: Route) -> some View {
        switch r {
        case .doc(let id, let select): DocumentView(docId: id, initialSelect: select)
        case .pageEdit(let id, let i): PageEditView(docId: id, startIndex: i)
        case .editor(let id, let i, let tool): EditorView(docId: id, index: i, startTool: tool)
        case .ocr(let id, let mode): OCRView(docId: id, mode: mode)
        case .pdfTools: PdfToolsView()
        case .reorder(let id): ReorderView(docId: id)
        case .collage(let id): CollageView(docId: id)
        case .idCard: IDCardView()
        case .camera(let m): CameraScreen(initialMode: m)
        case .count(let u): CountView(url: u)
        }
    }

    @ViewBuilder
    private func sheetView(_ k: SheetKind) -> some View {
        switch k {
        case .photos(let limit, let done):
            PhotoPicker(limit: limit) { imgs in
                router.sheet = nil
                if !imgs.isEmpty { done(imgs) }
            }.ignoresSafeArea()
        case .files(let types, let done):
            FilePicker(types: types) { urls in
                router.sheet = nil
                if !urls.isEmpty { done(urls) }
            }.ignoresSafeArea()
        case .systemCamera(let done):
            SystemCamera { img in
                router.sheet = nil
                if let img { done(img) }
            }.ignoresSafeArea()
        case .share(let items):
            ActivityView(items: items).presentationDetents([.medium, .large])
        case .exportFiles(let urls):
            FileExporter(urls: urls) { router.sheet = nil }.ignoresSafeArea()
        case .docPicker(let tool):
            DocPickerSheet(tool: tool)
        case .exportResult(let url):
            ExportResultSheet(url: url).presentationDetents([.height(330)])
        case .pdfOptions(let title, _, let q, let done):
            PdfOptionsSheet(title: title, initialQuality: q, done: done)
        case .idPhoto(let img):
            IDPhotoSheet(source: img)
        case .tags(let initial, let done):
            TagSheet(initial: initial, done: done)
        case .folderPicker(let done):
            FolderPickerSheet(done: done)
        case .signaturePad(let done):
            SignaturePadSheet(done: done)
        }
    }
}

struct BusyOverlay: View {
    let message: String
    var body: some View {
        ZStack {
            Color.black.opacity(0.45).ignoresSafeArea()
            HStack(spacing: 16) {
                ProgressView().tint(.brand)
                Text(message).foregroundColor(.textMain)
            }
            .padding(24)
            .background(RoundedRectangle(cornerRadius: 16).fill(Color.card))
            .padding(30)
        }
    }
}
