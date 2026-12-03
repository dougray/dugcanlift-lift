package com.dugcanlift.macrocalc.data

import androidx.test.core.app.ApplicationProvider
import com.dugcanlift.kit.RecipeNutrition
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/**
 * Moving a planned meal (spec `2026-12-02-cook-fill-week-drag-collections-duplicate-design.md`,
 * "20", and "Behavior to pin in tests" 6): only its day and meal change; a logged meal does not
 * move; a move onto its own slot does nothing.
 */
@RunWith(RobolectricTestRunner::class)
class PlanMoveTest {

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

    private val chili = PlannedMeal(
        id = "m1",
        recipeId = "chili",
        date = "2026-12-07",
        meal = Meal.DINNER.name,
        servings = 1.5,
        amountGrams = 350.0,
        recipeName = "Turkey chili",
        snapshotNutrition = RecipeNutrition(calories = 420.0, proteinG = 38.0, carbsG = 30.0, fatG = 14.0),
        snapshotNutritionPerGram = RecipeNutrition(calories = 1.1, proteinG = 0.1, carbsG = 0.08, fatG = 0.04),
        fromCoach = true,
        coachName = "Sam"
    )
    private val oats = PlannedMeal(id = "m2", recipeId = "oats", date = "2026-12-08", meal = Meal.BREAKFAST.name, recipeName = "Oats")

    @Test
    fun testMoveChangesOnlyDayAndMeal() {
        val moved = PlanMove.move(listOf(chili, oats), "m1", "2026-12-08", Meal.LUNCH)
        assertEquals(chili.copy(date = "2026-12-08", meal = Meal.LUNCH.name), moved[0])
        assertSame(oats, moved[1])
        // The order of the plan is kept: a move is a field change, not a remove and add.
        assertEquals(listOf("m1", "m2"), moved.map { it.id })
    }

    @Test
    fun testMoveToItsOwnSlotIsANoOp() {
        val plan = listOf(chili, oats)
        assertSame(plan, PlanMove.move(plan, "m1", "2026-12-07", Meal.DINNER))
        assertFalse(PlanMove.changes(chili, "2026-12-07", Meal.DINNER))
        assertTrue(PlanMove.changes(chili, "2026-12-07", Meal.LUNCH))
        assertTrue(PlanMove.changes(chili, "2026-12-08", Meal.DINNER))
    }

    @Test
    fun testALoggedMealCannotMove() {
        val logged = chili.copy(loggedFoodEntryId = "f1")
        assertFalse(PlanMove.canMove(logged))
        assertTrue(PlanMove.canMove(chili))
        val plan = listOf(logged)
        assertSame(plan, PlanMove.move(plan, "m1", "2026-12-08", Meal.LUNCH))
    }

    @Test
    fun aMissingMealMovesNothing() {
        val plan = listOf(chili)
        assertSame(plan, PlanMove.move(plan, "nope", "2026-12-08", Meal.LUNCH))
    }

    /** Onto an occupied slot it goes beside what is there: nothing is swapped or replaced. */
    @Test
    fun aDropOnAnOccupiedSlotAddsBeside() {
        val moved = PlanMove.move(listOf(chili, oats), "m1", "2026-12-08", Meal.BREAKFAST)
        assertEquals(2, moved.size)
        assertEquals(listOf("m1", "m2"), moved.filter { it.date == "2026-12-08" && it.meal == Meal.BREAKFAST.name }.map { it.id })
    }

    @Test
    fun theAnnouncementSaysWhereItWent() {
        assertEquals("Moved Turkey chili to Tuesday, dinner.", PlanMove.announcement("Turkey chili", "Tuesday", Meal.DINNER))
        assertEquals("Moved Oats to Today, breakfast.", PlanMove.announcement("Oats", "Today", Meal.BREAKFAST))
        assertEquals("Move Turkey chili", PlanMove.title("Turkey chili"))
    }

    @Test
    fun theRepositoryMovesAndKeepsTheRow() = runTest {
        val repo = RecipeRepository.get(context)
        repo.restorePlanned(chili)
        repo.restorePlanned(oats)
        assertTrue(repo.move("m1", "2026-12-09", Meal.SNACK))
        val expected = chili.copy(date = "2026-12-09", meal = Meal.SNACK.name)
        assertEquals(listOf(expected, oats), repo.plan.value)
        // On disk too.
        RecipeRepository::class.java.getDeclaredField("instance").apply { isAccessible = true }.set(null, null)
        assertEquals(listOf(expected, oats), RecipeRepository.get(context).planForBackup())
        // Its own slot, and a logged meal: nothing written.
        assertFalse(RecipeRepository.get(context).move("m1", "2026-12-09", Meal.SNACK))
    }

    /** The drag carries the meal's id only, and reads back only a drag of ours. */
    @Test
    fun theDragCarriesOnlyTheId() {
        assertEquals("m1", PlanMove.idFromDrag(PlanMove.DRAG_LABEL, "m1"))
        assertEquals(null, PlanMove.idFromDrag("something else", "m1"))
        assertEquals(null, PlanMove.idFromDrag(PlanMove.DRAG_LABEL, ""))
    }
}
