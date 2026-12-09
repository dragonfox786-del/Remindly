package com.eventstracker.widgets

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class TitleChunksTest {

    @Test
    fun `short names are not split`() {
        assertNull(TitleChunks.split("Maya"))
        assertNull(TitleChunks.split("Vaishnav"))
        assertEquals(1, TitleChunks.partsFor("LabTestSoon"))
    }

    @Test
    fun `wide capitals split sooner`() {
        assertEquals(listOf("SHUBHAM", "WAN"), TitleChunks.split("SHUBHAM WAN"))
    }

    @Test
    fun `piece count grows with length, capped at four`() {
        assertEquals(listOf("LabTestT", "omorrow"), TitleChunks.split("LabTestTomorrow")) // 15
        assertEquals(3, TitleChunks.partsFor("x".repeat(30)))
        assertEquals(4, TitleChunks.partsFor("LabTestVeryLongEventNameForMarqueeCheck")) // 39
        assertEquals(4, TitleChunks.partsFor("x".repeat(200)))
    }

    @Test
    fun `packs whole words into pieces`() {
        // Five word pieces; the overflow joins the last one.
        assertEquals(
            listOf("Ravi", "Sakharkar's", "wedding", "anniversary party"),
            TitleChunks.split("Ravi Sakharkar's wedding anniversary party")
        )
    }

    @Test
    fun `one long word is cut into even pieces that fit`() {
        val parts = TitleChunks.split("LabTestVeryLongEventNameForMarqueeCheck")!!
        assertEquals(4, parts.size)
        assertEquals("LabTestVeryLongEventNameForMarqueeCheck", parts.joinToString(""))
        assertTrue(parts.toString(), parts.all { TitleChunks.width(it) <= TitleChunks.FITS })
    }

    @Test
    fun `pieces are non-empty and match the count`() {
        listOf("A very long name here", "Fifteen chars!!", "x".repeat(80), "a b c d e f g h i j k").forEach { title ->
            val parts = TitleChunks.split(title)!!
            assertEquals(title, TitleChunks.partsFor(title), parts.size)
            assertTrue(title, parts.all { it.isNotEmpty() })
        }
    }
}
