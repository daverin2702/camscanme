package com.daverin.camscanme.data

import android.content.Context
import com.daverin.camscanme.util.Ocr
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/**
 * Pencarian isi dokumen: teks setiap dokumen dikenali (OCR) di latar belakang,
 * disimpan di ocr.txt, sehingga kolom Cari juga menemukan kata di dalam dokumen.
 */
object SearchIndex {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private val mutex = Mutex()
    private val _texts = MutableStateFlow<Map<String, String>>(emptyMap())
    val texts: StateFlow<Map<String, String>> = _texts
    private val _progress = MutableStateFlow<String?>(null)
    val progress: StateFlow<String?> = _progress
    @Volatile private var started = false

    fun enabled(c: Context) = c.getSharedPreferences("settings", Context.MODE_PRIVATE).getBoolean("ocr_index", true)
    fun setEnabled(c: Context, v: Boolean) {
        c.getSharedPreferences("settings", Context.MODE_PRIVATE).edit().putBoolean("ocr_index", v).apply()
        if (v) kick(c)
    }

    fun start(context: Context) {
        if (started) return
        started = true
        val store = DocStore.get(context)
        scope.launch {
            store.docs.collect {
                delay(1500)
                kick(context)
            }
        }
    }

    fun kick(context: Context) {
        val app = context.applicationContext
        scope.launch { run(app) }
    }

    private suspend fun run(context: Context) = mutex.withLock {
        val store = DocStore.get(context)
        val map = HashMap<String, String>()
        val docs = store.docs.value
        // muat yang sudah ada
        docs.forEach { d -> store.ocrFile(d.id).takeIf { it.exists() }?.let { map[d.id] = it.readText() } }
        _texts.value = map.toMap()
        if (!enabled(context)) return@withLock
        val pending = docs.filter { !store.ocrFile(it.id).exists() && it.pages.isNotEmpty() }
        pending.forEachIndexed { i, d ->
            _progress.value = "Mengindeks teks ${i + 1}/${pending.size}"
            try {
                val text = Ocr.recognizeDoc(context, d, null)
                if (store.get(d.id)?.pages == d.pages) {
                    store.ocrFile(d.id).writeText(text)
                    map[d.id] = text
                    _texts.value = map.toMap()
                }
            } catch (e: Throwable) {
                // lewati dokumen yang gagal
            }
        }
        _progress.value = null
    }

    /** Cocokkan nama, tag, atau isi teks. Mengembalikan potongan teks yang cocok (atau null jika cocok di nama). */
    fun match(doc: ScanDoc, query: String): Pair<Boolean, String?> {
        if (query.isBlank()) return true to null
        if (doc.name.contains(query, true) || doc.tags.any { it.contains(query, true) }) return true to null
        val t = _texts.value[doc.id] ?: return false to null
        val i = t.indexOf(query, ignoreCase = true)
        if (i < 0) return false to null
        val start = (i - 25).coerceAtLeast(0)
        val end = (i + query.length + 35).coerceAtMost(t.length)
        return true to ("…" + t.substring(start, end).replace('\n', ' ') + "…")
    }
}
