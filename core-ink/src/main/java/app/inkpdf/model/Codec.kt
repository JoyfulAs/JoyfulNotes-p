package app.inkpdf.model

import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.DataInputStream
import java.io.DataOutputStream

/** How strokes and notes are packed for the database. The first byte is the format version. */
object Codec {
    private const val VERSION = 1
    /** Notes with styled or aligned writing. Plain ones are still written as version 1. */
    private const val STYLED = 2
    /** Notes in another typeface. */
    private const val FONTED = 3
    /** Notes that have been turned. */
    private const val TURNED = 4
    /** Strokes where some tape remembers a self-test. */
    private const val GRADED = 5

    fun strokes(list: List<Stroke>): ByteArray = write(
        if (list.any { it.grade != UNTESTED }) GRADED else VERSION
    ) { version ->
        writeInt(list.size)
        list.forEach {
            writeUTF(it.kind.name)
            writeUTF(it.nib.name)
            writeInt(it.color)
            writeFloat(it.width)
            writeFloat(it.alpha)
            points(it.points)
            if (version >= GRADED) writeByte(it.grade)
        }
    }

    fun strokes(bytes: ByteArray): List<Stroke> = read(bytes) { version ->
        List(readInt()) {
            val kind = Kind.valueOf(readUTF())
            val nib = Nib.valueOf(readUTF())
            val color = readInt()
            val width = readFloat()
            val alpha = readFloat()
            val points = points()
            Stroke(kind, color, width, alpha, points, nib, if (version >= GRADED) readByte().toInt() else UNTESTED)
        }
    }

    fun notes(list: List<Note>): ByteArray = write(
        when {
            list.any { it.angle != 0f } -> TURNED
            list.any { it.font != 0 } -> FONTED
            list.any { it.runs.isNotEmpty() || it.align != 0 } -> STYLED
            else -> VERSION
        }
    ) { version ->
        writeInt(list.size)
        list.forEach {
            writeLong(it.id)
            writeUTF(it.type.name)
            writeFloat(it.x)
            writeFloat(it.y)
            writeFloat(it.w)
            text(it.text)
            writeInt(it.color)
            writeFloat(it.size)
            writeInt(it.lines.size)
            it.lines.forEach { line -> points(line) }
            writeFloat(it.ratio)
            text(it.audio ?: "")
            if (version >= STYLED) {
                writeInt(it.align)
                writeInt(it.runs.size)
                it.runs.forEach { run -> writeInt(run.length); writeInt(run.bits) }
            }
            if (version >= FONTED) writeInt(it.font)
            if (version >= TURNED) writeFloat(it.angle)
        }
    }

    fun notes(bytes: ByteArray): List<Note> = read(bytes) { version ->
        List(readInt()) {
            val note = Note(
                readLong(), NoteType.valueOf(readUTF()), readFloat(), readFloat(), readFloat(), text(),
                readInt(), readFloat(), List(readInt()) { points() }, readFloat(), text().ifEmpty { null },
            )
            if (version < STYLED) note else {
                val align = readInt()
                val styled = note.copy(align = align, runs = List(readInt()) { Run(readInt(), readInt()) })
                val fonted = if (version >= FONTED) styled.copy(font = readInt()) else styled
                if (version >= TURNED) fonted.copy(angle = readFloat()) else fonted
            }
        }
    }

    private fun write(version: Int = VERSION, body: DataOutputStream.(Int) -> Unit): ByteArray {
        val bytes = ByteArrayOutputStream()
        DataOutputStream(bytes).use {
            it.writeByte(version)
            it.body(version)
        }
        return bytes.toByteArray()
    }

    private fun <T> read(bytes: ByteArray, body: DataInputStream.(Int) -> T): T {
        val input = DataInputStream(ByteArrayInputStream(bytes))
        val version = input.readByte().toInt()
        require(version in VERSION..GRADED) { "Unknown ink format" }
        return input.body(version)
    }

    private fun DataOutputStream.points(points: List<Pt>) {
        writeInt(points.size)
        points.forEach {
            writeFloat(it.x)
            writeFloat(it.y)
            writeFloat(it.f)
        }
    }

    private fun DataInputStream.points() = List(readInt()) { Pt(readFloat(), readFloat(), readFloat()) }

    private fun DataOutputStream.text(value: String) {
        val bytes = value.toByteArray(Charsets.UTF_8)
        writeInt(bytes.size)
        write(bytes)
    }

    private fun DataInputStream.text() = ByteArray(readInt()).also { readFully(it) }.toString(Charsets.UTF_8)
}
