package com.daverin.camscanme.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.RadioButtonDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.daverin.camscanme.data.Prefs
import com.daverin.camscanme.util.PdfOptions
import com.daverin.camscanme.util.PdfPageSize
import com.daverin.camscanme.util.PdfQuality
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

fun formatDate(t: Long): String =
    SimpleDateFormat("dd/MM/yyyy HH:mm", Locale("in", "ID")).format(Date(t))

fun formatSize(b: Long): String = when {
    b >= 1024 * 1024 -> String.format(Locale.US, "%.1f MB", b / 1024f / 1024f)
    b >= 1024 -> "${b / 1024} KB"
    else -> "$b B"
}

/** Ikon bulat bergaya kartu alat: lingkaran gelap dengan simbol berwarna. */
@Composable
fun ToolCircle(icon: ImageVector, tint: Color, size: Dp = 58.dp, letter: String? = null) {
    Box(
        Modifier.size(size).clip(CircleShape).background(tint.copy(alpha = 0.16f).compositeOver(Bg)),
        contentAlignment = Alignment.Center
    ) {
        if (letter != null) {
            Box(
                Modifier.size(size * 0.48f).clip(RoundedCornerShape(5.dp)).background(tint),
                contentAlignment = Alignment.Center
            ) { Text(letter, color = Color.White, fontWeight = FontWeight.Black, fontSize = (size.value * 0.26f).sp) }
        } else {
            Icon(icon, null, tint = tint, modifier = Modifier.size(size * 0.5f))
        }
    }
}

private fun Color.compositeOver(bg: Color): Color {
    val a = alpha
    return Color(
        red = red * a + bg.red * (1 - a),
        green = green * a + bg.green * (1 - a),
        blue = blue * a + bg.blue * (1 - a),
        alpha = 1f
    )
}

@Composable
fun ToolCell(label: String, icon: ImageVector, tint: Color, modifier: Modifier = Modifier, letter: String? = null, onClick: () -> Unit) {
    Column(
        modifier.clip(RoundedCornerShape(12.dp)).clickable(onClick = onClick).padding(vertical = 8.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        ToolCircle(icon, tint, letter = letter)
        Spacer(Modifier.height(8.dp))
        Text(
            label, fontSize = 13.sp, lineHeight = 16.sp, color = TextMain,
            textAlign = TextAlign.Center, maxLines = 2, modifier = Modifier.padding(horizontal = 2.dp)
        )
    }
}

@Composable
fun TextInputDialog(
    title: String,
    initial: String,
    confirm: String = "Simpan",
    label: String = "Nama",
    onDismiss: () -> Unit,
    onConfirm: (String) -> Unit,
) {
    var text by remember { mutableStateOf(initial) }
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = CardBg,
        title = { Text(title) },
        text = {
            OutlinedTextField(
                value = text,
                onValueChange = { text = it },
                label = { Text(label) },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )
        },
        confirmButton = { TextButton(onClick = { onConfirm(text.trim()) }) { Text(confirm, color = Brand) } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Batal", color = TextSub) } },
    )
}

@Composable
fun PasswordDialog(
    onDismiss: () -> Unit,
    title: String = "Kunci PDF dengan kata sandi",
    note: String = "PDF hanya bisa dibuka dengan kata sandi ini. Simpan baik-baik, tidak bisa dipulihkan.",
    confirm: String = "Kunci",
    onConfirm: (String) -> Unit,
) {
    var p1 by remember { mutableStateOf("") }
    var p2 by remember { mutableStateOf("") }
    var err by remember { mutableStateOf<String?>(null) }
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = CardBg,
        title = { Text(title) },
        text = {
            Column {
                OutlinedTextField(
                    p1, { p1 = it }, label = { Text("Kata sandi") }, singleLine = true,
                    visualTransformation = PasswordVisualTransformation(),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(Modifier.height(8.dp))
                OutlinedTextField(
                    p2, { p2 = it }, label = { Text("Ulangi kata sandi") }, singleLine = true,
                    visualTransformation = PasswordVisualTransformation(),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                    modifier = Modifier.fillMaxWidth()
                )
                err?.let { Text(it, color = MaterialTheme.colorScheme.error, fontSize = 12.sp, modifier = Modifier.padding(top = 6.dp)) }
                Text(
                    note,
                    color = TextSub, fontSize = 12.sp, modifier = Modifier.padding(top = 8.dp)
                )
            }
        },
        confirmButton = {
            TextButton(onClick = {
                err = when {
                    p1.length < 4 -> "Minimal 4 karakter"
                    p1 != p2 -> "Kata sandi tidak sama"
                    p1.any { it.code > 255 } -> "Gunakan huruf/angka biasa"
                    else -> null
                }
                if (err == null) onConfirm(p1)
            }) { Text(confirm, color = Brand) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Batal", color = TextSub) } },
    )
}

@Composable
fun ConfirmDialog(title: String, message: String, confirm: String = "Hapus", onDismiss: () -> Unit, onConfirm: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = CardBg,
        title = { Text(title) },
        text = { Text(message) },
        confirmButton = {
            TextButton(onClick = onConfirm) { Text(confirm, color = MaterialTheme.colorScheme.error) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Batal", color = TextSub) } },
    )
}

/** Dialog proses (tidak bisa ditutup) - tampil di atas layar mana pun. */
@Composable
fun LoadingOverlay(message: String) {
    Dialog(onDismissRequest = {}, properties = DialogProperties(dismissOnBackPress = false, dismissOnClickOutside = false)) {
        Surface(shape = RoundedCornerShape(16.dp), color = CardBg) {
            Row(Modifier.padding(24.dp), verticalAlignment = Alignment.CenterVertically) {
                CircularProgressIndicator(color = Brand)
                Spacer(Modifier.width(16.dp))
                Text(message, color = TextMain)
            }
        }
    }
}

@Composable
fun PdfOptionsDialog(
    title: String,
    onDismiss: () -> Unit,
    initialQuality: PdfQuality? = null,
    onConfirm: (PdfOptions) -> Unit,
) {
    val context = LocalContext.current
    val def = remember { Prefs.pdfDefaults(context) }
    var size by remember { mutableStateOf(def.size) }
    var quality by remember { mutableStateOf(initialQuality ?: def.quality) }
    var margin by remember { mutableStateOf(def.margin) }
    var numbers by remember { mutableStateOf(def.pageNumbers) }
    val rb = RadioButtonDefaults.colors(selectedColor = Brand)
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = CardBg,
        title = { Text(title) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text("Ukuran halaman", fontWeight = FontWeight.SemiBold)
                PdfPageSize.entries.forEach { s ->
                    Row(
                        Modifier.fillMaxWidth().clickable { size = s }.height(40.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        RadioButton(selected = size == s, onClick = { size = s }, colors = rb)
                        Text(s.label)
                    }
                }
                Spacer(Modifier.height(6.dp))
                Text("Kualitas", fontWeight = FontWeight.SemiBold)
                PdfQuality.entries.forEach { q ->
                    Row(
                        Modifier.fillMaxWidth().clickable { quality = q }.height(40.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        RadioButton(selected = quality == q, onClick = { quality = q }, colors = rb)
                        Text(q.label)
                    }
                }
                val cb = CheckboxDefaults.colors(checkedColor = Brand)
                Row(Modifier.clickable { margin = !margin }, verticalAlignment = Alignment.CenterVertically) {
                    Checkbox(checked = margin, onCheckedChange = { margin = it }, colors = cb)
                    Text("Beri margin")
                }
                Row(Modifier.clickable { numbers = !numbers }, verticalAlignment = Alignment.CenterVertically) {
                    Checkbox(checked = numbers, onCheckedChange = { numbers = it }, colors = cb)
                    Text("Nomor halaman")
                }
            }
        },
        confirmButton = {
            TextButton(onClick = { onConfirm(PdfOptions(size, quality, margin, numbers)) }) { Text("Lanjut", color = Brand) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Batal", color = TextSub) } },
    )
}
