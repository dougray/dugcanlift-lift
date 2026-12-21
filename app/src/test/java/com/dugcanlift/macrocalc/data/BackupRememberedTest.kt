package com.dugcanlift.macrocalc.data

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import java.io.File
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

/** Remembered barcodes in the backup file (coach/BACKUP-FORMAT.md, `rememberedBarcodes[]`). */
@RunWith(RobolectricTestRunner::class)
class BackupRememberedTest {

    private val context get() = ApplicationProvider.getApplicationContext<Context>()
    private val flakes = Per100(calories = 357.0, proteinG = 7.0, carbsG = 84.0, fatG = 0.4)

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
    }

    private val store get() = RememberedFoodStore.get(context)

    private fun file(rows: JSONArray) = JSONObject()
        .put("v", 1).put("app", "lift").put("saved", "2026-12-07")
        .put("data", JSONObject().put("rememberedBarcodes", rows)).toString()

    private fun saved() = JSONObject(BackupStore.build(context)).getJSONObject("data")

    private fun row(name: String, updatedAt: Long) =
        RememberedBarcodes.toJson(listOf(RememberedFood("36000291452", name, null, flakes, null, 1, updatedAt)))

    @Test fun `no remembered foods, no section`() {
        assertFalse(saved().has("rememberedBarcodes"))
    }

    @Test fun `a backup carries them and a restore brings them back`() {
        store.remember("36000291452", "Corn flakes", flakes, now = 1_700_000_000_000)
        val text = BackupStore.build(context)
        assertEquals(1, JSONObject(text).getJSONObject("data").getJSONArray("rememberedBarcodes").length())
        store.forget("36000291452")
        val result = BackupStore.restore(context, text)
        assertTrue(result.ok)
        assertEquals(1, result.added)
        assertEquals("Corn flakes", store.find("36000291452")?.name)
    }

    @Test fun `an older file never overwrites a correction`() {
        store.remember("36000291452", "Corrected", flakes, now = 2_000)
        BackupStore.restore(context, file(row("Old", 1_000)))
        assertEquals("Corrected", store.find("36000291452")?.name)
    }

    @Test fun `rows held from before this app stored them are adopted on first use`() {
        context.getSharedPreferences("dcl_backup", Context.MODE_PRIVATE).edit()
            .putString("foreign_data", JSONObject().put("rememberedBarcodes", row("From an iPhone", 5))
                .put("steps", JSONObject()).toString())
            .commit()
        assertEquals("From an iPhone", store.find("36000291452")?.name)
        val data = saved()
        assertEquals(1, data.getJSONArray("rememberedBarcodes").length())
        assertTrue("another held section stays", data.has("steps"))
        // Forgetting it now must stick: the held copy is gone, not adopted again.
        store.forget("36000291452")
        assertEquals(null, store.find("36000291452"))
        assertFalse(saved().has("rememberedBarcodes"))
    }

    @Test fun `a coach's link never reads them`() {
        val source = File("src/main/java/com/dugcanlift/macrocalc/data/CoachShare.kt").readText()
        assertFalse(source.contains("Remembered"))
        assertFalse(source.contains("rememberedBarcodes"))
    }
}
