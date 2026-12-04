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
    @get:Rule(order = 0)
    val perms: androidx.test.rule.GrantPermissionRule = androidx.test.rule.GrantPermissionRule.grant(
        android.Manifest.permission.CAMERA,
        android.Manifest.permission.ACCESS_FINE_LOCATION,
        android.Manifest.permission.ACCESS_COARSE_LOCATION,
    )

    @get:Rule(order = 1)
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
        rule.onNodeWithText("Halaman").performClick(); idle()
        rule.onNodeWithText("Gabungkan", substring = true).performClick(); idle()
        rule.onNodeWithText("Gabungkan Beberapa Gambar").assertExists()
    }

    @Test
    fun urutkanUlang() {
        makeDoc("UJIURUT")
        idle()
        rule.onAllNodesWithText("UJIURUT").onFirst().performClick(); idle()
        rule.onNodeWithText("Edit").performClick(); idle()
        rule.onNodeWithText("Halaman").performClick(); idle()
        rule.onNodeWithText("Urutkan Ulang", substring = true).performClick(); idle()
        rule.onNodeWithText("Pilih Semua").assertExists()
    }

    @Test
    fun editPdf() {
        makePdfDoc("UJIPDF")
        idle()
        rule.onAllNodesWithText("UJIPDF").onFirst().performClick(); idle()
        rule.onNodeWithText("Edit").performClick(); idle()
        rule.onNodeWithText("Tandai").performClick(); idle()
        rule.onNodeWithText("Kuas").performClick(); idle()
        rule.onNodeWithText("Pena").assertExists()
    }

    /** Alat PDF -> pilih dokumen -> alat terbuka. */
    private fun alatPdfTool(label: String, doc: String, expect: String) {
        rule.onNodeWithText("Alat PDF").performClick(); idle()
        rule.onNodeWithText(label).performClick(); idle()
        rule.onNodeWithText("Pilih PDF dari perangkat").assertExists()
        rule.onAllNodesWithText(doc).onFirst().performClick(); idle()
        rule.onAllNodesWithText(expect, substring = true).onFirst().assertExists()
    }

    @Test fun pdfTandaTangan() { makePdfDoc("PDFA"); idle(); alatPdfTool("Tanda tangani", "PDFA", "tanda tangan") }
    @Test fun pdfTandaAir() { makePdfDoc("PDFB"); idle(); alatPdfTool("Tambah Tanda Air", "PDFB", "Teks tanda air") }
    @Test fun pdfUrutkan() { makePdfDoc("PDFC"); idle(); alatPdfTool("Urutkan Ulang Halaman", "PDFC", "Pilih Semua") }
    @Test fun pdfKompres() { makePdfDoc("PDFD"); idle(); alatPdfTool("Kompres PDF", "PDFD", "Kualitas") }
    @Test fun pdfProteksi() { makePdfDoc("PDFE"); idle(); alatPdfTool("Proteksi PDF", "PDFE", "Kata sandi") }
    @Test fun pdfPisah() { makePdfDoc("PDFF"); idle(); alatPdfTool("Pisah Halaman PDF", "PDFF", "dipilih") }

    @Test
    fun pdfGabung() {
        makePdfDoc("PDFG1"); makePdfDoc("PDFG2"); idle()
        rule.onNodeWithText("Alat PDF").performClick(); idle()
        rule.onNodeWithText("Gabungkan File").performClick(); idle()
        rule.onAllNodesWithText("PDFG1").onFirst().performClick()
        rule.onAllNodesWithText("PDFG2").onFirst().performClick(); idle()
        rule.onNodeWithText("Gabungkan (2)").performClick(); idle()
        rule.onNodeWithText("Gabungkan").assertExists()
    }

    @Test
    fun stempelLokasiOpenStreetMap() {
        val addr = runBlocking { com.daverin.camscanme.util.GeoStamp.reverse(-6.2349, 106.9896) }
        android.util.Log.i("OSMTEST", "alamat=$addr")
        org.junit.Assert.assertNotNull("Alamat OSM kosong", addr)
        org.junit.Assert.assertTrue("Alamat: $addr", addr!!.contains("Bekasi", ignoreCase = true) || addr.contains("Jawa Barat"))
        val bmp = Bitmap.createBitmap(1200, 1600, Bitmap.Config.ARGB_8888)
        val out = com.daverin.camscanme.util.ImageFilters.stampInfo(
            bmp, listOf("Jumat, 04 Desember 2026", "21:50:00 WIB"),
            listOf(addr, com.daverin.camscanme.util.GeoStamp.coordText(-6.2349, 106.9896), "Alamat: © OpenStreetMap")
        )
        org.junit.Assert.assertEquals(1200, out.width)
        // simpan contoh hasil ke laporan uji (dibuka lewat artefak)
        java.io.File(ctx.getExternalFilesDir(null), "contoh_stempel.jpg").outputStream().use {
            out.compress(Bitmap.CompressFormat.JPEG, 85, it)
        }
    }

    @Test
    fun penerjemahGratis() {
        val T = com.daverin.camscanme.util.Translate
        val det = runBlocking { T.detect("Good morning, where is the train station?") }
        android.util.Log.i("TRTEST", "deteksi=$det")
        val mm = runCatching { runBlocking { T.myMemory("Good morning, where is the train station?", "en", "id") } }
        android.util.Log.i("TRTEST", "mymemory=${mm.getOrNull()} err=${mm.exceptionOrNull()?.message}")
        val r = runBlocking { T.translate("Good morning, where is the train station?", "en", "id") }
        android.util.Log.i("TRTEST", "utama=${r.text} mesin=${r.engine}")
        org.junit.Assert.assertTrue("hasil: ${r.text}", r.text.contains("pagi", true) || r.text.contains("stasiun", true))
        val live = runBlocking { T.translateLive("Exit", "en", "id") }
        android.util.Log.i("TRTEST", "live=$live")
    }

    @Test
    fun kameraTerjemahanTerbuka() {
        rule.onNodeWithText("Alat").performClick(); idle()
        rule.onNodeWithText("Penerjemahan foto").performClick(); idle()
        rule.onAllNodesWithText("Terjemahan").onFirst().assertExists()
        Thread.sleep(3000); idle()
        rule.onAllNodesWithText("Indonesia").onFirst().assertExists()
    }
}
