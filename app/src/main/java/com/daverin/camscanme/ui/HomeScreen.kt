package com.daverin.camscanme.ui

import android.widget.Toast
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoStories
import androidx.compose.material.icons.filled.Badge
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.DriveFileRenameOutline
import androidx.compose.material.icons.filled.GridView
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.PhotoLibrary
import androidx.compose.material.icons.filled.PictureAsPdf
import androidx.compose.material.icons.filled.RadioButtonUnchecked
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Sort
import androidx.compose.material.icons.filled.TextFields
import androidx.compose.material.icons.filled.ViewList
import androidx.compose.material.icons.filled.Dashboard
import androidx.compose.material.icons.filled.Layers
import androidx.compose.material.icons.filled.EditNote
import androidx.compose.material.icons.filled.Compress
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.FloatingActionButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.FabPosition
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.daverin.camscanme.data.DocStore
import com.daverin.camscanme.data.PdfPages
import com.daverin.camscanme.data.ScanDoc
import com.daverin.camscanme.util.BitmapUtils
import com.daverin.camscanme.util.Exporter
import com.daverin.camscanme.util.ImageFilters
import com.daverin.camscanme.util.ScanFilter
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private enum class SortMode(val label: String) { NEWEST("Terbaru"), OLDEST("Terlama"), NAME("Nama A-Z") }

private data class Tool(val label: String, val icon: ImageVector, val color: Color, val action: () -> Unit)

@OptIn(ExperimentalMaterial3Api::class, ExperimentalFoundationApi::class)
@Composable
fun HomeScreen(openDoc: (String) -> Unit, openOcr: (String) -> Unit) {
    val context = LocalContext.current
    val store = remember { DocStore.get(context) }
    val docs by store.docs.collectAsState()
    val scope = rememberCoroutineScope()
    val scanner = rememberScanLauncher()

    var busy by remember { mutableStateOf<String?>(null) }
    var searching by rememberSaveable { mutableStateOf(false) }
    var query by rememberSaveable { mutableStateOf("") }
    var sort by rememberSaveable { mutableStateOf(SortMode.NEWEST) }
    var grid by rememberSaveable { mutableStateOf(false) }
    var sortMenu by remember { mutableStateOf(false) }
    val selected = remember { mutableStateOf(setOf<String>()) }
    var selectMode by remember { mutableStateOf(false) }
    var renameDoc by remember { mutableStateOf<ScanDoc?>(null) }
    var deleteIds by remember { mutableStateOf<Set<String>?>(null) }
    var askMerge by remember { mutableStateOf(false) }
    var pdfShareDoc by remember { mutableStateOf<ScanDoc?>(null) }
    var photoToPdfPending by remember { mutableStateOf(false) }

    fun toast(m: String) = Toast.makeText(context, m, Toast.LENGTH_SHORT).show()

    fun scanNew(limit: Int = 100, prefix: String = "CamScanMe", tag: String = "", magic: Boolean = false) {
        scanner.launch(limit) { uris ->
            scope.launch {
                busy = "Menyimpan dokumen…"
                val doc = store.createFromUris(uris, store.defaultName(prefix), tag)
                if (doc != null && magic) {
                    busy = "Menerapkan Warna Ajaib…"
                    doc.pages.indices.forEach { i ->
                        val bmp = withContext(Dispatchers.IO) {
                            BitmapUtils.decodeFile(store.pageFile(doc.id, doc.pages[i]), BitmapUtils.MAX_SIDE)
                        }
                        if (bmp != null) {
                            val out = withContext(Dispatchers.Default) { ImageFilters.applyFilter(bmp, ScanFilter.MAGIC) }
                            store.replacePage(doc.id, i, out)
                        }
                    }
                }
                busy = null
                doc?.let { openDoc(it.id) }
            }
        }
    }

    val gallery = rememberGalleryPicker { uris ->
        scope.launch {
            busy = "Mengimpor gambar…"
            val doc = store.createFromUris(uris, store.defaultName("Impor"))
            busy = null
            if (doc != null) {
                if (photoToPdfPending) {
                    photoToPdfPending = false
                    pdfShareDoc = doc
                } else openDoc(doc.id)
            }
        }
    }

    var compressPending by remember { mutableStateOf(false) }
    val pdfPicker = rememberPdfPicker { uri ->
        scope.launch {
            busy = "Membuka PDF…"
            val doc = try {
                store.createFromPdf(uri, PdfPages.displayName(context, uri)) { i, total ->
                    busy = "Membuka PDF… halaman $i/$total"
                }
            } catch (e: Exception) {
                toast(e.message ?: "PDF tidak bisa dibuka")
                null
            }
            busy = null
            if (doc != null) {
                if (compressPending) {
                    compressPending = false
                    pdfShareDoc = doc
                } else openDoc(doc.id)
            }
        }
    }

    val tools = listOf(
        Tool("Pindai\nDokumen", Icons.Filled.CameraAlt, Brand) { scanNew() },
        Tool("Impor\nGambar", Icons.Filled.PhotoLibrary, Color(0xFF3D8BFD)) { gallery() },
        Tool("Kartu ID", Icons.Filled.Badge, Color(0xFFFF8A3D)) {
            scanner.launch(2) { uris ->
                scope.launch {
                    busy = "Membuat halaman kartu ID…"
                    val bitmaps = withContext(Dispatchers.IO) {
                        uris.mapNotNull { BitmapUtils.decodeUri(context, it, 1800) }
                    }
                    if (bitmaps.isNotEmpty()) {
                        val page = withContext(Dispatchers.Default) {
                            BitmapUtils.composeIdCard(bitmaps[0], bitmaps.getOrNull(1))
                        }
                        val doc = store.createFromBitmaps(listOf(page), store.defaultName("Kartu ID"), "id")
                        busy = null
                        doc?.let { openDoc(it.id) }
                    } else busy = null
                }
            }
        },
        Tool("Ekstrak\nTeks", Icons.Filled.TextFields, Color(0xFF8E5CF7)) {
            scanner.launch(5) { uris ->
                scope.launch {
                    busy = "Menyimpan…"
                    val doc = store.createFromUris(uris, store.defaultName("Teks"))
                    busy = null
                    doc?.let { openOcr(it.id) }
                }
            }
        },
        Tool("Mode\nBuku", Icons.Filled.AutoStories, Color(0xFF00A3C4)) { scanNew(prefix = "Buku", tag = "book") },
        Tool("Papan\nTulis", Icons.Filled.Dashboard, Color(0xFF2EAD5B)) {
            scanNew(prefix = "Papan Tulis", tag = "board", magic = true)
        },
        Tool("Gabung\nDokumen", Icons.Filled.Layers, Color(0xFFE5484D)) {
            if (docs.size < 2) toast("Butuh minimal 2 dokumen") else {
                selectMode = true; selected.value = emptySet(); toast("Pilih dokumen yang akan digabung")
            }
        },
        Tool("Foto\nke PDF", Icons.Filled.PictureAsPdf, Color(0xFFD6336C)) {
            photoToPdfPending = true; gallery()
        },
        Tool("Edit\nPDF", Icons.Filled.EditNote, Color(0xFFC2410C)) {
            compressPending = false; pdfPicker()
        },
        Tool("Kompres\nPDF", Icons.Filled.Compress, Color(0xFF6D4C41)) {
            compressPending = true; toast("Pilih PDF, lalu pilih kualitas \"Kecil\""); pdfPicker()
        },
    )

    val shown = docs
        .filter { query.isBlank() || it.name.contains(query, ignoreCase = true) }
        .let { list ->
            when (sort) {
                SortMode.NEWEST -> list.sortedByDescending { it.updated }
                SortMode.OLDEST -> list.sortedBy { it.updated }
                SortMode.NAME -> list.sortedBy { it.name.lowercase() }
            }
        }

    fun exitSelect() { selectMode = false; selected.value = emptySet() }

    Box(Modifier.fillMaxSize()) {
        Scaffold(
            containerColor = Bg,
            topBar = {
                if (selectMode) {
                    TopAppBar(
                        title = { Text("${selected.value.size} dipilih") },
                        navigationIcon = { IconButton(onClick = { exitSelect() }) { Icon(Icons.Filled.Close, "Batal") } },
                        actions = {
                            IconButton(onClick = {
                                if (selected.value.size < 2) toast("Pilih minimal 2 dokumen") else askMerge = true
                            }) { Icon(Icons.Filled.Layers, "Gabung") }
                            IconButton(onClick = {
                                val chosen = docs.filter { it.id in selected.value }
                                if (chosen.isEmpty()) return@IconButton
                                scope.launch {
                                    busy = "Menyiapkan PDF…"
                                    val files = chosen.map { Exporter.pdfFile(context, it, com.daverin.camscanme.util.PdfOptions()) }
                                    busy = null
                                    Exporter.share(context, files, "application/pdf")
                                }
                            }) { Icon(Icons.Filled.Share, "Bagikan") }
                            IconButton(onClick = {
                                if (selected.value.isNotEmpty()) deleteIds = selected.value
                            }) { Icon(Icons.Filled.Delete, "Hapus") }
                        },
                        colors = TopAppBarDefaults.topAppBarColors(
                            containerColor = BrandDark, titleContentColor = Color.White,
                            navigationIconContentColor = Color.White, actionIconContentColor = Color.White
                        )
                    )
                } else {
                    Column(
                        Modifier
                            .background(Brand)
                            .statusBarsPadding()
                            .padding(horizontal = 16.dp, vertical = 10.dp)
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Box(
                                Modifier.size(34.dp).clip(RoundedCornerShape(9.dp)).background(Color.White),
                                contentAlignment = Alignment.Center
                            ) { Icon(Icons.Filled.Description, null, tint = Brand) }
                            Spacer(Modifier.width(10.dp))
                            Text(
                                "CamScanMe",
                                color = Color.White,
                                fontSize = 21.sp,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier.weight(1f)
                            )
                            IconButton(onClick = { searching = !searching; if (!searching) query = "" }) {
                                Icon(if (searching) Icons.Filled.Close else Icons.Filled.Search, "Cari", tint = Color.White)
                            }
                        }
                        if (searching) {
                            TextField(
                                value = query,
                                onValueChange = { query = it },
                                placeholder = { Text("Cari dokumen…") },
                                singleLine = true,
                                leadingIcon = { Icon(Icons.Filled.Search, null) },
                                shape = RoundedCornerShape(24.dp),
                                colors = TextFieldDefaults.colors(
                                    focusedContainerColor = Color.White,
                                    unfocusedContainerColor = Color.White,
                                    focusedIndicatorColor = Color.Transparent,
                                    unfocusedIndicatorColor = Color.Transparent,
                                ),
                                modifier = Modifier.fillMaxWidth().padding(top = 6.dp)
                            )
                        }
                    }
                }
            },
            floatingActionButtonPosition = FabPosition.Center,
            floatingActionButton = {
                if (!selectMode) {
                    FloatingActionButton(
                        onClick = { scanNew() },
                        containerColor = Brand,
                        contentColor = Color.White,
                        shape = CircleShape,
                        elevation = FloatingActionButtonDefaults.elevation(8.dp),
                        modifier = Modifier.size(70.dp)
                    ) { Icon(Icons.Filled.CameraAlt, "Pindai", modifier = Modifier.size(32.dp)) }
                }
            }
        ) { pad ->
            val cols = if (grid) 3 else 1
            LazyVerticalGrid(
                columns = GridCells.Fixed(cols),
                contentPadding = PaddingValues(start = 12.dp, end = 12.dp, top = pad.calculateTopPadding() + 12.dp, bottom = 110.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalArrangement = Arrangement.spacedBy(if (grid) 12.dp else 8.dp),
                modifier = Modifier.fillMaxSize()
            ) {
                if (!selectMode && query.isBlank()) {
                    item(span = { GridItemSpan(maxLineSpan) }) { ToolsCard(tools) }
                }
                item(span = { GridItemSpan(maxLineSpan) }) {
                    Row(
                        Modifier.fillMaxWidth().padding(top = 6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            "Dokumen Saya (${shown.size})",
                            fontWeight = FontWeight.Bold,
                            fontSize = 16.sp,
                            modifier = Modifier.weight(1f)
                        )
                        Box {
                            IconButton(onClick = { sortMenu = true }) { Icon(Icons.Filled.Sort, "Urutkan") }
                            DropdownMenu(expanded = sortMenu, onDismissRequest = { sortMenu = false }) {
                                SortMode.entries.forEach { m ->
                                    DropdownMenuItem(
                                        text = { Text(m.label + if (m == sort) "  ✓" else "") },
                                        onClick = { sort = m; sortMenu = false }
                                    )
                                }
                            }
                        }
                        IconButton(onClick = { grid = !grid }) {
                            Icon(if (grid) Icons.Filled.ViewList else Icons.Filled.GridView, "Tampilan")
                        }
                    }
                }
                if (shown.isEmpty()) {
                    item(span = { GridItemSpan(maxLineSpan) }) { EmptyState(query.isNotBlank()) }
                }
                items(shown, key = { it.id }) { doc ->
                    val isSel = doc.id in selected.value
                    val onClick = {
                        if (selectMode) {
                            selected.value = if (isSel) selected.value - doc.id else selected.value + doc.id
                        } else openDoc(doc.id)
                    }
                    val onLong = {
                        if (!selectMode) { selectMode = true; selected.value = setOf(doc.id) }
                    }
                    val menu: @Composable () -> Unit = {
                        DocMenu(
                            onRename = { renameDoc = doc },
                            onShare = { pdfShareDoc = doc },
                            onDuplicate = { scope.launch { store.duplicate(doc.id); toast("Dokumen diduplikat") } },
                            onDelete = { deleteIds = setOf(doc.id) },
                        )
                    }
                    if (grid) DocGridItem(store, doc, selectMode, isSel, onClick, onLong)
                    else DocListItem(store, doc, selectMode, isSel, onClick, onLong, menu)
                }
            }
        }
        busy?.let { LoadingOverlay(it) }
    }

    renameDoc?.let { d ->
        TextInputDialog("Ganti nama", d.name, onDismiss = { renameDoc = null }) { name ->
            scope.launch { store.rename(d.id, name) }
            renameDoc = null
        }
    }
    deleteIds?.let { ids ->
        ConfirmDialog(
            "Hapus dokumen",
            "Hapus ${ids.size} dokumen? Tindakan ini tidak bisa dibatalkan.",
            onDismiss = { deleteIds = null }
        ) {
            scope.launch { store.deleteDocs(ids) }
            deleteIds = null
            exitSelect()
        }
    }
    if (askMerge) {
        TextInputDialog("Gabung dokumen", store.defaultName("Gabungan"), confirm = "Gabung", onDismiss = { askMerge = false }) { name ->
            askMerge = false
            val order = shown.filter { it.id in selected.value }.map { it.id }
            scope.launch {
                busy = "Menggabungkan…"
                val doc = store.merge(order, name.ifBlank { store.defaultName("Gabungan") })
                busy = null
                exitSelect()
                doc?.let { openDoc(it.id) }
            }
        }
    }
    pdfShareDoc?.let { d ->
        PdfOptionsDialog("Bagikan sebagai PDF", onDismiss = { pdfShareDoc = null }) { opt ->
            pdfShareDoc = null
            scope.launch {
                busy = "Membuat PDF…"
                val f = Exporter.pdfFile(context, d, opt)
                busy = null
                Exporter.share(context, listOf(f), "application/pdf")
            }
        }
    }
}

@Composable
private fun ToolsCard(tools: List<Tool>) {
    Surface(shape = RoundedCornerShape(16.dp), color = Color.White, shadowElevation = 1.dp) {
        Column(Modifier.padding(vertical = 12.dp)) {
            tools.chunked(4).forEach { row ->
                Row(Modifier.fillMaxWidth()) {
                    row.forEach { t ->
                        Column(
                            Modifier
                                .weight(1f)
                                .clip(RoundedCornerShape(12.dp))
                                .clickable(onClick = t.action)
                                .padding(vertical = 8.dp),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Box(
                                Modifier.size(46.dp).clip(RoundedCornerShape(14.dp)).background(t.color.copy(alpha = 0.13f)),
                                contentAlignment = Alignment.Center
                            ) { Icon(t.icon, null, tint = t.color, modifier = Modifier.size(26.dp)) }
                            Spacer(Modifier.height(6.dp))
                            Text(
                                t.label,
                                fontSize = 11.5.sp,
                                lineHeight = 14.sp,
                                textAlign = TextAlign.Center,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                        }
                    }
                    repeat(4 - row.size) { Spacer(Modifier.weight(1f)) }
                }
            }
        }
    }
}

@Composable
private fun EmptyState(searching: Boolean) {
    Column(
        Modifier.fillMaxWidth().padding(top = 48.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Icon(Icons.Filled.Description, null, tint = Brand.copy(alpha = 0.4f), modifier = Modifier.size(72.dp))
        Spacer(Modifier.height(12.dp))
        Text(
            if (searching) "Tidak ada dokumen yang cocok" else "Belum ada dokumen",
            fontWeight = FontWeight.SemiBold
        )
        if (!searching) {
            Text(
                "Tekan tombol kamera untuk mulai memindai",
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                fontSize = 13.sp
            )
        }
    }
}

@Composable
private fun DocMenu(onRename: () -> Unit, onShare: () -> Unit, onDuplicate: () -> Unit, onDelete: () -> Unit) {
    var open by remember { mutableStateOf(false) }
    Box {
        IconButton(onClick = { open = true }) { Icon(Icons.Filled.MoreVert, "Menu") }
        DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
            DropdownMenuItem(text = { Text("Ganti nama") }, leadingIcon = { Icon(Icons.Filled.DriveFileRenameOutline, null) },
                onClick = { open = false; onRename() })
            DropdownMenuItem(text = { Text("Bagikan PDF") }, leadingIcon = { Icon(Icons.Filled.Share, null) },
                onClick = { open = false; onShare() })
            DropdownMenuItem(text = { Text("Duplikat") }, leadingIcon = { Icon(Icons.Filled.ContentCopy, null) },
                onClick = { open = false; onDuplicate() })
            DropdownMenuItem(text = { Text("Hapus") }, leadingIcon = { Icon(Icons.Filled.Delete, null) },
                onClick = { open = false; onDelete() })
        }
    }
}

@Composable
private fun Thumb(store: DocStore, doc: ScanDoc, modifier: Modifier) {
    val first = doc.pages.firstOrNull()
    Box(modifier.clip(RoundedCornerShape(6.dp)).background(Color(0xFFE9EDEF)).border(1.dp, Color(0xFFDDE2E5), RoundedCornerShape(6.dp))) {
        if (first != null) {
            AsyncImage(
                model = store.pageFile(doc.id, first),
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize()
            )
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun DocListItem(
    store: DocStore,
    doc: ScanDoc,
    selectMode: Boolean,
    selected: Boolean,
    onClick: () -> Unit,
    onLong: () -> Unit,
    menu: @Composable () -> Unit,
) {
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = if (selected) BrandLight else Color.White,
        shadowElevation = 1.dp,
        modifier = Modifier.fillMaxWidth().combinedClickable(onClick = onClick, onLongClick = onLong)
    ) {
        Row(Modifier.padding(10.dp), verticalAlignment = Alignment.CenterVertically) {
            Thumb(store, doc, Modifier.width(54.dp).height(70.dp))
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(doc.name, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Spacer(Modifier.height(4.dp))
                Text(formatDate(doc.updated), fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Spacer(Modifier.height(4.dp))
                Box(
                    Modifier.clip(RoundedCornerShape(4.dp)).background(BrandLight).padding(horizontal = 6.dp, vertical = 2.dp)
                ) { Text("${doc.pages.size} hlm", fontSize = 11.sp, color = BrandDark) }
            }
            if (selectMode) {
                Icon(
                    if (selected) Icons.Filled.CheckCircle else Icons.Filled.RadioButtonUnchecked,
                    null,
                    tint = if (selected) Brand else Color.Gray,
                    modifier = Modifier.padding(12.dp)
                )
            } else menu()
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun DocGridItem(
    store: DocStore,
    doc: ScanDoc,
    selectMode: Boolean,
    selected: Boolean,
    onClick: () -> Unit,
    onLong: () -> Unit,
) {
    Column(Modifier.combinedClickable(onClick = onClick, onLongClick = onLong)) {
        Box {
            Thumb(
                store, doc,
                Modifier.fillMaxWidth().aspectRatio(0.75f).shadow(2.dp, RoundedCornerShape(6.dp))
            )
            Box(
                Modifier.align(Alignment.BottomEnd).padding(4.dp).clip(RoundedCornerShape(4.dp))
                    .background(Color(0x99000000)).padding(horizontal = 5.dp, vertical = 1.dp)
            ) { Text("${doc.pages.size}", color = Color.White, fontSize = 11.sp) }
            if (selectMode) {
                Icon(
                    if (selected) Icons.Filled.CheckCircle else Icons.Filled.RadioButtonUnchecked,
                    null,
                    tint = if (selected) Brand else Color.White,
                    modifier = Modifier.align(Alignment.TopEnd).padding(4.dp)
                )
            }
        }
        Spacer(Modifier.height(4.dp))
        Text(doc.name, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}
