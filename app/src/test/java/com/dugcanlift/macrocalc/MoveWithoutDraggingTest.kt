package com.dugcanlift.macrocalc

import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isDialog
import androidx.compose.ui.test.isPopup
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertIsEnabled
import androidx.test.core.app.ApplicationProvider
import com.dugcanlift.kit.RecipeNutrition
import com.dugcanlift.macrocalc.data.CoachStore
import com.dugcanlift.macrocalc.data.FoodRepository
import com.dugcanlift.macrocalc.data.GoalStore
import com.dugcanlift.macrocalc.data.Meal
import com.dugcanlift.macrocalc.data.PlannedMeal
import com.dugcanlift.macrocalc.data.Recipe
import com.dugcanlift.macrocalc.data.RecipeRepository
import com.dugcanlift.macrocalc.data.RoutineRepository
import com.dugcanlift.macrocalc.data.SettingsStore
import com.dugcanlift.macrocalc.data.WorkoutRepository
import com.dugcanlift.macrocalc.data.todayKey
import com.dugcanlift.macrocalc.ui.theme.DugCanLiftCalcTheme
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.RobolectricTestRunner

/**
 * Spec `2026-12-02-cook-fill-week-drag-collections-duplicate-design.md`, "Behavior to pin in
 * tests" 7: a meal moves through the Move dialog alone, with no drag -- the way touch without
 * dragging, a keyboard, switch control and a screen reader all move one. And a logged meal has no
 * Move at all (6).
 */
@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "w411dp-h891dp")
class MoveWithoutDraggingTest {

    @get:Rule
    val compose = createComposeRule()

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

    private val chili = Recipe(id = "chili", name = "Turkey chili", nutritionPerServing = RecipeNutrition(500.0, 40.0, 40.0, 16.0))

    private fun showPlan() {
        compose.setContent {
            DugCanLiftCalcTheme {
                val feedback = AppFeedback(SnackbarHostState(), rememberCoroutineScope())
                CompositionLocalProvider(LocalAppFeedback provides feedback) { CookScreen() }
            }
        }
        compose.onNodeWithText("Plan").performClick()
        compose.waitForIdle()
    }

    @Test
    fun moveWithoutDragging() {
        val repo = RecipeRepository.get(context)
        val meal = PlannedMeal.of(chili, todayKey(), Meal.DINNER, servings = 1.5)
        runBlocking {
            repo.addRecipe(chili)
            repo.restorePlanned(meal)
        }
        showPlan()

        compose.onNodeWithContentDescription("Move Turkey chili").performScrollTo().performClick()
        compose.onNodeWithText("Move Turkey chili").assertExists()
        val confirm = compose.onNode(hasText("Move") and hasClickAction() and hasAnyAncestor(isDialog()))
        // Nothing has changed yet, so Move waits.
        confirm.assertIsNotEnabled()
        compose.onNodeWithContentDescription("Meal, Dinner").performClick()
        compose.onNode(hasText("Lunch") and hasAnyAncestor(isPopup())).performClick()
        confirm.assertIsEnabled()
        confirm.performClick()
        compose.waitForIdle()

        assertEquals(listOf(meal.copy(meal = Meal.LUNCH.name)), repo.plan.value)
    }

    @Test
    fun testALoggedMealCannotMove() {
        val repo = RecipeRepository.get(context)
        runBlocking {
            repo.addRecipe(chili)
            repo.restorePlanned(PlannedMeal.of(chili, todayKey(), Meal.DINNER).copy(loggedFoodEntryId = "f1"))
        }
        showPlan()
        compose.onNodeWithText("Logged").assertExists()
        compose.onNodeWithContentDescription("Move Turkey chili").assertDoesNotExist()
    }
}
