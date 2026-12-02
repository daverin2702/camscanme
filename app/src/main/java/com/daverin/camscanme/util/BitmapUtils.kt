package com.daverin.camscanme.util

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Rect
import android.graphics.RectF
import android.media.ExifInterface
import android.net.Uri
import java.io.File
import kotlin.math.max
import kotlin.math.roundToInt

object BitmapUtils {
    const val MAX_SIDE = 2600

    private fun sampleSize(w: Int, h: Int, maxSide: Int): Int {
        var s = 1
        while (max(w, h) / (s * 2) >= maxSide) s *= 2
        return s
    }

    fun decodeUri(context: Context, uri: Uri, maxSide: Int): Bitmap? = try {
        val cr = context.contentResolver
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        cr.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, bounds) }
        val opts = BitmapFactory.Options().apply {
            inSampleSize = sampleSize(bounds.outWidth, bounds.outHeight, maxSide)
        }
        val bmp = cr.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, opts) }
        val rotation = try {
            cr.openInputStream(uri)?.use { exifRotation(ExifInterface(it)) } ?: 0
        } catch (e: Exception) { 0 }
        bmp?.let { scaleDown(rotate(it, rotation), maxSide) }
    } catch (e: Exception) {
        null
    }

    fun decodeFile(file: File, maxSide: Int): Bitmap? = try {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(file.absolutePath, bounds)
        val opts = BitmapFactory.Options().apply {
            inSampleSize = sampleSize(bounds.outWidth, bounds.outHeight, maxSide)
            inMutable = false
        }
        BitmapFactory.decodeFile(file.absolutePath, opts)?.let { scaleDown(it, maxSide) }
    } catch (e: Throwable) {
        null
    }

    private fun exifRotation(exif: ExifInterface): Int =
        when (exif.getAttributeInt(ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_NORMAL)) {
            ExifInterface.ORIENTATION_ROTATE_90 -> 90
            ExifInterface.ORIENTATION_ROTATE_180 -> 180
            ExifInterface.ORIENTATION_ROTATE_270 -> 270
            else -> 0
        }

    fun scaleDown(src: Bitmap, maxSide: Int): Bitmap {
        val m = max(src.width, src.height)
        if (m <= maxSide) return src
        val f = maxSide.toFloat() / m
        val out = Bitmap.createScaledBitmap(src, (src.width * f).roundToInt(), (src.height * f).roundToInt(), true)
        if (out !== src) src.recycle()
        return out
    }

    fun rotate(src: Bitmap, degrees: Int): Bitmap {
        val d = ((degrees % 360) + 360) % 360
        if (d == 0) return src
        val m = Matrix().apply { postRotate(d.toFloat()) }
        return Bitmap.createBitmap(src, 0, 0, src.width, src.height, m, true)
    }

    /**
     * Mode Kartu ID: sisi depan & belakang ditempatkan di satu halaman A4 (rasio 210x297),
     * seperti fitur ID Card pada aplikasi pemindai.
     */
    fun composeIdCard(front: Bitmap, back: Bitmap?): Bitmap {
        val w = 2100
        val h = 2970
        val out = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val c = Canvas(out)
        c.drawColor(Color.WHITE)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
        val cardW = w * 0.62f
        fun place(b: Bitmap, centerY: Float) {
            val ratio = b.height.toFloat() / b.width
            var dw = cardW
            var dh = dw * ratio
            val maxH = h * 0.38f
            if (dh > maxH) { dh = maxH; dw = dh / ratio }
            val left = (w - dw) / 2f
            val top = centerY - dh / 2f
            c.drawBitmap(b, Rect(0, 0, b.width, b.height), RectF(left, top, left + dw, top + dh), paint)
        }
        if (back != null) {
            place(front, h * 0.27f)
            place(back, h * 0.70f)
        } else {
            place(front, h * 0.33f)
        }
        return out
    }
}
