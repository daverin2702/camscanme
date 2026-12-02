package com.daverin.camscanme.ui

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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.daverin.camscanme.util.PdfOptions
import com.daverin.camscanme.util.PdfPageSize
import com.daverin.camscanme.util.PdfQuality
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

fun formatDate(t: Long): String =
    SimpleDateFormat("dd MMM yyyy HH:mm", Locale("in", "ID")).format(Date(t))

fun formatSize(b: Long): String = when {
    b >= 1024 * 1024 -> String.format(Locale.US, "%.1f MB", b / 1024f / 1024f)
    b >= 1024 -> "${b / 1024} KB"
    else -> "$b B"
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
        confirmButton = { TextButton(onClick = { onConfirm(text.trim()) }) { Text(confirm) } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Batal") } },
    )
}

@Composable
fun ConfirmDialog(title: String, message: String, confirm: String = "Hapus", onDismiss: () -> Unit, onConfirm: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = { Text(message) },
        confirmButton = {
            TextButton(onClick = onConfirm) { Text(confirm, color = MaterialTheme.colorScheme.error) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Batal") } },
    )
}

@Composable
fun LoadingOverlay(message: String) {
    Box(
        Modifier
            .fillMaxSize()
            .background(Color(0x88000000))
            .clickable(enabled = true, onClick = {}),
        contentAlignment = Alignment.Center
    ) {
        Card(shape = RoundedCornerShape(16.dp), colors = CardDefaults.cardColors(containerColor = Color.White)) {
            Row(Modifier.padding(24.dp), verticalAlignment = Alignment.CenterVertically) {
                CircularProgressIndicator(color = Brand)
                Spacer(Modifier.width(16.dp))
                Text(message)
            }
        }
    }
}

@Composable
fun PdfOptionsDialog(
    title: String,
    onDismiss: () -> Unit,
    onConfirm: (PdfOptions) -> Unit,
) {
    var size by remember { mutableStateOf(PdfPageSize.A4) }
    var quality by remember { mutableStateOf(PdfQuality.NORMAL) }
    var margin by remember { mutableStateOf(true) }
    var numbers by remember { mutableStateOf(false) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text("Ukuran halaman", fontWeight = FontWeight.SemiBold)
                PdfPageSize.entries.forEach { s ->
                    Row(
                        Modifier.fillMaxWidth().clickable { size = s }.height(40.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        RadioButton(selected = size == s, onClick = { size = s })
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
                        RadioButton(selected = quality == q, onClick = { quality = q })
                        Text(q.label)
                    }
                }
                Row(Modifier.clickable { margin = !margin }, verticalAlignment = Alignment.CenterVertically) {
                    Checkbox(checked = margin, onCheckedChange = { margin = it })
                    Text("Beri margin")
                }
                Row(Modifier.clickable { numbers = !numbers }, verticalAlignment = Alignment.CenterVertically) {
                    Checkbox(checked = numbers, onCheckedChange = { numbers = it })
                    Text("Nomor halaman")
                }
            }
        },
        confirmButton = {
            TextButton(onClick = { onConfirm(PdfOptions(size, quality, margin, numbers)) }) { Text("Lanjut") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Batal") } },
    )
}
