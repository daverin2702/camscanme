package com.daverin.camscanme.util

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import kotlin.math.min

/**
 * Gabungkan Beberapa Gambar: beberapa halaman/foto disusun dalam satu kertas
 * dengan template (baris × kolom), atau ukuran asli Paspor / Kartu ID.
 */
object Collage {

    enum class Template(val label: String, val rows: Int, val cols: Int, val fixedWmm: Float = 0f, val fixedHmm: Float = 0f) {
        PASSPORT("Paspor", 1, 1, 125f, 88f),
        IDCARD("Kartu ID", 2, 1, 85.6f, 53.98f),
        R2C1("2x1", 2, 1),
        R1C2("1x2", 1, 2),
        R1C3("1x3", 1, 3),
        R3C1("3x1", 3, 1),
        R1C4("1x4", 1, 4),
        R4C1("4x1", 4, 1),
        R2C2("2x2", 2, 2),
        R2C3("2x3", 2, 3),
        R3C2("3x2", 3, 2),
        ;

        val perPage get() = rows * cols
        val fixed get() = fixedWmm > 0f
    }

    /** Ukuran kertas dalam mm. */
    enum class Paper(val label: String, val wMm: Float, val hMm: Float) {
        A4("A4", 210f, 297f),
        F4("F4", 215f, 330f),
        LETTER("Letter", 215.9f, 279.4f),
        LEGAL("Legal", 215.9f, 355.6f),
    }

    fun compose(images: List<Bitmap>, t: Template, paper: Paper, pxPerMm: Float, watermark: String?): Bitmap {
        val w = (paper.wMm * pxPerMm).toInt()
        val h = (paper.hMm * pxPerMm).toInt()
        val out = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val c = Canvas(out)
        c.drawColor(Color.WHITE)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
        if (t.fixed) {
            val cw = t.fixedWmm * pxPerMm
            val ch = t.fixedHmm * pxPerMm
            val gap = 12f * pxPerMm
            val n = images.size.coerceAtMost(t.perPage)
            var y = h * 0.36f - (ch * n + gap * (n - 1)) / 2f
            y = y.coerceAtLeast(12f * pxPerMm)
            for (i in 0 until n) {
                val b = orient(images[i], landscape = cw > ch)
                drawFit(c, b, RectF((w - cw) / 2, y, (w + cw) / 2, y + ch), paint, fill = true)
                y += ch + gap
            }
        } else {
            val margin = 10f * pxPerMm
            val gap = 5f * pxPerMm
            val cellW = (w - 2 * margin - gap * (t.cols - 1)) / t.cols
            val cellH = (h - 2 * margin - gap * (t.rows - 1)) / t.rows
            images.take(t.perPage).forEachIndexed { i, img ->
                val r = i / t.cols
                val col = i % t.cols
                val left = margin + col * (cellW + gap)
                val top = margin + r * (cellH + gap)
                val b = orient(img, landscape = cellW > cellH)
                drawFit(c, b, RectF(left, top, left + cellW, top + cellH), paint, fill = false)
            }
        }
        if (!watermark.isNullOrBlank()) IdCopy.tiledWatermark(c, w, h, watermark)
        return out
    }

    /** Putar gambar agar orientasinya sama dengan kotak (memenuhi ruang semaksimal mungkin). */
    private fun orient(b: Bitmap, landscape: Boolean): Bitmap =
        if ((b.width > b.height) != landscape && b.width != b.height) BitmapUtils.rotate(b, 90) else b

    private fun drawFit(c: Canvas, b: Bitmap, cell: RectF, paint: Paint, fill: Boolean) {
        if (fill) { c.drawBitmap(b, null, cell, paint); return }
        val s = min(cell.width() / b.width, cell.height() / b.height)
        val dw = b.width * s
        val dh = b.height * s
        val l = cell.left + (cell.width() - dw) / 2
        val t = cell.top + (cell.height() - dh) / 2
        c.drawBitmap(b, null, RectF(l, t, l + dw, t + dh), paint)
    }
}
