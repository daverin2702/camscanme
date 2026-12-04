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
import androidx.compose.foundation.gestures.detectTapGestures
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.Undo
import androidx.compose.material.icons.filled.BrandingWatermark
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.ChevronLeft
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Draw
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Flip
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.RotateLeft
import androidx.compose.material.icons.filled.RotateRight
import androidx.compose.material.icons.filled.TextFields
import androidx.compose.material.icons.filled.Title
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.TabRowDefaults
import androidx.compose.material3.TabRowDefaults.tabIndicatorOffset
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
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
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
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

/** Coretan bebas. Koordinat dinormalisasi 0..1 terhadap gambar; tebal relatif terhadap lebar gambar. */
private data class Ink(val points: List<Offset>, val color: Color, val widthFrac: Float, val kind: PenKind, val fill: Int = 0)

/** Teks tambahan. pos = kiri-baseline (0..1); sizeFrac = tinggi huruf relatif lebar gambar. */
private data class TextMark(val text: String, val pos: Offset, val sizeFrac: Float, val color: Color, val bold: Boolean)

private enum class PenKind(val label: String) { PEN("Pena"), HIGHLIGHT("Stabilo"), WHITEOUT("Tip-Ex"), ERASE("Hapus Cerdas"), MOSAIC("Mosaik") }

private val penColors = listOf(Color.Black, Color(0xFF1546C9), Color(0xFFD32F2F), Color(0xFF2E7D32))
private val highlightColors = listOf(Color(0xFFFFEB3B), Color(0xFF76FF03), Color(0xFF18FFFF), Color(0xFFFF80AB))

/** Versi kotak-kotak (mosaik) dari gambar, untuk menyamarkan data. */
private fun pixelate(b: Bitmap): Bitmap {
    val block = maxOf(6, b.width / 45)
    val small = Bitmap.createScaledBitmap(b, maxOf(1, b.width / block), maxOf(1, b.height / block), false)
    return Bitmap.createScaledBitmap(small, b.width, b.height, false)
}

/** Warna latar di sekitar goresan Hapus Cerdas (diambil dari gambar). */
private fun eraseFill(bmp: Bitmap, pts: List<Offset>, widthFrac: Float): Int {
    val pad = widthFrac * bmp.width
    val l = (pts.minOf { it.x } * bmp.width - pad * 1.5f).toInt()
    val t = (pts.minOf { it.y } * bmp.height - pad * 1.5f).toInt()
    val r = (pts.maxOf { it.x } * bmp.width + pad * 1.5f).toInt()
    val b = (pts.maxOf { it.y } * bmp.height + pad * 1.5f).toInt()
    return ImageFilters.sampleBackground(bmp, l, t, r, b)
}

private fun textPaint(sizePx: Float, color: Color, bold: Boolean) = Paint(Paint.ANTI_ALIAS_FLAG).apply {
    textSize = sizePx
    this.color = color.toArgb()
    isFakeBoldText = bold
}

private fun inkPaint(widthPx: Float, ink: Ink) = Paint(Paint.ANTI_ALIAS_FLAG).apply {
    style = Paint.Style.STROKE
    strokeWidth = widthPx
    strokeJoin = Paint.Join.ROUND
    when (ink.kind) {
        PenKind.PEN -> { color = ink.color.toArgb(); strokeCap = Paint.Cap.ROUND }
        PenKind.HIGHLIGHT -> { color = ink.color.copy(alpha = 0.38f).toArgb(); strokeCap = Paint.Cap.SQUARE }
        PenKind.WHITEOUT -> { color = android.graphics.Color.WHITE; strokeCap = Paint.Cap.SQUARE }
        PenKind.ERASE -> { color = ink.fill; strokeCap = Paint.Cap.ROUND }
        PenKind.MOSAIC -> { color = android.graphics.Color.GRAY; strokeCap = Paint.Cap.ROUND }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun EditorScreen(
    docId: String,
    index: Int,
    onBack: () -> Unit,
    onIndexChange: (Int) -> Unit,
    openOcr: (Int) -> Unit,
    startTool: String? = null,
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
    var boxSize by remember { mutableStateOf(IntSize.Zero) }

    // tanda tangan
    val sigFile = remember { File(context.filesDir, "signature.png") }
    var signature by remember { mutableStateOf<Bitmap?>(null) }
    var showSig by remember(pageName) { mutableStateOf(false) }
    var sigPos by remember(pageName) { mutableStateOf(Offset(0.55f, 0.78f)) }
    var sigFrac by remember(pageName) { mutableStateOf(0.3f) }
    var padOpen by remember { mutableStateOf(false) }
    var watermarkOpen by remember { mutableStateOf(false) }

    // anotasi
    val inks = remember(pageName) { mutableStateListOf<Ink>() }
    var currentInk by remember { mutableStateOf<List<Offset>>(emptyList()) }
    val texts = remember(pageName) { mutableStateListOf<TextMark>() }
    var drawMode by remember(pageName) { mutableStateOf(false) }
    var penKind by remember { mutableStateOf(PenKind.PEN) }
    var penColor by remember { mutableStateOf(Color.Black) }
    var penWidth by remember { mutableStateOf(0.006f) }
    var textDialog by remember { mutableStateOf<Int?>(null) } // -1 = baru
    val history = remember(pageName) { mutableStateListOf<String>() } // "ink" | "text" urutan untuk undo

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
            val small = withContext(Dispatchers.Default) {
                val f = 220f / maxOf(pb.width, pb.height)
                Bitmap.createScaledBitmap(pb, (pb.width * f).roundToInt().coerceAtLeast(1), (pb.height * f).roundToInt().coerceAtLeast(1), true)
            }
            ScanFilter.entries.forEach { flt ->
                thumbs[flt] = withContext(Dispatchers.Default) { ImageFilters.applyFilter(small, flt) }
            }
        }
    }

    // Mulai langsung dari alat tertentu (Tanda tangani / Hapus Cerdas)
    var startHandled by remember(pageName) { mutableStateOf(false) }
    LaunchedEffect(preview != null, signature) {
        if (preview == null || startHandled) return@LaunchedEffect
        when (startTool) {
            "sign" -> if (signature != null) showSig = true else if (!sigFile.exists()) padOpen = true else return@LaunchedEffect
            "erase" -> { drawMode = true; penKind = PenKind.ERASE; penWidth = 0.035f }
            "pen" -> { drawMode = true; penKind = PenKind.PEN; penColor = penColors[0]; penWidth = 0.006f }
            "mosaic" -> { drawMode = true; penKind = PenKind.MOSAIC; penWidth = 0.05f }
            "text" -> textDialog = -1
            "filter" -> tab = 0
            "adjust" -> tab = 1
        }
        startHandled = true
    }

    LaunchedEffect(previewBase, params) {
        val pb = previewBase ?: return@LaunchedEffect
        preview = withContext(Dispatchers.Default) { ImageFilters.render(pb, params) }
    }
    var mosaicPreview by remember(pageName) { mutableStateOf<Bitmap?>(null) }
    LaunchedEffect(preview) {
        val p = preview ?: return@LaunchedEffect
        mosaicPreview = withContext(Dispatchers.Default) { pixelate(p) }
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

    fun toNorm(p: Offset): Offset? {
        val r = fittedRect() ?: return null
        return Offset((p.x - r.left) / r.width(), (p.y - r.top) / r.height())
    }

    fun hitText(p: Offset): Int? {
        val r = fittedRect() ?: return null
        for (i in texts.indices.reversed()) {
            val t = texts[i]
            val paint = textPaint(t.sizeFrac * r.width(), t.color, t.bold)
            val x = r.left + t.pos.x * r.width()
            val y = r.top + t.pos.y * r.height()
            val w = paint.measureText(t.text)
            val pad = 12f
            if (p.x in (x - pad)..(x + w + pad) && p.y in (y - paint.textSize - pad)..(y + paint.textSize * 0.3f + pad)) return i
        }
        return null
    }

    fun clearOverlays() {
        inks.clear(); texts.clear(); history.clear(); showSig = false
    }

    fun undo() {
        when (history.removeLastOrNull()) {
            "ink" -> inks.removeLastOrNull()
            "text" -> texts.removeLastOrNull()
        }
    }

    fun hasEdits() = inks.isNotEmpty() || texts.isNotEmpty() || showSig || params != EditParams()

    fun save() {
        val b = base ?: return
        val d = doc ?: return
        val sig = if (showSig) signature else null
        val sp = sigPos
        val frac = sigFrac
        val p = params
        val inkList = inks.toList()
        val textList = texts.toList()
        scope.launch {
            busy = "Menyimpan…"
            val out = withContext(Dispatchers.Default) {
                var r = ImageFilters.render(b, p)
                if (sig != null || inkList.isNotEmpty() || textList.isNotEmpty()) {
                    if (!r.isMutable) r = r.copy(Bitmap.Config.ARGB_8888, true)
                    val c = Canvas(r)
                    val W = r.width.toFloat()
                    val H = r.height.toFloat()
                    val mosaicFull = if (inkList.any { it.kind == PenKind.MOSAIC }) pixelate(r) else null
                    inkList.forEach { inkIn ->
                        val ink = if (inkIn.kind == PenKind.ERASE) inkIn.copy(fill = eraseFill(r, inkIn.points, inkIn.widthFrac)) else inkIn
                        val path = android.graphics.Path()
                        path.moveTo(ink.points[0].x * W, ink.points[0].y * H)
                        for (i in 1 until ink.points.size) path.lineTo(ink.points[i].x * W, ink.points[i].y * H)
                        val paint = inkPaint(ink.widthFrac * W, ink)
                        if (ink.kind == PenKind.MOSAIC && mosaicFull != null) {
                            paint.shader = android.graphics.BitmapShader(mosaicFull, android.graphics.Shader.TileMode.CLAMP, android.graphics.Shader.TileMode.CLAMP)
                        }
                        c.drawPath(path, paint)
                    }
                    textList.forEach { t ->
                        c.drawText(t.text, t.pos.x * W, t.pos.y * H, textPaint(t.sizeFrac * W, t.color, t.bold))
                    }
                    if (sig != null) {
                        val x = sp.x * W
                        val y = sp.y * H
                        val w = frac * W
                        val h = w * sig.height / sig.width
                        c.drawBitmap(sig, null, RectF(x, y, x + w, y + h), Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG))
                    }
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
                            val canPrev = index > 0
                            val canNext = doc != null && index < doc.pages.lastIndex
                            IconButton(onClick = {
                                if (canPrev) { if (hasEdits()) toast("Simpan dulu sebelum pindah halaman") else onIndexChange(index - 1) }
                            }, enabled = canPrev) {
                                Icon(Icons.Filled.ChevronLeft, "Sebelumnya", tint = if (canPrev) Color.White else Color.Gray)
                            }
                            Text("${index + 1} / ${doc?.pages?.size ?: 0}", fontSize = 16.sp)
                            IconButton(onClick = {
                                if (canNext) { if (hasEdits()) toast("Simpan dulu sebelum pindah halaman") else onIndexChange(index + 1) }
                            }, enabled = canNext) {
                                Icon(Icons.Filled.ChevronRight, "Berikutnya", tint = if (canNext) Color.White else Color.Gray)
                            }
                        }
                    },
                    actions = {
                        IconButton(onClick = { params = EditParams(); clearOverlays(); drawMode = false }) {
                            Icon(Icons.Filled.Refresh, "Atur ulang")
                        }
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

                    // Lapisan anotasi: coretan + teks
                    androidx.compose.foundation.Canvas(
                        Modifier
                            .fillMaxSize()
                            .pointerInput(drawMode, penKind, penColor, penWidth) {
                                if (drawMode) {
                                    detectDragGestures(
                                        onDragStart = { pos -> currentInk = listOfNotNull(toNorm(pos)) },
                                        onDrag = { change, _ ->
                                            change.consume()
                                            toNorm(change.position)?.let { currentInk = currentInk + it }
                                        },
                                        onDragEnd = {
                                            if (currentInk.size > 1) {
                                                val fill = if (penKind == PenKind.ERASE) preview?.let { eraseFill(it, currentInk, penWidth) } ?: 0 else 0
                                                inks.add(Ink(currentInk, penColor, penWidth, penKind, fill))
                                                history.add("ink")
                                            }
                                            currentInk = emptyList()
                                        },
                                        onDragCancel = { currentInk = emptyList() }
                                    )
                                } else {
                                    var dragging: Int? = null
                                    detectDragGestures(
                                        onDragStart = { pos -> dragging = hitText(pos) },
                                        onDrag = { change, drag ->
                                            val i = dragging
                                            val r = fittedRect()
                                            if (i != null && r != null && i in texts.indices) {
                                                change.consume()
                                                val t = texts[i]
                                                texts[i] = t.copy(pos = Offset(t.pos.x + drag.x / r.width(), t.pos.y + drag.y / r.height()))
                                            }
                                        },
                                        onDragEnd = { dragging = null },
                                        onDragCancel = { dragging = null }
                                    )
                                }
                            }
                            .pointerInput(drawMode) {
                                if (!drawMode) detectTapGestures { pos -> hitText(pos)?.let { textDialog = it } }
                            }
                    ) {
                        val r = fittedRect() ?: return@Canvas
                        fun pathOf(pts: List<Offset>) = Path().apply {
                            moveTo(r.left + pts[0].x * r.width(), r.top + pts[0].y * r.height())
                            for (i in 1 until pts.size) lineTo(r.left + pts[i].x * r.width(), r.top + pts[i].y * r.height())
                        }
                        fun drawInk(ink: Ink) {
                            if (ink.points.size < 2) return
                            val (col, cap) = when (ink.kind) {
                                PenKind.PEN -> ink.color to StrokeCap.Round
                                PenKind.HIGHLIGHT -> ink.color.copy(alpha = 0.38f) to StrokeCap.Square
                                PenKind.WHITEOUT -> Color.White to StrokeCap.Square
                                PenKind.ERASE -> (if (ink.fill == 0) Color.White.copy(alpha = 0.6f) else Color(ink.fill)) to StrokeCap.Round
                                PenKind.MOSAIC -> Color.Gray to StrokeCap.Round
                            }
                            if (ink.kind == PenKind.MOSAIC) {
                                val mp = mosaicPreview
                                if (mp != null) {
                                    drawIntoCanvas { cv ->
                                        val sh = android.graphics.BitmapShader(mp, android.graphics.Shader.TileMode.CLAMP, android.graphics.Shader.TileMode.CLAMP)
                                        sh.setLocalMatrix(android.graphics.Matrix().apply {
                                            setRectToRect(RectF(0f, 0f, mp.width.toFloat(), mp.height.toFloat()), r, android.graphics.Matrix.ScaleToFit.FILL)
                                        })
                                        val p = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                                            style = Paint.Style.STROKE; strokeWidth = ink.widthFrac * r.width()
                                            strokeCap = Paint.Cap.ROUND; strokeJoin = Paint.Join.ROUND; shader = sh
                                        }
                                        val path = android.graphics.Path()
                                        path.moveTo(r.left + ink.points[0].x * r.width(), r.top + ink.points[0].y * r.height())
                                        for (k in 1 until ink.points.size) path.lineTo(r.left + ink.points[k].x * r.width(), r.top + ink.points[k].y * r.height())
                                        cv.nativeCanvas.drawPath(path, p)
                                    }
                                }
                                return
                            }
                            drawPath(
                                pathOf(ink.points), col,
                                style = Stroke(width = ink.widthFrac * r.width(), cap = cap, join = StrokeJoin.Round)
                            )
                        }
                        inks.forEach { drawInk(it) }
                        if (currentInk.size > 1) drawInk(Ink(currentInk, penColor, penWidth, penKind))
                        drawIntoCanvas { cv ->
                            texts.forEach { t ->
                                cv.nativeCanvas.drawText(
                                    t.text,
                                    r.left + t.pos.x * r.width(),
                                    r.top + t.pos.y * r.height(),
                                    textPaint(t.sizeFrac * r.width(), t.color, t.bold)
                                )
                            }
                        }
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
                                .offset {
                                    IntOffset(
                                        (rect.left + sigPos.x * rect.width()).roundToInt(),
                                        (rect.top + sigPos.y * rect.height()).roundToInt()
                                    )
                                }
                                .size(with(density) { wPx.toDp() }, with(density) { hPx.toDp() })
                                .border(1.dp, Brand.copy(alpha = 0.8f))
                                .pointerInput(Unit) {
                                    detectDragGestures { change, drag ->
                                        change.consume()
                                        val r = fittedRect() ?: return@detectDragGestures
                                        sigPos = Offset(sigPos.x + drag.x / r.width(), sigPos.y + drag.y / r.height())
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
                    if (drawMode) {
                        PenPanel(
                            kind = penKind, color = penColor, width = penWidth,
                            onKind = {
                                penKind = it
                                penColor = when (it) {
                                    PenKind.HIGHLIGHT -> highlightColors[0]
                                    else -> penColors[0]
                                }
                                penWidth = when (it) {
                                    PenKind.PEN -> 0.006f
                                    PenKind.HIGHLIGHT -> 0.025f
                                    PenKind.WHITEOUT -> 0.03f
                                    PenKind.ERASE -> 0.035f
                                    PenKind.MOSAIC -> 0.05f
                                }
                            },
                            onColor = { penColor = it },
                            onWidth = { penWidth = it },
                            canUndo = history.isNotEmpty(),
                            onUndo = { undo() },
                            onDone = { drawMode = false },
                        )
                    } else {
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
                            Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(vertical = 6.dp, horizontal = 4.dp),
                            horizontalArrangement = Arrangement.spacedBy(2.dp)
                        ) {
                            ToolButton(Icons.Filled.RotateLeft, "Putar kiri") {
                                params = params.copy(rotation = (params.rotation + 270) % 360); clearOverlays()
                            }
                            ToolButton(Icons.Filled.RotateRight, "Putar kanan") {
                                params = params.copy(rotation = (params.rotation + 90) % 360); clearOverlays()
                            }
                            ToolButton(Icons.Filled.Flip, "Balik ↔") { params = params.copy(flipH = !params.flipH); clearOverlays() }
                            ToolButton(Icons.Filled.Flip, "Balik ↕") { params = params.copy(flipV = !params.flipV); clearOverlays() }
                            ToolButton(Icons.Filled.Edit, "Coret") { drawMode = true }
                            ToolButton(Icons.Filled.Title, "Tambah teks") { textDialog = -1 }
                            ToolButton(Icons.Filled.Draw, "Tanda tangan") {
                                if (signature == null) padOpen = true else showSig = true
                            }
                            ToolButton(Icons.Filled.BrandingWatermark, "Watermark") { watermarkOpen = true }
                            ToolButton(Icons.Filled.TextFields, "OCR") { openOcr(index) }
                            if (history.isNotEmpty()) ToolButton(Icons.AutoMirrored.Filled.Undo, "Urungkan") { undo() }
                        }
                        Text(
                            if (texts.isNotEmpty()) "Geser teks untuk memindah · ketuk teks untuk mengubah/hapus"
                            else if (signature != null) "Buat tanda tangan baru" else "",
                            color = Color(0xFF9FB3BA), fontSize = 11.sp,
                            modifier = Modifier
                                .align(Alignment.CenterHorizontally)
                                .clickable(enabled = texts.isEmpty() && signature != null) { padOpen = true }
                                .padding(bottom = 6.dp)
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
            sigPos = Offset(0.55f, 0.78f)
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
    textDialog?.let { idx ->
        val existing = texts.getOrNull(idx)
        TextMarkDialog(
            initial = existing,
            onDismiss = { textDialog = null },
            onDelete = if (existing != null) ({
                texts.removeAt(idx)
                history.remove("text")
                textDialog = null
            }) else null,
        ) { text, size, color, bold ->
            if (text.isNotBlank()) {
                if (existing != null) texts[idx] = existing.copy(text = text, sizeFrac = size, color = color, bold = bold)
                else {
                    texts.add(TextMark(text, Offset(0.1f, 0.15f + 0.06f * (texts.size % 10)), size, color, bold))
                    history.add("text")
                }
            }
            textDialog = null
        }
    }
}

@Composable
private fun PenPanel(
    kind: PenKind,
    color: Color,
    width: Float,
    onKind: (PenKind) -> Unit,
    onColor: (Color) -> Unit,
    onWidth: (Float) -> Unit,
    canUndo: Boolean,
    onUndo: () -> Unit,
    onDone: () -> Unit,
) {
    Column(Modifier.padding(horizontal = 12.dp, vertical = 8.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            PenKind.entries.forEach { k ->
                val sel = k == kind
                Text(
                    k.label,
                    color = if (sel) Color.White else Color(0xFF9FB3BA),
                    fontWeight = if (sel) FontWeight.Bold else FontWeight.Normal,
                    modifier = Modifier
                        .clip(RoundedCornerShape(16.dp))
                        .background(if (sel) Brand else Color.Transparent)
                        .clickable { onKind(k) }
                        .padding(horizontal = 12.dp, vertical = 6.dp)
                )
            }
            Spacer(Modifier.weight(1f))
            IconButton(onClick = onUndo, enabled = canUndo) {
                Icon(Icons.AutoMirrored.Filled.Undo, "Urungkan", tint = if (canUndo) Color.White else Color.Gray)
            }
            TextButton(onClick = onDone) { Text("Selesai", color = Brand, fontWeight = FontWeight.Bold) }
        }
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(top = 6.dp)) {
            if (kind == PenKind.MOSAIC) {
                Text("Usap bagian yang ingin disamarkan (nomor, wajah, data pribadi).", color = Color(0xFF9FB3BA), fontSize = 12.sp)
            } else if (kind == PenKind.ERASE) {
                Text("Usap bagian yang ingin dihapus (noda, tulisan, cap). Diisi warna kertas di sekitarnya.", color = Color(0xFF9FB3BA), fontSize = 12.sp)
            } else if (kind != PenKind.WHITEOUT) {
                (if (kind == PenKind.HIGHLIGHT) highlightColors else penColors).forEach { c ->
                    Box(
                        Modifier
                            .padding(end = 10.dp)
                            .size(28.dp)
                            .clip(CircleShape)
                            .background(c)
                            .then(if (c == color) Modifier.border(3.dp, Color.White, CircleShape) else Modifier)
                            .clickable { onColor(c) }
                    )
                }
            } else {
                Text("Tutup tulisan lama dengan warna putih", color = Color(0xFF9FB3BA), fontSize = 12.sp)
            }
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("Tebal", color = Color.White, fontSize = 12.sp, modifier = Modifier.width(48.dp))
            Slider(
                value = width, onValueChange = onWidth, valueRange = 0.002f..0.06f,
                colors = SliderDefaults.colors(thumbColor = Brand, activeTrackColor = Brand),
                modifier = Modifier.weight(1f)
            )
        }
        Text("Gambar langsung di halaman dengan jari", color = Color(0xFF9FB3BA), fontSize = 11.sp)
    }
}

@Composable
private fun TextMarkDialog(
    initial: TextMark?,
    onDismiss: () -> Unit,
    onDelete: (() -> Unit)?,
    onConfirm: (String, Float, Color, Boolean) -> Unit,
) {
    var text by remember { mutableStateOf(initial?.text ?: "") }
    var size by remember { mutableStateOf(initial?.sizeFrac ?: 0.035f) }
    var color by remember { mutableStateOf(initial?.color ?: Color.Black) }
    var bold by remember { mutableStateOf(initial?.bold ?: false) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (initial == null) "Tambah teks" else "Ubah teks") },
        text = {
            Column {
                OutlinedTextField(
                    value = text, onValueChange = { text = it },
                    label = { Text("Teks") }, singleLine = true, modifier = Modifier.fillMaxWidth()
                )
                Spacer(Modifier.height(10.dp))
                Text("Ukuran huruf", fontSize = 13.sp)
                Slider(
                    value = size, onValueChange = { size = it }, valueRange = 0.015f..0.1f,
                    colors = SliderDefaults.colors(thumbColor = Brand, activeTrackColor = Brand)
                )
                Row(verticalAlignment = Alignment.CenterVertically) {
                    penColors.forEach { c ->
                        Box(
                            Modifier
                                .padding(end = 10.dp)
                                .size(28.dp)
                                .clip(CircleShape)
                                .background(c)
                                .then(if (c == color) Modifier.border(3.dp, Brand, CircleShape) else Modifier)
                                .clickable { color = c }
                        )
                    }
                    Spacer(Modifier.weight(1f))
                    Text(
                        "B",
                        fontWeight = FontWeight.Black,
                        color = if (bold) Color.White else MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier
                            .clip(RoundedCornerShape(6.dp))
                            .background(if (bold) Brand else Color(0xFFE8ECEE))
                            .clickable { bold = !bold }
                            .padding(horizontal = 12.dp, vertical = 4.dp)
                    )
                }
            }
        },
        confirmButton = { TextButton(onClick = { onConfirm(text.trim(), size, color, bold) }) { Text("OK") } },
        dismissButton = {
            Row {
                if (onDelete != null) TextButton(onClick = onDelete) { Text("Hapus", color = MaterialTheme.colorScheme.error) }
                TextButton(onClick = onDismiss) { Text("Batal") }
            }
        },
    )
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
        Modifier.width(72.dp).clip(RoundedCornerShape(10.dp)).clickable(onClick = onClick).padding(vertical = 4.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Icon(icon, label, tint = Color.White)
        Text(label, color = Color.White, fontSize = 10.sp, maxLines = 1)
    }
}
