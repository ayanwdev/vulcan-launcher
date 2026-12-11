package dev.vulcanlauncher.home

import dev.vulcanlauncher.model.AT_A_GLANCE
import dev.vulcanlauncher.model.Item
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AtAGlanceTest {
    private fun place(x: Int, y: Int, w: Int) = Triple(x, y, w)

    @Test
    fun takesTheFirstFreeRowAtTheGridsWidth() {
        val placed = withAtAGlance(emptyList(), pages = 1, cols = 5, rows = 6, sub = 1, on = true)
        assertEquals(1, placed.size)
        assertEquals(AT_A_GLANCE, placed[0].action)
        assertEquals(place(0, 0, 5), place(placed[0].x, placed[0].y, placed[0].w))
    }

    @Test
    fun keepsItsRowWhileItFits() {
        val there = Item(0, 0, 2, 5, 1, action = AT_A_GLANCE)
        assertEquals(listOf(there), withAtAGlance(listOf(there), 1, 5, 6, 1, true))
    }

    @Test
    fun widensToTheGridWhenTheGridGrows() {
        val there = Item(0, 0, 2, 5, 1, action = AT_A_GLANCE)
        val wider = withAtAGlance(listOf(there), 1, 6, 6, 1, true).single()
        assertEquals(6, wider.w)
        assertEquals(0, wider.x)
    }

    @Test
    fun offRemovesItAndNothingElse() {
        val icon = Item(0, 3, 3, pkg = "p")
        val there = Item(0, 0, 2, 5, 1, action = AT_A_GLANCE)
        assertEquals(listOf(icon), withAtAGlance(listOf(there, icon), 1, 5, 6, 1, false))
    }

    @Test
    fun onlyOne() {
        val a = Item(0, 0, 0, 5, 1, action = AT_A_GLANCE)
        val b = Item(0, 0, 1, 5, 1, action = AT_A_GLANCE)
        assertEquals(listOf(a), withAtAGlance(listOf(a, b), 1, 5, 6, 1, true))
    }

    @Test
    fun itIsABlockAndNotAnAction() {
        val i = Item(0, 0, 0, 10, 1, action = AT_A_GLANCE)
        assertTrue(i.isAtAGlance && i.isBlock)
        assertFalse(i.isAction)
    }
}
