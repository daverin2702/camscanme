package com.daverin.camscanme.util

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import kotlin.math.max
import kotlin.math.roundToInt
import kotlin.math.sqrt

/**
 * CountCam: menghitung benda sejenis pada foto (pipa, kayu, botol, koin, dll. yang tampak terpisah).
 * Metode: abu-abu -> ambang Otsu -> komponen terhubung -> buang bintik kecil ->
 * gumpalan besar dihitung sebagai beberapa benda berdasarkan luas median.
 */
object Counter {

    data class Blob(val cx: Float, val cy: Float, val r: Float, val count: Int)
    data class Result(val total: Int, val blobs: List<Blob>, val scale: Float, val annotated: Bitmap)

    fun count(src: Bitmap, invert: Boolean, sensitivity: Float): Result {
        val maxSide = 900
        val scale = minOf(1f, maxSide.toFloat() / max(src.width, src.height))
        val small = if (scale < 1f) Bitmap.createScaledBitmap(src, (src.width * scale).roundToInt(), (src.height * scale).roundToInt(), true) else src
        val w = small.width
        val h = small.height
        val px = IntArray(w * h)
        small.getPixels(px, 0, w, 0, 0, w, h)
        val gray = IntArray(w * h) { i ->
            val c = px[i]
            ((c shr 16 and 0xff) * 77 + (c shr 8 and 0xff) * 150 + (c and 0xff) * 29) shr 8
        }
        // Otsu
        val hist = IntArray(256)
        gray.forEach { hist[it]++ }
        val total = gray.size
        var sum = 0.0
        for (i in 0..255) sum += i * hist[i].toDouble()
        var sumB = 0.0; var wB = 0; var best = 0.0; var thr = 128
        for (t in 0..255) {
            wB += hist[t]
            if (wB == 0) continue
            val wF = total - wB
            if (wF == 0) break
            sumB += t * hist[t].toDouble()
            val mB = sumB / wB
            val mF = (sum - sumB) / wF
            val between = wB.toDouble() * wF * (mB - mF) * (mB - mF)
            if (between > best) { best = between; thr = t }
        }
        // objek = kelas minoritas (default), bisa dibalik
        val darkCount = gray.count { it <= thr }
        var objDark = darkCount < total / 2
        if (invert) objDark = !objDark
        val fg = BooleanArray(w * h) { i -> if (objDark) gray[i] <= thr else gray[i] > thr }

        // erosi ringan untuk memisahkan benda yang bersentuhan
        val er = BooleanArray(w * h)
        for (y in 1 until h - 1) for (x in 1 until w - 1) {
            val i = y * w + x
            er[i] = fg[i] && fg[i - 1] && fg[i + 1] && fg[i - w] && fg[i + w]
        }

        val label = IntArray(w * h)
        val stack = IntArray(w * h)
        data class Comp(var area: Int, var sx: Long, var sy: Long)
        val comps = ArrayList<Comp>()
        for (start in 0 until w * h) {
            if (!er[start] || label[start] != 0) continue
            val id = comps.size + 1
            val comp = Comp(0, 0, 0)
            var sp = 0
            stack[sp++] = start
            label[start] = id
            while (sp > 0) {
                val i = stack[--sp]
                comp.area++
                comp.sx += i % w
                comp.sy += i / w
                val x = i % w; val y = i / w
                if (x > 0 && er[i - 1] && label[i - 1] == 0) { label[i - 1] = id; stack[sp++] = i - 1 }
                if (x < w - 1 && er[i + 1] && label[i + 1] == 0) { label[i + 1] = id; stack[sp++] = i + 1 }
                if (y > 0 && er[i - w] && label[i - w] == 0) { label[i - w] = id; stack[sp++] = i - w }
                if (y < h - 1 && er[i + w] && label[i + w] == 0) { label[i + w] = id; stack[sp++] = i + w }
            }
            comps += comp
        }
        val minArea = max(6, (w * h) / 40000)
        val big = comps.filter { it.area >= minArea }
        val areas = big.map { it.area }.sorted()
        val median = if (areas.isEmpty()) 1 else areas[areas.size / 2]
        val keepMin = median * (0.15f + 0.5f * (1f - sensitivity))
        val blobs = big.filter { it.area >= keepMin && it.area < w * h / 4 }.map { c ->
            val n = max(1, (c.area / (median * 1.0f)).roundToInt().takeIf { c.area > median * 1.7f } ?: 1)
            Blob(c.sx.toFloat() / c.area / scale, c.sy.toFloat() / c.area / scale, sqrt(c.area / Math.PI.toFloat()) / scale, n)
        }

        val annotated = src.copy(Bitmap.Config.ARGB_8888, true)
        val canvas = Canvas(annotated)
        val ring = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE; color = Color.rgb(43, 184, 154); strokeWidth = max(3f, annotated.width / 300f)
        }
        val dot = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.argb(220, 43, 184, 154) }
        val txt = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE; textAlign = Paint.Align.CENTER; isFakeBoldText = true
        }
        var n = 0
        blobs.sortedWith(compareBy({ (it.cy / 50).toInt() }, { it.cx })).forEach { b ->
            n += b.count
            val r = max(b.r, annotated.width / 80f)
            canvas.drawCircle(b.cx, b.cy, r, ring)
            val tr = max(annotated.width / 70f, r * 0.45f)
            canvas.drawCircle(b.cx, b.cy, tr, dot)
            txt.textSize = tr * 1.1f
            canvas.drawText(if (b.count > 1) "$n*" else "$n", b.cx, b.cy + txt.textSize / 3, txt)
        }
        if (small !== src) small.recycle()
        return Result(blobs.sumOf { it.count }, blobs, scale, annotated)
    }
}
