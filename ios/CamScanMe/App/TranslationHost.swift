import SwiftUI
#if canImport(Translation)
import Translation
#endif

/// Jembatan ke Apple Translation (iOS 18+). TranslationSession hanya bisa dibuat lewat
/// modifier SwiftUI `.translationTask`, jadi view tak terlihat ini dipasang di RootView.
@MainActor
final class TranslationHost: ObservableObject {
    static let shared = TranslationHost()

    struct Job { let text: String; let from: String; let to: String; let cont: CheckedContinuation<String?, Never> }

    @Published var trigger = UUID()
    private(set) var job: Job?
    private var hostAttached = false

    func attach() { hostAttached = true }

    /// allowDownload=false: hanya dipakai bila paket bahasa sudah terpasang (tanpa dialog unduh).
    func translate(_ text: String, from: String, to: String, allowDownload: Bool = false) async -> String? {
        guard #available(iOS 18.0, *), hostAttached else { return nil }
        #if canImport(Translation)
        let st = await LanguageAvailability().status(from: Locale.Language(identifier: from), to: Locale.Language(identifier: to))
        if st == .unsupported { return nil }
        if st != .installed && !allowDownload { return nil }
        #else
        return nil
        #endif
        while job != nil { try? await Task.sleep(nanoseconds: 100_000_000) }
        return await withCheckedContinuation { (c: CheckedContinuation<String?, Never>) in
            job = Job(text: text, from: from, to: to, cont: c)
            trigger = UUID()
            let mine = trigger
            Task { @MainActor in
                try? await Task.sleep(nanoseconds: allowDownload ? 120_000_000_000 : 20_000_000_000)
                if self.trigger == mine, self.job != nil { self.complete(nil) }
            }
        }
    }

    func complete(_ r: String?) {
        let j = job
        job = nil
        j?.cont.resume(returning: r)
    }
}

struct TranslationHostView: View {
    @ObservedObject var host = TranslationHost.shared

    var body: some View {
        Group {
            if #available(iOS 18.0, *) {
                #if canImport(Translation)
                Inner(host: host)
                #else
                Color.clear
                #endif
            } else {
                Color.clear
            }
        }
        .frame(width: 0, height: 0)
        .onAppear { host.attach() }
    }
}

#if canImport(Translation)
@available(iOS 18.0, *)
private struct Inner: View {
    @ObservedObject var host: TranslationHost
    @State private var config: TranslationSession.Configuration?

    var body: some View {
        Color.clear
            .onChange(of: host.trigger) { _ in
                guard let j = host.job else { return }
                let src = Locale.Language(identifier: j.from)
                let dst = Locale.Language(identifier: j.to)
                if config?.source == src && config?.target == dst {
                    config?.invalidate()
                } else {
                    config = TranslationSession.Configuration(source: src, target: dst)
                }
            }
            .translationTask(config) { session in
                let h = host
                guard let text = await h.job?.text else { return }
                do {
                    let r = try await session.translate(text)
                    await h.complete(r.targetText)
                } catch {
                    await h.complete(nil)
                }
            }
    }
}
#endif
