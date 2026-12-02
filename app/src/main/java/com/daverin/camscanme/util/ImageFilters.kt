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
}

data class EditParams(
    val rotation: Int = 0,
    val filter: ScanFilter = ScanFilter.ORIGINAL,
    val brightness: Float = 0f,   // -100..100
    val contrast: Float = 1f,     // 0.5..2
    val watermark: String = "",
)

object ImageFilters {

    fun render(src: Bitmap, p: EditParams): Bitmap {
        var bmp = BitmapUtils.rotate(src, p.rotation)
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
