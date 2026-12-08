package com.dugcanlift.macrocalc.data

import org.json.JSONArray
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Test

/** `data.rememberedBarcodes[]` and its rules, from coach/BACKUP-FORMAT.md. */
class RememberedFoodsTest {

    private val flakes = Per100(calories = 357.0, proteinG = 7.0, carbsG = 84.0, fatG = 0.4, fiberG = 3.0)
    private fun food(code: String = "36000291452", name: String = "Corn flakes", updatedAt: Long = 1_000L) =
        RememberedFood(code, name, null, flakes, null, rememberedAt = 500L, updatedAt = updatedAt)

    @Test fun `round trip keeps every field and blank stays absent`() {
        val rows = RememberedBarcodes.toJson(listOf(food()))
        val per100 = rows.getJSONObject(0).getJSONObject("per100g")
        assertEquals(3.0, per100.getDouble("fiberG"), 0.0)
        assertFalse(per100.has("sodiumMg"))
        assertFalse(rows.getJSONObject(0).has("brand"))
        assertFalse(rows.getJSONObject(0).has("servingGrams"))
        assertEquals(listOf(food()), RememberedBarcodes.fromJson(rows))
    }

    @Test fun `junk rows are skipped, never fatal`() {
        val macros = """"per100g":{"calories":1,"proteinG":1,"carbsG":1,"fatG":1}"""
        val rows = JSONArray(
            """[
            {"code":"36000291453","name":"bad check digit",$macros},
            {"code":"00000000","name":"all zeros",$macros},
            {"code":"36000291452",$macros},
            {"code":"36000291452","name":"no macros"},
            {"code":"36000291452","name":"negative","per100g":{"calories":-1,"proteinG":1,"carbsG":1,"fatG":1}},
            {"name":"no code",$macros},
            7
            ]"""
        )
        assertEquals(emptyList<RememberedFood>(), RememberedBarcodes.fromJson(rows))
    }

    @Test fun `a padded code is stored normalized, and optional junk is unknown`() {
        val rows = JSONArray(
            """[{"code":"00036000291452","name":"A","brand":"  ","servingGrams":-2,"updatedAt":9,
            "per100g":{"calories":1,"proteinG":1,"carbsG":1,"fatG":1,"sugarG":-1,"sodiumMg":"lots"}}]"""
        )
        val back = RememberedBarcodes.fromJson(rows).single()
        assertEquals("36000291452", back.code)
        assertNull(back.brand)
        assertNull(back.servingGrams)
        assertNull(back.per100g.sugarG)
        assertNull(back.per100g.sodiumMg)
        assertEquals("a bad rememberedAt falls back to updatedAt", 9L, back.rememberedAt)
    }

    @Test fun `newest updatedAt wins and a tie keeps the device's`() {
        val device = listOf(food(name = "Corrected", updatedAt = 2_000))
        assertEquals("Corrected", RememberedBarcodes.merge(device, listOf(food(updatedAt = 1_000))).single().name)
        assertEquals("Corrected", RememberedBarcodes.merge(device, listOf(food(updatedAt = 2_000))).single().name)
        assertEquals("Newer", RememberedBarcodes.merge(device, listOf(food(name = "Newer", updatedAt = 3_000))).single().name)
        assertEquals(2, RememberedBarcodes.merge(device, listOf(food(code = "4006381333931"))).size)
    }

    @Test fun `correcting a product keeps its serving size`() {
        val first = RememberedBarcodes.remember(emptyList(), "36000291452", "A", flakes, now = 100, servingGrams = 19.0)
        assertEquals(19.0, first.single().servingGrams!!, 0.0)
        val again = RememberedBarcodes.remember(first, "36000291452", "B", flakes, now = 200)
        assertEquals(19.0, again.single().servingGrams!!, 0.0)
    }

    @Test fun `a correction keeps when it was first remembered`() {
        val first = RememberedBarcodes.remember(emptyList(), "36000291452", "A", flakes, now = 100)
        val second = RememberedBarcodes.remember(first, "36000291452", "B", flakes, now = 200)
        assertEquals(1, second.size)
        assertEquals("B", second.single().name)
        assertEquals(100L, second.single().rememberedAt)
        assertEquals(200L, second.single().updatedAt)
    }
}
