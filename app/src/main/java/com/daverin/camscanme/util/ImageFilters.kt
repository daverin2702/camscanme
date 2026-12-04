package com.daverin.camscanme.util

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.ColorMatrix
import android.graphics.ColorMatrixColorFilter
import android.graphics.Paint
import android.graphics.Typeface
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sqrt

enum class ScanFilter(val label: String) {
    ORIGINAL("Asli"),
    MAGIC("Warna Ajaib"),
    ENHANCE("Tingkatkan"),
    GRAY("Abu-abu"),
    BW("Hitam Putih"),
    ECO("Hemat Tinta"),
    NO_SHADOW("Hapus Bayangan"),
    NO_MARKS("Hapus Penanda"),
    RESTORE("Pulihkan Foto"),
}

data class EditParams(
    val rotation: Int = 0,
    val filter: ScanFilter = ScanFilter.ORIGINAL,
    val brightness: Float = 0f,   // -100..100
    val contrast: Float = 1f,     // 0.5..2
    val watermark: String = "",
    val flipH: Boolean = false,
    val flipV: Boolean = false,
)

object ImageFilters {

    fun render(src: Bitmap, p: EditParams): Bitmap {
        var bmp = BitmapUtils.rotate(src, p.rotation)
        if (p.flipH || p.flipV) {
            val m = android.graphics.Matrix().apply { postScale(if (p.flipH) -1f else 1f, if (p.flipV) -1f else 1f) }
            bmp = Bitmap.createBitmap(bmp, 0, 0, bmp.width, bmp.height, m, true)
        }
        bmp = applyFilter(bmp, p.filter)
        if (p.brightness != 0f || p.contrast != 1f) bmp = adjust(bmp, p.brightness, p.contrast)
        if (p.watermark.isNotBlank()) bmp = watermark(bmp, p.watermark)
        return bmp
    }

    fun applyFilter(src: Bitmap, f: ScanFilter): Bitmap = when (f) {
        ScanFilter.ORIGINAL -> src
        ScanFilter.GRAY -> colorMatrix(src, ColorMatrix().apply { setSaturation(0f) }.also {
            it.postConcat(contrastMatrix(1.15f, 8f))
        })
        ScanFilter.ENHANCE -> colorMatrix(src, contrastMatrix(1.3f, 12f).also {
            it.postConcat(ColorMatrix().apply { setSaturation(1.25f) })
        })
        ScanFilter.MAGIC -> normalizeBackground(src, keepColor = true, strength = 1.0f, boost = 1.2f)
        ScanFilter.NO_SHADOW -> normalizeBackground(src, keepColor = true, strength = 1.0f, boost = 1.0f)
        ScanFilter.BW -> adaptiveThreshold(src, 0.88f)
        ScanFilter.NO_MARKS -> removeMarks(src)
        ScanFilter.RESTORE -> restorePhoto(src)
        ScanFilter.ECO -> {
            val bw = normalizeBackground(src, keepColor = false, strength = 1.0f, boost = 1.0f)
            colorMatrix(bw, contrastMatrix(0.75f, 60f))
        }
    }

    fun adjust(src: Bitmap, brightness: Float, contrast: Float): Bitmap =
        colorMatrix(src, contrastMatrix(contrast, brightness))

    private fun contrastMatrix(c: Float, b: Float): ColorMatrix {
        val t = (1f - c) * 128f + b
        return ColorMatrix(
            floatArrayOf(
                c, 0f, 0f, 0f, t,
                0f, c, 0f, 0f, t,
                0f, 0f, c, 0f, t,
                0f, 0f, 0f, 1f, 0f,
            )
        )
    }

    private fun colorMatrix(src: Bitmap, cm: ColorMatrix): Bitmap {
        val out = Bitmap.createBitmap(src.width, src.height, Bitmap.Config.ARGB_8888)
        val paint = Paint(Paint.FILTER_BITMAP_FLAG).apply { colorFilter = ColorMatrixColorFilter(cm) }
        Canvas(out).drawBitmap(src, 0f, 0f, paint)
        return out
    }

    /**
     * Peta rata-rata kecerahan lokal (latar kertas) pada resolusi kecil.
     * Mengembalikan array ukuran sw*sh berisi rata-rata luma di sekitar tiap blok.
     */
    private class LocalMean(val sw: Int, val sh: Int, val step: Int, val mean: IntArray) {
        fun at(x: Int, y: Int): Int {
            val sx = min(sw - 1, x / step)
            val sy = min(sh - 1, y / step)
            return mean[sy * sw + sx]
        }
    }

    private fun localMean(px: IntArray, w: Int, h: Int, useMaxBg: Boolean): LocalMean {
        val step = max(4, max(w, h) / 300)
        val sw = (w + step - 1) / step
        val sh = (h + step - 1) / step
        val small = IntArray(sw * sh)
        // luma per blok (ambil nilai rata-rata, atau maksimum untuk estimasi latar kertas)
        for (sy in 0 until sh) {
            for (sx in 0 until sw) {
                var sum = 0
                var n = 0
                var mx = 0
                val y0 = sy * step
                val x0 = sx * step
                var yy = y0
                while (yy < min(h, y0 + step)) {
                    var xx = x0
                    while (xx < min(w, x0 + step)) {
                        val c = px[yy * w + xx]
                        val l = ((c shr 16 and 0xff) * 77 + (c shr 8 and 0xff) * 150 + (c and 0xff) * 29) shr 8
                        sum += l; n++
                        if (l > mx) mx = l
                        xx += 2
                    }
                    yy += 2
                }
                small[sy * sw + sx] = if (useMaxBg) (sum / max(1, n) + mx) / 2 else sum / max(1, n)
            }
        }
        // box blur menggunakan integral image
        val r = max(3, max(sw, sh) / 24)
        val integ = LongArray((sw + 1) * (sh + 1))
        for (y in 0 until sh) {
            var row = 0L
            for (x in 0 until sw) {
                row += small[y * sw + x]
                integ[(y + 1) * (sw + 1) + (x + 1)] = integ[y * (sw + 1) + (x + 1)] + row
            }
        }
        val mean = IntArray(sw * sh)
        for (y in 0 until sh) {
            val y1 = max(0, y - r); val y2 = min(sh, y + r + 1)
            for (x in 0 until sw) {
                val x1 = max(0, x - r); val x2 = min(sw, x + r + 1)
                val s = integ[y2 * (sw + 1) + x2] - integ[y1 * (sw + 1) + x2] -
                    integ[y2 * (sw + 1) + x1] + integ[y1 * (sw + 1) + x1]
                mean[y * sw + x] = (s / ((y2 - y1) * (x2 - x1))).toInt()
            }
        }
        return LocalMean(sw, sh, step, mean)
    }

    /**
     * "Warna Ajaib" / Hapus Bayangan: membagi tiap piksel dengan perkiraan warna latar lokal
     * sehingga kertas menjadi putih bersih, bayangan hilang, tinta tetap tajam.
     */
    fun normalizeBackground(src: Bitmap, keepColor: Boolean, strength: Float, boost: Float): Bitmap {
        val w = src.width
        val h = src.height
        val px = IntArray(w * h)
        src.getPixels(px, 0, w, 0, 0, w, h)
        val lm = localMean(px, w, h, useMaxBg = true)
        for (y in 0 until h) {
            for (x in 0 until w) {
                val i = y * w + x
                val c = px[i]
                val bg = max(40, lm.at(x, y))
                val k = (248f / bg) * strength + (1f - strength)
                var r = (c shr 16 and 0xff) * k
                var g = (c shr 8 and 0xff) * k
                var b = (c and 0xff) * k
                if (!keepColor) {
                    val l = r * 0.3f + g * 0.59f + b * 0.11f
                    r = l; g = l; b = l
                }
                if (boost != 1f) {
                    // tingkatkan kontras & saturasi untuk tinta
                    val l = r * 0.3f + g * 0.59f + b * 0.11f
                    r = l + (r - l) * boost
                    g = l + (g - l) * boost
                    b = l + (b - l) * boost
                    r = (r - 128f) * boost + 128f + 10f
                    g = (g - 128f) * boost + 128f + 10f
                    b = (b - 128f) * boost + 128f + 10f
                }
                px[i] = Color.rgb(
                    r.roundToInt().coerceIn(0, 255),
                    g.roundToInt().coerceIn(0, 255),
                    b.roundToInt().coerceIn(0, 255),
                )
            }
        }
        val out = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        out.setPixels(px, 0, w, 0, 0, w, h)
        return out
    }

    /** Hitam putih tajam (adaptive threshold) untuk dokumen teks. */
    fun adaptiveThreshold(src: Bitmap, ratio: Float): Bitmap {
        val w = src.width
        val h = src.height
        val px = IntArray(w * h)
        src.getPixels(px, 0, w, 0, 0, w, h)
        val lm = localMean(px, w, h, useMaxBg = false)
        for (i in px.indices) {
            val c = px[i]
            val l = ((c shr 16 and 0xff) * 77 + (c shr 8 and 0xff) * 150 + (c and 0xff) * 29) shr 8
            val m = lm.at(i % w, i / w)
            px[i] = if (l < m * ratio) Color.BLACK else Color.WHITE
        }
        val out = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        out.setPixels(px, 0, w, 0, 0, w, h)
        return out
    }

    /**
     * Hapus Penanda: menghapus coretan pena berwarna (biru, merah, hijau) dan stabilo,
     * sementara teks cetak hitam/abu-abu tetap ada. Latar kertas dibuat putih bersih.
     */
    fun removeMarks(src: Bitmap): Bitmap {
        val clean = normalizeBackground(src, keepColor = true, strength = 1.0f, boost = 1.0f)
        val w = clean.width
        val h = clean.height
        val px = IntArray(w * h)
        clean.getPixels(px, 0, w, 0, 0, w, h)
        for (i in px.indices) {
            val c = px[i]
            val r = c shr 16 and 0xff
            val g = c shr 8 and 0xff
            val b = c and 0xff
            val mx = max(r, max(g, b))
            val mn = min(r, min(g, b))
            val sat = mx - mn
            px[i] = if (sat > 45) {
                Color.WHITE
            } else {
                // jadikan abu-abu netral agar sisa warna samar hilang
                val l = (r * 77 + g * 150 + b * 29) shr 8
                Color.rgb(l, l, l)
            }
        }
        val out = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        out.setPixels(px, 0, w, 0, 0, w, h)
        return out
    }

    /** Pulihkan Foto: auto-levels per kanal, warna lebih hidup, dan sedikit penajaman. */
    fun restorePhoto(src: Bitmap): Bitmap {
        val w = src.width
        val h = src.height
        val px = IntArray(w * h)
        src.getPixels(px, 0, w, 0, 0, w, h)
        val hist = Array(3) { IntArray(256) }
        var i = 0
        while (i < px.size) {
            val c = px[i]
            hist[0][c shr 16 and 0xff]++; hist[1][c shr 8 and 0xff]++; hist[2][c and 0xff]++
            i += 3
        }
        val total = (px.size + 2) / 3
        val lo = IntArray(3); val hi = IntArray(3)
        for (ch in 0..2) {
            var acc = 0
            lo[ch] = 0
            for (v in 0..255) { acc += hist[ch][v]; if (acc > total * 0.01) { lo[ch] = v; break } }
            acc = 0
            hi[ch] = 255
            for (v in 255 downTo 0) { acc += hist[ch][v]; if (acc > total * 0.01) { hi[ch] = v; break } }
            if (hi[ch] - lo[ch] < 30) { lo[ch] = 0; hi[ch] = 255 }
        }
        val lut = Array(3) { ch ->
            IntArray(256) { v -> (((v - lo[ch]) * 255f) / (hi[ch] - lo[ch])).roundToInt().coerceIn(0, 255) }
        }
        val tmp = IntArray(px.size)
        for (k in px.indices) {
            val c = px[k]
            var r = lut[0][c shr 16 and 0xff].toFloat()
            var g = lut[1][c shr 8 and 0xff].toFloat()
            var b = lut[2][c and 0xff].toFloat()
            val l = r * 0.3f + g * 0.59f + b * 0.11f
            r = l + (r - l) * 1.18f; g = l + (g - l) * 1.18f; b = l + (b - l) * 1.18f
            tmp[k] = Color.rgb(r.roundToInt().coerceIn(0, 255), g.roundToInt().coerceIn(0, 255), b.roundToInt().coerceIn(0, 255))
        }
        // unsharp mask ringan (kernel 3x3)
        val outPx = tmp.copyOf()
        for (y in 1 until h - 1) {
            for (x in 1 until w - 1) {
                val k = y * w + x
                var sr = 0; var sg = 0; var sb = 0
                for (dy in -1..1) for (dx in -1..1) {
                    val c = tmp[k + dy * w + dx]
                    sr += c shr 16 and 0xff; sg += c shr 8 and 0xff; sb += c and 0xff
                }
                val c = tmp[k]
                val r = (c shr 16 and 0xff); val g = (c shr 8 and 0xff); val b = (c and 0xff)
                outPx[k] = Color.rgb(
                    (r + (r - sr / 9) * 0.6f).roundToInt().coerceIn(0, 255),
                    (g + (g - sg / 9) * 0.6f).roundToInt().coerceIn(0, 255),
                    (b + (b - sb / 9) * 0.6f).roundToInt().coerceIn(0, 255),
                )
            }
        }
        val out = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        out.setPixels(outPx, 0, w, 0, 0, w, h)
        return out
    }

    /** Stempel waktu (tanggal & jam) di pojok kanan bawah, gaya kamera timestamp. */
    fun stampTimestamp(src: Bitmap, lines: List<String>): Bitmap = stampInfo(src, lines, emptyList())

    /**
     * Stempel waktu + lokasi: tanggal/jam (oranye), lalu alamat & koordinat (putih) di kanan bawah,
     * dengan bayangan gelap agar terbaca di foto terang.
     */
    fun stampInfo(src: Bitmap, timeLines: List<String>, infoLines: List<String>): Bitmap {
        val out = src.copy(Bitmap.Config.ARGB_8888, true)
        val c = Canvas(out)
        val base = max(out.width, out.height) * 0.030f
        val margin = base * 0.8f
        val maxW = out.width * 0.88f
        val timePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.rgb(255, 152, 0); textSize = base
            typeface = Typeface.create(Typeface.MONOSPACE, Typeface.BOLD)
            textAlign = Paint.Align.RIGHT
            setShadowLayer(base * 0.12f, base * 0.05f, base * 0.05f, Color.BLACK)
        }
        val infoPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE; textSize = base * 0.72f
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
            textAlign = Paint.Align.RIGHT
            setShadowLayer(base * 0.12f, base * 0.04f, base * 0.04f, Color.BLACK)
        }
        fun wrap(text: String, p: Paint): List<String> {
            val words = text.split(" ")
            val res = mutableListOf<String>()
            var cur = ""
            for (w in words) {
                val t = if (cur.isEmpty()) w else "$cur $w"
                if (p.measureText(t) > maxW && cur.isNotEmpty()) { res += cur; cur = w } else cur = t
            }
            if (cur.isNotEmpty()) res += cur
            return res
        }
        val rows = mutableListOf<Pair<String, Paint>>()
        timeLines.forEach { l -> wrap(l, timePaint).forEach { rows += it to timePaint } }
        infoLines.forEach { l -> wrap(l, infoPaint).forEach { rows += it to infoPaint } }
        val total = rows.sumOf { (it.second.textSize * 1.3f).toDouble() }.toFloat()
        // latar gelap transparan di bawah teks
        val bg = Paint().apply {
            shader = android.graphics.LinearGradient(
                0f, out.height - total - margin * 3, 0f, out.height.toFloat(),
                Color.TRANSPARENT, Color.argb(150, 0, 0, 0), android.graphics.Shader.TileMode.CLAMP
            )
        }
        c.drawRect(0f, out.height - total - margin * 3, out.width.toFloat(), out.height.toFloat(), bg)
        var y = out.height - margin
        for ((text, p) in rows.reversed()) {
            c.drawText(text, out.width - margin, y, p)
            y -= p.textSize * 1.3f
        }
        return out
    }

    /** Warna latar sekitar suatu area (median cincin di luar kotak) - untuk Hapus Cerdas. */
    fun sampleBackground(bmp: Bitmap, left: Int, top: Int, right: Int, bottom: Int): Int {
        val l = left.coerceIn(0, bmp.width - 1); val t = top.coerceIn(0, bmp.height - 1)
        val r = right.coerceIn(0, bmp.width - 1); val b = bottom.coerceIn(0, bmp.height - 1)
        val rs = ArrayList<Int>(); val gs = ArrayList<Int>(); val bs = ArrayList<Int>()
        fun add(x: Int, y: Int) {
            val c = bmp.getPixel(x, y)
            rs += c shr 16 and 0xff; gs += c shr 8 and 0xff; bs += c and 0xff
        }
        val stepX = max(1, (r - l) / 40)
        val stepY = max(1, (b - t) / 40)
        var x = l
        while (x <= r) { add(x, t); add(x, b); x += stepX }
        var y = t
        while (y <= b) { add(l, y); add(r, y); y += stepY }
        if (rs.isEmpty()) return Color.WHITE
        rs.sort(); gs.sort(); bs.sort()
        // ambil persentil 70 agar condong ke warna kertas (lebih terang dari tinta)
        val k = (rs.size * 0.7f).toInt().coerceIn(0, rs.size - 1)
        return Color.rgb(rs[k], gs[k], bs[k])
    }

    fun watermark(src: Bitmap, text: String): Bitmap {
        val out = src.copy(Bitmap.Config.ARGB_8888, true)
        val c = Canvas(out)
        val diag = sqrt((out.width * out.width + out.height * out.height).toFloat())
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.argb(70, 120, 120, 120)
            typeface = Typeface.DEFAULT_BOLD
            textAlign = Paint.Align.CENTER
            textSize = 10f
        }
        // sesuaikan ukuran teks agar memenuhi ~70% diagonal
        val tw = paint.measureText(text).coerceAtLeast(1f)
        paint.textSize = (10f * diag * 0.7f / tw).coerceAtMost(out.width * 0.25f)
        val angle = Math.toDegrees(kotlin.math.atan2(out.height.toDouble(), out.width.toDouble())).toFloat()
        c.save()
        c.rotate(-angle, out.width / 2f, out.height / 2f)
        c.drawText(text, out.width / 2f, out.height / 2f + paint.textSize / 3f, paint)
        c.restore()
        return out
    }
}
