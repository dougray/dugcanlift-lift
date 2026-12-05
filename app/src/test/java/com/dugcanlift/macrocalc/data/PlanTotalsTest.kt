package com.dugcanlift.macrocalc.data

import androidx.test.core.app.ApplicationProvider
import com.dugcanlift.kit.PlanDayTotals
import com.dugcanlift.kit.RecipeNutrition
import com.dugcanlift.macrocalc.MacroResult
import kotlinx.coroutines.test.runTest
import org.json.JSONObject
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import java.io.File
import java.security.MessageDigest

/**
 * Day totals in Cook -> Plan (LIFT superproject spec `2026-11-30-plan-day-totals-design.md`,
 * "Behavior to pin in tests" 1-6, as they apply to LIFT Android). The words are the kit's
 * [PlanDayTotals]; this checks what LIFT hands it. `fixtures/plan-day-totals-cases.json` and its
 * `.sha256` are dugcanlift-kit's bytes: copy both from `dugcanlift-kit/data/` together, never edit
 * either here and never regenerate them from this code.
 */
@RunWith(RobolectricTestRunner::class)
class PlanTotalsTest {

    private val context get() = ApplicationProvider.getApplicationContext<android.content.Context>()

    // Process-wide singletons Robolectric's classloader reuses; see ShoppingAdditionsTest.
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

    private fun repo() = RecipeRepository.get(context)

    private val day = "2026-12-02"

    private fun nutrition(calories: Double, protein: Double, carbs: Double, fat: Double, fiber: Double? = null) =
        RecipeNutrition(calories = calories, proteinG = protein, carbsG = carbs, fatG = fat, fiberG = fiber)

    private fun planned(n: RecipeNutrition?, servings: Double = 1.0, date: String = day, meal: Meal = Meal.DINNER) =
        PlannedMeal(recipeId = "r", date = date, meal = meal.name, servings = servings, recipeName = "R", snapshotNutrition = n)

    // MARK: - 1. The shared fixture, through LIFT's own path

    private fun resourceBytes(name: String) =
        javaClass.classLoader!!.getResourceAsStream("fixtures/$name")!!.readBytes()

    private fun figures(o: Any?): PlanDayTotals.Figures? =
        if (o == null || o == JSONObject.NULL) null else (o as JSONObject).let {
            PlanDayTotals.Figures(it.getDouble("calories"), it.getDouble("proteinG"), it.getDouble("carbsG"), it.getDouble("fatG"))
        }

    @Test
    fun `the plan day totals fixture is the kit's bytes`() {
        val sum = String(resourceBytes("plan-day-totals-cases.sha256"), Charsets.UTF_8).trim()
        assertTrue(sum.matches(Regex("[0-9a-f]{64}")))
        val actual = MessageDigest.getInstance("SHA-256").digest(resourceBytes("plan-day-totals-cases.json"))
            .joinToString("") { "%02x".format(it) }
        assertEquals(
            "plan-day-totals-cases.json does not match its .sha256. Copy dugcanlift-kit/data/" +
                "plan-day-totals-cases.json AND plan-day-totals-cases.sha256 over together; never edit either here.",
            sum, actual
        )
    }

    /**
     * Each case's meals become planned meals (a per-serving snapshot at one serving, a missing one
     * as a meal whose recipe never had macros) and go through [PlanTotals.meals]. A goal that is
     * whole numbers also goes through [PlanTotals.lines] as the [MacroResult] [GoalStore] saves.
     */
    @Test
    fun `every fixture case gives its lines`() {
        val cases = JSONObject(String(resourceBytes("plan-day-totals-cases.json"), Charsets.UTF_8)).getJSONArray("cases")
        assertEquals(11, cases.length())
        var throughGoalStoreShape = 0
        for (i in 0 until cases.length()) {
            val c = cases.getJSONObject(i)
            val id = c.getString("id")
            val plan = c.getJSONArray("meals").let { a ->
                (0 until a.length()).map { j ->
                    planned(figures(a.get(j))?.let { nutrition(it.calories, it.proteinG, it.carbsG, it.fatG) })
                }
            }
            val want = c.getJSONArray("lines").let { a -> (0 until a.length()).map { a.getString(it) } }
            val goal = figures(c.get("goal"))
            assertEquals(id, want, PlanDayTotals.lines(PlanTotals.meals(plan, day), goal))

            val whole = goal?.let { g -> listOf(g.calories, g.proteinG, g.carbsG, g.fatG).all { it == Math.rint(it) } } ?: true
            if (whole) {
                val saved = goal?.let { MacroResult(it.calories.toInt(), it.proteinG.toInt(), it.fatG.toInt(), it.carbsG.toInt(), 30) }
                assertEquals(id, want, PlanTotals.lines(plan, day, saved))
                throughGoalStoreShape++
            }
        }
        assertEquals(10, throughGoalStoreShape)
    }

    // MARK: - 2. A meal without nutrition is never zero

    @Test
    fun `a meal without nutrition is left out and counted, never added as zero`() {
        val goal = MacroResult(calories = 2000, proteinG = 150, fatG = 60, carbsG = 200, fiberG = 30)
        val dinner = planned(nutrition(600.0, 40.0, 50.0, 20.0))
        val noMacros = planned(null, meal = Meal.LUNCH)
        val notSet = planned(nutrition(0.0, 0.0, 0.0, 0.0, fiber = 8.0), meal = Meal.BREAKFAST)

        assertEquals(
            listOf("600 of 2000 kcal · from 1 of 3 meals", "Protein 40 of 150 g · Carbs 50 of 200 g · Fat 20 of 60 g"),
            PlanTotals.lines(listOf(dinner, noMacros, notSet), day, goal)
        )
        // Every meal with nutrition: no "from" clause.
        assertEquals("600 of 2000 kcal", PlanTotals.lines(listOf(dinner), day, goal).first())
        // No meal with nutrition, or no meal at all: nothing.
        assertEquals(emptyList<String>(), PlanTotals.lines(listOf(noMacros, notSet), day, goal))
        assertEquals(emptyList<String>(), PlanTotals.lines(emptyList(), day, goal))
        // Another day's meals are not this day's.
        assertEquals(emptyList<String>(), PlanTotals.lines(listOf(planned(nutrition(600.0, 40.0, 50.0, 20.0), date = "2026-12-03")), day, goal))
    }

    // MARK: - 3. No goal, and no placeholder goal

    @Test
    fun `with no goal saved the day reads totals only`() {
        // GoalStore has nothing until the calculator saves (goal_set), so a fresh install has no
        // placeholder to show.
        val saved = GoalStore.get(context).get()
        assertNull(saved)
        val plan = listOf(planned(nutrition(520.0, 38.0, 45.0, 18.0)), planned(nutrition(560.0, 41.0, 52.0, 19.0), servings = 2.0))
        assertEquals(listOf("1640 kcal", "Protein 120 g · Carbs 149 g · Fat 56 g"), PlanTotals.lines(plan, day, saved))

        GoalStore.get(context).save(MacroResult(calories = 1748, proteinG = 160, fatG = 49, carbsG = 167, fiberG = 30))
        assertEquals(
            listOf("1640 of 1748 kcal", "Protein 120 of 160 g · Carbs 149 of 167 g · Fat 56 of 49 g"),
            PlanTotals.lines(plan, day, GoalStore.get(context).get())
        )

        GoalStore.get(context).clear()
        assertNull(GoalStore.get(context).get())
        assertEquals("1640 kcal", PlanTotals.lines(plan, day, GoalStore.get(context).get()).first())
        // A goal of 0 kcal is no goal.
        assertEquals("1640 kcal", PlanTotals.lines(plan, day, MacroResult(0, 160, 49, 167, 30)).first())
    }

    // MARK: - 5. Each meal's figure is the planned meal's own snapshot, scaled and unrounded

    @Test
    fun `each meal contributes its own snapshot scaled by servings or grams`() = runTest {
        val r = repo()
        val stew = Recipe(name = "Stew", servings = 4.0, nutritionPerServing = nutrition(412.6, 31.3, 40.55, 12.25, fiber = 6.0))
        val loaf = Recipe(name = "Loaf", servings = 8.0, totalWeightGrams = 960.0, nutritionPerServing = nutrition(240.0, 9.0, 44.0, 3.0))
        val unknown = Recipe(name = "Unknown", servings = 2.0)
        listOf(stew, loaf, unknown).forEach { r.addRecipe(it) }
        r.plan(stew, day, Meal.DINNER, servings = 1.5)
        r.plan(loaf, day, Meal.BREAKFAST, amountGrams = 150.0)
        r.plan(unknown, day, Meal.LUNCH, servings = 2.0)
        r.plan(stew, "2026-12-03", Meal.DINNER, servings = 1.0)

        val plan = r.plan.value
        val stewMeal = plan.single { it.recipeName == "Stew" && it.date == day }
        val loafMeal = plan.single { it.recipeName == "Loaf" }
        val unknownMeal = plan.single { it.recipeName == "Unknown" }

        // Servings: the per-serving snapshot times servings.
        val stewSnap = stewMeal.snapshotNutrition!!
        assertEquals(
            PlanDayTotals.Figures(stewSnap.calories * 1.5, stewSnap.proteinG * 1.5, stewSnap.carbsG * 1.5, stewSnap.fatG * 1.5),
            PlanTotals.figures(stewMeal)
        )
        // Grams: the per-gram snapshot times grams, not the per-serving one times servings (1.0).
        val perGram = loafMeal.snapshotNutritionPerGram!!
        assertEquals(1.0, loafMeal.servings, 0.0)
        assertEquals(
            PlanDayTotals.Figures(perGram.calories * 150.0, perGram.proteinG * 150.0, perGram.carbsG * 150.0, perGram.fatG * 150.0),
            PlanTotals.figures(loafMeal)
        )
        assertEquals(300.0, PlanTotals.figures(loafMeal)!!.calories, 1e-9) // 240 * 8 / 960 * 150
        // A recipe that never had macros has no figures.
        assertNull(PlanTotals.figures(unknownMeal))

        // The day's list is exactly those three, in the plan's order, unrounded.
        assertEquals(
            plan.filter { it.date == day }.map { it.scaledNutrition?.let { n -> PlanDayTotals.Figures(n) } },
            PlanTotals.meals(plan, day)
        )
        assertEquals(3, PlanTotals.meals(plan, day).size)
        // The row's calories read the same scaled figure; the row rounds on its own.
        assertEquals(stewSnap.calories * 1.5, stewMeal.scaledNutrition!!.calories, 0.0)

        assertEquals(
            listOf("919 kcal · from 2 of 3 meals", "Protein 58 g · Carbs 116 g · Fat 22 g"),
            PlanTotals.lines(plan, day, null)
        )
    }

    // MARK: - 6. Nothing reaches a link, and nothing new is stored

    @Test
    fun `day totals change no link and store nothing`() = runTest {
        val r = repo()
        val stew = Recipe(name = "Stew", servings = 4.0, nutritionPerServing = nutrition(412.6, 31.3, 40.55, 12.25))
        r.addRecipe(stew)
        r.plan(stew, day, Meal.DINNER, servings = 1.5)
        GoalStore.get(context).save(MacroResult(calories = 1748, proteinG = 160, fatG = 49, carbsG = 167, fiberG = 30))

        resetSingletons()
        val linkBefore = CoachShareFixture.canonical(CoachShareFixture.buildToday(context).substringAfter('#'))
        val stored = storedBytes()

        resetSingletons()
        repo().load()
        val lines = PlanTotals.lines(repo().plan.value, day, GoalStore.get(context).get())
        assertEquals(2, lines.size)

        assertEquals(stored, storedBytes())
        resetSingletons()
        assertEquals(linkBefore, CoachShareFixture.canonical(CoachShareFixture.buildToday(context).substringAfter('#')))
    }

    /** Every file the app has written, by path, as text: its JSON stores and its preferences. */
    private fun storedBytes(): Map<String, String> {
        val roots = listOf(context.filesDir, File(context.applicationInfo.dataDir, "shared_prefs"))
        return roots.filter { it.exists() }.flatMap { root ->
            root.walkTopDown().filter { it.isFile }.map { it.absolutePath to it.readText() }.toList()
        }.toMap()
    }

    @Test
    fun `fiber alone does not make a meal count`() {
        assertFalse(PlanDayTotals.hasNutrition(PlanTotals.figures(planned(nutrition(0.0, 0.0, 0.0, 0.0, fiber = 9.0)))))
        assertTrue(PlanDayTotals.hasNutrition(PlanTotals.figures(planned(nutrition(0.0, 25.0, 0.0, 0.0)))))
    }
}
