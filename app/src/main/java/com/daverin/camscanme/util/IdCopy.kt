package com.daverin.camscanme.util

import android.graphics.Bitmap
import android.graphics.BitmapShader
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/**
 * Salinan kartu identitas di kertas A4, dicetak SESUAI UKURAN ASLI (skala 1:1),
 * dengan tanda air "Hanya untuk ..." agar salinan tidak disalahgunakan.
 */
object IdCopy {

    /**
     * fixed = true  -> dicetak tepat wMm × hMm (ukuran asli kartu)
     * fixed = false -> dokumen dimuat sebesar mungkin dalam kotak wMm × hMm
     */
    enum class Type(
        val label: String,
        val sides: Int,
        val wMm: Float,
        val hMm: Float,
        val fixed: Boolean,
        val hint: String,
        val rounded: Boolean = true,
    ) {
        GENERAL("Umum", 1, 180f, 250f, false, "Foto dokumen apa saja, ditempatkan rapi di kertas A4.", rounded = false),
        KTP("Kartu ID", 2, 85.6f, 53.98f, true, "Foto sisi depan, lalu sisi belakang KTP/kartu identitas."),
        SIM("SIM", 2, 85.6f, 53.98f, true, "Foto sisi depan, lalu sisi belakang SIM."),
        PASSPORT("Paspor", 1, 125f, 88f, true, "Foto halaman data paspor (halaman berfoto).", rounded = false),
        BANK("Kartu Bank", 2, 85.6f, 53.98f, true, "Foto sisi depan dan belakang. Tutup nomor CVV sebelum dibagikan."),
        NPWP("NPWP", 1, 85.6f, 53.98f, true, "Foto kartu NPWP."),
        STUDENT("Kartu Pelajar", 2, 85.6f, 53.98f, true, "Foto sisi depan, lalu sisi belakang kartu."),
        KK("Kartu Keluarga", 1, 190f, 135f, false, "Foto lembar Kartu Keluarga (posisi mendatar).", rounded = false),
        CERT("Sertifikat", 1, 180f, 255f, false, "Foto sertifikat / ijazah / akta.", rounded = false),
    }

    private const val PX_PER_MM = 10f          // 2100 × 2970 px = A4 254 dpi
    private const val PAGE_W = 2100
    private const val PAGE_H = 2970

    /** Pastikan orientasi gambar sesuai bentuk kartu (mendatar / tegak). */
    private fun orient(b: Bitmap, type: Type): Bitmap {
        val wantLandscape = type.wMm > type.hMm
        val isLandscape = b.width > b.height
        return if (type.fixed && wantLandscape != isLandscape) BitmapUtils.rotate(b, 90) else b
    }

    fun compose(images: List<Bitmap>, type: Type, watermark: String?): Bitmap {
        val out = Bitmap.createBitmap(PAGE_W, PAGE_H, Bitmap.Config.ARGB_8888)
        val c = Canvas(out)
        c.drawColor(Color.WHITE)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
        val limit = if (type.fixed) type.sides else 2
        val imgs = images.take(limit).map { orient(it, type) }
        if (imgs.isEmpty()) return out

        // ukuran tiap gambar di halaman
        val rects = imgs.map { b ->
            if (type.fixed) {
                type.wMm * PX_PER_MM to type.hMm * PX_PER_MM
            } else {
                val maxW = type.wMm * PX_PER_MM
                val maxH = (if (imgs.size > 1) type.hMm / 2f else type.hMm) * PX_PER_MM
                val s = min(maxW / b.width, maxH / b.height)
                b.width * s to b.height * s
            }
        }
        val gap = 14f * PX_PER_MM
        val total = rects.sumOf { it.second.toDouble() }.toFloat() + gap * (rects.size - 1)
        // kartu kecil diletakkan agak ke atas (seperti fotokopi KTP), dokumen besar di tengah
        val centerY = if (type.fixed) PAGE_H * 0.36f else PAGE_H / 2f
        var y = max(15f * PX_PER_MM, centerY - total / 2f)
        val radius = 3.2f * PX_PER_MM
        imgs.forEachIndexed { i, b ->
            val (w, h) = rects[i]
            val left = (PAGE_W - w) / 2f
            val dst = RectF(left, y, left + w, y + h)
            if (type.rounded) {
                // sudut membulat seperti kartu asli
                val shader = BitmapShader(b, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP)
                val m = Matrix()
                m.setRectToRect(RectF(0f, 0f, b.width.toFloat(), b.height.toFloat()), dst, Matrix.ScaleToFit.FILL)
                shader.setLocalMatrix(m)
                val p = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG).apply { this.shader = shader }
                c.drawRoundRect(dst, radius, radius, p)
            } else {
                c.drawBitmap(b, null, dst, paint)
            }
            y += h + gap
        }
        if (!watermark.isNullOrBlank()) tiledWatermark(c, PAGE_W, PAGE_H, watermark)
        return out
    }

    /** Tanda air miring berulang di seluruh halaman (juga menutupi kartu). */
    fun tiledWatermark(c: Canvas, w: Int, h: Int, text: String) {
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.argb(60, 110, 110, 110)
            textSize = 46f
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
        }
        val tw = paint.measureText(text) + 140f
        val stepY = 230f
        c.save()
        c.rotate(-30f, w / 2f, h / 2f)
        val diag = (w + h).toFloat()
        var row = 0
        var yy = -diag / 2
        while (yy < h + diag / 2) {
            var xx = -diag / 2 + (if (row % 2 == 0) 0f else tw / 2)
            while (xx < w + diag / 2) {
                c.drawText(text, xx, yy, paint)
                xx += tw
            }
            yy += stepY
            row++
        }
        c.restore()
    }

    /** Pratinjau kecil (untuk layar), lebar ~700 px. */
    fun preview(page: Bitmap): Bitmap {
        val f = 700f / page.width
        return Bitmap.createScaledBitmap(page, (page.width * f).roundToInt(), (page.height * f).roundToInt(), true)
    }
}
