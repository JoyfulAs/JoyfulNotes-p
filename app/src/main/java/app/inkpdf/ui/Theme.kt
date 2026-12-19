package app.inkpdf.ui

import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color

private val Accent = Color(0xFFFE2C55)

val DarkColors = darkColorScheme(
    primary = Accent, onPrimary = Color.White,
    background = Color.Black, onBackground = Color.White,
    surface = Color(0xFF121212), onSurface = Color.White,
    surfaceVariant = Color(0xFF1F1F1F), onSurfaceVariant = Color(0xFF8A8B91),
    surfaceContainerLow = Color(0xFF121212), surfaceContainer = Color(0xFF1F1F1F),
    secondaryContainer = Color(0xFF2F2F2F), onSecondaryContainer = Color.White,
    outline = Color(0xFF2F2F2F), outlineVariant = Color(0xFF2F2F2F),
)

val LightColors = lightColorScheme(
    primary = Accent, onPrimary = Color.White,
    background = Color.White, onBackground = Color(0xFF161823),
    surface = Color(0xFFF8F8F8), onSurface = Color(0xFF161823),
    surfaceVariant = Color(0xFFF1F1F2), onSurfaceVariant = Color(0xFF75767D),
    surfaceContainerLow = Color(0xFFF8F8F8), surfaceContainer = Color.White,
    secondaryContainer = Color(0xFFF1F1F2), onSecondaryContainer = Color(0xFF161823),
    outline = Color(0xFFE3E3E4), outlineVariant = Color(0xFFE3E3E4),
)

/** True when the interface is in Arabic. */
val LocalArabic = staticCompositionLocalOf { false }
