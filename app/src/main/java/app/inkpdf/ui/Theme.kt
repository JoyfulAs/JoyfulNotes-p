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

/**
 * One way the app can be coloured. Light and dark each have their own list, and the person's choice
 * in each is what the light or dark switch goes to. Every pairing of words on its background here
 * keeps at least 4.5 to 1.
 */
class Shade(val id: String, val english: String, val arabic: String, val colors: ColorScheme)

/** A scheme from the few colours that give a look its character: its paper, its ink and its pen. */
private fun shade(
    dark: Boolean, background: Long, surface: Long, variant: Long, ink: Long, muted: Long,
    pen: Long, onPen: Long, outline: Long, hairline: Long,
): ColorScheme {
    val from = if (dark) DarkColors else LightColors
    val paper = Color(background)
    val raised = Color(surface)
    val sunk = Color(variant)
    val words = Color(ink)
    return from.copy(
        primary = Color(pen), onPrimary = Color(onPen), inversePrimary = if (dark) from.inversePrimary else AccentDark,
        background = paper, onBackground = words, surface = raised, onSurface = words,
        surfaceVariant = sunk, onSurfaceVariant = Color(muted),
        surfaceContainerLowest = paper, surfaceContainerLow = raised, surfaceContainer = if (dark) sunk else paper,
        surfaceContainerHigh = if (dark) sunk else paper, surfaceContainerHighest = sunk,
        surfaceBright = if (dark) sunk else paper, surfaceDim = sunk, surfaceTint = sunk,
        secondary = Color(muted), onSecondary = paper, tertiary = Color(muted), onTertiary = paper,
        secondaryContainer = sunk, onSecondaryContainer = words,
        tertiaryContainer = sunk, onTertiaryContainer = words,
        inverseSurface = words, inverseOnSurface = paper,
        outline = Color(outline), outlineVariant = Color(hairline),
    )
}

val LIGHT_SHADES = listOf(
    Shade("CLASSIC", "White", "أبيض", LightColors),
    // Green ledger paper and a pine-green pen.
    Shade("SAGE", "Sage ledger", "دفتر أخضر", shade(false, 0xFFEDF3EA, 0xFFE6EEE2, 0xFFDDE8D9, 0xFF17261C, 0xFF4A5C4E, 0xFF1E6B45, 0xFFFFFFFF, 0xFF6F8574, 0xFFC9D8C5)),
    // Drafting paper in daylight and a cobalt pen.
    Shade("HARBOUR", "Harbour blue", "أزرق المرفأ", shade(false, 0xFFEDF3F9, 0xFFE5EDF6, 0xFFDAE5F1, 0xFF12233D, 0xFF455673, 0xFF1D57A8, 0xFFFFFFFF, 0xFF6B7E9C, 0xFFC4D3E6)),
)

val DARK_SHADES = listOf(
    Shade("BLACK", "Black", "أسود", DarkColors),
    // A night sky with a coral pen.
    Shade("MIDNIGHT", "Midnight", "منتصف الليل", shade(true, 0xFF0D1626, 0xFF142036, 0xFF1C2A44, 0xFFE8EEF8, 0xFFA3B1C9, 0xFFFF9B7A, 0xFF2B0E05, 0xFF6F809F, 0xFF2A3A57)),
    // A school board and yellow chalk.
    Shade("CHALKBOARD", "Chalkboard", "السبورة", shade(true, 0xFF13211B, 0xFF1A2B23, 0xFF23372D, 0xFFEBF1EC, 0xFFA6B8AC, 0xFFF2C45A, 0xFF2A1D00, 0xFF75907F, 0xFF2F4639)),
)

/** The colours of the app, in the chosen look of light or dark. */
fun colorsFor(dark: Boolean, look: String = ""): ColorScheme {
    val shades = if (dark) DARK_SHADES else LIGHT_SHADES
    val base = (shades.firstOrNull { it.id == look } ?: shades.first()).colors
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
