package com.daverin.camscanme.util

import com.google.mlkit.common.model.DownloadConditions
import com.google.mlkit.nl.languageid.LanguageIdentification
import com.google.mlkit.nl.translate.TranslateLanguage
import com.google.mlkit.nl.translate.Translation
import com.google.mlkit.nl.translate.TranslatorOptions
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

/** Penerjemahan foto di perangkat (ML Kit). Model bahasa diunduh sekali (~30 MB), setelah itu offline. */
object Translate {
    val languages = listOf(
        "id" to "Indonesia", "en" to "Inggris", "ms" to "Melayu", "ar" to "Arab", "zh" to "Mandarin",
        "ja" to "Jepang", "ko" to "Korea", "nl" to "Belanda", "de" to "Jerman", "fr" to "Prancis",
        "es" to "Spanyol", "th" to "Thailand", "vi" to "Vietnam", "hi" to "Hindi", "ru" to "Rusia",
    )

    fun name(code: String) = languages.firstOrNull { it.first == code }?.second ?: code

    suspend fun detect(text: String): String = suspendCancellableCoroutine { cont ->
        LanguageIdentification.getClient().identifyLanguage(text.take(1000))
            .addOnSuccessListener { cont.resume(if (it == "und") "en" else it) }
            .addOnFailureListener { cont.resume("en") }
    }

    suspend fun translate(text: String, from: String, to: String): String {
        val src = TranslateLanguage.fromLanguageTag(from) ?: TranslateLanguage.ENGLISH
        val dst = TranslateLanguage.fromLanguageTag(to) ?: TranslateLanguage.INDONESIAN
        if (src == dst) return text
        val translator = Translation.getClient(
            TranslatorOptions.Builder().setSourceLanguage(src).setTargetLanguage(dst).build()
        )
        try {
            suspendCancellableCoroutine<Unit> { cont ->
                translator.downloadModelIfNeeded(DownloadConditions.Builder().build())
                    .addOnSuccessListener { cont.resume(Unit) }
                    .addOnFailureListener { cont.resumeWithException(it) }
            }
            val out = StringBuilder()
            for (para in text.split("\n")) {
                if (para.isBlank()) { out.append("\n"); continue }
                val t = suspendCancellableCoroutine<String> { cont ->
                    translator.translate(para)
                        .addOnSuccessListener { cont.resume(it) }
                        .addOnFailureListener { cont.resumeWithException(it) }
                }
                out.append(t).append("\n")
            }
            return out.toString().trim()
        } finally {
            translator.close()
        }
    }
}
