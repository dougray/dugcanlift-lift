package com.dugcanlift.macrocalc.data

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.dugcanlift.kit.RecipeTags
import com.dugcanlift.macrocalc.ADD_TAG
import com.dugcanlift.macrocalc.TAGS_LABEL
import com.dugcanlift.macrocalc.TAG_ALL
import kotlinx.coroutines.test.runTest
import org.json.JSONArray
import org.json.JSONObject
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/**
 * Recipe tags on this app's own recipe record and in the backup (plan 3 Task 4). The tag rule is
 * the kit's [RecipeTags]; these pin how LIFT Android stores, writes, reads and unions them.
 */
@RunWith(RobolectricTestRunner::class)
class RecipeTagsBackupTest {

    private val context get() = ApplicationProvider.getApplicationContext<Context>()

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

    private fun fixture(name: String): String =
        javaClass.classLoader!!.getResource("fixtures/$name")!!.readText()

    private fun file(vararg recipes: JSONObject) = JSONObject()
        .put("v", 1).put("app", "lift").put("saved", "2026-11-30")
        .put("data", JSONObject().put("recipes", JSONArray().also { a -> recipes.forEach { a.put(it) } }))
        .toString()

    private fun recipeJson(id: String, tags: Any?) = JSONObject()
        .put("id", id).put("name", "Chili").put("servings", 4)
        .put("ingredients", JSONArray().put(JSONObject().put("rawText", "500 g beef")))
        .apply { if (tags != null) put("tags", tags) }

    private fun repo() = RecipeRepository.get(context)

    @Test
    fun restoreUnionsIgnoringCase() = runTest {
        val r = repo()
        r.addRecipe(Recipe(id = "chili-1", name = "Chili", tags = listOf("Dinner")))
        BackupStore.restore(context, file(recipeJson("CHILI-1", JSONArray().put("dinner").put("meal prep"))))
        r.load()
        assertEquals(listOf("Dinner", "meal prep"), r.recipes.value.single().tags)
    }

    @Test
    fun restoreTakesTagsForANewRecipe() = runTest {
        BackupStore.restore(context, file(recipeJson("new-1", JSONArray().put("quick").put(" Quick ").put("high protein"))))
        val r = repo().also { it.load() }
        assertEquals(listOf("quick", "high protein"), r.recipes.value.single().tags)
    }

    @Test
    fun aRestoreNeverRemovesATag() = runTest {
        val r = repo()
        r.addRecipe(Recipe(id = "chili-1", name = "Chili", tags = listOf("Dinner", "spicy")))
        BackupStore.restore(context, file(recipeJson("chili-1", null)))
        r.load()
        assertEquals(listOf("Dinner", "spicy"), r.recipes.value.single().tags)
    }

    @Test
    fun aFileWithoutTagsChangesNothing() = runTest {
        for (name in listOf("android-backup-recipes.json", "web-backup-recipes.json", "ios-backup-recipes.json")) {
            resetSingletons()
            val result = BackupStore.restore(context, fixture(name))
            assertTrue(name, result.ok)
            val r = repo().also { it.load() }
            assertTrue(name, r.recipes.value.isNotEmpty())
            assertTrue(name, r.recipes.value.all { it.tags.isEmpty() })
            r.recipes.value.forEach { r.deleteRecipe(it.id) }
        }
    }

    @Test
    fun emptyTagsAreOmittedFromTheFile() = runTest {
        val r = repo()
        r.addRecipe(Recipe(id = "a", name = "Plain"))
        r.addRecipe(Recipe(id = "b", name = "Tagged", tags = listOf("dinner")))
        val recipes = JSONObject(BackupStore.build(context)).getJSONObject("data").getJSONArray("recipes")
        val byId = (0 until recipes.length()).map { recipes.getJSONObject(it) }.associateBy { it.getString("id") }
        assertFalse(byId.getValue("a").has("tags"))
        assertEquals("[\"dinner\"]", byId.getValue("b").getJSONArray("tags").toString())
    }

    @Test
    fun lenientTagsInAFile() = runTest {
        BackupStore.restore(context, file(
            recipeJson("x", JSONArray().put("a").put(3).put(JSONObject.NULL).put("b").put("  ")),
            recipeJson("y", "dinner"),
            recipeJson("z", JSONObject().put("tag", "dinner"))
        ))
        val r = repo().also { it.load() }
        val byId = r.recipes.value.associateBy { it.id }
        assertEquals(listOf("a", "b"), byId.getValue("x").tags)
        assertEquals(emptyList<String>(), byId.getValue("y").tags)
        assertEquals(emptyList<String>(), byId.getValue("z").tags)
    }

    @Test
    fun anIosFileWithTagsRestores() = runTest {
        // The iPhone shape: upper-case UUIDs, its own fields, `tags` beside them.
        val ios = JSONObject(fixture("ios-backup-recipes.json"))
        val recipe = ios.getJSONObject("data").getJSONArray("recipes").getJSONObject(0)
        recipe.put("tags", JSONArray().put("Weeknight").put("fish"))
        BackupStore.restore(context, ios.toString())
        val r = repo().also { it.load() }
        val restored = r.recipes.value.single { it.id.equals(recipe.getString("id"), ignoreCase = true) }
        assertEquals(listOf("Weeknight", "fish"), restored.tags)
    }

    @Test
    fun deletingARecipeTakesItsTags() = runTest {
        val r = repo()
        r.addRecipe(Recipe(id = "a", name = "Plain", tags = listOf("dinner")))
        r.deleteRecipe("a")
        assertEquals(emptyList<String>(), RecipeTags.chips(r.recipes.value.map { it.tags }))
    }

    @Test
    fun aTagNeverReachesTheShoppingList() {
        val tagged = Recipe(id = "t", name = "Chili", servings = 1.0, tags = listOf("dinner"),
            ingredients = listOf(com.dugcanlift.kit.IngredientParser.parse("500 g beef")))
        val plain = tagged.copy(tags = emptyList())
        val meal = listOf(PlannedMeal(recipeId = "t"))
        assertEquals(ShoppingList.build(meal, mapOf("t" to plain)), ShoppingList.build(meal, mapOf("t" to tagged)))
    }

    @Test
    fun theEditorKeepsWhatIsTypedAndTheWordsAreTheSpecs() {
        val saved = com.dugcanlift.macrocalc.buildRecipe(
            existing = Recipe(id = "e", name = "Chili", tags = listOf("Dinner")),
            name = "Chili", servings = 4.0, totalWeightGrams = null,
            ingredientText = "500 g beef", stepText = "",
            calories = "", protein = "", carbs = "", fat = "", fiber = "",
            saturatedFat = "", sugar = "", sodium = "",
            tags = listOf("Dinner", " dinner ", "meal prep", "")
        )
        assertEquals(listOf("Dinner", "meal prep"), saved.tags)
        assertEquals(listOf("Tags", "Add tag", "All"), listOf(TAGS_LABEL, ADD_TAG, TAG_ALL))
        assertEquals(40, RecipeTags.EDITOR_MAX_LENGTH)
    }
}
