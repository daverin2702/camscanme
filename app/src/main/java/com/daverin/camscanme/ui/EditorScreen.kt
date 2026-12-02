package com.daverin.camscanme.ui

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import android.widget.Toast
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.BrandingWatermark
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.ChevronLeft
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Draw
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.RotateLeft
import androidx.compose.material.icons.filled.RotateRight
import androidx.compose.material.icons.filled.TextFields
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.TabRowDefaults
import androidx.compose.material3.TabRowDefaults.tabIndicatorOffset
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.daverin.camscanme.data.DocStore
import com.daverin.camscanme.util.BitmapUtils
import com.daverin.camscanme.util.EditParams
import com.daverin.camscanme.util.ImageFilters
import com.daverin.camscanme.util.ScanFilter
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import kotlin.math.min
import kotlin.math.roundToInt

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun EditorScreen(
    docId: String,
    index: Int,
    onBack: () -> Unit,
    onIndexChange: (Int) -> Unit,
    openOcr: (Int) -> Unit,
) {
    val context = LocalContext.current
    val density = LocalDensity.current
    val store = remember { DocStore.get(context) }
    val docs by store.docs.collectAsState()
    val doc = docs.firstOrNull { it.id == docId }
    val scope = rememberCoroutineScope()
    val pageName = doc?.pages?.getOrNull(index)

    var base by remember(pageName) { mutableStateOf<Bitmap?>(null) }
    var previewBase by remember(pageName) { mutableStateOf<Bitmap?>(null) }
    var preview by remember(pageName) { mutableStateOf<Bitmap?>(null) }
    var params by remember(pageName) { mutableStateOf(EditParams()) }
    val thumbs = remember(pageName) { mutableStateMapOf<ScanFilter, Bitmap>() }
    var tab by remember { mutableStateOf(0) }
    var busy by remember { mutableStateOf<String?>(null) }

    val sigFile = remember { File(context.filesDir, "signature.png") }
    var signature by remember { mutableStateOf<Bitmap?>(null) }
    var showSig by remember(pageName) { mutableStateOf(false) }
    var sigOffset by remember(pageName) { mutableStateOf(Offset.Zero) }
    var sigFrac by remember(pageName) { mutableStateOf(0.3f) }
    var padOpen by remember { mutableStateOf(false) }
    var watermarkOpen by remember { mutableStateOf(false) }
    var boxSize by remember { mutableStateOf(IntSize.Zero) }

    LaunchedEffect(Unit) {
        signature = withContext(Dispatchers.IO) {
            if (sigFile.exists()) BitmapFactory.decodeFile(sigFile.absolutePath) else null
        }
    }

    LaunchedEffect(pageName) {
        if (doc == null || pageName == null) { onBack(); return@LaunchedEffect }
        val b = withContext(Dispatchers.IO) { BitmapUtils.decodeFile(store.pageFile(doc.id, pageName), BitmapUtils.MAX_SIDE) }
        base = b
        if (b != null) {
            val pb = withContext(Dispatchers.Default) {
                val m = maxOf(b.width, b.height)
                if (m <= 1400) b else {
                    val f = 1400f / m
                    Bitmap.createScaledBitmap(b, (b.width * f).roundToInt(), (b.height * f).roundToInt(), true)
                }
            }
            previewBase = pb
            // thumbnail kecil untuk setiap filter
            val small = withContext(Dispatchers.Default) {
                val f = 220f / maxOf(pb.width, pb.height)
                Bitmap.createScaledBitmap(pb, (pb.width * f).roundToInt().coerceAtLeast(1), (pb.height * f).roundToInt().coerceAtLeast(1), true)
            }
            ScanFilter.entries.forEach { flt ->
                thumbs[flt] = withContext(Dispatchers.Default) { ImageFilters.applyFilter(small, flt) }
            }
        }
    }

    LaunchedEffect(previewBase, params) {
        val pb = previewBase ?: return@LaunchedEffect
        preview = withContext(Dispatchers.Default) { ImageFilters.render(pb, params) }
    }

    fun toast(m: String) = Toast.makeText(context, m, Toast.LENGTH_SHORT).show()

    // Kotak tampilan gambar (ContentScale.Fit) dalam piksel layar
    fun fittedRect(): RectF? {
        val p = preview ?: return null
        if (boxSize.width == 0 || boxSize.height == 0) return null
        val s = min(boxSize.width.toFloat() / p.width, boxSize.height.toFloat() / p.height)
        val w = p.width * s
        val h = p.height * s
        val l = (boxSize.width - w) / 2f
        val t = (boxSize.height - h) / 2f
        return RectF(l, t, l + w, t + h)
    }

    fun save() {
        val b = base ?: return
        val d = doc ?: return
        val rect = fittedRect()
        val sig = if (showSig) signature else null
        val off = sigOffset
        val frac = sigFrac
        val p = params
        scope.launch {
            busy = "Menyimpan…"
            val out = withContext(Dispatchers.Default) {
                var r = ImageFilters.render(b, p)
                if (sig != null && rect != null) {
                    if (!r.isMutable) r = r.copy(Bitmap.Config.ARGB_8888, true)
                    val scale = r.width / rect.width()
                    val x = (off.x - rect.left) * scale
                    val y = (off.y - rect.top) * scale
                    val w = frac * r.width
                    val h = w * sig.height / sig.width
                    Canvas(r).drawBitmap(
                        sig, null, RectF(x, y, x + w, y + h),
                        Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
                    )
                }
                r
            }
            store.replacePage(d.id, index, out)
            busy = null
            toast("Halaman disimpan")
            onBack()
        }
    }

    Box(Modifier.fillMaxSize()) {
        Scaffold(
            containerColor = Color(0xFF22282C),
            topBar = {
                TopAppBar(
                    navigationIcon = { IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Kembali") } },
                    title = {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            IconButton(onClick = { if (index > 0) onIndexChange(index - 1) }, enabled = index > 0) {
                                Icon(Icons.Filled.ChevronLeft, "Sebelumnya", tint = if (index > 0) Color.White else Color.Gray)
                            }
                            Text("${index + 1} / ${doc?.pages?.size ?: 0}", fontSize = 16.sp)
                            IconButton(
                                onClick = { if (doc != null && index < doc.pages.lastIndex) onIndexChange(index + 1) },
                                enabled = doc != null && index < doc.pages.lastIndex
                            ) {
                                Icon(
                                    Icons.Filled.ChevronRight, "Berikutnya",
                                    tint = if (doc != null && index < doc.pages.lastIndex) Color.White else Color.Gray
                                )
                            }
                        }
                    },
                    actions = {
                        IconButton(onClick = { params = EditParams(); showSig = false }) { Icon(Icons.Filled.Refresh, "Atur ulang") }
                        IconButton(onClick = { save() }) { Icon(Icons.Filled.Check, "Simpan") }
                    },
                    colors = TopAppBarDefaults.topAppBarColors(
                        containerColor = Color(0xFF15191C), titleContentColor = Color.White,
                        navigationIconContentColor = Color.White, actionIconContentColor = Brand
                    )
                )
            }
        ) { pad ->
            Column(Modifier.padding(pad).fillMaxSize()) {
                Box(
                    Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .padding(12.dp)
                        .onSizeChanged { boxSize = it }
                ) {
                    val p = preview
                    if (p != null) {
                        Image(
                            p.asImageBitmap(),
                            contentDescription = "Halaman",
                            contentScale = ContentScale.Fit,
                            modifier = Modifier.fillMaxSize()
                        )
                    }
                    val sig = signature
                    val rect = fittedRect()
                    if (showSig && sig != null && rect != null) {
                        val wPx = sigFrac * rect.width()
                        val hPx = wPx * sig.height / sig.width
                        Image(
                            sig.asImageBitmap(),
                            contentDescription = "Tanda tangan",
                            modifier = Modifier
                                .offset { IntOffset(sigOffset.x.roundToInt(), sigOffset.y.roundToInt()) }
                                .size(with(density) { wPx.toDp() }, with(density) { hPx.toDp() })
                                .border(1.dp, Brand.copy(alpha = 0.8f))
                                .pointerInput(Unit) {
                                    detectDragGestures { change, drag ->
                                        change.consume()
                                        sigOffset += drag
                                    }
                                }
                        )
                    }
                }

                if (showSig) {
                    Row(
                        Modifier.fillMaxWidth().background(Color(0xFF15191C)).padding(horizontal = 16.dp, vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("Ukuran TTD", color = Color.White, fontSize = 12.sp)
                        Slider(
                            value = sigFrac, onValueChange = { sigFrac = it }, valueRange = 0.1f..0.7f,
                            colors = SliderDefaults.colors(thumbColor = Brand, activeTrackColor = Brand),
                            modifier = Modifier.weight(1f).padding(horizontal = 8.dp)
                        )
                        IconButton(onClick = { showSig = false }) { Icon(Icons.Filled.Close, "Hapus TTD", tint = Color.White) }
                    }
                }

                Column(Modifier.background(Color(0xFF15191C)).navigationBarsPadding()) {
                    TabRow(
                        selectedTabIndex = tab,
                        containerColor = Color(0xFF15191C),
                        contentColor = Color.White,
                        indicator = { pos ->
                            TabRowDefaults.SecondaryIndicator(Modifier.tabIndicatorOffset(pos[tab]), color = Brand)
                        }
                    ) {
                        Tab(selected = tab == 0, onClick = { tab = 0 }, text = { Text("Filter") })
                        Tab(selected = tab == 1, onClick = { tab = 1 }, text = { Text("Penyesuaian") })
                    }
                    if (tab == 0) {
                        Row(
                            Modifier.horizontalScroll(rememberScrollState()).padding(horizontal = 8.dp, vertical = 10.dp),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            ScanFilter.entries.forEach { f ->
                                val sel = params.filter == f
                                Column(
                                    Modifier.width(68.dp).clickable { params = params.copy(filter = f) },
                                    horizontalAlignment = Alignment.CenterHorizontally
                                ) {
                                    Box(
                                        Modifier
                                            .size(60.dp, 76.dp)
                                            .clip(RoundedCornerShape(6.dp))
                                            .background(Color.DarkGray)
                                            .border(if (sel) 2.5.dp else 1.dp, if (sel) Brand else Color(0xFF444B50), RoundedCornerShape(6.dp))
                                    ) {
                                        thumbs[f]?.let {
                                            Image(it.asImageBitmap(), null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
                                        }
                                    }
                                    Spacer(Modifier.height(4.dp))
                                    Text(
                                        f.label, fontSize = 10.5.sp, maxLines = 1,
                                        color = if (sel) Brand else Color.White,
                                        fontWeight = if (sel) FontWeight.Bold else FontWeight.Normal
                                    )
                                }
                            }
                        }
                    } else {
                        Column(Modifier.padding(horizontal = 16.dp, vertical = 6.dp)) {
                            SliderRow("Kecerahan", params.brightness, -100f..100f) { params = params.copy(brightness = it) }
                            SliderRow("Kontras", params.contrast, 0.5f..2f) { params = params.copy(contrast = it) }
                        }
                    }
                    Row(
                        Modifier.fillMaxWidth().padding(vertical = 6.dp),
                        horizontalArrangement = Arrangement.SpaceEvenly
                    ) {
                        ToolButton(Icons.Filled.RotateLeft, "Putar kiri") {
                            params = params.copy(rotation = (params.rotation + 270) % 360); showSig = false
                        }
                        ToolButton(Icons.Filled.RotateRight, "Putar kanan") {
                            params = params.copy(rotation = (params.rotation + 90) % 360); showSig = false
                        }
                        ToolButton(Icons.Filled.Draw, "Tanda tangan") {
                            if (signature == null) padOpen = true else {
                                val r = fittedRect()
                                if (r != null && !showSig) {
                                    sigOffset = Offset(r.left + r.width() * 0.55f, r.top + r.height() * 0.78f)
                                }
                                showSig = true
                            }
                        }
                        ToolButton(Icons.Filled.BrandingWatermark, "Watermark") { watermarkOpen = true }
                        ToolButton(Icons.Filled.TextFields, "Teks") { openOcr(index) }
                    }
                    if (signature != null) {
                        Text(
                            "Buat tanda tangan baru",
                            color = Color(0xFF9FB3BA), fontSize = 11.sp,
                            modifier = Modifier.align(Alignment.CenterHorizontally).clickable { padOpen = true }.padding(bottom = 6.dp)
                        )
                    }
                }
            }
        }
        busy?.let { LoadingOverlay(it) }
    }

    if (padOpen) {
        SignaturePadDialog(onDismiss = { padOpen = false }) { bmp ->
            padOpen = false
            signature = bmp
            scope.launch(Dispatchers.IO) {
                sigFile.outputStream().use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
            }
            val r = fittedRect()
            if (r != null) sigOffset = Offset(r.left + r.width() * 0.55f, r.top + r.height() * 0.78f)
            showSig = true
        }
    }
    if (watermarkOpen) {
        TextInputDialog(
            "Watermark", params.watermark, confirm = "Terapkan", label = "Teks watermark (kosongkan untuk hapus)",
            onDismiss = { watermarkOpen = false }
        ) {
            params = params.copy(watermark = it)
            watermarkOpen = false
        }
    }
}

@Composable
private fun SliderRow(label: String, value: Float, range: ClosedFloatingPointRange<Float>, onChange: (Float) -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(label, color = Color.White, fontSize = 12.sp, modifier = Modifier.width(80.dp))
        Slider(
            value = value, onValueChange = onChange, valueRange = range,
            colors = SliderDefaults.colors(thumbColor = Brand, activeTrackColor = Brand),
            modifier = Modifier.weight(1f)
        )
    }
}

@Composable
private fun ToolButton(icon: ImageVector, label: String, onClick: () -> Unit) {
    Column(
        Modifier.clip(RoundedCornerShape(10.dp)).clickable(onClick = onClick).padding(horizontal = 8.dp, vertical = 4.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Icon(icon, label, tint = Color.White)
        Text(label, color = Color.White, fontSize = 10.sp)
    }
}
