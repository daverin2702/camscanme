import SwiftUI

extension Color {
    init(hex: UInt32, opacity: Double = 1) {
        self.init(.sRGB,
                  red: Double((hex >> 16) & 0xff) / 255,
                  green: Double((hex >> 8) & 0xff) / 255,
                  blue: Double(hex & 0xff) / 255,
                  opacity: opacity)
    }
    static let brand = Color(hex: 0x2BB89A)
    static let brandLight = Color(hex: 0x1F4A42)
    static let appBg = Color(hex: 0x2B2C31)
    static let header = Color(hex: 0x222327)
    static let card = Color(hex: 0x35363C)
    static let field = Color(hex: 0x1C1D20)
    static let textMain = Color(hex: 0xEDEEF0)
    static let textSub = Color(hex: 0x9A9DA5)
    static let line = Color(hex: 0x3C3D43)
    static let toolBlue = Color(hex: 0x5B8DEF)
    static let toolTeal = Color(hex: 0x3CC4A4)
    static let toolOrange = Color(hex: 0xF0703C)
    static let toolRed = Color(hex: 0xE8553F)
    static let toolGreen = Color(hex: 0x4CAF50)
    static let toolSky = Color(hex: 0x41A8E0)
}

extension UIColor {
    static let brandUI = UIColor(red: 43 / 255, green: 184 / 255, blue: 154 / 255, alpha: 1)
}

/// Ikon bulat bergaya kartu alat.
struct ToolCircle: View {
    let symbol: String
    let tint: Color
    var size: CGFloat = 58
    var letter: String? = nil

    var body: some View {
        ZStack {
            Circle().fill(tint.opacity(0.16))
            if let letter {
                RoundedRectangle(cornerRadius: 5)
                    .fill(tint)
                    .frame(width: size * 0.48, height: size * 0.48)
                    .overlay(Text(letter).font(.system(size: size * 0.24, weight: .black)).foregroundColor(.white))
            } else {
                Image(systemName: symbol)
                    .font(.system(size: size * 0.4, weight: .medium))
                    .foregroundColor(tint)
            }
        }
        .frame(width: size, height: size)
    }
}

struct ToolCell: View {
    let tool: ToolID
    var label: String? = nil
    let action: () -> Void

    var body: some View {
        Button(action: action) {
            VStack(spacing: 8) {
                ToolCircle(symbol: tool.symbol, tint: tool.tint, letter: tool.letter)
                Text(label ?? tool.label)
                    .font(.system(size: 13))
                    .foregroundColor(.textMain)
                    .multilineTextAlignment(.center)
                    .lineLimit(2)
                    .fixedSize(horizontal: false, vertical: true)
            }
            .frame(maxWidth: .infinity)
            .padding(.vertical, 6)
        }
        .buttonStyle(.plain)
        .accessibilityIdentifier("tool_\(tool.rawValue)")
    }
}

struct ToolGrid: View {
    let tools: [ToolID]
    var labelOf: (ToolID) -> String = { $0.label }
    let run: (ToolID) -> Void

    var body: some View {
        LazyVGrid(columns: Array(repeating: GridItem(.flexible(), spacing: 4), count: 4), spacing: 10) {
            ForEach(tools) { t in
                ToolCell(tool: t, label: labelOf(t)) { run(t) }
            }
        }
        .padding(.horizontal, 8)
    }
}

func formatDate(_ ms: Double) -> String {
    let f = DateFormatter()
    f.locale = Locale(identifier: "id_ID")
    f.dateFormat = "dd/MM/yyyy HH:mm"
    return f.string(from: Date(timeIntervalSince1970: ms / 1000))
}

func formatSize(_ b: Int64) -> String {
    if b >= 1024 * 1024 { return String(format: "%.1f MB", Double(b) / 1024 / 1024) }
    if b >= 1024 { return "\(b / 1024) KB" }
    return "\(b) B"
}
