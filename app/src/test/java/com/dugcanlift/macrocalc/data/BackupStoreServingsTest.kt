package com.dugcanlift.macrocalc.data

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import org.json.JSONArray
import org.json.JSONObject
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/**
 * What `food[].servings` means (coach/BACKUP-FORMAT.md). LIFT iPhone used to
 * write its typed amount there -- 140 for 140 g -- beside figures that were
 * already totals, and this app multiplied them.
 *
 * `ios-backup-servings.json` is the food such a build wrote, trimmed to
 * `data.food` and its `ext.ios` record. LIFT iPhone and web pin the same bytes.
 */
@RunWith(RobolectricTestRunner::class)
class BackupStoreServingsTest {

    private val context get() = ApplicationProvider.getApplicationContext<Context>()
    private val yogurt = "5E4F1A2B-0000-4000-8000-000000000001"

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

    private fun oldPhone(): String =
        javaClass.classLoader!!.getResource("fixtures/ios-backup-servings.json")!!.readText()

    private fun file(servings: Number, ios: JSONObject? = null): String = JSONObject()
        .put("v", 1).put("app", "lift")
        .put("data", JSONObject().put("food", JSONArray().put(JSONObject()
            .put("id", yogurt).put("name", "Greek yogurt").put("servings", servings)
            .put("calories", 230))))
        .apply { ios?.let { put("ext", JSONObject().put("ios", JSONObject().put("food", JSONObject().put(yogurt, it)))) } }
        .toString()

    private fun entries() = FoodRepository.get(context).entries.value
    private fun held() = entries().single { it.id.equals(yogurt, ignoreCase = true) }
    private fun preserved(): JSONObject = JSONObject(BackupStore.build(context))
        .getJSONObject("ext").getJSONObject("ios").getJSONObject("food").getJSONObject(yogurt)

    @Test
    fun `an older iPhone file's servings is its typed amount, not a multiplier`() {
        BackupStore.restore(context, oldPhone())
        assertEquals(
            mapOf("Greek yogurt" to 230, "Chicken wrap" to 640, "Banana" to 105, "Cola" to 150),
            entries().associate { it.name to it.totalCalories })
    }

    @Test
    fun `a newer iPhone record, and one from any other build, is read as written`() {
        BackupStore.restore(context, file(2, JSONObject().put("quantity", 140).put("servingUnit", "g")))
        assertEquals(460, held().totalCalories)
        resetSingletons()
        context.filesDir.listFiles()?.forEach { it.delete() }
        BackupStore.restore(context, file(2))
        assertEquals(460, held().totalCalories)
    }

    @Test
    fun `what was read is marked in the ext this app writes back`() {
        BackupStore.restore(context, oldPhone())
        assertEquals(140.0, preserved().getDouble("quantity"), 1e-9)
    }

    @Test
    fun `restoring the same file again repairs an entry this device multiplied`() {
        BackupStore.restore(context, file(140)) // as stored before the rule
        assertEquals(32200, held().totalCalories)
        BackupStore.restore(context, oldPhone())
        assertEquals(230, held().totalCalories)
        assertEquals("repaired, not added a second time", 4, entries().size)
        assertEquals(140.0, preserved().getDouble("quantity"), 1e-9)
    }

    @Test
    fun `an entry the person has changed since is left alone, and not marked`() {
        BackupStore.restore(context, file(3))
        BackupStore.restore(context, oldPhone())
        assertEquals(690, held().totalCalories)
        assertFalse(preserved().has("quantity"))
    }
}
