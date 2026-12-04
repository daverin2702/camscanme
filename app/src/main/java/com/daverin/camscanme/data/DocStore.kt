package com.daverin.camscanme.data

import android.content.Context
import android.graphics.Bitmap
import android.net.Uri
import com.daverin.camscanme.util.BitmapUtils
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.UUID

data class ScanDoc(
    val id: String,
    val name: String,
    val created: Long,
    val updated: Long,
    val pages: List<String>,
    val tag: String = "",
)

/**
 * Penyimpanan dokumen lokal (offline). Setiap dokumen = folder berisi file JPEG per halaman,
 * daftar dokumen disimpan di index.json.
 */
class DocStore private constructor(private val context: Context) {

    private val root = File(context.filesDir, "docs").apply { mkdirs() }
    private val indexFile = File(root, "index.json")
    private val mutex = Mutex()

    private val _docs = MutableStateFlow<List<ScanDoc>>(emptyList())
    val docs: StateFlow<List<ScanDoc>> = _docs

    init {
        _docs.value = readIndex()
    }

    fun docDir(id: String) = File(root, id)
    fun pageFile(id: String, page: String) = File(docDir(id), page)
    fun get(id: String): ScanDoc? = _docs.value.firstOrNull { it.id == id }

    fun defaultName(prefix: String = "CamScanMe"): String {
        val fmt = SimpleDateFormat("yyyy-MM-dd HH.mm", Locale("in", "ID"))
        return "$prefix ${fmt.format(Date())}"
    }

    private fun readIndex(): List<ScanDoc> {
        if (!indexFile.exists()) return emptyList()
        return try {
            val arr = JSONArray(indexFile.readText())
            (0 until arr.length()).map { i ->
                val o = arr.getJSONObject(i)
                val p = o.getJSONArray("pages")
                ScanDoc(
                    id = o.getString("id"),
                    name = o.getString("name"),
                    created = o.getLong("created"),
                    updated = o.getLong("updated"),
                    pages = (0 until p.length()).map { p.getString(it) },
                    tag = o.optString("tag", ""),
                )
            }
        } catch (e: Exception) {
            emptyList()
        }
    }

    private fun writeIndex(list: List<ScanDoc>) {
        val arr = JSONArray()
        list.forEach { d ->
            arr.put(JSONObject().apply {
                put("id", d.id)
                put("name", d.name)
                put("created", d.created)
                put("updated", d.updated)
                put("pages", JSONArray(d.pages))
                put("tag", d.tag)
            })
        }
        val tmp = File(root, "index.json.tmp")
        tmp.writeText(arr.toString())
        tmp.renameTo(indexFile)
        _docs.value = list
    }

    private suspend fun update(block: (MutableList<ScanDoc>) -> Unit) = mutex.withLock {
        val list = _docs.value.toMutableList()
        block(list)
        writeIndex(list)
    }

    private fun newPageName() = "p_${System.currentTimeMillis()}_${UUID.randomUUID().toString().take(6)}.jpg"

    private fun saveBitmap(docId: String, bmp: Bitmap): String {
        val name = newPageName()
        val f = pageFile(docId, name)
        f.parentFile?.mkdirs()
        f.outputStream().use { bmp.compress(Bitmap.CompressFormat.JPEG, 92, it) }
        return name
    }

    private fun importUri(docId: String, uri: Uri): String? {
        val bmp = BitmapUtils.decodeUri(context, uri, BitmapUtils.MAX_SIDE) ?: return null
        return saveBitmap(docId, bmp).also { bmp.recycle() }
    }

    suspend fun createFromUris(uris: List<Uri>, name: String? = null, tag: String = ""): ScanDoc? =
        withContext(Dispatchers.IO) {
            if (uris.isEmpty()) return@withContext null
            val id = UUID.randomUUID().toString()
            docDir(id).mkdirs()
            val pages = uris.mapNotNull { importUri(id, it) }
            if (pages.isEmpty()) return@withContext null
            val now = System.currentTimeMillis()
            val doc = ScanDoc(id, name ?: defaultName(), now, now, pages, tag)
            update { it.add(0, doc) }
            doc
        }

    suspend fun createFromBitmaps(bitmaps: List<Bitmap>, name: String? = null, tag: String = ""): ScanDoc? =
        withContext(Dispatchers.IO) {
            if (bitmaps.isEmpty()) return@withContext null
            val id = UUID.randomUUID().toString()
            docDir(id).mkdirs()
            val pages = bitmaps.map { saveBitmap(id, it) }
            val now = System.currentTimeMillis()
            val doc = ScanDoc(id, name ?: defaultName(), now, now, pages, tag)
            update { it.add(0, doc) }
            doc
        }

    /**
     * Buka PDF yang sudah ada: setiap halaman dirender menjadi gambar sehingga bisa diedit
     * (tanda tangan, coretan, teks, filter, putar, hapus, urutkan) lalu diekspor ulang ke PDF.
     */
    suspend fun createFromPdf(uri: Uri, name: String?, onProgress: (Int, Int) -> Unit = { _, _ -> }): ScanDoc? =
        withContext(Dispatchers.IO) {
            val id = UUID.randomUUID().toString()
            docDir(id).mkdirs()
            val pages = mutableListOf<String>()
            try {
                PdfPages.render(context, uri) { i, total, bmp ->
                    onProgress(i + 1, total)
                    pages += saveBitmap(id, bmp)
                    bmp.recycle()
                }
            } catch (e: Exception) {
                docDir(id).deleteRecursively()
                throw e
            }
            if (pages.isEmpty()) { docDir(id).deleteRecursively(); return@withContext null }
            val now = System.currentTimeMillis()
            val doc = ScanDoc(id, name ?: defaultName("PDF"), now, now, pages, "pdf")
            update { it.add(0, doc) }
            doc
        }

    /** Sisipkan semua halaman dari PDF lain ke akhir dokumen. */
    suspend fun addPdfPages(docId: String, uri: Uri) = withContext(Dispatchers.IO) {
        val added = mutableListOf<String>()
        PdfPages.render(context, uri) { _, _, bmp ->
            added += saveBitmap(docId, bmp)
            bmp.recycle()
        }
        update { list ->
            val i = list.indexOfFirst { it.id == docId }
            if (i >= 0) list[i] = list[i].copy(pages = list[i].pages + added, updated = System.currentTimeMillis())
        }
    }

    /** Tambahkan halaman kosong putih (A4) di posisi tertentu. */
    suspend fun insertBlankPage(docId: String, at: Int) = withContext(Dispatchers.IO) {
        val bmp = Bitmap.createBitmap(1654, 2339, Bitmap.Config.ARGB_8888).apply { eraseColor(android.graphics.Color.WHITE) }
        val name = saveBitmap(docId, bmp)
        bmp.recycle()
        update { list ->
            val i = list.indexOfFirst { it.id == docId }
            if (i >= 0) {
                val pages = list[i].pages.toMutableList()
                pages.add(at.coerceIn(0, pages.size), name)
                list[i] = list[i].copy(pages = pages, updated = System.currentTimeMillis())
            }
        }
    }

    /** Buat dokumen kosong lalu isi halaman satu per satu dengan [appendBitmap] (hemat memori). */
    suspend fun createEmpty(name: String, tag: String = ""): ScanDoc = withContext(Dispatchers.IO) {
        val id = UUID.randomUUID().toString()
        docDir(id).mkdirs()
        val now = System.currentTimeMillis()
        val doc = ScanDoc(id, name, now, now, emptyList(), tag)
        update { it.add(0, doc) }
        doc
    }

    suspend fun appendBitmap(docId: String, bmp: Bitmap) = withContext(Dispatchers.IO) {
        val name = saveBitmap(docId, bmp)
        update { list ->
            val i = list.indexOfFirst { it.id == docId }
            if (i >= 0) list[i] = list[i].copy(pages = list[i].pages + name, updated = System.currentTimeMillis())
        }
    }

    /** Terapkan perubahan gambar ke semua halaman (filter massal, tanda air, dll.). */
    suspend fun transformAll(docId: String, onProgress: (Int, Int) -> Unit = { _, _ -> }, fn: (Bitmap) -> Bitmap) {
        val d = get(docId) ?: return
        d.pages.indices.forEach { i ->
            onProgress(i + 1, d.pages.size)
            val cur = get(docId) ?: return
            val name = cur.pages.getOrNull(i) ?: return@forEach
            val bmp = withContext(Dispatchers.IO) { BitmapUtils.decodeFile(pageFile(docId, name), BitmapUtils.MAX_SIDE) }
                ?: return@forEach
            val out = withContext(Dispatchers.Default) { fn(bmp) }
            replacePage(docId, i, out)
            if (out !== bmp) out.recycle()
            bmp.recycle()
        }
    }

    suspend fun addPages(docId: String, uris: List<Uri>) = withContext(Dispatchers.IO) {
        val added = uris.mapNotNull { importUri(docId, it) }
        update { list ->
            val i = list.indexOfFirst { it.id == docId }
            if (i >= 0) list[i] = list[i].copy(pages = list[i].pages + added, updated = System.currentTimeMillis())
        }
    }

    suspend fun replacePage(docId: String, index: Int, bmp: Bitmap) = withContext(Dispatchers.IO) {
        val name = saveBitmap(docId, bmp)
        var old: String? = null
        update { list ->
            val i = list.indexOfFirst { it.id == docId }
            if (i >= 0) {
                val pages = list[i].pages.toMutableList()
                if (index in pages.indices) {
                    old = pages[index]
                    pages[index] = name
                    list[i] = list[i].copy(pages = pages, updated = System.currentTimeMillis())
                }
            }
        }
        old?.let { pageFile(docId, it).delete() }
    }

    suspend fun deletePage(docId: String, index: Int) = withContext(Dispatchers.IO) {
        var removed: String? = null
        var docEmpty = false
        update { list ->
            val i = list.indexOfFirst { it.id == docId }
            if (i >= 0) {
                val pages = list[i].pages.toMutableList()
                if (index in pages.indices) {
                    removed = pages.removeAt(index)
                    list[i] = list[i].copy(pages = pages, updated = System.currentTimeMillis())
                    docEmpty = pages.isEmpty()
                }
            }
        }
        removed?.let { pageFile(docId, it).delete() }
        if (docEmpty) deleteDocs(listOf(docId))
    }

    suspend fun movePage(docId: String, from: Int, to: Int) = withContext(Dispatchers.IO) {
        update { list ->
            val i = list.indexOfFirst { it.id == docId }
            if (i >= 0) {
                val pages = list[i].pages.toMutableList()
                if (from in pages.indices && to in pages.indices) {
                    val p = pages.removeAt(from)
                    pages.add(to, p)
                    list[i] = list[i].copy(pages = pages, updated = System.currentTimeMillis())
                }
            }
        }
    }

    suspend fun rename(docId: String, name: String) = withContext(Dispatchers.IO) {
        update { list ->
            val i = list.indexOfFirst { it.id == docId }
            if (i >= 0) list[i] = list[i].copy(name = name.ifBlank { list[i].name }, updated = System.currentTimeMillis())
        }
    }

    suspend fun deleteDocs(ids: Collection<String>) = withContext(Dispatchers.IO) {
        update { list -> list.removeAll { it.id in ids } }
        ids.forEach { docDir(it).deleteRecursively() }
    }

    /** Gabungkan beberapa dokumen menjadi satu dokumen baru (urutan sesuai daftar). */
    suspend fun merge(ids: List<String>, name: String): ScanDoc? = withContext(Dispatchers.IO) {
        val sources = ids.mapNotNull { get(it) }
        if (sources.size < 2) return@withContext null
        val id = UUID.randomUUID().toString()
        docDir(id).mkdirs()
        val pages = mutableListOf<String>()
        sources.forEach { d ->
            d.pages.forEach { p ->
                val n = newPageName()
                pageFile(d.id, p).copyTo(pageFile(id, n), overwrite = true)
                pages += n
            }
        }
        val now = System.currentTimeMillis()
        val doc = ScanDoc(id, name, now, now, pages)
        update { it.add(0, doc) }
        doc
    }

    /** Salin dokumen (duplikat). */
    suspend fun duplicate(docId: String): ScanDoc? = withContext(Dispatchers.IO) {
        val d = get(docId) ?: return@withContext null
        val id = UUID.randomUUID().toString()
        docDir(id).mkdirs()
        val pages = d.pages.map { p ->
            val n = newPageName()
            pageFile(d.id, p).copyTo(pageFile(id, n), overwrite = true)
            n
        }
        val now = System.currentTimeMillis()
        val doc = d.copy(id = id, name = d.name + " (salinan)", created = now, updated = now, pages = pages)
        update { it.add(0, doc) }
        doc
    }

    /** Pisahkan halaman terpilih menjadi dokumen baru. */
    suspend fun extractPages(docId: String, indices: List<Int>): ScanDoc? = withContext(Dispatchers.IO) {
        val d = get(docId) ?: return@withContext null
        val chosen = indices.sorted().mapNotNull { d.pages.getOrNull(it) }
        if (chosen.isEmpty()) return@withContext null
        val id = UUID.randomUUID().toString()
        docDir(id).mkdirs()
        val pages = chosen.map { p ->
            val n = newPageName()
            pageFile(d.id, p).copyTo(pageFile(id, n), overwrite = true)
            n
        }
        val now = System.currentTimeMillis()
        val doc = ScanDoc(id, d.name + " (bagian)", now, now, pages)
        update { it.add(0, doc) }
        doc
    }

    fun totalSizeBytes(doc: ScanDoc): Long = doc.pages.sumOf { pageFile(doc.id, it).length() }

    companion object {
        @Volatile private var instance: DocStore? = null
        fun get(context: Context): DocStore =
            instance ?: synchronized(this) {
                instance ?: DocStore(context.applicationContext).also { instance = it }
            }
    }
}
