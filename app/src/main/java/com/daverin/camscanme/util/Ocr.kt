package com.daverin.camscanme.util

import android.content.Context
import com.daverin.camscanme.data.DocStore
import com.daverin.camscanme.data.ScanDoc
import com.google.mlkit.vision.common.InputImage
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
