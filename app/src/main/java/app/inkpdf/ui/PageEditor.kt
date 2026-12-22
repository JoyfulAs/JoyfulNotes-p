package app.inkpdf.ui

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
import androidx.compose.material3.ModalBottomSheetProperties
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.key
import androidx.compose.runtime.saveable.rememberSaveable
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
import androidx.compose.foundation.layout.heightIn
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
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ModalBottomSheet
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
    // Keep Arrange mode active while a successful edit replaces the OpenBook instance.
    var arranging by rememberSaveable { mutableStateOf(false) }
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

    // The sheet is its own window: Back has to be handled inside it.
    ModalBottomSheet(
        onDismissRequest = close,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        properties = ModalBottomSheetProperties(shouldDismissOnBackPress = !arranging),
    ) {
        BackHandler(enabled = arranging) { arranging = false }
        Column(
            Modifier.fillMaxWidth().padding(horizontal = 16.dp).padding(bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(tr("Edit pages", "تحرير الصفحات"), fontWeight = FontWeight.SemiBold, fontSize = 20.sp)
                    Text(tr("Page ", "صفحة ") + "${selected + 1} / $count",
                        color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 14.sp)
                }
                IconButton(onClick = close) { Icon(InkIcons.Close, tr("Close page controls", "إغلاق أدوات الصفحات")) }
            }
            Text(
                tr(
                    "Original PDF pages are protected. Only pages added in JoyfulNotes can be restyled or deleted.",
                    "صفحات PDF الأصلية محمية. يمكن تغيير شكل الصفحات المضافة في JoyfulNotes أو حذفها فقط.",
                ),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                fontSize = 12.sp,
                lineHeight = 17.sp,
            )
            if (arranging) {
                Thumbnails(
                    Modifier.weight(1f, fill = false),
                    model, open, selected, confirmDelete,
                    { pickPage(it) },
                    { index -> if (Pages.canDelete(plan, index)) confirmDelete = index },
                    { from, to ->
                    model.editPages(PageOp.Move(from, to))
                }, { index, right -> model.editPages(PageOp.Rotate(index, right)) })
                Text(tr("Hold and drag a page to move it. Tap a page to select it.",
                    "اضغط مطولًا واسحب الصفحة لنقلها. اضغط على صفحة لاختيارها."),
                    color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 12.sp)
                FilledTonalButton(onClick = { arranging = false }) { Text(tr("Done", "تم")) }
            } else {
                Column(
                    Modifier.fillMaxWidth().verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(14.dp),
                ) {
                    Surface(
                        shape = RoundedCornerShape(18.dp),
                        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.34f),
                    ) {
                        Column(
                            Modifier.fillMaxWidth().padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            SectionLabel(tr("Pages", "الصفحات"))
                            Text(
                                tr("Manage the document", "إدارة صفحات المستند"),
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                fontSize = 12.sp,
                            )
                            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                PageActionTile(
                                    InkIcons.Pages,
                                    tr("Arrange", "ترتيب"),
                                    tr("Move and manage pages", "نقل الصفحات وإدارتها"),
                                    Modifier.weight(1f),
                                    enabled = !model.busy,
                                ) { arranging = true }
                                PageActionTile(
                                    InkIcons.Add,
                                    tr("Add blank page", "إضافة صفحة فارغة"),
                                    tr("Add after this page", "بعد الصفحة الحالية"),
                                    Modifier.weight(1f),
                                    enabled = !model.busy,
                                ) {
                                    model.editPages(PageOp.Add(selected + 1, listOf(templateFor(selected))))
                                }
                            }
                            PageActionTile(
                                InkIcons.File,
                                tr("Insert PDF", "إدراج PDF"),
                                tr("Add pages from another PDF", "إضافة صفحات من ملف PDF آخر"),
                                Modifier.fillMaxWidth(),
                                enabled = !model.busy,
                            ) { adder.launch(arrayOf("application/pdf")) }
                        }
                    }

                    Surface(
                        shape = RoundedCornerShape(18.dp),
                        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.34f),
                    ) {
                        Column(
                            Modifier.fillMaxWidth().padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            SectionLabel(tr("This page", "هذه الصفحة"))
                            Text(
                                tr("Page ", "صفحة ") + "${selected + 1} / $count",
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                fontSize = 12.sp,
                            )
                            // Rotation is available for every PDF page, including original pages.
                            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                PageActionTile(
                                    InkIcons.Undo,
                                    tr("Turn left", "تدوير لليسار"),
                                    tr("90° counterclockwise", "٩٠° عكس عقارب الساعة"),
                                    Modifier.weight(1f),
                                    enabled = !model.busy,
                                ) { model.editPages(PageOp.Rotate(selected, false)) }
                                PageActionTile(
                                    InkIcons.Redo,
                                    tr("Turn right", "تدوير لليمين"),
                                    tr("90° clockwise", "٩٠° مع عقارب الساعة"),
                                    Modifier.weight(1f),
                                    enabled = !model.busy,
                                ) { model.editPages(PageOp.Rotate(selected, true)) }
                            }
                            if (selectedCanStyle || selectedCanDelete) {
                                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                    if (selectedCanStyle) {
                                        PageActionTile(
                                            InkIcons.Note,
                                            tr("Paper", "الورق"),
                                            tr("Change style and color", "تغيير شكل الورق ولونه"),
                                            Modifier.weight(1f),
                                            enabled = !model.busy,
                                        ) { paperEditor = true }
                                    }
                                    if (selectedCanDelete) {
                                        PageActionTile(
                                            InkIcons.Close,
                                            tr("Delete added page", "حذف الصفحة المضافة"),
                                            tr("Only pages added here", "للصفحات المضافة فقط"),
                                            Modifier.weight(1f),
                                            enabled = !model.busy,
                                            danger = true,
                                        ) { confirmDelete = selected }
                                    }
                                }
                            }
                        }
                    }

                    if (model.busy) {
                        Text(
                            tr("Saving changes…", "جارٍ حفظ التغييرات…"),
                            color = MaterialTheme.colorScheme.primary,
                            fontSize = 13.sp,
                        )
                    }
                }
            }
        }
    }

    confirmDelete?.let { index ->
        AlertDialog(onDismissRequest = { confirmDelete = null },
            title = { Text(tr("Delete added page ${index + 1}?", "حذف الصفحة المضافة ${index + 1}؟")) },
            text = {
                Text(
                    tr(
                        "Only this page will be removed. Original PDF pages are protected.",
                        "ستُحذف هذه الصفحة فقط. صفحات PDF الأصلية محمية.",
                    ),
                )
            },
            confirmButton = { TextButton(onClick = {
                confirmDelete = null
                model.editPages(PageOp.Delete(index))
            }) { Text(tr("Delete page", "حذف الصفحة")) } },
            dismissButton = { TextButton(onClick = { confirmDelete = null }) { Text(tr("Cancel", "إلغاء")) } })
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
                                        if (color == value) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline,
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

@Composable
private fun SectionLabel(text: String) {
    Text(
        text, Modifier.padding(start = 4.dp, top = 4.dp), fontSize = 12.sp, fontWeight = FontWeight.SemiBold,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
}

/** A compact, touch-friendly tile for one page-management action. */
@Composable
private fun PageActionTile(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    title: String,
    detail: String,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    danger: Boolean = false,
    click: () -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    val tint = if (danger) colors.error else colors.primary
    Surface(
        modifier = modifier.heightIn(min = 112.dp).clip(RoundedCornerShape(16.dp))
            .clickable(enabled = enabled, onClick = click),
        shape = RoundedCornerShape(16.dp),
        color = if (danger) colors.errorContainer.copy(alpha = 0.52f)
            else colors.surface.copy(alpha = if (enabled) 1f else 0.58f),
        tonalElevation = if (enabled) 1.dp else 0.dp,
    ) {
        Column(
            Modifier.fillMaxWidth().padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(7.dp),
        ) {
            Box(
                Modifier.size(34.dp).clip(RoundedCornerShape(11.dp))
                    .background((if (danger) colors.error else colors.primary).copy(alpha = 0.12f)),
                contentAlignment = Alignment.Center,
            ) {
                Icon(icon, null, tint = tint.copy(alpha = if (enabled) 1f else 0.38f))
            }
            Text(
                title,
                fontSize = 14.sp,
                fontWeight = FontWeight.SemiBold,
                color = (if (danger) colors.error else colors.onSurface).copy(alpha = if (enabled) 1f else 0.38f),
            )
            Text(
                detail,
                fontSize = 11.sp,
                lineHeight = 14.sp,
                color = colors.onSurfaceVariant.copy(alpha = if (enabled) 1f else 0.38f),
            )
        }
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
                    if (selected == value) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline,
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
    rotate: (Int, Boolean) -> Unit,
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
        GridCells.Adaptive(104.dp),
        modifier.fillMaxWidth().heightIn(max = 420.dp).onGloballyPositioned {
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
                    value = open.doc.render(index, 160, Priority.THUMBNAIL)?.asImageBitmap()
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
                        .border(3.dp, ring).padding(3.dp).background(Color.White).drawWithContent {
                            drawContent()
                            val marks = model.marks[index]
                            if (marks != null && !marks.isEmpty) {
                                drawIntoCanvas { canvas ->
                                    canvas.nativeCanvas.save()
                                    canvas.nativeCanvas.clipRect(0f, 0f, size.width, size.height)
                                    Painter.marks(canvas.nativeCanvas, marks, size.width)
                                    canvas.nativeCanvas.restore()
                                }
                            }
                        },
                ) {
                    image?.let { Image(it, null, Modifier.fillMaxWidth()) }
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text((index + 1).toString(), fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    IconButton(onClick = { rotate(index, false) }, modifier = Modifier.size(28.dp)) {
                        Icon(InkIcons.Left, tr("Turn page left", "تدوير الصفحة يسارًا"), Modifier.size(16.dp))
                    }
                    IconButton(onClick = { rotate(index, true) }, modifier = Modifier.size(28.dp)) {
                        Icon(InkIcons.Right, tr("Turn page right", "تدوير الصفحة يمينًا"), Modifier.size(16.dp))
                    }
                }
            }
        }
    }
}
