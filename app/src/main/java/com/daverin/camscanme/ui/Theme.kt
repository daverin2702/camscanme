package com.daverin.camscanme.ui

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

// Palet gelap
val Brand = Color(0xFF2BB89A)        // hijau toska (aksen)
val BrandDark = Color(0xFF1E8C75)
val BrandLight = Color(0xFF1F4A42)   // latar terpilih
val Accent = Color(0xFFFFB300)
val Bg = Color(0xFF2B2C31)           // latar utama
val Header = Color(0xFF222327)       // header / bilah atas
val CardBg = Color(0xFF35363C)         // kartu / tombol
val Field = Color(0xFF1C1D20)        // kolom cari
val TextMain = Color(0xFFEDEEF0)
val TextSub = Color(0xFF9A9DA5)
val Divider = Color(0xFF3C3D43)

private val scheme = darkColorScheme(
    primary = Brand,
    onPrimary = Color.White,
    primaryContainer = BrandLight,
    onPrimaryContainer = Color.White,
    secondary = Brand,
    onSecondary = Color.White,
    tertiary = Accent,
    background = Bg,
    onBackground = TextMain,
    surface = Bg,
    onSurface = TextMain,
    surfaceVariant = CardBg,
    onSurfaceVariant = TextSub,
    surfaceContainer = CardBg,
    surfaceContainerHigh = CardBg,
    surfaceContainerHighest = CardBg,
    surfaceContainerLow = Header,
    outline = Divider,
    outlineVariant = Divider,
)

@Composable
fun CamScanTheme(content: @Composable () -> Unit) {
    MaterialTheme(colorScheme = scheme, content = content)
}
