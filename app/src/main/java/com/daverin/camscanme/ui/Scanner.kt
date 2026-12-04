package com.daverin.camscanme.ui

import android.app.Activity
import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.IntentSenderRequest
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import com.google.mlkit.vision.documentscanner.GmsDocumentScannerOptions
import com.google.mlkit.vision.documentscanner.GmsDocumentScanning
import com.google.mlkit.vision.documentscanner.GmsDocumentScanningResult

/**
 * Kamera pemindai: deteksi tepi dokumen otomatis, koreksi perspektif, potong, putar,
 * hapus noda, dan multi-halaman (batch). Mengembalikan daftar Uri gambar halaman.
 */
class ScanLauncher(val launch: (pageLimit: Int, onResult: (List<Uri>) -> Unit) -> Unit)

@Composable
fun rememberScanLauncher(): ScanLauncher {
    val context = LocalContext.current
    var pending by remember { mutableStateOf<((List<Uri>) -> Unit)?>(null) }
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.StartIntentSenderForResult()) { res ->
        val cb = pending
        pending = null
        if (res.resultCode == Activity.RESULT_OK) {
            val result = GmsDocumentScanningResult.fromActivityResultIntent(res.data)
            val uris = result?.pages?.map { it.imageUri } ?: emptyList()
            if (uris.isNotEmpty()) cb?.invoke(uris)
        }
    }
    return remember {
        ScanLauncher { limit, onResult ->
            val activity = context as? Activity ?: return@ScanLauncher
            val options = GmsDocumentScannerOptions.Builder()
                .setGalleryImportAllowed(true)
                .setPageLimit(limit)
                .setResultFormats(GmsDocumentScannerOptions.RESULT_FORMAT_JPEG)
                .setScannerMode(GmsDocumentScannerOptions.SCANNER_MODE_FULL)
                .build()
            GmsDocumentScanning.getClient(options)
                .getStartScanIntent(activity)
                .addOnSuccessListener { sender ->
                    pending = onResult
                    launcher.launch(IntentSenderRequest.Builder(sender).build())
                }
                .addOnFailureListener {
                    Toast.makeText(
                        context,
                        "Pemindai belum siap (butuh Google Play Services). ${it.message ?: ""}",
                        Toast.LENGTH_LONG
                    ).show()
                }
        }
    }
}

/** Pilih banyak gambar dari galeri (tanpa pemindai). */
@Composable
fun rememberGalleryPicker(onResult: (List<Uri>) -> Unit): () -> Unit {
    val cb by rememberUpdatedState(onResult)
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.PickMultipleVisualMedia(50)) { uris ->
        if (uris.isNotEmpty()) cb(uris)
    }
    return remember {
        { launcher.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) }
    }
}

/** Pilih file PDF yang sudah ada dari penyimpanan / Google Drive / WhatsApp, dll. */
@Composable
fun rememberPdfPicker(onResult: (Uri) -> Unit): () -> Unit {
    val cb by rememberUpdatedState(onResult)
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) cb(uri)
    }
    return remember { { launcher.launch(arrayOf("application/pdf")) } }
}
