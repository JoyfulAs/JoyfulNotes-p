package app.inkpdf.model

/** Parts of an expression that are drawn as in a textbook, with places of their own to type in. */
enum class Template(val places: Int) {
    FRACTION(2), MIXED(3), ROOT(1), NROOT(2), POWER(1), LOG_BASE(2), ABS(1),
    DERIVATIVE(2), INTEGRAL(3), SUM(3), PRODUCT(3), LIMIT(2), RECURRING(1),
    /** The number a power stands on, when the power key is pressed with nothing before it. */
    BASE(1),
}

/** A row of items; the expression itself, or one place inside a template. */
class Row(var owner: Item.Box? = null) {
    val items = ArrayList<Item>()
    val isEmpty get() = items.isEmpty()
}

sealed class Item {
    /** One key's worth of writing: what is shown, and what the calculator reads. */
    class Symbol(val shown: String, val code: String = shown) : Item()

    class Box(val kind: Template) : Item() {
        val rows: List<Row> = List(kind.places) { Row(this) }
        lateinit var home: Row
    }
}

/** An expression being typed, and where the next key goes. */
class MathInput {
    var root = Row()
        private set
    var row = root
        private set
    var index = 0
        private set

    val isEmpty get() = root.isEmpty

    fun clear() {
        root = Row()
        row = root
        index = 0
    }

    fun type(shown: String, code: String = shown) {
        row.items.add(index++, Item.Symbol(shown, code))
    }

    /** Whether there is something just before the cursor that a power could stand on. */
    private fun hasBase(): Boolean = when (val before = row.items.getOrNull(index - 1)) {
        null -> false
        is Item.Box -> true
        is Item.Symbol -> before.code.trimEnd().lastOrNull()?.let { it !in "+-−*×/÷^(,=" } == true
    }

    /**
     * Adds a template and moves into the first place that still needs filling. [filled] is written into
     * its first place already, as x² brings its 2. A power with nothing to stand on gets an empty place
     * for that number first, and the cursor waits there.
     */
    fun template(kind: Template, filled: String? = null) {
        if (kind == Template.POWER && !hasBase()) {
            val base = Item.Box(Template.BASE).also { it.home = row }
            val power = Item.Box(Template.POWER).also { it.home = row }
            filled?.forEach { power.rows[0].items.add(Item.Symbol(it.toString())) }
            row.items.add(index, base)
            row.items.add(index + 1, power)
            row = base.rows[0]
            index = 0
            return
        }
        val box = Item.Box(kind)
        box.home = row
        // A number just typed becomes the top of the fraction.
        var taken = 0
        if (kind == Template.FRACTION) {
            var from = index
            while (from > 0 && (row.items[from - 1] as? Item.Symbol)?.code?.let { it.length == 1 && it[0] in "0123456789." } == true) from--
            val number = row.items.subList(from, index)
            taken = number.size
            box.rows[0].items.addAll(number)
            number.clear()
            index = from
        }
        row.items.add(index, box)
        if (filled != null) {
            // Written in, so the cursor carries on after it.
            filled.forEach { box.rows[0].items.add(Item.Symbol(it.toString())) }
            index++
            return
        }
        row = box.rows[if (taken > 0) 1 else 0]
        index = 0
    }

    /** The power standing on the base that [box] is, if one follows it. */
    private fun powerOn(box: Item.Box): Item.Box? = if (box.kind != Template.BASE) null else
        (box.home.items.getOrNull(box.home.items.indexOf(box) + 1) as? Item.Box)?.takeIf { it.kind == Template.POWER }

    fun left() {
        if (index > 0) {
            val item = row.items[index - 1]
            if (item is Item.Box) {
                row = item.rows.last()
                index = row.items.size
            } else index--
            return
        }
        val box = row.owner ?: return
        val at = box.rows.indexOf(row)
        if (at > 0) {
            row = box.rows[at - 1]
            index = row.items.size
        } else {
            row = box.home
            index = row.items.indexOf(box)
        }
    }

    fun right() {
        if (index < row.items.size) {
            val item = row.items[index]
            if (item is Item.Box) {
                row = item.rows.first()
                index = 0
            } else index++
            return
        }
        val box = row.owner ?: return
        val at = box.rows.indexOf(row)
        if (at < box.rows.lastIndex) {
            row = box.rows[at + 1]
            index = 0
        } else {
            val power = powerOn(box)
            if (power != null) {
                row = power.rows[0]
                index = 0
            } else {
                row = box.home
                index = row.items.indexOf(box) + 1
            }
        }
    }

    /** Up and down go between the places of the nearest template; false when there is nowhere to go. */
    fun vertical(up: Boolean): Boolean {
        var inside = row
        while (true) {
            val box = inside.owner ?: return false
            val at = box.rows.indexOf(inside)
            // Up from a base to its power, and down from the power back to it.
            val pair = if (up) powerOn(box) else (box.home.items.getOrNull(box.home.items.indexOf(box) - 1) as? Item.Box)
                ?.takeIf { box.kind == Template.POWER && it.kind == Template.BASE }
            if (pair != null) {
                row = pair.rows[0]
                index = row.items.size
                return true
            }
            val next = when (box.kind) {
                Template.FRACTION -> if (up) 0 else 1
                Template.MIXED -> if (up) 1 else 2
                // Body, lower limit, upper limit.
                Template.INTEGRAL, Template.SUM, Template.PRODUCT -> if (up) 2 else 1
                Template.NROOT -> if (up) 0 else 1
                Template.LOG_BASE -> if (up) 1 else 0
                else -> at
            }
            if (next != at) {
                row = box.rows[next]
                index = row.items.size
                return true
            }
            inside = box.home
        }
    }

    fun delete() {
        if (index > 0) {
            val item = row.items[index - 1]
            if (item is Item.Box && item.rows.any { !it.isEmpty }) left()
            else row.items.removeAt(--index)
            return
        }
        val box = row.owner ?: return
        val at = box.rows.indexOf(row)
        if (at > 0) {
            left()
            return
        }
        // At the very start of a template: the template goes, what was typed in it stays.
        val home = box.home
        // An empty base takes its still empty power with it.
        powerOn(box)?.takeIf { box.rows[0].isEmpty && it.rows[0].isEmpty }?.let { home.items.remove(it) }
        var put = home.items.indexOf(box)
        home.items.removeAt(put)
        row = home
        index = put
        box.rows.forEach { place ->
            place.items.forEach { item ->
                if (item is Item.Box) item.home = home
                home.items.add(put++, item)
            }
        }
    }

    fun toEnd() {
        row = root
        index = root.items.size
    }

    /** What the calculator reads. */
    fun code(): String = code(root)

    private fun code(row: Row): String {
        val made = StringBuilder()
        row.items.forEach { item ->
            when (item) {
                is Item.Symbol -> made.append(item.code)
                is Item.Box -> {
                    val p = item.rows.map { code(it) }
                    if (item.kind == Template.RECURRING) recurring(made, p[0]) else made.append(
                        when (item.kind) {
                            Template.FRACTION -> "((${p[0]})/(${p[1]}))"
                            Template.MIXED -> "((${p[0]})+(${p[1]})/(${p[2]}))"
                            Template.ROOT -> "sqrt(${p[0]})"
                            Template.NROOT -> "root(${p[0]},${p[1]})"
                            Template.POWER -> "^(${p[0]})"
                            Template.LOG_BASE -> "logb(${p[0]},${p[1]})"
                            Template.ABS -> "abs(${p[0]})"
                            Template.DERIVATIVE -> "diff(${p[0]},${p[1]})"
                            Template.INTEGRAL -> "int(${p[0]},${p[1]},${p[2]})"
                            Template.SUM -> "sum(${p[0]},${p[1]},${p[2]})"
                            Template.PRODUCT -> "prod(${p[0]},${p[1]},${p[2]})"
                            Template.LIMIT -> "lim(${p[0]},${p[1]})"
                            Template.RECURRING -> ""
                            Template.BASE -> "(${p[0]})"
                        }
                    )
                }
            }
        }
        // Brackets opened in this place are closed in it.
        var open = 0
        for (c in made) if (c == '(') open++ else if (c == ')') open--
        repeat(open) { made.append(')') }
        return made.toString()
    }

    /**
     * The digits under a bar repeat for ever: 0.1 followed by a barred 6 is 0.1666…, written as the
     * fraction it is. Anything else under the bar, or no decimal point before it, is a mistake.
     */
    private fun recurring(made: StringBuilder, repeated: String) {
        var from = made.length
        while (from > 0 && (made[from - 1] in '0'..'9' || made[from - 1] == '.')) from--
        val before = made.substring(from)
        made.setLength(from)
        val point = before.indexOf('.')
        val digits = before.replace(".", "")
        val places = before.length - point - 1
        val fine = point >= 0 && before.count { it == '.' } == 1 && repeated.isNotEmpty() &&
            repeated.all { it in '0'..'9' } && digits.length + repeated.length <= 15
        if (!fine) {
            made.append('?') // read as a mistake
            return
        }
        val whole = digits.ifEmpty { "0" }.toLong()
        val top = (digits + repeated).toLong() - whole
        var bottom = 1L
        repeat(repeated.length) { bottom *= 10 }
        bottom -= 1
        repeat(places) { bottom *= 10 }
        made.append("(($top)/($bottom))")
    }

    /** A copy, for bringing earlier work back. */
    fun copy(): MathInput {
        val made = MathInput()
        fun fill(from: Row, to: Row) {
            from.items.forEach { item ->
                when (item) {
                    is Item.Symbol -> to.items.add(item)
                    is Item.Box -> {
                        val box = Item.Box(item.kind)
                        box.home = to
                        item.rows.forEachIndexed { i, r -> fill(r, box.rows[i]) }
                        to.items.add(box)
                    }
                }
            }
        }
        fill(root, made.root)
        made.toEnd()
        return made
    }
}
