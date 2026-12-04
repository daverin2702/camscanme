package com.daverin.camscanme.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CreateNewFolder
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.FolderOff
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.daverin.camscanme.data.DocStore
import kotlinx.coroutines.launch

/** Dokumen / folder terkunci yang sudah dibuka pada sesi ini. */
object Unlocked {
    val docs = mutableSetOf<String>()
    val folders = mutableSetOf<String>()
}

@Composable
fun UnlockDialog(title: String, onDismiss: () -> Unit, check: (String) -> Boolean, onOk: () -> Unit) {
    var pw by remember { mutableStateOf("") }
    var err by remember { mutableStateOf(false) }
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = CardBg,
        icon = { Icon(Icons.Filled.Lock, null, tint = Brand) },
        title = { Text(title) },
        text = {
            Column {
                OutlinedTextField(
                    pw, { pw = it; err = false }, label = { Text("Kata sandi") }, singleLine = true,
                    visualTransformation = PasswordVisualTransformation(),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                    isError = err, modifier = Modifier.fillMaxWidth()
                )
                if (err) Text("Kata sandi salah", color = MaterialTheme.colorScheme.error, fontSize = 12.sp)
            }
        },
        confirmButton = { TextButton(onClick = { if (check(pw)) onOk() else err = true }) { Text("Buka", color = Brand) } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Batal", color = TextSub) } },
    )
}

/** Pilih folder tujuan (atau buat folder baru). */
@Composable
fun FolderPickerDialog(onDismiss: () -> Unit, onPick: (String) -> Unit) {
    val context = LocalContext.current
    val store = remember { DocStore.get(context) }
    val folders by store.folders.collectAsState()
    val scope = rememberCoroutineScope()
    var newName by remember { mutableStateOf<String?>(null) }
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = CardBg,
        title = { Text("Pindahkan ke folder") },
        text = {
            LazyColumn(Modifier.heightIn(max = 360.dp)) {
                item {
                    FolderOption(Icons.Filled.FolderOff, "Tanpa folder (luar)") { onPick("") }
                }
                items(folders) { f ->
                    FolderOption(Icons.Filled.Folder, f.name, locked = f.locked) { onPick(f.id) }
                }
                item {
                    FolderOption(Icons.Filled.CreateNewFolder, "Folder baru…", tint = Brand) { newName = "" }
                }
            }
        },
        confirmButton = {},
        dismissButton = { TextButton(onClick = onDismiss) { Text("Batal", color = TextSub) } },
    )
    newName?.let {
        TextInputDialog("Folder baru", "", confirm = "Buat", label = "Nama folder", onDismiss = { newName = null }) { name ->
            newName = null
            scope.launch { onPick(store.createFolder(name).id) }
        }
    }
}

@Composable
private fun FolderOption(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    label: String,
    locked: Boolean = false,
    tint: Color = Color(0xFFF5B942),
    onClick: () -> Unit
) {
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp)).clickable(onClick = onClick).padding(vertical = 12.dp, horizontal = 6.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(icon, null, tint = tint)
        Spacer(Modifier.width(14.dp))
        Text(label, color = TextMain, modifier = Modifier.weight(1f))
        if (locked) Icon(Icons.Filled.Lock, null, tint = TextSub)
    }
}

/** Pilih tag (bisa lebih dari satu) dan tambah tag sendiri. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun TagDialog(initial: List<String>, onDismiss: () -> Unit, onSave: (List<String>) -> Unit) {
    val context = LocalContext.current
    val store = remember { DocStore.get(context) }
    var all by remember { mutableStateOf(store.allTags()) }
    var sel by remember { mutableStateOf(initial.toSet()) }
    var custom by remember { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = CardBg,
        title = { Text("Tag") },
        text = {
            Column {
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    all.forEach { t ->
                        val on = t in sel
                        Text(
                            t, color = if (on) Color.White else TextMain, fontSize = 14.sp,
                            modifier = Modifier.clip(RoundedCornerShape(16.dp)).background(if (on) Brand else Bg)
                                .clickable { sel = if (on) sel - t else sel + t }.padding(horizontal = 12.dp, vertical = 7.dp)
                        )
                    }
                }
                Spacer(Modifier.height(12.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    OutlinedTextField(custom, { custom = it.take(24) }, label = { Text("Tag baru") }, singleLine = true, modifier = Modifier.weight(1f))
                    TextButton(onClick = {
                        val t = custom.trim()
                        if (t.isNotEmpty()) { all = (all + t).distinct(); sel = sel + t; custom = "" }
                    }) { Text("Tambah", color = Brand) }
                }
            }
        },
        confirmButton = { TextButton(onClick = { onSave(all.filter { it in sel }) }) { Text("Simpan", color = Brand) } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Batal", color = TextSub) } },
    )
}
