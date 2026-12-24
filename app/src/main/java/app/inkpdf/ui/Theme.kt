package app.inkpdf.ui

import androidx.compose.ui.graphics.lerp
import androidx.compose.material3.ColorScheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Shapes
import androidx.compose.ui.unit.dp
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color

// Same brand red in two strengths, so words on it and in it stay readable (at least 4.5 to 1).
private val AccentLight = Color(0xFFD6173F)
private val AccentDark = Color(0xFFFF5473)

val DarkColors = darkColorScheme(
    primary = AccentDark, onPrimary = Color(0xFF26000A),
    background = Color.Black, onBackground = Color.White,
    surface = Color(0xFF121212), onSurface = Color.White,
    surfaceVariant = Color(0xFF1F1F1F), onSurfaceVariant = Color(0xFFA6A7AD),
    surfaceContainerLow = Color(0xFF121212), surfaceContainer = Color(0xFF1F1F1F),
    secondaryContainer = Color(0xFF2F2F2F), onSecondaryContainer = Color.White,
    outline = Color(0xFF2F2F2F), outlineVariant = Color(0xFF2F2F2F),
)

val LightColors = lightColorScheme(
    primary = AccentLight, onPrimary = Color.White,
    background = Color.White, onBackground = Color(0xFF161823),
    surface = Color(0xFFF8F8F8), onSurface = Color(0xFF161823),
    surfaceVariant = Color(0xFFF1F1F2), onSurfaceVariant = Color(0xFF5F6068),
    surfaceContainerLow = Color(0xFFF8F8F8), surfaceContainer = Color.White,
    secondaryContainer = Color(0xFFF1F1F2), onSecondaryContainer = Color(0xFF161823),
    outline = Color(0xFFE3E3E4), outlineVariant = Color(0xFFE3E3E4),
)

/** An accent in the two strengths the light and dark themes need to stay readable. */
class Accent(val id: String, val english: String, val arabic: String, val light: Color, val dark: Color)

val ACCENTS = listOf(
    Accent("RED", "Red", "أحمر", AccentLight, AccentDark),
    Accent("ORANGE", "Orange", "برتقالي", Color(0xFFB04A00), Color(0xFFFFA24C)),
    Accent("GREEN", "Green", "أخضر", Color(0xFF17743A), Color(0xFF4FD18B)),
    Accent("TEAL", "Teal", "تركواز", Color(0xFF00736A), Color(0xFF4DD6C4)),
    Accent("BLUE", "Blue", "أزرق", Color(0xFF1565C0), Color(0xFF6FB1FF)),
    Accent("PURPLE", "Purple", "بنفسجي", Color(0xFF6A3BD1), Color(0xFFB9A0FF)),
)

/** The colours of the app with the chosen accent. */
fun colorsFor(dark: Boolean, accent: String): ColorScheme {
    val chosen = ACCENTS.firstOrNull { it.id == accent } ?: ACCENTS.first()
    val base = if (dark) DarkColors else LightColors
    val color = if (dark) chosen.dark else chosen.light
    return base.copy(
        primary = color,
        onPrimary = if (dark) lerp(color, Color.Black, 0.85f) else Color.White,
        // Behind the chosen tool: the accent, washed into the background.
        primaryContainer = lerp(base.background, color, if (dark) 0.6f else 0.45f),
        onPrimaryContainer = base.onBackground,
    )
}

/** Corners: 8 for small marks, 12 for controls, 16 for cards, 28 for sheets and floating bars. */
val AppShapes = Shapes(
    extraSmall = RoundedCornerShape(8.dp), small = RoundedCornerShape(12.dp), medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(16.dp), extraLarge = RoundedCornerShape(28.dp),
)

/** True when pages are shown light on dark. */
val LocalNightPages = staticCompositionLocalOf { false }

/** True when the interface is in Arabic. */
val LocalArabic = staticCompositionLocalOf { false }
