package com.dugcanlift.macrocalc.data

import org.robolectric.RobolectricTestRunner
import org.junit.runner.RunWith
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** The recipe list's search: LIFT web's `recipeMatchesQuery`, rule for rule. */
@RunWith(RobolectricTestRunner::class)
class RecipeSearchTest {

    private val chilli = Recipe(
        name = "Beef Chilli",
        ingredients = ingredientsFromLines(listOf("500 g beef mince", "1 tin Kidney Beans", "2 tsp cumin"))
    )

    @Test
    fun `search matches title and ingredient`() {
        assertTrue(RecipeSearch.matches(chilli, "chilli"))
        assertTrue(RecipeSearch.matches(chilli, "kidney"))
        assertTrue("a substring of a word", RecipeSearch.matches(chilli, "umi"))
        assertTrue("the line as written, amounts too", RecipeSearch.matches(chilli, "500 g"))
        assertFalse(RecipeSearch.matches(chilli, "chicken"))
    }

    @Test
    fun `search is case insensitive`() {
        assertTrue(RecipeSearch.matches(chilli, "BEEF CHILLI"))
        assertTrue(RecipeSearch.matches(chilli, "kidney beans"))
        assertTrue(RecipeSearch.matches(chilli, "  Cumin  "))
    }

    @Test
    fun `empty query matches all`() {
        assertTrue(RecipeSearch.matches(chilli, ""))
        assertTrue(RecipeSearch.matches(chilli, "   "))
        assertTrue(RecipeSearch.matches(Recipe(name = ""), ""))
    }

    @Test
    fun `no fuzzy match and no word reordering`() {
        assertFalse(RecipeSearch.matches(chilli, "chili"))
        assertFalse(RecipeSearch.matches(chilli, "chilli beef"))
    }

    @Test
    fun `the no-match line quotes the query trimmed`() {
        assertEquals("No recipes match “tofu”.", RecipeSearch.noMatch(" tofu "))
    }
}
