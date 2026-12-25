package id.gydust.reader.ui.theme

import android.app.Activity
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalView
import androidx.core.view.WindowCompat
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import id.gydust.reader.R
import id.gydust.reader.data.Theme

val Literata: FontFamily = FontFamily(
    Font(R.font.literata_regular, FontWeight.Normal, FontStyle.Normal),
    Font(R.font.literata_bold, FontWeight.Bold, FontStyle.Normal),
    Font(R.font.literata_italic, FontWeight.Normal, FontStyle.Italic),
)

data class GydustColors(
    val key: String,
    val label: String,
    val dark: Boolean,
    val bg: Color,
    val surface: Color,
    val surface2: Color,
    val border: Color,
    val text: Color,
    val muted: Color,
    val accent: Color,
    val accentHover: Color,
    val accentSoft: Color,
    val onAccent: Color,
    val danger: Color,
)

val Kertas = GydustColors(
    key = "light", label = "Terang", dark = false,
    bg = Color(0xFFF4EFE4), surface = Color(0xFFFBF7EE), surface2 = Color(0xFFEFE7D8),
    border = Color(0xFFDED3C0), text = Color(0xFF241F18), muted = Color(0xFF6B5F4F),
    accent = Color(0xFF1F6B5A), accentHover = Color(0xFF175547), accentSoft = Color(0xFFDCE9E3),
    onAccent = Color(0xFFFBF9F3), danger = Color(0xFF9E3527),
)

val SepiaPalette = GydustColors(
    key = "sepia", label = "Sepia", dark = false,
    bg = Color(0xFFEBDFC9), surface = Color(0xFFF8EEDB), surface2 = Color(0xFFEFE2CD),
    border = Color(0xFFD9C8AC), text = Color(0xFF2A2117), muted = Color(0xFF665741),
    accent = Color(0xFF1F6B5A), accentHover = Color(0xFF175547), accentSoft = Color(0xFFD9E5DA),
    onAccent = Color(0xFFFCF9F2), danger = Color(0xFF9E3527),
)

val Malam = GydustColors(
    key = "dark", label = "Gelap", dark = true,
    bg = Color(0xFF111615), surface = Color(0xFF18211F), surface2 = Color(0xFF1E2926),
    border = Color(0xFF2A3834), text = Color(0xFFECE7DB), muted = Color(0xFFA6B3AC),
    accent = Color(0xFF7FC1AE), accentHover = Color(0xFF96D2C0), accentSoft = Color(0xFF203630),
    onAccent = Color(0xFF0F1E1A), danger = Color(0xFFF08A7A),
)

fun paletteFor(theme: Theme): GydustColors = when (theme) {
    Theme.LIGHT -> Kertas
    Theme.SEPIA -> SepiaPalette
    Theme.DARK -> Malam
}

val LocalGydustColors = staticCompositionLocalOf { Kertas }

private val GydustTypography = Typography(
    headlineLarge = TextStyle(
        fontFamily = Literata, fontWeight = FontWeight.Bold, fontSize = 28.sp, lineHeight = 34.sp,
        letterSpacing = (-0.3).sp,
    ),
    headlineSmall = TextStyle(
        fontFamily = Literata, fontWeight = FontWeight.Bold, fontSize = 23.sp, lineHeight = 29.sp,
    ),
    titleLarge = TextStyle(
        fontFamily = Literata, fontWeight = FontWeight.Bold, fontSize = 21.sp, lineHeight = 27.sp,
    ),
    titleMedium = TextStyle(fontWeight = FontWeight.SemiBold, fontSize = 16.sp, lineHeight = 22.sp),
    titleSmall = TextStyle(fontWeight = FontWeight.SemiBold, fontSize = 14.sp, lineHeight = 20.sp),
    bodyLarge = TextStyle(fontSize = 15.sp, lineHeight = 23.sp),
    bodyMedium = TextStyle(fontSize = 13.sp, lineHeight = 19.sp),
    bodySmall = TextStyle(fontSize = 12.sp, lineHeight = 17.sp),
    labelLarge = TextStyle(fontWeight = FontWeight.SemiBold, fontSize = 13.sp, lineHeight = 18.sp),
    labelMedium = TextStyle(fontWeight = FontWeight.SemiBold, fontSize = 12.sp, lineHeight = 16.sp),
    labelSmall = TextStyle(fontWeight = FontWeight.Medium, fontSize = 11.sp, lineHeight = 15.sp),
)

private val GydustShapes = Shapes(
    extraSmall = RoundedCornerShape(6.dp),
    small = RoundedCornerShape(8.dp),
    medium = RoundedCornerShape(12.dp),
    large = RoundedCornerShape(16.dp),
    extraLarge = RoundedCornerShape(22.dp),
)

@Composable
fun GydustTheme(theme: Theme, content: @Composable () -> Unit) {
    val palette = paletteFor(theme)
    val view = LocalView.current
    if (!view.isInEditMode) {
        SideEffect {
            val window = (view.context as? Activity)?.window ?: return@SideEffect
            val controller = WindowCompat.getInsetsController(window, view)
            controller.isAppearanceLightStatusBars = !palette.dark
            controller.isAppearanceLightNavigationBars = !palette.dark
            @Suppress("DEPRECATION")
            window.navigationBarColor = palette.bg.toArgb()
        }
    }
    val scheme = if (palette.dark) {
        darkColorScheme(
            primary = palette.accent, onPrimary = palette.onAccent,
            primaryContainer = palette.accentSoft, onPrimaryContainer = palette.text,
            secondary = palette.accent, onSecondary = palette.onAccent,
            background = palette.bg, onBackground = palette.text,
            surface = palette.surface, onSurface = palette.text,
            surfaceVariant = palette.surface2, onSurfaceVariant = palette.muted,
            outline = palette.border, outlineVariant = palette.border,
            error = palette.danger, onError = palette.onAccent,
        )
    } else {
        lightColorScheme(
            primary = palette.accent, onPrimary = palette.onAccent,
            primaryContainer = palette.accentSoft, onPrimaryContainer = palette.text,
            secondary = palette.accent, onSecondary = palette.onAccent,
            background = palette.bg, onBackground = palette.text,
            surface = palette.surface, onSurface = palette.text,
            surfaceVariant = palette.surface2, onSurfaceVariant = palette.muted,
            outline = palette.border, outlineVariant = palette.border,
            error = palette.danger, onError = palette.onAccent,
        )
    }
    CompositionLocalProvider(LocalGydustColors provides palette) {
        MaterialTheme(
            colorScheme = scheme,
            typography = GydustTypography,
            shapes = GydustShapes,
            content = content,
        )
    }
}
