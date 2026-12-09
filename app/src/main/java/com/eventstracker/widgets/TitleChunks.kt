package com.eventstracker.widgets

/**
 * Splits a long event name into pieces shown one after another (sliding) on a Stack card,
 * because a real marquee can only run on one focused text per widget, and that is not reliably the
 * front card. Pure, no Android.
 */
object TitleChunks {
    /**
     * Characters that fit on one (narrow) card line at the auto-size minimum (10sp bold), measured
     * on a OnePlus 2x2 stack card. Shorter names are shown as-is; pieces are at most this long.
     */
    const val FITS = 11

    const val MAX_PARTS = 4

    /** How many pieces [title] is shown in: 1 when it fits, else 2..[MAX_PARTS]. */
    fun partsFor(title: String): Int = split(title)?.size ?: 1

    /**
     * null when [title] fits; otherwise 2..[MAX_PARTS] non-empty pieces. Whole words are packed
     * into pieces of at most [FITS] characters; a word longer than that is cut into even pieces.
     * Anything beyond [MAX_PARTS] pieces is joined into the last one (the card shrinks/ellipsizes it).
     */
    fun split(title: String): List<String>? {
        val text = title.trim()
        if (text.length <= FITS) return null
        val tokens = text.split(Regex("\\s+")).flatMap { word ->
            if (word.length <= FITS) {
                listOf(word)
            } else {
                val n = (word.length + FITS - 1) / FITS
                val size = (word.length + n - 1) / n
                word.chunked(size)
            }
        }
        val pieces = mutableListOf<String>()
        var line = ""
        tokens.forEach { token ->
            line = when {
                line.isEmpty() -> token
                line.length + 1 + token.length <= FITS -> "$line $token"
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
