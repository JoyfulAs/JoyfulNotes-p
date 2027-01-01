package app.inkpdf.ui

import androidx.compose.runtime.compositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.addPathNodes
import androidx.compose.ui.unit.dp

private fun line(path: String): ImageVector = ImageVector.Builder(
    defaultWidth = 24.dp, defaultHeight = 24.dp, viewportWidth = 24f, viewportHeight = 24f,
).addPath(
    pathData = addPathNodes(path),
    stroke = SolidColor(Color.Black),
    strokeLineWidth = 2f,
    strokeLineCap = StrokeCap.Round,
    strokeLineJoin = StrokeJoin.Round,
).build()

/** A round-cornered shape with a light wash inside, for the keys that take something away. */
private fun soft(outline: String, inside: String): ImageVector = ImageVector.Builder(
    defaultWidth = 24.dp, defaultHeight = 24.dp, viewportWidth = 24f, viewportHeight = 24f,
).addPath(
    pathData = addPathNodes(outline),
    fill = SolidColor(Color.Black), fillAlpha = 0.16f,
    stroke = SolidColor(Color.Black), strokeLineWidth = 1.7f,
    strokeLineCap = StrokeCap.Round, strokeLineJoin = StrokeJoin.Round,
).addPath(
    pathData = addPathNodes(inside),
    stroke = SolidColor(Color.Black), strokeLineWidth = 1.8f,
    strokeLineCap = StrokeCap.Round, strokeLineJoin = StrokeJoin.Round,
).build()

/** The picture on every key that takes one thing back: the pointed key, or the bin if that was chosen. */
val LocalDeleteIcon = compositionLocalOf { InkIcons.Backspace }

/** The line icons of the web version. */
object InkIcons {
    val Read = line("M9 11V5.5a1.5 1.5 0 0 1 3 0V11m0-1.5a1.5 1.5 0 0 1 3 0V12m0-1.5a1.5 1.5 0 0 1 3 0V15a6 6 0 0 1-6 6h-1a6 6 0 0 1-5-2.7L4 14.5a1.5 1.5 0 0 1 2.4-1.7L9 15")
    val Pen = line("M4 20l1-4L16.5 4.5a2.1 2.1 0 0 1 3 3L8 19z")
    val Highlight = line("m9 11 4 4m-9 5 1-4 9-9 3 3-9 9zm10-13 2-2 3 3-2 2m-6 12h8")
    val Erase = line("M8 20h11M5 15l9-9a2 2 0 0 1 3 0l2 2a2 2 0 0 1 0 3l-7 7H8z")
    val Undo = line("M9 14 4 9l5-5M4 9h10a6 6 0 0 1 0 12h-3")
    val Redo = line("m15 14 5-5-5-5M20 9H10a6 6 0 0 0 0 12h3")
    val TwoPages = line("M3 5h7.5v14H3zM13.5 5H21v14h-7.5zM5.5 9h2.5M5.5 12h2.5M16 9h2.5M16 12h2.5")
    val Pages = line("M4 4h6v6H4zM14 4h6v6h-6zM4 14h6v6H4zM14 14h6v6h-6z")
    val Home = line("M3 11 12 4l9 7M5 10v10h14V10")
    val Export = line("M12 4v11m0 0-4-4m4 4 4-4M5 19h14")
    val Add = line("M12 5v14M5 12h14")
    val Close = line("M6 6l12 12M18 6 6 18")
    val Left = line("m15 5-7 7 7 7")
    val Right = line("m9 5 7 7-7 7")
    val Scroll = line("M12 3v18m0 0-4-4m4 4 4-4M12 3 8 7m4-4 4 4")
    val Swipe = line("M3 12h18m0 0-4-4m4 4-4 4M3 12l4-4m-4 4 4 4")
    val FitPage = line("M7 3h10v18H7zM10 8h4M10 12h4")
    val FitWidth = line("M3 5v14M21 5v14M7 12h10m-10 0 3-3m-3 3 3 3m7-3-3-3m3 3-3 3")
    val Theme = line("M12 4a8 8 0 1 0 0 16a8 8 0 0 0 0-16zM12 4v16M12 8h6M12 12h8M12 16h6")
    val Note = line("M5 4h14v11l-5 5H5zM19 15h-5v5M8 9h8M8 13h4")
    val Select = line("M4 8V4h4M16 4h4v4M20 16v4h-4M8 20H4v-4M11 4h2M11 20h2M4 11v2M20 11v2")
    val Search = line("M11 4a7 7 0 1 0 0 14a7 7 0 0 0 0-14zM20 20l-3.5-3.5")
    val Eye = line("M2 12s4-7 10-7 10 7 10 7-4 7-10 7S2 12 2 12zM12 9a3 3 0 1 0 0 6a3 3 0 0 0 0-6z")
    val EyeOff = line("M3 3l18 18M10 5.2A10 10 0 0 1 12 5c6 0 10 7 10 7a18 18 0 0 1-3 3.6M6.5 6.8C3.7 8.6 2 12 2 12s4 7 10 7a10 10 0 0 0 4-.8")
    val More = line("M12 5v.01M12 12v.01M12 19v.01")
    val Up = line("m5 15 7-7 7 7")
    val Down = line("m5 9 7 7 7-7")
    val ListAll = line("M8 6h12M8 12h12M8 18h12M4 6h.01M4 12h.01M4 18h.01")
    val Upload = line("M12 16V5m0 0-4 4m4-4 4 4M5 19h14")
    val Full = line("M4 9V4h5M20 9V4h-5M4 15v5h5M20 15v5h-5")
    val Sliders = line("M4 7h10M18 7h2M4 17h2M10 17h10M16 5a2 2 0 1 0 0 4a2 2 0 0 0 0-4zM8 15a2 2 0 1 0 0 4a2 2 0 0 0 0-4z")
    val Moon = line("M21 13A9 9 0 1 1 11 3a7 7 0 0 0 10 10z")
    val Sun = line("M12 8a4 4 0 1 0 0 8a4 4 0 0 0 0-8zM12 2v2M12 20v2M2 12h2M20 12h2M5 5l1.5 1.5M17.5 17.5 19 19M19 5l-1.5 1.5M6.5 17.5 5 19")
    val Dots = line("M5 12h.01M12 12h.01M19 12h.01")
    val Grid = line("M4 4h6v6H4zM14 4h6v6h-6zM4 14h6v6H4zM14 14h6v6h-6z")
    val RotateLeft = line("M4 4v6h6M4.5 10a8 8 0 1 1 1.5 7")
    val RotateRight = line("M20 4v6h-6M19.5 10a8 8 0 1 0-1.5 7")
    val Quiz = line("M4 5h16v14H4zM8 12l3 3 5-6")
    val Check = line("M5 13l4 4L19 7")
    val Picture = line("M4 5h16v14H4z M4 17l5-5 4 4 3-3 4 4 M15.5 9a1 1 0 1 0 0.01 0")
    val Lock = line("M6 11h12v9H6zM8.5 11V8a3.5 3.5 0 0 1 7 0v3")
    val Unlock = line("M6 11h12v9H6zM8.5 11V8a3.5 3.5 0 0 1 6.8-1")
    val Back = line("m11 5-7 7 7 7M4 12h16")
    val Star = line("M12 3l2.8 5.7 6.2.9-4.5 4.4 1.1 6.2L12 17.3 6.4 20.2 7.5 14 3 9.6l6.2-.9z")
    val Tools = line("M14.7 6.3a4 4 0 0 0-5.4 5.2L4 16.8 7.2 20l5.3-5.3a4 4 0 0 0 5.2-5.4l-2.6 2.6-2.8-.4-.4-2.8z")
    val Palette = line("M12 3a9 9 0 1 0 0 18c1.5 0 2-1 1.5-2s0-2.5 1.5-2.5h3c2 0 3-1.500 3-4 0-5-4-9.500-9-9.500zM7.5 11h.01M10 7.500h.01M14.500 7.500h.01M17 11h.01")
    val Graph = line("M4 4v16h16M6 16c3-12 5-12 7-5s4 5 6-4")
    val Convert = line("M4 8h15m-4-4 4 4-4 4M20 16H5m4-4-4 4 4 4")
    val Solve = line("M4 6l6 8M10 6l-6 8M13 9h7M13 13h7")
    val Stats = line("M4 20h16M6 20v-7h3v7m1.500 0V5h3v15m1.500 0v-10h3v10")
    val Matrix = line("M7 4H4v16h3M17 4h3v16h-3M9 9h.01M15 9h.01M9 15h.01M15 15h.01M12 9h.01M12 15h.01")
    val History = line("M4 12a8 8 0 1 0 2.500-5.800M4 4v4h4M12 8v4l3 2")
    val Minimize = line("M6 18h12")
    val Shrink = line("M9 4v5H4M15 4v5h5M9 20v-5H4M15 20v-5h5")
    val Dock = line("M4 5h16v14H4zM14 5v14")
    val Copy = line("M9 9h11v11H9zM5 15H4V4h11v1")
    val Insert = line("M6 3h9l4 4v14H6zM12 10v7M8.500 13.500h7")
    val Calculator = line("M5 3h14v18H5zM8 6h8v4H8zM8.5 14h.01M12 14h.01M15.5 14h.01M8.5 17.5h.01M12 17.5h.01M15.5 17.5h.01")
    val Ruler = line("M2 16 16 2l6 6L8 22zM7 11l3 3M11 7l3 3")
    val Move = line("M12 3v18M3 12h18M9 6l3-3 3 3M9 18l3 3 3-3M6 9l-3 3 3 3M18 9l3 3-3 3")
    val Widen = line("M3 12h18M7 8l-4 4 4 4M17 8l4 4-4 4")
    val File = line("M6 3h8l5 5v13H6zM14 3v5h5")
    val Text = line("M5 6h14M12 6v13M9 19h6")
    val Bullets = line("M9 6h11M9 12h11M9 18h11M4.5 6h.01M4.5 12h.01M4.5 18h.01")
    val Numbers = line("M10 6h10M10 12h10M10 18h10M4 4.5 5 4v4M3.8 11h2l-2 3h2M3.8 16.5h2v4h-2m0-2h2")
    val Boxes = line("M3 4h6v6H3zM3 14h6v6H3zM4.5 7l1.3 1.3L8 6M13 7h8M13 17h8")
    val AlignStart = line("M4 6h16M4 10h10M4 14h16M4 18h10")
    val AlignMiddle = line("M4 6h16M7 10h10M4 14h16M7 18h10")
    val AlignEnd = line("M4 6h16M10 10h10M4 14h16M10 18h10")
    val Mic = line("M12 3a3 3 0 0 0-3 3v5a3 3 0 0 0 6 0V6a3 3 0 0 0-3-3zM5 11a7 7 0 0 0 14 0M12 18v3M9 21h6")
    val Trash = soft(
        "M6.2 7h11.6l-.8 10.8a2.6 2.6 0 0 1-2.6 2.4H9.6A2.6 2.6 0 0 1 7 17.8z",
        "M4.5 7h15M9.3 6.6v-.4a2.2 2.2 0 0 1 2.2-2.2h1a2.2 2.2 0 0 1 2.2 2.2v.4M10.3 11v5M13.7 11v5",
    )
    val Bookmark = line("M6 3h12v18l-6-4-6 4z")
    val Speaker = line("M4 9h4l5-4v14l-5-4H4zM16 9a4 4 0 0 1 0 6M19 6.5a8 8 0 0 1 0 11")
    val Pin = line("M9 3h6l-1 7 4 3v2H6v-2l4-3zM12 15v6")
    val Crop = line("M6 2v16h16M2 6h16v16")
    val Lines = line("M4 7h16M4 12h16M4 17h16")
    val Camera = line("M4 8h3l2-3h6l2 3h3v11H4zM12 10a3.5 3.5 0 1 0 0 7a3.5 3.5 0 0 0 0-7z")
    val Rotate = line("M20 11a8 8 0 1 0-2.3 6.6M20 5v6h-6")
    val Compress = line("M9 4v5H4M15 4v5h5M9 20v-5H4M15 20v-5h5")
    val Fonts = line("M2.5 19L8 5l5.5 14M4.7 14h6.6M21.5 12.5v6.5M21.5 14a3.3 3.3 0 1 0 0 3.5")
    val Autograph = line("M3 14c3-7 6-9 6.5-6S7 15 9 15s3-5 4.500-4s0 4 2 4s2.500-2 5.500-2M3 20h18")
    /** Takes back one thing: a rounded key pointing back, with a cross in it. */
    val Backspace = soft(
        "M9.4 5.5H18a3 3 0 0 1 3 3v7a3 3 0 0 1-3 3H9.4a3 3 0 0 1-2.3-1.1l-3.4-4.1a2 2 0 0 1 0-2.6l3.4-4.1a3 3 0 0 1 2.3-1.1z",
        "M11.6 9.6l4.8 4.8M16.4 9.6l-4.8 4.8",
    )
}
