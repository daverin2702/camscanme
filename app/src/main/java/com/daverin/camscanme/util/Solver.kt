package com.daverin.camscanme.util

import java.util.Locale
import kotlin.math.abs
import kotlin.math.pow
import kotlin.math.sqrt

/**
 * Pemecah soal matematika offline dari hasil OCR:
 * hitungan (+ - × ÷ ^ √ %, kurung, sin/cos/tan derajat, log, ln, π) dan
 * persamaan satu variabel x (linear, kuadrat, atau numerik).
 */
object Solver {

    data class Result(val input: String, val answer: String, val steps: String)

    fun solveAll(text: String): List<Result> =
        text.lines().map { it.trim() }.filter { line -> line.any { it.isDigit() } }.mapNotNull { solve(it) }

    fun normalize(raw: String, hasEquation: Boolean): String {
        var s = raw.trim().replace(Regex("^(\\d+[.)]|[a-zA-Z][.)])\\s+"), "")
            .replace('×', '*').replace('·', '*').replace('÷', '/').replace(':', '/')
            .replace('−', '-').replace('–', '-').replace('—', '-')
            .replace("π", "pi").replace("√", "sqrt")
            .replace('²', '^')
            .replace(',', '.')
        s = s.replace(Regex("\\^(?![\\d(a-z])"), "^2")
        if (!hasEquation) s = s.replace(Regex("(?<=[\\d)])\\s*[xX]\\s*(?=[\\d(])"), "*")
        s = s.replace('X', 'x')
        s = s.trimEnd('=', '?', ' ')
        return s
    }

    fun solve(line: String): Result? {
        val eqCount = line.count { it == '=' }
        val hasEq = eqCount == 1 && !line.trim().endsWith("=") && line.contains(Regex("[xX]"))
        val s = normalize(line, hasEq)
        return try {
            if (hasEq) {
                val (l, r) = s.split('=')
                val pl = Parser(l); val pr = Parser(r)
                val f: (Double) -> Double = { x -> pl.eval(x) - pr.eval(x) }
                solveEquation(line, f)
            } else {
                val expr = s.substringBefore('=')
                val v = Parser(expr).eval(0.0)
                if (v.isNaN()) null else Result(line, fmt(v), "$expr = ${fmt(v)}")
            }
        } catch (e: Exception) {
            null
        }
    }

    private fun solveEquation(line: String, f: (Double) -> Double): Result {
        val f0 = f(0.0); val f1 = f(1.0); val f2 = f(2.0); val f3 = f(3.0)
        val d2 = f2 - 2 * f1 + f0
        val d3 = f3 - 3 * f2 + 3 * f1 - f0
        if (abs(d2) < 1e-9 && abs(f1 - f0) > 1e-12) {
            val a = f1 - f0
            val x = -f0 / a
            return Result(line, "x = ${fmt(x)}", "Persamaan linear: ${fmt(a)}x + (${fmt(f0)}) = 0\nx = ${fmt(-f0)} / ${fmt(a)} = ${fmt(x)}")
        }
        if (abs(d3) < 1e-7 && abs(d2) > 1e-12) {
            val a = d2 / 2
            val b = f1 - f0 - a
            val c = f0
            val disc = b * b - 4 * a * c
            val steps = "Persamaan kuadrat: ${fmt(a)}x² + (${fmt(b)})x + (${fmt(c)}) = 0\nD = b² − 4ac = ${fmt(disc)}"
            return if (disc < 0) {
                val re = -b / (2 * a); val im = sqrt(-disc) / (2 * a)
                Result(line, "x = ${fmt(re)} ± ${fmt(abs(im))}i", "$steps\nD < 0, akar kompleks")
            } else {
                val x1 = (-b + sqrt(disc)) / (2 * a)
                val x2 = (-b - sqrt(disc)) / (2 * a)
                val ans = if (abs(x1 - x2) < 1e-12) "x = ${fmt(x1)}" else "x₁ = ${fmt(x1)}, x₂ = ${fmt(x2)}"
                Result(line, ans, "$steps\nx = (−b ± √D) / 2a")
            }
        }
        // numerik (Newton dari beberapa titik awal)
        val roots = mutableListOf<Double>()
        for (seed in listOf(-100.0, -10.0, -1.0, 0.5, 1.0, 10.0, 100.0)) {
            var x = seed
            repeat(80) {
                val y = f(x)
                val h = 1e-6 * maxOf(1.0, abs(x))
                val d = (f(x + h) - f(x - h)) / (2 * h)
                if (d == 0.0 || d.isNaN()) return@repeat
                x -= y / d
            }
            if (!x.isNaN() && abs(f(x)) < 1e-7 && roots.none { abs(it - x) < 1e-6 }) roots += x
        }
        return if (roots.isEmpty()) Result(line, "Tidak ditemukan solusi", "Coba periksa kembali soal hasil scan")
        else Result(line, roots.sorted().joinToString(", ") { "x = ${fmt(it)}" }, "Diselesaikan secara numerik (metode Newton)")
    }

    fun fmt(v: Double): String {
        if (v.isInfinite()) return "∞"
        val r = Math.round(v * 1e9) / 1e9
        return if (r == Math.rint(r) && abs(r) < 1e15) String.format(Locale.US, "%d", r.toLong())
        else String.format(Locale.US, "%.6f", r).trimEnd('0').trimEnd('.')
    }

    /** Parser rekursif sederhana; mendukung perkalian implisit (2x, 3(4), 2pi). */
    private class Parser(val src: String) {
        private var pos = 0
        private var x = 0.0
        private val s = src.replace(" ", "").lowercase(Locale.ROOT)

        fun eval(xv: Double): Double {
            x = xv; pos = 0
            val v = expr()
            if (pos < s.length) throw IllegalArgumentException("Karakter tak dikenal: ${s[pos]}")
            return v
        }

        private fun peek() = if (pos < s.length) s[pos] else '\u0000'

        private fun expr(): Double {
            var v = term()
            while (true) {
                v = when (peek()) {
                    '+' -> { pos++; v + term() }
                    '-' -> { pos++; v - term() }
                    else -> return v
                }
            }
        }

        private fun term(): Double {
            var v = factor()
            while (true) {
                val c = peek()
                v = when {
                    c == '*' -> { pos++; v * factor() }
                    c == '/' -> { pos++; v / factor() }
                    c == '(' || c.isLetter() || c.isDigit() || c == '.' -> v * factor() // implisit
                    else -> return v
                }
            }
        }

        private fun factor(): Double {
            if (peek() == '-') { pos++; return -factor() }
            if (peek() == '+') { pos++; return factor() }
            var b = unary()
            if (peek() == '%') { pos++; b /= 100.0 }
            if (peek() == '^') { pos++; return b.pow(factor()) }
            return b
        }

        private fun unary(): Double {
            val c = peek()
            if (c == '(' || c == '[') {
                pos++
                val v = expr()
                if (peek() == ')' || peek() == ']') pos++
                return v
            }
            if (c.isDigit() || c == '.') {
                val start = pos
                while (peek().isDigit() || peek() == '.') pos++
                return s.substring(start, pos).toDouble()
            }
            if (c.isLetter()) {
                val start = pos
                while (peek().isLetter()) pos++
                val name = s.substring(start, pos)
                return when (name) {
                    "x" -> x
                    "pi" -> Math.PI
                    "e" -> Math.E
                    else -> {
                        val arg = unary()
                        when (name) {
                            "sqrt", "akar" -> sqrt(arg)
                            "sin" -> kotlin.math.sin(Math.toRadians(arg))
                            "cos" -> kotlin.math.cos(Math.toRadians(arg))
                            "tan" -> kotlin.math.tan(Math.toRadians(arg))
                            "log" -> kotlin.math.log10(arg)
                            "ln" -> kotlin.math.ln(arg)
                            else -> throw IllegalArgumentException("Fungsi tak dikenal: $name")
                        }
                    }
                }
            }
            throw IllegalArgumentException("Ekspresi tidak valid")
        }
    }
}
