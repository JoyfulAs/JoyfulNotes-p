package app.inkpdf.ui

import androidx.compose.foundation.layout.Column
import app.inkpdf.model.NightPage
import app.inkpdf.render.Fonts
import app.inkpdf.model.NoteFont
import androidx.compose.ui.window.PopupProperties
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.DropdownMenu
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.height
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.absoluteOffset
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.AbsoluteAlignment
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.OffsetMapping
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.input.TransformedText
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.inkpdf.AppViewModel
import app.inkpdf.model.ListKind
import app.inkpdf.model.Note
import app.inkpdf.model.NoteType
import app.inkpdf.model.Run
import app.inkpdf.model.TextStyleBits
import app.inkpdf.model.Typing
import app.inkpdf.model.Writing
import kotlin.math.roundToInt

/** A piece of typed writing that is being written straight onto a page. */
class Composing(val page: Int, note: Note) {
    var note by mutableStateOf(note)
    var selection by mutableStateOf(TextRange(note.text.length))

    /** What the keyboard is still putting together; dropping it breaks suggestions and Arabic input. */
    var composition by mutableStateOf<TextRange?>(null)

    /** The style the next typed letter takes. */
    var bits by mutableIntStateOf(0)

    fun writing() = Writing(note.text, note.runs, selection.start, selection.end)

    fun take(w: Writing) {
        note = note.copy(text = w.text, runs = w.runs)
        selection = TextRange(w.start, w.end)
        composition = null
    }

    fun typed(value: TextFieldValue) {
        val old = writing()
        val range = value.selection
        if (value.text == note.text) {
            composition = value.composition
            if (range != selection) {
                selection = range
                bits = Typing.styleAt(writing())
            }
            return
        }
        val runs = Typing.restyle(note.text, value.text, note.runs, bits, range.end)
        val next = Typing.carryOn(old, Writing(value.text, runs, range.start, range.end))
        take(next)
        // Unless a list marker was added or removed, the keyboard may carry on where it was.
        if (next.text == value.text) composition = value.composition
    }

    /** Bold and the like: on the selection, or for what is typed next. */
    fun style(bit: Int) {
        if (selection.collapsed) bits = bits xor bit
        else take(Typing.toggle(writing(), bit))
    }

    fun active(bit: Int) = if (selection.collapsed) bits and bit != 0 else {
        val all = Typing.spread(note.runs, note.text.length)
        (selection.min until selection.max).all { all[it] and bit != 0 }
    }
}

private class Look(private val runs: List<Run>) : VisualTransformation {
    override fun filter(text: AnnotatedString): TransformedText {
        val styled = AnnotatedString.Builder(text)
        var at = 0
        for (run in runs) {
            val to = minOf(text.length, at + run.length)
            if (to > at && run.bits != 0) {
                fun has(bit: Int) = run.bits and bit != 0
                val lines = listOfNotNull(
                    TextDecoration.Underline.takeIf { has(TextStyleBits.UNDERLINE) },
                    TextDecoration.LineThrough.takeIf { has(TextStyleBits.STRIKE) },
                )
                styled.addStyle(
                    SpanStyle(
                        fontWeight = if (has(TextStyleBits.BOLD)) FontWeight.Bold else null,
                        fontStyle = if (has(TextStyleBits.ITALIC)) FontStyle.Italic else null,
                        textDecoration = if (lines.isEmpty()) null else TextDecoration.combine(lines),
                        background = if (has(TextStyleBits.MARK)) Color(0x99FFE94A) else Color.Unspecified,
                    ),
                    at, to,
                )
            }
            at = to
        }
        return TransformedText(styled.toAnnotatedString(), OffsetMapping.Identity)
    }
}

private fun nightly(color: Int, night: Boolean) = if (night) NightPage.of(color) else color

/** The text box on the page itself, with grips to move it and to make it wider. */
@Composable
fun TypingBox(composing: Composing, state: ViewerState, night: Boolean = false) {
    val note = composing.note
    val box = state.boxes.getOrNull(composing.page) ?: return
    val density = LocalDensity.current
    val width = box.width * state.scale
    val left = state.x + box.left * state.scale + note.x * width
    val top = state.y + box.top * state.scale + note.y * width
    val sticky = note.type == NoteType.STICKY
    val pad = if (sticky) note.size * width * 0.5f else 0f
    val focus = remember(composing) { FocusRequester() }
    val scale by rememberUpdatedState(width)
    LaunchedEffect(composing) { focus.requestFocus() }
    // Zoom in on the box and keep its outline above the keyboard, so the words are easy to read.
    val covered = with(density) { 64.dp.toPx() }
    var tall by remember(composing) { mutableIntStateOf(0) }
    LaunchedEffect(composing, state.size, state.boxes) {
        val n = composing.note
        state.focusTyping(composing.page, n.x, n.y, n.w, tall.toFloat(), covered)
    }
    LaunchedEffect(composing, tall) {
        val bottom = state.y + box.top * state.scale + composing.note.y * box.width * state.scale + tall
        state.lift(bottom - (state.size.height - covered))
    }
    DisposableEffect(composing) { onDispose { state.endTyping() } }
    val label = with(density) { tr("Writing on the page", "الكتابة على الصفحة") }
    Box(Modifier.fillMaxSize(), contentAlignment = AbsoluteAlignment.TopLeft) {
    Box(Modifier.absoluteOffset { IntOffset(left.roundToInt(), top.roundToInt()) }) {
        val size = note.size * width
        BasicTextField(
            value = TextFieldValue(note.text, composing.selection, composing.composition),
            onValueChange = composing::typed,
            modifier = Modifier
                .width(with(density) { (note.w * width).toDp() })
                .onSizeChanged { tall = it.height }
                .graphicsLayer { rotationZ = note.angle }
                .background(if (sticky) rgb(nightly(0xFFE97A, night)) else Color.Transparent, RoundedCornerShape(4.dp))
                .border(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.3f), RoundedCornerShape(6.dp))
                .padding(with(density) { pad.toDp() })
                .focusRequester(focus)
                .semantics { contentDescription = label },
            textStyle = TextStyle(
                color = rgb(nightly(if (sticky) 0x161823 else note.color, night)),
                fontSize = with(density) { size.toSp() },
                textDirection = TextDirection.Content,
                fontFamily = if (note.font == 0) null else FontFamily(Fonts.typeface(note.font)),
                textAlign = when (note.align) {
                    1 -> TextAlign.Center
                    2 -> TextAlign.End
                    else -> TextAlign.Start
                },
            ),
            visualTransformation = Look(note.runs),
            keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
            cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
        )

        @Composable
        fun grip(where: Modifier, image: ImageVector, name: String, drag: (Offset) -> Unit) {
            val latest by rememberUpdatedState(drag)
            Box(
                where.size(48.dp)
                    .semantics { contentDescription = name }
                    .pointerInput(composing) {
                        detectDragGestures { change, amount ->
                            change.consume()
                            latest(amount)
                        }
                    },
                contentAlignment = Alignment.Center,
            ) {
                Box(
                    Modifier.size(30.dp).shadow(3.dp, CircleShape).background(MaterialTheme.colorScheme.primary, CircleShape)
                        .border(2.dp, Color.White, CircleShape),
                    contentAlignment = Alignment.Center,
                ) { Icon(image, null, Modifier.size(18.dp), Color.White) }
            }
        }
        grip(
            Modifier.align(AbsoluteAlignment.TopLeft).absoluteOffset((-34).dp, (-34).dp),
            InkIcons.Move, tr("Move the text box", "تحريك مربع الكتابة"),
        ) { by ->
            val n = composing.note
            composing.note = n.copy(
                x = (n.x + by.x / scale).coerceIn(0f, 0.95f),
                y = (n.y + by.y / scale).coerceAtLeast(0f),
            )
        }
        grip(
            Modifier.align(AbsoluteAlignment.BottomRight).absoluteOffset(30.dp, 30.dp),
            InkIcons.Widen, tr("Make the text box wider", "توسيع مربع الكتابة"),
        ) { by ->
            val n = composing.note
            // Pull along the writing, whichever way it has been turned.
            val radians = Math.toRadians(n.angle.toDouble())
            val along = by.x * kotlin.math.cos(radians).toFloat() + by.y * kotlin.math.sin(radians).toFloat()
            composing.note = n.copy(w = (n.w + along / scale).coerceIn(0.15f, 1f - n.x))
        }
    }
    }
}

/** The formatting bar that sits above the keyboard. */
@Composable
fun TypingBar(model: AppViewModel, composing: Composing, modifier: Modifier = Modifier) {
    val colors = MaterialTheme.colorScheme
    val note = composing.note

    @Composable
    fun key(label: String, on: Boolean = false, click: () -> Unit, content: @Composable (Color) -> Unit) {
        Box(
            Modifier.height(44.dp).widthIn(min = 44.dp).clip(RoundedCornerShape(12.dp))
                .background(if (on) colors.primary.copy(alpha = 0.22f) else Color.Transparent)
                .clickable(onClick = click).semantics { contentDescription = label },
            contentAlignment = Alignment.Center,
        ) { content(if (on) colors.primary else colors.onSurface) }
    }

    @Composable
    fun icon(image: ImageVector, label: String, on: Boolean = false, click: () -> Unit) =
        key(label, on, click) { Icon(image, null, Modifier.size(22.dp), it) }

    /** A picture with its name under it, for the buttons that are easy to take for one another. */
    @Composable
    fun named(image: ImageVector, name: String, label: String, click: () -> Unit) = key(label, false, click) {
        Column(Modifier.widthIn(min = 52.dp).padding(horizontal = 4.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Icon(image, null, Modifier.size(22.dp), it)
            Text(name, color = it, fontSize = 10.sp, lineHeight = 12.sp, maxLines = 1)
        }
    }

    @Composable
    fun letter(
        text: String, label: String, bit: Int,
        weight: FontWeight = FontWeight.Medium, italic: Boolean = false, line: TextDecoration? = null,
    ) = key(label, composing.active(bit), { composing.style(bit) }) {
        Text(
            text, color = it, fontSize = 18.sp, fontWeight = weight,
            fontStyle = if (italic) FontStyle.Italic else FontStyle.Normal, textDecoration = line,
        )
    }

    @Composable
    fun divider() = Box(Modifier.padding(horizontal = 4.dp).width(1.dp).size(1.dp, 24.dp).background(colors.outlineVariant))

    fun change(to: Note) { composing.note = to }

    Surface(modifier.fillMaxWidth(), color = colors.background, shadowElevation = 8.dp) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            val along = rememberScrollState()
            Row(Modifier.weight(1f).fadeEnd(along, true).horizontalScroll(along).padding(4.dp), verticalAlignment = Alignment.CenterVertically) {
                // First, so they are seen without scrolling: the three other ways of putting something here.
                named(InkIcons.Pen, tr("Pen", "قلم"), tr("Write with the pen", "الكتابة بالقلم")) {
                    model.finishTyping()
                    model.settings.tool = Tool.PEN
                }
                named(InkIcons.Autograph, tr("Sign", "توقيع"), tr("Signature", "توقيع")) { model.otherNote(NoteType.SIGNATURE) }
                named(InkIcons.Mic, tr("Voice", "صوت"), tr("Voice note", "ملاحظة صوتية")) { model.otherNote(NoteType.VOICE) }
                divider()
                // The typeface comes before the styles, where it can be found without scrolling.
                Box {
                    var choosing by remember { mutableStateOf(false) }
                    icon(InkIcons.Fonts, tr("Fonts", "الخطوط"), note.font != 0) { choosing = true }
                    DropdownMenu(choosing, { choosing = false }, properties = PopupProperties(focusable = false)) {
                        NoteFont.entries.forEachIndexed { i, font ->
                            DropdownMenuItem(
                                text = {
                                    Text(
                                        if (i == 0) tr("Default", "الافتراضي") else font.title,
                                        fontFamily = if (i == 0) null else FontFamily(Fonts.typeface(i)),
                                        color = if (note.font == i) colors.primary else colors.onSurface,
                                    )
                                },
                                // A taste of the typeface itself, so they can be told apart before reading the name.
                                leadingIcon = {
                                    Text(
                                        if (font == NoteFont.KUFI) "أب" else "Aa",
                                        fontFamily = if (i == 0) null else FontFamily(Fonts.typeface(i)),
                                        fontSize = 20.sp, color = if (note.font == i) colors.primary else colors.onSurfaceVariant,
                                    )
                                },
                                onClick = {
                                    choosing = false
                                    model.lastFont = i
                                    change(composing.note.copy(font = i))
                                },
                            )
                        }
                    }
                }
                letter("B", tr("Bold", "عريض"), TextStyleBits.BOLD, FontWeight.Bold)
                letter("I", tr("Italic", "مائل"), TextStyleBits.ITALIC, italic = true)
                letter("U", tr("Underline", "تسطير"), TextStyleBits.UNDERLINE, line = TextDecoration.Underline)
                letter("S", tr("Strike through", "يتوسطه خط"), TextStyleBits.STRIKE, line = TextDecoration.LineThrough)
                icon(InkIcons.Highlight, tr("Highlight text", "تمييز النص"), composing.active(TextStyleBits.MARK)) {
                    composing.style(TextStyleBits.MARK)
                }
                divider()
                val list = Typing.listAt(composing.writing())
                icon(InkIcons.Bullets, tr("Bullet list", "قائمة نقطية"), list == ListKind.BULLET) {
                    composing.take(Typing.list(composing.writing(), ListKind.BULLET))
                }
                icon(InkIcons.Numbers, tr("Numbered list", "قائمة مرقمة"), list == ListKind.NUMBER) {
                    composing.take(Typing.list(composing.writing(), ListKind.NUMBER))
                }
                icon(InkIcons.Boxes, tr("Checklist", "قائمة مهام"), list == ListKind.CHECK) {
                    composing.take(Typing.list(composing.writing(), ListKind.CHECK))
                }
                if (list == ListKind.CHECK) {
                    icon(InkIcons.Check, tr("Tick or untick", "تحديد أو إلغاء")) { composing.take(Typing.tick(composing.writing())) }
                }
                icon(
                    when (note.align) { 1 -> InkIcons.AlignMiddle; 2 -> InkIcons.AlignEnd; else -> InkIcons.AlignStart },
                    tr("Alignment", "المحاذاة"),
                ) { change(note.copy(align = (note.align + 1) % 3)) }
                divider()
                key(tr("Smaller text", "تصغير الخط"), click = { change(note.copy(size = (note.size - 0.004f).coerceAtLeast(0.016f))) }) {
                    Text("A−", color = it, fontSize = 15.sp)
                }
                key(tr("Larger text", "تكبير الخط"), click = { change(note.copy(size = (note.size + 0.004f).coerceAtMost(0.08f))) }) {
                    Text("A+", color = it, fontSize = 18.sp)
                }
                if (note.type == NoteType.TEXT) {
                    listOf(0x161823, 0xfe2c55, 0x2563eb, 0x1b8a3a, 0x7c5cff, 0xe8710a).forEach { c ->
                        key(tr("Text color ", "لون النص ") + Integer.toHexString(c), click = { change(note.copy(color = c)) }) {
                            Box(
                                Modifier.size(28.dp).border(2.dp, if (note.color == c) colors.primary else Color.Transparent, CircleShape)
                                    .padding(4.dp).background(rgb(c), CircleShape).border(1.dp, colors.outlineVariant, CircleShape)
                            )
                        }
                    }
                }
                divider()
                icon(InkIcons.Trash, tr("Delete this text", "حذف هذا النص")) { model.finishTyping(delete = true) }
            }
            // Always in reach, whatever the bar is scrolled to.
            icon(InkIcons.Check, tr("Finish writing", "إنهاء الكتابة")) { model.finishTyping() }
        }
    }
}
