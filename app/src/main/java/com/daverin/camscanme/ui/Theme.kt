package com.daverin.camscanme.ui

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

val Brand = Color(0xFF0FA88C)
val BrandDark = Color(0xFF0B8A73)
val BrandLight = Color(0xFFE3F6F2)
val Accent = Color(0xFFFFB300)
val Bg = Color(0xFFF5F7F8)

private val scheme = lightColorScheme(
    primary = Brand,
    onPrimary = Color.White,
    primaryContainer = BrandLight,
    onPrimaryContainer = BrandDark,
    secondary = BrandDark,
    onSecondary = Color.White,
    tertiary = Accent,
    background = Bg,
    surface = Color.White,
    surfaceVariant = Color(0xFFEFF2F3),
    onSurface = Color(0xFF1F2A30),
    onSurfaceVariant = Color(0xFF5F6B72),
)

@Composable
fun CamScanTheme(content: @Composable () -> Unit) {
    MaterialTheme(colorScheme = scheme, content = content)
}
