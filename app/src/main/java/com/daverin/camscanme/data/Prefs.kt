package com.daverin.camscanme.data

import android.content.Context
import com.daverin.camscanme.util.PdfOptions
import com.daverin.camscanme.util.PdfPageSize
import com.daverin.camscanme.util.PdfQuality

/** Pengaturan sederhana (menu Saya). */
object Prefs {
    private fun sp(c: Context) = c.getSharedPreferences("settings", Context.MODE_PRIVATE)

    fun pdfDefaults(c: Context): PdfOptions {
        val s = sp(c)
        return PdfOptions(
            size = runCatching { PdfPageSize.valueOf(s.getString("pdf_size", "A4")!!) }.getOrDefault(PdfPageSize.A4),
            quality = runCatching { PdfQuality.valueOf(s.getString("pdf_quality", "NORMAL")!!) }.getOrDefault(PdfQuality.NORMAL),
            margin = s.getBoolean("pdf_margin", true),
            pageNumbers = s.getBoolean("pdf_numbers", false),
        )
    }

    fun savePdfDefaults(c: Context, o: PdfOptions) {
        sp(c).edit()
            .putString("pdf_size", o.size.name)
            .putString("pdf_quality", o.quality.name)
            .putBoolean("pdf_margin", o.margin)
            .putBoolean("pdf_numbers", o.pageNumbers)
            .apply()
    }

    fun namePrefix(c: Context): String = sp(c).getString("name_prefix", "CamScanMe") ?: "CamScanMe"
    fun setNamePrefix(c: Context, v: String) = sp(c).edit().putString("name_prefix", v.ifBlank { "CamScanMe" }).apply()
}
