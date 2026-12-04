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
import com.daverin.camscanme.ui.CameraScreen
import com.daverin.camscanme.ui.CollageScreen
import com.daverin.camscanme.ui.PageEditScreen
import com.daverin.camscanme.ui.CountScreen
import com.daverin.camscanme.ui.DocumentScreen
import com.daverin.camscanme.ui.EditorScreen
import com.daverin.camscanme.ui.IdCardScreen
import com.daverin.camscanme.ui.MainShell
import com.daverin.camscanme.ui.Nav
import com.daverin.camscanme.ui.OcrScreen
import com.daverin.camscanme.ui.PdfToolsScreen
import com.daverin.camscanme.ui.ReorderScreen
import kotlinx.coroutines.launch

sealed class Screen {
    data class Main(val tab: Int = 0) : Screen()
    data class Doc(val id: String, val select: Boolean = false) : Screen()
    data class Edit(val id: String, val index: Int, val tool: String? = null) : Screen()
    data class Ocr(val id: String, val indices: List<Int>?, val mode: String = "text") : Screen()
    data object PdfTools : Screen()
    data class Reorder(val id: String) : Screen()
    data class Count(val path: String) : Screen()
    data object IdCard : Screen()
    data class Camera(val mode: String) : Screen()
    data class PageEdit(val id: String, val index: Int) : Screen()
    data class Collage(val id: String) : Screen()
}

class MainActivity : ComponentActivity() {

    private val stack = mutableStateListOf<Screen>(Screen.Main(0))
    private val busy = mutableStateOf(false)

    fun push(s: Screen) { stack.add(s) }
    fun pop() { if (stack.size > 1) stack.removeAt(stack.lastIndex) }
    fun replaceTop(s: Screen) { stack[stack.lastIndex] = s }

    private val nav = object : Nav {
        override fun openDoc(id: String, select: Boolean) = push(Screen.Doc(id, select))
        override fun openEdit(id: String, index: Int, tool: String?) = push(Screen.Edit(id, index, tool))
        override fun openOcr(id: String, mode: String) = push(Screen.Ocr(id, null, mode))
        override fun openPdfTools() = push(Screen.PdfTools)
        override fun openReorder(id: String) = push(Screen.Reorder(id))
        override fun openCount(path: String) = push(Screen.Count(path))
        override fun openIdCard() = push(Screen.IdCard)
        override fun openCamera(mode: String) = push(Screen.Camera(mode))
        override fun openCollage(id: String) = push(Screen.Collage(id))
        override fun openTab(tab: Int) {
            stack.clear()
            stack.add(Screen.Main(tab))
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        com.daverin.camscanme.data.SearchIndex.start(this)
        handleShare(intent)
        setContent {
            CamScanTheme {
                val top = stack.last()
                BackHandler(enabled = stack.size > 1 || (top is Screen.Main && top.tab != 0)) {
                    if (stack.size > 1) pop() else replaceTop(Screen.Main(0))
                }
                when (val s = top) {
                    is Screen.Main -> MainShell(tab = s.tab, onTab = { replaceTop(Screen.Main(it)) }, nav = nav)
                    is Screen.Doc -> DocumentScreen(
                        docId = s.id,
                        onBack = { pop() },
                        openPage = { i -> push(Screen.PageEdit(s.id, i)) },
                        openOcr = { idx -> push(Screen.Ocr(s.id, idx)) },
                        openDoc = { id -> replaceTop(Screen.Doc(id)) },
                        nav = nav,
                        initialSelect = s.select,
                    )
                    is Screen.Edit -> EditorScreen(
                        docId = s.id,
                        index = s.index,
                        onBack = { pop() },
                        onIndexChange = { replaceTop(Screen.Edit(s.id, it)) },
                        openOcr = { push(Screen.Ocr(s.id, listOf(it))) },
                        startTool = s.tool,
                    )
                    is Screen.Ocr -> OcrScreen(docId = s.id, indices = s.indices, mode = s.mode, onBack = { pop() })
                    is Screen.PdfTools -> PdfToolsScreen(nav = nav, onBack = { pop() })
                    is Screen.Reorder -> ReorderScreen(docId = s.id, onBack = { pop() })
                    is Screen.PageEdit -> PageEditScreen(docId = s.id, startIndex = s.index, nav = nav, onBack = { pop() })
                    is Screen.Collage -> CollageScreen(docId = s.id, onBack = { pop() }, onDone = { id -> replaceTop(Screen.Doc(id)) })
                    is Screen.Camera -> CameraScreen(
                        initialMode = s.mode,
                        nav = nav,
                        onBack = { pop() },
                    )
                    is Screen.IdCard -> IdCardScreen(onBack = { pop() }, onDone = { id -> replaceTop(Screen.Doc(id)) })
                    is Screen.Count -> CountScreen(path = s.path, onBack = { pop() }, onSaved = { id -> replaceTop(Screen.Doc(id)) })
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
                stack.add(Screen.Main(0))
                stack.add(Screen.Doc(doc.id))
            }
        }
    }
}
