package app.inkpdf.data

import android.content.Context
import android.net.Uri
import android.provider.DocumentsContract
import android.provider.DocumentsContract.Document
import java.io.File
import java.util.UUID

/**
 * Keeps two copies of the backup in a folder the person chose and writes over the older one, so a
 * write cut short by the phone still leaves a whole copy beside it.
 */
object FolderBackup {
    /**
     * The two names carry a tag of this installation, kept where no backup or reinstall brings it back,
     * so the copies an earlier installation left in the folder are never written over.
     */
    private fun names(context: Context): List<String> {
        val kept = File(context.noBackupFilesDir, "install-tag")
        val tag = runCatching { kept.readText().trim() }.getOrNull()?.takeIf { it.length == 6 }
            ?: UUID.randomUUID().toString().take(6).also { kept.writeText(it) }
        return listOf(1, 2).map { "joyfulnotes-auto-$tag-$it.json" }
    }

    fun write(context: Context, folder: Uri, bytes: ByteArray) {
        val resolver = context.contentResolver
        val names = names(context)
        val root = DocumentsContract.getTreeDocumentId(folder)
        val children = DocumentsContract.buildChildDocumentsUriUsingTree(folder, root)
        val found = HashMap<String, Pair<String, Long>>() // name to id and time changed
        val columns = arrayOf(Document.COLUMN_DOCUMENT_ID, Document.COLUMN_DISPLAY_NAME, Document.COLUMN_LAST_MODIFIED)
        resolver.query(children, columns, null, null, null)!!.use {
            while (it.moveToNext()) {
                val name = it.getString(1)
                if (name in names) found[name] = it.getString(0) to it.getLong(2)
            }
        }
        val name = names.firstOrNull { it !in found } ?: names.minBy { found.getValue(it).second }
        val target = found[name]?.let { DocumentsContract.buildDocumentUriUsingTree(folder, it.first) }
            ?: DocumentsContract.createDocument(
                resolver, DocumentsContract.buildDocumentUriUsingTree(folder, root), "application/json", name,
            )!!
        resolver.openOutputStream(target, "wt")!!.use { it.write(bytes) }
    }

    /** The folder's own name, for showing which one was chosen. */
    fun label(folder: String): String =
        runCatching { DocumentsContract.getTreeDocumentId(Uri.parse(folder)).substringAfterLast(':').ifEmpty { "/" } }
            .getOrDefault(folder)
}
