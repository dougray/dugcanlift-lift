package com.dugcanlift.macrocalc.data

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import kotlinx.coroutines.runBlocking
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

/**
 * `food[].amountMl` in the backup (coach/BACKUP-FORMAT.md): a drink's volume in milliliters, with
 * `servings` 1 and the figures as totals for that volume. Never beside `amountGrams`, never zero,
 * omitted otherwise; an older drink has no field and stays as it was.
 */
@RunWith(RobolectricTestRunner::class)
class BackupStoreAmountMlTest {

    private val context get() = ApplicationProvider.getApplicationContext<Context>()

    @Before
    @After
    fun reset() {
        listOf(FoodRepository::class.java, WorkoutRepository::class.java,
               RoutineRepository::class.java, RecipeRepository::class.java,
               OutdoorActivityRepository::class.java,
               CoachStore::class.java, SettingsStore::class.java, GoalStore::class.java).forEach {
            val field = it.getDeclaredField("instance")
            field.isAccessible = true
            field.set(null, null)
        }
        listOf("dcl_barcodes", "dcl_backup").forEach {
            context.getSharedPreferences(it, Context.MODE_PRIVATE).edit().clear().commit()
        }
        context.filesDir.listFiles()?.forEach { it.delete() }
    }

    private val cola = FoodEntry(
        id = "c0c0c0c0-0000-4000-8000-000000000001", name = "Cola, 355 ml", servings = 1.0, amountMl = 355.0,
        calories = 149, proteinG = 0, fatG = 0, carbsG = 38, date = "2026-12-11", loggedAt = 1_789_000_000_000L
    )
    private val oats = FoodEntry(
        id = "c0c0c0c0-0000-4000-8000-000000000002", name = "Oats, 40 g", servings = 1.0, amountGrams = 40.0,
        calories = 150, proteinG = 5, fatG = 3, carbsG = 27, date = "2026-12-11", loggedAt = 1_789_000_000_001L
    )
    private val oldCola = FoodEntry(
        id = "c0c0c0c0-0000-4000-8000-000000000003", name = "Cola, 355 ml", servings = 1.0,
        calories = 149, proteinG = 0, fatG = 0, carbsG = 38, date = "2026-12-10", loggedAt = 1_788_000_000_000L
    )

    private fun foods() = FoodRepository.get(context).entries.value
    private fun saved(): JSONArray = JSONObject(BackupStore.build(context)).getJSONObject("data").getJSONArray("food")
    private fun byId(id: String) = (0 until saved().length()).map { saved().getJSONObject(it) }.single { it.getString("id") == id }
    private fun file(vararg rows: JSONObject) = JSONObject().put("v", 1).put("app", "lift")
        .put("data", JSONObject().put("food", JSONArray().apply { rows.forEach { put(it) } })).toString()

    @Test fun `a drink is written with amountMl, and a weight or an older drink without it`() {
        listOf(cola, oats, oldCola).forEach { runBlocking { FoodRepository.get(context).add(it) } }
        val drink = byId(cola.id)
        assertEquals(355.0, drink.getDouble("amountMl"), 0.0)
        assertEquals(1.0, drink.getDouble("servings"), 0.0)
        assertFalse(drink.has("amountGrams"))
        assertFalse(byId(oats.id).has("amountMl"))
        assertEquals(40.0, byId(oats.id).getDouble("amountGrams"), 0.0)
        assertFalse(byId(oldCola.id).has("amountMl"))
        assertFalse(byId(oldCola.id).has("amountGrams"))
    }

    @Test fun `the round trip keeps the volume, and an older drink stays as it was`() {
        listOf(cola, oats, oldCola).forEach { runBlocking { FoodRepository.get(context).add(it) } }
        val text = BackupStore.build(context)
        reset()
        val result = BackupStore.restore(context, text)
        assertTrue(result.ok)
        assertEquals(3, result.added)
        val back = foods().associateBy { it.id }
        assertEquals(355.0, back.getValue(cola.id).amountMl!!, 0.0)
        assertNull(back.getValue(cola.id).amountGrams)
        assertEquals(149, back.getValue(cola.id).totalCalories)
        assertNull(back.getValue(oats.id).amountMl)
        assertNull(back.getValue(oldCola.id).amountMl)
        assertNull(back.getValue(oldCola.id).amountGrams)
        assertEquals(1.0, back.getValue(oldCola.id).servings, 0.0)
    }

    @Test fun `a file from another build reads amountMl, and every other shape as no volume`() {
        fun row(id: String, vararg extra: Pair<String, Any?>) = JSONObject()
            .put("id", id).put("name", id).put("servings", 1).put("calories", 100)
            .apply { extra.forEach { (k, v) -> put(k, v ?: JSONObject.NULL) } }
        BackupStore.restore(context, file(
            row("good", "amountMl" to 250),
            row("zero", "amountMl" to 0),
            row("negative", "amountMl" to -5),
            row("nul", "amountMl" to null),
            row("text", "amountMl" to "250"),
            row("both", "amountGrams" to 100, "amountMl" to 250),
            row("none")
        ))
        val back = foods().associateBy { it.id }
        assertEquals(250.0, back.getValue("good").amountMl!!, 0.0)
        listOf("zero", "negative", "nul", "text", "both", "none").forEach { assertNull(it, back.getValue(it).amountMl) }
        assertEquals(100.0, back.getValue("both").amountGrams!!, 0.0)
    }

    @Test fun `an iPhone drink keeps its volume, its quantity and its servings of one`() {
        // iPhone writes quantity and servingUnit in ext.ios.food beside the common fields.
        val id = "5E4F1A2B-0000-4000-8000-0000000000AA"
        val text = JSONObject(file(
            JSONObject().put("id", id).put("name", "Cola").put("servings", 1).put("calories", 149).put("amountMl", 355)
        )).put("ext", JSONObject().put("ios", JSONObject().put("food", JSONObject()
            .put(id, JSONObject().put("quantity", 12).put("servingUnit", "fl oz"))))).toString()
        BackupStore.restore(context, text)
        val entry = foods().single()
        assertEquals(355.0, entry.amountMl!!, 0.0)
        assertEquals(1.0, entry.servings, 0.0)
        assertEquals(149, entry.totalCalories)
        val ext = JSONObject(BackupStore.build(context)).getJSONObject("ext").getJSONObject("ios")
            .getJSONObject("food").getJSONObject(id)
        assertEquals(12, ext.getInt("quantity"))
        assertEquals("fl oz", ext.getString("servingUnit"))
    }
}
