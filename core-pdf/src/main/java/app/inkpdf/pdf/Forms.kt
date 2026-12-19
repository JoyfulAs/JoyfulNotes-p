package app.inkpdf.pdf

import app.inkpdf.model.Area
import app.inkpdf.model.fromPdfSpace
import com.tom_roush.pdfbox.io.MemoryUsageSetting
import com.tom_roush.pdfbox.pdmodel.PDDocument
import com.tom_roush.pdfbox.pdmodel.interactive.form.PDCheckBox
import com.tom_roush.pdfbox.pdmodel.interactive.form.PDChoice
import com.tom_roush.pdfbox.pdmodel.interactive.form.PDRadioButton
import com.tom_roush.pdfbox.pdmodel.interactive.form.PDTextField
import java.io.File

enum class FieldType { TEXT, CHECK, PICK }

data class FormField(
    val name: String,
    val type: FieldType,
    val page: Int,
    val area: Area,
    val value: String,
    val options: List<String> = emptyList(),
)

/** The fillable fields of a PDF and where they sit. */
fun readFields(file: File): List<FormField> = runCatching {
    PDDocument.load(file, MemoryUsageSetting.setupTempFileOnly()).use { doc ->
        val form = doc.documentCatalog.acroForm ?: return@use emptyList()
        val pages = (0 until doc.numberOfPages).map { doc.getPage(it) }
        val owners = pages.map { page -> page.annotations.map { it.cosObject }.toHashSet() }
        form.fieldTree.toList().flatMap { field ->
            val (type, value, options) = when (field) {
                is PDCheckBox -> Triple(FieldType.CHECK, if (field.isChecked) "on" else "", emptyList<String>())
                is PDRadioButton -> Triple(FieldType.PICK, field.value, field.onValues.toList())
                is PDChoice -> Triple(FieldType.PICK, field.value.firstOrNull().orEmpty(), field.options.toList())
                is PDTextField -> Triple(FieldType.TEXT, field.value.orEmpty(), emptyList<String>())
                else -> return@flatMap emptyList()
            }
            field.widgets.mapNotNull { widget ->
                val index = owners.indexOfFirst { widget.cosObject in it }
                val r = widget.rectangle
                if (index < 0 || r == null) return@mapNotNull null
                val page = pages[index]
                val box = page.cropBox
                val frame = Frame(page)
                val a = fromPdfSpace(r.lowerLeftX, r.lowerLeftY, box.lowerLeftX, box.lowerLeftY, box.width, box.height, page.rotation)
                val b = fromPdfSpace(r.upperRightX, r.upperRightY, box.lowerLeftX, box.lowerLeftY, box.width, box.height, page.rotation)
                val tall = frame.height / frame.width
                val area = Area(minOf(a.x, b.x), minOf(a.y, b.y) * tall, maxOf(a.x, b.x), maxOf(a.y, b.y) * tall)
                FormField(field.fullyQualifiedName, type, index, area, value, options)
            }
        }
    }
}.getOrDefault(emptyList())

/**
 * Writes a copy of [source] with the values filled in and the fields flattened into the page.
 * Android's PDF renderer (before Android 15) does not draw live form fields.
 */
fun fillForm(source: File, values: Map<String, String>, target: File) {
    PDDocument.load(source, MemoryUsageSetting.setupTempFileOnly()).use { doc ->
        val form = doc.documentCatalog.acroForm ?: return@use
        values.forEach { (name, value) ->
            val field = form.getField(name) ?: return@forEach
            try {
                when (field) {
                    is PDCheckBox -> if (value.isEmpty()) field.unCheck() else field.check()
                    else -> field.setValue(value)
                }
            } catch (e: Exception) {
                // The field's font cannot draw this text; let the reader draw it instead.
                form.needAppearances = true
            }
        }
        runCatching { form.flatten() }
        doc.save(target)
    }
}
