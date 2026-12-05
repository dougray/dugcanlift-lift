package com.dugcanlift.macrocalc.data

import androidx.test.core.app.ApplicationProvider
import com.dugcanlift.kit.FillWeek
import com.dugcanlift.kit.PlanDayTotals
import com.dugcanlift.kit.RecipeNutrition
import com.dugcanlift.macrocalc.MacroResult
import kotlinx.coroutines.test.runTest
import org.json.JSONArray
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
import java.security.MessageDigest

/**
 * Fill my week (spec `2026-12-02-cook-fill-week-drag-collections-duplicate-design.md`, "19", and
 * "Behavior to pin in tests" 1-4): what LIFT hands the kit's [FillWeek], the review before anything
 * is booked, and the booking. `fixtures/fill-week-cases.json` and its `.sha256` are
 * dugcanlift-kit's bytes: copy both from `dugcanlift-kit/data/` together, never edit either here
 * and never regenerate them from this code.
 */
@RunWith(RobolectricTestRunner::class)
class FillWeekTest {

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

    private fun resourceBytes(name: String) =
        javaClass.classLoader!!.getResourceAsStream("fixtures/$name")!!.readBytes()

    private fun nutrition(kcal: Double, p: Double = 0.0, c: Double = 0.0, f: Double = 0.0) =
        RecipeNutrition(calories = kcal, proteinG = p, carbsG = c, fatG = f)

    private val goal = MacroResult(calories = 1800, proteinG = 150, fatG = 60, carbsG = 170, fiberG = 30)
    private val days = listOf("2026-12-07", "2026-12-08")

    private val oats = Recipe(id = "oats", name = "Overnight oats", servings = 1.0, nutritionPerServing = nutrition(400.0, 20.0, 60.0, 10.0), tags = listOf("breakfast"))
    private val bowl = Recipe(id = "bowl", name = "Chicken burrito bowl", servings = 4.0, nutritionPerServing = nutrition(600.0, 45.0, 60.0, 18.0))
    private val chili = Recipe(id = "chili", name = "Turkey chili", servings = 6.0, nutritionPerServing = nutrition(500.0, 40.0, 40.0, 16.0))
    private val curry = Recipe(id = "curry", name = "Lentil curry", servings = 4.0, nutritionPerServing = nutrition(550.0, 25.0, 80.0, 14.0))
    private val salad = Recipe(id = "salad", name = "Side salad", servings = 2.0)
    private val library = listOf(oats, bowl, chili, curry, salad)

    // MARK: - 1. The kit's cases, through LIFT's own wiring

    @Test
    fun fillCasesAreTheKitsBytes() {
        val sum = String(resourceBytes("fill-week-cases.sha256"), Charsets.UTF_8).trim()
        val actual = MessageDigest.getInstance("SHA-256").digest(resourceBytes("fill-week-cases.json"))
            .joinToString("") { "%02x".format(it) }
        assertEquals(
            "Copy dugcanlift-kit/data/fill-week-cases.json AND .sha256 over together; never edit either here.",
            sum, actual
        )
    }

    private fun number(o: Any?): Double = when (o) {
        is Number -> o.toDouble()
        "NaN" -> Double.NaN
        "Infinity" -> Double.POSITIVE_INFINITY
        "-Infinity" -> Double.NEGATIVE_INFINITY
        else -> error("not a figure: $o")
    }

    private fun nutritionOf(o: Any?): RecipeNutrition? =
        if (o == null || o == JSONObject.NULL) null else (o as JSONObject).let {
            RecipeNutrition(calories = number(it.get("calories")), proteinG = number(it.get("proteinG")),
                carbsG = number(it.get("carbsG")), fatG = number(it.get("fatG")))
        }

    private fun strings(a: JSONArray?) = if (a == null) emptyList() else (0 until a.length()).map { a.getString(it) }

    /**
     * Each case's input as this app holds it -- [Recipe]s, [PlannedMeal]s booked at one serving, the
     * goal as the calculator saves it, the slots as [Meal]s -- through [FillWeekInput.request], so
     * the case checks the wiring as well as the kit.
     */
    @Test
    fun testFillCasesFromTheKitFixture() {
        val cases = JSONObject(String(resourceBytes("fill-week-cases.json"), Charsets.UTF_8)).getJSONArray("cases")
        assertTrue(cases.length() >= 24)
        val failures = mutableListOf<String>()
        for (i in 0 until cases.length()) {
            val c = cases.getJSONObject(i)
            val recipes = c.getJSONArray("recipes").let { a ->
                (0 until a.length()).map { j ->
                    val r = a.getJSONObject(j)
                    Recipe(id = r.getString("id"), name = r.getString("name"),
                        nutritionPerServing = nutritionOf(r.opt("perServing")), tags = strings(r.optJSONArray("tags")))
                }
            }
            val plan = c.getJSONArray("planned").let { a ->
                (0 until a.length()).map { j ->
                    val p = a.getJSONObject(j)
                    PlannedMeal(recipeId = p.getString("recipeId"), date = p.getString("day"),
                        meal = FillWeekInput.meal(p.getString("slot"))!!.name, servings = 1.0,
                        snapshotNutrition = nutritionOf(p.opt("figures")))
                }
            }
            val g = c.optJSONObject("goal")?.let {
                MacroResult(calories = it.getInt("calories"), proteinG = it.getInt("proteinG"),
                    fatG = it.getInt("fatG"), carbsG = it.getInt("carbsG"), fiberG = 0)
            }
            val request = FillWeekInput.request(
                today = c.getString("today"),
                days = strings(c.getJSONArray("days")),
                slots = strings(c.getJSONArray("slots")).map { FillWeekInput.meal(it)!! }.toSet(),
                goal = g,
                chip = if (c.isNull("chip")) null else c.getString("chip"),
                recipes = recipes,
                plan = plan
            )
            val result = FillWeek.suggest(request)
            val expect = c.getJSONObject("expect")
            val picks = expect.getJSONArray("picks").let { a ->
                (0 until a.length()).map { j ->
                    val p = a.getJSONObject(j)
                    FillWeek.Pick(p.getString("day"), p.getString("slot"), p.getString("recipeId"), p.getDouble("servings"))
                }
            }
            if (result.picks != picks) failures += "${c.getString("id")}: ${result.picks}"
            if (FillWeek.summary(result) != strings(expect.getJSONArray("summary"))) failures += "${c.getString("id")}: ${FillWeek.summary(result)}"
        }
        assertEquals(emptyList<String>(), failures)
    }

    // MARK: - The request

    @Test
    fun theRequestIsTheWeekAsLiftHoldsIt() {
        val booked = PlannedMeal.of(bowl, "2026-12-07", Meal.LUNCH, servings = 2.0)
        val elsewhere = PlannedMeal.of(bowl, "2026-12-20", Meal.LUNCH)
        val request = FillWeekInput.request(
            today = "2026-12-07", days = days, slots = setOf(Meal.DINNER, Meal.BREAKFAST),
            goal = goal, chip = "dinner", recipes = library, plan = listOf(elsewhere, booked)
        )
        assertEquals(listOf("breakfast", "dinner"), request.slots)
        assertEquals(PlanDayTotals.Figures(1800.0, 150.0, 170.0, 60.0), request.goal)
        assertEquals("dinner", request.chip)
        // Only the shown days' meals, each at its own scaled snapshot: the figure day totals add.
        assertEquals(listOf(FillWeek.Planned("2026-12-07", "lunch", "bowl", PlanDayTotals.Figures(1200.0, 90.0, 120.0, 36.0))), request.planned)
        assertEquals(FillWeek.Recipe("salad", "Side salad", null, emptyList()), request.recipes.single { it.id == "salad" })
        assertEquals(PlanDayTotals.Figures(400.0, 20.0, 60.0, 10.0), request.recipes.single { it.id == "oats" }.perServing)
    }

    /** A meal planned by weight hands the kit its gram figures, not the whole recipe's. */
    @Test
    fun aMealPlannedByWeightCountsItsGrams() {
        val weighed = bowl.copy(totalWeightGrams = 1200.0)
        val meal = PlannedMeal.of(weighed, "2026-12-07", Meal.LUNCH, servings = 1.0, amountGrams = 300.0)
        val request = FillWeekInput.request("2026-12-07", days, setOf(Meal.DINNER), goal, null, library, listOf(meal))
        assertEquals(600.0, request.planned.single().figures!!.calories, 1e-9)
    }

    @Test
    fun testARecipeWithoutMacrosIsNeverPicked() {
        val zero = Recipe(id = "zero", name = "Zero", nutritionPerServing = nutrition(0.0))
        val result = FillWeek.suggest(
            FillWeekInput.request("2026-12-07", days, Meal.entries.toSet(), goal, null, library + zero, emptyList())
        )
        assertTrue(result.picks.isNotEmpty())
        assertTrue(result.picks.none { it.recipeId == "salad" || it.recipeId == "zero" })
        assertEquals(2, result.recipesWithoutMacros)
    }

    // MARK: - When it is offered

    @Test
    fun fillNeedsAGoalAndARecipeWithMacros() {
        assertEquals("Fill my week needs your goal. Set one first.", FillWeekInput.unavailable(null, library))
        assertEquals("Fill my week needs your goal. Set one first.", FillWeekInput.unavailable(goal.copy(calories = 0), library))
        assertEquals("None of your recipes has macros yet.", FillWeekInput.unavailable(goal, listOf(salad)))
        assertEquals("None of your recipes has macros yet.", FillWeekInput.unavailable(goal, emptyList()))
        assertEquals("None of your recipes has macros yet.",
            FillWeekInput.unavailable(goal, listOf(Recipe(name = "Z", nutritionPerServing = nutrition(0.0)))))
        assertNull(FillWeekInput.unavailable(goal, library))
    }

    @Test
    fun testFillRemembersSlotsOnTheDevice() {
        val settings = SettingsStore.get(context)
        assertEquals(listOf(Meal.BREAKFAST, Meal.LUNCH, Meal.DINNER), settings.fillWeekSlots)
        settings.fillWeekSlots = listOf(Meal.SNACK, Meal.DINNER)
        SettingsStore::class.java.getDeclaredField("instance").apply { isAccessible = true }.set(null, null)
        assertEquals(listOf(Meal.DINNER, Meal.SNACK), SettingsStore.get(context).fillWeekSlots)
        // None is a choice too, and Suggest waits for one.
        SettingsStore.get(context).fillWeekSlots = emptyList()
        assertEquals(emptyList<Meal>(), SettingsStore.get(context).fillWeekSlots)
        assertFalse(FillWeekInput.canSuggest(emptySet()))
        assertTrue(FillWeekInput.canSuggest(setOf(Meal.SNACK)))
        // The key every build uses, and nowhere in a backup.
        assertTrue(context.getSharedPreferences("dcl_settings", 0).contains("fillWeekSlots"))
        assertFalse(BackupStore.build(context).contains("fillWeekSlots"))
    }

    // MARK: - 2-3. The review

    private fun review(plan: List<PlannedMeal> = emptyList(), slots: Set<Meal> = setOf(Meal.LUNCH, Meal.DINNER)): FillWeekReview {
        val result = FillWeek.suggest(FillWeekInput.request("2026-12-07", days, slots, goal, null, library, plan))
        return FillWeekReview.of(result, library)
    }

    @Test
    fun testReviewLinesAreDayTotalsOfPlannedPlusSuggested() {
        val planned = PlannedMeal.of(oats, "2026-12-07", Meal.BREAKFAST)
        val review = review(listOf(planned))
        assertTrue(review.suggestions.isNotEmpty())
        for (day in days) {
            val suggested = review.meals(library).filter { it.date == day }
            assertEquals(PlanTotals.lines(listOf(planned) + suggested, day, goal), review.lines(listOf(planned), day, goal, library))
        }
        // After an edit the lines are recomputed from what now stands.
        val first = review.suggestions.first()
        val edited = review.withServings(first.key, 4.0)
        val day = first.day
        assertEquals(
            PlanTotals.lines(listOf(planned) + edited.meals(library).filter { it.date == day }, day, goal),
            edited.lines(listOf(planned), day, goal, library)
        )
        assertTrue(edited.lines(listOf(planned), day, goal, library) != review.lines(listOf(planned), day, goal, library))
    }

    @Test
    fun theReviewCanBeEdited() {
        val review = review()
        val first = review.suggestions.first()
        assertEquals(4.0, review.withServings(first.key, 4.0).suggestions.first().servings, 0.0)
        assertEquals(review.suggestions.size - 1, review.without(first.key).suggestions.size)
        // Change: what the picker returns is what is booked, grams included.
        val weighed = chili.copy(totalWeightGrams = 1200.0)
        val changed = review.changed(first.key, weighed, 1.0, 250.0)
        val row = changed.suggestions.first()
        assertEquals("chili", row.recipeId)
        assertEquals(250.0, row.amountGrams!!, 0.0)
        val booked = changed.meals(library.map { if (it.id == "chili") weighed else it }).first()
        assertEquals(PlannedMeal.of(weighed, first.day, first.meal, 1.0, 250.0).copy(id = booked.id), booked)
        // The summary is what the search found, whatever is edited after.
        assertEquals(review.summary, review.without(first.key).summary)
    }

    @Test
    fun theReviewWords() {
        assertEquals("Add 1 meal to the plan", FillWeekInput.addLabel(1))
        assertEquals("Add 18 meals to the plan", FillWeekInput.addLabel(18))
        assertEquals("Servings of Turkey chili", FillWeekInput.servingsLabel("Turkey chili"))
        assertEquals("Change Tuesday dinner", FillWeekInput.changeLabel("Tuesday", Meal.DINNER))
        assertEquals("Remove Turkey chili from the suggestions", FillWeekInput.removeLabel("Turkey chili"))
        assertEquals("Already planned: Overnight oats", FillWeekInput.alreadyPlanned("Overnight oats"))
        assertEquals(listOf(0.5, 1.0, 1.5, 2.0, 3.0, 4.0), FillWeekInput.SERVING_OPTIONS)
    }

    @Test
    fun testFillBooksNothingUntilAdd() = runTest {
        val repo = RecipeRepository.get(context)
        library.forEach { repo.addRecipe(it) }
        val planned = PlannedMeal.of(oats, "2026-12-07", Meal.BREAKFAST)
        repo.restorePlanned(planned)
        val before = repo.planForBackup()
        // Suggest, edit, Back and Cancel are all values: the plan on disk is untouched.
        val review = review(listOf(planned)).let { it.withServings(it.suggestions.first().key, 2.0) }
        assertEquals(before, repo.planForBackup())
        // Add books every suggestion that stands, in one write, as ordinary meals.
        val meals = review.meals(library)
        repo.planAll(meals)
        assertEquals(before + meals, repo.planForBackup())
        assertTrue(meals.none { it.fromCoach })
        assertEquals(review.suggestions.size, meals.size)
    }

    // MARK: - 4. No grading

    @Test
    fun noFillStringGrades() {
        val banned = listOf("best", "optimal", "perfect", "balanced", "match", "%")
        val strings = FillWeekInput.allWords() + (0..3).flatMap {
            FillWeek.summary(FillWeek.Result(slotsAsked = it, leftNoRecipe = it, leftGoalReached = it, recipesWithoutMacros = it, daysSkipped = it))
        }
        strings.forEach { s -> banned.forEach { b -> assertFalse("\"$s\" says \"$b\"", s.lowercase().contains(b)) } }
    }

    @Test
    fun theSheetWordsAreTheSpecs() {
        assertEquals("Fill my week", FillWeekInput.TITLE)
        assertEquals("Picks from your recipes to come close to your goal each day.", FillWeekInput.INTRO)
        assertEquals("Nothing is planned until you add it.", FillWeekInput.NOTHING_PLANNED)
        assertEquals("Meals to fill", FillWeekInput.MEALS_TO_FILL)
        assertEquals("Only empty meals are filled. A recipe is used at most once a day and twice a week.", FillWeekInput.RULES)
        assertEquals("A recipe tagged breakfast, lunch, dinner or snack is used only for that meal.", FillWeekInput.MEAL_TAG_RULE)
    }
}
