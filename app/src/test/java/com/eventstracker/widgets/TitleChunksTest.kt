package com.eventstracker.widgets

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class TitleChunksTest {

    @Test
    fun `short names are not split`() {
        assertNull(TitleChunks.split("Maya"))
        assertNull(TitleChunks.split("Exactly14chars"))
    }

    @Test
    fun `splits at spaces near the thirds`() {
        assertEquals(
            listOf("Ravi Sakharkar's", "wedding", "anniversary party"),
            TitleChunks.split("Ravi Sakharkar's wedding anniversary party")
        )
    }

    @Test
    fun `one long word is cut into three even pieces`() {
        val parts = TitleChunks.split("LabTestVeryLongEventNameForMarqueeCheck")!!
        assertEquals(3, parts.size)
        assertEquals("LabTestVeryLongEventNameForMarqueeCheck", parts.joinToString(""))
        assertTrue(parts.all { it.length in 12..14 })
    }

    @Test
    fun `always three non-empty pieces`() {
        listOf("A very long name here", "Fifteen chars!!", "x".repeat(80), "a b c d e f g h i j k").forEach { title ->
            val parts = TitleChunks.split(title)!!
            assertEquals(title, 3, parts.size)
            assertTrue(title, parts.all { it.isNotEmpty() })
        }
    }
}
