package com.daverin.camscanme.ui

import android.widget.Toast
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Sort
import androidx.compose.material.icons.filled.AutoFixHigh
import androidx.compose.material.icons.filled.BlurOn
import androidx.compose.material.icons.filled.BrandingWatermark
import androidx.compose.material.icons.filled.Brush
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Crop
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Draw
import androidx.compose.material.icons.filled.FilterVintage
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.RotateRight
import androidx.compose.material.icons.filled.ShortText
import androidx.compose.material.icons.filled.TextFields
import androidx.compose.material.icons.filled.Title
import androidx.compose.material.icons.filled.ViewQuilt
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.daverin.camscanme.data.DocStore
import com.daverin.camscanme.util.BitmapUtils
import com.daverin.camscanme.util.ImageFilters
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private data class PageTool(val label: String, val icon: ImageVector, val section: Int, val key: String)

private val pageTools = listOf(
    PageTool("Potong", Icons.Filled.Crop, 0, "crop"),
    PageTool("Filter", Icons.Filled.FilterVintage, 0, "filter"),
    PageTool("Hapus\nCerdas", Icons.Filled.AutoFixHigh, 0, "erase"),
    PageTool("Putar", Icons.Filled.RotateRight, 0, "rotate"),
    PageTool("Ambil Ulang", Icons.Filled.CameraAlt, 0, "retake"),
    PageTool("Tanda\ntangani", Icons.Filled.Draw, 1, "sign"),
    PageTool("Tambahkan\nTeks", Icons.Filled.TextFields, 1, "text"),
    PageTool("Kuas", Icons.Filled.Brush, 1, "pen"),
    PageTool("Mosaik", Icons.Filled.BlurOn, 1, "mosaic"),
    PageTool("Tambahkan\ntanda air", Icons.Filled.BrandingWatermark, 1, "watermark"),
    PageTool("Urutkan Ulang\nHalaman", Icons.AutoMirrored.Filled.Sort, 2, "reorder"),
    PageTool("Gabungkan\nBeberapa Gambar", Icons.Filled.ViewQuilt, 2, "collage"),
    PageTool("Judul\nHalaman", Icons.Filled.Title, 2, "title"),
)
private val sectionNames = listOf("Gambar", "Tandai", "Halaman")

/** Layar Edit dokumen: geser antar halaman, alat dikelompokkan Gambar / Tandai / Halaman. */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun PageEditScreen(docId: String, startIndex: Int, nav: Nav, onBack: () -> Unit) {
    val context = LocalContext.current
    val store = remember { DocStore.get(context) }
    val docs by store.docs.collectAsState()
    val doc = docs.firstOrNull { it.id == docId }
    val scope = rememberCoroutineScope()
    val tools = rememberToolRunner(nav)
    val scanner = rememberScanLauncher()

    LaunchedEffect(doc == null || doc.pages.isEmpty()) { if (doc == null || doc.pages.isEmpty()) onBack() }
    if (doc == null || doc.pages.isEmpty()) return

    val pager = rememberPagerState(initialPage = startIndex.coerceIn(0, doc.pages.lastIndex)) { doc.pages.size }
    val index = pager.currentPage.coerceIn(0, doc.pages.lastIndex)
    val toolState = rememberLazyListState()
    val tabSel by remember { derivedStateOf { pageTools.getOrNull(toolState.firstVisibleItemIndex)?.section ?: 0 } }

    var busy by remember { mutableStateOf<String?>(null) }
    var confirmDel by remember { mutableStateOf(false) }
    var crop by remember { mutableStateOf(false) }
    var wmDialog by remember { mutableStateOf(false) }
    var titleDialog by remember { mutableStateOf(false) }

    fun toast(m: String) = Toast.makeText(context, m, Toast.LENGTH_SHORT).show()

    fun onTool(key: String) {
        when (key) {
            "crop" -> crop = true
            "filter", "erase", "sign", "text", "pen", "mosaic" -> nav.openEdit(doc.id, index, key)
            "rotate" -> scope.launch {
                busy = "Memutar…"
                store.transformPages(doc.id, listOf(index)) { BitmapUtils.rotate(it, 90) }
                busy = null
            }
            "retake" -> scanner.launch(1) { uris ->
                scope.launch {
                    busy = "Mengganti halaman…"
                    val b = withContext(Dispatchers.IO) { BitmapUtils.decodeUri(context, uris[0], BitmapUtils.MAX_SIDE) }
                    if (b != null) store.replacePage(doc.id, index, b)
                    busy = null
                }
            }
            "watermark" -> wmDialog = true
            "reorder" -> nav.openReorder(doc.id)
            "collage" -> nav.openCollage(doc.id)
            "title" -> titleDialog = true
        }
    }

    Box(Modifier.fillMaxSize().background(Color(0xFF1E1F23))) {
        Column(Modifier.fillMaxSize()) {
            Row(
                Modifier.fillMaxWidth().background(Header).statusBarsPadding().padding(horizontal = 8.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(onClick = onBack) { Icon(Icons.Filled.Close, "Tutup", tint = TextMain, modifier = Modifier.size(30.dp)) }
                Spacer(Modifier.weight(1f))
                OutlinedButton(onClick = { tools.sharePdf(doc.id) }) { Text("Bagikan", color = TextMain, fontSize = 17.sp) }
                Spacer(Modifier.width(10.dp))
                Button(onClick = onBack, colors = ButtonDefaults.buttonColors(containerColor = Brand), shape = RoundedCornerShape(6.dp)) {
                    Text("Selesai", fontSize = 17.sp)
                }
            }
            HorizontalPager(pager, Modifier.weight(1f).fillMaxWidth(), key = { doc.pages.getOrNull(it) ?: it.toString() }) { i ->
                val name = doc.pages.getOrNull(i)
                Box(Modifier.fillMaxSize().padding(horizontal = 14.dp, vertical = 20.dp), contentAlignment = Alignment.Center) {
                    if (name != null) {
                        Box {
                            AsyncImage(
                                model = store.pageFile(doc.id, name), contentDescription = "Halaman ${i + 1}",
                                contentScale = ContentScale.Fit, modifier = Modifier.fillMaxSize()
                            )
                            Box(
                                Modifier.padding(14.dp).size(40.dp).clip(CircleShape).background(Color(0x99555555))
                                    .clickable { confirmDel = true },
                                contentAlignment = Alignment.Center
                            ) { Icon(Icons.Filled.Delete, "Hapus halaman", tint = Color.White) }
                        }
                    }
                }
            }
            doc.titles[doc.pages[index]]?.let {
                Text(it, color = TextMain, fontSize = 15.sp, modifier = Modifier.align(Alignment.CenterHorizontally))
            }
            // ◀ 1/12 ▶
            Row(
                Modifier.align(Alignment.CenterHorizontally).padding(vertical = 10.dp).clip(RoundedCornerShape(8.dp)).background(CardBg),
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(onClick = { scope.launch { pager.animateScrollToPage(index - 1) } }, enabled = index > 0) {
                    Icon(Icons.Filled.PlayArrow, "Sebelumnya", tint = if (index > 0) Color.White else TextSub, modifier = Modifier.rotate(180f))
                }
                Text("${index + 1}/${doc.pages.size}", color = TextMain, fontSize = 18.sp, modifier = Modifier.padding(horizontal = 18.dp))
                IconButton(onClick = { scope.launch { pager.animateScrollToPage(index + 1) } }, enabled = index < doc.pages.lastIndex) {
                    Icon(Icons.Filled.PlayArrow, "Berikutnya", tint = if (index < doc.pages.lastIndex) Color.White else TextSub)
                }
            }
            // panel alat
            Column(
                Modifier.fillMaxWidth().clip(RoundedCornerShape(topStart = 20.dp, topEnd = 20.dp)).background(Header)
                    .navigationBarsPadding()
            ) {
                Row(Modifier.padding(start = 12.dp, top = 12.dp)) {
                    sectionNames.forEachIndexed { s, label ->
                        Column(
                            Modifier.clickable {
                                scope.launch { toolState.animateScrollToItem(pageTools.indexOfFirst { it.section == s }) }
                            }.padding(horizontal = 12.dp),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Text(label, color = if (tabSel == s) Brand else TextSub, fontSize = 20.sp)
                            Spacer(Modifier.height(4.dp))
                            Box(Modifier.width(26.dp).height(3.dp).clip(RoundedCornerShape(2.dp)).background(if (tabSel == s) Brand else Color.Transparent))
                        }
                    }
                }
                LazyRow(state = toolState, modifier = Modifier.fillMaxWidth().padding(vertical = 12.dp)) {
                    itemsIndexed(pageTools) { i, t ->
                      Row {
                        if (i > 0 && pageTools[i - 1].section != t.section) {
                            Box(Modifier.padding(top = 14.dp).width(1.dp).height(40.dp).background(Divider))
                        }
                        Column(
                            Modifier.width(86.dp).clip(RoundedCornerShape(10.dp)).clickable { onTool(t.key) }.padding(vertical = 6.dp),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Icon(t.icon, t.label, tint = TextMain, modifier = Modifier.size(30.dp))
                            Spacer(Modifier.height(6.dp))
                            Text(t.label, color = TextMain, fontSize = 13.sp, lineHeight = 15.sp, textAlign = TextAlign.Center)
                        }
                      }
                    }
                }
            }
        }

        if (crop) {
            val name = doc.pages[index]
            CropFlow(
                uris = listOf(android.net.Uri.fromFile(store.pageFile(doc.id, name))),
                onCancel = { crop = false },
                onDone = { b ->
                    crop = false
                    scope.launch { b.firstOrNull()?.let { store.replacePage(doc.id, index, it) } }
                }
            )
        }
    }

    busy?.let { LoadingOverlay(it) }

    if (confirmDel) {
        ConfirmDialog("Hapus halaman", "Hapus halaman ${index + 1}?", onDismiss = { confirmDel = false }) {
            confirmDel = false
            scope.launch { store.deletePage(doc.id, index) }
        }
    }
    if (wmDialog) {
        var text by remember { mutableStateOf("RAHASIA") }
        var allPages by remember { mutableStateOf(true) }
        AlertDialog(
            onDismissRequest = { wmDialog = false },
            containerColor = CardBg,
            title = { Text("Tambahkan tanda air") },
            text = {
                Column {
                    OutlinedTextField(text, { text = it.take(40) }, label = { Text("Teks tanda air") }, singleLine = true)
                    Row(Modifier.clickable { allPages = !allPages }, verticalAlignment = Alignment.CenterVertically) {
                        Checkbox(allPages, { allPages = it }, colors = CheckboxDefaults.colors(checkedColor = Brand))
                        Text("Terapkan ke semua halaman")
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    wmDialog = false
                    if (text.isNotBlank()) scope.launch {
                        busy = "Menambahkan tanda air…"
                        if (allPages) store.transformAll(doc.id, { i, n -> busy = "Menambahkan tanda air… $i/$n" }) { ImageFilters.watermark(it, text) }
                        else store.transformPages(doc.id, listOf(index)) { ImageFilters.watermark(it, text) }
                        busy = null
                    }
                }) { Text("Terapkan", color = Brand) }
            },
            dismissButton = { TextButton(onClick = { wmDialog = false }) { Text("Batal", color = TextSub) } },
        )
    }
    if (titleDialog) {
        val page = doc.pages[index]
        TextInputDialog(
            "Judul Halaman ${index + 1}", doc.titles[page] ?: "", label = "Judul (kosongkan untuk hapus)",
            onDismiss = { titleDialog = false }
        ) { t ->
            titleDialog = false
            scope.launch { store.setPageTitle(doc.id, page, t); toast("Judul disimpan") }
        }
    }
}
