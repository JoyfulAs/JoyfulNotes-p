package app.inkpdf.model

private val onPhoneProviders = setOf(
    "com.android.providers.downloads.documents",
    "com.android.externalstorage.documents",
    "com.android.providers.media.documents",
    "downloads",
    "media",
)

/**
 * True when the address a book was opened from points at a file already on this phone. Cloud storage,
 * mail and chat apps hand out addresses of other kinds, so a PDF from them is not on the phone yet.
 */
fun isOnPhone(source: String): Boolean {
    if (source.isBlank() || source.startsWith("file:") || source.startsWith("created:")) return true
    val provider = source.substringAfter("content://", "").substringBefore('/')
    return provider in onPhoneProviders
}
