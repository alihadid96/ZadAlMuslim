package com.zad.muslim.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.zad.muslim.R

val Green900 = Color(0xFF0E3B2E)
val Green700 = Color(0xFF1F5A45)
val Green500 = Color(0xFF2E7D5B)
val Gold = Color(0xFFC9A24B)
val GoldSoft = Color(0xFFE9D9AE)
val Ivory = Color(0xFFFBF7EE)
val IvoryDeep = Color(0xFFF3ECDD)
val Ink = Color(0xFF1C2520)

val Cairo = FontFamily(
    Font(R.font.cairo_regular, FontWeight.Normal),
    Font(R.font.cairo_semibold, FontWeight.SemiBold),
    Font(R.font.cairo_bold, FontWeight.Bold),
)
val Naskh = FontFamily(Font(R.font.naskh_regular, FontWeight.Normal), Font(R.font.naskh_bold, FontWeight.Bold))
/** خط مصحف المدينة الرسمي من مجمع الملك فهد (Uthmanic Hafs v18): يرسم النص وأرقام الآيات كما في المصحف المطبوع. */
val QuranFont = FontFamily(Font(R.font.hafs, FontWeight.Normal))

private val LightColors = lightColorScheme(
    primary = Green900, onPrimary = Ivory, primaryContainer = Color(0xFFDCEBE2), onPrimaryContainer = Green900,
    secondary = Gold, onSecondary = Green900, secondaryContainer = GoldSoft, onSecondaryContainer = Color(0xFF3D2F0B),
    tertiary = Green500,
    background = Ivory, onBackground = Ink, surface = Color(0xFFFFFCF6), onSurface = Ink,
    surfaceVariant = IvoryDeep, onSurfaceVariant = Color(0xFF55605A), outline = Color(0xFFD8CCB0),
    surfaceContainer = Color(0xFFF7F1E4), surfaceContainerHigh = Color(0xFFF2EADA), surfaceContainerLow = Color(0xFFFCF8F0),
)
private val DarkColors = darkColorScheme(
    primary = Color(0xFF8FD3B2), onPrimary = Color(0xFF00382A), primaryContainer = Green700, onPrimaryContainer = Color(0xFFD5F0E3),
    secondary = Gold, onSecondary = Color(0xFF2B2006), secondaryContainer = Color(0xFF4A3B12), onSecondaryContainer = GoldSoft,
    tertiary = Color(0xFF7CC4A3),
    background = Color(0xFF0B1512), onBackground = Color(0xFFE6E1D6), surface = Color(0xFF111D19), onSurface = Color(0xFFE6E1D6),
    surfaceVariant = Color(0xFF1A2925), onSurfaceVariant = Color(0xFFB9C3BD), outline = Color(0xFF3A4A44),
    surfaceContainer = Color(0xFF15231F), surfaceContainerHigh = Color(0xFF1B2B26), surfaceContainerLow = Color(0xFF101A17),
)

data class ZadText(val scale: Float, val quranSize: Int)
val LocalZadText = staticCompositionLocalOf { ZadText(1f, 26) }

@Composable
fun ZadTheme(themeMode: String, textScale: Float, quranSize: Int, content: @Composable () -> Unit) {
    val dark = when (themeMode) { "dark" -> true; "light" -> false; else -> isSystemInDarkTheme() }
    val s = textScale
    val t = Typography(
        displaySmall = TextStyle(fontFamily = Cairo, fontWeight = FontWeight.Bold, fontSize = (30 * s).sp),
        headlineMedium = TextStyle(fontFamily = Cairo, fontWeight = FontWeight.Bold, fontSize = (24 * s).sp),
        headlineSmall = TextStyle(fontFamily = Cairo, fontWeight = FontWeight.Bold, fontSize = (20 * s).sp),
        titleLarge = TextStyle(fontFamily = Cairo, fontWeight = FontWeight.Bold, fontSize = (19 * s).sp),
        titleMedium = TextStyle(fontFamily = Cairo, fontWeight = FontWeight.SemiBold, fontSize = (16 * s).sp),
        titleSmall = TextStyle(fontFamily = Cairo, fontWeight = FontWeight.SemiBold, fontSize = (14 * s).sp),
        bodyLarge = TextStyle(fontFamily = Naskh, fontSize = (18 * s).sp, lineHeight = (32 * s).sp),
        bodyMedium = TextStyle(fontFamily = Cairo, fontSize = (14 * s).sp, lineHeight = (22 * s).sp),
        bodySmall = TextStyle(fontFamily = Cairo, fontSize = (12 * s).sp, lineHeight = (18 * s).sp),
        labelLarge = TextStyle(fontFamily = Cairo, fontWeight = FontWeight.SemiBold, fontSize = (14 * s).sp),
        labelMedium = TextStyle(fontFamily = Cairo, fontWeight = FontWeight.SemiBold, fontSize = (12 * s).sp),
        labelSmall = TextStyle(fontFamily = Cairo, fontSize = (11 * s).sp),
    )
    val shapes = Shapes(small = RoundedCornerShape(10.dp), medium = RoundedCornerShape(16.dp), large = RoundedCornerShape(24.dp))
    androidx.compose.runtime.CompositionLocalProvider(LocalZadText provides ZadText(s, quranSize)) {
        MaterialTheme(colorScheme = if (dark) DarkColors else LightColors, typography = t, shapes = shapes, content = content)
    }
}
