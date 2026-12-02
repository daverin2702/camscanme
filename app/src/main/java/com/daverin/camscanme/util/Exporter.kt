package com.daverin.camscanme.util

import android.content.ClipData
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.pdf.PdfDocument
import android.net.Uri
import androidx.core.content.FileProvider
import com.daverin.camscanme.data.DocStore
import com.daverin.camscanme.data.ScanDoc
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.OutputStream
import kotlin.math.min

enum class PdfPageSize(val label: String, val w: Int, val h: Int) {
    A4("A4", 595, 842),
    LETTER("Letter", 612, 792),
    LEGAL("Legal", 612, 1008),
    FIT("Sesuai gambar", 0, 0),
}

enum class PdfQuality(val label: String, val maxSide: Int) {
    SMALL("Kecil (hemat ukuran)", 1200),
    NORMAL("Standar", 1800),
    HIGH("Tinggi", 2600),
}

data class PdfOptions(
    val size: PdfPageSize = PdfPageSize.A4,
    val quality: PdfQuality = PdfQuality.NORMAL,
    val margin: Boolean = true,
    val pageNumbers: Boolean = false,
)

object Exporter {

    private fun exportDir(context: Context) = File(context.cacheDir, "exports").apply { mkdirs() }

    fun safeName(name: String) = name.replace(Regex("[\\\\/:*?\"<>|]"), "_").trim().ifBlank { "dokumen" }

    suspend fun writePdf(context: Context, doc: ScanDoc, out: OutputStream, opt: PdfOptions) =
        withContext(Dispatchers.IO) {
            val store = DocStore.get(context)
            val pdf = PdfDocument()
            val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
            val numPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.DKGRAY; textSize = 9f; textAlign = Paint.Align.CENTER
            }
            try {
                doc.pages.forEachIndexed { idx, p ->
                    val bmp = BitmapUtils.decodeFile(store.pageFile(doc.id, p), opt.quality.maxSide) ?: return@forEachIndexed
                    val (pw, ph) = if (opt.size == PdfPageSize.FIT) {
                        // 72 dpi; lebar halaman maksimum ~ A4
                        val scale = 595f / bmp.width
                        595 to (bmp.height * scale).toInt()
                    } else {
                        val landscape = bmp.width > bmp.height
                        if (landscape) opt.size.h to opt.size.w else opt.size.w to opt.size.h
                    }
                    val page = pdf.startPage(PdfDocument.PageInfo.Builder(pw, ph, idx + 1).create())
                    val canvas = page.canvas
                    canvas.drawColor(Color.WHITE)
                    val m = if (opt.margin && opt.size != PdfPageSize.FIT) 18f else 0f
                    val bottomExtra = if (opt.pageNumbers) 14f else 0f
                    val availW = pw - 2 * m
                    val availH = ph - 2 * m - bottomExtra
                    val s = min(availW / bmp.width, availH / bmp.height)
                    val dw = bmp.width * s
                    val dh = bmp.height * s
                    val left = (pw - dw) / 2f
                    val top = m + (availH - dh) / 2f
                    canvas.drawBitmap(bmp, Rect(0, 0, bmp.width, bmp.height), RectF(left, top, left + dw, top + dh), paint)
                    if (opt.pageNumbers) {
                        canvas.drawText("${idx + 1} / ${doc.pages.size}", pw / 2f, ph - 8f, numPaint)
                    }
                    pdf.finishPage(page)
                    bmp.recycle()
                }
                pdf.writeTo(out)
            } finally {
                pdf.close()
            }
        }

    suspend fun pdfFile(context: Context, doc: ScanDoc, opt: PdfOptions): File {
        val f = File(exportDir(context), safeName(doc.name) + ".pdf")
        f.outputStream().use { writePdf(context, doc, it, opt) }
        return f
    }

    fun uriFor(context: Context, f: File): Uri =
        FileProvider.getUriForFile(context, context.packageName + ".fileprovider", f)

    suspend fun jpgFiles(context: Context, doc: ScanDoc, indices: List<Int>? = null): List<File> =
        withContext(Dispatchers.IO) {
            val store = DocStore.get(context)
            val dir = exportDir(context)
            val base = safeName(doc.name)
            doc.pages.mapIndexedNotNull { i, p ->
                if (indices != null && i !in indices) return@mapIndexedNotNull null
                val f = File(dir, "${base}_${i + 1}.jpg")
                store.pageFile(doc.id, p).copyTo(f, overwrite = true)
                f
            }
        }

    fun textFile(context: Context, name: String, text: String): File =
        File(exportDir(context), safeName(name) + ".txt").apply { writeText(text) }

    fun share(context: Context, files: List<File>, mime: String, title: String = "Bagikan") {
        if (files.isEmpty()) return
        val uris = ArrayList(files.map { uriFor(context, it) })
        val intent = if (uris.size == 1) {
            Intent(Intent.ACTION_SEND).apply {
                type = mime
                putExtra(Intent.EXTRA_STREAM, uris[0])
                clipData = ClipData.newRawUri("", uris[0])
            }
        } else {
            Intent(Intent.ACTION_SEND_MULTIPLE).apply {
                type = mime
                putParcelableArrayListExtra(Intent.EXTRA_STREAM, uris)
            }
        }
        intent.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        context.startActivity(Intent.createChooser(intent, title).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    }

    fun shareText(context: Context, text: String) {
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_TEXT, text)
        }
        context.startActivity(Intent.createChooser(intent, "Bagikan teks").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    }

    suspend fun saveBitmapTo(context: Context, uri: Uri, bmp: Bitmap) = withContext(Dispatchers.IO) {
        context.contentResolver.openOutputStream(uri)?.use { bmp.compress(Bitmap.CompressFormat.JPEG, 95, it) }
    }
}
