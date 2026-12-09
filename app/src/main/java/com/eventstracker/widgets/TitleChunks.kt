package com.eventstracker.widgets

import kotlin.math.abs

/**
 * Splits a long event name into [PARTS] pieces shown one after another (sliding) on a Stack card,
 * because a real marquee can only run on one focused text per widget, and that is not reliably the
 * front card. Pure, no Android.
 */
object TitleChunks {
    const val PARTS = 3

    /**
     * Names up to this many characters fit on one (narrow) card line at the auto-size minimum and
     * are shown as-is. Measured on a OnePlus 2x2 stack card.
     */
    const val FITS = 11

    /**
     * null when [title] fits; otherwise exactly [PARTS] non-empty pieces. Each cut is made at the
     * space nearest the even split point when one is close enough, else exactly at that point.
     */
    fun split(title: String): List<String>? {
        val text = title.trim()
        if (text.length <= FITS) return null
        val step = text.length / PARTS
        val slack = step / 2
        var previous = 0
        val cuts = (1 until PARTS).map { i ->
            val ideal = i * text.length / PARTS
            val space = text.indices
                .filter { text[it] == ' ' && abs(it - ideal) <= slack }
                .minByOrNull { abs(it - ideal) }
            // Keep every piece non-empty: strictly after the previous cut, leaving room for the rest.
            val cut = (space ?: ideal).coerceIn(previous + 1, text.length - (PARTS - i))
            previous = cut
            cut
        }
        val bounds = listOf(0) + cuts + text.length
        return bounds.zipWithNext { a, b -> text.substring(a, b).trim() }
            .mapIndexed { i, piece -> piece.ifEmpty { text.substring(bounds[i], bounds[i + 1]) } }
    }
}
