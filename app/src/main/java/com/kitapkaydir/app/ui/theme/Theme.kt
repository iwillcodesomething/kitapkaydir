package com.kitapkaydir.app.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

// Sakin, kâğıt tonlu bir palet: kitap kapakları öne çıksın, arayüz geri planda kalsın.
private val Ink = Color(0xFF1F4E5F)
private val InkDeep = Color(0xFF163A47)
// V4: kontrast WCAG AA (≥ 4.5:1) için koyulaştırıldı (eski C8664A, 6B6F73, 3C8D5A).
private val Terracotta = Color(0xFFA84F37)
private val Paper = Color(0xFFFBF6EE)
private val PaperDim = Color(0xFFF2EBDF)
private val Charcoal = Color(0xFF22262A)
private val Muted = Color(0xFF5A5E62)

internal val LightColors = lightColorScheme(
    primary = Ink,
    onPrimary = Color.White,
    primaryContainer = Color(0xFFD5E6EC),
    onPrimaryContainer = InkDeep,
    secondary = Terracotta,
    onSecondary = Color.White,
    secondaryContainer = Color(0xFFF6DDD3),
    onSecondaryContainer = Color(0xFF5A2618),
    tertiary = Color(0xFF2E7448),
    onTertiary = Color.White,
    tertiaryContainer = Color(0xFFD6EDDC),
    onTertiaryContainer = Color(0xFF173D25),
    background = Paper,
    onBackground = Charcoal,
    surface = Paper,
    onSurface = Charcoal,
    surfaceVariant = PaperDim,
    onSurfaceVariant = Muted,
    surfaceContainerLowest = Color.White,
    surfaceContainerLow = Color(0xFFF7F1E7),
    surfaceContainer = Color(0xFFF2EBDF),
    surfaceContainerHigh = Color(0xFFECE4D6),
    surfaceContainerHighest = Color(0xFFE6DDCD),
    outline = Color(0xFFCFC6B8),
    outlineVariant = Color(0xFFE3DACB),
)

internal val DarkColors = darkColorScheme(
    primary = Color(0xFF9BCBDA),
    onPrimary = Color(0xFF0B2A35),
    primaryContainer = Color(0xFF214B5A),
    onPrimaryContainer = Color(0xFFD5E6EC),
    secondary = Color(0xFFF0A58C),
    onSecondary = Color(0xFF4A1D10),
    secondaryContainer = Color(0xFF6B3324),
    onSecondaryContainer = Color(0xFFF6DDD3),
    tertiary = Color(0xFF8FD3A5),
    onTertiary = Color(0xFF0E3A20),
    tertiaryContainer = Color(0xFF235B37),
    onTertiaryContainer = Color(0xFFD6EDDC),
    background = Color(0xFF15191C),
    onBackground = Color(0xFFE7E2D9),
    surface = Color(0xFF15191C),
    onSurface = Color(0xFFE7E2D9),
    surfaceVariant = Color(0xFF242A2E),
    onSurfaceVariant = Color(0xFFA9AEB2),
    surfaceContainerLowest = Color(0xFF101315),
    surfaceContainerLow = Color(0xFF1A1F22),
    surfaceContainer = Color(0xFF1F2427),
    surfaceContainerHigh = Color(0xFF262C30),
    surfaceContainerHighest = Color(0xFF2E3539),
    outline = Color(0xFF4A5256),
    outlineVariant = Color(0xFF353C40),
)

private val Serif = FontFamily.Serif
private val Sans = FontFamily.SansSerif

private val AppTypography = Typography(
    displaySmall = TextStyle(fontFamily = Serif, fontWeight = FontWeight.SemiBold, fontSize = 34.sp, lineHeight = 40.sp),
    headlineMedium = TextStyle(fontFamily = Serif, fontWeight = FontWeight.SemiBold, fontSize = 28.sp, lineHeight = 34.sp),
    headlineSmall = TextStyle(fontFamily = Serif, fontWeight = FontWeight.SemiBold, fontSize = 23.sp, lineHeight = 29.sp),
    titleLarge = TextStyle(fontFamily = Serif, fontWeight = FontWeight.SemiBold, fontSize = 20.sp, lineHeight = 26.sp),
    titleMedium = TextStyle(fontFamily = Sans, fontWeight = FontWeight.SemiBold, fontSize = 16.sp, lineHeight = 22.sp),
    titleSmall = TextStyle(fontFamily = Sans, fontWeight = FontWeight.Medium, fontSize = 14.sp, lineHeight = 20.sp),
    bodyLarge = TextStyle(fontFamily = Sans, fontSize = 16.sp, lineHeight = 24.sp),
    bodyMedium = TextStyle(fontFamily = Sans, fontSize = 14.sp, lineHeight = 20.sp),
    bodySmall = TextStyle(fontFamily = Sans, fontSize = 12.sp, lineHeight = 16.sp),
    labelLarge = TextStyle(fontFamily = Sans, fontWeight = FontWeight.SemiBold, fontSize = 14.sp, lineHeight = 20.sp),
    labelMedium = TextStyle(fontFamily = Sans, fontWeight = FontWeight.Medium, fontSize = 12.sp, lineHeight = 16.sp),
    labelSmall = TextStyle(fontFamily = Sans, fontWeight = FontWeight.Medium, fontSize = 11.sp, lineHeight = 14.sp, letterSpacing = 0.4.sp),
)

private val AppShapes = Shapes(
    extraSmall = RoundedCornerShape(6.dp),
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(24.dp),
    extraLarge = RoundedCornerShape(32.dp),
)

/** Kaydırma yönlerinin anlam renkleri. */
@Immutable
data class SwipeColors(
    val read: Color,
    val notRead: Color,
    val want: Color,
    val unsure: Color,
)

val LocalSwipeColors = staticCompositionLocalOf {
    // Simge renkleri; açık ve koyu zeminde ≥ 3:1 (WCAG metin dışı öğe). V4: gri ve hardal koyulaştı.
    SwipeColors(Color(0xFF3C8D5A), Color(0xFF80858A), Color(0xFF2F6FB0), Color(0xFF9A7826))
}

@Composable
fun KitapKaydirTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit,
) {
    MaterialTheme(
        colorScheme = if (darkTheme) DarkColors else LightColors,
        typography = AppTypography,
        shapes = AppShapes,
        content = content,
    )
}

/**
 * Okuma oturumu ekranının kendi koyu paleti: oturum her temada karanlık açılır (gece okuması, odak).
 * V4: renkler ekran dosyasından tema dosyasına taşındı (sabit renk taraması, KARARLAR #59).
 */
internal object OturumRenkleri {
    val zemin = Color(0xFF101416)
    val yazi = Color(0xFFE9E4DA)
    val soluk = Color(0xFF8C9296)
    val vurgu = Color(0xFF8FD3A5)
}
