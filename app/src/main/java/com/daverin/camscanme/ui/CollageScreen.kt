package com.daverin.camscanme.ui

import android.graphics.Bitmap
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.AddPhotoAlternate
import androidx.compose.material.icons.filled.BrandingWatermark
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.DeleteSweep
import androidx.compose.material.icons.filled.ViewQuilt
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.daverin.camscanme.data.DocStore
import com.daverin.camscanme.util.BitmapUtils
import com.daverin.camscanme.util.Collage
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** Sumber gambar: halaman dokumen (file) atau gambar tambahan dari galeri. */
private sealed class Src {
    data class Page(val file: java.io.File) : Src()
    data class Ext(val uri: android.net.Uri) : Src()
}

@Composable
fun CollageScreen(docId: String, onBack: () -> Unit, onDone: (String) -> Unit) {
    val context = LocalContext.current
    val store = remember { DocStore.get(context) }
    val scope = rememberCoroutineScope()
    val doc = remember { store.get(docId) }
    var sources by remember { mutableStateOf<List<Src>>(doc?.pages?.map { Src.Page(store.pageFile(docId, it)) } ?: emptyList()) }
    var template by remember { mutableStateOf(Collage.Template.R2C1) }
    var paper by remember { mutableStateOf(Collage.Paper.A4) }
    var watermark by remember { mutableStateOf("") }
    var showTemplates by remember { mutableStateOf(true) }
    var paperMenu by remember { mutableStateOf(false) }
    var wmDialog by remember { mutableStateOf(false) }
    var thumbs by remember { mutableStateOf<Map<Src, Bitmap>>(emptyMap()) }
    var previews by remember { mutableStateOf<List<Bitmap>>(emptyList()) }
    var busy by remember { mutableStateOf<String?>(null) }
    val listState = rememberLazyListState()
    val current by remember { derivedStateOf { listState.firstVisibleItemIndex } }

    suspend fun load(src: Src, max: Int): Bitmap? = withContext(Dispatchers.IO) {
        when (src) {
            is Src.Page -> BitmapUtils.decodeFile(src.file, max)
            is Src.Ext -> BitmapUtils.decodeUri(context, src.uri, max)
        }
    }

    LaunchedEffect(sources) {
        val m = thumbs.toMutableMap()
        sources.forEach { s -> if (s !in m) load(s, 600)?.let { m[s] = it } }
        thumbs = m
    }
    LaunchedEffect(thumbs, template, paper, watermark, sources) {
        val list = sources.mapNotNull { thumbs[it] }
        if (list.isEmpty()) { previews = emptyList(); return@LaunchedEffect }
        previews = withContext(Dispatchers.Default) {
            list.chunked(template.perPage).map { Collage.compose(it, template, paper, 3.2f, watermark.ifBlank { null }) }
        }
    }

    val gallery = rememberLauncherForActivityResult(ActivityResultContracts.PickMultipleVisualMedia(30)) { uris ->
        if (uris.isNotEmpty()) sources = sources + uris.map { Src.Ext(it) }
    }

    fun save() {
        scope.launch {
            busy = "Menyimpan…"
            val groups = sources.chunked(template.perPage)
            val d = store.createEmpty("${doc?.name ?: "Dokumen"} (gabungan)", "collage")
            groups.forEachIndexed { gi, g ->
                busy = "Menyimpan… ${gi + 1}/${groups.size}"
                val imgs = g.mapNotNull { load(it, 1800) }
                val page = withContext(Dispatchers.Default) { Collage.compose(imgs, template, paper, 8f, watermark.ifBlank { null }) }
                store.appendBitmap(d.id, page)
            }
            busy = null
            onDone(d.id)
        }
    }

    Column(Modifier.fillMaxSize().background(Bg)) {
        Row(
            Modifier.fillMaxWidth().background(Header).statusBarsPadding().padding(horizontal = 4.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Kembali", tint = TextMain) }
            Spacer(Modifier.width(8.dp))
            Text("Gabungkan Beberapa Gambar", color = TextMain, fontSize = 21.sp)
        }
        Box(Modifier.weight(1f).fillMaxWidth()) {
            LazyColumn(state = listState, modifier = Modifier.fillMaxSize(), contentPadding = androidx.compose.foundation.layout.PaddingValues(12.dp)) {
                items(previews) { p ->
                    Image(
                        p.asImageBitmap(), null, contentScale = ContentScale.FillWidth,
                        modifier = Modifier.fillMaxWidth().padding(bottom = 16.dp)
                    )
                }
            }
            if (previews.isNotEmpty()) {
                Text(
                    "${(current + 1).coerceAtMost(previews.size)}/${previews.size}", color = Color.White, fontSize = 16.sp,
                    modifier = Modifier.padding(20.dp).clip(RoundedCornerShape(6.dp)).background(Color(0xAA333333))
                        .padding(horizontal = 10.dp, vertical = 4.dp)
                )
            } else if (sources.isNotEmpty()) {
                CircularProgressIndicator(color = Brand, modifier = Modifier.align(Alignment.Center))
            }
        }
        if (showTemplates) {
            LazyRow(
                Modifier.fillMaxWidth().background(Color(0xFF26272B)).padding(vertical = 10.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 10.dp)
            ) {
                items(Collage.Template.entries) { t ->
                    val sel = t == template
                    Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.clickable { template = t }) {
                        Box(
                            Modifier.size(84.dp, 76.dp).clip(RoundedCornerShape(8.dp)).background(Color.White)
                                .then(if (sel) Modifier.border(3.dp, Brand, RoundedCornerShape(8.dp)) else Modifier)
                                .padding(8.dp)
                        ) { TemplateIcon(t, sel) }
                        Spacer(Modifier.height(4.dp))
                        Text(t.label, color = TextMain, fontSize = 12.sp)
                    }
                }
            }
        }
        Row(
            Modifier.fillMaxWidth().background(Header).navigationBarsPadding().padding(vertical = 10.dp, horizontal = 6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            CollageAction(Icons.Filled.ViewQuilt, "Template", active = showTemplates) { showTemplates = !showTemplates }
            CollageAction(Icons.Filled.BrandingWatermark, "Tambahkan\ntanda air") { wmDialog = true }
            Box(Modifier.weight(1f)) {
                Column(
                    Modifier.fillMaxWidth().clickable { paperMenu = true },
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Text(paper.label, color = TextMain, fontSize = 22.sp, fontWeight = FontWeight.Bold)
                    Text("Ukuran\nHalaman", color = TextMain, fontSize = 12.sp, textAlign = TextAlign.Center, lineHeight = 14.sp)
                }
                DropdownMenu(expanded = paperMenu, onDismissRequest = { paperMenu = false }) {
                    Collage.Paper.entries.forEach { p ->
                        DropdownMenuItem(text = { Text(p.label) }, onClick = { paper = p; paperMenu = false })
                    }
                }
            }
            CollageAction(Icons.Filled.AddPhotoAlternate, "Tambah\nGambar") {
                gallery.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
            }
            CollageAction(Icons.Filled.DeleteSweep, "Hapus Halaman\nSaat Ini") {
                val groups = sources.chunked(template.perPage)
                val i = current.coerceIn(0, (groups.size - 1).coerceAtLeast(0))
                if (groups.size > 1) sources = groups.filterIndexed { k, _ -> k != i }.flatten()
            }
            Box(
                Modifier.padding(start = 4.dp).size(64.dp, 48.dp).clip(RoundedCornerShape(8.dp)).background(Brand)
                    .clickable(enabled = previews.isNotEmpty()) { save() },
                contentAlignment = Alignment.Center
            ) { Icon(Icons.Filled.Check, "Simpan", tint = Color.White, modifier = Modifier.size(32.dp)) }
        }
    }

    busy?.let { LoadingOverlay(it) }
    if (wmDialog) {
        TextInputDialog("Tambahkan tanda air", watermark.ifBlank { "Hanya untuk " }, confirm = "Terapkan",
            label = "Teks (kosongkan untuk hapus)", onDismiss = { wmDialog = false }) { t ->
            wmDialog = false; watermark = t
        }
    }
}

@Composable
private fun androidx.compose.foundation.layout.RowScope.CollageAction(
    icon: ImageVector, label: String, active: Boolean = false, onClick: () -> Unit
) {
    Column(
        Modifier.weight(1f).clip(RoundedCornerShape(8.dp)).clickable(onClick = onClick).padding(vertical = 4.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Icon(icon, label, tint = if (active) Brand else TextMain, modifier = Modifier.size(30.dp))
        Text(label, color = if (active) Brand else TextMain, fontSize = 12.sp, textAlign = TextAlign.Center, lineHeight = 14.sp)
    }
}

@Composable
private fun TemplateIcon(t: Collage.Template, sel: Boolean) {
    val fill = if (sel) Color(0xFF8ED8C6) else Color(0xFFDADADA)
    Canvas(Modifier.fillMaxSize()) {
        when (t) {
            Collage.Template.PASSPORT -> {
                drawRect(Color(0xFFDADADA), Offset(size.width * 0.15f, size.height * 0.1f), Size(size.width * 0.7f, size.height * 0.04f))
                drawRect(Color(0xFFDADADA), Offset(size.width * 0.15f, size.height * 0.25f), Size(size.width * 0.7f, size.height * 0.04f))
                drawRect(Color(0xFF7EB6E8), Offset(size.width * 0.15f, size.height * 0.55f), Size(size.width * 0.22f, size.height * 0.3f))
                drawRect(Color(0xFFDADADA), Offset(size.width * 0.45f, size.height * 0.62f), Size(size.width * 0.4f, size.height * 0.05f))
            }
            Collage.Template.IDCARD -> {
                drawRect(Color(0xFFDADADA), Offset(size.width * 0.1f, size.height * 0.15f), Size(size.width * 0.45f, size.height * 0.06f))
                drawCircle(Color(0xFF3CC4A4), size.height * 0.1f, Offset(size.width * 0.8f, size.height * 0.2f))
                drawCircle(Color(0xFFDADADA), size.height * 0.1f, Offset(size.width * 0.2f, size.height * 0.65f))
                drawRect(Color(0xFFDADADA), Offset(size.width * 0.4f, size.height * 0.62f), Size(size.width * 0.5f, size.height * 0.06f))
            }
            else -> {
                val gap = 4f
                val cw = (size.width - gap * (t.cols - 1)) / t.cols
                val ch = (size.height - gap * (t.rows - 1)) / t.rows
                for (r in 0 until t.rows) for (c in 0 until t.cols) {
                    drawRoundRect(fill, Offset(c * (cw + gap), r * (ch + gap)), Size(cw, ch), CornerRadius(4f))
                }
            }
        }
    }
}
