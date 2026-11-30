package com.dugcanlift.macrocalc.data

import com.dugcanlift.kit.RecipeText
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Print's pages, as Coach Android's `PlanPrintoutTest` checks its week: a text longer than a page
 * runs on, with every line placed once and in order. (Robolectric has no native `PdfDocument`, so
 * the drawing itself is not written here; the lines and the pagination are pure.)
 */
class TextPrintoutTest {

    @Test
    fun `the title is first, blank lines are space, and nothing is dropped`() {
        val text = RecipeText.text("Toast", 1.0, listOf("1 slice bread"), listOf("Toast it."), null)
        val lines = TextPrintout.lines(text)
        assertEquals(listOf("Toast", "1 serving", "Ingredients", "- 1 slice bread", "Steps", "1. Toast it."),
            lines.map { it.text })
        assertEquals(TextPrintout.Style.TITLE, lines.first().style)
        assertTrue(lines.drop(1).all { it.style == TextPrintout.Style.BODY })
        assertEquals(TextPrintout.PARAGRAPH_GAP, lines[2].before, 0f)
        assertEquals(0f, lines[3].before, 0f)
        assertEquals(text.lines().count { it.isNotBlank() }, lines.size)
    }

    @Test
    fun `a long recipe runs onto a second page with no line lost`() {
        val ingredients = (1..90).map { "$it g ingredient number $it" }
        val steps = (1..30).map { "Step $it of a long method." }
        val lines = TextPrintout.lines(RecipeText.text("Long stew", 8.0, ingredients, steps, null))
        // 11 pt text measures about 13 pt a line.
        val pages = TextPrintout.paginate(lines.map { 13f }, lines.map { it.before })
        assertTrue("124 lines should not fit one page", pages.size > 1)
        assertEquals("every line is placed once, in order", lines.indices.toList(), pages.flatten())
        assertEquals(4 + 90 + 30, pages.sumOf { it.size })
        pages.forEach { page ->
            val used = page.mapIndexed { i, index -> 13f + if (i == 0) 0f else lines[index].before }.sum()
            assertTrue("a page holds no more than its printable height", used <= 792f - 2 * 54f)
        }
    }

    @Test
    fun `a short text is one page and nothing is one empty page`() {
        assertEquals(listOf(listOf(0, 1, 2)), TextPrintout.paginate(listOf(24f, 12f, 13f), listOf(0f, 0f, 10f)))
        assertEquals(listOf(emptyList<Int>()), TextPrintout.paginate(emptyList(), emptyList()))
        assertEquals(listOf(listOf(0), listOf(1)), TextPrintout.paginate(listOf(20f, 900f), listOf(0f, 6f)))
    }

    @Test
    fun `the PDF is named for the title`() {
        assertEquals("Neapolitan dough, 6 × 425 g.pdf", TextPrintout.fileName("Neapolitan dough, 6 × 425 g"))
        assertEquals("Pan Sicilian dough.pdf", TextPrintout.fileName("Pan / Sicilian dough"))
        assertEquals("LIFT.pdf", TextPrintout.fileName("  "))
    }
}
