package com.daverin.camscanme.ui

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.widget.Toast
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
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.daverin.camscanme.data.DocStore
import com.daverin.camscanme.util.Exporter
import com.daverin.camscanme.util.Ocr

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun OcrScreen(docId: String, indices: List<Int>?, onBack: () -> Unit) {
    val context = LocalContext.current
    val store = remember { DocStore.get(context) }
    val doc = remember(docId) { store.get(docId) }
    var text by remember { mutableStateOf("") }
    var loading by remember { mutableStateOf(true) }
    var error by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(docId, indices) {
        if (doc == null) { onBack(); return@LaunchedEffect }
        try {
            text = Ocr.recognizeDoc(context, doc, indices)
            if (text.isBlank()) error = "Tidak ada teks yang terdeteksi."
        } catch (e: Exception) {
            error = "OCR gagal: ${e.message}"
        }
        loading = false
    }

    Scaffold(
        topBar = {
            TopAppBar(
                navigationIcon = { IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Kembali") } },
                title = { Text("Hasil Teks (OCR)") },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = Brand, titleContentColor = Color.White,
                    navigationIconContentColor = Color.White, actionIconContentColor = Color.White
                )
            )
        }
    ) { pad ->
        Column(Modifier.padding(pad).fillMaxSize().padding(12.dp)) {
            if (loading) {
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        CircularProgressIndicator(color = Brand)
                        Spacer(Modifier.height(12.dp))
                        Text("Mengenali teks…")
                    }
                }
            } else {
                error?.let { Text(it, color = Color(0xFFD32F2F), modifier = Modifier.padding(bottom = 8.dp)) }
                OutlinedTextField(
                    value = text,
                    onValueChange = { text = it },
                    modifier = Modifier.fillMaxWidth().weight(1f),
                    label = { Text("Teks dapat diedit") }
                )
                Spacer(Modifier.height(10.dp))
                Row(
                    Modifier.fillMaxWidth().navigationBarsPadding(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedButton(onClick = {
                        val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                        cm.setPrimaryClip(ClipData.newPlainText("OCR", text))
                        Toast.makeText(context, "Teks disalin", Toast.LENGTH_SHORT).show()
                    }, modifier = Modifier.weight(1f)) {
                        Icon(Icons.Filled.ContentCopy, null); Spacer(Modifier.width(4.dp)); Text("Salin")
                    }
                    OutlinedButton(onClick = {
                        val f = Exporter.textFile(context, doc?.name ?: "teks", text)
                        Exporter.share(context, listOf(f), "text/plain", "Kirim file .txt")
                    }, modifier = Modifier.weight(1f)) {
                        Icon(Icons.Filled.Description, null); Spacer(Modifier.width(4.dp)); Text("TXT")
                    }
                    Button(
                        onClick = { Exporter.shareText(context, text) },
                        colors = ButtonDefaults.buttonColors(containerColor = Brand),
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(Icons.Filled.Share, null); Spacer(Modifier.width(4.dp)); Text("Bagikan")
                    }
                }
            }
        }
    }
}
