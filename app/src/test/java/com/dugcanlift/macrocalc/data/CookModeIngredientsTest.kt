package com.dugcanlift.macrocalc.data

import org.robolectric.RobolectricTestRunner
import org.junit.runner.RunWith
import com.dugcanlift.kit.CookMode
import com.dugcanlift.kit.IngredientParser
import com.dugcanlift.macrocalc.COOK_BACK
import com.dugcanlift.macrocalc.COOK_BUTTON
import com.dugcanlift.macrocalc.COOK_EDIT
import com.dugcanlift.macrocalc.COOK_INGREDIENTS
import com.dugcanlift.macrocalc.COOK_NEXT
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test

/**
 * Cook mode as this build feeds it: a [Recipe]'s own steps, servings and ingredients straight into
 * the kit's [CookMode] (plan 2 Task 7). The rules themselves are the kit's and tested there.
 */
@RunWith(RobolectricTestRunner::class)
class CookModeIngredientsTest {

    private fun recipe(servings: Double, vararg lines: String, steps: List<String> = listOf("Cook.")) =
        Recipe(name = "R", servings = servings, ingredients = lines.map { IngredientParser.parse(it) }, steps = steps)

    @Test
    fun zeroServingsRecipeScalesAsOne() {
        val r = recipe(0.0, "2 cups rice")
        val mode = CookMode(r.steps, r.servings)
        assertEquals(1.0, mode.servings, 0.0)
        assertEquals(listOf("2 cups rice"), mode.ingredientLines(r.ingredients))
        assertEquals(listOf("4 cups rice"), mode.stepServings(1.0).ingredientLines(r.ingredients))
    }

    @Test
    fun theSheetScalesAndStepTextNeverDoes() {
        val r = recipe(4.0, "4 cups rice", "Salt to taste", steps = listOf("Boil 4 cups of water for 20 minutes.", " ", "Serve."))
        val half = CookMode(r.steps, r.servings).stepServings(-1.0).stepServings(-1.0)
        assertEquals(listOf("2 cups rice", "Salt to taste"), half.ingredientLines(r.ingredients))
        assertEquals(listOf("Boil 4 cups of water for 20 minutes.", "Serve."), half.steps)
        assertEquals("Step 1 of 2", half.stepLabel)
    }

    @Test
    fun nextStopsAtTheLastStep() {
        val last = CookMode(listOf("a", "b"), 2.0).next()
        assertFalse(last.canGoNext)
        assertEquals(last, last.next())
    }

    @Test
    fun aRecipeWithNoStepsSaysSo() {
        val mode = CookMode(recipe(2.0, "1 egg", steps = emptyList()).steps, 2.0)
        assertFalse(mode.hasSteps)
        assertEquals("This recipe has no steps yet.", CookMode.NO_STEPS)
    }

    @Test
    fun theWordsAreTheSpecs() {
        assertEquals(listOf("Cook", "Back", "Next", "Ingredients", "Edit"),
            listOf(COOK_BUTTON, COOK_BACK, COOK_NEXT, COOK_INGREDIENTS, COOK_EDIT))
    }
}
