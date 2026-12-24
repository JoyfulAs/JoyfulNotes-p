package app.inkpdf.model

/** The order of the tools along the bottom bar, as chosen by the person. */
object BarOrder {
    val DEFAULT = listOf("read", "pen", "highlight", "erase", "type", "select", "undo", "redo", "pages")

    /** Reads a saved order. Names no longer known are dropped; tools it does not mention go at the end. */
    fun read(saved: String): List<String> {
        val kept = saved.split(',').filter { it in DEFAULT }.distinct()
        return kept + (DEFAULT - kept.toSet())
    }

    /** The saved form after moving [id] by [by] places; it stops at either end. */
    fun move(saved: String, id: String, by: Int): String {
        val order = read(saved).toMutableList()
        val from = order.indexOf(id)
        if (from < 0) return order.joinToString(",")
        order.add((from + by).coerceIn(0, order.size - 1), order.removeAt(from))
        return order.joinToString(",")
    }
}

/** Menu buttons kept outside the menu, under its three dots. */
object MenuPins {
    const val MOST = 3

    fun read(saved: String): List<String> = saved.split(',').filter { it.isNotBlank() }.distinct().take(MOST)

    /** The saved form after holding [id]: taken out, or added; null when three are already outside. */
    fun toggle(saved: String, id: String): String? {
        val pins = read(saved)
        return when {
            id in pins -> (pins - id).joinToString(",")
            pins.size >= MOST -> null
            else -> (pins + id).joinToString(",")
        }
    }
}
