package com.daverin.camscanme

import android.graphics.Bitmap
import android.graphics.Color
import android.graphics.Paint
import android.graphics.pdf.PdfDocument
import android.net.Uri
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.daverin.camscanme.data.DocStore
import kotlinx.coroutines.runBlocking
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File

/** Membuka setiap layar utama untuk memastikan tidak ada yang crash. */
@RunWith(AndroidJUnit4::class)
class ScreensTest {
    @get:Rule
    val rule = createAndroidComposeRule<MainActivity>()

    private val ctx get() = InstrumentationRegistry.getInstrumentation().targetContext

    private fun makeDoc(name: String): String = runBlocking {
        val bmp = Bitmap.createBitmap(800, 1100, Bitmap.Config.ARGB_8888).apply { eraseColor(Color.WHITE) }
        DocStore.get(ctx).createFromBitmaps(listOf(bmp, bmp, bmp), name)!!.id
    }

    private fun makePdfDoc(name: String): String = runBlocking {
        val f = File(ctx.cacheDir, "uji.pdf")
        val pdf = PdfDocument()
        repeat(2) { i ->
            val page = pdf.startPage(PdfDocument.PageInfo.Builder(595, 842, i + 1).create())
            page.canvas.drawText("Halaman uji ${i + 1}", 100f, 100f, Paint().apply { textSize = 24f })
            pdf.finishPage(page)
        }
        f.outputStream().use { pdf.writeTo(it) }
        pdf.close()
        DocStore.get(ctx).createFromPdf(Uri.fromFile(f), name)!!.id
    }

    private fun idle() { rule.waitForIdle(); Thread.sleep(800); rule.waitForIdle() }

    @Test
    fun kartuId() {
        rule.onNodeWithText("Kartu ID").performClick(); idle()
        rule.onNodeWithText("Buat sekarang").assertExists()
        rule.onNodeWithText("SIM").performClick(); idle()
        rule.onNodeWithText("Paspor").performClick(); idle()
    }

    @Test
    fun alatPdf() {
        rule.onNodeWithText("Alat PDF").performClick(); idle()
        rule.onNodeWithText("Proteksi PDF").assertExists()
    }

    @Test
    fun tabs() {
        rule.onNodeWithText("File").performClick(); idle()
        rule.onNodeWithText("Alat").performClick(); idle()
        rule.onNodeWithText("Saya").performClick(); idle()
        rule.onNodeWithText("Beranda").performClick(); idle()
    }

    @Test
    fun dokumenDanEdit() {
        makeDoc("UJIDOK")
        idle()
        rule.onAllNodesWithText("UJIDOK").onFirst().performClick(); idle()
        rule.onNodeWithText("Edit").performClick(); idle()
        rule.onNodeWithText("Gambar").assertExists()
        rule.onNodeWithText("Gabungkan", substring = true).performClick(); idle()
        rule.onNodeWithText("Gabungkan Beberapa Gambar").assertExists()
    }

    @Test
    fun urutkanUlang() {
        makeDoc("UJIURUT")
        idle()
        rule.onAllNodesWithText("UJIURUT").onFirst().performClick(); idle()
        rule.onNodeWithText("Edit").performClick(); idle()
        rule.onNodeWithText("Urutkan Ulang", substring = true).performClick(); idle()
        rule.onNodeWithText("Pilih Semua").assertExists()
    }

    @Test
    fun editPdf() {
        makePdfDoc("UJIPDF")
        idle()
        rule.onAllNodesWithText("UJIPDF").onFirst().performClick(); idle()
        rule.onNodeWithText("Edit").performClick(); idle()
        rule.onNodeWithText("Kuas").performClick(); idle()
    }
}
