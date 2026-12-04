import SwiftUI

struct SimpleTopBar<Trailing: View>: View {
    let title: String
    var onBack: (() -> Void)? = nil
    @ViewBuilder var trailing: () -> Trailing
    @EnvironmentObject var router: Router

    var body: some View {
        HStack(spacing: 6) {
            Button { if let onBack { onBack() } else { router.pop() } } label: {
                Image(systemName: "chevron.left").font(.system(size: 20)).padding(8)
            }
            .accessibilityIdentifier("back")
            Text(title).font(.system(size: 19, weight: .semibold)).lineLimit(1)
            Spacer()
            trailing()
        }
        .foregroundColor(.textMain)
        .padding(.horizontal, 8).padding(.vertical, 6)
        .background(Color.header)
    }
}

extension SimpleTopBar where Trailing == EmptyView {
    init(title: String, onBack: (() -> Void)? = nil) {
        self.title = title
        self.onBack = onBack
        self.trailing = { EmptyView() }
    }
}

struct PrimaryButton: View {
    let title: String
    var enabled = true
    let action: () -> Void
    var body: some View {
        Button(action: action) {
            Text(title).font(.system(size: 17, weight: .semibold)).foregroundColor(.white)
                .frame(maxWidth: .infinity).frame(height: 50)
                .background(RoundedRectangle(cornerRadius: 10).fill(enabled ? Color.brand : Color.card))
        }
        .disabled(!enabled)
    }
}

struct PdfToolsView: View {
    @EnvironmentObject var router: Router
    private let tools: [ToolID] = [.sign, .watermark, .compress, .merge, .split, .reorder, .lock]
    private let convert: [ToolID] = [.toWord, .toExcel, .toPPT, .pdfToImg, .pdfToLong, .print]

    var body: some View {
        VStack(spacing: 0) {
            SimpleTopBar(title: "Alat PDF")
            ScrollView {
                VStack(alignment: .leading, spacing: 0) {
                    Text("Edit").font(.system(size: 22)).foregroundColor(.textMain).padding(.leading, 20).padding(.top, 22).padding(.bottom, 12)
                    ToolGrid(tools: tools, labelOf: { t in t == .compress ? "Kompres PDF" : t == .lock ? "Proteksi PDF" : t.label }) { router.run($0) }
                    Text("Ubah dari PDF").font(.system(size: 22)).foregroundColor(.textMain).padding(.leading, 20).padding(.top, 22).padding(.bottom, 12)
                    ToolGrid(tools: convert) { router.run($0) }
                    Button { router.run(.importFile) } label: {
                        HStack(spacing: 12) {
                            Image(systemName: "info").font(.system(size: 14, weight: .bold)).foregroundColor(.white)
                                .frame(width: 28, height: 28).background(Circle().fill(Color.brand))
                            Text("Kelola dokumen dari aplikasi lain dengan mudah.").font(.system(size: 16)).foregroundColor(.textMain)
                                .multilineTextAlignment(.leading)
                            Spacer()
                            Image(systemName: "chevron.right").foregroundColor(.brand)
                        }
                        .padding(18)
                        .background(RoundedRectangle(cornerRadius: 14).fill(Color.header))
                    }
                    .padding(16)
                }
            }
        }
        .background(Color.appBg.ignoresSafeArea())
        .toolbar(.hidden, for: .navigationBar)
    }
}
