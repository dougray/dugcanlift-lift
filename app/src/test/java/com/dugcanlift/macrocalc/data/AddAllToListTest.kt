package com.dugcanlift.macrocalc.data

import androidx.test.core.app.ApplicationProvider
import com.dugcanlift.kit.IngredientParser
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/**
 * "Add all to the list" (spec `2026-12-02-cook-fill-week-drag-collections-duplicate-design.md`,
 * "30", and "Behavior to pin in tests" 8): the recipes shown, at the servings chosen, aggregated
 * once into added lines, exactly as "Add ingredients" adds one recipe.
 */
@RunWith(RobolectricTestRunner::class)
class AddAllToListTest {

    private val context get() = ApplicationProvider.getApplicationContext<android.content.Context>()

    @Before
    @After
    fun resetSingletons() {
        listOf(FoodRepository::class.java, WorkoutRepository::class.java,
               RoutineRepository::class.java, RecipeRepository::class.java,
               CoachStore::class.java, SettingsStore::class.java, GoalStore::class.java).forEach {
            val field = it.getDeclaredField("instance")
            field.isAccessible = true
            field.set(null, null)
        }
    }

    private fun recipe(name: String, servings: Double, tags: List<String>, vararg lines: String) =
        Recipe(name = name, servings = servings, tags = tags, ingredients = lines.map { IngredientParser.parse(it) })

    private val turkey = recipe("Roast turkey", 8.0, listOf("Thanksgiving"), "5000 g turkey", "100 g butter", "salt to taste")
    private val stuffing = recipe("Cornbread stuffing", 6.0, listOf("Thanksgiving"), "400 g cornbread", "50 g butter")
    private val sauce = recipe("Cranberry sauce", 4.0, listOf("thanksgiving"))
    private val chili = recipe("Turkey chili", 6.0, listOf("dinner"), "500 g ground turkey")
    private val library = listOf(chili, sauce, turkey, stuffing)

    @Test
    fun testAddAllUsesTheRecipesShown() {
        // The chip and the search both apply, and the list's own order (by name).
        assertEquals(
            listOf(stuffing, sauce, turkey),
            RecipeSearch.shown(library, query = "", tag = "Thanksgiving")
        )
        assertEquals(listOf(turkey), RecipeSearch.shown(library, query = "turkey", tag = "Thanksgiving"))
        assertEquals(listOf(turkey, chili), RecipeSearch.shown(library, query = "turkey", tag = null))
    }

    @Test
    fun theLinesAreOneAggregateOfThePortions() {
        val texts = AddAll.texts(listOf(turkey to 8.0, stuffing to 12.0, sauce to 4.0))
        // Butter from two recipes is one line: 100 g + 50 g x 2.
        assertEquals(
            listOf("butter, 200 g", "cornbread, 800 g", "salt to taste", "turkey, 5000 g"),
            texts
        )
        // The same aggregate the plan and Add ingredients use: one portion is Add ingredients.
        assertEquals(AddIngredients.texts(turkey, 4.0), AddAll.texts(listOf(turkey to 4.0)))
        assertEquals(
            ShoppingList.build(
                listOf(PlannedMeal(recipeId = turkey.id, servings = 8.0), PlannedMeal(recipeId = stuffing.id, servings = 12.0)),
                mapOf(turkey.id to turkey, stuffing.id to stuffing)
            ).map(ShoppingRows::addedItemText),
            AddAll.texts(listOf(turkey to 8.0, stuffing to 12.0))
        )
    }

    @Test
    fun eachRecipeStartsAtItsOwnServings() {
        assertEquals(mapOf(turkey.id to 8.0, sauce.id to 4.0), AddAll.startingServings(listOf(turkey, sauce)))
        // The stepper's floor, as Add ingredients has it: never under 0.5, and a broken 0 reads 1.
        assertEquals(mapOf("r" to 1.0), AddAll.startingServings(listOf(Recipe(id = "r", name = "R", servings = 0.0))))
        assertEquals(mapOf("q" to 0.5), AddAll.startingServings(listOf(Recipe(id = "q", name = "Q", servings = 0.25))))
    }

    @Test
    fun theSheetSaysWhatItHolds() {
        assertEquals("Thanksgiving · 3 recipes", AddAll.heading("Thanksgiving", 3))
        assertEquals("Thanksgiving · 1 recipe", AddAll.heading("Thanksgiving", 1))
        assertEquals("Add all to the list", AddAll.TITLE)
        assertEquals("No ingredients", AddAll.NO_INGREDIENTS)
        assertFalse(AddIngredients.canAdd(sauce))
        assertTrue(AddIngredients.canAdd(turkey))
    }

    @Test
    fun addingThemAddsAddedLinesThatNeverMerge() = runTest {
        val repo = RecipeRepository.get(context)
        repo.addItems(listOf("butter, 10 g"))
        val count = repo.addItems(AddAll.texts(listOf(turkey to 8.0, stuffing to 6.0)))
        assertEquals(4, count)
        assertEquals(
            listOf("butter, 10 g", "butter, 150 g", "cornbread, 400 g", "salt to taste", "turkey, 5000 g"),
            repo.addedItems.value.map { it.text }
        )
    }
}
