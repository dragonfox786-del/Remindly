package com.eventstracker.ui.components

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.Row
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight

private const val ROLL_MS = 380

/** One digit that rolls vertically when it changes: up when it grows, down when it shrinks. */
@Composable
private fun RollingDigit(
    digit: Char,
    style: TextStyle,
    color: Color,
    fontWeight: FontWeight?
) {
    AnimatedContent(
        targetState = digit,
        transitionSpec = {
            val up = targetState > initialState
            val enter = slideInVertically(tween(ROLL_MS)) { h -> if (up) h else -h } +
                fadeIn(tween(ROLL_MS))
            val exit = slideOutVertically(tween(ROLL_MS)) { h -> if (up) -h else h } +
                fadeOut(tween(ROLL_MS / 2))
            (enter togetherWith exit).using(SizeTransform(clip = true))
        },
        label = "rollingDigit"
    ) { d ->
        Text(
            text = d.toString(),
            style = style,
            color = color,
            fontWeight = fontWeight,
            maxLines = 1,
            softWrap = false
        )
    }
}

private fun splitDigitRuns(text: String): List<Pair<Boolean, String>> {
    val out = ArrayList<Pair<Boolean, String>>()
    var i = 0
    while (i < text.length) {
        val isDigit = text[i] in '0'..'9'
        var j = i
        while (j < text.length && (text[j] in '0'..'9') == isDigit) j++
        out.add(isDigit to text.substring(i, j))
        i = j
    }
    return out
}

/**
 * Renders [text] with every digit animating vertically when it changes (odometer style).
 * Non-digit parts are plain text, so the surrounding wording is untouched. Falls back to a
 * plain [Text] when there are no digits or system animations are off.
 */
@Composable
fun RollingText(
    text: String,
    modifier: Modifier = Modifier,
    style: TextStyle = MaterialTheme.typography.bodyMedium,
    color: Color = LocalContentColor.current,
    fontWeight: FontWeight? = null
) {
    val animationsOn = rememberAnimationsEnabled()
    val segments = remember(text) { splitDigitRuns(text) }
    if (!animationsOn || segments.none { it.first }) {
        Text(
            text = text,
            modifier = modifier,
            style = style,
            color = color,
            fontWeight = fontWeight,
            maxLines = 1
        )
        return
    }
    Row(modifier = modifier, verticalAlignment = Alignment.CenterVertically) {
        segments.forEachIndexed { index, (isDigit, part) ->
            key(index) {
                if (isDigit) {
                    Row {
                        part.forEachIndexed { digitIndex, ch ->
                            key(digitIndex) { RollingDigit(ch, style, color, fontWeight) }
                        }
                    }
                } else {
                    Text(
                        text = part,
                        style = style,
                        color = color,
                        fontWeight = fontWeight,
                        maxLines = 1,
                        softWrap = false
                    )
                }
            }
        }
    }
}

/** Convenience for a lone number. */
@Composable
fun RollingNumber(
    value: Int,
    modifier: Modifier = Modifier,
    style: TextStyle = MaterialTheme.typography.displayMedium,
    color: Color = LocalContentColor.current,
    fontWeight: FontWeight? = null
) {
    RollingText(
        text = value.toString(),
        modifier = modifier,
        style = style,
        color = color,
        fontWeight = fontWeight
    )
}
