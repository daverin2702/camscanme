package com.daverin.camscanme

import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.lifecycle.lifecycleScope
import com.daverin.camscanme.data.DocStore
import com.daverin.camscanme.data.PdfPages
import android.widget.Toast
import com.daverin.camscanme.ui.CamScanTheme
import com.daverin.camscanme.ui.DocumentScreen
import com.daverin.camscanme.ui.EditorScreen
import com.daverin.camscanme.ui.HomeScreen
import com.daverin.camscanme.ui.OcrScreen
import kotlinx.coroutines.launch

sealed class Screen {
    data object Home : Screen()
    data class Doc(val id: String) : Screen()
    data class Edit(val id: String, val index: Int) : Screen()
    data class Ocr(val id: String, val indices: List<Int>?) : Screen()
}

class MainActivity : ComponentActivity() {

    private val stack = mutableStateListOf<Screen>(Screen.Home)
    private val busy = mutableStateOf(false)

    fun push(s: Screen) { stack.add(s) }
    fun pop() { if (stack.size > 1) stack.removeAt(stack.lastIndex) }
    fun replaceTop(s: Screen) { stack[stack.lastIndex] = s }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        handleShare(intent)
        setContent {
            CamScanTheme {
                BackHandler(enabled = stack.size > 1) { pop() }
                when (val s = stack.last()) {
                    is Screen.Home -> HomeScreen(
                        openDoc = { push(Screen.Doc(it)) },
                        openOcr = { id -> push(Screen.Ocr(id, null)) },
                    )
                    is Screen.Doc -> DocumentScreen(
                        docId = s.id,
                        onBack = { pop() },
                        openPage = { i -> push(Screen.Edit(s.id, i)) },
                        openOcr = { idx -> push(Screen.Ocr(s.id, idx)) },
                        openDoc = { id -> replaceTop(Screen.Doc(id)) },
                    )
                    is Screen.Edit -> EditorScreen(
                        docId = s.id,
                        index = s.index,
                        onBack = { pop() },
                        onIndexChange = { replaceTop(Screen.Edit(s.id, it)) },
                        openOcr = { push(Screen.Ocr(s.id, listOf(it))) },
                    )
                    is Screen.Ocr -> OcrScreen(docId = s.id, indices = s.indices, onBack = { pop() })
                }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        handleShare(intent)
    }

    /** Gambar/PDF yang dibagikan atau dibuka dari aplikasi lain (WhatsApp, Galeri, File, dll.). */
    private fun handleShare(intent: Intent?) {
        intent ?: return
        val action = intent.action
        val uris: List<Uri> = when (action) {
            Intent.ACTION_VIEW -> listOfNotNull(intent.data)
            Intent.ACTION_SEND -> listOfNotNull(
                if (Build.VERSION.SDK_INT >= 33) intent.getParcelableExtra(Intent.EXTRA_STREAM, Uri::class.java)
                else @Suppress("DEPRECATION") intent.getParcelableExtra<Uri>(Intent.EXTRA_STREAM)
            )
            Intent.ACTION_SEND_MULTIPLE ->
                (if (Build.VERSION.SDK_INT >= 33) intent.getParcelableArrayListExtra(Intent.EXTRA_STREAM, Uri::class.java)
                else @Suppress("DEPRECATION") intent.getParcelableArrayListExtra<Uri>(Intent.EXTRA_STREAM)) ?: emptyList()
            else -> emptyList()
        }
        if (uris.isEmpty()) return
        val isPdf = intent.type == "application/pdf" ||
            contentResolver.getType(uris[0]) == "application/pdf"
        intent.action = null
        busy.value = true
        lifecycleScope.launch {
            val store = DocStore.get(this@MainActivity)
            val doc = try {
                if (isPdf) store.createFromPdf(uris[0], PdfPages.displayName(this@MainActivity, uris[0]))
                else store.createFromUris(uris)
            } catch (e: Exception) {
                Toast.makeText(this@MainActivity, e.message ?: "File tidak bisa dibuka", Toast.LENGTH_LONG).show()
                null
            }
            busy.value = false
            if (doc != null) {
                stack.clear()
                stack.add(Screen.Home)
                stack.add(Screen.Doc(doc.id))
            }
        }
    }
}
