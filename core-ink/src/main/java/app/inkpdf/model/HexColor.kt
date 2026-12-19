package app.inkpdf.model

/** A full six-digit RGB hex code, with or without "#"; null while it is incomplete or invalid. */
fun parseHexColor(text: String): Int? =
    text.trim().removePrefix("#").takeIf { it.matches(Regex("[0-9a-fA-F]{6}")) }?.toInt(16)
