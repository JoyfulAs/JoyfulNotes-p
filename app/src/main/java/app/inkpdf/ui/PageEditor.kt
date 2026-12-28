package app.inkpdf.ui

import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.foundation.layout.height
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.awaitLongPressOrCancellation
import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.key
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.changedToUp
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.selected
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.inkpdf.AppViewModel
import app.inkpdf.OpenBook
import app.inkpdf.model.PageOp
import app.inkpdf.model.PageRef
import app.inkpdf.model.Pages
import app.inkpdf.pdf.Priority
import app.inkpdf.render.Painter
import kotlinx.coroutines.launch

/**
 * PDF page manager. Original/imported pages are protected; only pages created here can be deleted
 * or have their paper template changed.
 */
@OptIn(ExperimentalFoundationApi::class, ExperimentalLayoutApi::class, ExperimentalMaterial3Api::class)
@Composable
fun PageEditor(model: AppViewModel, open: OpenBook, close: () -> Unit, pickPage: (Int) -> Unit) {
    val count = open.doc.pageCount.coerceAtLeast(1)
    val selected = model.page.coerceIn(0, count - 1)
    var confirmDelete by remember(open) { mutableStateOf<Int?>(null) }
    var paperEditor by remember(open) { mutableStateOf(false) }
    val plan = remember(open.book.plan, count) {
        open.book.plan.takeIf { it.isNotEmpty() }?.let(Pages::decode) ?: Pages.original(count)
    }
    val selectedCanDelete = Pages.canDelete(plan, selected)
    val selectedCanStyle = Pages.canStyle(plan, selected)
    val adder = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) {
        if (it != null) model.addPdfPages(selected + 1, it)
    }

    fun templateFor(index: Int, source: String = PageRef.BLANK): PageRef {
        val current = plan.getOrNull(index)
        return if (current != null && current.source in PageRef.PAPERS) {
            current.copy(source = source, turn = 0, backgroundArgb = 0xFFFFFF)
        } else PageRef(source, backgroundArgb = 0xFFFFFF)
    }

    ModalBottomSheet(
        onDismissRequest = close, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        sheetMaxWidth = PAGES_WIDTH,
    ) {
        Column(Modifier.fillMaxWidth().fillMaxHeight(0.82f)) {
            Row(Modifier.fillMaxWidth().height(56.dp), verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = close) { Icon(InkIcons.Close, tr("Close page controls", "إغلاق أدوات الصفحات")) }
                Text(tr("Edit pages", "تحرير الصفحات"), Modifier.weight(1f), fontWeight = FontWeight.SemiBold, fontSize = 20.sp)
                Text(
                    tr("Page ", "صفحة ") + "${selected + 1} / $count", Modifier.padding(end = 16.dp),
                    color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 14.sp,
                )
            }
            Text(
                tr("Tap a page to choose it, then use the buttons below. Hold and drag to move it.", "اضغط صفحة لاختيارها ثم استخدم الأزرار. اضغط مطولًا واسحب لنقلها."),
                Modifier.padding(horizontal = 16.dp),
                color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 13.sp,
            )
            Thumbnails(
                Modifier.weight(1f), model, open, selected, confirmDelete,
                {
                    confirmDelete = null
                    pickPage(it)
                },
                { index -> if (Pages.canDelete(plan, index)) confirmDelete = index },
                { from, to -> model.editPages(PageOp.Move(from, to)) },
                { index -> Pages.canDelete(plan, index) },
            )
            Row(Modifier.fillMaxWidth().padding(start = 16.dp, end = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f).padding(vertical = 8.dp)) {
                    Text(
                        tr("Page ${selected + 1} selected", "الصفحة ${selected + 1} مختارة"),
                        fontWeight = FontWeight.SemiBold, fontSize = 15.sp,
                    )
                    Text(
                        if (selectedCanDelete) tr("Added by you. It can be moved, turned or deleted.", "أضفتها أنت. يمكن نقلها وتدويرها وحذفها.")
                        else tr("From your PDF. It can be moved and turned, not deleted.", "من ملفك. يمكن نقلها وتدويرها دون حذفها."),
                        fontSize = 12.sp, lineHeight = 16.sp, color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                val mirrored = LocalLayoutDirection.current == LayoutDirection.Rtl
                IconButton(
                    { model.editPages(PageOp.Move(selected, selected - 1)) }, enabled = !model.busy && selected > 0,
                ) { Icon(if (mirrored) InkIcons.Right else InkIcons.Left, tr("Move page earlier", "قدّم الصفحة")) }
                IconButton(
                    { model.editPages(PageOp.Move(selected, selected + 1)) }, enabled = !model.busy && selected < count - 1,
                ) { Icon(if (mirrored) InkIcons.Left else InkIcons.Right, tr("Move page later", "أخّر الصفحة")) }
            }
            val armed = selectedCanDelete && confirmDelete == selected
            if (armed) Explain(pageGoes(selected), Modifier.align(Alignment.CenterHorizontally).padding(horizontal = 16.dp, vertical = 8.dp))
            Surface(color = MaterialTheme.colorScheme.surfaceVariant) {
                Row(Modifier.fillMaxWidth().padding(vertical = 4.dp)) {
                    val free = !model.busy
                    @Composable
                    fun action(icon: ImageVector, name: String, color: Color = MaterialTheme.colorScheme.onSurface, click: () -> Unit) {
                        val tint = color.copy(alpha = if (free) 1f else 0.38f)
                        Column(
                            Modifier.weight(1f).clickable(free, onClick = click).padding(vertical = 8.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            Icon(icon, null, Modifier.size(24.dp), tint)
                            Text(name, color = tint, fontSize = 11.sp, textAlign = TextAlign.Center, maxLines = 2, lineHeight = 13.sp)
                        }
                    }
                    action(InkIcons.RotateLeft, tr("Turn left", "تدوير لليسار")) { model.editPages(PageOp.Rotate(selected, false)) }
                    action(InkIcons.RotateRight, tr("Turn right", "تدوير لليمين")) { model.editPages(PageOp.Rotate(selected, true)) }
                    action(InkIcons.Add, tr("Add page", "إضافة صفحة")) {
                        model.editPages(PageOp.Add(selected + 1, listOf(templateFor(selected))))
                    }
                    action(InkIcons.File, tr("Insert PDF", "إدراج PDF")) { adder.launch(arrayOf("application/pdf")) }
                    // Only for pages added here: pages of the original PDF are protected.
                    if (selectedCanStyle) action(InkIcons.Note, tr("Paper", "الورق")) { paperEditor = true }
                    if (selectedCanDelete) action(
                        InkIcons.Trash, if (armed) tr("Confirm?", "تأكيد؟") else tr("Delete", "حذف"),
                        if (armed) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurface,
                    ) {
                        if (!armed) confirmDelete = selected
                        else {
                            confirmDelete = null
                            model.editPages(PageOp.Delete(selected))
                        }
                    }
                }
            }
        }
    }

    if (paperEditor && selectedCanStyle) {
        val selectedRef = plan[selected]
        var template by remember(selected, open.book.plan) { mutableStateOf(selectedRef.source) }
        var color by remember(selected, open.book.plan) { mutableIntStateOf(selectedRef.backgroundArgb) }
        val presets = listOf(
            tr("White", "أبيض") to 0xFFFFFF,
            tr("Paper", "ورقي") to 0xFAF6ED,
            tr("Cream", "كريمي") to 0xF3E4C8,
            tr("Yellow", "أصفر") to 0xFFF4CC,
            tr("Blue", "أزرق") to 0xE7F0FA,
            tr("Green", "أخضر") to 0xE7F2E5,
            tr("Pink", "وردي") to 0xF8E8EC,
            tr("Dark", "داكن") to 0x202124,
        )
        AlertDialog(
            onDismissRequest = { paperEditor = false },
            title = { Text(tr("Page paper", "ورق الصفحة")) },
            text = {
                Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FilterChip(template == PageRef.BLANK, { template = PageRef.BLANK }, { Text(tr("Blank", "فارغة")) })
                        FilterChip(template == PageRef.LINED, { template = PageRef.LINED }, { Text(tr("Lined", "مسطرة")) })
                        FilterChip(template == PageRef.GRID, { template = PageRef.GRID }, { Text(tr("Grid", "مربعات")) })
                        FilterChip(template == PageRef.DOTS, { template = PageRef.DOTS }, { Text(tr("Dots", "نقاط")) })
                    }
                    Text(tr("Choose a paper color", "اختر لون الورق"), fontWeight = FontWeight.SemiBold)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        presets.forEach { (name, value) ->
                            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                Box(Modifier.size(44.dp).clip(RoundedCornerShape(12.dp)).background(Color(0xFF000000.toInt() or value))
                                    .border(if (color == value) 3.dp else 1.dp,
                                        if (color == value) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant,
                                        RoundedCornerShape(12.dp)).clickable(role = Role.RadioButton) { color = value }
                                    .semantics {
                                        contentDescription = name
                                        this.selected = color == value
                                    },
                                    contentAlignment = Alignment.Center) {
                                    if (color == value) Icon(InkIcons.Check, null, tint = if (value == 0x202124) Color.White else Color.DarkGray)
                                }
                                Text(name, fontSize = 11.sp, maxLines = 1)
                            }
                        }
                    }
                    Text(tr("Custom color (optional)", "لون مخصص (اختياري)"), fontWeight = FontWeight.SemiBold)
                    ColorPicker(
                        selected = color,
                        onColorSelected = { color = it },
                    )
                }
            },
            confirmButton = {
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    TextButton(onClick = {
                        model.editPages(PageOp.Style(selected, template, color))
                        paperEditor = false
                    }) { Text(tr("This page", "هذه الصفحة")) }
                    TextButton(onClick = {
                        model.editPages(PageOp.StyleAll(template, color))
                        paperEditor = false
                    }) { Text(tr("All paper pages", "كل الصفحات الورقية")) }
                }
            },
            dismissButton = { TextButton(onClick = { paperEditor = false }) { Text(tr("Cancel", "إلغاء")) } },
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ColorPicker(selected: Int, onColorSelected: (Int) -> Unit) {
    // Store RGB only; PageRef validates colors as 24-bit RGB values.
    val hues = listOf(
        0xB71C1C to tr("Red", "أحمر"), 0xE65100 to tr("Orange", "برتقالي"), 0xF9A825 to tr("Amber", "كهرماني"),
        0x558B2F to tr("Olive green", "أخضر زيتوني"), 0x00897B to tr("Teal", "فيروزي"), 0x0277BD to tr("Ocean blue", "أزرق بحري"),
        0x3949AB to tr("Indigo", "نيلي"), 0x6A1B9A to tr("Purple", "بنفسجي"), 0xAD1457 to tr("Magenta", "أرجواني"),
        0x795548 to tr("Brown", "بني"), 0x757575 to tr("Gray", "رمادي"), 0x202124 to tr("Charcoal", "فحمي"),
    )
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        hues.forEach { (value, name) ->
            Box(Modifier.size(32.dp).clip(CircleShape).background(Color(0xFF000000.toInt() or value))
                .border(if (selected == value) 3.dp else 1.dp,
                    if (selected == value) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant,
                    CircleShape).clickable(role = Role.RadioButton) { onColorSelected(value) }
                .semantics {
                    contentDescription = name
                    this.selected = selected == value
                })
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun Thumbnails(
    modifier: Modifier,
    model: AppViewModel,
    open: OpenBook,
    selected: Int,
    deleteTarget: Int?,
    pick: (Int) -> Unit,
    longPress: (Int) -> Unit,
    move: (Int, Int) -> Unit,
    added: (Int) -> Boolean,
) {
    val grid = rememberLazyGridState(selected)
    val scope = rememberCoroutineScope()
    val bounds = remember(open) { mutableStateMapOf<Int, Rect>() }
    val images = remember(open) { mutableStateMapOf<Int, ImageBitmap>() }
    var origin by remember(open) { mutableStateOf(Offset.Zero) }
    var viewport by remember(open) { mutableStateOf(Offset.Zero) }
    var from by remember(open) { mutableIntStateOf(-1) }
    var over by remember(open) { mutableIntStateOf(-1) }

    fun nearest(at: Offset): Int {
        // Pointer positions are local to the grid; do not snap an out-of-bounds drop back to
        // whichever thumbnail happens to be nearest.
        if (at.x < 0f || at.y < 0f || at.x > viewport.x || at.y > viewport.y) return -1
        val point = at + origin
        return bounds.minByOrNull { (_, rect) ->
            val dx = point.x - rect.center.x
            val dy = point.y - rect.center.y
            dx * dx + dy * dy
        }?.key ?: -1
    }

    LazyVerticalGrid(
        pageColumns(),
        modifier.fillMaxWidth().onGloballyPositioned {
            origin = it.boundsInRoot().topLeft
            viewport = Offset(it.size.width.toFloat(), it.size.height.toFloat())
        }.pointerInput(open) {
            awaitEachGesture {
                val down = awaitFirstDown(requireUnconsumed = false)
                val press = awaitLongPressOrCancellation(down.id) ?: return@awaitEachGesture
                val at = press.position
                from = nearest(at).takeIf { index ->
                    index >= 0 && bounds[index]?.contains(at + origin) == true
                } ?: -1
                if (from < 0) return@awaitEachGesture
                over = from
                pick(from)
                var moved = false
                try {
                    while (true) {
                        // Initial pass: after a long press the thumbnail's own click must not
                        // swallow the release, or neither the drop nor the delete prompt happens.
                        val event = awaitPointerEvent(PointerEventPass.Initial)
                        val change = event.changes.firstOrNull { it.id == down.id } ?: break
                        val released = change.changedToUp()
                        val cancelled = !change.pressed && !released
                        event.changes.forEach { it.consume() }
                        if (cancelled) break
                        if ((change.position - at).getDistance() > viewConfiguration.touchSlop) moved = true
                        if (released) {
                            when {
                                !moved -> longPress(from)
                                over >= 0 && over != from -> move(from, over)
                                // A dragged page released outside the grid is cancelled, never deleted.
                            }
                            break
                        }
                        if (moved) {
                            over = nearest(change.position)
                            val edge = 72.dp.toPx()
                            when {
                                change.position.y < edge -> scope.launch { grid.scrollBy(-24f) }
                                change.position.y > viewport.y - edge -> scope.launch { grid.scrollBy(24f) }
                            }
                        }
                    }
                } finally {
                    from = -1
                    over = -1
                }
            }
        },
        state = grid,
        contentPadding = PaddingValues(12.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        items((0 until open.doc.pageCount).toList(), key = { it }) { index ->
            // Only visible thumbnail rectangles may be drop targets. Remove stale bounds when
            // LazyVerticalGrid disposes an item during scrolling.
            DisposableEffect(open, index) {
                onDispose { bounds.remove(index) }
            }
            // Keyed on the book: after an edit the same slot shows a different page.
            val image by key(open) { produceState<ImageBitmap?>(null, index) {
                if (value == null) {
                    value = open.doc.render(index, 360, Priority.THUMBNAIL)?.asImageBitmap()
                    value?.let { images[index] = it }
                    while (images.size > 48) {
                        val oldest = images.keys.firstOrNull { it != index } ?: break
                        images.remove(oldest)
                    }
                }
            } }
            val label = tr("Page ", "صفحة ") + (index + 1)
            val ring = when {
                index == over && from >= 0 && index != from -> MaterialTheme.colorScheme.tertiary
                deleteTarget == index -> MaterialTheme.colorScheme.error
                selected == index -> MaterialTheme.colorScheme.primary
                else -> Color.Transparent
            }
            Column(
                Modifier.onGloballyPositioned { bounds[index] = it.boundsInRoot() }
                    .alpha(if (index == from) 0.4f else 1f)
                    .clickable { pick(index) }
                    .semantics { contentDescription = label },
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Box(
                    Modifier.fillMaxWidth().aspectRatio(1f / open.doc.aspects[index])
                        .border(3.dp, ring).padding(3.dp).background(Color.White).withMarks { model.marks[index] },
                ) {
                    image?.let { Image(it, null, Modifier.fillMaxWidth()) }
                    if (selected == index) Box(
                        Modifier.align(Alignment.TopEnd).padding(4.dp).size(20.dp).clip(CircleShape)
                            .background(MaterialTheme.colorScheme.primary),
                        contentAlignment = Alignment.Center,
                    ) { Icon(InkIcons.Check, null, Modifier.size(14.dp), MaterialTheme.colorScheme.onPrimary) }
                }
                Text(
                    if (added(index)) "${index + 1} · " + tr("added", "مضافة") else "${index + 1}",
                    fontSize = 12.sp, maxLines = 1,
                    fontWeight = if (selected == index) FontWeight.Bold else FontWeight.Normal,
                    color = if (selected == index) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}
