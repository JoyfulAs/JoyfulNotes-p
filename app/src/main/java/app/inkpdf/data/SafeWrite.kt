package app.inkpdf.data

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import java.io.File
import java.io.InputStream
import java.security.MessageDigest

/**
 * Writes over a file of the person's without ever holding the only copy of it in a half-written state.
 * Writing empties the file first, so what it held is put aside until the new content is all there. If
 * the phone stops the app in between, [recover] puts the old content back at the next start.
 */
object SafeWrite {
    private fun folder(context: Context) = File(context.filesDir, "recover").apply { mkdirs() }

    fun hash(input: InputStream): String {
        val digest = MessageDigest.getInstance("SHA-256")
        val buffer = ByteArray(64 * 1024)
        while (true) {
            val n = input.read(buffer)
            if (n < 0) break
            digest.update(buffer, 0, n)
        }
        return digest.digest().take(16).joinToString("") { "%02x".format(it) }
    }

    private fun hash(file: File) = file.inputStream().use(::hash)

    private fun put(context: Context, uri: Uri, file: File) {
        context.contentResolver.openOutputStream(uri, "wt")!!.use { out -> file.inputStream().use { it.copyTo(out) } }
    }

    /** Throws when [ready] could not be written; the file then holds what it held before. */
    @Synchronized
    fun over(context: Context, uri: Uri, ready: File) {
        val stamp = System.nanoTime()
        val old = File(folder(context), "$stamp.old")
        val note = File(folder(context), "$stamp.note")
        val new = File(folder(context), "$stamp.new")
        fun forget() {
            note.delete()
            old.delete()
            new.delete()
        }
        val out = try {
            context.contentResolver.openInputStream(uri)!!.use { input -> old.outputStream().use { input.copyTo(it) } }
            val name = runCatching {
                context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)
                    ?.use { if (it.moveToFirst()) it.getString(0) else null }
            }.getOrNull() ?: uri.lastPathSegment ?: "document.pdf"
            ready.copyTo(new)
            val staged = File(folder(context), "$stamp.tmp")
            staged.writeText("$uri\n${hash(ready)}\n${name.replace('\n', ' ')}")
            check(staged.renameTo(note))
            // A file that may only be read is refused here, before anything in it is touched.
            context.contentResolver.openOutputStream(uri, "wt")!!
        } catch (e: Throwable) {
            forget()
            throw e
        }
        try {
            out.use { stream -> ready.inputStream().use { it.copyTo(stream) } }
        } catch (e: Throwable) {
            // Put the old one back now; if that fails too, the note stays and it is tried again later.
            if (runCatching { put(context, uri, old) }.isSuccess) forget()
            throw e
        }
        forget()
        // An earlier, unfinished write to this file is behind us now.
        folder(context).listFiles().orEmpty().filter { it.name.endsWith(".note") }.forEach {
            if (runCatching { it.readText().substringBefore('\n') }.getOrNull() == uri.toString()) {
                val stem = it.path.removeSuffix(".note")
                it.delete()
                File("$stem.old").delete()
                File("$stem.new").delete()
            }
        }
    }

    /** True when the file holds only the beginning of [whole]: a write that was cut off. */
    private fun cutShort(context: Context, uri: Uri, whole: File): Boolean = runCatching {
        context.contentResolver.openInputStream(uri)!!.buffered().use { there ->
            whole.inputStream().buffered().use { wanted ->
                while (true) {
                    val b = there.read()
                    if (b < 0) return@runCatching wanted.read() >= 0
                    if (b != wanted.read()) return@runCatching false
                }
                @Suppress("UNREACHABLE_CODE") false
            }
        }
    }.getOrDefault(false)

    /** Finishes what an interrupted write left: the old file goes back, or is saved beside it. */
    @Synchronized
    fun recover(context: Context) {
        val all = folder(context).listFiles().orEmpty()
        all.filter { it.name.endsWith(".note") }.forEach { note ->
            runCatching {
                val (address, wanted, name) = note.readText().split('\n', limit = 3)
                val stem = note.path.removeSuffix(".note")
                val old = File("$stem.old")
                val new = File("$stem.new")
                if (!old.isFile) {
                    note.delete()
                    new.delete()
                    return@runCatching
                }
                val uri = Uri.parse(address)
                val there = runCatching { context.contentResolver.openInputStream(uri)!!.use(::hash) }.getOrNull()
                var done = there == wanted || there == hash(old)
                // Only our own unfinished write is written over. Anything else may be newer work.
                if (!done && (cutShort(context, uri, new) || cutShort(context, uri, old))) {
                    done = runCatching { put(context, uri, old) }.isSuccess
                }
                if (!done) done = PhoneCopy.write(
                    context, "recovered-" + note.name.removeSuffix(".note"),
                    name.replace(Regex("(?i)\\.pdf$"), "").replace('/', '-').take(100) + " (recovered).pdf", old,
                ) != null
                if (done) {
                    note.delete()
                    old.delete()
                    new.delete()
                }
            }
        }
        // Put aside but never written over: nothing happened to the file.
        all.filter { !it.name.endsWith(".note") && !File(it.path.substringBeforeLast('.') + ".note").exists() }.forEach { it.delete() }
    }
}
