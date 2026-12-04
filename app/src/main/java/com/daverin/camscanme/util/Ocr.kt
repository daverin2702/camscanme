package com.daverin.camscanme.util

import android.content.Context
import com.daverin.camscanme.data.DocStore
import com.daverin.camscanme.data.ScanDoc
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.Text
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.latin.TextRecognizerOptions
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

/** OCR offline (huruf Latin: Indonesia, Inggris, dll.) memakai ML Kit. */
object Ocr {
    private val recognizer by lazy { TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS) }

    suspend fun recognize(bmp: android.graphics.Bitmap): String = suspendCancellableCoroutine { cont ->
        recognizer.process(InputImage.fromBitmap(bmp, 0))
            .addOnSuccessListener { cont.resume(it.text) }
            .addOnFailureListener { cont.resumeWithException(it) }
    }

    suspend fun recognizeFull(bmp: android.graphics.Bitmap): Text = suspendCancellableCoroutine { cont ->
        recognizer.process(InputImage.fromBitmap(bmp, 0))
            .addOnSuccessListener { cont.resume(it) }
            .addOnFailureListener { cont.resumeWithException(it) }
    }

    /**
     * Susun hasil OCR menjadi tabel: baris dikelompokkan berdasar posisi vertikal,
     * lalu tiap potongan teks dalam satu baris menjadi satu sel (urut kiri ke kanan).
     */
    suspend fun recognizeTable(bmp: android.graphics.Bitmap): List<List<String>> {
        val t = recognizeFull(bmp)
        data class L(val text: String, val left: Int, val cy: Float, val h: Int)
        val lines = t.textBlocks.flatMap { b -> b.lines }.mapNotNull { l ->
            val r = l.boundingBox ?: return@mapNotNull null
            L(l.text, r.left, r.exactCenterY(), r.height())
        }.sortedBy { it.cy }
        val rows = mutableListOf<MutableList<L>>()
        for (l in lines) {
            val row = rows.lastOrNull()
            val rowCy = row?.map { it.cy }?.average()?.toFloat()
            if (row != null && rowCy != null && kotlin.math.abs(l.cy - rowCy) < l.h * 0.6f) row += l
            else rows += mutableListOf(l)
        }
        return rows.map { r -> r.sortedBy { it.left }.map { it.text } }
    }

    suspend fun recognizeDoc(context: Context, doc: ScanDoc, indices: List<Int>? = null): String {
        val store = DocStore.get(context)
        val sb = StringBuilder()
        doc.pages.forEachIndexed { i, p ->
            if (indices != null && i !in indices) return@forEachIndexed
            val bmp = withContext(Dispatchers.IO) { BitmapUtils.decodeFile(store.pageFile(doc.id, p), 2000) }
                ?: return@forEachIndexed
            val text = recognize(bmp)
            if (doc.pages.size > 1 && indices?.size != 1) sb.append("--- Halaman ${i + 1} ---\n")
            sb.append(text.trim()).append("\n\n")
        }
        return sb.toString().trim()
    }
}

/** Teks per halaman (untuk Ke Word) dan tabel per halaman (untuk Ke Excel). */
suspend fun Ocr.pagesText(context: Context, doc: ScanDoc): List<String> {
    val store = DocStore.get(context)
    return doc.pages.map { p ->
        val bmp = withContext(Dispatchers.IO) { BitmapUtils.decodeFile(store.pageFile(doc.id, p), 2000) }
        if (bmp == null) "" else recognize(bmp).also { bmp.recycle() }
    }
}

suspend fun Ocr.pagesTable(context: Context, doc: ScanDoc): List<List<List<String>>> {
    val store = DocStore.get(context)
    return doc.pages.map { p ->
        val bmp = withContext(Dispatchers.IO) { BitmapUtils.decodeFile(store.pageFile(doc.id, p), 2000) }
        if (bmp == null) emptyList() else recognizeTable(bmp).also { bmp.recycle() }
    }
}
