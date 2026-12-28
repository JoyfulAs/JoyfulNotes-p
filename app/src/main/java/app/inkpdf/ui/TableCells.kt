package app.inkpdf.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material3.Switch
import androidx.compose.ui.Alignment
import androidx.compose.ui.semantics.Role
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.inkpdf.TableSession
import app.inkpdf.model.Column as Field
import app.inkpdf.model.ColumnType
import app.inkpdf.model.Table
import java.time.Instant
import java.time.ZoneOffset

@Composable
fun typeName(type: ColumnType) = when (type) {
    ColumnType.TEXT -> tr("Words", "كلمات")
    ColumnType.NUMBER -> tr("Number", "رقم")
    ColumnType.DATE -> tr("Date", "تاريخ")
    ColumnType.CHOICE -> tr("Pick from a list", "اختيار من قائمة")
}

/** What is wrong with a value, in words; null when it fits its column. */
@Composable
fun fault(column: Field, value: String): String? = if (Table.fits(column, value)) null else when (column.type) {
    ColumnType.NUMBER -> tr("Not a number", "ليس رقماً")
    ColumnType.DATE -> tr("Not a date", "ليس تاريخاً")
    ColumnType.CHOICE -> tr("Not one of the choices", "ليس من الاختيارات")
    ColumnType.TEXT -> null
}

/** A date from the calendar, saved year-month-day. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PickDate(value: String, dismiss: () -> Unit, pick: (String) -> Unit) {
    val start = Table.date(value)?.atStartOfDay()?.toInstant(ZoneOffset.UTC)?.toEpochMilli()
    val state = rememberDatePickerState(initialSelectedDateMillis = start)
    DatePickerDialog(
        onDismissRequest = dismiss,
        confirmButton = {
            TextButton(onClick = {
                state.selectedDateMillis?.let { pick(Instant.ofEpochMilli(it).atZone(ZoneOffset.UTC).toLocalDate().toString()) }
                dismiss()
            }) { Text(tr("Set", "تعيين")) }
        },
        dismissButton = { TextButton(onClick = { pick(""); dismiss() }) { Text(tr("Clear", "مسح")) } },
    ) { DatePicker(state) }
}

/** A delete that asks once, in the same place. */
@Composable
fun SureButton(label: String, modifier: Modifier = Modifier, act: () -> Unit) {
    var sure by remember { mutableStateOf(false) }
    TextButton(onClick = { if (sure) act() else sure = true }, modifier) {
        Text(if (sure) tr("Confirm?", "تأكيد؟") else label, color = MaterialTheme.colorScheme.error)
    }
}

/** One record with every field, for reading and filling in comfortably. */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun RecordSheet(session: TableSession, id: Int, close: () -> Unit) {
    val table = session.table
    val row = table.row(id) ?: return
    ModalBottomSheet(onDismissRequest = close, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)) {
        Column(
            Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(start = 20.dp, end = 20.dp, bottom = 16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            table.columns.forEach { column ->
                val value = row[column.id]
                val wrong = fault(column, value)
                fun put(next: String, typing: Any? = null) = session.change(session.table.set(id, column.id, next), typing)
                when (column.type) {
                    ColumnType.TEXT, ColumnType.NUMBER -> OutlinedTextField(
                        value, { put(it, id to column.id) }, Modifier.fillMaxWidth(),
                        label = { Text(column.name) }, isError = wrong != null,
                        supportingText = wrong?.let { { Text(it) } },
                        singleLine = column.type == ColumnType.NUMBER,
                        keyboardOptions = if (column.type == ColumnType.NUMBER) KeyboardOptions(keyboardType = KeyboardType.Decimal) else KeyboardOptions.Default,
                    )
                    ColumnType.DATE -> {
                        var picking by remember { mutableStateOf(false) }
                        Column {
                            Label(column.name)
                            OutlinedButton(onClick = { picking = true }, Modifier.heightIn(min = 48.dp).semantics { contentDescription = column.name }) {
                                Text(value.ifEmpty { tr("Choose a date", "اختر تاريخاً") })
                            }
                            if (wrong != null) Text(wrong, color = MaterialTheme.colorScheme.error, fontSize = 12.sp)
                        }
                        if (picking) PickDate(value, { picking = false }) { put(it) }
                    }
                    ColumnType.CHOICE -> Column {
                        Label(column.name)
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            column.choices.forEach { choice ->
                                FilterChip(value == choice, { put(if (value == choice) "" else choice) }, { Text(choice) })
                            }
                        }
                        if (wrong != null) Text("$value: $wrong", color = MaterialTheme.colorScheme.error, fontSize = 12.sp)
                    }
                }
            }
            androidx.compose.foundation.layout.Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                TextButton(onClick = close) { Text(tr("Done", "تم")) }
                TextButton(onClick = { session.change(session.table.duplicateRow(id)); close() }) { Text(tr("Duplicate", "تكرار")) }
                SureButton(tr("Delete row", "حذف الصف")) {
                    close()
                    session.change(session.table.removeRow(id))
                }
            }
        }
    }
}

@Composable
private fun Label(text: String) =
    Text(text, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.onSurfaceVariant)

/** Names a column and says what it holds. [edit] is null for a new one, placed after [after]. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ColumnDialog(session: TableSession, edit: Field?, after: Int?, close: () -> Unit) {
    var name by remember { mutableStateOf(edit?.name.orEmpty()) }
    var type by remember { mutableStateOf(edit?.type ?: ColumnType.TEXT) }
    var choices by remember { mutableStateOf(edit?.choices.orEmpty().joinToString("\n")) }
    var sum by remember { mutableStateOf(edit?.sum ?: true) }
    val listed = choices.lines().map { it.trim().take(80) }.filter { it.isNotEmpty() }.distinct().take(100)
    AlertDialog(
        onDismissRequest = close,
        title = { Text(if (edit == null) tr("New column", "عمود جديد") else tr("Column", "العمود")) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(name, { name = it.take(60) }, Modifier.fillMaxWidth(), label = { Text(tr("Column title", "عنوان العمود")) }, singleLine = true)
                Label(tr("What goes in it?", "ماذا يُكتب فيه؟"))
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    ColumnType.entries.forEach { each ->
                        FilterChip(type == each, {
                            type = each
                            // Turning a filled column into choices starts from what it holds.
                            if (each == ColumnType.CHOICE && choices.isBlank() && edit != null) {
                                choices = session.table.values(edit.id).filter { it.isNotEmpty() }.take(30).joinToString("\n")
                            }
                        }, { Text(typeName(each)) })
                    }
                }
                if (type == ColumnType.CHOICE) OutlinedTextField(
                    choices, { choices = it.take(4000) }, Modifier.fillMaxWidth(),
                    label = { Text(tr("Choices, one on each line", "اختيار في كل سطر")) }, minLines = 3,
                )
                if (type == ColumnType.NUMBER) Row(
                    Modifier.fillMaxWidth().toggleable(sum, role = Role.Switch) { sum = it }.heightIn(min = 48.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(tr("Add it up at the bottom", "اجمعه في الأسفل"), Modifier.weight(1f))
                    Switch(sum, null)
                }
                if (edit != null && session.table.columns.size > 1) SureButton(tr("Delete column", "حذف العمود")) {
                    close()
                    session.change(session.table.removeColumn(edit.id))
                }
            }
        },
        confirmButton = {
            TextButton(
                enabled = name.isNotBlank() && (type != ColumnType.CHOICE || listed.isNotEmpty()),
                onClick = {
                    val table = session.table
                    val kept = if (type == ColumnType.CHOICE) listed else emptyList()
                    session.change(
                        if (edit == null) {
                            val added = table.addColumn(name.trim(), type, after, kept)
                            added.column(table.next)?.let { added.change(it.copy(sum = sum)) } ?: added
                        } else table.change((table.column(edit.id) ?: edit).copy(name = name.trim(), type = type, choices = kept, sum = sum))
                    )
                    close()
                },
            ) { Text(tr("Save", "حفظ")) }
        },
        dismissButton = { TextButton(onClick = close) { Text(tr("Cancel", "إلغاء")) } },
    )
}
