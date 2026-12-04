package com.daverin.camscanme.util

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Matrix
import android.graphics.Paint
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.roundToInt

/**
 * Deteksi tepi dokumen sederhana (kertas terang di atas latar lebih gelap) dan
 * koreksi perspektif 4 titik. Titik dalam koordinat ternormalisasi 0..1:
 * [kiriAtasX, kiriAtasY, kananAtasX, kananAtasY, kananBawahX, kananBawahY, kiriBawahX, kiriBawahY].
 */
object EdgeDetect {

    val FULL = floatArrayOf(0.03f, 0.03f, 0.97f, 0.03f, 0.97f, 0.97f, 0.03f, 0.97f)

    fun detect(src: Bitmap): FloatArray? {
        val scale = 320f / max(src.width, src.height)
        val w = max(8, (src.width * scale).roundToInt())
        val h = max(8, (src.height * scale).roundToInt())
        val small = Bitmap.createScaledBitmap(src, w, h, true)
        val px = IntArray(w * h)
        small.getPixels(px, 0, w, 0, 0, w, h)
        if (small !== src) small.recycle()
        var gray = IntArray(w * h) { i ->
            val c = px[i]
            ((c shr 16 and 0xff) * 77 + (c shr 8 and 0xff) * 150 + (c and 0xff) * 29) shr 8
        }
        // blur kotak 2x
        repeat(2) {
            val o = IntArray(w * h)
            for (y in 0 until h) for (x in 0 until w) {
                var s = 0; var n = 0
                for (dy in -2..2) for (dx in -2..2) {
                    val xx = x + dx; val yy = y + dy
                    if (xx in 0 until w && yy in 0 until h) { s += gray[yy * w + xx]; n++ }
                }
                o[y * w + x] = s / n
            }
            gray = o
        }
        // ambang Otsu
        val hist = IntArray(256)
        gray.forEach { hist[it]++ }
        val total = gray.size
        var sum = 0.0
        for (i in 0..255) sum += i * hist[i].toDouble()
        var sumB = 0.0; var wB = 0; var best = 0.0; var thr = 128
        for (t in 0..255) {
            wB += hist[t]; if (wB == 0) continue
            val wF = total - wB; if (wF == 0) break
            sumB += t * hist[t].toDouble()
            val mB = sumB / wB; val mF = (sum - sumB) / wF
            val b = wB.toDouble() * wF * (mB - mF) * (mB - mF)
            if (b > best) { best = b; thr = t }
        }
        val fg = BooleanArray(w * h) { gray[it] > thr }
        // komponen terang terbesar
        val label = IntArray(w * h)
        val stack = IntArray(w * h)
        var bestId = 0; var bestArea = 0; var id = 0
        for (s in 0 until w * h) {
            if (!fg[s] || label[s] != 0) continue
            id++
            var sp = 0; var area = 0
            stack[sp++] = s; label[s] = id
            while (sp > 0) {
                val i = stack[--sp]; area++
                val x = i % w; val y = i / w
                if (x > 0 && fg[i - 1] && label[i - 1] == 0) { label[i - 1] = id; stack[sp++] = i - 1 }
                if (x < w - 1 && fg[i + 1] && label[i + 1] == 0) { label[i + 1] = id; stack[sp++] = i + 1 }
                if (y > 0 && fg[i - w] && label[i - w] == 0) { label[i - w] = id; stack[sp++] = i - w }
                if (y < h - 1 && fg[i + w] && label[i + w] == 0) { label[i + w] = id; stack[sp++] = i + w }
            }
            if (area > bestArea) { bestArea = area; bestId = id }
        }
        val frac = bestArea.toFloat() / total
        if (bestId == 0 || frac < 0.15f || frac > 0.97f) return null
        var tl = Int.MAX_VALUE; var br = Int.MIN_VALUE; var tr = Int.MIN_VALUE; var bl = Int.MAX_VALUE
        var tlP = 0; var brP = 0; var trP = 0; var blP = 0
        for (i in 0 until w * h) {
            if (label[i] != bestId) continue
            val x = i % w; val y = i / w
            if (x + y < tl) { tl = x + y; tlP = i }
            if (x + y > br) { br = x + y; brP = i }
            if (x - y > tr) { tr = x - y; trP = i }
            if (x - y < bl) { bl = x - y; blP = i }
        }
        fun nx(i: Int) = (i % w + 0.5f) / w
        fun ny(i: Int) = (i / w + 0.5f) / h
        return floatArrayOf(nx(tlP), ny(tlP), nx(trP), ny(trP), nx(brP), ny(brP), nx(blP), ny(blP))
    }

    /** Luruskan area 4 titik menjadi persegi panjang (koreksi perspektif). */
    fun warp(src: Bitmap, q: FloatArray): Bitmap {
        val W = src.width.toFloat(); val H = src.height.toFloat()
        val p = FloatArray(8) { i -> q[i] * (if (i % 2 == 0) W else H) }
        fun d(a: Int, b: Int) = hypot(p[a * 2] - p[b * 2], p[a * 2 + 1] - p[b * 2 + 1])
        val outW = max(d(0, 1), d(3, 2)).roundToInt().coerceIn(16, 4000)
        val outH = max(d(0, 3), d(1, 2)).roundToInt().coerceIn(16, 4000)
        val dst = floatArrayOf(0f, 0f, outW.toFloat(), 0f, outW.toFloat(), outH.toFloat(), 0f, outH.toFloat())
        val m = Matrix()
        m.setPolyToPoly(p, 0, dst, 0, 4)
        val out = Bitmap.createBitmap(outW, outH, Bitmap.Config.ARGB_8888)
        val c = Canvas(out)
        c.drawColor(Color.WHITE)
        c.drawBitmap(src, m, Paint(Paint.FILTER_BITMAP_FLAG or Paint.ANTI_ALIAS_FLAG))
        return out
    }
}
