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
    // Every container is named: the ones left out come in Material's lavender.
    surfaceContainerLowest = Color.Black, surfaceContainerLow = Color(0xFF121212), surfaceContainer = Color(0xFF1F1F1F),
    surfaceContainerHigh = Color(0xFF1F1F1F), surfaceContainerHighest = Color(0xFF2A2A2A),
    surfaceBright = Color(0xFF2A2A2A), surfaceDim = Color.Black, surfaceTint = Color(0xFF1F1F1F),
    secondary = Color(0xFFC9CAD0), onSecondary = Color(0xFF161823),
    tertiary = Color(0xFFC9CAD0), onTertiary = Color(0xFF161823),
    tertiaryContainer = Color(0xFF2F2F2F), onTertiaryContainer = Color.White,
    errorContainer = Color(0xFF5C1620), onErrorContainer = Color(0xFFFFDADC),
    inverseSurface = Color(0xFFF1F1F2), inverseOnSurface = Color(0xFF161823), inversePrimary = AccentLight,
    secondaryContainer = Color(0xFF2F2F2F), onSecondaryContainer = Color.White,
    outline = Color(0xFF77787F), outlineVariant = Color(0xFF2F2F2F),
)

val LightColors = lightColorScheme(
    primary = AccentLight, onPrimary = Color.White,
    background = Color.White, onBackground = Color(0xFF161823),
    surface = Color(0xFFF8F8F8), onSurface = Color(0xFF161823),
    surfaceVariant = Color(0xFFF1F1F2), onSurfaceVariant = Color(0xFF5F6068),
    surfaceContainerLowest = Color.White, surfaceContainerLow = Color(0xFFF8F8F8), surfaceContainer = Color.White,
    surfaceContainerHigh = Color.White, surfaceContainerHighest = Color(0xFFEDEDEF),
    surfaceBright = Color.White, surfaceDim = Color(0xFFE3E3E4), surfaceTint = Color.White,
    secondary = Color(0xFF45464F), onSecondary = Color.White,
    tertiary = Color(0xFF45464F), onTertiary = Color.White,
    tertiaryContainer = Color(0xFFF1F1F2), onTertiaryContainer = Color(0xFF161823),
    errorContainer = Color(0xFFFFE2E2), onErrorContainer = Color(0xFF7A0A18),
    inverseSurface = Color(0xFF23252F), inverseOnSurface = Color.White, inversePrimary = AccentDark,
    secondaryContainer = Color(0xFFF1F1F2), onSecondaryContainer = Color(0xFF161823),
    outline = Color(0xFF8A8B93), outlineVariant = Color(0xFFE3E3E4),
)

/** The colours of the app. */
fun colorsFor(dark: Boolean): ColorScheme {
    val base = if (dark) DarkColors else LightColors
    return base.copy(
        // Behind the chosen tool: the red, washed into the background.
        primaryContainer = lerp(base.background, base.primary, if (dark) 0.3f else 0.14f),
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
