package com.daverin.camscanme.util

import android.app.Activity
import android.content.ClipData
import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Rect
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.CancellationSignal
import android.os.Environment
import android.os.ParcelFileDescriptor
import android.print.PageRange
import android.print.PrintAttributes
import android.print.PrintDocumentAdapter
import android.print.PrintDocumentInfo
import android.print.PrintManager
import android.provider.MediaStore
import androidx.core.content.FileProvider
import com.daverin.camscanme.data.DocStore
import com.daverin.camscanme.data.ScanDoc
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.io.OutputStream
import kotlin.math.min
import kotlin.math.roundToInt

enum class PdfPageSize(val label: String, val w: Int, val h: Int) {
    A4("A4", 595, 842),
    LETTER("Letter", 612, 792),
    LEGAL("Legal", 612, 1008),
    F4("F4 / Folio", 609, 935),
    FIT("Sesuai gambar", 0, 0),
}

enum class PdfQuality(val label: String, val maxSide: Int, val jpeg: Int) {
    SMALL("Kecil (kompres)", 1300, 55),
    NORMAL("Standar", 1900, 78),
    HIGH("Tinggi (HD)", 2600, 92),
}

data class PdfOptions(
    val size: PdfPageSize = PdfPageSize.A4,
    val quality: PdfQuality = PdfQuality.NORMAL,
    val margin: Boolean = true,
    val pageNumbers: Boolean = false,
    val password: String? = null,
)

object Exporter {

    fun exportDir(context: Context) = File(context.cacheDir, "exports").apply { mkdirs() }

    fun safeName(name: String) = name.replace(Regex("[\\\\/:*?\"<>|]"), "_").trim().ifBlank { "dokumen" }

    private fun jpegBytes(bmp: Bitmap, q: Int): ByteArray {
        val rgb = if (bmp.hasAlpha()) {
            Bitmap.createBitmap(bmp.width, bmp.height, Bitmap.Config.ARGB_8888).also {
                val c = Canvas(it); c.drawColor(Color.WHITE); c.drawBitmap(bmp, 0f, 0f, null)
            }
        } else bmp
        val bos = ByteArrayOutputStream()
        rgb.compress(Bitmap.CompressFormat.JPEG, q, bos)
        if (rgb !== bmp) rgb.recycle()
        return bos.toByteArray()
    }

    suspend fun writePdf(context: Context, doc: ScanDoc, out: OutputStream, opt: PdfOptions) =
        withContext(Dispatchers.IO) {
            val store = DocStore.get(context)
            val pages = ArrayList<PdfWriter.Page>()
            doc.pages.forEachIndexed { idx, p ->
                val bmp = BitmapUtils.decodeFile(store.pageFile(doc.id, p), opt.quality.maxSide) ?: return@forEachIndexed
                val jpg = jpegBytes(bmp, opt.quality.jpeg)
                val (pw, ph) = if (opt.size == PdfPageSize.FIT) {
                    595f to 595f * bmp.height / bmp.width
                } else {
                    val landscape = bmp.width > bmp.height
                    if (landscape) opt.size.h.toFloat() to opt.size.w.toFloat() else opt.size.w.toFloat() to opt.size.h.toFloat()
                }
                val m = if (opt.margin && opt.size != PdfPageSize.FIT) 18f else 0f
                val bottomExtra = if (opt.pageNumbers) 14f else 0f
                val availW = pw - 2 * m
                val availH = ph - 2 * m - bottomExtra
                val s = min(availW / bmp.width, availH / bmp.height)
                val dw = bmp.width * s
                val dh = bmp.height * s
                val x = (pw - dw) / 2f
                val y = m + bottomExtra + (availH - dh) / 2f
                pages += PdfWriter.Page(
                    jpg, bmp.width, bmp.height, pw, ph, x, y, dw, dh,
                    if (opt.pageNumbers) "${idx + 1} / ${doc.pages.size}" else null
                )
                bmp.recycle()
            }
            PdfWriter.write(out, pages, opt.password)
        }

    suspend fun pdfFile(context: Context, doc: ScanDoc, opt: PdfOptions): File {
        val f = File(exportDir(context), safeName(doc.name) + ".pdf")
        FileOutputStream(f).use { writePdf(context, doc, it, opt) }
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

    /** PDF ke Gambar Panjang: semua halaman disambung vertikal menjadi satu JPG. */
    suspend fun longImage(context: Context, doc: ScanDoc, width: Int = 1240): File = withContext(Dispatchers.IO) {
        val store = DocStore.get(context)
        val gap = 12
        val sizes = doc.pages.map { p ->
            val o = android.graphics.BitmapFactory.Options().apply { inJustDecodeBounds = true }
            android.graphics.BitmapFactory.decodeFile(store.pageFile(doc.id, p).absolutePath, o)
            if (o.outWidth <= 0) 0 else (o.outHeight * width.toFloat() / o.outWidth).roundToInt()
        }
        var total = sizes.sum() + gap * (doc.pages.size - 1)
        var w = width
        // batasi tinggi agar tidak kehabisan memori
        val maxH = 30000
        if (total > maxH) { val f = maxH.toFloat() / total; w = (width * f).roundToInt(); total = maxH }
        val out = Bitmap.createBitmap(w, total.coerceAtLeast(1), Bitmap.Config.ARGB_8888)
        val c = Canvas(out)
        c.drawColor(Color.rgb(230, 230, 230))
        val paint = Paint(Paint.FILTER_BITMAP_FLAG)
        var y = 0
        doc.pages.forEach { p ->
            val bmp = BitmapUtils.decodeFile(store.pageFile(doc.id, p), w * 2) ?: return@forEach
            val h = (bmp.height * w.toFloat() / bmp.width).roundToInt()
            c.drawBitmap(bmp, null, Rect(0, y, w, y + h), paint)
            y += h + gap
            bmp.recycle()
        }
        val f = File(exportDir(context), safeName(doc.name) + "_panjang.jpg")
        FileOutputStream(f).use { out.compress(Bitmap.CompressFormat.JPEG, 88, it) }
        out.recycle()
        f
    }

    suspend fun docxFile(context: Context, doc: ScanDoc): File {
        val text = Ocr.pagesText(context, doc)
        val f = File(exportDir(context), safeName(doc.name) + ".docx")
        withContext(Dispatchers.IO) { FileOutputStream(f).use { OfficeExport.docx(it, text, null) } }
        return f
    }

    suspend fun xlsxFile(context: Context, doc: ScanDoc): File {
        val tables = Ocr.pagesTable(context, doc)
        val names = tables.indices.map { "Halaman ${it + 1}" }
        val f = File(exportDir(context), safeName(doc.name) + ".xlsx")
        withContext(Dispatchers.IO) { FileOutputStream(f).use { OfficeExport.xlsx(it, names, tables) } }
        return f
    }

    suspend fun pptxFile(context: Context, doc: ScanDoc): File = withContext(Dispatchers.IO) {
        val store = DocStore.get(context)
        val jpgs = ArrayList<ByteArray>()
        val sizes = ArrayList<IntArray>()
        doc.pages.forEach { p ->
            val bmp = BitmapUtils.decodeFile(store.pageFile(doc.id, p), 2000) ?: return@forEach
            jpgs += jpegBytes(bmp, 85)
            sizes += intArrayOf(bmp.width, bmp.height)
            bmp.recycle()
        }
        val f = File(exportDir(context), safeName(doc.name) + ".pptx")
        FileOutputStream(f).use { OfficeExport.pptx(it, jpgs, sizes) }
        f
    }

    fun textFile(context: Context, name: String, text: String): File =
        File(exportDir(context), safeName(name) + ".txt").apply { writeText(text) }

    fun mimeOf(f: File): String = when (f.extension.lowercase()) {
        "pdf" -> "application/pdf"
        "docx" -> "application/vnd.openxmlformats-officedocument.wordprocessingml.document"
        "xlsx" -> "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet"
        "pptx" -> "application/vnd.openxmlformats-officedocument.presentationml.presentation"
        "jpg", "jpeg" -> "image/jpeg"
        "png" -> "image/png"
        "txt" -> "text/plain"
        else -> "application/octet-stream"
    }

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

    /** Buka file di aplikasi lain (Word, Excel, pembaca PDF, galeri). Mengembalikan false jika tidak ada aplikasinya. */
    fun open(context: Context, f: File): Boolean = try {
        val i = Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(uriFor(context, f), mimeOf(f))
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(i)
        true
    } catch (e: Exception) {
        false
    }

    fun shareText(context: Context, text: String) {
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_TEXT, text)
        }
        context.startActivity(Intent.createChooser(intent, "Bagikan teks").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    }

    /** Simpan gambar ke Galeri (Pictures/CamScanMe). Android 10+; versi lama mengembalikan false. */
    fun saveToGallery(context: Context, f: File): Boolean {
        if (Build.VERSION.SDK_INT < 29) return false
        return try {
            val values = ContentValues().apply {
                put(MediaStore.Images.Media.DISPLAY_NAME, f.name)
                put(MediaStore.Images.Media.MIME_TYPE, "image/jpeg")
                put(MediaStore.Images.Media.RELATIVE_PATH, Environment.DIRECTORY_PICTURES + "/CamScanMe")
            }
            val uri = context.contentResolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values) ?: return false
            context.contentResolver.openOutputStream(uri)?.use { o -> FileInputStream(f).use { it.copyTo(o) } }
            true
        } catch (e: Exception) {
            false
        }
    }

    fun copyTo(context: Context, f: File, uri: Uri) {
        context.contentResolver.openOutputStream(uri)?.use { o -> FileInputStream(f).use { it.copyTo(o) } }
    }

    /** Cetak lewat layanan cetak Android (printer Wi-Fi, Bluetooth, atau Simpan sebagai PDF). */
    fun print(activity: Activity, pdf: File, jobName: String) {
        val pm = activity.getSystemService(Context.PRINT_SERVICE) as PrintManager
        val adapter = object : PrintDocumentAdapter() {
            override fun onLayout(
                oldAttributes: PrintAttributes?, newAttributes: PrintAttributes?,
                cancellationSignal: CancellationSignal?, callback: LayoutResultCallback, extras: Bundle?
            ) {
                if (cancellationSignal?.isCanceled == true) { callback.onLayoutCancelled(); return }
                callback.onLayoutFinished(
                    PrintDocumentInfo.Builder(safeName(jobName) + ".pdf")
                        .setContentType(PrintDocumentInfo.CONTENT_TYPE_DOCUMENT).build(),
                    true
                )
            }

            override fun onWrite(
                pages: Array<out PageRange>?, destination: ParcelFileDescriptor,
                cancellationSignal: CancellationSignal?, callback: WriteResultCallback
            ) {
                try {
                    FileInputStream(pdf).use { input ->
                        FileOutputStream(destination.fileDescriptor).use { input.copyTo(it) }
                    }
                    callback.onWriteFinished(arrayOf(PageRange.ALL_PAGES))
                } catch (e: Exception) {
                    callback.onWriteFailed(e.message)
                }
            }
        }
        pm.print(jobName, adapter, null)
    }
}
