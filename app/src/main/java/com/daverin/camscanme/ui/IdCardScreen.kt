package com.daverin.camscanme.ui

import android.graphics.Bitmap
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.HelpOutline
import androidx.compose.material.icons.filled.PhotoLibrary
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.daverin.camscanme.data.DocStore
import com.daverin.camscanme.util.BitmapUtils
import com.daverin.camscanme.util.IdCopy
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private val CamBg = Color(0xFF121314)
private val ChipBg = Color(0xFF34353A)

private val purposeSuggestions = listOf(
    "Hanya untuk pengajuan pinjaman",
    "Hanya untuk administrasi",
    "Hanya untuk verifikasi",
    "Hanya untuk pendaftaran",
    "Hanya untuk keperluan bank",
)

/** Kartu ID: pilih jenis -> pindai depan/belakang -> salinan A4 ukuran asli + tanda air. */
@Composable
fun IdCardScreen(onBack: () -> Unit, onDone: (String) -> Unit) {
    val context = LocalContext.current
    val store = remember { DocStore.get(context) }
    val scope = rememberCoroutineScope()
    val scanner = rememberScanLauncher()

    var typeName by rememberSaveable { mutableStateOf(IdCopy.Type.KTP.name) }
    val type = IdCopy.Type.valueOf(typeName)
    var hd by rememberSaveable { mutableStateOf(true) }
    var images by remember { mutableStateOf<List<Bitmap>>(emptyList()) }
    var loading by remember { mutableStateOf(false) }
    var help by remember { mutableStateOf(false) }

    // hasil
    var wmOn by rememberSaveable { mutableStateOf(true) }
    var wmText by rememberSaveable { mutableStateOf(purposeSuggestions[0]) }
    var page by remember { mutableStateOf<Bitmap?>(null) }
    var preview by remember { mutableStateOf<Bitmap?>(null) }
    var saving by remember { mutableStateOf(false) }

    fun load(uris: List<android.net.Uri>) {
        scope.launch {
            loading = true
            images = withContext(Dispatchers.IO) {
                uris.mapNotNull { BitmapUtils.decodeUri(context, it, if (hd) 2400 else 1500) }
            }
            loading = false
            if (images.isEmpty()) Toast.makeText(context, "Gambar tidak terbaca", Toast.LENGTH_SHORT).show()
        }
    }

    val gallery = rememberLauncherForActivityResult(ActivityResultContracts.PickMultipleVisualMedia(2)) { uris ->
        if (uris.isNotEmpty()) load(uris)
    }

    fun startScan() {
        val n = if (type.fixed) type.sides else 2
        scanner.launch(n) { uris -> load(uris) }
    }

    LaunchedEffect(images, typeName, wmOn, wmText) {
        if (images.isEmpty()) return@LaunchedEffect
        delay(250)
        val p = withContext(Dispatchers.Default) { IdCopy.compose(images, type, if (wmOn) wmText else null) }
        page = p
        preview = withContext(Dispatchers.Default) { IdCopy.preview(p) }
    }

    BackHandler(enabled = images.isNotEmpty()) { images = emptyList(); page = null; preview = null }

    if (images.isEmpty()) {
        // ===================== LAYAR PEMBUKA =====================
        Column(Modifier.fillMaxSize().background(CamBg).statusBarsPadding().navigationBarsPadding()) {
            Row(Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = onBack) { Icon(Icons.Filled.Close, "Tutup", tint = Color.White, modifier = Modifier.size(30.dp)) }
                Spacer(Modifier.weight(1f))
                Box(
                    Modifier.clip(RoundedCornerShape(6.dp)).background(if (hd) Color.White else Color.Transparent)
                        .border(2.dp, Color.White, RoundedCornerShape(6.dp)).clickable { hd = !hd }
                        .padding(horizontal = 7.dp, vertical = 2.dp)
                ) { Text("HD", color = if (hd) Color.Black else Color.White, fontWeight = FontWeight.Black, fontSize = 15.sp) }
                Spacer(Modifier.width(10.dp))
                IconButton(onClick = { help = true }) { Icon(Icons.Filled.HelpOutline, "Bantuan", tint = Color.White) }
            }
            Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
                if (loading) CircularProgressIndicator(color = Brand)
                else SampleA4(type, Modifier.fillMaxWidth(0.5f).widthIn(max = 300.dp).aspectRatio(0.7f))
            }
            Text(
                "Buat dan bagikan salinan ID untuk berbagai kebutuhan, termasuk perbankan, administrasi, dan lainnya.",
                color = Color.White, fontSize = 16.sp, modifier = Modifier.padding(horizontal = 20.dp)
            )
            Text(
                "Pelajari lebih lanjut >", color = Brand, fontSize = 16.sp, textDecoration = TextDecoration.Underline,
                modifier = Modifier.padding(horizontal = 20.dp).clickable { help = true }
            )
            Spacer(Modifier.height(14.dp))
            Row(
                Modifier.horizontalScroll(rememberScrollState()).padding(horizontal = 16.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                IdCopy.Type.entries.forEach { t ->
                    val sel = t == type
                    Box(
                        Modifier.size(width = 92.dp, height = 60.dp).clip(RoundedCornerShape(10.dp))
                            .background(if (sel) Color.White else ChipBg).clickable { typeName = t.name },
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            t.label, color = if (sel) Color.Black else Color.White, fontSize = 16.sp,
                            lineHeight = 18.sp, textAlign = androidx.compose.ui.text.style.TextAlign.Center
                        )
                    }
                }
            }
            Text(
                type.hint + if (type.fixed) "  Dicetak ukuran asli ${fmtMm(type.wMm)} × ${fmtMm(type.hMm)} mm." else "",
                color = TextSub, fontSize = 13.sp, modifier = Modifier.padding(horizontal = 20.dp, vertical = 10.dp)
            )
            Button(
                onClick = { startScan() },
                colors = ButtonDefaults.buttonColors(containerColor = Brand),
                shape = RoundedCornerShape(30.dp),
                modifier = Modifier.fillMaxWidth().padding(horizontal = 40.dp).height(58.dp)
            ) { Text("Buat sekarang", fontSize = 22.sp) }
            Row(
                Modifier.fillMaxWidth().clickable {
                    gallery.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                }.padding(14.dp),
                horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(Icons.Filled.PhotoLibrary, null, tint = TextSub, modifier = Modifier.size(20.dp))
                Spacer(Modifier.width(6.dp))
                Text("Pilih foto dari Galeri", color = TextSub, fontSize = 15.sp)
            }
        }
    } else {
        // ===================== HASIL =====================
        Column(Modifier.fillMaxSize().background(Bg)) {
            Row(
                Modifier.fillMaxWidth().background(Header).statusBarsPadding().padding(horizontal = 4.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(onClick = { images = emptyList(); page = null; preview = null }) {
                    Icon(Icons.AutoMirrored.Filled.ArrowBack, "Kembali", tint = TextMain)
                }
                Text("Salinan ${type.label}", color = TextMain, fontSize = 20.sp, modifier = Modifier.weight(1f))
                IconButton(onClick = { startScan() }) { Icon(Icons.Filled.Refresh, "Ulangi", tint = TextMain) }
            }
            Box(Modifier.weight(1f).fillMaxWidth().padding(16.dp), contentAlignment = Alignment.Center) {
                val p = preview
                if (p != null) {
                    Image(
                        p.asImageBitmap(), "Pratinjau A4", contentScale = ContentScale.Fit,
                        modifier = Modifier.fillMaxSize()
                    )
                } else CircularProgressIndicator(color = Brand)
            }
            Column(
                Modifier.fillMaxWidth().background(Header).navigationBarsPadding().padding(16.dp)
                    .verticalScroll(rememberScrollState())
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text("Tanda air", color = TextMain, fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
                        Text("Mencegah salinan dipakai untuk keperluan lain", color = TextSub, fontSize = 12.sp)
                    }
                    Switch(
                        checked = wmOn, onCheckedChange = { wmOn = it },
                        colors = SwitchDefaults.colors(checkedTrackColor = Brand)
                    )
                }
                if (wmOn) {
                    OutlinedTextField(
                        value = wmText, onValueChange = { wmText = it.take(60) }, singleLine = true,
                        modifier = Modifier.fillMaxWidth().padding(top = 6.dp),
                        colors = OutlinedTextFieldDefaults.colors(focusedBorderColor = Brand)
                    )
                    Row(
                        Modifier.horizontalScroll(rememberScrollState()).padding(top = 8.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        purposeSuggestions.forEach { s ->
                            Text(
                                s.removePrefix("Hanya untuk "), color = if (s == wmText) Color.White else TextMain, fontSize = 13.sp,
                                modifier = Modifier.clip(RoundedCornerShape(16.dp))
                                    .background(if (s == wmText) Brand else CardBg)
                                    .clickable { wmText = s }.padding(horizontal = 12.dp, vertical = 6.dp)
                            )
                        }
                    }
                }
                Spacer(Modifier.height(14.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    OutlinedButton(onClick = { startScan() }, modifier = Modifier.weight(1f).height(50.dp)) {
                        Text("Ulangi", color = TextMain, fontSize = 16.sp)
                    }
                    Button(
                        onClick = {
                            val pg = page ?: return@Button
                            saving = true
                            scope.launch {
                                val d = store.createFromBitmaps(listOf(pg), store.defaultName("Salinan ${type.label}"), "id")
                                saving = false
                                d?.let { onDone(it.id) }
                            }
                        },
                        enabled = page != null && !saving,
                        colors = ButtonDefaults.buttonColors(containerColor = Brand),
                        modifier = Modifier.weight(1f).height(50.dp)
                    ) { Text(if (saving) "Menyimpan…" else "Simpan", fontSize = 16.sp) }
                }
            }
        }
    }

    if (help) {
        AlertDialog(
            onDismissRequest = { help = false },
            containerColor = CardBg,
            title = { Text("Tips salinan ID") },
            text = {
                Text(
                    "1. Pilih jenis kartu, lalu tekan Buat sekarang.\n" +
                        "2. Letakkan kartu di permukaan gelap & rata. Tepi kartu dideteksi dan dipotong otomatis.\n" +
                        "3. Untuk kartu 2 sisi, foto sisi depan lalu sisi belakang.\n" +
                        "4. Kartu dicetak sesuai ukuran asli di kertas A4, jadi bisa langsung diprint seperti fotokopi.\n" +
                        "5. Tulis tujuan pada tanda air (mis. \"Hanya untuk pengajuan pinjaman\") agar salinan tidak disalahgunakan.\n\n" +
                        "Semua diproses di HP, tidak diunggah ke mana pun."
                )
            },
            confirmButton = { TextButton(onClick = { help = false }) { Text("Mengerti", color = Brand) } },
        )
    }
}

private fun fmtMm(v: Float) = if (v == v.toInt().toFloat()) "${v.toInt()}" else String.format(java.util.Locale.US, "%.1f", v)

/** Ilustrasi "Contoh kertas A4": ponsel memotret kartu + halaman A4 berisi kartu & tanda air. */
@Composable
private fun SampleA4(type: IdCopy.Type, modifier: Modifier) {
    Box(modifier.clip(RoundedCornerShape(4.dp)).background(Color.White)) {
        Canvas(Modifier.fillMaxSize()) {
            val w = size.width
            val h = size.height
            // ponsel
            val phW = w * 0.24f
            val phH = phW * 2.1f
            val phX = w * 0.1f
            val phY = h * 0.32f
            drawRoundRect(Color(0xFF111111), Offset(phX, phY), Size(phW, phH), CornerRadius(phW * 0.14f))
            drawRect(Color(0xFFD9CDBB), Offset(phX + phW * 0.06f, phY + phH * 0.07f), Size(phW * 0.88f, phH * 0.68f))
            drawCard(Offset(phX + phW * 0.18f, phY + phH * 0.3f), phW * 0.64f, type, 0)
            drawCircle(Color.White, phW * 0.07f, Offset(phX + phW / 2, phY + phH * 0.87f), style = Stroke(phW * 0.025f))

            // halaman A4
            val pgW = w * 0.5f
            val pgH = pgW * 1.414f
            val pgX = w * 0.42f
            val pgY = h * 0.22f
            drawRect(Color(0x14000000), Offset(pgX + 4f, pgY + 4f), Size(pgW, pgH))
            drawRect(Color.White, Offset(pgX, pgY), Size(pgW, pgH))
            val n = if (type.fixed) type.sides else 1
            val cw = if (type.fixed) pgW * (type.wMm / 210f) else pgW * 0.8f
            val ch = if (type.fixed) cw * type.hMm / type.wMm else pgH * 0.75f
            val gap = pgH * 0.05f
            var cy = pgY + (if (type.fixed) pgH * 0.36f else pgH / 2f) - (ch * n + gap * (n - 1)) / 2f
            repeat(n) { i ->
                if (type.fixed) drawCard(Offset(pgX + (pgW - cw) / 2, cy), cw, type, i)
                else drawDocument(Offset(pgX + (pgW - cw) / 2, cy), cw, ch)
                cy += ch + gap
            }
            // tanda air miring
            drawIntoCanvas { cv ->
                val p = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply {
                    color = android.graphics.Color.argb(70, 120, 120, 120); textSize = pgW * 0.065f
                }
                cv.nativeCanvas.save()
                cv.nativeCanvas.clipRect(pgX, pgY, pgX + pgW, pgY + pgH)
                cv.nativeCanvas.rotate(-35f, pgX + pgW / 2, pgY + pgH / 2)
                var yy = pgY - pgH * 0.3f
                var row = 0
                while (yy < pgY + pgH * 1.3f) {
                    var xx = pgX - pgW * 0.6f + (row % 2) * pgW * 0.25f
                    while (xx < pgX + pgW * 1.4f) {
                        cv.nativeCanvas.drawText("Hanya untuk …", xx, yy, p)
                        xx += pgW * 0.55f
                    }
                    yy += pgH * 0.11f
                    row++
                }
                cv.nativeCanvas.restore()
            }
        }
        Text(
            "Contoh kertas A4", color = Color.White, fontSize = 13.sp,
            modifier = Modifier.padding(6.dp).clip(RoundedCornerShape(8.dp)).background(Color(0xFF9E9E9E))
                .padding(horizontal = 8.dp, vertical = 1.dp)
        )
    }
}

/** Kartu generik (bukan kartu asli): latar biru muda, kotak foto, dan garis teks. */
private fun DrawScope.drawCard(topLeft: Offset, w: Float, type: IdCopy.Type, side: Int) {
    val h = w * type.hMm / type.wMm
    val base = when (type) {
        IdCopy.Type.SIM -> Color(0xFFF3E3A6)
        IdCopy.Type.BANK -> Color(0xFF3D5A80)
        IdCopy.Type.PASSPORT -> Color(0xFFE9E1D0)
        else -> Color(0xFFA8D4EE)
    }
    drawRoundRect(base, topLeft, Size(w, h), CornerRadius(w * 0.05f))
    val line = if (type == IdCopy.Type.BANK) Color(0xCCFFFFFF) else Color(0x99354A5F)
    if (side == 0) {
        // foto
        drawRect(Color(0xFF7A8C9C), Offset(topLeft.x + w * 0.7f, topLeft.y + h * 0.25f), Size(w * 0.22f, h * 0.55f))
        for (k in 0 until 5) {
            drawRect(line, Offset(topLeft.x + w * 0.07f, topLeft.y + h * (0.22f + k * 0.13f)), Size(w * (0.55f - k * 0.05f), h * 0.05f))
        }
    } else {
        // sisi belakang: pola peta / strip
        drawRect(line, Offset(topLeft.x, topLeft.y + h * 0.15f), Size(w, h * 0.14f))
        drawOval(Color(0x553C8D5A), Offset(topLeft.x + w * 0.15f, topLeft.y + h * 0.4f), Size(w * 0.7f, h * 0.4f))
    }
}

private fun DrawScope.drawDocument(topLeft: Offset, w: Float, h: Float) {
    drawRect(Color(0xFFF4F4F4), topLeft, Size(w, h))
    drawRect(Color(0xFFBDBDBD), topLeft, Size(w, h), style = Stroke(1.5f))
    drawRect(Color(0xFF9E9E9E), Offset(topLeft.x + w * 0.2f, topLeft.y + h * 0.08f), Size(w * 0.6f, h * 0.05f))
    for (k in 0 until 9) {
        drawRect(Color(0xFFCFCFCF), Offset(topLeft.x + w * 0.1f, topLeft.y + h * (0.2f + k * 0.07f)), Size(w * 0.8f, h * 0.025f))
    }
}
