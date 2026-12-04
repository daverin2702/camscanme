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

@Composable
fun ReorderScreen(docId: String, onBack: () -> Unit) {
    val context = LocalContext.current
    val store = remember { DocStore.get(context) }
    val docs by store.docs.collectAsState()
    val doc = docs.firstOrNull { it.id == docId }
    val scope = rememberCoroutineScope()
    LaunchedEffect(doc == null) { if (doc == null) onBack() }
    if (doc == null) return
    Column(Modifier.fillMaxSize().background(Bg)) {
        SimpleTopBar("Urutkan Ulang Halaman", onBack)
        Text(
            "Gunakan panah untuk memindah halaman. Perubahan langsung tersimpan.",
            color = TextSub, fontSize = 13.sp, modifier = Modifier.padding(16.dp)
        )
        LazyColumn(Modifier.weight(1f)) {
            itemsIndexed(doc.pages, key = { _, p -> p }) { i, p ->
                Row(
                    Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 6.dp).clip(RoundedCornerShape(12.dp))
                        .background(CardBg).padding(10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("${i + 1}", color = Brand, fontWeight = FontWeight.Bold, fontSize = 18.sp, modifier = Modifier.width(36.dp))
                    AsyncImage(
                        model = store.pageFile(doc.id, p), contentDescription = null, contentScale = ContentScale.Fit,
                        modifier = Modifier.size(64.dp, 84.dp).clip(RoundedCornerShape(4.dp)).background(Color.White)
                    )
                    Spacer(Modifier.weight(1f))
                    IconButton(onClick = { scope.launch { store.movePage(doc.id, i, 0) } }, enabled = i > 0) {
                        Icon(Icons.Filled.VerticalAlignTop, "Ke awal", tint = if (i > 0) TextMain else TextSub.copy(alpha = 0.3f))
                    }
                    IconButton(onClick = { scope.launch { store.movePage(doc.id, i, i - 1) } }, enabled = i > 0) {
                        Icon(Icons.Filled.ArrowUpward, "Naik", tint = if (i > 0) TextMain else TextSub.copy(alpha = 0.3f))
                    }
                    IconButton(onClick = { scope.launch { store.movePage(doc.id, i, i + 1) } }, enabled = i < doc.pages.lastIndex) {
                        Icon(Icons.Filled.ArrowDownward, "Turun", tint = if (i < doc.pages.lastIndex) TextMain else TextSub.copy(alpha = 0.3f))
                    }
                    IconButton(onClick = { scope.launch { store.movePage(doc.id, i, doc.pages.lastIndex) } }, enabled = i < doc.pages.lastIndex) {
                        Icon(Icons.Filled.VerticalAlignBottom, "Ke akhir", tint = if (i < doc.pages.lastIndex) TextMain else TextSub.copy(alpha = 0.3f))
                    }
                }
            }
        }
        Row(Modifier.fillMaxWidth().navigationBarsPadding().padding(16.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            OutlinedButton(onClick = {
                scope.launch {
                    val n = doc.pages.size
                    for (k in 0 until n - 1) store.movePage(doc.id, n - 1, k)
                }
            }, modifier = Modifier.weight(1f)) {
                Icon(Icons.Filled.SwapVert, null, tint = TextMain); Spacer(Modifier.width(6.dp)); Text("Balik urutan", color = TextMain)
            }
            Button(onClick = onBack, modifier = Modifier.weight(1f), colors = ButtonDefaults.buttonColors(containerColor = Brand)) {
                Text("Selesai")
            }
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
