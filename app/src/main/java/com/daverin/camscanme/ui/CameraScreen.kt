package com.daverin.camscanme.ui

import android.Manifest
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.camera.core.Camera
import androidx.camera.core.CameraSelector
import androidx.camera.core.ExperimentalGetImage
import androidx.camera.core.FocusMeteringAction
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.ImageCapture
import androidx.camera.core.ImageCaptureException
import androidx.camera.core.Preview
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.animateScrollBy
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Apps
import androidx.compose.material.icons.filled.Cameraswitch
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Crop
import androidx.compose.material.icons.filled.CropFree
import androidx.compose.material.icons.filled.FlashAuto
import androidx.compose.material.icons.filled.FlashOff
import androidx.compose.material.icons.filled.FlashOn
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.RotateRight
import androidx.compose.material.icons.filled.UploadFile
import androidx.compose.material.icons.outlined.AddPhotoAlternate
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import com.daverin.camscanme.data.DocStore
import com.daverin.camscanme.data.PdfPages
import com.daverin.camscanme.util.BitmapUtils
import com.daverin.camscanme.util.EdgeDetect
import com.daverin.camscanme.util.Exporter
import com.daverin.camscanme.util.GeoStamp
import com.daverin.camscanme.util.ImageFilters
import com.daverin.camscanme.util.Translate
import com.google.mlkit.vision.barcode.BarcodeScannerOptions
import com.google.mlkit.vision.barcode.BarcodeScanning
import com.google.mlkit.vision.barcode.common.Barcode
import com.google.mlkit.vision.common.InputImage
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.coroutines.resume
import kotlin.math.roundToInt

/** Mode kamera (deretan pilihan di bawah, seperti aplikasi pemindai). */
enum class CamMode(val key: String, val label: String, val multi: Boolean, val about: String) {
    IDPHOTO("idphoto", "Pas Foto", false,
        "Foto wajah lalu buat pas foto 2×3, 3×4 atau 4×6 dengan latar merah, biru atau putih, plus lembar cetak A4."),
    TIMESTAMP("timestamp", "Stempel waktu", false,
        "Foto dengan tanggal, hari dan jam tercetak di pojok, cocok untuk bukti kunjungan atau laporan lapangan."),
    TEXT("text", "Ekstrak Teks", true,
        "Foto dokumen, tepi dipotong otomatis, lalu teksnya dikenali (OCR) sehingga bisa disalin, diedit, dibagikan atau disimpan sebagai .txt. Bekerja tanpa internet."),
    WORD("word", "Ke Word", true,
        "Foto dokumen lalu ubah menjadi file Word (.docx) berisi teks yang bisa diedit."),
    QR("qr", "Scan Kode QR", false,
        "Arahkan kamera ke kode QR atau barcode, hasilnya langsung muncul: buka tautan, salin, atau bagikan."),
    TRANSLATE("translate", "Terjemahan", false,
        "Terjemahan langsung: arahkan kamera ke teks, terjemahannya muncul menimpa teks aslinya secara realtime. " +
            "Tekan tombol jepret untuk membekukan gambar. Mesin: ML Kit di HP (gratis, offline setelah model bahasa diunduh) " +
            "dengan cadangan MyMemory (gratis, online)."),
    FORMULA("formula", "Rumus", false,
        "Foto soal hitungan atau persamaan x, lalu dapatkan jawabannya beserta langkahnya."),
    ;

    companion object {
        fun of(key: String) = entries.firstOrNull { it.key == key } ?: TEXT
    }
}

private val Black = Color(0xFF000000)

@androidx.annotation.OptIn(ExperimentalGetImage::class)
@Composable
fun CameraScreen(initialMode: String, nav: Nav, onBack: () -> Unit) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val density = LocalDensity.current
    val store = remember { DocStore.get(context) }
    val scope = rememberCoroutineScope()
    val tools = rememberToolRunner(nav)

    var mode by remember { mutableStateOf(CamMode.of(initialMode)) }
    var multi by remember { mutableStateOf(false) }
    var flash by remember { mutableStateOf(ImageCapture.FLASH_MODE_OFF) }
    var grid by remember { mutableStateOf(false) }
    var front by remember { mutableStateOf(false) }
    var menu by remember { mutableStateOf(false) }
    var about by remember { mutableStateOf(false) }
    var busy by remember { mutableStateOf<String?>(null) }
    var captured by remember { mutableStateOf<List<Uri>>(emptyList()) }
    var cropQueue by remember { mutableStateOf<List<Uri>?>(null) }
    var qrResult by remember { mutableStateOf<String?>(null) }
    var idPhotoSrc by remember { mutableStateOf<Bitmap?>(null) }
    var hasPerm by remember {
        mutableStateOf(ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED)
    }
    var flashAnim by remember { mutableStateOf(false) }
    // ---- terjemahan realtime ----
    var liveBlocks by remember { mutableStateOf<List<LiveBlock>>(emptyList()) }
    var liveSize by remember { mutableStateOf(IntSize(1, 1)) }
    var viewSize by remember { mutableStateOf(IntSize(1, 1)) }
    var liveTr by remember { mutableStateOf<Map<String, String>>(emptyMap()) }
    var liveBusy by remember { mutableStateOf(false) }
    var frozen by remember { mutableStateOf(false) }
    var frozenBmp by remember { mutableStateOf<Bitmap?>(null) }
    var trFrom by remember { mutableStateOf(Translate.AUTO) }
    var trTo by remember { mutableStateOf("id") }
    var liveDetected by remember { mutableStateOf<String?>(null) }
    var liveStatus by remember { mutableStateOf("") }
    var langMenu by remember { mutableStateOf(0) }
    val textRecognizer = remember {
        com.google.mlkit.vision.text.TextRecognition.getClient(com.google.mlkit.vision.text.latin.TextRecognizerOptions.DEFAULT_OPTIONS)
    }
    LaunchedEffect(trFrom, trTo) { liveTr = emptyMap(); liveDetected = null }
    // terjemahkan blok teks yang terlihat (satu per satu, hasil disimpan)
    LaunchedEffect(liveBlocks, trFrom, trTo, mode) {
        if (mode != CamMode.TRANSLATE || liveBlocks.isEmpty()) {
            if (mode == CamMode.TRANSLATE) liveStatus = if (frozen) "" else "Arahkan kamera ke teks"
            return@LaunchedEffect
        }
        val src = if (trFrom == Translate.AUTO) {
            liveDetected ?: Translate.detect(liveBlocks.joinToString(" ") { it.text }).also { liveDetected = it }
        } else trFrom
        if (src == trTo) { liveStatus = "Teks sudah dalam ${Translate.name(trTo)}"; return@LaunchedEffect }
        val pending = liveBlocks.map { it.text }.filter { it !in liveTr }
        if (pending.isEmpty()) { liveStatus = "${Translate.name(src)} → ${Translate.name(trTo)}"; return@LaunchedEffect }
        if (!Translate.isReady(src, trTo)) liveStatus = "Menyiapkan ${Translate.name(src)} → ${Translate.name(trTo)} (unduh model sekali)…"
        for (t in pending) {
            val r = Translate.translateLive(t, src, trTo)
            if (r != null) liveTr = liveTr + (t to r)
            else { liveStatus = "Terjemahan gagal - periksa internet"; return@LaunchedEffect }
        }
        liveStatus = "${Translate.name(src)} → ${Translate.name(trTo)}"
    }
    var place by remember { mutableStateOf<GeoStamp.Place?>(null) }
    var locStatus by remember { mutableStateOf("Mencari lokasi…") }
    val locPerm = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { }
    LaunchedEffect(mode) {
        if (mode != CamMode.TIMESTAMP) return@LaunchedEffect
        if (!GeoStamp.hasPermission(context)) {
            locPerm.launch(arrayOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION))
        }
        while (true) {
            if (GeoStamp.hasPermission(context)) {
                val loc = GeoStamp.currentLocation(context)
                if (loc == null) {
                    locStatus = "Lokasi belum didapat (nyalakan GPS)"
                } else {
                    val addr = GeoStamp.reverse(loc.latitude, loc.longitude)
                    place = GeoStamp.Place(loc.latitude, loc.longitude, if (loc.hasAccuracy()) loc.accuracy else null, addr ?: place?.address)
                    locStatus = ""
                }
            } else locStatus = "Izinkan lokasi untuk mencetak alamat"
            delay(30_000)
        }
    }

    val permLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { hasPerm = it }
    LaunchedEffect(Unit) { if (!hasPerm) permLauncher.launch(Manifest.permission.CAMERA) }

    fun toast(m: String) = Toast.makeText(context, m, Toast.LENGTH_SHORT).show()

    val previewView = remember {
        PreviewView(context).apply {
            scaleType = PreviewView.ScaleType.FILL_CENTER
            implementationMode = PreviewView.ImplementationMode.COMPATIBLE
        }
    }
    var imageCapture by remember { mutableStateOf<ImageCapture?>(null) }
    var camera by remember { mutableStateOf<Camera?>(null) }
    val barcodeScanner = remember {
        BarcodeScanning.getClient(BarcodeScannerOptions.Builder().setBarcodeFormats(Barcode.FORMAT_ALL_FORMATS).build())
    }

    LaunchedEffect(hasPerm, front, if (mode == CamMode.QR) 1 else if (mode == CamMode.TRANSLATE) 2 else 0) {
        if (!hasPerm) return@LaunchedEffect
        val provider = suspendCancellableCoroutine<ProcessCameraProvider> { cont ->
            val f = ProcessCameraProvider.getInstance(context)
            f.addListener({ cont.resume(f.get()) }, ContextCompat.getMainExecutor(context))
        }
        val preview = Preview.Builder().build().also { it.setSurfaceProvider(previewView.surfaceProvider) }
        val capture = ImageCapture.Builder()
            .setCaptureMode(ImageCapture.CAPTURE_MODE_MAXIMIZE_QUALITY)
            .setFlashMode(flash)
            .build()
        val selector = if (front) CameraSelector.DEFAULT_FRONT_CAMERA else CameraSelector.DEFAULT_BACK_CAMERA
        try {
            provider.unbindAll()
            camera = if (mode == CamMode.QR) {
                val analysis = ImageAnalysis.Builder()
                    .setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST).build()
                analysis.setAnalyzer(ContextCompat.getMainExecutor(context)) { proxy ->
                    val img = proxy.image
                    if (img == null || qrResult != null) { proxy.close(); return@setAnalyzer }
                    barcodeScanner.process(InputImage.fromMediaImage(img, proxy.imageInfo.rotationDegrees))
                        .addOnSuccessListener { list ->
                            val v = list.firstOrNull()?.let { it.rawValue ?: it.displayValue }
                            if (v != null && qrResult == null) qrResult = v
                        }
                        .addOnCompleteListener { proxy.close() }
                }
                provider.bindToLifecycle(lifecycleOwner, selector, preview, analysis)
            } else if (mode == CamMode.TRANSLATE) {
                val analysis = ImageAnalysis.Builder()
                    .setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST).build()
                var lastRun = 0L
                analysis.setAnalyzer(ContextCompat.getMainExecutor(context)) { proxy ->
                    val img = proxy.image
                    val now = System.currentTimeMillis()
                    if (img == null || frozen || liveBusy || now - lastRun < 700) { proxy.close(); return@setAnalyzer }
                    lastRun = now
                    liveBusy = true
                    val rot = proxy.imageInfo.rotationDegrees
                    val w = if (rot % 180 == 0) proxy.width else proxy.height
                    val h = if (rot % 180 == 0) proxy.height else proxy.width
                    textRecognizer.process(InputImage.fromMediaImage(img, rot))
                        .addOnSuccessListener { t ->
                            if (!frozen) {
                                liveSize = IntSize(w, h)
                                liveBlocks = t.textBlocks.mapNotNull { b ->
                                    val r = b.boundingBox ?: return@mapNotNull null
                                    LiveBlock(b.text.replace("\n", " "), r, b.lines.size.coerceAtLeast(1))
                                }
                            }
                        }
                        .addOnCompleteListener { liveBusy = false; proxy.close() }
                }
                provider.bindToLifecycle(lifecycleOwner, selector, preview, capture, analysis)
            } else {
                provider.bindToLifecycle(lifecycleOwner, selector, preview, capture)
            }
            imageCapture = capture
        } catch (e: Exception) {
            toast("Kamera tidak bisa dibuka: ${e.message}")
        }
    }
    DisposableEffect(Unit) {
        onDispose {
            runCatching { ProcessCameraProvider.getInstance(context).get().unbindAll() }
        }
    }
    LaunchedEffect(flash, imageCapture) { imageCapture?.flashMode = flash }

    // ---------- setelah foto diambil / dipilih ----------
    fun handlePhotos(uris: List<Uri>) {
        if (uris.isEmpty()) return
        when (mode) {
            CamMode.TIMESTAMP -> scope.launch {
                busy = "Menambahkan stempel waktu & lokasi…"
                val docId = try {
                    val now = Date()
                    val tz = java.util.TimeZone.getDefault().getDisplayName(false, java.util.TimeZone.SHORT, Locale("in", "ID"))
                    val timeLines = listOf(
                        SimpleDateFormat("EEEE, dd MMMM yyyy", Locale("in", "ID")).format(now),
                        SimpleDateFormat("HH:mm:ss", Locale.US).format(now) + " " + tz,
                    )
                    val d = store.createEmpty(store.defaultName("Stempel waktu"), "photo")
                    uris.forEach { u ->
                        // foto galeri: pakai GPS dari EXIF bila ada; selain itu lokasi HP saat ini
                        val exif = if (u.scheme != "file") GeoStamp.exifLatLon(context, u) else null
                        val p = when {
                            exif != null -> GeoStamp.Place(exif.first, exif.second, null, GeoStamp.reverse(exif.first, exif.second))
                            place != null -> place
                            else -> GeoStamp.place(context)
                        }
                        val info = if (p == null) emptyList() else listOfNotNull(
                            p.address,
                            GeoStamp.coordText(p.lat, p.lon),
                            if (p.address != null) "Alamat: © OpenStreetMap" else null,
                        )
                        val b = withContext(Dispatchers.IO) { BitmapUtils.decodeUri(context, u, 2600) } ?: return@forEach
                        store.appendBitmap(d.id, withContext(Dispatchers.Default) { ImageFilters.stampInfo(b, timeLines, info) })
                    }
                    d.id
                } catch (e: Exception) { toast("Gagal: ${e.message}"); null }
                busy = null
                docId?.let { nav.openDoc(it) }
            }
            CamMode.IDPHOTO -> scope.launch {
                busy = "Memuat foto…"
                idPhotoSrc = withContext(Dispatchers.IO) { BitmapUtils.decodeUri(context, uris[0], 1600) }
                busy = null
            }
            CamMode.QR -> scope.launch {
                busy = "Membaca kode…"
                val v = try {
                    val bmp = withContext(Dispatchers.IO) { BitmapUtils.decodeUri(context, uris[0], 1600) }
                    if (bmp == null) null else suspendCancellableCoroutine<String?> { cont ->
                        barcodeScanner.process(InputImage.fromBitmap(bmp, 0))
                            .addOnSuccessListener { l -> cont.resume(l.firstOrNull()?.rawValue) }
                            .addOnFailureListener { cont.resume(null) }
                    }
                } catch (e: Exception) { null }
                busy = null
                if (v == null) toast("Tidak ada kode QR/barcode pada gambar") else qrResult = v
            }
            else -> cropQueue = uris
        }
    }

    fun afterDoc(docId: String) {
        when (mode) {
            CamMode.TEXT -> nav.openOcr(docId, "text")
            CamMode.TRANSLATE -> nav.openOcr(docId, "translate")
            CamMode.FORMULA -> nav.openOcr(docId, "solve")
            CamMode.WORD -> tools.exec(ToolId.TO_WORD, docId)
            else -> nav.openDoc(docId)
        }
    }

    fun shoot() {
        val cap = imageCapture ?: return
        val f = File(Exporter.exportDir(context), "cap_${System.currentTimeMillis()}.jpg")
        flashAnim = true
        cap.takePicture(
            ImageCapture.OutputFileOptions.Builder(f).build(),
            ContextCompat.getMainExecutor(context),
            object : ImageCapture.OnImageSavedCallback {
                override fun onImageSaved(output: ImageCapture.OutputFileResults) {
                    val u = Uri.fromFile(f)
                    if (multi && mode.multi) captured = captured + u else handlePhotos(listOf(u))
                }

                override fun onError(exception: ImageCaptureException) {
                    toast("Gagal mengambil foto: ${exception.message}")
                }
            }
        )
    }

    val gallery = rememberLauncherForActivityResult(ActivityResultContracts.PickMultipleVisualMedia(20)) { uris ->
        if (uris.isNotEmpty()) handlePhotos(if (mode.multi) uris else uris.take(1))
    }
    val fileImport = rememberLauncherForActivityResult(ActivityResultContracts.OpenMultipleDocuments()) { uris ->
        if (uris.isEmpty()) return@rememberLauncherForActivityResult
        val pdfs = uris.filter { (context.contentResolver.getType(it) ?: "") == "application/pdf" }
        val images = uris - pdfs.toSet()
        if (pdfs.isNotEmpty()) scope.launch {
            busy = "Membuka PDF…"
            val d = try {
                store.createFromPdf(pdfs[0], PdfPages.displayName(context, pdfs[0])) { i, n -> busy = "Membuka PDF… $i/$n" }
            } catch (e: Exception) { toast(e.message ?: "PDF tidak bisa dibuka"); null }
            busy = null
            d?.let { afterDoc(it.id) }
        } else handlePhotos(images)
    }

    LaunchedEffect(flashAnim) { if (flashAnim) { delay(120); flashAnim = false } }

    // ===================== LAYOUT =====================
    Box(Modifier.fillMaxSize().background(Black)) {
        Column(Modifier.fillMaxSize()) {
            // bilah atas
            Row(
                Modifier.fillMaxWidth().background(Black).statusBarsPadding().padding(horizontal = 6.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(onClick = onBack) { Icon(Icons.Filled.Close, "Tutup", tint = Color.White, modifier = Modifier.size(32.dp)) }
                Spacer(Modifier.weight(1f))
                IconButton(onClick = { front = !front }) { Icon(Icons.Filled.Cameraswitch, "Ganti kamera", tint = Color.White) }
                IconButton(onClick = {
                    flash = when (flash) {
                        ImageCapture.FLASH_MODE_OFF -> ImageCapture.FLASH_MODE_ON
                        ImageCapture.FLASH_MODE_ON -> ImageCapture.FLASH_MODE_AUTO
                        else -> ImageCapture.FLASH_MODE_OFF
                    }
                }) {
                    Icon(
                        when (flash) {
                            ImageCapture.FLASH_MODE_ON -> Icons.Filled.FlashOn
                            ImageCapture.FLASH_MODE_AUTO -> Icons.Filled.FlashAuto
                            else -> Icons.Filled.FlashOff
                        },
                        "Lampu kilat", tint = Color.White, modifier = Modifier.size(28.dp)
                    )
                }
                Box {
                    IconButton(onClick = { menu = true }) { Icon(Icons.Filled.MoreVert, "Lainnya", tint = Color.White, modifier = Modifier.size(28.dp)) }
                    DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                        DropdownMenuItem(text = { Text(if (grid) "Sembunyikan garis bantu" else "Tampilkan garis bantu") },
                            onClick = { grid = !grid; menu = false })
                        DropdownMenuItem(text = { Text("Pindai dokumen (deteksi otomatis)") },
                            onClick = { menu = false; tools(ToolId.SCAN) })
                    }
                }
            }

            // pratinjau kamera
            Box(
                Modifier.weight(1f).fillMaxWidth()
                    .pointerInput(Unit) {
                        var total = 0f
                        detectHorizontalDragGestures(
                            onDragStart = { total = 0f },
                            onDragEnd = {
                                val i = mode.ordinal
                                if (total < -120 && i < CamMode.entries.lastIndex) mode = CamMode.entries[i + 1]
                                if (total > 120 && i > 0) mode = CamMode.entries[i - 1]
                            },
                        ) { _, d -> total += d }
                    }
                    .pointerInput(camera) {
                        detectTapGestures { pos ->
                            val c = camera ?: return@detectTapGestures
                            val pt = previewView.meteringPointFactory.createPoint(pos.x, pos.y)
                            runCatching { c.cameraControl.startFocusAndMetering(FocusMeteringAction.Builder(pt).build()) }
                        }
                    }
            ) {
                if (hasPerm) {
                    AndroidView({ previewView }, Modifier.fillMaxSize().onSizeChanged { viewSize = it })
                    if (mode == CamMode.TRANSLATE) {
                        frozenBmp?.let { fb ->
                            Image(fb.asImageBitmap(), null, contentScale = ContentScale.FillBounds, modifier = Modifier.fillMaxSize())
                        }
                        LiveTranslateOverlay(liveBlocks, liveTr, liveSize, viewSize)
                    }
                } else {
                    Column(Modifier.align(Alignment.Center).padding(24.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                        Text("Izinkan akses kamera untuk memotret dokumen.", color = Color.White, textAlign = TextAlign.Center)
                        Spacer(Modifier.height(12.dp))
                        Button(
                            onClick = { permLauncher.launch(Manifest.permission.CAMERA) },
                            colors = ButtonDefaults.buttonColors(containerColor = Brand)
                        ) { Text("Izinkan kamera") }
                        TextButton(onClick = { gallery.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) }) {
                            Text("Atau pilih dari galeri", color = TextSub)
                        }
                    }
                }
                if (grid) {
                    Canvas(Modifier.fillMaxSize()) {
                        val c = Color.White.copy(alpha = 0.35f)
                        for (k in 1..2) {
                            drawLine(c, Offset(size.width * k / 3, 0f), Offset(size.width * k / 3, size.height), 1.5f)
                            drawLine(c, Offset(0f, size.height * k / 3), Offset(size.width, size.height * k / 3), 1.5f)
                        }
                    }
                }
                when (mode) {
                    CamMode.QR -> Canvas(Modifier.fillMaxSize()) {
                        val s = size.minDimension * 0.62f
                        val tl = Offset((size.width - s) / 2, (size.height - s) / 2)
                        val l = s * 0.16f
                        val st = Stroke(8f)
                        val pts = listOf(tl, Offset(tl.x + s, tl.y), Offset(tl.x + s, tl.y + s), Offset(tl.x, tl.y + s))
                        val dirs = listOf(1f to 1f, -1f to 1f, -1f to -1f, 1f to -1f)
                        pts.forEachIndexed { i, p ->
                            val (dx, dy) = dirs[i]
                            drawLine(Brand, p, Offset(p.x + l * dx, p.y), 8f)
                            drawLine(Brand, p, Offset(p.x, p.y + l * dy), 8f)
                        }
                        drawRect(Color.White.copy(alpha = 0.15f), tl, Size(s, s), style = st)
                    }
                    CamMode.IDPHOTO -> Canvas(Modifier.fillMaxSize()) {
                        val w = size.width * 0.5f
                        drawOval(Color.White.copy(alpha = 0.7f), Offset((size.width - w) / 2, size.height * 0.18f), Size(w, w * 1.3f), style = Stroke(5f))
                        drawArc(
                            Color.White.copy(alpha = 0.7f), 200f, 140f, false,
                            Offset(size.width * 0.12f, size.height * 0.62f), Size(size.width * 0.76f, size.height * 0.5f), style = Stroke(5f)
                        )
                    }
                    else -> {}
                }
                if (mode == CamMode.TIMESTAMP) LiveClock(Modifier.align(Alignment.BottomEnd).padding(16.dp).padding(bottom = 8.dp), place, locStatus)
                if (mode == CamMode.QR) {
                    Text(
                        "Arahkan ke kode QR / barcode", color = Color.White, fontSize = 15.sp,
                        modifier = Modifier.align(Alignment.BottomCenter).padding(bottom = 40.dp)
                    )
                }
                // tombol Tentang
                Text(
                    "Tentang \"${mode.label}\"", color = Color.White, fontSize = 15.sp,
                    modifier = Modifier.align(Alignment.TopEnd).padding(10.dp).clip(RoundedCornerShape(8.dp))
                        .background(Color(0x55000000)).border(1.5.dp, Color(0xCCFFFFFF), RoundedCornerShape(8.dp))
                        .clickable { about = true }.padding(horizontal = 12.dp, vertical = 6.dp)
                )
                // Satu / Beberapa halaman
                if (mode == CamMode.TRANSLATE) {
                    Column(
                        Modifier.align(Alignment.BottomCenter).padding(bottom = 10.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        if (liveStatus.isNotEmpty()) {
                            Text(
                                liveStatus, color = Color.White, fontSize = 13.sp,
                                modifier = Modifier.padding(bottom = 6.dp).clip(RoundedCornerShape(8.dp))
                                    .background(Color(0xAA000000)).padding(horizontal = 10.dp, vertical = 4.dp)
                            )
                        }
                        Row(
                            Modifier.clip(RoundedCornerShape(24.dp)).background(Color(0xDD111111)).padding(4.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Box {
                                Text(
                                    Translate.name(trFrom), color = Color.White, fontSize = 15.sp,
                                    modifier = Modifier.clip(RoundedCornerShape(20.dp)).clickable { langMenu = 1 }
                                        .padding(horizontal = 14.dp, vertical = 8.dp)
                                )
                                DropdownMenu(expanded = langMenu == 1, onDismissRequest = { langMenu = 0 }) {
                                    (listOf(Translate.AUTO to "Deteksi otomatis") + Translate.languages).forEach { (c, n) ->
                                        DropdownMenuItem(text = { Text(n) }, onClick = { trFrom = c; langMenu = 0 })
                                    }
                                }
                            }
                            Text("⇄", color = Brand, fontSize = 20.sp, modifier = Modifier.clickable {
                                if (trFrom != Translate.AUTO) { val t = trFrom; trFrom = trTo; trTo = t }
                                else if (liveDetected != null) { trFrom = trTo; trTo = liveDetected!! }
                            }.padding(horizontal = 6.dp))
                            Box {
                                Text(
                                    Translate.name(trTo), color = Color.White, fontSize = 15.sp,
                                    modifier = Modifier.clip(RoundedCornerShape(20.dp)).background(Color(0xFF3A3B3F))
                                        .clickable { langMenu = 2 }.padding(horizontal = 14.dp, vertical = 8.dp)
                                )
                                DropdownMenu(expanded = langMenu == 2, onDismissRequest = { langMenu = 0 }) {
                                    Translate.languages.forEach { (c, n) ->
                                        DropdownMenuItem(text = { Text(n) }, onClick = { trTo = c; langMenu = 0 })
                                    }
                                }
                            }
                        }
                    }
                }
                if (mode.multi) {
                    Row(
                        Modifier.align(Alignment.BottomCenter).padding(bottom = 10.dp).clip(RoundedCornerShape(24.dp))
                            .background(Color(0xCC111111)).padding(4.dp)
                    ) {
                        listOf(false to "Satu Halaman", true to "Beberapa Halaman").forEach { (m, label) ->
                            Text(
                                label, color = Color.White, fontSize = 15.sp,
                                modifier = Modifier.clip(RoundedCornerShape(20.dp))
                                    .background(if (multi == m) Color(0xFF3A3B3F) else Color.Transparent)
                                    .clickable { multi = m }.padding(horizontal = 18.dp, vertical = 8.dp)
                            )
                        }
                    }
                }
                if (flashAnim) Box(Modifier.fillMaxSize().background(Color(0x66FFFFFF)))
            }

            // deretan mode
            ModeCarousel(mode) { mode = it; captured = emptyList() }

            // tombol bawah
            Row(
                Modifier.fillMaxWidth().background(Black).navigationBarsPadding().padding(top = 8.dp, bottom = 14.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(Modifier.weight(1f), contentAlignment = Alignment.Center) {
                    if (captured.isNotEmpty()) {
                        Box(Modifier.clickable { cropQueue = captured; captured = emptyList() }) {
                            CapturedThumb(captured.last())
                            Box(
                                Modifier.align(Alignment.TopEnd).offset(6.dp, (-6).dp).size(22.dp).clip(CircleShape).background(Brand),
                                contentAlignment = Alignment.Center
                            ) { Text("${captured.size}", color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.Bold) }
                        }
                    } else {
                        BottomItem(Icons.Filled.Apps, "Semua Fitur") { nav.openTab(2) }
                    }
                }
                Box(
                    Modifier.size(88.dp).clip(CircleShape).border(5.dp, Brand, CircleShape).padding(9.dp).clip(CircleShape)
                        .background(
                            when {
                                mode == CamMode.QR -> Color(0xFF777777)
                                mode == CamMode.TRANSLATE && frozen -> Brand
                                else -> Color.White
                            }
                        )
                        .clickable(enabled = mode != CamMode.QR && imageCapture != null) {
                            if (mode == CamMode.TRANSLATE) {
                                if (frozen) { frozen = false; frozenBmp = null }
                                else { frozenBmp = previewView.bitmap; frozen = true }
                            } else shoot()
                        }
                )
                Row(Modifier.weight(1f), horizontalArrangement = Arrangement.SpaceEvenly) {
                    if (captured.isNotEmpty()) {
                        Text(
                            "Selesai", color = Color.White, fontSize = 16.sp, fontWeight = FontWeight.SemiBold,
                            modifier = Modifier.clip(RoundedCornerShape(18.dp)).background(Brand)
                                .clickable { cropQueue = captured; captured = emptyList() }
                                .padding(horizontal = 16.dp, vertical = 8.dp)
                        )
                    } else {
                        BottomItem(Icons.Outlined.AddPhotoAlternate, "Impor\nGambar") {
                            gallery.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                        }
                        BottomItem(Icons.Filled.UploadFile, "Impor File") {
                            fileImport.launch(arrayOf("application/pdf", "image/*"))
                        }
                    }
                }
            }
        }

        // layar potong
        cropQueue?.let { q ->
            CropFlow(
                uris = q,
                onCancel = { cropQueue = null },
                onDone = { bitmaps ->
                    cropQueue = null
                    scope.launch {
                        busy = "Menyimpan…"
                        val d = store.createEmpty(store.defaultName(mode.label), mode.key)
                        bitmaps.forEach { store.appendBitmap(d.id, it) }
                        busy = null
                        afterDoc(d.id)
                    }
                }
            )
        }
    }

    busy?.let { LoadingOverlay(it) }

    if (about) {
        AlertDialog(
            onDismissRequest = { about = false },
            containerColor = CardBg,
            title = { Text("Tentang \"${mode.label}\"") },
            text = {
                Text(
                    mode.about + if (mode.multi) "\n\nSatu Halaman: langsung diproses setelah difoto.\nBeberapa Halaman: foto beberapa halaman dulu, lalu tekan Selesai." else ""
                )
            },
            confirmButton = { TextButton(onClick = { about = false }) { Text("OK", color = Brand) } },
        )
    }

    qrResult?.let { text ->
        val isUrl = text.startsWith("http://", true) || text.startsWith("https://", true)
        AlertDialog(
            onDismissRequest = { qrResult = null },
            containerColor = CardBg,
            title = { Text("Hasil Scan") },
            text = { Text(text.ifBlank { "(kosong)" }) },
            confirmButton = {
                Row {
                    if (isUrl) TextButton(onClick = {
                        runCatching {
                            context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(text)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                        }
                    }) { Text("Buka", color = Brand) }
                    TextButton(onClick = {
                        val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                        cm.setPrimaryClip(ClipData.newPlainText("QR", text)); toast("Disalin")
                    }) { Text("Salin", color = Brand) }
                    TextButton(onClick = { Exporter.shareText(context, text) }) { Text("Bagikan", color = Brand) }
                }
            },
            dismissButton = { TextButton(onClick = { qrResult = null }) { Text("Scan lagi", color = TextSub) } },
        )
    }

    idPhotoSrc?.let { src ->
        IdPhotoDialog(src, onDismiss = { idPhotoSrc = null }) { photo, sheet ->
            idPhotoSrc = null
            scope.launch {
                busy = "Menyimpan pas foto…"
                val d = store.createFromBitmaps(listOf(photo, sheet), store.defaultName("Pas Foto"), "photo")
                busy = null
                d?.let { nav.openDoc(it.id) }
            }
        }
    }
}

/** Satu blok teks yang terlihat di kamera (koordinat gambar analisis yang sudah tegak). */
data class LiveBlock(val text: String, val box: android.graphics.Rect, val lines: Int)

/** Gambar terjemahan menimpa posisi teks asli (pemetaan FILL_CENTER seperti PreviewView). */
@Composable
private fun LiveTranslateOverlay(blocks: List<LiveBlock>, tr: Map<String, String>, img: IntSize, view: IntSize) {
    if (img.width <= 1 || view.width <= 1) return
    val density = LocalDensity.current
    val s = maxOf(view.width.toFloat() / img.width, view.height.toFloat() / img.height)
    val ox = (view.width - img.width * s) / 2f
    val oy = (view.height - img.height * s) / 2f
    Box(Modifier.fillMaxSize()) {
        blocks.forEach { b ->
            val t = tr[b.text] ?: return@forEach
            val left = b.box.left * s + ox
            val top = b.box.top * s + oy
            val w = b.box.width() * s
            val h = b.box.height() * s
            val linePx = (h / b.lines).coerceIn(10f, 120f)
            val fontSp = with(density) { (linePx * 0.62f).toSp() }
            Box(
                Modifier
                    .offset { IntOffset(left.roundToInt(), top.roundToInt()) }
                    .size(with(density) { w.toDp() }, with(density) { h.toDp() })
                    .clip(RoundedCornerShape(3.dp))
                    .background(Color(0xF2FFFFFF))
                    .padding(horizontal = 2.dp)
            ) {
                Text(
                    t, color = Color(0xFF111111), fontSize = fontSp, lineHeight = fontSp * 1.1f,
                    fontWeight = FontWeight.Medium, overflow = androidx.compose.ui.text.style.TextOverflow.Clip
                )
            }
        }
    }
}

@Composable
private fun LiveClock(modifier: Modifier, place: GeoStamp.Place?, status: String) {
    var now by remember { mutableStateOf(Date()) }
    LaunchedEffect(Unit) { while (true) { now = Date(); delay(1000) } }
    val shadow = androidx.compose.ui.text.TextStyle(
        shadow = androidx.compose.ui.graphics.Shadow(Color.Black, Offset(2f, 2f), 4f)
    )
    Column(modifier.fillMaxWidth(0.9f), horizontalAlignment = Alignment.End) {
        Text(
            SimpleDateFormat("EEEE, dd MMMM yyyy", Locale("in", "ID")).format(now),
            color = Color(0xFFFF9800), fontSize = 16.sp, fontWeight = FontWeight.Bold, fontFamily = FontFamily.Monospace, style = shadow
        )
        Text(
            SimpleDateFormat("HH:mm:ss", Locale.US).format(now),
            color = Color(0xFFFF9800), fontSize = 22.sp, fontWeight = FontWeight.Bold, fontFamily = FontFamily.Monospace, style = shadow
        )
        if (place != null) {
            place.address?.let {
                Text(it, color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.End, style = shadow)
            }
            Text(GeoStamp.coordText(place.lat, place.lon), color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.Bold, style = shadow)
            if (place.address == null) Text("Alamat butuh internet (OpenStreetMap)", color = Color(0xFFDDDDDD), fontSize = 11.sp, style = shadow)
        } else if (status.isNotEmpty()) {
            Text(status, color = Color.White, fontSize = 12.sp, style = shadow)
        }
    }
}

@Composable
private fun ModeCarousel(selected: CamMode, onSelect: (CamMode) -> Unit) {
    val state = rememberLazyListState()
    var width by remember { mutableStateOf(0) }
    LaunchedEffect(selected, width) {
        if (width == 0) return@LaunchedEffect
        val info = state.layoutInfo.visibleItemsInfo.firstOrNull { it.index == selected.ordinal }
        if (info != null) {
            state.animateScrollBy((info.offset + info.size / 2 - width / 2).toFloat())
        } else {
            state.scrollToItem(selected.ordinal)
            val i2 = state.layoutInfo.visibleItemsInfo.firstOrNull { it.index == selected.ordinal }
            if (i2 != null) state.animateScrollBy((i2.offset + i2.size / 2 - width / 2).toFloat())
        }
    }
    LazyRow(
        state = state,
        modifier = Modifier.fillMaxWidth().background(Black).onSizeChanged { width = it.width },
        contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 160.dp),
        horizontalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        itemsIndexed(CamMode.entries) { _, m ->
            val sel = m == selected
            Column(
                Modifier.clip(RoundedCornerShape(8.dp)).clickable { onSelect(m) }.padding(horizontal = 12.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Box(Modifier.width(40.dp).height(5.dp).clip(RoundedCornerShape(3.dp)).background(if (sel) Brand else Color.Transparent))
                Spacer(Modifier.height(8.dp))
                Text(m.label, color = if (sel) Brand else Color.White, fontSize = 18.sp)
                Spacer(Modifier.height(6.dp))
            }
        }
    }
}

@Composable
private fun BottomItem(icon: androidx.compose.ui.graphics.vector.ImageVector, label: String, onClick: () -> Unit) {
    Column(
        Modifier.clip(RoundedCornerShape(10.dp)).clickable(onClick = onClick).padding(6.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Icon(icon, label, tint = Color.White, modifier = Modifier.size(34.dp))
        Text(label, color = Color.White, fontSize = 14.sp, textAlign = TextAlign.Center, lineHeight = 16.sp)
    }
}

@Composable
private fun CapturedThumb(uri: Uri) {
    val context = LocalContext.current
    var bmp by remember(uri) { mutableStateOf<Bitmap?>(null) }
    LaunchedEffect(uri) { bmp = withContext(Dispatchers.IO) { BitmapUtils.decodeUri(context, uri, 200) } }
    Box(Modifier.size(54.dp).clip(RoundedCornerShape(6.dp)).background(Color.DarkGray).border(2.dp, Color.White, RoundedCornerShape(6.dp))) {
        bmp?.let { Image(it.asImageBitmap(), null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize()) }
    }
}

// ===================== POTONG (deteksi tepi + 4 sudut) =====================

@Composable
internal fun CropFlow(uris: List<Uri>, onCancel: () -> Unit, onDone: (List<Bitmap>) -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var index by remember { mutableStateOf(0) }
    var src by remember { mutableStateOf<Bitmap?>(null) }
    var quad by remember { mutableStateOf(EdgeDetect.FULL) }
    var detected by remember { mutableStateOf(false) }
    var working by remember { mutableStateOf(false) }
    val results = remember { mutableListOf<Bitmap>() }
    var boxSize by remember { mutableStateOf(IntSize.Zero) }
    var drag by remember { mutableStateOf(-1) }

    LaunchedEffect(index) {
        src = null
        val b = withContext(Dispatchers.IO) { BitmapUtils.decodeUri(context, uris[index], 2600) }
        if (b == null) { onCancel(); return@LaunchedEffect }
        src = b
        val q = withContext(Dispatchers.Default) { EdgeDetect.detect(b) }
        detected = q != null
        quad = q ?: EdgeDetect.FULL
    }

    fun next() {
        val b = src ?: return
        val q = quad
        working = true
        scope.launch {
            val out = withContext(Dispatchers.Default) { EdgeDetect.warp(b, q) }
            results += out
            working = false
            if (index < uris.lastIndex) index++ else onDone(results.toList())
        }
    }

    Column(Modifier.fillMaxSize().background(Black).statusBarsPadding().navigationBarsPadding()) {
        Row(Modifier.fillMaxWidth().padding(8.dp), verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = onCancel) { Icon(Icons.Filled.Close, "Batal", tint = Color.White) }
            Text(
                if (uris.size > 1) "Potong ${index + 1}/${uris.size}" else "Potong",
                color = Color.White, fontSize = 18.sp, modifier = Modifier.weight(1f)
            )
        }
        Box(Modifier.weight(1f).fillMaxWidth().padding(20.dp).onSizeChanged { boxSize = it }) {
            val b = src
            if (b == null) {
                CircularProgressIndicator(color = Brand, modifier = Modifier.align(Alignment.Center))
            } else {
                // area gambar (ContentScale.Fit)
                val s = minOf(boxSize.width.toFloat() / b.width, boxSize.height.toFloat() / b.height)
                val dw = b.width * s; val dh = b.height * s
                val ox = (boxSize.width - dw) / 2; val oy = (boxSize.height - dh) / 2
                Image(b.asImageBitmap(), null, contentScale = ContentScale.Fit, modifier = Modifier.fillMaxSize())
                Canvas(
                    Modifier.fillMaxSize().pointerInput(b) {
                        detectDragGestures(
                            onDragStart = { p ->
                                var best = -1; var bd = Float.MAX_VALUE
                                for (k in 0 until 4) {
                                    val x = ox + quad[k * 2] * dw; val y = oy + quad[k * 2 + 1] * dh
                                    val d = (x - p.x) * (x - p.x) + (y - p.y) * (y - p.y)
                                    if (d < bd) { bd = d; best = k }
                                }
                                drag = if (bd < 120f * 120f) best else -1
                            },
                            onDragEnd = { drag = -1 },
                            onDragCancel = { drag = -1 },
                        ) { ch, d ->
                            val k = drag
                            if (k < 0) return@detectDragGestures
                            ch.consume()
                            val q = quad.copyOf()
                            q[k * 2] = (q[k * 2] + d.x / dw).coerceIn(0f, 1f)
                            q[k * 2 + 1] = (q[k * 2 + 1] + d.y / dh).coerceIn(0f, 1f)
                            quad = q
                        }
                    }
                ) {
                    val pts = (0 until 4).map { k -> Offset(ox + quad[k * 2] * dw, oy + quad[k * 2 + 1] * dh) }
                    val path = Path().apply {
                        moveTo(pts[0].x, pts[0].y); pts.drop(1).forEach { lineTo(it.x, it.y) }; close()
                    }
                    drawPath(path, Brand.copy(alpha = 0.18f))
                    drawPath(path, Brand, style = Stroke(5f))
                    pts.forEachIndexed { k, p ->
                        drawCircle(Color.White, if (k == drag) 30f else 22f, p)
                        drawCircle(Brand, if (k == drag) 30f else 22f, p, style = Stroke(5f))
                    }
                }
            }
            if (working) CircularProgressIndicator(color = Brand, modifier = Modifier.align(Alignment.Center))
        }
        Text(
            if (detected) "Tepi dokumen terdeteksi. Geser titik sudut bila perlu." else "Geser titik sudut ke tepi dokumen.",
            color = TextSub, fontSize = 13.sp, modifier = Modifier.align(Alignment.CenterHorizontally).padding(bottom = 8.dp)
        )
        Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
            BottomItem(Icons.Filled.CropFree, "Seluruh") { quad = floatArrayOf(0f, 0f, 1f, 0f, 1f, 1f, 0f, 1f) }
            Spacer(Modifier.width(8.dp))
            BottomItem(Icons.Filled.Crop, "Otomatis") {
                val b = src ?: return@BottomItem
                scope.launch {
                    val q = withContext(Dispatchers.Default) { EdgeDetect.detect(b) }
                    detected = q != null
                    quad = q ?: EdgeDetect.FULL
                }
            }
            Spacer(Modifier.width(8.dp))
            BottomItem(Icons.Filled.RotateRight, "Putar") {
                val b = src ?: return@BottomItem
                scope.launch {
                    val r = withContext(Dispatchers.Default) { BitmapUtils.rotate(b, 90) }
                    src = r
                    val q = withContext(Dispatchers.Default) { EdgeDetect.detect(r) }
                    detected = q != null
                    quad = q ?: EdgeDetect.FULL
                }
            }
            Spacer(Modifier.weight(1f))
            Button(
                onClick = { next() }, enabled = src != null && !working,
                colors = ButtonDefaults.buttonColors(containerColor = Brand),
                modifier = Modifier.height(50.dp)
            ) { Text(if (index < uris.lastIndex) "Lanjut" else "Selesai", fontSize = 17.sp) }
        }
    }
}
