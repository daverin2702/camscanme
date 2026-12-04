package com.daverin.camscanme.ui

import android.app.Activity
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AccountBox
import androidx.compose.material.icons.filled.Apps
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.AutoFixHigh
import androidx.compose.material.icons.filled.AutoStories
import androidx.compose.material.icons.filled.Badge
import androidx.compose.material.icons.filled.BrandingWatermark
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.material.icons.filled.CheckBox
import androidx.compose.material.icons.filled.CheckBoxOutlineBlank
import androidx.compose.material.icons.filled.Collections
import androidx.compose.material.icons.filled.Compress
import androidx.compose.material.icons.filled.ContentCut
import androidx.compose.material.icons.filled.Dashboard
import androidx.compose.material.icons.filled.DocumentScanner
import androidx.compose.material.icons.filled.Draw
import androidx.compose.material.icons.filled.Face
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.Functions
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.Layers
import androidx.compose.material.icons.filled.LayersClear
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.PhotoLibrary
import androidx.compose.material.icons.filled.PictureAsPdf
import androidx.compose.material.icons.filled.Print
import androidx.compose.material.icons.filled.QrCodeScanner
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.Slideshow
import androidx.compose.material.icons.filled.SwapVert
import androidx.compose.material.icons.filled.Tag
import androidx.compose.material.icons.filled.TextFields
import androidx.compose.material.icons.filled.Translate
import androidx.compose.material.icons.filled.ViewDay
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import coil.compose.AsyncImage
import com.daverin.camscanme.data.DocStore
import com.daverin.camscanme.data.PdfPages
import com.daverin.camscanme.data.Prefs
import com.daverin.camscanme.util.BitmapUtils
import com.daverin.camscanme.util.Exporter
import com.daverin.camscanme.util.IdPhoto
import com.daverin.camscanme.util.ImageFilters
import com.daverin.camscanme.util.PdfQuality
import com.daverin.camscanme.util.ScanFilter
import com.google.mlkit.vision.codescanner.GmsBarcodeScanning
import com.google.mlkit.vision.segmentation.SegmentationMask
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private val cBlue = Color(0xFF5B8DEF)
private val cTeal = Color(0xFF3CC4A4)
private val cOrange = Color(0xFFF0703C)
private val cRed = Color(0xFFE8553F)
private val cGreen = Color(0xFF4CAF50)
private val cSky = Color(0xFF41A8E0)
private val cPurple = Color(0xFF8E7CF0)

enum class ToolId(val label: String, val icon: ImageVector, val tint: Color, val letter: String? = null) {
    SCAN("Scan", Icons.Filled.DocumentScanner, cTeal),
    PDF_TOOLS("Alat PDF", Icons.Filled.PictureAsPdf, cRed),
    IMPORT_IMAGE("Impor Gambar", Icons.Filled.Image, cBlue),
    IMPORT_FILE("Impor File", Icons.Filled.FolderOpen, cBlue),
    ID_CARD("Kartu ID", Icons.Filled.Badge, cTeal),
    SIGN("Tanda tangani", Icons.Filled.Draw, cTeal),
    QR("Scan Kode QR", Icons.Filled.QrCodeScanner, cTeal),
    ALL("Semua", Icons.Filled.Apps, cBlue),

    EXTRACT_TEXT("Ekstrak Teks", Icons.Filled.TextFields, cTeal),
    ID_PHOTO("Pas Foto", Icons.Filled.AccountBox, cBlue),
    FORMULA("Rumus", Icons.Filled.Functions, cTeal),
    TRANSLATE("Penerjemahan foto", Icons.Filled.Translate, cBlue),
    BOOK("Buku", Icons.Filled.AutoStories, cSky),
    SLIDE("Slide", Icons.Filled.Slideshow, cOrange),
    WHITEBOARD("Papan Tulis", Icons.Filled.Dashboard, cSky),
    TIMESTAMP("Stempel waktu", Icons.Filled.Schedule, cBlue),

    TO_WORD("Ke Word", Icons.Filled.TextFields, cBlue, "W"),
    TO_EXCEL("Ke Excel", Icons.Filled.TextFields, cGreen, "X"),
    TO_PPT("Ke PPT", Icons.Filled.TextFields, cOrange, "P"),
    PDF_TO_IMG("PDF ke Gambar", Icons.Filled.Collections, cTeal),
    PDF_TO_LONG("PDF ke Gambar Panjang", Icons.Filled.ViewDay, cSky),

    WATERMARK("Tambah Tanda Air", Icons.Filled.BrandingWatermark, cBlue),
    SMART_ERASE("Hapus Cerdas", Icons.Filled.AutoFixHigh, cGreen),
    REMOVE_MARKS("Hapus Penanda", Icons.Filled.LayersClear, cBlue),
    RESTORE_PHOTO("Pulihkan Foto", Icons.Filled.Face, cRed),
    MERGE("Gabungkan File", Icons.Filled.Layers, cSky),
    SPLIT("Pisah Halaman PDF", Icons.Filled.ContentCut, cBlue),
    REORDER("Urutkan Ulang Halaman", Icons.Filled.SwapVert, cBlue),
    LOCK("Kunci", Icons.Filled.Lock, cGreen),
    COMPRESS("Kompres", Icons.Filled.Compress, cBlue),

    SOLVER("Solver", Icons.Filled.AutoAwesome, cTeal),
    COUNT("CountCam", Icons.Filled.Tag, cSky),
    PRINT("Cetak", Icons.Filled.Print, cTeal),
}

/** Navigasi yang dibutuhkan alat-alat. */
interface Nav {
    fun openDoc(id: String, select: Boolean = false)
    fun openEdit(id: String, index: Int, tool: String? = null)
    fun openOcr(id: String, mode: String)
    fun openPdfTools()
    fun openReorder(id: String)
    fun openCount(path: String)
    fun openTab(tab: Int)
}

class ToolRunner(
    val exec: (ToolId, String?) -> Unit,
    val sharePdf: (String) -> Unit,
) {
    operator fun invoke(tool: ToolId) = exec(tool, null)
}

private val DOC_TOOLS = setOf(
    ToolId.SIGN, ToolId.SMART_ERASE, ToolId.TO_WORD, ToolId.TO_EXCEL, ToolId.TO_PPT, ToolId.PDF_TO_IMG,
    ToolId.PDF_TO_LONG, ToolId.WATERMARK, ToolId.REMOVE_MARKS, ToolId.SPLIT, ToolId.REORDER, ToolId.LOCK,
    ToolId.COMPRESS, ToolId.PRINT, ToolId.MERGE,
)
private val PHOTO_TOOLS = setOf(ToolId.ID_PHOTO, ToolId.RESTORE_PHOTO, ToolId.TIMESTAMP, ToolId.COUNT)

@Composable
fun rememberToolRunner(nav: Nav): ToolRunner {
    val context = LocalContext.current
    val store = remember { DocStore.get(context) }
    val scope = rememberCoroutineScope()
    val scanner = rememberScanLauncher()

    var busy by remember { mutableStateOf<String?>(null) }
    var pickFor by remember { mutableStateOf<ToolId?>(null) }
    var photoFor by remember { mutableStateOf<ToolId?>(null) }       // pilih kamera / galeri
    var photoTarget by remember { mutableStateOf<ToolId?>(null) }    // alat yang menunggu foto
    var exportFile by remember { mutableStateOf<File?>(null) }
    var qrResult by remember { mutableStateOf<String?>(null) }
    var watermarkFor by remember { mutableStateOf<String?>(null) }
    var passwordFor by remember { mutableStateOf<String?>(null) }
    var pdfOptionsFor by remember { mutableStateOf<Pair<String, ToolId>?>(null) }
    var mergeIds by remember { mutableStateOf<List<String>?>(null) }
    var idPhotoSrc by remember { mutableStateOf<Bitmap?>(null) }
    var cameraFile by remember { mutableStateOf<File?>(null) }
    var saveFile by remember { mutableStateOf<File?>(null) }

    fun toast(m: String) = Toast.makeText(context, m, Toast.LENGTH_LONG).show()

    suspend fun <T> work(msg: String, block: suspend () -> T): T? {
        busy = msg
        return try {
            block()
        } catch (e: Throwable) {
            toast("Gagal: ${e.message ?: e.javaClass.simpleName}")
            null
        } finally {
            busy = null
        }
    }

    fun prefix() = Prefs.namePrefix(context)

    // ---------- aksi pada dokumen yang sudah ada ----------
    fun onDoc(tool: ToolId, id: String) {
        val doc = store.get(id) ?: return
        when (tool) {
            ToolId.SIGN -> nav.openEdit(id, 0, "sign")
            ToolId.SMART_ERASE -> nav.openEdit(id, 0, "erase")
            ToolId.TO_WORD -> scope.launch {
                work("Mengenali teks & membuat Word…") { Exporter.docxFile(context, doc) }?.let { exportFile = it }
            }
            ToolId.TO_EXCEL -> scope.launch {
                work("Mengenali tabel & membuat Excel…") { Exporter.xlsxFile(context, doc) }?.let { exportFile = it }
            }
            ToolId.TO_PPT -> scope.launch {
                work("Membuat PowerPoint…") { Exporter.pptxFile(context, doc) }?.let { exportFile = it }
            }
            ToolId.PDF_TO_IMG -> scope.launch {
                val files = work("Menyimpan gambar…") { Exporter.jpgFiles(context, doc) } ?: return@launch
                val ok = withContext(Dispatchers.IO) { files.all { Exporter.saveToGallery(context, it) } }
                if (ok) toast("${files.size} gambar disimpan ke Galeri (Pictures/CamScanMe)")
                else Exporter.share(context, files, "image/jpeg", "Simpan / bagikan gambar")
            }
            ToolId.PDF_TO_LONG -> scope.launch {
                val f = work("Menyambung halaman…") { Exporter.longImage(context, doc) } ?: return@launch
                if (withContext(Dispatchers.IO) { Exporter.saveToGallery(context, f) }) toast("Gambar panjang disimpan ke Galeri")
                exportFile = f
            }
            ToolId.WATERMARK -> watermarkFor = id
            ToolId.REMOVE_MARKS -> scope.launch {
                work("Menghapus coretan…") {
                    store.transformAll(id, { i, n -> busy = "Menghapus coretan… $i/$n" }) { ImageFilters.removeMarks(it) }
                }
                nav.openDoc(id)
            }
            ToolId.SPLIT -> { toast("Pilih halaman, lalu tekan Pisahkan"); nav.openDoc(id, select = true) }
            ToolId.REORDER -> nav.openReorder(id)
            ToolId.LOCK -> passwordFor = id
            ToolId.COMPRESS -> pdfOptionsFor = id to ToolId.COMPRESS
            ToolId.PRINT -> scope.launch {
                val f = work("Menyiapkan cetak…") { Exporter.pdfFile(context, doc, Prefs.pdfDefaults(context)) } ?: return@launch
                (context as? Activity)?.let { Exporter.print(it, f, doc.name) }
            }
            else -> nav.openDoc(id)
        }
    }

    // ---------- hasil foto ----------
    fun onPhoto(tool: ToolId, uri: Uri) {
        scope.launch {
            when (tool) {
                ToolId.ID_PHOTO -> {
                    idPhotoSrc = work("Memuat foto…") {
                        withContext(Dispatchers.IO) { BitmapUtils.decodeUri(context, uri, 1600) }
                    }
                }
                ToolId.RESTORE_PHOTO -> {
                    val doc = work("Memulihkan foto…") {
                        val b = withContext(Dispatchers.IO) { BitmapUtils.decodeUri(context, uri, 2400) } ?: error("Foto tidak terbaca")
                        val out = withContext(Dispatchers.Default) { ImageFilters.restorePhoto(b) }
                        store.createFromBitmaps(listOf(out), store.defaultName("Foto Pulih"), "photo")
                    }
                    doc?.let { nav.openDoc(it.id) }
                }
                ToolId.TIMESTAMP -> {
                    val doc = work("Menambahkan stempel waktu…") {
                        val b = withContext(Dispatchers.IO) { BitmapUtils.decodeUri(context, uri, 2600) } ?: error("Foto tidak terbaca")
                        val now = Date()
                        val lines = listOf(
                            SimpleDateFormat("EEEE, dd MMMM yyyy", Locale("in", "ID")).format(now),
                            SimpleDateFormat("HH:mm:ss", Locale.US).format(now),
                        )
                        val out = withContext(Dispatchers.Default) { ImageFilters.stampTimestamp(b, lines) }
                        store.createFromBitmaps(listOf(out), store.defaultName("Stempel waktu"), "photo")
                    }
                    doc?.let { nav.openDoc(it.id) }
                }
                ToolId.COUNT -> {
                    val f = work("Memuat foto…") {
                        withContext(Dispatchers.IO) {
                            val dst = File(Exporter.exportDir(context), "countcam_${System.currentTimeMillis()}.jpg")
                            context.contentResolver.openInputStream(uri)?.use { i -> dst.outputStream().use { i.copyTo(it) } }
                            dst
                        }
                    }
                    f?.let { nav.openCount(it.absolutePath) }
                }
                else -> {}
            }
        }
    }

    // ---------- launcher ----------
    val gallery = rememberGalleryPicker { uris ->
        scope.launch {
            val doc = work("Mengimpor gambar…") { store.createFromUris(uris, store.defaultName(prefix())) }
            doc?.let { nav.openDoc(it.id) }
        }
    }
    val singlePhoto = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        val t = photoTarget
        photoTarget = null
        if (uri != null && t != null) onPhoto(t, uri)
    }
    val camera = rememberLauncherForActivityResult(ActivityResultContracts.TakePicture()) { ok ->
        val t = photoTarget
        val f = cameraFile
        photoTarget = null
        if (ok && t != null && f != null) onPhoto(t, Uri.fromFile(f))
    }

    suspend fun importFiles(uris: List<Uri>): String? {
        var lastId: String? = null
        val images = mutableListOf<Uri>()
        for (u in uris) {
            val type = context.contentResolver.getType(u) ?: ""
            if (type == "application/pdf" || u.toString().endsWith(".pdf", true)) {
                val d = store.createFromPdf(u, PdfPages.displayName(context, u)) { i, n -> busy = "Membuka PDF… $i/$n" }
                if (d != null) lastId = d.id
            } else images += u
        }
        if (images.isNotEmpty()) store.createFromUris(images, store.defaultName(prefix()))?.let { lastId = it.id }
        return lastId
    }

    val filePicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenMultipleDocuments()) { uris ->
        if (uris.isNotEmpty()) scope.launch {
            val id = work("Mengimpor file…") { importFiles(uris) }
            id?.let { nav.openDoc(it) }
        }
    }
    // PDF dari perangkat untuk alat yang butuh dokumen
    var pdfThenTool by remember { mutableStateOf<ToolId?>(null) }
    val pdfForTool = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        val t = pdfThenTool
        pdfThenTool = null
        if (uri != null && t != null) scope.launch {
            val d = work("Membuka PDF…") {
                store.createFromPdf(uri, PdfPages.displayName(context, uri)) { i, n -> busy = "Membuka PDF… $i/$n" }
            }
            if (d != null) {
                if (t == ToolId.MERGE) pickFor = ToolId.MERGE else onDoc(t, d.id)
            }
        }
    }
    val saveLauncher = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { res ->
        val f = saveFile
        saveFile = null
        val uri = res.data?.data
        if (res.resultCode == Activity.RESULT_OK && uri != null && f != null) scope.launch {
            work("Menyimpan…") { withContext(Dispatchers.IO) { Exporter.copyTo(context, f, uri) } }
            toast("Tersimpan")
        }
    }

    fun scanThen(limit: Int, prefixName: String, tag: String = "", after: suspend (String) -> Unit) {
        scanner.launch(limit) { uris ->
            scope.launch {
                val doc = work("Menyimpan dokumen…") { store.createFromUris(uris, store.defaultName(prefixName), tag) }
                if (doc != null) after(doc.id)
            }
        }
    }

    fun scanFiltered(prefixName: String, tag: String, filter: ScanFilter) = scanThen(100, prefixName, tag) { id ->
        work("Menerapkan filter…") {
            store.transformAll(id, { i, n -> busy = "Menerapkan filter… $i/$n" }) { ImageFilters.applyFilter(it, filter) }
        }
        nav.openDoc(id)
    }

    fun run(tool: ToolId, docId: String?) {
        if (docId != null && tool in DOC_TOOLS && tool != ToolId.MERGE) { onDoc(tool, docId); return }
        when (tool) {
            ToolId.SCAN -> scanThen(100, prefix()) { nav.openDoc(it) }
            ToolId.PDF_TOOLS -> nav.openPdfTools()
            ToolId.IMPORT_IMAGE -> gallery()
            ToolId.IMPORT_FILE -> filePicker.launch(arrayOf("application/pdf", "image/*"))
            ToolId.ALL -> nav.openTab(2)
            ToolId.QR -> GmsBarcodeScanning.getClient(context).startScan()
                .addOnSuccessListener { qrResult = it.rawValue ?: it.displayValue ?: "" }
                .addOnFailureListener { toast("Pemindai QR belum siap: ${it.message ?: ""}") }
            ToolId.ID_CARD -> scanner.launch(2) { uris ->
                scope.launch {
                    val doc = work("Membuat halaman kartu ID…") {
                        val bitmaps = withContext(Dispatchers.IO) { uris.mapNotNull { BitmapUtils.decodeUri(context, it, 1800) } }
                        if (bitmaps.isEmpty()) error("Gambar tidak terbaca")
                        val page = withContext(Dispatchers.Default) { BitmapUtils.composeIdCard(bitmaps[0], bitmaps.getOrNull(1)) }
                        store.createFromBitmaps(listOf(page), store.defaultName("Kartu ID"), "id")
                    }
                    doc?.let { nav.openDoc(it.id) }
                }
            }
            ToolId.EXTRACT_TEXT -> scanThen(5, "Teks") { nav.openOcr(it, "text") }
            ToolId.FORMULA, ToolId.SOLVER -> scanThen(1, "Rumus", "math") { nav.openOcr(it, "solve") }
            ToolId.TRANSLATE -> scanThen(5, "Terjemahan") { nav.openOcr(it, "translate") }
            ToolId.BOOK -> scanner.launch(100) { uris ->
                scope.launch {
                    val doc = work("Memisahkan halaman buku…") {
                        val d = store.createEmpty(store.defaultName("Buku"), "book")
                        uris.forEachIndexed { i, u ->
                            busy = "Memisahkan halaman buku… ${i + 1}/${uris.size}"
                            val b = withContext(Dispatchers.IO) { BitmapUtils.decodeUri(context, u, BitmapUtils.MAX_SIDE) } ?: return@forEachIndexed
                            if (b.width > b.height * 1.1f) {
                                val half = b.width / 2
                                store.appendBitmap(d.id, Bitmap.createBitmap(b, 0, 0, half, b.height))
                                store.appendBitmap(d.id, Bitmap.createBitmap(b, half, 0, b.width - half, b.height))
                            } else store.appendBitmap(d.id, b)
                        }
                        d
                    }
                    doc?.let { nav.openDoc(it.id) }
                }
            }
            ToolId.SLIDE -> scanFiltered("Slide", "slide", ScanFilter.ENHANCE)
            ToolId.WHITEBOARD -> scanFiltered("Papan Tulis", "board", ScanFilter.MAGIC)
            in PHOTO_TOOLS -> photoFor = tool
            in DOC_TOOLS -> pickFor = tool
            else -> {}
        }
    }

    // ================= DIALOG =================
    busy?.let { LoadingOverlay(it) }

    photoFor?.let { t ->
        AlertDialog(
            onDismissRequest = { photoFor = null },
            containerColor = CardBg,
            title = { Text(t.label) },
            text = { Text("Ambil foto dari mana?") },
            confirmButton = {
                TextButton(onClick = {
                    photoFor = null
                    photoTarget = t
                    val f = File(Exporter.exportDir(context), "cam_${System.currentTimeMillis()}.jpg")
                    cameraFile = f
                    try { camera.launch(Exporter.uriFor(context, f)) } catch (e: Exception) { toast("Kamera tidak tersedia") }
                }) { Icon(Icons.Filled.CameraAlt, null, tint = Brand); Spacer(Modifier.width(6.dp)); Text("Kamera", color = Brand) }
            },
            dismissButton = {
                TextButton(onClick = {
                    photoFor = null
                    photoTarget = t
                    singlePhoto.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                }) { Icon(Icons.Filled.PhotoLibrary, null, tint = Brand); Spacer(Modifier.width(6.dp)); Text("Galeri", color = Brand) }
            },
        )
    }

    pickFor?.let { t ->
        DocPickerDialog(
            title = t.label,
            multi = t == ToolId.MERGE,
            onDismiss = { pickFor = null },
            onFromDevice = {
                pickFor = null
                pdfThenTool = t
                pdfForTool.launch(arrayOf("application/pdf"))
            },
        ) { ids ->
            pickFor = null
            if (t == ToolId.MERGE) {
                if (ids.size < 2) toast("Pilih minimal 2 dokumen") else mergeIds = ids
            } else ids.firstOrNull()?.let { onDoc(t, it) }
        }
    }

    mergeIds?.let { ids ->
        TextInputDialog("Gabungkan File", store.defaultName("Gabungan"), confirm = "Gabungkan", onDismiss = { mergeIds = null }) { name ->
            mergeIds = null
            scope.launch {
                val d = work("Menggabungkan…") { store.merge(ids, name.ifBlank { store.defaultName("Gabungan") }) }
                d?.let { nav.openDoc(it.id) }
            }
        }
    }

    watermarkFor?.let { id ->
        TextInputDialog("Tambah Tanda Air", "RAHASIA", confirm = "Terapkan", label = "Teks tanda air", onDismiss = { watermarkFor = null }) { text ->
            watermarkFor = null
            if (text.isNotBlank()) scope.launch {
                work("Menambahkan tanda air…") {
                    store.transformAll(id, { i, n -> busy = "Menambahkan tanda air… $i/$n" }) { ImageFilters.watermark(it, text) }
                }
                nav.openDoc(id)
            }
        }
    }

    passwordFor?.let { id ->
        PasswordDialog(onDismiss = { passwordFor = null }) { pw ->
            passwordFor = null
            val doc = store.get(id) ?: return@PasswordDialog
            scope.launch {
                val f = work("Mengunci PDF…") {
                    Exporter.pdfFile(context, doc, Prefs.pdfDefaults(context).copy(password = pw))
                }
                f?.let { exportFile = it }
            }
        }
    }

    pdfOptionsFor?.let { (id, t) ->
        PdfOptionsDialog(
            if (t == ToolId.COMPRESS) "Kompres PDF" else "Buat PDF",
            onDismiss = { pdfOptionsFor = null },
            initialQuality = if (t == ToolId.COMPRESS) PdfQuality.SMALL else null,
        ) { opt ->
            pdfOptionsFor = null
            val doc = store.get(id) ?: return@PdfOptionsDialog
            scope.launch {
                val f = work("Membuat PDF…") { Exporter.pdfFile(context, doc, opt) }
                if (f != null) {
                    if (t == ToolId.COMPRESS) {
                        val before = store.totalSizeBytes(doc)
                        toast("Ukuran PDF: ${formatSize(f.length())} (gambar asli ${formatSize(before)})")
                        exportFile = f
                    } else Exporter.share(context, listOf(f), "application/pdf")
                }
            }
        }
    }

    exportFile?.let { f ->
        ExportResultDialog(
            file = f,
            onDismiss = { exportFile = null },
            onOpen = { if (!Exporter.open(context, f)) toast("Tidak ada aplikasi untuk membuka file ini") },
            onShare = { Exporter.share(context, listOf(f), Exporter.mimeOf(f)) },
            onSave = {
                saveFile = f
                saveLauncher.launch(
                    Intent(Intent.ACTION_CREATE_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE)
                        .setType(Exporter.mimeOf(f)).putExtra(Intent.EXTRA_TITLE, f.name)
                )
            },
        )
    }

    qrResult?.let { text ->
        val isUrl = text.startsWith("http://", true) || text.startsWith("https://", true)
        AlertDialog(
            onDismissRequest = { qrResult = null },
            containerColor = CardBg,
            title = { Text("Hasil Scan Kode QR") },
            text = { Text(text.ifBlank { "(kosong)" }, color = TextMain) },
            confirmButton = {
                Row {
                    if (isUrl) TextButton(onClick = {
                        try {
                            context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(text)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                        } catch (e: Exception) { toast("Tidak bisa membuka tautan") }
                    }) { Text("Buka", color = Brand) }
                    TextButton(onClick = {
                        val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                        cm.setPrimaryClip(ClipData.newPlainText("QR", text))
                        toast("Disalin")
                    }) { Text("Salin", color = Brand) }
                    TextButton(onClick = { Exporter.shareText(context, text) }) { Text("Bagikan", color = Brand) }
                }
            },
            dismissButton = { TextButton(onClick = { qrResult = null }) { Text("Tutup", color = TextSub) } },
        )
    }

    idPhotoSrc?.let { src ->
        IdPhotoDialog(src, onDismiss = { idPhotoSrc = null }) { photo, sheet ->
            idPhotoSrc = null
            scope.launch {
                val d = work("Menyimpan pas foto…") {
                    store.createFromBitmaps(listOf(photo, sheet), store.defaultName("Pas Foto"), "photo")
                }
                d?.let { nav.openDoc(it.id) }
            }
        }
    }

    return remember {
        ToolRunner(
            exec = { t, id -> run(t, id) },
            sharePdf = { id -> pdfOptionsFor = id to ToolId.PDF_TOOLS },
        )
    }
}

// ---------------- komponen dialog ----------------

@Composable
private fun DocPickerDialog(
    title: String,
    multi: Boolean,
    onDismiss: () -> Unit,
    onFromDevice: () -> Unit,
    onPicked: (List<String>) -> Unit,
) {
    val context = LocalContext.current
    val store = remember { DocStore.get(context) }
    val docs by store.docs.collectAsState()
    var sel by remember { mutableStateOf(listOf<String>()) }
    Dialog(onDismissRequest = onDismiss) {
        Surface(shape = RoundedCornerShape(18.dp), color = CardBg) {
            Column(Modifier.padding(16.dp)) {
                Text(title, fontWeight = FontWeight.Bold, fontSize = 18.sp, color = TextMain)
                Text(
                    if (multi) "Pilih dokumen yang akan digabung (urut sesuai pilihan)" else "Pilih dokumen",
                    color = TextSub, fontSize = 13.sp
                )
                Spacer(Modifier.height(12.dp))
                Row(
                    Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(Bg).clickable(onClick = onFromDevice)
                        .padding(12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    ToolCircle(Icons.Filled.FolderOpen, cBlue, size = 40.dp)
                    Spacer(Modifier.width(12.dp))
                    Column {
                        Text("Pilih PDF dari perangkat", color = TextMain, fontWeight = FontWeight.SemiBold)
                        Text("File, Download, WhatsApp, Drive…", color = TextSub, fontSize = 12.sp)
                    }
                }
                Spacer(Modifier.height(10.dp))
                if (docs.isEmpty()) {
                    Text("Belum ada dokumen di aplikasi.", color = TextSub, modifier = Modifier.padding(vertical = 16.dp))
                }
                LazyColumn(Modifier.heightIn(max = 380.dp)) {
                    items(docs, key = { it.id }) { d ->
                        val idx = sel.indexOf(d.id)
                        Row(
                            Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp)).clickable {
                                if (multi) sel = if (idx >= 0) sel - d.id else sel + d.id else onPicked(listOf(d.id))
                            }.padding(vertical = 8.dp, horizontal = 4.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            AsyncImage(
                                model = d.pages.firstOrNull()?.let { store.pageFile(d.id, it) },
                                contentDescription = null,
                                contentScale = ContentScale.Crop,
                                modifier = Modifier.size(40.dp, 52.dp).clip(RoundedCornerShape(4.dp)).background(Color.White)
                            )
                            Spacer(Modifier.width(12.dp))
                            Column(Modifier.weight(1f)) {
                                Text(d.name, color = TextMain, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                Text("${formatDate(d.updated)} · ${d.pages.size} hlm", color = TextSub, fontSize = 12.sp)
                            }
                            if (multi) {
                                if (idx >= 0) {
                                    Box(
                                        Modifier.size(24.dp).clip(RoundedCornerShape(6.dp)).background(Brand),
                                        contentAlignment = Alignment.Center
                                    ) { Text("${idx + 1}", color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.Bold) }
                                } else Icon(Icons.Filled.CheckBoxOutlineBlank, null, tint = TextSub)
                            }
                        }
                    }
                }
                Row(Modifier.fillMaxWidth().padding(top = 8.dp), horizontalArrangement = Arrangement.End) {
                    TextButton(onClick = onDismiss) { Text("Batal", color = TextSub) }
                    if (multi) {
                        Button(
                            onClick = { onPicked(sel) }, enabled = sel.size >= 2,
                            colors = ButtonDefaults.buttonColors(containerColor = Brand)
                        ) { Text("Gabungkan (${sel.size})") }
                    }
                }
            }
        }
    }
}

@Composable
private fun ExportResultDialog(file: File, onDismiss: () -> Unit, onOpen: () -> Unit, onShare: () -> Unit, onSave: () -> Unit) {
    val (tint, letter) = when (file.extension.lowercase()) {
        "docx" -> cBlue to "W"
        "xlsx" -> cGreen to "X"
        "pptx" -> cOrange to "P"
        "pdf" -> cRed to "PDF"
        else -> cTeal to "IMG"
    }
    Dialog(onDismissRequest = onDismiss) {
        Surface(shape = RoundedCornerShape(18.dp), color = CardBg) {
            Column(Modifier.padding(20.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                ToolCircle(Icons.Filled.Image, tint, size = 64.dp, letter = letter)
                Spacer(Modifier.height(12.dp))
                Text("File siap", fontWeight = FontWeight.Bold, fontSize = 18.sp, color = TextMain)
                Text(file.name, color = TextSub, fontSize = 13.sp, maxLines = 2, overflow = TextOverflow.Ellipsis)
                Text(formatSize(file.length()), color = TextSub, fontSize = 12.sp)
                Spacer(Modifier.height(16.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(onClick = onOpen, modifier = Modifier.weight(1f)) { Text("Buka", color = TextMain) }
                    OutlinedButton(onClick = onSave, modifier = Modifier.weight(1f)) { Text("Simpan", color = TextMain) }
                    Button(
                        onClick = onShare, modifier = Modifier.weight(1f),
                        colors = ButtonDefaults.buttonColors(containerColor = Brand)
                    ) { Text("Bagikan") }
                }
                TextButton(onClick = onDismiss) { Text("Tutup", color = TextSub) }
            }
        }
    }
}

@Composable
private fun IdPhotoDialog(src: Bitmap, onDismiss: () -> Unit, onDone: (Bitmap, Bitmap) -> Unit) {
    var size by remember { mutableStateOf(IdPhoto.Size.S3x4) }
    var bg by remember { mutableStateOf(IdPhoto.Bg.RED) }
    var zoom by remember { mutableStateOf(1.0f) }
    var offY by remember { mutableStateOf(0f) }
    var mask by remember { mutableStateOf<SegmentationMask?>(null) }
    var maskError by remember { mutableStateOf(false) }
    var replaced by remember { mutableStateOf<Bitmap?>(null) }
    var preview by remember { mutableStateOf<Bitmap?>(null) }
    val scope = rememberCoroutineScope()

    LaunchedEffect(src) {
        try { mask = IdPhoto.mask(src) } catch (e: Exception) { maskError = true }
    }
    LaunchedEffect(mask, bg, maskError) {
        val m = mask
        val color = bg.color
        replaced = if (color == null || m == null) src
        else withContext(Dispatchers.Default) { IdPhoto.replaceBackground(src, m, color) }
    }
    LaunchedEffect(replaced, size, zoom, offY) {
        val r = replaced ?: return@LaunchedEffect
        preview = withContext(Dispatchers.Default) { IdPhoto.crop(r, size, zoom, offY) }
    }

    Dialog(onDismissRequest = onDismiss) {
        Surface(shape = RoundedCornerShape(18.dp), color = CardBg) {
            Column(Modifier.padding(16.dp)) {
                Text("Pas Foto", fontWeight = FontWeight.Bold, fontSize = 18.sp, color = TextMain)
                Spacer(Modifier.height(10.dp))
                Box(Modifier.fillMaxWidth().height(230.dp), contentAlignment = Alignment.Center) {
                    val p = preview
                    if (p != null) Image(p.asImageBitmap(), null, modifier = Modifier.height(230.dp))
                    else androidx.compose.material3.CircularProgressIndicator(color = Brand)
                }
                if (bg.color != null && mask == null && !maskError) {
                    Text("Mendeteksi orang… (pertama kali butuh internet sebentar)", color = TextSub, fontSize = 11.sp)
                }
                if (maskError) Text("Latar tidak bisa diganti di perangkat ini; memakai latar asli.", color = TextSub, fontSize = 11.sp)
                Spacer(Modifier.height(8.dp))
                Text("Ukuran (cm)", color = TextSub, fontSize = 12.sp)
                Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    IdPhoto.Size.entries.forEach { s ->
                        FilterChip(
                            selected = size == s, onClick = { size = s }, label = { Text(s.label) },
                            colors = FilterChipDefaults.filterChipColors(selectedContainerColor = Brand, selectedLabelColor = Color.White)
                        )
                    }
                }
                Text("Warna latar", color = TextSub, fontSize = 12.sp)
                Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    IdPhoto.Bg.entries.forEach { b ->
                        FilterChip(
                            selected = bg == b, onClick = { bg = b }, label = { Text(b.label) },
                            leadingIcon = if (b.color != null) {
                                { Box(Modifier.size(14.dp).clip(RoundedCornerShape(3.dp)).background(Color(b.color))) }
                            } else null,
                            colors = FilterChipDefaults.filterChipColors(selectedContainerColor = Brand, selectedLabelColor = Color.White)
                        )
                    }
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("Perbesar", color = TextSub, fontSize = 12.sp, modifier = Modifier.width(64.dp))
                    Slider(zoom, { zoom = it }, valueRange = 1f..2.2f, modifier = Modifier.weight(1f),
                        colors = SliderDefaults.colors(thumbColor = Brand, activeTrackColor = Brand))
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("Geser", color = TextSub, fontSize = 12.sp, modifier = Modifier.width(64.dp))
                    Slider(offY, { offY = it }, valueRange = -1f..1f, modifier = Modifier.weight(1f),
                        colors = SliderDefaults.colors(thumbColor = Brand, activeTrackColor = Brand))
                }
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                    TextButton(onClick = onDismiss) { Text("Batal", color = TextSub) }
                    Button(
                        onClick = {
                            val r = replaced ?: return@Button
                            scope.launch {
                                val photo = withContext(Dispatchers.Default) { IdPhoto.crop(r, size, zoom, offY) }
                                val sheet = withContext(Dispatchers.Default) { IdPhoto.sheet(photo, size) }
                                onDone(photo, sheet)
                            }
                        },
                        enabled = preview != null,
                        colors = ButtonDefaults.buttonColors(containerColor = Brand)
                    ) { Text("Simpan") }
                }
            }
        }
    }
}
