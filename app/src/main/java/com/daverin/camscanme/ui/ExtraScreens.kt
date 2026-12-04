package com.daverin.camscanme.ui

import android.graphics.Bitmap
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.ArrowDownward
import androidx.compose.material.icons.filled.ArrowUpward
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.ui.zIndex
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.material.icons.filled.SwapVert
import androidx.compose.material.icons.filled.VerticalAlignBottom
import androidx.compose.material.icons.filled.VerticalAlignTop
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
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
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.daverin.camscanme.data.DocStore
import com.daverin.camscanme.util.BitmapUtils
import com.daverin.camscanme.util.Counter
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

@Composable
fun SimpleTopBar(title: String, onBack: () -> Unit, actions: @Composable () -> Unit = {}) {
    Row(
        Modifier.fillMaxWidth().background(Header).statusBarsPadding().padding(horizontal = 4.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Kembali", tint = TextMain) }
        Spacer(Modifier.width(8.dp))
        Text(title, color = TextMain, fontSize = 22.sp, modifier = Modifier.weight(1f))
        actions()
    }
}

// ============================ ALAT PDF ============================

@Composable
fun PdfToolsScreen(nav: Nav, onBack: () -> Unit) {
    val tools = rememberToolRunner(nav)
    Column(Modifier.fillMaxSize().background(Bg)) {
        SimpleTopBar("Alat PDF", onBack)
        Column(Modifier.verticalScroll(rememberScrollState()).navigationBarsPadding()) {
            Text("Konversi PDF", color = TextMain, fontSize = 22.sp, modifier = Modifier.padding(start = 20.dp, top = 22.dp, bottom = 12.dp))
            ToolGrid(
                listOf(ToolId.TO_WORD, ToolId.TO_EXCEL, ToolId.TO_PPT, ToolId.PDF_TO_IMG, ToolId.PDF_TO_LONG),
                { tools(it) }
            )
            Text("Edit", color = TextMain, fontSize = 22.sp, modifier = Modifier.padding(start = 20.dp, top = 18.dp, bottom = 12.dp))
            ToolGrid(
                listOf(ToolId.SIGN, ToolId.WATERMARK, ToolId.COMPRESS, ToolId.MERGE, ToolId.SPLIT, ToolId.REORDER, ToolId.LOCK),
                { tools(it) },
                labelOf = {
                    when (it) {
                        ToolId.COMPRESS -> "Kompres PDF"
                        ToolId.LOCK -> "Proteksi PDF"
                        else -> it.label
                    }
                }
            )
            Row(
                Modifier.padding(16.dp).fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(Header)
                    .clickable { tools(ToolId.IMPORT_FILE) }.padding(18.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(Modifier.size(28.dp).clip(RoundedCornerShape(14.dp)).background(Brand), contentAlignment = Alignment.Center) {
                    Icon(Icons.Filled.Info, null, tint = Color.White, modifier = Modifier.size(20.dp))
                }
                Spacer(Modifier.width(12.dp))
                Text("Kelola dokumen dari aplikasi lain dengan mudah.", color = TextMain, fontSize = 17.sp, modifier = Modifier.weight(1f))
                Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, null, tint = Brand)
            }
        }
    }
}

// ============================ URUTKAN ULANG ============================

/** Urutkan Ulang Halaman: tahan lalu seret untuk memindah; centang untuk memilih (hapus). */
@Composable
fun ReorderScreen(docId: String, onBack: () -> Unit) {
    val context = LocalContext.current
    val store = remember { DocStore.get(context) }
    val doc = remember { store.get(docId) }
    val scope = rememberCoroutineScope()
    if (doc == null) { LaunchedEffect(Unit) { onBack() }; return }
    var pages by remember { mutableStateOf(doc.pages) }
    var selected by remember { mutableStateOf(setOf<String>()) }
    var dragKey by remember { mutableStateOf<String?>(null) }
    var dragOffset by remember { mutableStateOf(androidx.compose.ui.geometry.Offset.Zero) }
    val gridState = androidx.compose.foundation.lazy.grid.rememberLazyGridState()

    fun save() {
        scope.launch {
            store.setPageOrder(doc.id, pages)
            onBack()
        }
    }

    Column(Modifier.fillMaxSize().background(Bg)) {
        Row(
            Modifier.fillMaxWidth().background(Header).statusBarsPadding().padding(horizontal = 16.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Spacer(Modifier.weight(1f))
            Text(
                if (selected.isEmpty()) "${pages.size} halaman" else "${selected.size} dipilih",
                color = TextMain, fontSize = 22.sp, fontWeight = FontWeight.SemiBold
            )
            Spacer(Modifier.weight(1f))
            Text(
                if (selected.size == pages.size) "Batal Pilih" else "Pilih Semua", color = Brand, fontSize = 17.sp,
                modifier = Modifier.clickable { selected = if (selected.size == pages.size) emptySet() else pages.toSet() }
            )
        }
        Row(Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Filled.Info, null, tint = TextSub, modifier = Modifier.size(20.dp))
            Spacer(Modifier.width(8.dp))
            Text("Tahan dan seret untuk mengurutkan ulang", color = TextSub, fontSize = 15.sp)
        }
        androidx.compose.foundation.lazy.grid.LazyVerticalGrid(
            columns = androidx.compose.foundation.lazy.grid.GridCells.Fixed(2),
            state = gridState,
            modifier = Modifier.weight(1f).pointerInput(Unit) {
                detectDragGesturesAfterLongPress(
                    onDragStart = { pos ->
                        val hit = gridState.layoutInfo.visibleItemsInfo.firstOrNull { info ->
                            pos.x >= info.offset.x && pos.x <= info.offset.x + info.size.width &&
                                pos.y >= info.offset.y && pos.y <= info.offset.y + info.size.height
                        }
                        dragKey = hit?.key as? String
                        dragOffset = androidx.compose.ui.geometry.Offset.Zero
                    },
                    onDragEnd = { dragKey = null; dragOffset = androidx.compose.ui.geometry.Offset.Zero },
                    onDragCancel = { dragKey = null; dragOffset = androidx.compose.ui.geometry.Offset.Zero },
                ) { change, amount ->
                    val key = dragKey ?: return@detectDragGesturesAfterLongPress
                    change.consume()
                    dragOffset += amount
                    val items = gridState.layoutInfo.visibleItemsInfo
                    val cur = items.firstOrNull { it.key == key } ?: return@detectDragGesturesAfterLongPress
                    val cx = cur.offset.x + cur.size.width / 2f + dragOffset.x
                    val cy = cur.offset.y + cur.size.height / 2f + dragOffset.y
                    val target = items.firstOrNull { it.key != key &&
                        cx >= it.offset.x && cx <= it.offset.x + it.size.width &&
                        cy >= it.offset.y && cy <= it.offset.y + it.size.height }
                    if (target != null) {
                        val from = pages.indexOf(key)
                        val to = pages.indexOf(target.key as String)
                        if (from >= 0 && to >= 0) {
                            pages = pages.toMutableList().apply { add(to, removeAt(from)) }
                            dragOffset += androidx.compose.ui.geometry.Offset(
                                (cur.offset.x - target.offset.x).toFloat(), (cur.offset.y - target.offset.y).toFloat()
                            )
                        }
                    }
                    // gulir otomatis di tepi
                    val vh = gridState.layoutInfo.viewportSize.height
                    if (change.position.y > vh - 150) scope.launch { gridState.scrollBy(25f) }
                    else if (change.position.y < 150) scope.launch { gridState.scrollBy(-25f) }
                }
            },
            contentPadding = androidx.compose.foundation.layout.PaddingValues(14.dp),
            horizontalArrangement = Arrangement.spacedBy(14.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            items(pages.size, key = { pages[it] }) { i ->
                val p = pages[i]
                val dragging = p == dragKey
                val sel = p in selected
                Column(
                    Modifier
                        .then(if (dragging) Modifier.zIndex(1f).graphicsLayer {
                            translationX = dragOffset.x; translationY = dragOffset.y; scaleX = 1.05f; scaleY = 1.05f; alpha = 0.9f
                        } else Modifier)
                        .clickable { selected = if (sel) selected - p else selected + p },
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Box(
                        Modifier.fillMaxWidth().aspectRatio(0.71f).background(Color.White)
                            .then(if (sel || dragging) Modifier.border(3.dp, Brand) else Modifier)
                    ) {
                        AsyncImage(
                            model = store.pageFile(doc.id, p), contentDescription = null, contentScale = ContentScale.Fit,
                            modifier = Modifier.fillMaxSize()
                        )
                        Box(
                            Modifier.align(Alignment.TopEnd).padding(10.dp).size(28.dp).clip(RoundedCornerShape(4.dp))
                                .then(if (sel) Modifier.background(Brand) else Modifier.border(2.dp, Color(0xFFBBBBBB), RoundedCornerShape(4.dp))),
                            contentAlignment = Alignment.Center
                        ) { if (sel) Icon(Icons.Filled.Check, null, tint = Color.White, modifier = Modifier.size(20.dp)) }
                    }
                    Spacer(Modifier.height(8.dp))
                    Text(
                        "${i + 1}", color = if (sel) Color.White else TextMain, fontSize = 18.sp,
                        modifier = Modifier.clip(RoundedCornerShape(4.dp)).background(if (sel) Brand else Color.Transparent)
                            .padding(horizontal = 10.dp, vertical = 2.dp)
                    )
                }
            }
        }
        Row(
            Modifier.fillMaxWidth().clip(RoundedCornerShape(topStart = 18.dp, topEnd = 18.dp)).background(Header)
                .navigationBarsPadding().padding(horizontal = 8.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(onClick = onBack) { Icon(Icons.Filled.Close, "Batal", tint = TextMain, modifier = Modifier.size(30.dp)) }
            Text("Urutkan Ulang Halaman", color = TextMain, fontSize = 20.sp, textAlign = androidx.compose.ui.text.style.TextAlign.Center, modifier = Modifier.weight(1f))
            if (selected.isNotEmpty() && selected.size < pages.size) {
                IconButton(onClick = { pages = pages.filter { it !in selected }; selected = emptySet() }) {
                    Icon(Icons.Filled.Delete, "Hapus yang dipilih", tint = TextMain)
                }
            }
            IconButton(onClick = { save() }) { Icon(Icons.Filled.Check, "Simpan", tint = TextMain, modifier = Modifier.size(32.dp)) }
        }
    }
}

// ============================ COUNTCAM ============================

@Composable
fun CountScreen(path: String, onBack: () -> Unit, onSaved: (String) -> Unit) {
    val context = LocalContext.current
    val store = remember { DocStore.get(context) }
    val scope = rememberCoroutineScope()
    var src by remember { mutableStateOf<Bitmap?>(null) }
    var result by remember { mutableStateOf<Counter.Result?>(null) }
    var invert by remember { mutableStateOf(false) }
    var sens by remember { mutableStateOf(0.5f) }
    var working by remember { mutableStateOf(true) }

    LaunchedEffect(path) {
        src = withContext(Dispatchers.IO) { BitmapUtils.decodeFile(File(path), 1800) }
        if (src == null) onBack()
    }
    LaunchedEffect(src, invert, sens) {
        val s = src ?: return@LaunchedEffect
        delay(150)
        working = true
        result = withContext(Dispatchers.Default) { Counter.count(s, invert, sens) }
        working = false
    }

    Column(Modifier.fillMaxSize().background(Bg)) {
        SimpleTopBar("CountCam", onBack)
        Box(Modifier.weight(1f).fillMaxWidth().padding(10.dp), contentAlignment = Alignment.Center) {
            val r = result
            if (r != null) Image(r.annotated.asImageBitmap(), "Hasil hitung", contentScale = ContentScale.Fit, modifier = Modifier.fillMaxSize())
            if (working) CircularProgressIndicator(color = Brand)
        }
        Column(Modifier.fillMaxWidth().background(Header).navigationBarsPadding().padding(16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("Jumlah", color = TextSub, fontSize = 16.sp, modifier = Modifier.weight(1f))
                Text("${result?.total ?: "-"}", color = Brand, fontSize = 40.sp, fontWeight = FontWeight.Bold)
            }
            Text("Tanda * = beberapa benda menempel dihitung dari luasnya. Hasil perkiraan, periksa kembali.", color = TextSub, fontSize = 12.sp)
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("Kepekaan", color = TextMain, fontSize = 13.sp, modifier = Modifier.width(80.dp))
                Slider(sens, { sens = it }, modifier = Modifier.weight(1f),
                    colors = SliderDefaults.colors(thumbColor = Brand, activeTrackColor = Brand))
            }
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedButton(onClick = { invert = !invert }, modifier = Modifier.weight(1f)) {
                    Text(if (invert) "Balik lagi" else "Balik objek/latar", color = TextMain)
                }
                Button(
                    onClick = {
                        val r = result ?: return@Button
                        scope.launch {
                            val d = store.createFromBitmaps(listOf(r.annotated), "CountCam ${r.total} benda", "photo")
                            d?.let { onSaved(it.id) }
                        }
                    },
                    modifier = Modifier.weight(1f),
                    colors = ButtonDefaults.buttonColors(containerColor = Brand)
                ) { Text("Simpan") }
            }
        }
    }
}
