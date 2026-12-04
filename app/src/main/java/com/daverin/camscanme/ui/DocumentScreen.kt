package com.daverin.camscanme.ui

import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.AddAPhoto
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.ChevronLeft
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.ContentCut
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Crop
import androidx.compose.material.icons.filled.DriveFileMove
import androidx.compose.material.icons.filled.Label
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.RotateRight
import com.daverin.camscanme.util.BitmapUtils
import androidx.compose.material.icons.filled.NoteAdd
import androidx.compose.material.icons.filled.PhotoLibrary
import androidx.compose.material.icons.filled.PictureAsPdf
import androidx.compose.material.icons.filled.RadioButtonUnchecked
import androidx.compose.material.icons.filled.Save
import androidx.compose.material.icons.filled.SelectAll
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.TextFields
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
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
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.daverin.camscanme.data.DocStore
import com.daverin.camscanme.util.Exporter
import com.daverin.camscanme.util.PdfOptions
import androidx.compose.material.icons.filled.ViewAgenda
import androidx.compose.material.icons.filled.GridView
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.Draw
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.width
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class, ExperimentalFoundationApi::class)
@Composable
fun DocumentScreen(
    docId: String,
    onBack: () -> Unit,
    openPage: (Int) -> Unit,
    openOcr: (List<Int>?) -> Unit,
    openDoc: (String) -> Unit,
    nav: Nav,
    initialSelect: Boolean = false,
) {
    val tools = rememberToolRunner(nav)
    val context = LocalContext.current
    val store = remember { DocStore.get(context) }
    val docs by store.docs.collectAsState()
    val doc = docs.firstOrNull { it.id == docId }
    val scope = rememberCoroutineScope()
    val scanner = rememberScanLauncher()

    var busy by remember { mutableStateOf<String?>(null) }
    var menu by remember { mutableStateOf(false) }
    var rename by remember { mutableStateOf(false) }
    var confirmDelete by remember { mutableStateOf(false) }
    var deletePages by remember { mutableStateOf<List<Int>?>(null) }
    var pdfAction by remember { mutableStateOf<String?>(null) } // "share" | "save"
    var pendingSaveOpt by remember { mutableStateOf(PdfOptions()) }
    var selectMode by remember { mutableStateOf(initialSelect) }
    var selected by remember { mutableStateOf(setOf<Int>()) }

    LaunchedEffect(doc == null) { if (doc == null) onBack() }
    if (doc == null) return
    var unlocked by remember(doc.id) { mutableStateOf(!doc.locked || doc.id in Unlocked.docs) }
    if (!unlocked) {
        Box(Modifier.fillMaxSize().background(Bg))
        UnlockDialog(
            "Dokumen \"${doc.name}\" terkunci",
            onDismiss = onBack,
            check = { store.checkLock(doc, it) },
        ) { Unlocked.docs += doc.id; unlocked = true }
        return
    }
    var tagOpen by remember { mutableStateOf(false) }
    var moveOpen by remember { mutableStateOf(false) }
    var lockOpen by remember { mutableStateOf(false) }
    var recrop by remember { mutableStateOf<Int?>(null) }
    var gridMode by remember { mutableStateOf(initialSelect) }

    fun toast(m: String) = Toast.makeText(context, m, Toast.LENGTH_SHORT).show()

    val saveLauncher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/pdf")) { uri ->
        if (uri != null) scope.launch {
            busy = "Menyimpan PDF…"
            try {
                context.contentResolver.openOutputStream(uri)?.use { Exporter.writePdf(context, doc, it, pendingSaveOpt) }
                toast("PDF tersimpan")
            } catch (e: Exception) {
                toast("Gagal menyimpan: ${e.message}")
            }
            busy = null
        }
    }
    val gallery = rememberGalleryPicker { uris ->
        scope.launch { busy = "Menambahkan halaman…"; store.addPages(doc.id, uris); busy = null }
    }
    fun addScan() = scanner.launch(100) { uris ->
        scope.launch { busy = "Menambahkan halaman…"; store.addPages(doc.id, uris); busy = null }
    }
    val pdfPicker = rememberPdfPicker { uri ->
        scope.launch {
            busy = "Menyisipkan halaman PDF…"
            try { store.addPdfPages(doc.id, uri) } catch (e: Exception) { toast(e.message ?: "PDF tidak bisa dibuka") }
            busy = null
        }
    }
    fun exitSelect() { selectMode = false; selected = emptySet() }

    Box(Modifier.fillMaxSize()) {
        Scaffold(
            containerColor = Bg,
            topBar = {
                TopAppBar(
                    navigationIcon = {
                        IconButton(onClick = { if (selectMode) exitSelect() else onBack() }) {
                            Icon(if (selectMode) Icons.Filled.Close else Icons.AutoMirrored.Filled.ArrowBack, "Kembali")
                        }
                    },
                    title = {
                        if (selectMode) Text("${selected.size} halaman dipilih")
                        else Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                doc.name, maxLines = 1, overflow = TextOverflow.Ellipsis, fontSize = 20.sp,
                                modifier = Modifier.weight(1f, fill = false).clickable { rename = true }
                            )
                            Icon(Icons.Filled.Edit, "Ganti nama", modifier = Modifier.padding(start = 4.dp).size(22.dp).clickable { rename = true })
                            Spacer(Modifier.width(8.dp))
                            Text(
                                if (doc.tags.isEmpty()) "Tag +" else doc.tags.first() + if (doc.tags.size > 1) " +${doc.tags.size - 1}" else "",
                                fontSize = 14.sp, color = TextSub, maxLines = 1,
                                modifier = Modifier.clip(RoundedCornerShape(6.dp)).border(1.dp, Divider, RoundedCornerShape(6.dp))
                                    .clickable { tagOpen = true }.padding(horizontal = 8.dp, vertical = 3.dp)
                            )
                        }
                    },
                    actions = {
                        if (selectMode) {
                            IconButton(onClick = {
                                selected = if (selected.size == doc.pages.size) emptySet() else doc.pages.indices.toSet()
                            }) { Icon(Icons.Filled.SelectAll, "Pilih semua") }
                        } else {
                            IconButton(onClick = { gridMode = !gridMode }) {
                                Icon(if (gridMode) Icons.Filled.ViewAgenda else Icons.Filled.GridView, "Tampilan halaman")
                            }
                            Box {
                                IconButton(onClick = { menu = true }) { Icon(Icons.Filled.MoreVert, "Lainnya") }
                                DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                                    DropdownMenuItem(text = { Text("Simpan PDF ke perangkat") },
                                        leadingIcon = { Icon(Icons.Filled.Save, null) },
                                        onClick = { menu = false; pdfAction = "save" })
                                    DropdownMenuItem(text = { Text("Impor gambar") },
                                        leadingIcon = { Icon(Icons.Filled.PhotoLibrary, null) },
                                        onClick = { menu = false; gallery() })
                                    DropdownMenuItem(text = { Text("Bagikan sebagai JPG") },
                                        leadingIcon = { Icon(Icons.Filled.Image, null) },
                                        onClick = {
                                            menu = false
                                            scope.launch {
                                                Exporter.share(context, Exporter.jpgFiles(context, doc), "image/jpeg")
                                            }
                                        })
                                    DropdownMenuItem(text = { Text("Sisipkan halaman dari PDF") },
                                        leadingIcon = { Icon(Icons.Filled.PictureAsPdf, null) },
                                        onClick = { menu = false; pdfPicker() })
                                    DropdownMenuItem(text = { Text("Tambah halaman kosong") },
                                        leadingIcon = { Icon(Icons.Filled.NoteAdd, null) },
                                        onClick = {
                                            menu = false
                                            scope.launch { store.insertBlankPage(doc.id, doc.pages.size) }
                                        })
                                    DropdownMenuItem(text = { Text("Ekstrak teks (OCR)") },
                                        leadingIcon = { Icon(Icons.Filled.TextFields, null) },
                                        onClick = { menu = false; openOcr(null) })
                                    DropdownMenuItem(text = { Text("Ke Word") },
                                        leadingIcon = { Icon(Icons.Filled.TextFields, null) },
                                        onClick = { menu = false; tools.exec(ToolId.TO_WORD, doc.id) })
                                    DropdownMenuItem(text = { Text("Ke Excel") },
                                        leadingIcon = { Icon(Icons.Filled.TextFields, null) },
                                        onClick = { menu = false; tools.exec(ToolId.TO_EXCEL, doc.id) })
                                    DropdownMenuItem(text = { Text("Ke PPT") },
                                        leadingIcon = { Icon(Icons.Filled.TextFields, null) },
                                        onClick = { menu = false; tools.exec(ToolId.TO_PPT, doc.id) })
                                    DropdownMenuItem(text = { Text("PDF ke Gambar Panjang") },
                                        leadingIcon = { Icon(Icons.Filled.Image, null) },
                                        onClick = { menu = false; tools.exec(ToolId.PDF_TO_LONG, doc.id) })
                                    DropdownMenuItem(text = { Text("Tanda tangani") },
                                        leadingIcon = { Icon(Icons.Filled.Edit, null) },
                                        onClick = { menu = false; tools.exec(ToolId.SIGN, doc.id) })
                                    DropdownMenuItem(text = { Text("Tambah Tanda Air") },
                                        leadingIcon = { Icon(Icons.Filled.Edit, null) },
                                        onClick = { menu = false; tools.exec(ToolId.WATERMARK, doc.id) })
                                    DropdownMenuItem(text = { Text("Hapus Penanda") },
                                        leadingIcon = { Icon(Icons.Filled.Edit, null) },
                                        onClick = { menu = false; tools.exec(ToolId.REMOVE_MARKS, doc.id) })
                                    DropdownMenuItem(text = { Text("Urutkan Ulang Halaman") },
                                        leadingIcon = { Icon(Icons.Filled.Edit, null) },
                                        onClick = { menu = false; tools.exec(ToolId.REORDER, doc.id) })
                                    DropdownMenuItem(text = { Text("Kunci PDF (kata sandi)") },
                                        leadingIcon = { Icon(Icons.Filled.Save, null) },
                                        onClick = { menu = false; tools.exec(ToolId.LOCK, doc.id) })
                                    DropdownMenuItem(text = { Text("Kompres PDF") },
                                        leadingIcon = { Icon(Icons.Filled.PictureAsPdf, null) },
                                        onClick = { menu = false; tools.exec(ToolId.COMPRESS, doc.id) })
                                    DropdownMenuItem(text = { Text("Cetak") },
                                        leadingIcon = { Icon(Icons.Filled.Image, null) },
                                        onClick = { menu = false; tools.exec(ToolId.PRINT, doc.id) })
                                    DropdownMenuItem(text = { Text("Pilih halaman") },
                                        leadingIcon = { Icon(Icons.Filled.CheckCircle, null) },
                                        onClick = { menu = false; selectMode = true })
                                    DropdownMenuItem(text = { Text("Duplikat dokumen") },
                                        leadingIcon = { Icon(Icons.Filled.ContentCopy, null) },
                                        onClick = {
                                            menu = false
                                            scope.launch { store.duplicate(doc.id)?.let { openDoc(it.id) } }
                                        })
                                    HorizontalDivider()
                                    DropdownMenuItem(text = { Text("Tag") },
                                        leadingIcon = { Icon(Icons.Filled.Label, null) },
                                        onClick = { menu = false; tagOpen = true })
                                    DropdownMenuItem(text = { Text("Pindahkan ke folder") },
                                        leadingIcon = { Icon(Icons.Filled.DriveFileMove, null) },
                                        onClick = { menu = false; moveOpen = true })
                                    DropdownMenuItem(text = { Text(if (doc.locked) "Hapus kunci dokumen" else "Kunci dokumen") },
                                        leadingIcon = { Icon(Icons.Filled.Lock, null) },
                                        onClick = {
                                            menu = false
                                            if (doc.locked) scope.launch { store.setLock(doc.id, null); toast("Kunci dihapus") }
                                            else lockOpen = true
                                        })
                                    DropdownMenuItem(text = { Text("Hapus dokumen") },
                                        leadingIcon = { Icon(Icons.Filled.Delete, null) },
                                        onClick = { menu = false; confirmDelete = true })
                                }
                            }
                        }
                    },
                    colors = TopAppBarDefaults.topAppBarColors(
                        containerColor = if (selectMode) BrandLight else Header,
                        titleContentColor = Color.White,
                        navigationIconContentColor = Color.White,
                        actionIconContentColor = Color.White
                    )
                )
            },
            bottomBar = {
                Surface(color = Header, shadowElevation = 8.dp) {
                    Row(
                        Modifier.fillMaxWidth().navigationBarsPadding().padding(vertical = 6.dp),
                        horizontalArrangement = Arrangement.SpaceEvenly
                    ) {
                        if (selectMode) {
                            BottomAction(Icons.Filled.Share, "Bagikan") {
                                if (selected.isEmpty()) return@BottomAction
                                scope.launch {
                                    Exporter.share(context, Exporter.jpgFiles(context, doc, selected.toList()), "image/jpeg")
                                }
                            }
                            BottomAction(Icons.Filled.TextFields, "Teks") {
                                if (selected.isNotEmpty()) openOcr(selected.sorted())
                            }
                            BottomAction(Icons.Filled.RotateRight, "Putar") {
                                if (selected.isEmpty()) return@BottomAction
                                scope.launch {
                                    busy = "Memutar halaman…"
                                    store.transformPages(doc.id, selected) { BitmapUtils.rotate(it, 90) }
                                    busy = null
                                }
                            }
                            BottomAction(Icons.Filled.ContentCut, "Pisahkan") {
                                if (selected.isEmpty()) return@BottomAction
                                scope.launch {
                                    val nd = store.extractPages(doc.id, selected.toList())
                                    exitSelect()
                                    toast("Dokumen baru dibuat: ${nd?.name}")
                                }
                            }
                            BottomAction(Icons.Filled.Delete, "Hapus") {
                                if (selected.isNotEmpty()) deletePages = selected.sortedDescending()
                            }
                        } else {
                            BottomAction(Icons.Filled.AddAPhoto, "Tambah") { addScan() }
                            BottomAction(Icons.Filled.Edit, "Edit") { openPage(0) }
                            BottomAction(Icons.Filled.Share, "Bagikan") { pdfAction = "share" }
                            BottomAction(Icons.Filled.Description, "Ke Word") { tools.exec(ToolId.TO_WORD, doc.id) }
                            BottomAction(Icons.Filled.Draw, "Tanda tangani") { tools.exec(ToolId.SIGN, doc.id) }
                        }
                    }
                }
            }
        ) { pad ->
          if (!gridMode && !selectMode) {
            LazyColumn(
                contentPadding = PaddingValues(top = pad.calculateTopPadding(), bottom = pad.calculateBottomPadding() + 10.dp),
                modifier = Modifier.fillMaxSize().background(Color(0xFF1E1F23))
            ) {
                itemsIndexed(doc.pages, key = { _, p -> "l_$p" }) { i, p ->
                    Column(Modifier.fillMaxWidth().clickable { openPage(i) }.padding(horizontal = 12.dp, vertical = 6.dp)) {
                        AsyncImage(
                            model = store.pageFile(doc.id, p), contentDescription = "Halaman ${i + 1}",
                            contentScale = ContentScale.FillWidth, modifier = Modifier.fillMaxWidth().background(Color.White)
                        )
                        val title = doc.titles[p]
                        Text(
                            if (title != null) "${i + 1}. $title" else "${i + 1}/${doc.pages.size}",
                            color = TextSub, fontSize = 13.sp, modifier = Modifier.align(Alignment.CenterHorizontally).padding(top = 4.dp)
                        )
                    }
                }
            }
          } else
            LazyVerticalGrid(
                columns = GridCells.Fixed(2),
                contentPadding = PaddingValues(
                    start = 14.dp, end = 14.dp,
                    top = pad.calculateTopPadding() + 14.dp,
                    bottom = pad.calculateBottomPadding() + 14.dp
                ),
                horizontalArrangement = Arrangement.spacedBy(14.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp),
                modifier = Modifier.fillMaxSize()
            ) {
                itemsIndexed(doc.pages, key = { _, p -> p }) { i, p ->
                    val isSel = i in selected
                    PageCard(
                        model = store.pageFile(doc.id, p),
                        number = i + 1,
                        selectMode = selectMode,
                        selected = isSel,
                        canLeft = i > 0,
                        canRight = i < doc.pages.lastIndex,
                        onClick = {
                            if (selectMode) selected = if (isSel) selected - i else selected + i
                            else openPage(i)
                        },
                        onLong = { if (!selectMode) { selectMode = true; selected = setOf(i) } },
                        onLeft = { scope.launch { store.movePage(doc.id, i, i - 1) } },
                        onRight = { scope.launch { store.movePage(doc.id, i, i + 1) } },
                        onDelete = { deletePages = listOf(i) },
                        onInsertBlank = { scope.launch { store.insertBlankPage(doc.id, i + 1) } },
                        onRecrop = { recrop = i },
                        onRotate = { scope.launch { busy = "Memutar…"; store.transformPages(doc.id, listOf(i)) { BitmapUtils.rotate(it, 90) }; busy = null } },
                    )
                }
            }
        }
        recrop?.let { idx ->
            val name = doc.pages.getOrNull(idx)
            if (name != null) {
                CropFlow(
                    uris = listOf(android.net.Uri.fromFile(store.pageFile(doc.id, name))),
                    onCancel = { recrop = null },
                    onDone = { bmps ->
                        recrop = null
                        scope.launch { bmps.firstOrNull()?.let { store.replacePage(doc.id, idx, it) } }
                    }
                )
            }
        }
        busy?.let { LoadingOverlay(it) }
    }

    if (tagOpen) {
        TagDialog(doc.tags, onDismiss = { tagOpen = false }) { t -> tagOpen = false; scope.launch { store.setTags(listOf(doc.id), t) } }
    }
    if (moveOpen) {
        FolderPickerDialog(onDismiss = { moveOpen = false }) { fid ->
            moveOpen = false; scope.launch { store.moveToFolder(listOf(doc.id), fid); toast("Dipindahkan") }
        }
    }
    if (lockOpen) {
        PasswordDialog(
            onDismiss = { lockOpen = false }, title = "Kunci dokumen",
            note = "Kata sandi diminta setiap membuka dokumen ini di aplikasi.", confirm = "Kunci"
        ) { pw ->
            lockOpen = false
            scope.launch { store.setLock(doc.id, pw); Unlocked.docs += doc.id; toast("Dokumen dikunci") }
        }
    }
    if (rename) {
        TextInputDialog("Ganti nama", doc.name, onDismiss = { rename = false }) { n ->
            scope.launch { store.rename(doc.id, n) }
            rename = false
        }
    }
    if (confirmDelete) {
        ConfirmDialog("Hapus dokumen", "Hapus \"${doc.name}\"?", onDismiss = { confirmDelete = false }) {
            confirmDelete = false
            scope.launch { store.deleteDocs(listOf(doc.id)) }
        }
    }
    deletePages?.let { list ->
        ConfirmDialog("Hapus halaman", "Hapus ${list.size} halaman?", onDismiss = { deletePages = null }) {
            deletePages = null
            exitSelect()
            scope.launch { list.sortedDescending().forEach { store.deletePage(doc.id, it) } }
        }
    }
    pdfAction?.let { action ->
        PdfOptionsDialog(
            if (action == "save") "Simpan PDF" else "Bagikan PDF",
            onDismiss = { pdfAction = null }
        ) { opt ->
            pdfAction = null
            if (action == "save") {
                pendingSaveOpt = opt
                saveLauncher.launch(Exporter.safeName(doc.name) + ".pdf")
            } else scope.launch {
                busy = "Membuat PDF…"
                val f = Exporter.pdfFile(context, doc, opt)
                busy = null
                Exporter.share(context, listOf(f), "application/pdf")
            }
        }
    }
}

@Composable
private fun BottomAction(icon: ImageVector, label: String, onClick: () -> Unit) {
    Column(
        Modifier.clip(RoundedCornerShape(10.dp)).clickable(onClick = onClick).padding(horizontal = 14.dp, vertical = 4.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Icon(icon, label, tint = TextMain)
        Text(label, fontSize = 11.sp, color = TextMain)
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun PageCard(
    model: Any,
    number: Int,
    selectMode: Boolean,
    selected: Boolean,
    canLeft: Boolean,
    canRight: Boolean,
    onClick: () -> Unit,
    onLong: () -> Unit,
    onLeft: () -> Unit,
    onRight: () -> Unit,
    onDelete: () -> Unit,
    onInsertBlank: () -> Unit,
    onRecrop: () -> Unit,
    onRotate: () -> Unit,
) {
    var menu by remember { mutableStateOf(false) }
    Column {
        Box(
            Modifier
                .fillMaxWidth()
                .aspectRatio(0.72f)
                .clip(RoundedCornerShape(8.dp))
                .background(Color.White)
                .border(
                    if (selected) 3.dp else 1.dp,
                    if (selected) Brand else Divider,
                    RoundedCornerShape(8.dp)
                )
                .combinedClickable(onClick = onClick, onLongClick = onLong)
        ) {
            AsyncImage(
                model = model,
                contentDescription = "Halaman $number",
                contentScale = ContentScale.Fit,
                modifier = Modifier.fillMaxSize().padding(4.dp)
            )
            if (selectMode) {
                Icon(
                    if (selected) Icons.Filled.CheckCircle else Icons.Filled.RadioButtonUnchecked,
                    null,
                    tint = if (selected) Brand else Color.Gray,
                    modifier = Modifier.align(Alignment.TopEnd).padding(6.dp)
                )
            }
        }
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
            Box(
                Modifier.clip(RoundedCornerShape(10.dp)).background(Brand).padding(horizontal = 8.dp, vertical = 1.dp)
            ) { Text("$number", color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.Bold) }
            Box(Modifier.weight(1f))
            if (!selectMode) {
                Box {
                    IconButton(onClick = { menu = true }, modifier = Modifier.size(32.dp)) {
                        Icon(Icons.Filled.MoreVert, "Menu halaman", modifier = Modifier.size(18.dp))
                    }
                    DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                        DropdownMenuItem(text = { Text("Edit / Filter") }, leadingIcon = { Icon(Icons.Filled.Edit, null) },
                            onClick = { menu = false; onClick() })
                        if (canLeft) DropdownMenuItem(text = { Text("Pindah ke depan") },
                            leadingIcon = { Icon(Icons.Filled.ChevronLeft, null) },
                            onClick = { menu = false; onLeft() })
                        if (canRight) DropdownMenuItem(text = { Text("Pindah ke belakang") },
                            leadingIcon = { Icon(Icons.Filled.ChevronRight, null) },
                            onClick = { menu = false; onRight() })
                        DropdownMenuItem(text = { Text("Potong ulang") },
                            leadingIcon = { Icon(Icons.Filled.Crop, null) },
                            onClick = { menu = false; onRecrop() })
                        DropdownMenuItem(text = { Text("Putar 90°") },
                            leadingIcon = { Icon(Icons.Filled.RotateRight, null) },
                            onClick = { menu = false; onRotate() })
                        DropdownMenuItem(text = { Text("Sisipkan halaman kosong") },
                            leadingIcon = { Icon(Icons.Filled.NoteAdd, null) },
                            onClick = { menu = false; onInsertBlank() })
                        DropdownMenuItem(text = { Text("Hapus halaman") }, leadingIcon = { Icon(Icons.Filled.Delete, null) },
                            onClick = { menu = false; onDelete() })
                    }
                }
            }
        }
    }
}
