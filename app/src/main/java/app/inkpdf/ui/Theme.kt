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

/**
 * A scheme from the few colours that give a look its character: its paper, its ink and its pen. The
 * paper stays close to neutral and only leans towards the look's colour; the pen carries the colour.
 */
private fun shade(
    dark: Boolean, background: Long, surface: Long, variant: Long, high: Long, ink: Long, muted: Long,
    pen: Long, onPen: Long, chosen: Long, outline: Long, hairline: Long,
): ColorScheme {
    val from = if (dark) DarkColors else LightColors
    val paper = Color(background)
    val raised = Color(surface)
    val sunk = Color(variant)
    val top = Color(high)
    val words = Color(ink)
    // In daylight a card is white on the tinted page; at night it is one step lighter than the page.
    val card = if (dark) sunk else Color.White
    return from.copy(
        primary = Color(pen), onPrimary = Color(onPen), inversePrimary = if (dark) from.inversePrimary else AccentDark,
        primaryContainer = Color(chosen), onPrimaryContainer = words,
        background = paper, onBackground = words, surface = raised, onSurface = words,
        surfaceVariant = sunk, onSurfaceVariant = Color(muted),
        surfaceContainerLowest = paper, surfaceContainerLow = raised, surfaceContainer = card,
        surfaceContainerHigh = card, surfaceContainerHighest = top,
        surfaceBright = if (dark) top else paper, surfaceDim = if (dark) paper else sunk, surfaceTint = sunk,
        secondary = Color(muted), onSecondary = paper, tertiary = Color(muted), onTertiary = paper,
        secondaryContainer = top, onSecondaryContainer = words,
        tertiaryContainer = top, onTertiaryContainer = words,
        inverseSurface = words, inverseOnSurface = paper,
        outline = Color(outline), outlineVariant = Color(hairline),
    )
}

/** Black and white have no chosen colour of their own: the red is washed into the background. */
private fun washed(colors: ColorScheme, much: Float) =
    colors.copy(primaryContainer = lerp(colors.background, colors.primary, much), onPrimaryContainer = colors.onBackground)

val LIGHT_SHADES = listOf(
    Shade("CLASSIC", "White", "أبيض", washed(LightColors, 0.14f)),
    // A faint ledger green and a pine pen.
    Shade("SAGE", "Sage", "المريمية", shade(false, 0xFFF6F8F5, 0xFFEFF3EE, 0xFFE9EEE8, 0xFFE1E8E0, 0xFF17201B, 0xFF525E56, 0xFF1F6B49, 0xFFFFFFFF, 0xFFD5E8DC, 0xFF747F77, 0xFFDBE2DA)),
    // Cool daylight and a cobalt pen.
    Shade("HARBOUR", "Harbour blue", "أزرق المرفأ", shade(false, 0xFFF6F8FB, 0xFFEEF1F7, 0xFFE8ECF4, 0xFFDFE5F0, 0xFF141B29, 0xFF505A6E, 0xFF2456BF, 0xFFFFFFFF, 0xFFD8E3F8, 0xFF737D91, 0xFFDAE0EB)),
)

val DARK_SHADES = listOf(
    Shade("BLACK", "Black", "أسود", washed(DarkColors, 0.3f)),
    // Slate at night, barely blue, with a clear blue pen.
    Shade("MIDNIGHT", "Midnight", "منتصف الليل", shade(true, 0xFF0C0E13, 0xFF13161D, 0xFF1B1F28, 0xFF262B36, 0xFFECEEF3, 0xFFA1A7B5, 0xFF8AB0FF, 0xFF081634, 0xFF1F2C4A, 0xFF707888, 0xFF2A2F3B)),
    // Charcoal that leans green, with a jade pen.
    Shade("CHALKBOARD", "Pine", "الصنوبر", shade(true, 0xFF0C0F0D, 0xFF131815, 0xFF1B211E, 0xFF262E29, 0xFFECF0ED, 0xFFA0AAA4, 0xFF6FD3A2, 0xFF05190F, 0xFF1C3529, 0xFF6F7B74, 0xFF29322D)),
)

/** The colours of the app, in the chosen look of light or dark. */
fun colorsFor(dark: Boolean, look: String = ""): ColorScheme {
    val shades = if (dark) DARK_SHADES else LIGHT_SHADES
    return (shades.firstOrNull { it.id == look } ?: shades.first()).colors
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
