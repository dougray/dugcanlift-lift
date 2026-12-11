package com.dugcanlift.macrocalc.data

import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class FoodEntryTest {

    @Test
    fun `amountGrams round trips through JSON when present`() {
        val entry = FoodEntry(
            name = "Chicken breast",
            servings = 1.0,
            amountGrams = 150.0,
            calories = 248,
            proteinG = 46,
            fatG = 5,
            carbsG = 0
        )
        val restored = foodEntryFromJson(entry.toJson())
        assertEquals(150.0, restored.amountGrams!!, 0.0001)
    }

    @Test
    fun `amountGrams is null after round trip when never set`() {
        val entry = FoodEntry(
            name = "Legacy entry",
            servings = 2.0,
            calories = 100,
            proteinG = 10,
            fatG = 2,
            carbsG = 5
        )
        assertTrue(!entry.toJson().has("amountGrams"))
        val restored = foodEntryFromJson(entry.toJson())
        assertNull(restored.amountGrams)
    }

    @Test
    fun `fromJson gives null, not zero, when amountGrams key is absent from an older file`() {
        val json = FoodEntry(name = "Old row", calories = 50, proteinG = 1, fatG = 1, carbsG = 1).toJson()
        json.remove("amountGrams")
        val restored = foodEntryFromJson(json)
        assertNull(restored.amountGrams)
    }

    @Test
    fun `gram-based entry with servings pinned to 1 reports totals unchanged`() {
        // Design decision: a gram-based FoodEntry stores calories/etc as the
        // already-scaled totals for the entered gram amount, with servings
        // pinned to 1.0 — so the existing totalXxx computed properties need
        // no changes at all to do the right thing here.
        val entry = FoodEntry(
            name = "Rice, 200g",
            servings = 1.0,
            amountGrams = 200.0,
            calories = 260,
            proteinG = 5,
            fatG = 1,
            carbsG = 56,
            fiberG = 2
        )
        assertEquals(260, entry.totalCalories)
        assertEquals(5, entry.totalProteinG)
        assertEquals(1, entry.totalFatG)
        assertEquals(56, entry.totalCarbsG)
        assertEquals(2, entry.totalFiberG)
    }

    @Test
    fun `a drink's amountMl round-trips, and is left out when there is none`() {
        val drink = FoodEntry(name = "Cola", amountMl = 355.0, calories = 149, proteinG = 0, fatG = 0, carbsG = 38)
        assertEquals(355.0, drink.toJson().getDouble("amountMl"), 0.0)
        assertEquals(drink, foodEntryFromJson(drink.toJson()))
        val plain = FoodEntry(name = "Old row", calories = 50, proteinG = 1, fatG = 1, carbsG = 1)
        assertTrue(!plain.toJson().has("amountMl"))
        assertNull(foodEntryFromJson(plain.toJson()).amountMl)
    }

    @Test
    fun `amountMl is never written beside amountGrams, and never as zero`() {
        val both = FoodEntry(name = "Odd", amountGrams = 100.0, amountMl = 355.0, calories = 1, proteinG = 0, fatG = 0, carbsG = 0)
        assertTrue(!both.toJson().has("amountMl"))
        assertTrue(!FoodEntry(name = "Zero", amountMl = 0.0, calories = 1, proteinG = 0, fatG = 0, carbsG = 0).toJson().has("amountMl"))
    }

    @Test
    fun `amountMl reads leniently, and junk or zero or negative or null or beside a weight is no volume`() {
        fun read(raw: String) = foodEntryFromJson(JSONObject("""{"name":"x","calories":1,$raw}""")).amountMl
        assertEquals(250.0, read(""""amountMl":250""")!!, 0.0)
        assertNull(read(""""amountMl":0"""))
        assertNull(read(""""amountMl":-5"""))
        assertNull(read(""""amountMl":null"""))
        assertNull(read(""""amountMl":"250""""))
        assertNull(read(""""amountMl":"NaN""""))
        assertNull(read(""""amountGrams":100,"amountMl":250"""))
    }
}
