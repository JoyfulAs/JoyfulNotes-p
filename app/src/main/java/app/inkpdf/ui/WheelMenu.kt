package app.inkpdf.ui

import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.absoluteOffset
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.inkpdf.AppViewModel
import app.inkpdf.OpenBook
import app.inkpdf.R
import app.inkpdf.model.MenuPins
import kotlin.math.cos
import kotlin.math.sin

private val NIGHT_TOP = Color(0xFF26304A)
private val NIGHT = Color(0xFF121827)
private val RIM = Color(0xFFB9C3DD)
private val CHALK = Color(0xFFF2F4FA)
private val PAPER = Color(0xFFF3E6C4)
private val PAPER_INK = Color(0xFF3A2A14)

/** The tools kept in the tray under the wide wheel: the ones that open a page of the calculator. */
private val TRAY = listOf("graph", "convert", "solve", "stats", "matrix")

/** The first ring of the wide wheel; everything else goes round the outside of it. */
private val INNER = 7

/**
 * The three dots' wheel. It drops from the dots and stays there: six chosen buttons round the logo,
 * with a paper tag hanging under it that opens every gadget.
 */
@Composable
fun BoxScope.WheelMenu(model: AppViewModel, open: OpenBook, state: ViewerState, export: () -> Unit) {
    val session = open.session
    var choosing by remember { mutableStateOf(false) }
    if (choosing) SideChooser(model) { choosing = false }
    if (!session.wheel) return

    var all by remember { mutableStateOf(false) }
    val tiles = bookTiles(model, open, state, export) { choosing = true }.flatten()
    BackHandler { session.wheel = false }
    val shut = { session.wheel = false }

    val close = tr("Close the menu", "إغلاق القائمة")
    Box(
        Modifier.matchParentSize().background(Color.Black.copy(alpha = 0.4f))
            .semantics { contentDescription = close }
            .pointerInput(Unit) { detectTapGestures { shut() } },
    )
    BoxWithConstraints(Modifier.matchParentSize()) {
        // Wide enough for two rings, and never wider than the glass.
        val wide = minOf(maxWidth - 12.dp, 372.dp, maxOf(300.dp, maxHeight - 180.dp))
        val narrow = minOf(maxWidth - 12.dp, 264.dp)
        val drop = remember { Animatable(0.85f) }
        LaunchedEffect(Unit) { drop.animateTo(1f, tween(140, easing = EaseOut)) }
        val corner = if (LocalLayoutDirection.current == LayoutDirection.Rtl) 0f else 1f
        Column(
            Modifier.align(Alignment.TopEnd).padding(6.dp)
                .graphicsLayer {
                    scaleX = drop.value
                    scaleY = drop.value
                    transformOrigin = TransformOrigin(corner, 0f)
                }
                .pointerInput(Unit) { detectTapGestures { shut() } }
                .verticalScroll(rememberScrollState()),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            if (all) {
                val rings = tiles.filter { it.id !in TRAY }
                Wheel(model, wide, listOf(rings.take(INNER), rings.drop(INNER)), shut)
                Tray(model, TRAY.mapNotNull { id -> tiles.firstOrNull { it.id == id } }, wide, shut)
            } else {
                val chosen = MenuPins.read(model.settings.circle, MenuPins.CIRCLE).map { id -> tiles.firstOrNull { it.id == id } }
                val six = List(MenuPins.CIRCLE) { chosen.getOrNull(it) }
                Wheel(model, narrow, listOf(six), shut) { all = true }
            }
            PaperTag(all) { all = !all }
            if (all) Text(
                model.circleFull?.let { tr(it.first, it.second) }
                    ?: tr("Hold a button: circle (6) or keep outside (3).", "اضغط مطولاً: الدائرة (6) أو بالخارج (3)."),
                Modifier.padding(top = 8.dp).widthIn(max = wide).clip(RoundedCornerShape(12.dp)).background(NIGHT).padding(horizontal = 12.dp, vertical = 6.dp),
                color = CHALK, fontSize = 12.sp, textAlign = TextAlign.Center,
            )
        }
    }
}

/**
 * A dark disc with the logo in the middle. One ring is the six chosen places; two rings hold
 * everything. [empty] is what a free place does.
 */
@Composable
private fun Wheel(model: AppViewModel, across: Dp, rings: List<List<Tile?>>, shut: () -> Unit, empty: () -> Unit = {}) {
    val half = across.value / 2
    val two = rings.size > 1
    val hub = half * if (two) 0.26f else 0.34f
    // Where each ring's buttons sit, and where its dividing lines start and end.
    val middles = if (two) listOf(half * 0.45f, half * 0.79f) else listOf((hub + half) / 2 - 2f)
    val edges = if (two) listOf(hub to half * 0.62f, half * 0.62f to half - 7f) else listOf(hub + 6f to half - 8f)
    val accent = MaterialTheme.colorScheme.primary

    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
        Box(
            Modifier.size(across).shadow(14.dp, CircleShape).clip(CircleShape)
                .background(Brush.radialGradient(listOf(NIGHT_TOP, NIGHT)))
                // A touch between buttons must not close the wheel.
                .pointerInput(Unit) { detectTapGestures { } },
        ) {
            Canvas(Modifier.matchParentSize()) {
                drawCircle(RIM.copy(alpha = 0.85f), size.width / 2 - 1.dp.toPx(), style = Stroke(2.dp.toPx()))
                drawCircle(accent.copy(alpha = 0.7f), size.width / 2 - 6.dp.toPx(), style = Stroke(1.dp.toPx()))
                rings.forEachIndexed { r, ring ->
                    val (from, to) = edges[r]
                    repeat(ring.size) { i ->
                        val angle = Math.toRadians(-90.0 + 360.0 / ring.size * (i + 0.5))
                        val way = Offset(cos(angle).toFloat(), sin(angle).toFloat())
                        drawLine(RIM.copy(alpha = 0.22f), center + way * from.dp.toPx(), center + way * to.dp.toPx(), 1.dp.toPx())
                    }
                }
                if (two) drawCircle(RIM.copy(alpha = 0.22f), edges[0].second.dp.toPx(), style = Stroke(1.dp.toPx()))
                drawCircle(Brush.radialGradient(listOf(accent.copy(alpha = 0.75f), Color.Transparent), center, (hub + 16).dp.toPx()), (hub + 16).dp.toPx())
                drawCircle(CHALK, hub.dp.toPx() - 3.dp.toPx())
                drawCircle(accent, hub.dp.toPx() - 3.dp.toPx(), style = Stroke(2.dp.toPx()))
            }
            val logo = (hub * 2.1f).dp
            Image(painterResource(R.drawable.ic_launcher_logo), "JoyfulNotes", Modifier.align(Alignment.Center).size(logo))
            rings.forEachIndexed { r, ring ->
                val wide = if (!two) 76f else if (r == 0) 54f else 60f
                val tall = if (two) 48f else 58f
                ring.forEachIndexed { i, tile ->
                    val angle = Math.toRadians(-90.0 + 360.0 / ring.size * i)
                    val x = half + middles[r] * cos(angle).toFloat() - wide / 2
                    val y = half + middles[r] * sin(angle).toFloat() - tall / 2
                    Box(Modifier.absoluteOffset(x.dp, y.dp).size(wide.dp, tall.dp), contentAlignment = Alignment.Center) {
                        if (tile != null) Gadget(model, tile, two, shut)
                        else {
                            val name = tr("Empty place", "مكان فارغ")
                            Box(
                                Modifier.size(38.dp).clip(CircleShape).border(1.dp, RIM.copy(alpha = 0.6f), CircleShape)
                                    .clickable(onClick = empty).semantics { contentDescription = name },
                                contentAlignment = Alignment.Center,
                            ) { Icon(InkIcons.Add, null, Modifier.size(18.dp), CHALK) }
                        }
                    }
                }
            }
        }
    }
}

/** The five that did not fit, in a shelf under the wheel. */
@Composable
private fun Tray(model: AppViewModel, tiles: List<Tile>, across: Dp, shut: () -> Unit) {
    Row(
        Modifier.padding(top = 6.dp).width(across).shadow(10.dp, RoundedCornerShape(18.dp))
            .clip(RoundedCornerShape(18.dp)).background(NIGHT)
            .border(1.dp, RIM.copy(alpha = 0.6f), RoundedCornerShape(18.dp))
            .pointerInput(Unit) { detectTapGestures { } }
            .padding(vertical = 6.dp, horizontal = 4.dp),
    ) {
        tiles.forEach { tile ->
            Box(Modifier.weight(1f).height(50.dp), contentAlignment = Alignment.Center) { Gadget(model, tile, true, shut) }
        }
    }
}

/** One button of the wheel. Holding it says where else it should be. */
@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun Gadget(model: AppViewModel, tile: Tile, small: Boolean, shut: () -> Unit) {
    val settings = model.settings
    var held by remember { mutableStateOf(false) }
    val pins = MenuPins.read(settings.pinned)
    val circle = MenuPins.read(settings.circle, MenuPins.CIRCLE)
    val tint = if (tile.on) MaterialTheme.colorScheme.primary else CHALK
    Column(
        Modifier.clip(RoundedCornerShape(14.dp))
            .combinedClickable(
                onLongClick = { held = true },
                onClick = {
                    // The grid is flipped through, so the wheel stays for the result to be seen.
                    if (tile.id != "grid") shut()
                    tile.action()
                },
            )
            .semantics(mergeDescendants = true) { contentDescription = tile.label }
            .padding(2.dp),
        Arrangement.spacedBy(2.dp), Alignment.CenterHorizontally,
    ) {
        Box {
            Icon(tile.icon, null, Modifier.size(if (small) 20.dp else 24.dp), tint)
            // A dot marks the ones that are also in the circle or outside.
            if (small && (tile.id in pins || tile.id in circle)) {
                Box(Modifier.align(Alignment.TopEnd).absoluteOffset(5.dp, (-2).dp).size(5.dp).clip(CircleShape).background(MaterialTheme.colorScheme.primary))
            }
        }
        Text(
            tile.label, color = tint, fontSize = if (small) 9.sp else 11.sp, lineHeight = if (small) 10.sp else 12.sp,
            maxLines = 2, overflow = TextOverflow.Ellipsis, textAlign = TextAlign.Center,
        )
        DropdownMenu(held, { held = false }) {
            val noRoom = "The circle already holds six." to "في الدائرة ستة أزرار بالفعل."
            val noMore = "Three buttons are already outside." to "هناك ثلاثة أزرار بالخارج بالفعل."
            DropdownMenuItem(
                { Text(if (tile.id in circle) tr("Take out of the circle", "إزالة من الدائرة") else tr("Put in the circle", "أضف إلى الدائرة")) },
                {
                    val next = MenuPins.toggle(settings.circle, tile.id, MenuPins.CIRCLE)
                    model.circleFull = if (next == null) noRoom else null
                    if (next != null) settings.circle = next
                    held = false
                },
            )
            DropdownMenuItem(
                { Text(if (tile.id in pins) tr("Take back inside", "إعادة إلى القائمة") else tr("Keep outside", "إبقاء بالخارج")) },
                {
                    val next = MenuPins.toggle(settings.pinned, tile.id)
                    model.circleFull = if (next == null) noMore else null
                    if (next != null) settings.pinned = next
                    held = false
                },
            )
        }
    }
}

/** A slip of paper on a thread, saying there is more. */
@Composable
private fun PaperTag(open: Boolean, click: () -> Unit) {
    val name = if (open) tr("Fewer", "أقل") else tr("More", "المزيد")
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Box(Modifier.width(1.5.dp).height(14.dp).background(PAPER))
        Column(
            Modifier.rotate(-3f).shadow(6.dp, RoundedCornerShape(4.dp)).clip(RoundedCornerShape(4.dp))
                .background(PAPER).clickable(onClick = click)
                .semantics(mergeDescendants = true) { contentDescription = name }
                .padding(horizontal = 26.dp, vertical = 5.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Box(Modifier.size(6.dp).clip(CircleShape).background(PAPER_INK.copy(alpha = 0.55f)))
            Text("$name ${if (open) "⌃" else "⌄"}", fontFamily = FontFamily.Cursive, fontSize = 22.sp, color = PAPER_INK)
        }
    }
}
