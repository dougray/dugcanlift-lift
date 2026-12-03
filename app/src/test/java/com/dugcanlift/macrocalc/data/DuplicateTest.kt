package com.dugcanlift.macrocalc.data

import androidx.test.core.app.ApplicationProvider
import com.dugcanlift.kit.CopyName
import com.dugcanlift.kit.IngredientParser
import com.dugcanlift.kit.RecipeNutrition
import kotlinx.coroutines.test.runTest
import org.json.JSONObject
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import java.security.MessageDigest

/**
 * Duplicate a recipe and a routine (LIFT superproject spec
 * `2026-12-02-cook-fill-week-drag-collections-duplicate-design.md`, "31", and "Behavior to pin in
 * tests" 1, 9 and 10). `fixtures/copy-name-cases.json` and its `.sha256` are dugcanlift-kit's
 * bytes: copy both from `dugcanlift-kit/data/` together, never edit either here and never
 * regenerate them from this code.
 */
@RunWith(RobolectricTestRunner::class)
class DuplicateTest {

    private val context get() = ApplicationProvider.getApplicationContext<android.content.Context>()

    // Process-wide singletons Robolectric's classloader reuses; see ShoppingAdditionsTest.
    @Before
    @After
    fun resetSingletons() {
        listOf(FoodRepository::class.java, WorkoutRepository::class.java,
               RoutineRepository::class.java, RecipeRepository::class.java,
               CoachStore::class.java, SettingsStore::class.java, GoalStore::class.java,
               ScheduledSessionRepository::class.java).forEach {
            val field = it.getDeclaredField("instance")
            field.isAccessible = true
            field.set(null, null)
        }
    }

    /** A data class's stored properties, as its backing fields. */
    private fun storedFields(type: Class<*>) = type.declaredFields
        .filter { !java.lang.reflect.Modifier.isStatic(it.modifiers) }
        .onEach { it.isAccessible = true }

    private fun resourceBytes(name: String) =
        javaClass.classLoader!!.getResourceAsStream("fixtures/$name")!!.readBytes()

    private val chili = Recipe(
        id = "chili-1",
        name = "Turkey chili",
        servings = 6.0,
        totalWeightGrams = 2400.0,
        ingredients = listOf("500 g ground turkey", "2 cans beans", "salt to taste").map { IngredientParser.parse(it) },
        steps = listOf("Brown the turkey.", "Add the rest."),
        nutritionPerServing = RecipeNutrition(
            calories = 420.0, proteinG = 38.0, carbsG = 30.0, fatG = 14.0, fiberG = 9.0,
            estimated = true, saturatedFatG = 4.0, sugarG = 6.0, sodiumMg = 700.0
        ),
        sourceUrl = "https://example.com/chili",
        sourceAuthor = "A cook",
        sourceTranscript = "the caption",
        prepMinutes = 15,
        cookMinutes = 45,
        importedAt = 1_000L,
        tags = listOf("dinner", "Meal prep")
    )

    // MARK: - 1. The kit's copy-name cases

    @Test
    fun copyNameCasesAreTheKitsBytes() {
        val sum = String(resourceBytes("copy-name-cases.sha256"), Charsets.UTF_8).trim()
        val actual = MessageDigest.getInstance("SHA-256").digest(resourceBytes("copy-name-cases.json"))
            .joinToString("") { "%02x".format(it) }
        assertEquals(
            "Copy dugcanlift-kit/data/copy-name-cases.json AND .sha256 over together; never edit either here.",
            sum, actual
        )
    }

    /** Every case, through the name this app gives a duplicate ([Duplicate.recipeName]). */
    @Test
    fun testDuplicateNamesFollowTheKit() {
        val cases = JSONObject(String(resourceBytes("copy-name-cases.json"), Charsets.UTF_8)).getJSONArray("cases")
        assertTrue(cases.length() >= 16)
        val failures = mutableListOf<String>()
        for (i in 0 until cases.length()) {
            val c = cases.getJSONObject(i)
            val existing = c.getJSONArray("existing").let { a -> (0 until a.length()).map { a.getString(it) } }
            val recipes = existing.map { Recipe(name = it) }
            val routines = existing.map { Routine(name = it) }
            val asRecipe = Duplicate.recipeName(Recipe(name = c.getString("name")), recipes)
            val asRoutine = Duplicate.routineName(Routine(name = c.getString("name")), routines)
            if (asRecipe != c.getString("expect")) failures += "${c.getString("id")} recipe: $asRecipe"
            if (asRoutine != c.getString("expect")) failures += "${c.getString("id")} routine: $asRoutine"
        }
        assertEquals(emptyList<String>(), failures)
    }

    // MARK: - 9. A recipe

    @Test
    fun testDuplicateRecipeCopiesEveryField() {
        val copy = chili.duplicated(name = "Turkey chili copy", now = 9_000L)
        assertNotEquals(chili.id, copy.id)
        assertEquals("Turkey chili copy", copy.name)
        assertEquals(9_000L, copy.importedAt)
        // Every other property, by reflection, so a field added later cannot be dropped in silence.
        val identity = setOf("id", "name", "importedAt")
        storedFields(Recipe::class.java).filter { it.name !in identity }.forEach { f ->
            assertEquals("Recipe.${f.name}", f.get(chili), f.get(copy))
        }
    }

    @Test
    fun testDuplicateRecipeCopiesTags() = runTest {
        val repo = RecipeRepository.get(context)
        repo.addRecipe(chili)
        val copy = repo.duplicateRecipe(chili.id, now = 9_000L)!!
        assertEquals(listOf("dinner", "Meal prep"), copy.tags)
        assertEquals("Turkey chili copy", copy.name)
        assertEquals(copy, repo.recipes.value.single { it.id == copy.id })
        // A second duplicate is "copy 2", and a copy of the copy too.
        assertEquals("Turkey chili copy 2", repo.duplicateRecipe(chili.id, now = 9_001L)!!.name)
        assertEquals("Turkey chili copy 3", repo.duplicateRecipe(copy.id, now = 9_002L)!!.name)
    }

    @Test
    fun aDuplicateRecipeSharesNoBookingAndOutlivesItsOriginal() = runTest {
        val repo = RecipeRepository.get(context)
        repo.addRecipe(chili)
        repo.plan(chili, "2026-12-07", Meal.DINNER, 2.0)
        repo.addItems(AddIngredients.texts(chili, 6.0))
        val itemsBefore = repo.addedItems.value
        val copy = repo.duplicateRecipe(chili.id, now = 9_000L)!!
        // Planned meals and the shopping list are not copied.
        assertTrue(repo.plan.value.none { it.recipeId == copy.id })
        assertEquals(itemsBefore, repo.addedItems.value)

        repo.deleteRecipe(chili.id)
        assertEquals(copy, repo.recipes.value.single())
        repo.addRecipe(chili)
        repo.deleteRecipe(copy.id)
        assertEquals(chili, repo.recipes.value.single())
    }

    @Test
    fun aMissingRecipeDuplicatesToNothing() = runTest {
        assertNull(RecipeRepository.get(context).duplicateRecipe("nope"))
    }

    /** A duplicate is an ordinary recipe in the backup: the original's object, under a new id, name and time. */
    @Test
    fun aDuplicateBacksUpAsAnOrdinaryRecipe() {
        val copy = chili.duplicated(name = "Turkey chili copy", now = 9_000L)
        val a = chili.toJson()
        val b = copy.toJson()
        assertEquals(a.keys().asSequence().toSet(), b.keys().asSequence().toSet())
        listOf("id", "name", "importedAt").forEach { a.remove(it); b.remove(it) }
        assertEquals(a.toString(), b.toString())
    }

    // MARK: - 10. A routine

    private val push = Routine(
        id = "push-a",
        name = "Push A",
        folder = "Push Pull Legs",
        createdAt = 1_000L,
        exercises = listOf(
            RoutineExercise(id = "e1", name = "Bench press", equipment = "Barbell", targetSets = 4, targetReps = 8,
                targetWeightLb = 185.0, note = "pause", group = 1,
                setKinds = listOf(null, null, SetKind.DROP, SetKind.REST_PAUSE)),
            RoutineExercise(id = "e2", name = "Cable fly", equipment = "Cable", group = 1),
            RoutineExercise(id = "e3", name = "Single-arm press", equipment = "Dumbbell", eachSide = true,
                prescribed = listOf(PrescribedSet(weightLb = 40.0, reps = 10),
                    PrescribedSet(weightLb = 35.0, reps = 12, side = SetSide.LEFT, kind = SetKind.DROP)))
        )
    )

    @Test
    fun testDuplicateRoutineCopiesSidesAndTypes() {
        val copy = push.duplicated(name = "Push A copy", now = 9_000L)
        assertNotEquals(push.id, copy.id)
        assertEquals("Push A copy", copy.name)
        assertEquals("Push Pull Legs", copy.folder)
        assertEquals(9_000L, copy.createdAt)
        assertEquals(push.exercises.size, copy.exercises.size)
        val ids = copy.exercises.map { it.id }.toSet()
        assertEquals(3, ids.size)
        assertTrue(ids.none { it in push.exercises.map { e -> e.id } })
        // Everything but the id is the original's: sides, groups, kinds, a coach's sets.
        push.exercises.zip(copy.exercises).forEach { (a, b) -> assertEquals(a.copy(id = b.id), b) }
        // And every Routine property but identity, by reflection.
        val identity = setOf("id", "name", "createdAt", "exercises")
        storedFields(Routine::class.java).filter { it.name !in identity }.forEach { f ->
            assertEquals("Routine.${f.name}", f.get(push), f.get(copy))
        }
    }

    @Test
    fun deletingEitherRoutineLeavesTheOther() = runTest {
        val repo = RoutineRepository.get(context)
        repo.save(push)
        val copy = repo.duplicate(push.id, "Push A copy", now = 9_000L)!!
        repo.delete(push.id)
        RoutineRepository::class.java.getDeclaredField("instance").apply { isAccessible = true }.set(null, null)
        val reread = RoutineRepository.get(context).also { it.load() }
        assertEquals(listOf(copy), reread.routines.value)
        reread.save(push)
        reread.delete(copy.id)
        assertEquals(listOf(push), reread.routines.value)
    }

    @Test
    fun testScheduledSessionsAreNotCopied() = runTest {
        val routines = RoutineRepository.get(context)
        routines.save(push)
        val bookings = ScheduledSessionRepository.get(context)
        bookings.add(ScheduledSession(routineId = push.id, routineName = push.name, date = "2026-12-07"))
        val before = bookings.sessions.value
        val copy = routines.duplicate(push.id, "Push A copy", now = 9_000L)!!
        assertEquals(before, bookings.sessions.value)
        assertTrue(bookings.sessions.value.none { it.routineId == copy.id })
    }

    @Test
    fun theRoutineSheetNamesTheRotationOnlyForANamedFolder() {
        assertEquals(
            "The copy joins the Push Pull Legs folder, so it takes a turn in its rotation.",
            Duplicate.rotationLine(push)
        )
        assertNull(Duplicate.rotationLine(push.copy(folder = "")))
        assertNull(Duplicate.rotationLine(push.copy(folder = "  ")))
    }

    @Test
    fun aBlankNameCannotDuplicate() {
        assertFalse(Duplicate.canDuplicate(""))
        assertFalse(Duplicate.canDuplicate("   "))
        assertTrue(Duplicate.canDuplicate("Push B"))
    }

    @Test
    fun theAccessibleNameNamesTheThing() {
        assertEquals("Duplicate Turkey chili", Duplicate.accessibleName("Turkey chili"))
    }

    @Test
    fun copyNameIsTheKits() {
        assertEquals(CopyName.next("Chili copy", listOf("Chili copy")), Duplicate.recipeName(Recipe(name = "Chili copy"), listOf(Recipe(name = "Chili copy"))))
    }
}
