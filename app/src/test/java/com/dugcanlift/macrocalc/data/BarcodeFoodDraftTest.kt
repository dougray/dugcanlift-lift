package com.dugcanlift.macrocalc.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** The rules behind the barcode screens: what may be remembered and what gets logged. */
class BarcodeFoodDraftTest {

    private val barcode = Barcode.read("036000291452")!!
    private val filled = BarcodeFoodDraft.unknown(barcode, ServingUnit.GRAMS)
        .copy(name = " Corn flakes ", calories = "357", protein = "7.5", fat = "0.4", carbs = "84")

    @Test fun `a new food starts at 100 g and needs a name and all four macros`() {
        val blank = BarcodeFoodDraft.unknown(barcode, ServingUnit.GRAMS)
        assertEquals("100", blank.amount)
        assertFalse(blank.canSave(ServingUnit.GRAMS))
        assertTrue(filled.canSave(ServingUnit.GRAMS))
        assertNull(filled.copy(protein = "").per100())
        assertNull(filled.copy(name = "  ").per100())
        assertFalse(filled.copy(amount = "0").canSave(ServingUnit.GRAMS))
    }

    @Test fun `blank optional nutrients stay unknown, never zero`() {
        val per100 = filled.per100()!!
        assertEquals(7.5, per100.proteinG, 0.0)
        assertNull(per100.fiberG)
        assertNull(per100.sodiumMg)
        assertEquals(0.0, filled.copy(fiber = "0").per100()!!.fiberG!!, 0.0)
    }

    @Test fun `editing needs no amount and puts back what is remembered`() {
        val per100 = Per100(357.1, 7.5, 84.0, 0.4, sodiumMg = 729.0)
        val draft = BarcodeFoodDraft.editing(barcode, "Corn flakes (Acme)", per100)
        assertFalse(draft.logs)
        assertEquals("357.1", draft.calories)
        assertEquals("84", draft.carbs)
        assertEquals("", draft.fiber)
        assertTrue(draft.canSave(ServingUnit.OUNCES))
        assertEquals(per100, draft.per100())
    }

    @Test fun `figures are scaled before they are rounded`() {
        val eaten = Per100(357.1, 7.5, 84.0, 0.4, fiberG = 3.0, sodiumMg = 729.0).nutriments(400.0)
        assertEquals(1428, eaten.calories)
        assertEquals(30, eaten.proteinG)
        assertEquals(2, eaten.fatG)
        assertEquals(12, eaten.fiberG)
        assertNull(eaten.details.sugarG)
        assertEquals(2916.0, eaten.details.sodiumMg!!, 0.0)
    }

    @Test fun `a drink is measured in volume and never stored as grams`() {
        assertEquals("ml", AmountUnit.of(ServingUnit.GRAMS, perMilliliter = true).abbreviation)
        val ounces = AmountUnit.of(ServingUnit.OUNCES, perMilliliter = true)
        assertEquals("fl oz", ounces.abbreviation)
        assertEquals(591.47, ounces.toBase(20.0), 0.01)
        assertEquals("oz", AmountUnit.of(ServingUnit.OUNCES, perMilliliter = false).abbreviation)

        val nutrition = Per100(42.0, 0.0, 10.6, 0.0).nutriments(355.0)
        val drink = barcodeFoodEntry("2026-12-07", "Cola", 355.0, true, nutrition, "355 ml")
        assertNull(drink.amountGrams)
        assertEquals(355.0, drink.amountMl!!, 0.0)
        assertEquals(1.0, drink.servings, 0.0)
        assertEquals(149, drink.calories)
        assertEquals("Cola, 355 ml", drink.name)
        val oats = barcodeFoodEntry("2026-12-07", "Oats", 355.0, false, nutrition, "355 g")
        assertEquals(355.0, oats.amountGrams!!, 0.0)
        assertNull(oats.amountMl)
    }
}
