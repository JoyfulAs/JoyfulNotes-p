package app.inkpdf.model

import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.DataInputStream
import java.io.DataOutputStream

/** How strokes and notes are packed for the database. The first byte is the format version. */
object Codec {
    private const val VERSION = 1

    fun strokes(list: List<Stroke>): ByteArray = write {
        writeInt(list.size)
        list.forEach {
            writeUTF(it.kind.name)
            writeUTF(it.nib.name)
            writeInt(it.color)
            writeFloat(it.width)
            writeFloat(it.alpha)
            points(it.points)
        }
    }

    fun strokes(bytes: ByteArray): List<Stroke> = read(bytes) {
        List(readInt()) {
            val kind = Kind.valueOf(readUTF())
            val nib = Nib.valueOf(readUTF())
            val color = readInt()
            val width = readFloat()
            val alpha = readFloat()
            Stroke(kind, color, width, alpha, points(), nib)
        }
    }

    fun notes(list: List<Note>): ByteArray = write {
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
        }
    }

    fun notes(bytes: ByteArray): List<Note> = read(bytes) {
        List(readInt()) {
            Note(
                readLong(), NoteType.valueOf(readUTF()), readFloat(), readFloat(), readFloat(), text(),
                readInt(), readFloat(), List(readInt()) { points() }, readFloat(), text().ifEmpty { null },
            )
        }
    }

    private fun write(body: DataOutputStream.() -> Unit): ByteArray {
        val bytes = ByteArrayOutputStream()
        DataOutputStream(bytes).use {
            it.writeByte(VERSION)
            it.body()
        }
        return bytes.toByteArray()
    }

    private fun <T> read(bytes: ByteArray, body: DataInputStream.() -> T): T {
        val input = DataInputStream(ByteArrayInputStream(bytes))
        require(input.readByte().toInt() == VERSION) { "Unknown ink format" }
        return input.body()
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
