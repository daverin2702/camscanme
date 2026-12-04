package com.daverin.camscanme.data

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Color
import android.graphics.pdf.PdfRenderer
import android.net.Uri
import android.provider.OpenableColumns
import kotlin.math.max
import kotlin.math.roundToInt

/** Membaca halaman PDF yang sudah ada menjadi gambar (PdfRenderer bawaan Android). */
object PdfPages {
    private const val TARGET_LONG_SIDE = 2200f

    class PdfLockedException : Exception("PDF ini dikunci kata sandi. Buka kuncinya dulu, lalu coba lagi.")

    fun render(context: Context, uri: Uri, onPage: (index: Int, total: Int, bmp: Bitmap) -> Unit) {
        val pfd = context.contentResolver.openFileDescriptor(uri, "r")
            ?: throw IllegalStateException("File PDF tidak bisa dibuka")
        pfd.use { fd ->
            val renderer = try {
                PdfRenderer(fd)
            } catch (e: SecurityException) {
                throw PdfLockedException()
            }
            renderer.use { r ->
                val total = r.pageCount
                for (i in 0 until total) {
                    r.openPage(i).use { page ->
                        // skala agar sisi panjang ~2200px (setara ±190 dpi pada A4)
                        val scale = TARGET_LONG_SIDE / max(page.width, page.height)
                        val w = (page.width * scale).roundToInt().coerceAtLeast(1)
                        val h = (page.height * scale).roundToInt().coerceAtLeast(1)
                        val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
                        bmp.eraseColor(Color.WHITE)
                        page.render(bmp, null, null, PdfRenderer.Page.RENDER_MODE_FOR_PRINT)
                        onPage(i, total, bmp)
                    }
                }
            }
        }
    }

    fun displayName(context: Context, uri: Uri): String? = try {
        context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c ->
            if (c.moveToFirst()) c.getString(0)?.removeSuffix(".pdf")?.removeSuffix(".PDF") else null
        }
    } catch (e: Exception) {
        null
    }
}
