package com.eventstracker.widgets

/**
 * Splits a long event name into pieces shown one after another (sliding) on a Stack card,
 * because a real marquee can only run on one focused text per widget, and that is not reliably the
 * front card. Pure, no Android.
 */
object TitleChunks {
    /**
     * Width (in lowercase-letter units, see [width]) that fits on one narrow card line at the
     * auto-size minimum (10sp bold), measured on a OnePlus 2x2 stack card: "LabTestSoon" fit,
     * "SHUBHAM WAN" did not. Narrower names are shown as-is; pieces are at most this wide.
     */
    const val FITS = 12.0

    const val MAX_PARTS = 4

    /** How many pieces [title] is shown in: 1 when it fits, else 2..[MAX_PARTS]. */
    fun partsFor(title: String, fits: Double = FITS): Int = split(title, fits)?.size ?: 1

    /** Rough rendered width: capitals, digits and m/w are wider than other letters. */
    fun width(text: String): Double = text.sumOf { c ->
        when {
            c.isUpperCase() || c.isDigit() -> 1.25
            c == 'm' || c == 'w' -> 1.2
            else -> 1.0
        }
    }

    /**
     * null when [title] fits; otherwise 2..[MAX_PARTS] non-empty pieces. Whole words are packed
     * into pieces of at most [FITS] characters; a word longer than that is cut into even pieces.
     * Anything beyond [MAX_PARTS] pieces is joined into the last one (the card shrinks/ellipsizes it).
     */
    fun split(title: String, fits: Double = FITS): List<String>? {
        val text = title.trim()
        if (width(text) <= fits) return null
        val tokens = text.split(Regex("\\s+")).flatMap { word ->
            if (width(word) <= fits) {
                listOf(word)
            } else {
                val n = kotlin.math.ceil(width(word) / fits).toInt()
                val size = (word.length + n - 1) / n
                word.chunked(size)
            }
        }
        val pieces = mutableListOf<String>()
        var line = ""
        tokens.forEach { token ->
            line = when {
                line.isEmpty() -> token
                width("$line $token") <= fits -> "$line $token"
                else -> {
                    pieces += line
                    token
                }
            }
        }
        if (line.isNotEmpty()) pieces += line
        if (pieces.size < 2) return null // only extra spaces made it long
        if (pieces.size <= MAX_PARTS) return pieces
        return pieces.take(MAX_PARTS - 1) + pieces.drop(MAX_PARTS - 1).joinToString(" ")
    }
}
