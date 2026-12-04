import Foundation

/// Pemecah soal offline: hitungan (+ - × ÷ ^ √ %, sin/cos/tan derajat, log, ln, π) dan persamaan x.
enum Solver {
    struct Result: Identifiable { let id = UUID(); let input: String; let answer: String; let steps: String }

    static func solveAll(_ text: String) -> [Result] {
        text.components(separatedBy: "\n").map { $0.trimmingCharacters(in: .whitespaces) }
            .filter { $0.rangeOfCharacter(from: .decimalDigits) != nil }
            .compactMap { solve($0) }
    }

    static func fmt(_ v: Double) -> String {
        if v.isInfinite { return "∞" }
        let r = (v * 1e9).rounded() / 1e9
        if r == r.rounded() && abs(r) < 1e15 { return String(format: "%.0f", r) }
        var s = String(format: "%.6f", r)
        while s.hasSuffix("0") { s.removeLast() }
        if s.hasSuffix(".") { s.removeLast() }
        return s
    }

    static func normalize(_ raw: String, equation: Bool) -> String {
        var s = raw.trimmingCharacters(in: .whitespaces)
        if let r = s.range(of: "^(\\d+[.)]|[a-zA-Z][.)])\\s+", options: .regularExpression) { s.removeSubrange(r) }
        let map: [(String, String)] = [("×", "*"), ("·", "*"), ("÷", "/"), (":", "/"), ("−", "-"), ("–", "-"), ("—", "-"),
                                       ("π", "pi"), ("√", "sqrt"), ("²", "^2"), ("³", "^3"), (",", ".")]
        for (a, b) in map { s = s.replacingOccurrences(of: a, with: b) }
        if !equation {
            s = s.replacingOccurrences(of: "(?<=[\\d)])\\s*[xX]\\s*(?=[\\d(])", with: "*", options: .regularExpression)
        }
        s = s.replacingOccurrences(of: "X", with: "x")
        while let last = s.last, "=? ".contains(last) { s.removeLast() }
        return s
    }

    static func solve(_ line: String) -> Result? {
        let eqCount = line.filter { $0 == "=" }.count
        let hasEq = eqCount == 1 && !line.trimmingCharacters(in: .whitespaces).hasSuffix("=") && line.lowercased().contains("x")
        let s = normalize(line, equation: hasEq)
        do {
            if hasEq {
                let parts = s.components(separatedBy: "=")
                let pl = Parser(parts[0]), pr = Parser(parts[1])
                let f: (Double) throws -> Double = { x in
                    let a = try pl.eval(x)
                    let b = try pr.eval(x)
                    return a - b
                }
                return try equation(line, f)
            } else {
                let expr = s.components(separatedBy: "=")[0]
                let v = try Parser(expr).eval(0)
                if v.isNaN { return nil }
                return Result(input: line, answer: fmt(v), steps: "\(expr) = \(fmt(v))")
            }
        } catch { return nil }
    }

    private static func equation(_ line: String, _ f: (Double) throws -> Double) throws -> Result {
        let f0 = try f(0), f1 = try f(1), f2 = try f(2), f3 = try f(3)
        let d2 = f2 - 2 * f1 + f0
        let d3 = f3 - 3 * f2 + 3 * f1 - f0
        if abs(d2) < 1e-9 && abs(f1 - f0) > 1e-12 {
            let a = f1 - f0, x = -f0 / a
            return Result(input: line, answer: "x = \(fmt(x))", steps: "Persamaan linear: \(fmt(a))x + (\(fmt(f0))) = 0\nx = \(fmt(-f0)) / \(fmt(a)) = \(fmt(x))")
        }
        if abs(d3) < 1e-7 && abs(d2) > 1e-12 {
            let a = d2 / 2, b = f1 - f0 - a, c = f0
            let disc = b * b - 4 * a * c
            let steps = "Persamaan kuadrat: \(fmt(a))x² + (\(fmt(b)))x + (\(fmt(c))) = 0\nD = b² − 4ac = \(fmt(disc))"
            if disc < 0 {
                return Result(input: line, answer: "x = \(fmt(-b / (2 * a))) ± \(fmt(abs(sqrt(-disc) / (2 * a))))i", steps: steps + "\nD < 0, akar kompleks")
            }
            let x1 = (-b + sqrt(disc)) / (2 * a), x2 = (-b - sqrt(disc)) / (2 * a)
            let ans = abs(x1 - x2) < 1e-12 ? "x = \(fmt(x1))" : "x₁ = \(fmt(x1)), x₂ = \(fmt(x2))"
            return Result(input: line, answer: ans, steps: steps + "\nx = (−b ± √D) / 2a")
        }
        var roots: [Double] = []
        for seed in [-100.0, -10, -1, 0.5, 1, 10, 100] {
            var x = seed
            for _ in 0..<80 {
                let y = try f(x)
                let h = 1e-6 * max(1, abs(x))
                let fp = try f(x + h)
                let fm = try f(x - h)
                let d = (fp - fm) / (2 * h)
                if d == 0 || d.isNaN { break }
                x -= y / d
            }
            let fx = try f(x)
            if !x.isNaN, abs(fx) < 1e-7, !roots.contains(where: { abs($0 - x) < 1e-6 }) { roots.append(x) }
        }
        if roots.isEmpty { return Result(input: line, answer: "Tidak ditemukan solusi", steps: "Periksa kembali soal hasil scan") }
        return Result(input: line, answer: roots.sorted().map { "x = \(fmt($0))" }.joined(separator: ", "), steps: "Diselesaikan secara numerik (metode Newton)")
    }

    struct ParseError: Error {}

    /// Parser rekursif; mendukung perkalian implisit (2x, 3(4), 2pi).
    final class Parser {
        private let s: [Character]
        private var pos = 0
        private var x = 0.0
        init(_ src: String) { s = Array(src.replacingOccurrences(of: " ", with: "").lowercased()) }

        func eval(_ xv: Double) throws -> Double {
            x = xv; pos = 0
            let v = try expr()
            if pos < s.count { throw ParseError() }
            return v
        }

        private var peek: Character { pos < s.count ? s[pos] : "\0" }

        private func expr() throws -> Double {
            var v = try term()
            while true {
                if peek == "+" { pos += 1; let t = try term(); v += t }
                else if peek == "-" { pos += 1; let t = try term(); v -= t }
                else { return v }
            }
        }

        private func term() throws -> Double {
            var v = try factor()
            while true {
                let c = peek
                if c == "*" { pos += 1; let t = try factor(); v *= t }
                else if c == "/" { pos += 1; let t = try factor(); v /= t }
                else if c == "(" || c.isLetter || c.isNumber || c == "." { let t = try factor(); v *= t }
                else { return v }
            }
        }

        private func factor() throws -> Double {
            if peek == "-" { pos += 1; let v = try factor(); return -v }
            if peek == "+" { pos += 1; return try factor() }
            var b = try unary()
            if peek == "%" { pos += 1; b /= 100 }
            if peek == "^" { pos += 1; let e = try factor(); return pow(b, e) }
            return b
        }

        private func unary() throws -> Double {
            let c = peek
            if c == "(" || c == "[" {
                pos += 1
                let v = try expr()
                if peek == ")" || peek == "]" { pos += 1 }
                return v
            }
            if c.isNumber || c == "." {
                let start = pos
                while peek.isNumber || peek == "." { pos += 1 }
                guard let v = Double(String(s[start..<pos])) else { throw ParseError() }
                return v
            }
            if c.isLetter {
                let start = pos
                while peek.isLetter { pos += 1 }
                let name = String(s[start..<pos])
                switch name {
                case "x": return x
                case "pi": return .pi
                case "e": return M_E
                default:
                    let a = try unary()
                    switch name {
                    case "sqrt", "akar": return sqrt(a)
                    case "sin": return sin(a * .pi / 180)
                    case "cos": return cos(a * .pi / 180)
                    case "tan": return tan(a * .pi / 180)
                    case "log": return log10(a)
                    case "ln": return log(a)
                    default: throw ParseError()
                    }
                }
            }
            throw ParseError()
        }
    }
}
