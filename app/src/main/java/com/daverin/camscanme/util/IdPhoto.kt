package com.daverin.camscanme.util

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Rect
import android.graphics.RectF
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.segmentation.Segmentation
import com.google.mlkit.vision.segmentation.SegmentationMask
import com.google.mlkit.vision.segmentation.selfie.SelfieSegmenterOptions
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException
import kotlin.math.roundToInt

/** Pas Foto: ganti latar (merah/biru/putih) dengan segmentasi orang, potong sesuai ukuran, cetak di A4. */
object IdPhoto {

    enum class Size(val label: String, val wMm: Float, val hMm: Float) {
        S2x3("2 × 3", 20f, 30f),
        S3x4("3 × 4", 30f, 40f),
        S4x6("4 × 6", 40f, 60f),
        PASPOR_ID("Paspor RI 4 × 6", 40f, 60f),
        VISA_US("Visa AS 5 × 5", 51f, 51f),
        SCHENGEN("Schengen/Eropa 3,5 × 4,5", 35f, 45f),
        UK("Inggris 3,5 × 4,5", 35f, 45f),
        JAPAN("Jepang 3,5 × 4,5", 35f, 45f),
        KOREA("Korea 3,5 × 4,5", 35f, 45f),
        AUSTRALIA("Australia 3,5 × 4,5", 35f, 45f),
        CHINA("Tiongkok 3,3 × 4,8", 33f, 48f),
        MALAYSIA("Malaysia 3,5 × 5", 35f, 50f),
        SINGAPORE("Singapura 3,5 × 4,5", 35f, 45f),
        SAUDI("Arab Saudi/Umrah 4 × 6", 40f, 60f),
        CANADA("Kanada 5 × 7", 50f, 70f),
        INDIA("India 5,1 × 5,1", 51f, 51f),
    }

    enum class Bg(val label: String, val color: Int?) {
        RED("Merah", Color.rgb(200, 16, 30)),
        BLUE("Biru", Color.rgb(0, 82, 165)),
        WHITE("Putih", Color.WHITE),
        ORIGINAL("Asli", null),
    }

    private val segmenter by lazy {
        Segmentation.getClient(
            SelfieSegmenterOptions.Builder().setDetectorMode(SelfieSegmenterOptions.SINGLE_IMAGE_MODE).build()
        )
    }

    suspend fun mask(bmp: Bitmap): SegmentationMask = suspendCancellableCoroutine { cont ->
        segmenter.process(InputImage.fromBitmap(bmp, 0))
            .addOnSuccessListener { cont.resume(it) }
            .addOnFailureListener { cont.resumeWithException(it) }
    }

    /** Ganti latar memakai confidence mask (0..1, 1 = orang). */
    fun replaceBackground(src: Bitmap, m: SegmentationMask, bg: Int): Bitmap {
        val w = src.width; val h = src.height
        val px = IntArray(w * h)
        src.getPixels(px, 0, w, 0, 0, w, h)
        val buf = m.buffer
        buf.rewind()
        val mw = m.width; val mh = m.height
        val conf = FloatArray(mw * mh) { buf.float }
        val br = bg shr 16 and 0xff; val bgG = bg shr 8 and 0xff; val bb = bg and 0xff
        for (y in 0 until h) {
            val my = (y * mh / h).coerceIn(0, mh - 1)
            for (x in 0 until w) {
                val mx = (x * mw / w).coerceIn(0, mw - 1)
                var a = conf[my * mw + mx]
                a = ((a - 0.3f) / 0.4f).coerceIn(0f, 1f)
                val i = y * w + x
                val c = px[i]
                val r = ((c shr 16 and 0xff) * a + br * (1 - a)).roundToInt()
                val g = ((c shr 8 and 0xff) * a + bgG * (1 - a)).roundToInt()
                val b = ((c and 0xff) * a + bb * (1 - a)).roundToInt()
                px[i] = Color.rgb(r, g, b)
            }
        }
        val out = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        out.setPixels(px, 0, w, 0, 0, w, h)
        return out
    }

    /**
     * Potong sesuai rasio pas foto. zoom 1..2, offsetY -1..1 (geser naik/turun).
     * Hasil 300 dpi.
     */
    fun crop(src: Bitmap, size: Size, zoom: Float, offsetY: Float): Bitmap {
        val ratio = size.wMm / size.hMm
        var cw = src.width.toFloat()
        var ch = cw / ratio
        if (ch > src.height) { ch = src.height.toFloat(); cw = ch * ratio }
        cw /= zoom; ch /= zoom
        val cx = src.width / 2f
        val freeY = src.height - ch
        val top = (freeY * (0.35f + offsetY * 0.5f)).coerceIn(0f, freeY.coerceAtLeast(0f))
        val outW = (size.wMm / 25.4f * 300).roundToInt()
        val outH = (size.hMm / 25.4f * 300).roundToInt()
        val out = Bitmap.createBitmap(outW, outH, Bitmap.Config.ARGB_8888)
        Canvas(out).drawBitmap(
            src,
            Rect((cx - cw / 2).roundToInt(), top.roundToInt(), (cx + cw / 2).roundToInt(), (top + ch).roundToInt()),
            Rect(0, 0, outW, outH),
            Paint(Paint.FILTER_BITMAP_FLAG or Paint.ANTI_ALIAS_FLAG)
        )
        return out
    }

    /** Lembar cetak A4 300 dpi berisi beberapa salinan pas foto dengan garis potong. */
    fun sheet(photo: Bitmap, size: Size): Bitmap {
        val dpmm = 300 / 25.4f
        val pageW = (210 * dpmm).roundToInt()
        val pageH = (297 * dpmm).roundToInt()
        val out = Bitmap.createBitmap(pageW, pageH, Bitmap.Config.ARGB_8888)
        val c = Canvas(out)
        c.drawColor(Color.WHITE)
        val pw = size.wMm * dpmm
        val ph = size.hMm * dpmm
        val gap = 3 * dpmm
        val margin = 10 * dpmm
        val cols = ((pageW - 2 * margin + gap) / (pw + gap)).toInt().coerceAtLeast(1)
        val rows = (((pageH / 2f) - margin + gap) / (ph + gap)).toInt().coerceAtLeast(1) // setengah halaman
        val line = Paint().apply { color = Color.LTGRAY; strokeWidth = 2f; style = Paint.Style.STROKE }
        val paint = Paint(Paint.FILTER_BITMAP_FLAG)
        for (r in 0 until rows) for (col in 0 until cols) {
            val x = margin + col * (pw + gap)
            val y = margin + r * (ph + gap)
            val rect = RectF(x, y, x + pw, y + ph)
            c.drawBitmap(photo, null, rect, paint)
            c.drawRect(rect, line)
        }
        return out
    }
}
