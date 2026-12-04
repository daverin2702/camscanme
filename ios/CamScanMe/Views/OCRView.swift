import SwiftUI

/// Ekstrak Teks / Penerjemahan foto / Rumus untuk sebuah dokumen.
struct OCRView: View {
    let docId: String
    let mode: OCRMode
    @EnvironmentObject var router: Router
    @EnvironmentObject var store: DocStore
    @State private var text = ""
    @State private var loading = true
    @State private var translated = ""
    @State private var engine = ""
    @State private var src = Translator.auto
    @State private var dst = "id"
    @State private var solved: [Solver.Result] = []
    @State private var translating = false

    private var title: String {
        switch mode { case .text: return "Ekstrak Teks"; case .translate: return "Penerjemahan foto"; case .solve: return "Rumus" }
    }

    var body: some View {
        VStack(spacing: 0) {
            SimpleTopBar(title: title) {
                if mode == .text {
                    Button { router.push(.ocr(docId, .translate)) } label: { Image(systemName: "character.bubble").padding(6) }
                        .accessibilityIdentifier("to_translate")
                }
            }
            if loading {
                Spacer()
                ProgressView("Mengenali teks…").tint(.brand).foregroundColor(.textMain)
                Spacer()
            } else {
                ScrollView {
                    VStack(alignment: .leading, spacing: 12) {
                        switch mode {
                        case .translate: translateBody
                        case .solve: solveBody
                        case .text:
                            Text("Teks dapat diedit").font(.system(size: 13)).foregroundColor(.textSub)
                            editor($text, minHeight: 420).accessibilityIdentifier("ocr_text")
                        }
                    }
                    .padding(16)
                }
                actions
            }
        }
        .background(Color.appBg.ignoresSafeArea())
        .toolbar(.hidden, for: .navigationBar)
        .task { await recognize() }
    }

    private func editor(_ b: Binding<String>, minHeight: CGFloat) -> some View {
        TextEditor(text: b)
            .scrollContentBackground(.hidden)
            .foregroundColor(.textMain)
            .font(.system(size: 16))
            .padding(8)
            .frame(minHeight: minHeight)
            .background(RoundedRectangle(cornerRadius: 10).fill(Color.field))
    }

    private func langMenu(_ sel: Binding<String>, allowAuto: Bool) -> some View {
        Menu {
            if allowAuto { Button("Deteksi otomatis") { sel.wrappedValue = Translator.auto } }
            ForEach(Translator.languages, id: \.0) { l in Button(l.1) { sel.wrappedValue = l.0 } }
        } label: {
            Text(Translator.name(sel.wrappedValue)).foregroundColor(.textMain)
                .padding(.horizontal, 12).padding(.vertical, 8)
                .overlay(RoundedRectangle(cornerRadius: 8).stroke(Color.textSub))
        }
    }

    @ViewBuilder private var translateBody: some View {
        HStack {
            langMenu($src, allowAuto: true)
            Button { if src != Translator.auto { let s = src; src = dst; dst = s } } label: { Image(systemName: "arrow.left.arrow.right") }
            langMenu($dst, allowAuto: false)
            Spacer()
            Button { Task { await translate() } } label: {
                if translating { ProgressView().tint(.white) } else { Text("Terjemahkan") }
            }
            .buttonStyle(.borderedProminent)
            .accessibilityIdentifier("do_translate")
        }
        Text("Teks asli").font(.system(size: 13)).foregroundColor(.textSub)
        editor($text, minHeight: 160)
        Text("Terjemahan").font(.system(size: 13)).foregroundColor(.textSub)
        editor($translated, minHeight: 200).accessibilityIdentifier("translated")
        if !engine.isEmpty { Text(engine).font(.system(size: 12)).foregroundColor(.textSub) }
    }

    @ViewBuilder private var solveBody: some View {
        Text("Soal (perbaiki jika ada salah baca)").font(.system(size: 13)).foregroundColor(.textSub)
        editor($text, minHeight: 120)
        PrimaryButton(title: "Hitung") { solved = Solver.solveAll(text) }
        if solved.isEmpty && !text.isEmpty {
            Text("Belum ada soal yang bisa dihitung. Tulis seperti: 12 + 30 × 2 atau 2x + 3 = 7").font(.system(size: 13)).foregroundColor(.textSub)
        }
        ForEach(solved) { r in
            VStack(alignment: .leading, spacing: 6) {
                Text(r.input).font(.system(size: 15)).foregroundColor(.textSub)
                Text(r.answer).font(.system(size: 22, weight: .bold)).foregroundColor(.brand)
                Text(r.steps).font(.system(size: 14)).foregroundColor(.textMain)
            }
            .frame(maxWidth: .infinity, alignment: .leading)
            .padding(14)
            .background(RoundedRectangle(cornerRadius: 10).fill(Color.card))
        }
    }

    private var output: String {
        if mode == .translate && !translated.isEmpty { return translated }
        if mode == .solve && !solved.isEmpty { return solved.map { "\($0.input)  →  \($0.answer)" }.joined(separator: "\n") }
        return text
    }

    private var actions: some View {
        HStack(spacing: 10) {
            Button { UIPasteboard.general.string = output; router.say("Disalin") } label: { Label("Salin", systemImage: "doc.on.doc") }
                .buttonStyle(.bordered)
            Button {
                let u = Exports.url((store.get(docId)?.name ?? "teks") + "_teks", "txt")
                try? output.write(to: u, atomically: true, encoding: .utf8)
                router.show(.exportResult(u))
            } label: { Label("TXT", systemImage: "doc.text") }
                .buttonStyle(.bordered)
            Button {
                let u = Exports.url((store.get(docId)?.name ?? "teks"), "docx")
                try? Office.docx(pages: [output]).write(to: u)
                router.show(.exportResult(u))
            } label: { Label("Word", systemImage: "w.square") }
                .buttonStyle(.bordered)
            Button { router.show(.share([output])) } label: { Label("Bagikan", systemImage: "square.and.arrow.up") }
                .buttonStyle(.borderedProminent)
        }
        .tint(.brand)
        .font(.system(size: 14))
        .padding(12)
        .background(Color.header.ignoresSafeArea(edges: .bottom))
    }

    private func recognize() async {
        guard loading, let d = store.get(docId) else { return }
        let urls = d.pages.map { store.pageURL(docId, $0) }
        let cached = try? String(contentsOf: store.ocrURL(docId), encoding: .utf8)
        if let cached, !cached.isEmpty { text = cached } else {
            text = await Task.detached(priority: .userInitiated) {
                urls.compactMap { ImageUtils.load($0, maxSide: 2600).map { VisionTools.recognize($0) } }.joined(separator: "\n\n")
            }.value
            try? text.write(to: store.ocrURL(docId), atomically: true, encoding: .utf8)
        }
        loading = false
        if text.isEmpty { router.say("Tidak ada teks yang terbaca") }
        switch mode {
        case .translate: await translate()
        case .solve: solved = Solver.solveAll(text)
        case .text: break
        }
    }

    private func translate() async {
        guard !text.isEmpty else { return }
        translating = true
        engine = "Menerjemahkan…"
        do {
            let (r, e) = try await Translator.translate(text, from: src, to: dst)
            translated = r
            engine = e == .none ? "Bahasa sumber sama dengan tujuan" : "Mesin: \(e.rawValue)"
        } catch {
            engine = "Gagal menerjemahkan: \(error.localizedDescription). Periksa koneksi internet."
        }
        translating = false
    }
}
