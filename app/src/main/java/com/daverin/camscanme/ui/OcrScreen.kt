package com.daverin.camscanme.ui

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.widget.Toast
import androidx.compose.foundation.background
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.daverin.camscanme.data.DocStore
import com.daverin.camscanme.util.Exporter
import com.daverin.camscanme.util.Ocr
import com.daverin.camscanme.util.Solver
import com.daverin.camscanme.util.Translate
import kotlinx.coroutines.launch

/**
 * mode: "text" = Ekstrak Teks, "translate" = Penerjemahan foto, "solve" = Rumus / Solver.
 */
@Composable
fun OcrScreen(docId: String, indices: List<Int>?, mode: String = "text", onBack: () -> Unit) {
    val context = LocalContext.current
    val store = remember { DocStore.get(context) }
    val doc = remember(docId) { store.get(docId) }
    val scope = rememberCoroutineScope()
    var text by remember { mutableStateOf("") }
    var loading by remember { mutableStateOf(true) }
    var error by remember { mutableStateOf<String?>(null) }

    // terjemahan
    var srcLang by remember { mutableStateOf("en") }
    var dstLang by remember { mutableStateOf("id") }
    var translated by remember { mutableStateOf("") }
    var translating by remember { mutableStateOf(false) }
    var engineInfo by remember { mutableStateOf("") }
    var langMenu by remember { mutableStateOf(0) } // 1 = sumber, 2 = tujuan

    // solver
    var solved by remember { mutableStateOf<List<Solver.Result>>(emptyList()) }

    fun toast(m: String) = Toast.makeText(context, m, Toast.LENGTH_SHORT).show()
    fun copy(t: String) {
        val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
        cm.setPrimaryClip(ClipData.newPlainText("teks", t))
        toast("Disalin")
    }

    fun doTranslate() {
        if (text.isBlank()) return
        scope.launch {
            translating = true
            engineInfo = "Menerjemahkan… (pertama kali mengunduh model bahasa, butuh internet)"
            translated = try {
                val r = Translate.translate(text, srcLang, dstLang)
                engineInfo = "Mesin: ${r.engine.label}"
                r.text
            } catch (e: Exception) {
                engineInfo = "Gagal: ${e.message ?: ""}"
                toast("Terjemahan gagal. Periksa koneksi internet lalu coba lagi.")
                ""
            }
            translating = false
        }
    }

    LaunchedEffect(docId, indices) {
        if (doc == null) { onBack(); return@LaunchedEffect }
        try {
            text = Ocr.recognizeDoc(context, doc, indices)
            if (text.isBlank()) error = "Tidak ada teks yang terdeteksi."
        } catch (e: Exception) {
            error = "OCR gagal: ${e.message}"
        }
        loading = false
        when (mode) {
            "translate" -> if (text.isNotBlank()) {
                srcLang = Translate.detect(text)
                dstLang = if (srcLang == "id") "en" else "id"
                doTranslate()
            }
            "solve" -> solved = Solver.solveAll(text)
        }
    }

    val title = when (mode) {
        "translate" -> "Penerjemahan foto"
        "solve" -> "Rumus / Solver"
        else -> "Ekstrak Teks"
    }

    Column(Modifier.fillMaxSize().background(Bg)) {
        SimpleTopBar(title, onBack)
        if (loading) {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    CircularProgressIndicator(color = Brand)
                    Spacer(Modifier.height(12.dp))
                    Text("Mengenali teks…", color = TextMain)
                }
            }
            return@Column
        }
        Column(Modifier.weight(1f).padding(12.dp)) {
            error?.let { Text(it, color = Color(0xFFFF7961), modifier = Modifier.padding(bottom = 8.dp)) }
            when (mode) {
                "translate" -> {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box {
                            OutlinedButton(onClick = { langMenu = 1 }) { Text(Translate.name(srcLang), color = TextMain) }
                            DropdownMenu(expanded = langMenu == 1, onDismissRequest = { langMenu = 0 }) {
                                Translate.languages.forEach { (c, n) ->
                                    DropdownMenuItem(text = { Text(n) }, onClick = { srcLang = c; langMenu = 0; doTranslate() })
                                }
                            }
                        }
                        Text("  →  ", color = TextSub)
                        Box {
                            OutlinedButton(onClick = { langMenu = 2 }) { Text(Translate.name(dstLang), color = TextMain) }
                            DropdownMenu(expanded = langMenu == 2, onDismissRequest = { langMenu = 0 }) {
                                Translate.languages.forEach { (c, n) ->
                                    DropdownMenuItem(text = { Text(n) }, onClick = { dstLang = c; langMenu = 0; doTranslate() })
                                }
                            }
                        }
                    }
                    Spacer(Modifier.height(8.dp))
                    OutlinedTextField(
                        value = text, onValueChange = { text = it },
                        modifier = Modifier.fillMaxWidth().weight(1f),
                        label = { Text("Teks asli") }
                    )
                    Spacer(Modifier.height(8.dp))
                    if (engineInfo.isNotEmpty()) Text(engineInfo, color = TextSub, fontSize = 12.sp)
                    Box(Modifier.fillMaxWidth().weight(1f)) {
                        OutlinedTextField(
                            value = translated, onValueChange = { translated = it },
                            modifier = Modifier.fillMaxSize(),
                            label = { Text("Terjemahan") }
                        )
                        if (translating) CircularProgressIndicator(color = Brand, modifier = Modifier.align(Alignment.Center))
                    }
                }
                "solve" -> {
                    OutlinedTextField(
                        value = text, onValueChange = { text = it },
                        modifier = Modifier.fillMaxWidth().height(140.dp),
                        label = { Text("Soal (perbaiki jika ada salah baca)") }
                    )
                    Spacer(Modifier.height(8.dp))
                    Button(
                        onClick = { solved = Solver.solveAll(text); if (solved.isEmpty()) toast("Tidak ada soal yang bisa dihitung") },
                        colors = ButtonDefaults.buttonColors(containerColor = Brand),
                        modifier = Modifier.fillMaxWidth()
                    ) { Text("Hitung") }
                    Spacer(Modifier.height(8.dp))
                    LazyColumn(Modifier.weight(1f)) {
                        items(solved) { r ->
                            Column(
                                Modifier.fillMaxWidth().padding(vertical = 5.dp).clip(RoundedCornerShape(12.dp))
                                    .background(CardBg).padding(14.dp)
                            ) {
                                Text(r.input, color = TextSub, fontSize = 13.sp)
                                Text(r.answer, color = Brand, fontSize = 22.sp, fontWeight = FontWeight.Bold)
                                Text(r.steps, color = TextMain, fontSize = 13.sp)
                            }
                        }
                    }
                    Text(
                        "Mendukung hitungan (+ − × ÷ ^ √ %), sin/cos/tan, log, serta persamaan x (linear & kuadrat).",
                        color = TextSub, fontSize = 11.sp
                    )
                }
                else -> {
                    OutlinedTextField(
                        value = text, onValueChange = { text = it },
                        modifier = Modifier.fillMaxWidth().weight(1f),
                        label = { Text("Teks dapat diedit") }
                    )
                }
            }
        }
        val out = if (mode == "translate" && translated.isNotBlank()) translated
        else if (mode == "solve" && solved.isNotEmpty()) solved.joinToString("\n") { "${it.input}  →  ${it.answer}" }
        else text
        Row(
            Modifier.fillMaxWidth().background(Header).navigationBarsPadding().padding(12.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            OutlinedButton(onClick = { copy(out) }, modifier = Modifier.weight(1f)) {
                Icon(Icons.Filled.ContentCopy, null, tint = TextMain); Spacer(Modifier.width(4.dp)); Text("Salin", color = TextMain)
            }
            OutlinedButton(onClick = {
                val f = Exporter.textFile(context, doc?.name ?: "teks", out)
                Exporter.share(context, listOf(f), "text/plain", "Kirim file .txt")
            }, modifier = Modifier.weight(1f)) {
                Icon(Icons.Filled.Description, null, tint = TextMain); Spacer(Modifier.width(4.dp)); Text("TXT", color = TextMain)
            }
            Button(
                onClick = { Exporter.shareText(context, out) },
                colors = ButtonDefaults.buttonColors(containerColor = Brand),
                modifier = Modifier.weight(1f)
            ) {
                Icon(Icons.Filled.Share, null); Spacer(Modifier.width(4.dp)); Text("Bagikan")
            }
        }
    }
}
