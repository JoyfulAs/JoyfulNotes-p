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
        try {
            context.contentResolver.openInputStream(uri)!!.use { input -> old.outputStream().use { input.copyTo(it) } }
            val name = runCatching {
                context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)
                    ?.use { if (it.moveToFirst()) it.getString(0) else null }
            }.getOrNull() ?: uri.lastPathSegment ?: "document.pdf"
            val staged = File(folder(context), "$stamp.tmp")
            staged.writeText("$uri\n${hash(ready)}\n${name.replace('\n', ' ')}")
            check(staged.renameTo(note))
        } catch (e: Throwable) {
            old.delete()
            throw e
        }
        try {
            put(context, uri, ready)
        } catch (e: Throwable) {
            // Put the old one back now; if that fails too, the note stays and it is tried again later.
            if (runCatching { put(context, uri, old) }.isSuccess) {
                note.delete()
                old.delete()
            }
            throw e
        }
        note.delete()
        old.delete()
    }

    /** Finishes what an interrupted write left: the old file goes back, or is saved beside it. */
    @Synchronized
    fun recover(context: Context) {
        val all = folder(context).listFiles().orEmpty()
        all.filter { it.name.endsWith(".note") }.forEach { note ->
            runCatching {
                val (address, wanted, name) = note.readText().split('\n', limit = 3)
                val old = File(note.path.removeSuffix(".note") + ".old")
                if (!old.isFile) {
                    note.delete()
                    return@runCatching
                }
                val uri = Uri.parse(address)
                val there = runCatching { context.contentResolver.openInputStream(uri)!!.use(::hash) }.getOrNull()
                val whole = there == wanted || there == hash(old)
                val done = whole || runCatching { put(context, uri, old) }.isSuccess || PhoneCopy.write(
                    context, "recovered-" + note.name.removeSuffix(".note"),
                    name.replace(Regex("(?i)\\.pdf$"), "").replace('/', '-').take(100) + " (recovered).pdf", old,
                ) != null
                if (done) {
                    note.delete()
                    old.delete()
                }
            }
        }
        // Put aside but never written over: nothing happened to the file.
        all.filter { it.name.endsWith(".old") && !File(it.path.removeSuffix(".old") + ".note").exists() }.forEach { it.delete() }
    }
}
