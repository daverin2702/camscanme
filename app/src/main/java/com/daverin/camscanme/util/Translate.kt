package com.daverin.camscanme.util

import com.google.mlkit.common.model.DownloadConditions
import com.google.mlkit.nl.languageid.LanguageIdentification
import com.google.mlkit.nl.translate.TranslateLanguage
import com.google.mlkit.nl.translate.Translation
import com.google.mlkit.nl.translate.Translator
import com.google.mlkit.nl.translate.TranslatorOptions
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.util.concurrent.ConcurrentHashMap
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

/**
 * Penerjemah gratis, dua mesin:
 *  1. ML Kit di perangkat (gratis, cepat, offline setelah model bahasa ±30 MB diunduh sekali).
 *  2. MyMemory (api.mymemory.translated.net) - gratis online tanpa akun, dipakai bila ML Kit gagal
 *     atau bahasanya tidak didukung.
 */
object Translate {
    const val AUTO = "auto"

    val languages = listOf(
        "id" to "Indonesia", "en" to "Inggris", "ms" to "Melayu", "ar" to "Arab", "zh" to "Mandarin",
        "ja" to "Jepang", "ko" to "Korea", "nl" to "Belanda", "de" to "Jerman", "fr" to "Prancis",
        "es" to "Spanyol", "pt" to "Portugis", "it" to "Italia", "th" to "Thailand", "vi" to "Vietnam",
        "hi" to "Hindi", "ru" to "Rusia", "tr" to "Turki", "tl" to "Tagalog",
    )

    fun name(code: String) = if (code == AUTO) "Deteksi otomatis" else languages.firstOrNull { it.first == code }?.second ?: code

    enum class Engine(val label: String) { MLKIT("ML Kit (di perangkat)"), MYMEMORY("MyMemory (online)"), NONE("-") }

    data class Result(val text: String, val engine: Engine)

    private val translators = ConcurrentHashMap<String, Translator>()
    private val ready = ConcurrentHashMap.newKeySet<String>()
    private val cache = ConcurrentHashMap<String, String>()

    /** Deteksi bahasa; mengembalikan kode 2 huruf (default "en"). */
    suspend fun detect(text: String): String = suspendCancellableCoroutine { cont ->
        LanguageIdentification.getClient().identifyLanguage(text.take(1000))
            .addOnSuccessListener { code ->
                val c = code.substringBefore('-').lowercase()
                cont.resume(if (c == "und" || c.isBlank()) "en" else c)
            }
            .addOnFailureListener { cont.resume("en") }
    }

    /** Model ML Kit untuk pasangan bahasa sudah ada di HP? */
    fun isReady(from: String, to: String) = "$from>$to" in ready

    private suspend fun mlkit(text: String, from: String, to: String, downloadTimeoutMs: Long): String {
        val src = TranslateLanguage.fromLanguageTag(from) ?: error("Bahasa $from tidak didukung ML Kit")
        val dst = TranslateLanguage.fromLanguageTag(to) ?: error("Bahasa $to tidak didukung ML Kit")
        val key = "$src>$dst"
        val tr = translators.getOrPut(key) {
            Translation.getClient(TranslatorOptions.Builder().setSourceLanguage(src).setTargetLanguage(dst).build())
        }
        if (key !in ready) {
            withTimeout(downloadTimeoutMs) {
                suspendCancellableCoroutine<Unit> { cont ->
                    tr.downloadModelIfNeeded(DownloadConditions.Builder().build())
                        .addOnSuccessListener { cont.resume(Unit) }
                        .addOnFailureListener { cont.resumeWithException(it) }
                }
            }
            ready += key
        }
        val out = StringBuilder()
        for (para in text.split("\n")) {
            if (para.isBlank()) { out.append("\n"); continue }
            val t = suspendCancellableCoroutine<String> { cont ->
                tr.translate(para)
                    .addOnSuccessListener { cont.resume(it) }
                    .addOnFailureListener { cont.resumeWithException(it) }
            }
            out.append(t).append("\n")
        }
        return out.toString().trim()
    }

    /** MyMemory: gratis, maks ±500 karakter per permintaan, ±5000 karakter/hari tanpa akun. */
    suspend fun myMemory(text: String, from: String, to: String): String = withContext(Dispatchers.IO) {
        val chunks = mutableListOf<String>()
        val sb = StringBuilder()
        for (line in text.split("\n")) {
            if (sb.length + line.length > 450 && sb.isNotEmpty()) { chunks += sb.toString(); sb.clear() }
            if (line.length > 450) {
                line.chunked(450).forEach { chunks += it }
            } else {
                if (sb.isNotEmpty()) sb.append("\n")
                sb.append(line)
            }
        }
        if (sb.isNotEmpty()) chunks += sb.toString()
        chunks.joinToString("\n") { chunk ->
            if (chunk.isBlank()) return@joinToString chunk
            val url = URL(
                "https://api.mymemory.translated.net/get?q=" + URLEncoder.encode(chunk, "UTF-8") +
                    "&langpair=" + URLEncoder.encode("$from|$to", "UTF-8")
            )
            val con = url.openConnection() as HttpURLConnection
            con.connectTimeout = 12_000
            con.readTimeout = 15_000
            con.setRequestProperty("User-Agent", "CamScanMe/1.0 (Android)")
            val body = con.inputStream.bufferedReader().use { it.readText() }
            con.disconnect()
            val o = JSONObject(body)
            val status = o.optInt("responseStatus", 200)
            val t = o.optJSONObject("responseData")?.optString("translatedText").orEmpty()
            if (status != 200 || t.isBlank() || t.startsWith("MYMEMORY WARNING", true) || t.startsWith("QUERY LENGTH", true)) {
                error("MyMemory: ${o.optString("responseDetails").ifBlank { t }}")
            }
            android.text.Html.fromHtml(t, android.text.Html.FROM_HTML_MODE_LEGACY).toString()
        }
    }

    /**
     * Terjemahkan teks. from = kode bahasa atau AUTO.
     * Urutan: ML Kit -> MyMemory. Melempar error bila keduanya gagal.
     */
    suspend fun translate(text: String, from: String, to: String, downloadTimeoutMs: Long = 120_000): Result {
        if (text.isBlank()) return Result(text, Engine.NONE)
        val src = if (from == AUTO) detect(text) else from
        if (src == to) return Result(text, Engine.NONE)
        val ck = "$src>$to:$text"
        cache[ck]?.let { return Result(it, Engine.MLKIT) }
        val errors = mutableListOf<String>()
        try {
            val r = mlkit(text, src, to, downloadTimeoutMs)
            cache[ck] = r
            return Result(r, Engine.MLKIT)
        } catch (e: Throwable) {
            errors += "ML Kit: ${e.message ?: e.javaClass.simpleName}"
        }
        try {
            val r = myMemory(text, src, to)
            cache[ck] = r
            return Result(r, Engine.MYMEMORY)
        } catch (e: Throwable) {
            errors += e.message ?: e.javaClass.simpleName
        }
        error(errors.joinToString("; "))
    }

    /** Versi cepat untuk kamera realtime: hanya pakai model yang sudah siap, tanpa menunggu unduhan. */
    suspend fun translateLive(text: String, from: String, to: String): String? {
        if (text.isBlank() || from == to) return text
        val ck = "$from>$to:$text"
        cache[ck]?.let { return it }
        return try {
            val r = if (isReady(from, to) || TranslateLanguage.fromLanguageTag(from) != null) mlkit(text, from, to, 120_000)
            else myMemory(text, from, to)
            cache[ck] = r
            r
        } catch (e: Throwable) {
            try { myMemory(text, from, to).also { cache[ck] = it } } catch (e2: Throwable) { null }
        }
    }

    /** Unduh model bahasa di latar belakang (dipanggil saat membuka kamera Terjemahan). */
    suspend fun prepare(from: String, to: String): Boolean = try {
        mlkit("ok", from, to, 180_000); true
    } catch (e: Throwable) { false }
}
