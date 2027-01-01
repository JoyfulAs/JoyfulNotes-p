package app.inkpdf.pdf

import java.io.File

/** The page sizes of [source], remembered in [folder]. A changed file is measured again. */
class PageSizes(folder: File, source: File) {
    private val kept = File(folder, "${source.name}-${source.length()}-${source.lastModified()}")

    fun read(count: Int): Pair<List<Int>, List<Int>>? = runCatching {
        val numbers = kept.readText().split(' ').map(String::toInt)
        if (numbers.size != count * 2 || numbers.any { it < 1 }) return null
        numbers.take(count) to numbers.drop(count)
    }.getOrNull()

    fun write(widths: List<Int>, heights: List<Int>) {
        runCatching {
            kept.parentFile?.mkdirs()
            kept.writeText((widths + heights).joinToString(" "))
        }
    }
}
