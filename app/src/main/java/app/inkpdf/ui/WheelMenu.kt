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
import androidx.compose.foundation.layout.requiredSize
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
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.material3.ripple
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.heightIn
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.foundation.layout.Spacer
import app.inkpdf.AppViewModel
import app.inkpdf.OpenBook
import app.inkpdf.R
import app.inkpdf.model.MenuPins
import kotlin.math.cos
import kotlin.math.sin

// One night-blue surface for the wheel and everything that hangs from it, in both themes.
private val NIGHT = Color(0xFF181D2B)
private val EDGE = Color(0x24FFFFFF)
private val CHALK = Color(0xFFF2F4FA)
private val FAINT = Color(0xFFB4BCD0)

/** The tools kept in the tray under the wide wheel: the ones that open a page of the calculator. */
private val TRAY = listOf("graph", "convert", "solve", "stats", "matrix")

/** The first ring of the wide wheel; everything else goes round the outside of it. */
private val INNER = 7

/**
 * The three dots' wheel. It drops from the dots and stays there: six chosen buttons round the logo,
 * with a button under it that opens every gadget.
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
        Modifier.matchParentSize().background(Color.Black.copy(alpha = 0.5f))
            .semantics { contentDescription = close }
            .pointerInput(Unit) { detectTapGestures { shut() } },
    )
    BoxWithConstraints(Modifier.matchParentSize()) {
        // Wide enough for two rings, and never wider than the glass.
        val wide = minOf(maxWidth - 12.dp, 372.dp, maxOf(300.dp, maxHeight - 180.dp))
        val narrow = minOf(maxWidth - 24.dp, 272.dp)
        val drop = remember { Animatable(0f) }
        LaunchedEffect(Unit) { drop.animateTo(1f, tween(180, easing = EaseOut)) }
        val corner = if (LocalLayoutDirection.current == LayoutDirection.Rtl) 0f else 1f
        Column(
            Modifier.align(Alignment.TopEnd)
                .graphicsLayer {
                    alpha = drop.value
                    scaleX = 0.9f + 0.1f * drop.value
                    scaleY = 0.9f + 0.1f * drop.value
                    transformOrigin = TransformOrigin(corner, 0f)
                }
                .pointerInput(Unit) { detectTapGestures { shut() } }
                .verticalScroll(rememberScrollState())
                // Inside the scroll, so the shadows are not cut off at its edge.
                .padding(10.dp),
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
            MoreButton(all) { all = !all }
            if (all) Text(
                model.circleFull?.let { tr(it.first, it.second) }
                    ?: tr("Hold a button to move it into the circle or keep it outside.", "اضغط مطولاً على زر لنقله إلى الدائرة أو إبقائه بالخارج."),
                Modifier.padding(top = 8.dp).widthIn(max = wide).clip(RoundedCornerShape(12.dp)).background(NIGHT).padding(horizontal = 14.dp, vertical = 8.dp),
                color = FAINT, fontSize = 12.sp, lineHeight = 16.sp, textAlign = TextAlign.Center,
            )
        }
    }
}

/**
 * A plain dark disc with the logo in the middle. One ring is the six chosen places; two rings hold
 * everything. [empty] is what a free place does.
 */
@Composable
private fun Wheel(model: AppViewModel, across: Dp, rings: List<List<Tile?>>, shut: () -> Unit, empty: () -> Unit = {}) {
    val half = across.value / 2
    val two = rings.size > 1
    val hub = half * if (two) 0.22f else 0.27f
    // Where each ring's buttons sit.
    val middles = if (two) listOf(half * 0.44f, half * 0.80f) else listOf(half * 0.66f)

    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
        Box(
            Modifier.size(across).shadow(16.dp, CircleShape).clip(CircleShape).background(NIGHT)
                .border(1.dp, EDGE, CircleShape)
                // A touch between buttons must not close the wheel.
                .pointerInput(Unit) { detectTapGestures { } },
        ) {
            if (two) Canvas(Modifier.matchParentSize()) {
                drawCircle(EDGE, (half * 0.62f).dp.toPx(), style = Stroke(1.dp.toPx()))
            }
            // The logo's drawing sits off the middle of its own square; nudge it back.
            val logo = hub * 2.3f
            Box(
                Modifier.align(Alignment.Center).size((hub * 2).dp).clip(CircleShape).background(CHALK),
                contentAlignment = Alignment.Center,
            ) {
                Image(
                    painterResource(R.drawable.ic_launcher_logo), "JoyfulNotes",
                    Modifier.requiredSize(logo.dp).offset((-logo * 4.9f / 108).dp, (logo * 2.6f / 108).dp),
                )
            }
            rings.forEachIndexed { r, ring ->
                val wide = if (!two) 76f else if (r == 0) 54f else 58f
                val tall = if (two) 50f else 64f
                ring.forEachIndexed { i, tile ->
                    val angle = Math.toRadians(-90.0 + 360.0 / ring.size * i)
                    val x = half + middles[r] * cos(angle).toFloat() - wide / 2
                    val y = half + middles[r] * sin(angle).toFloat() - tall / 2
                    Box(Modifier.absoluteOffset(x.dp, y.dp).size(wide.dp, tall.dp), contentAlignment = Alignment.Center) {
                        if (tile != null) Gadget(model, tile, two, shut)
                        else EmptyPlace(empty)
                    }
                }
            }
        }
    }
}

/** A free place in the circle: a dashed ring asking to be filled. */
@Composable
private fun EmptyPlace(click: () -> Unit) {
    val name = tr("Empty place", "مكان فارغ")
    Box(
        Modifier.size(44.dp).clip(CircleShape).clickable(onClick = click).semantics { contentDescription = name },
        contentAlignment = Alignment.Center,
    ) {
        Canvas(Modifier.matchParentSize()) {
            val dash = PathEffect.dashPathEffect(floatArrayOf(4.dp.toPx(), 4.dp.toPx()))
            drawCircle(FAINT, size.width / 2 - 2.dp.toPx(), style = Stroke(1.dp.toPx(), pathEffect = dash))
        }
        Icon(InkIcons.Add, null, Modifier.size(18.dp), FAINT)
    }
}

/** The five that did not fit, in a shelf under the wheel. */
@Composable
private fun Tray(model: AppViewModel, tiles: List<Tile>, across: Dp, shut: () -> Unit) {
    Row(
        Modifier.padding(top = 8.dp).width(across).shadow(12.dp, RoundedCornerShape(24.dp))
            .clip(RoundedCornerShape(24.dp)).background(NIGHT)
            .border(1.dp, EDGE, RoundedCornerShape(24.dp))
            .pointerInput(Unit) { detectTapGestures { } }
            .padding(vertical = 6.dp, horizontal = 6.dp),
    ) {
        tiles.forEach { tile ->
            Box(Modifier.weight(1f).height(52.dp), contentAlignment = Alignment.Center) { Gadget(model, tile, true, shut) }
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
    val source = remember { MutableInteractionSource() }
    Column(
        Modifier.pressScale(source).clip(RoundedCornerShape(16.dp))
            .combinedClickable(
                interactionSource = source,
                indication = ripple(color = CHALK),
                onLongClick = { held = true },
                onClick = {
                    // The grid is flipped through, so the wheel stays for the result to be seen.
                    if (tile.id != "grid") shut()
                    tile.action()
                },
            )
            .semantics(mergeDescendants = true) { contentDescription = tile.label }
            .padding(horizontal = 2.dp),
        Arrangement.spacedBy(2.dp), Alignment.CenterHorizontally,
    ) {
        // A switched-on tool sits in a filled pill, so it reads without relying on colour of a thin line.
        Box(
            Modifier.size(if (small) 34.dp else 40.dp, if (small) 24.dp else 30.dp)
                .clip(CircleShape).background(if (tile.on) MaterialTheme.colorScheme.primary else Color.Transparent),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                tile.icon, null, Modifier.size(if (small) 20.dp else 24.dp),
                if (tile.on) MaterialTheme.colorScheme.onPrimary else CHALK,
            )
            // A dot marks the ones that are also in the circle or outside.
            if (small && (tile.id in pins || tile.id in circle)) {
                Box(Modifier.align(Alignment.TopEnd).size(5.dp).clip(CircleShape).background(FAINT))
            }
        }
        Text(
            tile.label, color = CHALK, fontSize = if (small) 9.5.sp else 11.5.sp, lineHeight = if (small) 11.sp else 13.sp,
            maxLines = 2, overflow = TextOverflow.Ellipsis, textAlign = TextAlign.Center,
        )
        DropdownMenu(held, { held = false }) {
            val noRoom = "The circle already holds six." to "في الدائرة ستة أزرار بالفعل."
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
                    // There is room for one, so choosing another takes its place.
                    settings.pinned = if (tile.id in pins) "" else tile.id
                    model.circleFull = null
                    held = false
                },
            )
        }
    }
}

/** Opens every gadget, or goes back to the six. */
@Composable
private fun MoreButton(open: Boolean, click: () -> Unit) {
    val name = if (open) tr("Fewer", "أقل") else tr("More", "المزيد")
    val source = remember { MutableInteractionSource() }
    Row(
        Modifier.padding(top = 10.dp).pressScale(source).shadow(8.dp, CircleShape).clip(CircleShape)
            .background(NIGHT).border(1.dp, EDGE, CircleShape)
            .clickable(source, ripple(color = CHALK), onClick = click)
            .semantics(mergeDescendants = true) { contentDescription = name }
            .heightIn(min = 44.dp).padding(start = 22.dp, end = 16.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(name, color = CHALK, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
        Spacer(Modifier.width(6.dp))
        Icon(if (open) InkIcons.Up else InkIcons.Down, null, Modifier.size(18.dp), CHALK)
    }
}
