package app.inkpdf.data

import android.content.Context
import android.net.Uri
import android.provider.DocumentsContract
import android.provider.DocumentsContract.Document

/**
 * Keeps two copies of the backup in a folder the person chose and writes over the older one, so a
 * write cut short by the phone still leaves a whole copy beside it.
 */
object FolderBackup {
    val NAMES = listOf("joyfulnotes-auto-1.json", "joyfulnotes-auto-2.json")

    fun write(context: Context, folder: Uri, bytes: ByteArray) {
        val resolver = context.contentResolver
        val root = DocumentsContract.getTreeDocumentId(folder)
        val children = DocumentsContract.buildChildDocumentsUriUsingTree(folder, root)
        val found = HashMap<String, Pair<String, Long>>() // name to id and time changed
        val columns = arrayOf(Document.COLUMN_DOCUMENT_ID, Document.COLUMN_DISPLAY_NAME, Document.COLUMN_LAST_MODIFIED)
        resolver.query(children, columns, null, null, null)!!.use {
            while (it.moveToNext()) {
                val name = it.getString(1)
                if (name in NAMES) found[name] = it.getString(0) to it.getLong(2)
            }
        }
        val name = NAMES.firstOrNull { it !in found } ?: NAMES.minBy { found.getValue(it).second }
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
