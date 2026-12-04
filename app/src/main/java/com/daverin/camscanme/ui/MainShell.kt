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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.filled.Sort
import androidx.compose.material.icons.automirrored.filled.ViewList
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.FiberNew
import androidx.compose.material.icons.filled.GridView
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Layers
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.PictureAsPdf
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Widgets
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.FloatingActionButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.ScrollableTabRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRowDefaults
import androidx.compose.material3.TabRowDefaults.tabIndicatorOffset
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.AlertDialog
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.CreateNewFolder
import androidx.compose.material.icons.filled.DeleteForever
import androidx.compose.material.icons.filled.DriveFileMove
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.Label
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.ui.text.style.TextAlign
import com.daverin.camscanme.data.SearchIndex
import coil.compose.AsyncImage
import com.daverin.camscanme.data.DocStore
import com.daverin.camscanme.data.Prefs
import com.daverin.camscanme.data.ScanDoc
import com.daverin.camscanme.util.PdfPageSize
import com.daverin.camscanme.util.PdfQuality
import kotlinx.coroutines.launch

private data class NavTab(val label: String, val icon: ImageVector)

private val tabs = listOf(
    NavTab("Beranda", Icons.Filled.Home),
    NavTab("File", Icons.Filled.Description),
    NavTab("Alat", Icons.Filled.Widgets),
    NavTab("Saya", Icons.Filled.Person),
)

@Composable
fun MainShell(tab: Int, onTab: (Int) -> Unit, nav: Nav) {
    val tools = rememberToolRunner(nav)
    val context = LocalContext.current
    val store = remember { DocStore.get(context) }
    val scope = rememberCoroutineScope()
    var selected by remember { mutableStateOf(setOf<String>()) }
    var confirmDelete by remember { mutableStateOf(false) }
    var moveSel by remember { mutableStateOf(false) }
    var tagSel by remember { mutableStateOf(false) }

    Column(Modifier.fillMaxSize().background(Bg)) {
        Box(Modifier.weight(1f)) {
            when (tab) {
                0 -> HomeTab(nav, tools, selected, { selected = it }, onTab)
                1 -> FilesTab(nav, selected) { selected = it }
                2 -> ToolsTab(tools)
                else -> MeTab()
            }
        }
        if (selected.isNotEmpty() && tab <= 1) {
            Row(
                Modifier.fillMaxWidth().background(CardBg).padding(horizontal = 8.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(onClick = { selected = emptySet() }) { Icon(Icons.Filled.Close, "Batal", tint = TextMain) }
                Text("${selected.size} dipilih", color = TextMain, modifier = Modifier.weight(1f))
                IconButton(onClick = {
                    if (selected.size == 1) tools.sharePdf(selected.first())
                    else Toast.makeText(context, "Pilih satu dokumen untuk dibagikan", Toast.LENGTH_SHORT).show()
                }) { Icon(Icons.Filled.Share, "Bagikan", tint = TextMain) }
                IconButton(onClick = {
                    if (selected.size < 2) Toast.makeText(context, "Pilih minimal 2 dokumen", Toast.LENGTH_SHORT).show()
                    else scope.launch {
                        val order = store.docs.value.filter { it.id in selected }.map { it.id }
                        val d = store.merge(order, store.defaultName("Gabungan"))
                        selected = emptySet()
                        d?.let { nav.openDoc(it.id) }
                    }
                }) { Icon(Icons.Filled.Layers, "Gabungkan", tint = TextMain) }
                IconButton(onClick = { moveSel = true }) { Icon(Icons.Filled.DriveFileMove, "Pindahkan", tint = TextMain) }
                IconButton(onClick = { tagSel = true }) { Icon(Icons.Filled.Label, "Tag", tint = TextMain) }
                IconButton(onClick = { confirmDelete = true }) { Icon(Icons.Filled.Delete, "Hapus", tint = TextMain) }
            }
        }
        NavigationBar(containerColor = Header, tonalElevation = 0.dp) {
            tabs.forEachIndexed { i, t ->
                NavigationBarItem(
                    selected = tab == i,
                    onClick = { onTab(i) },
                    icon = { Icon(t.icon, t.label) },
                    label = { Text(t.label, fontSize = 13.sp) },
                    colors = NavigationBarItemDefaults.colors(
                        selectedIconColor = Brand, selectedTextColor = Brand,
                        unselectedIconColor = TextSub, unselectedTextColor = TextSub,
                        indicatorColor = Color.Transparent
                    )
                )
            }
        }
    }
    if (moveSel) {
        FolderPickerDialog(onDismiss = { moveSel = false }) { fid ->
            moveSel = false
            val ids = selected
            selected = emptySet()
            scope.launch { store.moveToFolder(ids, fid) }
            Toast.makeText(context, "${ids.size} dokumen dipindahkan", Toast.LENGTH_SHORT).show()
        }
    }
    if (tagSel) {
        val first = store.get(selected.firstOrNull() ?: "")
        TagDialog(first?.tags ?: emptyList(), onDismiss = { tagSel = false }) { tags ->
            tagSel = false
            val ids = selected
            selected = emptySet()
            scope.launch { store.setTags(ids, tags) }
        }
    }
    if (confirmDelete) {
        ConfirmDialog("Hapus dokumen", "Pindahkan ${selected.size} dokumen ke Sampah? Bisa dipulihkan selama 30 hari.", confirm = "Hapus", onDismiss = { confirmDelete = false }) {
            confirmDelete = false
            val ids = selected
            selected = emptySet()
            scope.launch { store.deleteDocs(ids) }
        }
    }
}

// ============================ BERANDA ============================

private val homeTools = listOf(
    ToolId.SCAN, ToolId.PDF_TOOLS, ToolId.IMPORT_IMAGE, ToolId.IMPORT_FILE,
    ToolId.ID_CARD, ToolId.SIGN, ToolId.QR, ToolId.ALL,
)

@Composable
private fun SearchField(query: String, onQuery: (String) -> Unit, modifier: Modifier = Modifier, hint: String = "Cari") {
    Row(
        modifier.height(50.dp).clip(RoundedCornerShape(12.dp)).background(Field).padding(horizontal = 14.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(Icons.Filled.Search, null, tint = TextSub)
        Spacer(Modifier.width(10.dp))
        Box(Modifier.weight(1f)) {
            if (query.isEmpty()) Text(hint, color = TextSub, fontSize = 17.sp)
            BasicTextField(
                value = query, onValueChange = onQuery, singleLine = true,
                textStyle = TextStyle(color = TextMain, fontSize = 17.sp),
                cursorBrush = SolidColor(Brand),
                modifier = Modifier.fillMaxWidth()
            )
        }
        if (query.isNotEmpty()) {
            Icon(Icons.Filled.Close, "Hapus", tint = TextSub, modifier = Modifier.clickable { onQuery("") })
        }
    }
}

@Composable
private fun HomeTab(nav: Nav, tools: ToolRunner, selected: Set<String>, onSelect: (Set<String>) -> Unit, onTab: (Int) -> Unit) {
    val context = LocalContext.current
    val store = remember { DocStore.get(context) }
    val docs by store.docs.collectAsState()
    var query by rememberSaveable { mutableStateOf("") }
    val texts by SearchIndex.texts.collectAsState()
    val snippets = HashMap<String, String?>()
    val shown = if (query.isBlank()) docs.sortedByDescending { it.updated }.take(20)
    else docs.filter { d -> SearchIndex.match(d, query).also { if (it.second != null) snippets[d.id] = it.second }.first }

    Box(Modifier.fillMaxSize()) {
        LazyColumn(Modifier.fillMaxSize().background(Bg)) {
            item {
                Column(Modifier.fillMaxWidth().background(Header).statusBarsPadding().padding(horizontal = 16.dp)) {
                    Spacer(Modifier.height(10.dp))
                    SearchField(query, { query = it }, Modifier.fillMaxWidth())
                    Spacer(Modifier.height(10.dp))
                    homeTools.chunked(4).forEach { row ->
                        Row(Modifier.fillMaxWidth()) {
                            row.forEach { t ->
                                ToolCell(t.label, t.icon, t.tint, Modifier.weight(1f), t.letter) { tools(t) }
                            }
                        }
                    }
                    Spacer(Modifier.height(18.dp))
                }
            }
            item {
                Column(
                    Modifier.fillMaxWidth().background(Header)
                ) {
                    Row(
                        Modifier.fillMaxWidth()
                            .clip(RoundedCornerShape(topStart = 22.dp, topEnd = 22.dp))
                            .background(Bg)
                            .padding(start = 18.dp, end = 10.dp, top = 18.dp, bottom = 6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            if (query.isBlank()) "Terkini" else "Hasil pencarian",
                            color = TextMain, fontSize = 22.sp, modifier = Modifier.weight(1f)
                        )
                        Row(
                            Modifier.clip(RoundedCornerShape(8.dp)).clickable { onTab(1) }.padding(6.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text("Lihat Semua", color = TextSub, fontSize = 15.sp)
                            Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, null, tint = TextSub)
                        }
                    }
                }
            }
            if (shown.isEmpty()) {
                item {
                    Column(Modifier.fillMaxWidth().padding(top = 50.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                        Icon(Icons.Filled.Description, null, tint = TextSub, modifier = Modifier.size(64.dp))
                        Spacer(Modifier.height(8.dp))
                        Text(if (query.isBlank()) "Belum ada dokumen" else "Tidak ditemukan", color = TextSub)
                        if (query.isBlank()) Text("Tekan tombol kamera untuk memindai", color = TextSub, fontSize = 13.sp)
                    }
                }
            }
            itemsIndexed(shown, key = { _, d -> d.id }) { i, d ->
                DocRow(
                    store, d, d.id in selected,
                    onClick = { if (selected.isNotEmpty()) onSelect(toggle(selected, d.id)) else nav.openDoc(d.id) },
                    onCheck = { onSelect(toggle(selected, d.id)) },
                    snippet = snippets[d.id],
                )
                if (i == 0 && selected.isEmpty() && query.isBlank()) {
                    Row(
                        Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp),
                        horizontalArrangement = Arrangement.spacedBy(14.dp)
                    ) {
                        QuickButton("Bagikan", Modifier.weight(1f)) { tools.sharePdf(d.id) }
                        QuickButton("Ke Word", Modifier.weight(1f), sparkle = true) { tools.exec(ToolId.TO_WORD, d.id) }
                        QuickButton("Lihat", Modifier.weight(1f)) { nav.openDoc(d.id) }
                    }
                    Box(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 10.dp).height(1.dp).background(Divider))
                }
            }
            item { Spacer(Modifier.height(100.dp)) }
        }
        FloatingActionButton(
            onClick = { tools(ToolId.SCAN) },
            containerColor = Brand, contentColor = Color.White, shape = CircleShape,
            elevation = FloatingActionButtonDefaults.elevation(6.dp),
            modifier = Modifier.align(Alignment.BottomEnd).padding(end = 22.dp, bottom = 22.dp).size(72.dp)
        ) { Icon(Icons.Filled.CameraAlt, "Scan", modifier = Modifier.size(34.dp)) }
    }
}

private fun toggle(s: Set<String>, id: String) = if (id in s) s - id else s + id

@Composable
private fun QuickButton(label: String, modifier: Modifier, sparkle: Boolean = false, onClick: () -> Unit) {
    Row(
        modifier.height(46.dp).clip(RoundedCornerShape(8.dp)).background(CardBg).clickable(onClick = onClick),
        horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically
    ) {
        if (sparkle) {
            Text("✦", color = Brand, fontSize = 18.sp)
            Spacer(Modifier.width(6.dp))
        }
        Text(label, color = TextMain, fontSize = 16.sp)
    }
}

@Composable
fun DocThumb(store: DocStore, doc: ScanDoc, modifier: Modifier) {
    Box(modifier.clip(RoundedCornerShape(3.dp)).background(if (doc.locked) CardBg else Color.White)) {
        if (doc.locked) {
            Icon(Icons.Filled.Lock, "Terkunci", tint = TextSub, modifier = Modifier.align(Alignment.Center).size(30.dp))
        } else doc.pages.firstOrNull()?.let {
            AsyncImage(
                model = store.pageFile(doc.id, it), contentDescription = null,
                contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize()
            )
        }
        if (doc.tag == "pdf") {
            Box(
                Modifier.padding(6.dp).size(24.dp).clip(RoundedCornerShape(4.dp)).background(Color(0xFFE8553F)),
                contentAlignment = Alignment.Center
            ) { Icon(Icons.Filled.PictureAsPdf, null, tint = Color.White, modifier = Modifier.size(16.dp)) }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun DocRow(store: DocStore, doc: ScanDoc, checked: Boolean, onClick: () -> Unit, onCheck: () -> Unit, snippet: String? = null) {
    Row(
        Modifier.fillMaxWidth()
            .background(if (checked) BrandLight else Color.Transparent)
            .combinedClickable(onClick = onClick, onLongClick = onCheck)
            .padding(horizontal = 16.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        DocThumb(store, doc, Modifier.size(78.dp))
        Spacer(Modifier.width(16.dp))
        Column(Modifier.weight(1f)) {
            Text(doc.name, color = TextMain, fontSize = 18.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Spacer(Modifier.height(6.dp))
            if (snippet != null) {
                Text(snippet, color = Brand, fontSize = 13.sp, maxLines = 2, overflow = TextOverflow.Ellipsis)
                Spacer(Modifier.height(4.dp))
            }
            if (doc.tags.isNotEmpty()) {
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp), modifier = Modifier.padding(bottom = 4.dp)) {
                    doc.tags.take(3).forEach { t ->
                        Text(t, color = Brand, fontSize = 11.sp, modifier = Modifier.clip(RoundedCornerShape(4.dp))
                            .background(BrandLight).padding(horizontal = 6.dp, vertical = 1.dp))
                    }
                }
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(formatDate(doc.updated), color = TextSub, fontSize = 14.sp)
                if (doc.pages.size > 1) {
                    Text("  |  ", color = Divider, fontSize = 14.sp)
                    Box(Modifier.size(12.dp, 10.dp).border(1.5.dp, TextSub, RoundedCornerShape(1.dp)))
                    Text(" ${doc.pages.size}", color = TextSub, fontSize = 14.sp)
                }
            }
        }
        Box(
            Modifier.size(26.dp).clip(RoundedCornerShape(4.dp))
                .then(if (checked) Modifier.background(Brand) else Modifier.border(1.5.dp, TextSub, RoundedCornerShape(4.dp)))
                .clickable(onClick = onCheck),
            contentAlignment = Alignment.Center
        ) { if (checked) Icon(Icons.Filled.Check, null, tint = Color.White, modifier = Modifier.size(18.dp)) }
    }
}

// ============================ FILE ============================

private enum class FileSort(val label: String) { NEWEST("Terbaru"), OLDEST("Terlama"), NAME("Nama A-Z"), PAGES("Jumlah halaman") }

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun FilesTab(nav: Nav, selected: Set<String>, onSelect: (Set<String>) -> Unit) {
    val context = LocalContext.current
    val store = remember { DocStore.get(context) }
    val docs by store.docs.collectAsState()
    val trash by store.trash.collectAsState()
    val folders by store.folders.collectAsState()
    val texts by SearchIndex.texts.collectAsState()
    val scope = rememberCoroutineScope()
    var query by rememberSaveable { mutableStateOf("") }
    var sort by rememberSaveable { mutableStateOf(FileSort.NEWEST) }
    var grid by rememberSaveable { mutableStateOf(false) }
    var sortMenu by remember { mutableStateOf(false) }
    var folderId by rememberSaveable { mutableStateOf<String?>(null) }
    var tagFilter by rememberSaveable { mutableStateOf<String?>(null) }
    var showTrash by rememberSaveable { mutableStateOf(false) }
    var newFolder by remember { mutableStateOf(false) }
    var folderMenu by remember { mutableStateOf<String?>(null) }
    var renameFolder by remember { mutableStateOf<com.daverin.camscanme.data.Folder?>(null) }
    var lockFolder by remember { mutableStateOf<com.daverin.camscanme.data.Folder?>(null) }
    var unlockFolder by remember { mutableStateOf<com.daverin.camscanme.data.Folder?>(null) }
    var confirmEmpty by remember { mutableStateOf(false) }
    var removingLock by remember { mutableStateOf(false) }
    val currentFolder = folders.firstOrNull { it.id == folderId }

    if (folderId != null && currentFolder == null) folderId = null
    androidx.activity.compose.BackHandler(enabled = folderId != null || showTrash) {
        if (showTrash) showTrash = false else folderId = null
    }

    val searching = query.isNotBlank()
    val snippets = HashMap<String, String?>()
    val shown = docs.filter { d ->
        val okTag = tagFilter == null || tagFilter in d.tags
        val okFolder = searching || tagFilter != null || d.folder == (folderId ?: "")
        val m = if (searching) SearchIndex.match(d, query) else (true to null)
        if (m.second != null) snippets[d.id] = m.second
        okTag && okFolder && m.first
    }.let { l ->
        when (sort) {
            FileSort.NEWEST -> l.sortedByDescending { it.updated }
            FileSort.OLDEST -> l.sortedBy { it.updated }
            FileSort.NAME -> l.sortedBy { it.name.lowercase() }
            FileSort.PAGES -> l.sortedByDescending { it.pages.size }
        }
    }
    val usedTags = docs.flatMap { it.tags }.distinct()

    Column(Modifier.fillMaxSize()) {
        Column(Modifier.fillMaxWidth().background(Header).statusBarsPadding().padding(horizontal = 16.dp, vertical = 10.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (folderId != null || showTrash) {
                    IconButton(onClick = { if (showTrash) showTrash = false else folderId = null }) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, "Kembali", tint = TextMain)
                    }
                }
                Text(
                    when {
                        showTrash -> "Sampah"
                        currentFolder != null -> currentFolder.name
                        else -> "File"
                    },
                    color = TextMain, fontSize = 28.sp, fontWeight = FontWeight.Bold, maxLines = 1,
                    overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f)
                )
                if (!showTrash) {
                    if (folderId == null) IconButton(onClick = { newFolder = true }) {
                        Icon(Icons.Filled.CreateNewFolder, "Folder baru", tint = TextMain)
                    }
                    Box {
                        IconButton(onClick = { sortMenu = true }) { Icon(Icons.AutoMirrored.Filled.Sort, "Urutkan", tint = TextMain) }
                        DropdownMenu(expanded = sortMenu, onDismissRequest = { sortMenu = false }) {
                            FileSort.entries.forEach { s ->
                                DropdownMenuItem(text = { Text(s.label + if (s == sort) "  ✓" else "") }, onClick = { sort = s; sortMenu = false })
                            }
                        }
                    }
                    IconButton(onClick = { grid = !grid }) {
                        Icon(if (grid) Icons.AutoMirrored.Filled.ViewList else Icons.Filled.GridView, "Tampilan", tint = TextMain)
                    }
                } else if (trash.isNotEmpty()) {
                    TextButton(onClick = { confirmEmpty = true }) { Text("Kosongkan", color = Color(0xFFFF7961)) }
                }
            }
            if (!showTrash) {
                SearchField(query, { query = it }, Modifier.fillMaxWidth(), "Cari nama, tag, atau isi teks")
                if (usedTags.isNotEmpty()) {
                    Row(
                        Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(top = 10.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        (listOf<String?>(null) + usedTags).forEach { t ->
                            val on = tagFilter == t
                            Text(
                                t ?: "Semua", color = if (on) Color.White else TextMain, fontSize = 14.sp,
                                modifier = Modifier.clip(RoundedCornerShape(16.dp)).background(if (on) Brand else CardBg)
                                    .clickable { tagFilter = t }.padding(horizontal = 12.dp, vertical = 6.dp)
                            )
                        }
                    }
                }
            } else {
                Text("Dokumen di Sampah dihapus permanen setelah 30 hari.", color = TextSub, fontSize = 13.sp)
            }
        }

        if (showTrash) {
            LazyColumn {
                if (trash.isEmpty()) item {
                    Text("Sampah kosong", color = TextSub, modifier = Modifier.fillMaxWidth().padding(40.dp), textAlign = TextAlign.Center)
                }
                items(trash, key = { it.id }) { d ->
                    Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                        DocThumb(store, d, Modifier.size(60.dp))
                        Spacer(Modifier.width(12.dp))
                        Column(Modifier.weight(1f)) {
                            Text(d.name, color = TextMain, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            val days = 30 - ((System.currentTimeMillis() - d.deletedAt) / 86_400_000L).toInt()
                            Text("Dihapus permanen dalam $days hari", color = TextSub, fontSize = 12.sp)
                        }
                        TextButton(onClick = { scope.launch { store.restoreDocs(listOf(d.id)) } }) { Text("Pulihkan", color = Brand) }
                        IconButton(onClick = { scope.launch { store.purgeDocs(listOf(d.id)) } }) {
                            Icon(Icons.Filled.DeleteForever, "Hapus permanen", tint = Color(0xFFFF7961))
                        }
                    }
                }
            }
        } else {
            LazyColumn(Modifier.fillMaxSize()) {
                // folder (hanya di akar, tanpa cari/tag)
                if (folderId == null && !searching && tagFilter == null) {
                    items(folders, key = { "f_" + it.id }) { f ->
                        val count = docs.count { it.folder == f.id }
                        Row(
                            Modifier.fillMaxWidth().clickable {
                                if (f.locked && f.id !in Unlocked.folders) { removingLock = false; unlockFolder = f } else folderId = f.id
                            }.padding(horizontal = 16.dp, vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Box(Modifier.size(60.dp), contentAlignment = Alignment.Center) {
                                Icon(Icons.Filled.Folder, null, tint = Color(0xFFF5B942), modifier = Modifier.size(56.dp))
                                if (f.locked) Icon(Icons.Filled.Lock, null, tint = Color(0xFF3A2A00), modifier = Modifier.size(20.dp))
                            }
                            Spacer(Modifier.width(16.dp))
                            Column(Modifier.weight(1f)) {
                                Text(f.name, color = TextMain, fontSize = 18.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                Text("$count dokumen", color = TextSub, fontSize = 13.sp)
                            }
                            Box {
                                IconButton(onClick = { folderMenu = f.id }) { Icon(Icons.Filled.MoreVert, "Menu folder", tint = TextSub) }
                                DropdownMenu(expanded = folderMenu == f.id, onDismissRequest = { folderMenu = null }) {
                                    DropdownMenuItem(text = { Text("Ganti nama") }, onClick = { folderMenu = null; renameFolder = f })
                                    DropdownMenuItem(
                                        text = { Text(if (f.locked) "Buka kunci folder" else "Kunci folder") },
                                        onClick = {
                                            folderMenu = null
                                            if (f.locked) { removingLock = true; unlockFolder = f } else lockFolder = f
                                        }
                                    )
                                    DropdownMenuItem(text = { Text("Hapus folder (isi tetap ada)") }, onClick = {
                                        folderMenu = null; scope.launch { store.deleteFolder(f.id) }
                                    })
                                }
                            }
                        }
                    }
                }
                if (shown.isEmpty()) item {
                    Column(Modifier.fillMaxWidth().padding(top = 50.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                        Icon(Icons.Filled.Description, null, tint = TextSub, modifier = Modifier.size(64.dp))
                        Text(if (searching) "Tidak ditemukan" else "Belum ada dokumen", color = TextSub)
                    }
                }
                if (grid) {
                    items(shown.chunked(3), key = { r -> "r_" + r.first().id }) { row ->
                        Row(Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 7.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                            row.forEach { d ->
                                val checked = d.id in selected
                                Column(Modifier.weight(1f).combinedClickable(
                                    onClick = { if (selected.isNotEmpty()) onSelect(toggle(selected, d.id)) else nav.openDoc(d.id) },
                                    onLongClick = { onSelect(toggle(selected, d.id)) }
                                )) {
                                    Box {
                                        DocThumb(store, d, Modifier.fillMaxWidth().aspectRatio(0.75f))
                                        if (checked) Box(
                                            Modifier.align(Alignment.TopEnd).padding(4.dp).size(22.dp).clip(RoundedCornerShape(4.dp)).background(Brand),
                                            contentAlignment = Alignment.Center
                                        ) { Icon(Icons.Filled.Check, null, tint = Color.White, modifier = Modifier.size(16.dp)) }
                                    }
                                    Spacer(Modifier.height(4.dp))
                                    Text(d.name, color = TextMain, fontSize = 12.sp, maxLines = 2, overflow = TextOverflow.Ellipsis)
                                }
                            }
                            repeat(3 - row.size) { Spacer(Modifier.weight(1f)) }
                        }
                    }
                } else {
                    items(shown, key = { it.id }) { d ->
                        DocRow(
                            store, d, d.id in selected,
                            onClick = { if (selected.isNotEmpty()) onSelect(toggle(selected, d.id)) else nav.openDoc(d.id) },
                            onCheck = { onSelect(toggle(selected, d.id)) },
                            snippet = snippets[d.id],
                        )
                    }
                }
                if (folderId == null && !searching && tagFilter == null) item {
                    Row(
                        Modifier.fillMaxWidth().clickable { showTrash = true }.padding(horizontal = 20.dp, vertical = 18.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(Icons.Filled.Delete, null, tint = TextSub)
                        Spacer(Modifier.width(14.dp))
                        Text("Sampah", color = TextMain, modifier = Modifier.weight(1f))
                        Text("${trash.size}", color = TextSub)
                        Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, null, tint = TextSub)
                    }
                }
                item { Spacer(Modifier.height(80.dp)) }
            }
        }
    }

    if (newFolder) {
        TextInputDialog("Folder baru", "", confirm = "Buat", label = "Nama folder", onDismiss = { newFolder = false }) { n ->
            newFolder = false; scope.launch { store.createFolder(n) }
        }
    }
    renameFolder?.let { f ->
        TextInputDialog("Ganti nama folder", f.name, onDismiss = { renameFolder = null }) { n ->
            renameFolder = null; scope.launch { store.renameFolder(f.id, n) }
        }
    }
    lockFolder?.let { f ->
        PasswordDialog(
            onDismiss = { lockFolder = null }, title = "Kunci folder \"${f.name}\"",
            note = "Kata sandi diminta setiap membuka folder ini.", confirm = "Kunci"
        ) { pw -> lockFolder = null; scope.launch { store.setFolderLock(f.id, pw) } }
    }
    unlockFolder?.let { f ->
        val removing = removingLock
        val real = folders.firstOrNull { it.id == f.id } ?: return@let
        UnlockDialog(
            if (removing) "Hapus kunci \"${real.name}\"" else "Folder \"${real.name}\" terkunci",
            onDismiss = { unlockFolder = null },
            check = { store.checkFolderLock(real, it) },
        ) {
            unlockFolder = null
            Unlocked.folders += real.id
            if (removing) scope.launch { store.setFolderLock(real.id, null) } else folderId = real.id
        }
    }
    if (confirmEmpty) {
        ConfirmDialog("Kosongkan Sampah", "Hapus permanen ${trash.size} dokumen?", onDismiss = { confirmEmpty = false }) {
            confirmEmpty = false
            scope.launch { store.purgeDocs(trash.map { it.id }) }
        }
    }
}

// ============================ ALAT ============================

data class ToolSection(val title: String, val tools: List<ToolId>)

val toolSections = listOf(
    ToolSection("Scan", listOf(
        ToolId.ID_CARD, ToolId.EXTRACT_TEXT, ToolId.ID_PHOTO, ToolId.FORMULA,
        ToolId.TRANSLATE, ToolId.BOOK, ToolId.SLIDE, ToolId.WHITEBOARD, ToolId.TIMESTAMP,
    )),
    ToolSection("Impor", listOf(ToolId.IMPORT_IMAGE, ToolId.IMPORT_FILE)),
    ToolSection("Konversi", listOf(ToolId.TO_WORD, ToolId.TO_EXCEL, ToolId.TO_PPT, ToolId.PDF_TO_IMG, ToolId.PDF_TO_LONG)),
    ToolSection("Edit", listOf(
        ToolId.SIGN, ToolId.WATERMARK, ToolId.SMART_ERASE, ToolId.REMOVE_MARKS, ToolId.RESTORE_PHOTO,
        ToolId.MERGE, ToolId.SPLIT, ToolId.REORDER, ToolId.LOCK, ToolId.COMPRESS,
    )),
    ToolSection("Utilitas", listOf(ToolId.SOLVER, ToolId.COUNT, ToolId.PRINT, ToolId.QR)),
)

@Composable
fun ToolGrid(tools: List<ToolId>, run: (ToolId) -> Unit, labelOf: (ToolId) -> String = { it.label }) {
    Column(Modifier.padding(horizontal = 8.dp)) {
        tools.chunked(4).forEach { row ->
            Row(Modifier.fillMaxWidth()) {
                row.forEach { t -> ToolCell(labelOf(t), t.icon, t.tint, Modifier.weight(1f), t.letter) { run(t) } }
                repeat(4 - row.size) { Spacer(Modifier.weight(1f)) }
            }
            Spacer(Modifier.height(10.dp))
        }
    }
}

@Composable
private fun ToolsTab(tools: ToolRunner) {
    val listState = rememberLazyListState()
    val scope = rememberCoroutineScope()
    var searching by remember { mutableStateOf(false) }
    var query by remember { mutableStateOf("") }
    var showNew by remember { mutableStateOf(false) }
    val current by remember { derivedStateOf { listState.firstVisibleItemIndex.coerceIn(0, toolSections.lastIndex) } }

    Column(Modifier.fillMaxSize()) {
        Column(Modifier.fillMaxWidth().background(Header).statusBarsPadding()) {
            Row(Modifier.padding(start = 20.dp, end = 10.dp, top = 12.dp, bottom = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                Text("Alat", color = TextMain, fontSize = 32.sp, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
                Row(
                    Modifier.clip(RoundedCornerShape(8.dp)).background(BrandLight).clickable { showNew = true }
                        .padding(horizontal = 12.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(Icons.Filled.FiberNew, null, tint = Brand)
                    Spacer(Modifier.width(6.dp))
                    Text("Yang Baru", color = Brand, fontSize = 16.sp)
                }
                IconButton(onClick = { searching = !searching; query = "" }) {
                    Icon(if (searching) Icons.Filled.Close else Icons.Filled.Search, "Cari alat", tint = TextMain)
                }
            }
            if (searching) {
                SearchField(query, { query = it }, Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 6.dp), "Cari alat")
            } else {
                ScrollableTabRow(
                    selectedTabIndex = current,
                    containerColor = Header,
                    edgePadding = 8.dp,
                    divider = {},
                    indicator = { pos ->
                        if (current < pos.size) {
                            Box(
                                Modifier.tabIndicatorOffset(pos[current]).height(4.dp).padding(horizontal = 28.dp)
                                    .clip(RoundedCornerShape(2.dp)).background(Brand)
                            )
                        }
                    }
                ) {
                    toolSections.forEachIndexed { i, s ->
                        Tab(
                            selected = current == i,
                            onClick = { scope.launch { listState.animateScrollToItem(i) } },
                            text = { Text(s.title, fontSize = 19.sp) },
                            selectedContentColor = Brand,
                            unselectedContentColor = TextSub
                        )
                    }
                }
            }
        }
        if (searching) {
            val found = ToolId.entries.filter { it != ToolId.ALL && it.label.contains(query, true) }
            LazyColumn(Modifier.fillMaxSize()) {
                item {
                    Spacer(Modifier.height(12.dp))
                    ToolGrid(found, { tools(it) })
                    if (found.isEmpty()) Text("Alat tidak ditemukan", color = TextSub, modifier = Modifier.padding(20.dp))
                }
            }
        } else {
            LazyColumn(state = listState, modifier = Modifier.fillMaxSize()) {
                items(toolSections) { s ->
                    Text(s.title, color = TextMain, fontSize = 22.sp, modifier = Modifier.padding(start = 20.dp, top = 22.dp, bottom = 12.dp))
                    ToolGrid(s.tools, { tools(it) })
                }
                item { Spacer(Modifier.height(260.dp)) }
            }
        }
    }
    if (showNew) {
        AlertDialog(
            onDismissRequest = { showNew = false },
            containerColor = CardBg,
            title = { Text("Yang Baru") },
            text = {
                Text(
                    "• Tampilan baru: Beranda, File, Alat, Saya\n" +
                        "• Ke Word, Ke Excel, Ke PPT\n" +
                        "• Kunci PDF dengan kata sandi, Kompres\n" +
                        "• Pas Foto dengan ganti latar merah/biru\n" +
                        "• Penerjemahan foto, Rumus/Solver, CountCam\n" +
                        "• Hapus Cerdas, Hapus Penanda, Pulihkan Foto\n" +
                        "• Stempel waktu, Cetak, Scan Kode QR"
                )
            },
            confirmButton = { TextButton(onClick = { showNew = false }) { Text("OK", color = Brand) } },
        )
    }
}

// ============================ SAYA ============================

@Composable
private fun MeTab() {
    val context = LocalContext.current
    val store = remember { DocStore.get(context) }
    val docs by store.docs.collectAsState()
    var pdf by remember { mutableStateOf(Prefs.pdfDefaults(context)) }
    var prefixDialog by remember { mutableStateOf(false) }
    var prefix by remember { mutableStateOf(Prefs.namePrefix(context)) }
    var sizeMenu by remember { mutableStateOf(false) }
    var qualMenu by remember { mutableStateOf(false) }
    var about by remember { mutableStateOf(false) }
    var ocrIndex by remember { mutableStateOf(SearchIndex.enabled(context)) }
    val totalBytes = remember(docs) { docs.sumOf { store.totalSizeBytes(it) } }
    val totalPages = docs.sumOf { it.pages.size }

    LazyColumn(Modifier.fillMaxSize()) {
        item {
            Column(Modifier.fillMaxWidth().background(Header).statusBarsPadding().padding(20.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(
                        Modifier.size(64.dp).clip(CircleShape).background(BrandLight),
                        contentAlignment = Alignment.Center
                    ) { Icon(Icons.Filled.Person, null, tint = Brand, modifier = Modifier.size(38.dp)) }
                    Spacer(Modifier.width(16.dp))
                    Column {
                        Text("Pengguna CamScanMe", color = TextMain, fontSize = 20.sp, fontWeight = FontWeight.SemiBold)
                        Text("Semua fitur gratis · tersimpan offline di HP", color = TextSub, fontSize = 13.sp)
                    }
                }
                Spacer(Modifier.height(18.dp))
                Row(Modifier.fillMaxWidth()) {
                    Stat("${docs.size}", "Dokumen", Modifier.weight(1f))
                    Stat("$totalPages", "Halaman", Modifier.weight(1f))
                    Stat(formatSize(totalBytes), "Penyimpanan", Modifier.weight(1f))
                }
            }
        }
        item { SectionLabel("Pengaturan PDF") }
        item {
            Box {
                SettingRow("Ukuran halaman default", pdf.size.label) { sizeMenu = true }
                DropdownMenu(expanded = sizeMenu, onDismissRequest = { sizeMenu = false }) {
                    PdfPageSize.entries.forEach { s ->
                        DropdownMenuItem(text = { Text(s.label) }, onClick = {
                            sizeMenu = false; pdf = pdf.copy(size = s); Prefs.savePdfDefaults(context, pdf)
                        })
                    }
                }
            }
        }
        item {
            Box {
                SettingRow("Kualitas default", pdf.quality.label) { qualMenu = true }
                DropdownMenu(expanded = qualMenu, onDismissRequest = { qualMenu = false }) {
                    PdfQuality.entries.forEach { q ->
                        DropdownMenuItem(text = { Text(q.label) }, onClick = {
                            qualMenu = false; pdf = pdf.copy(quality = q); Prefs.savePdfDefaults(context, pdf)
                        })
                    }
                }
            }
        }
        item {
            SettingRow("Margin halaman", if (pdf.margin) "Ya" else "Tidak") {
                pdf = pdf.copy(margin = !pdf.margin); Prefs.savePdfDefaults(context, pdf)
            }
        }
        item {
            SettingRow("Nomor halaman", if (pdf.pageNumbers) "Ya" else "Tidak") {
                pdf = pdf.copy(pageNumbers = !pdf.pageNumbers); Prefs.savePdfDefaults(context, pdf)
            }
        }
        item { SectionLabel("Pencarian") }
        item {
            SettingRow("Cari isi teks dokumen (indeks OCR)", if (ocrIndex) "Aktif" else "Mati") {
                ocrIndex = !ocrIndex; SearchIndex.setEnabled(context, ocrIndex)
            }
        }
        item {
            val prog by SearchIndex.progress.collectAsState()
            val texts by SearchIndex.texts.collectAsState()
            Text(
                prog ?: "${texts.size} dari ${docs.size} dokumen sudah terindeks",
                color = TextSub, fontSize = 12.sp, modifier = Modifier.padding(horizontal = 20.dp)
            )
        }
        item { SectionLabel("Umum") }
        item { SettingRow("Awalan nama dokumen", prefix) { prefixDialog = true } }
        item {
            SettingRow("Bersihkan cache ekspor", "") {
                java.io.File(context.cacheDir, "exports").listFiles()?.forEach { it.delete() }
                Toast.makeText(context, "Cache dibersihkan", Toast.LENGTH_SHORT).show()
            }
        }
        item { SettingRow("Tentang aplikasi", "") { about = true } }
        item { Spacer(Modifier.height(40.dp)) }
    }
    if (prefixDialog) {
        TextInputDialog("Awalan nama dokumen", prefix, onDismiss = { prefixDialog = false }) {
            Prefs.setNamePrefix(context, it); prefix = Prefs.namePrefix(context); prefixDialog = false
        }
    }
    if (about) {
        val version = remember {
            runCatching { context.packageManager.getPackageInfo(context.packageName, 0).versionName }.getOrNull() ?: "-"
        }
        AlertDialog(
            onDismissRequest = { about = false },
            containerColor = CardBg,
            icon = { Icon(Icons.Filled.Info, null, tint = Brand) },
            title = { Text("CamScanMe $version") },
            text = { Text("Pemindai dokumen offline. Semua dokumen disimpan di HP Anda, tidak diunggah ke server mana pun.") },
            confirmButton = { TextButton(onClick = { about = false }) { Text("OK", color = Brand) } },
        )
    }
}

@Composable
private fun Stat(value: String, label: String, modifier: Modifier) {
    Column(modifier, horizontalAlignment = Alignment.CenterHorizontally) {
        Text(value, color = TextMain, fontSize = 20.sp, fontWeight = FontWeight.Bold)
        Text(label, color = TextSub, fontSize = 12.sp)
    }
}

@Composable
private fun SectionLabel(t: String) {
    Text(t, color = Brand, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(start = 20.dp, top = 20.dp, bottom = 6.dp))
}

@Composable
private fun SettingRow(title: String, value: String, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().clickable(onClick = onClick).padding(horizontal = 20.dp, vertical = 16.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(title, color = TextMain, fontSize = 16.sp, modifier = Modifier.weight(1f))
        if (value.isNotEmpty()) Text(value, color = TextSub, fontSize = 14.sp)
        Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, null, tint = TextSub)
    }
}
