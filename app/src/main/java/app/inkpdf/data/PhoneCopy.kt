package app.inkpdf.data

import android.content.ContentValues
import android.content.Context
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import androidx.annotation.RequiresApi
import java.io.File

/**
 * Keeps a copy of a cloud PDF with its ink.
 * Android 10+ uses the public Documents/JoyfulNotes folder. Older Android versions use
 * the app's external Documents folder, which does not require broad storage permission.
 */
object PhoneCopy {
    const val FOLDER = "Documents/JoyfulNotes"

    private fun note(context: Context, id: String) =
        File(File(context.filesDir, "phone-copies-named").apply { mkdirs() }, id)

    /** The location shown to the person using the app. */
    fun location(context: Context): String =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            FOLDER
        } else {
            File(
                context.getExternalFilesDir(Environment.DIRECTORY_DOCUMENTS) ?: context.filesDir,
                "JoyfulNotes",
            ).absolutePath
        }

    /** Where the copy of this book went last time, if there is one. */
    fun previous(context: Context, id: String): Uri? =
        runCatching { note(context, id).readText().trim().takeIf { it.isNotEmpty() }?.let(Uri::parse) }.getOrNull()

    /** Writes [file] as [name]; the same copy is overwritten when [id] has one. */
    fun write(context: Context, id: String, name: String, file: File): Uri? {
        val previous = previous(context, id)
        val uri = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            writeQ(context, previous, name, file)
        } else {
            writeLegacy(context, previous, name, file)
        } ?: return null
        runCatching { note(context, id).writeText(uri.toString()) }
        return uri
    }

    /**
     * On Android 8 and 9, write inside the app-specific external Documents directory.
     * This is writable without asking for the broad storage permission and remains visible
     * through the device's file manager while the app is installed.
     */
    private fun writeLegacy(context: Context, previous: Uri?, name: String, file: File): Uri? {
        val root = context.getExternalFilesDir(Environment.DIRECTORY_DOCUMENTS) ?: context.filesDir
        val folder = File(root, "JoyfulNotes")
        if (!folder.isDirectory && !folder.mkdirs()) return null

        val safeName = name.substringAfterLast('/').substringAfterLast('\\')
            .replace(Regex("""[\u0000-\u001F:*?"<>|]"""), "_")
            .trim()
            .take(140)
            .ifBlank { "document-ink.pdf" }
        val target = File(folder, safeName)
        val staging = runCatching { File.createTempFile(".joyfulnote-", ".tmp", folder) }.getOrNull() ?: return null

        var backup: File? = null
        return try {
            file.inputStream().use { input ->
                staging.outputStream().use { output -> input.copyTo(output) }
            }

            // Move the previous copy aside only after the replacement is fully staged.
            if (target.exists()) {
                val saved = File.createTempFile(".joyfulnote-backup-", ".tmp", folder)
                if (!saved.delete() || !target.renameTo(saved)) {
                    saved.delete()
                    return null
                }
                backup = saved
            }

            val installed = try {
                if (staging.renameTo(target)) {
                    true
                } else {
                    staging.copyTo(target, overwrite = false)
                    target.exists() && target.length() == staging.length()
                }
            } catch (_: Throwable) {
                false
            }

            if (!installed) {
                target.delete()
                backup?.let { saved ->
                    // Keep the staged backup if restoration itself fails; never delete the only good copy.
                    if (!saved.renameTo(target)) return null
                }
                return null
            }

            backup?.delete()
            val oldFile = previous
                ?.takeIf { it.scheme == "file" }
                ?.path
                ?.let(::File)
            if (oldFile != null && oldFile != target) {
                val isOurs = runCatching {
                    oldFile.canonicalFile.parentFile == folder.canonicalFile
                }.getOrDefault(false)
                if (isOurs) oldFile.delete()
            }
            Uri.fromFile(target)
        } catch (_: Throwable) {
            target.delete()
            backup?.renameTo(target)
            null
        } finally {
            staging.delete()
        }
    }

    @RequiresApi(Build.VERSION_CODES.Q)
    private fun writeQ(context: Context, previous: Uri?, name: String, file: File): Uri? {
        val resolver = context.contentResolver
        if (previous != null) {
            val again = runCatching {
                resolver.openOutputStream(previous, "wt")!!.use { out -> file.inputStream().use { it.copyTo(out) } }
            }.isSuccess
            if (again) return previous
        }
        val values = ContentValues().apply {
            put(MediaStore.MediaColumns.DISPLAY_NAME, name)
            put(MediaStore.MediaColumns.MIME_TYPE, "application/pdf")
            put(MediaStore.MediaColumns.RELATIVE_PATH, FOLDER)
        }
        val created = runCatching { resolver.insert(MediaStore.Files.getContentUri("external"), values) }.getOrNull() ?: return null
        return try {
            resolver.openOutputStream(created)!!.use { out -> file.inputStream().use { it.copyTo(out) } }
            created
        } catch (e: Throwable) {
            runCatching { resolver.delete(created, null, null) }
            null
        }
    }
}
