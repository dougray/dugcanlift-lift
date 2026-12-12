package com.dugcanlift.macrocalc.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class FoodEntryEditTest {

    /** 175 g of 125 kcal / 22 P per 100 g, as the add form stores it: totals, servings 1. */
    private val chicken = FoodEntry(
        id = "8E1C4C2A-0000-4000-8000-000000000001",
        name = "Chicken breast",
        servings = 1.0,
        amountGrams = 175.0,
        calories = 219, proteinG = 39, fatG = 7, carbsG = 0, fiberG = 0,
        date = "2026-09-15",
        loggedAt = 1_789_000_000_000L,
        meal = "LUNCH"
    )

    private val legacy = FoodEntry(
        id = "legacy-1",
        name = "Protein bar",
        servings = 2.0,
        calories = 200, proteinG = 20, fatG = 7, carbsG = 22, fiberG = 3,
        date = "2026-09-10",
        loggedAt = 1_788_500_000_000L,
        meal = "SNACK"
    )

    private fun edit(entry: FoodEntry, unit: ServingUnit = ServingUnit.GRAMS) = FoodEntryEdit.from(entry, unit)

    @Test fun `opens a weight entry as its weight and totals`() {
        val form = edit(chicken)
        assertTrue(form.byWeight)
        assertEquals("175", form.amount)
        assertEquals("219", form.macros.calories)
        assertEquals(Meal.LUNCH, form.meal)
    }

    @Test fun `saving untouched gives back the same entry`() {
        assertEquals(chicken, edit(chicken).applyTo(chicken))
        assertEquals(legacy, edit(legacy).applyTo(legacy))
    }

    @Test fun `saving untouched in ounces keeps the exact grams`() {
        val saved = edit(chicken, ServingUnit.OUNCES).applyTo(chicken)!!
        assertEquals(175.0, saved.amountGrams!!, 0.0)
    }

    @Test fun `editing grams rescales the totals`() {
        val saved = edit(chicken).withAmount("350").applyTo(chicken)!!
        assertEquals(350.0, saved.amountGrams!!, 0.0)
        assertEquals(1.0, saved.servings, 0.0)
        assertEquals(438, saved.calories)
        assertEquals(78, saved.proteinG)
        assertEquals(14, saved.fatG)
        assertEquals(438, listOf(saved).totals().calories)
    }

    @Test fun `rescaling always starts from the typed basis, so it never drifts`() {
        // 219 kcal * 95/175 = 118.9; stepping through 1 g and back must not
        // compound the rounding of each step.
        val form = edit(chicken).withAmount("1").withAmount("95").withAmount("175")
        assertEquals("219", form.macros.calories)
        assertEquals("39", form.macros.proteinG)
    }

    @Test fun `editing in ounces converts to grams`() {
        val saved = edit(chicken, ServingUnit.OUNCES).withAmount("10").applyTo(chicken)!!
        assertEquals(283.495, saved.amountGrams!!, 1e-9)
        assertEquals(Math.round(219 * 283.495 / 175).toInt(), saved.calories)
    }

    @Test fun `switching unit keeps the weight and the macros`() {
        val form = edit(chicken).withUnit(ServingUnit.OUNCES)
        assertEquals("6.2", form.amount)
        assertEquals("219", form.macros.calories)
        assertEquals(175.0, form.applyTo(chicken)!!.amountGrams!!, 0.0)
    }

    @Test fun `a macro typed by hand is the total for the weight beside it`() {
        val form = edit(chicken)
            .withMacro(FoodEntryEdit.Field.CALORIES, "250")
            .withAmount("350")
        assertEquals("500", form.macros.calories)
        assertEquals("78", form.macros.proteinG)
    }

    @Test fun `the servings path multiplies per-serving macros and never gains a weight`() {
        val form = edit(legacy)
        assertTrue(!form.byWeight)
        assertEquals("2", form.amount)

        val saved = form.withAmount("1.5").applyTo(legacy)!!
        assertNull(saved.amountGrams)
        assertEquals(1.5, saved.servings, 0.0)
        assertEquals("per serving, unchanged", 200, saved.calories)
        assertEquals(300, saved.totalCalories)
        assertEquals(30, saved.totalProteinG)
    }

    @Test fun `changing the meal moves it`() {
        val saved = edit(chicken).withMeal(Meal.DINNER).applyTo(chicken)!!
        assertEquals("DINNER", saved.meal)
        assertEquals(Meal.DINNER, saved.mealOrDefault)
        val day = listOf(saved)
        assertTrue(day.none { it.mealOrDefault == Meal.LUNCH })
    }

    @Test fun `the id, date and logged time are preserved`() {
        val saved = edit(chicken).withName("  Grilled chicken ").withAmount("200")
            .withMeal(Meal.BREAKFAST).applyTo(chicken)!!
        assertEquals(chicken.id, saved.id)
        assertEquals(chicken.date, saved.date)
        assertEquals(chicken.loggedAt, saved.loggedAt)
        assertEquals("Grilled chicken", saved.name)
    }

    @Test fun `a blank macro stays blank when the weight changes`() {
        val form = edit(chicken).withMacro(FoodEntryEdit.Field.FIBER, "").withAmount("350")
        assertEquals("", form.macros.fiberG)
        assertEquals("438", form.macros.calories)
    }

    @Test fun `blank calories or amount refuses the save rather than writing zero`() {
        assertNull(edit(chicken).withMacro(FoodEntryEdit.Field.CALORIES, "").applyTo(chicken))
        assertNull(edit(chicken).withAmount("").applyTo(chicken))
        assertNull(edit(chicken).withAmount("0").applyTo(chicken))
        assertNull(edit(legacy).withAmount("").applyTo(legacy))
        assertNull(edit(chicken).withName("  ").applyTo(chicken))
    }

    @Test fun `macros typed while the amount was blank belong to the next weight`() {
        val form = edit(chicken)
            .withAmount("")
            .withMacro(FoodEntryEdit.Field.CALORIES, "300")
            .withAmount("200")
        assertEquals("300", form.macros.calories)
        assertEquals(300, form.applyTo(chicken)!!.calories)
    }

    // MARK: - Saturated fat, sugar and sodium

    /** 60 g of crisps: totals for that weight, as the add form stores them. */
    private val crisps = FoodEntry(
        id = "crisps-1",
        name = "Crisps",
        servings = 1.0,
        amountGrams = 60.0,
        calories = 320, proteinG = 4, fatG = 20, carbsG = 30, fiberG = 2,
        date = "2026-09-15",
        loggedAt = 1_789_000_000_000L,
        meal = "SNACK",
        saturatedFatG = 1.8, sodiumMg = 330.0
    )

    @Test fun `opens them, blank for the one never recorded`() {
        val form = edit(crisps)
        assertEquals("1.8", form.macros.saturatedFatG)
        assertEquals("", form.macros.sugarG)
        assertEquals("330", form.macros.sodiumMg)
    }

    @Test fun `saving untouched keeps them exactly`() {
        assertEquals(crisps, edit(crisps).applyTo(crisps))
        assertEquals(chicken, edit(chicken).applyTo(chicken))
    }

    @Test fun `editing the weight rescales them like the macros`() {
        val saved = edit(crisps).withAmount("25").applyTo(crisps)!!
        assertEquals(133, saved.calories)
        assertEquals("1.8 x 25/60 = 0.75, to one decimal", 0.8, saved.saturatedFatG!!, 0.0)
        assertEquals("330 x 25/60 = 137.5, to a whole milligram", 138.0, saved.sodiumMg!!, 0.0)
        assertNull("blank is never rescaled into a number", saved.sugarG)
    }

    @Test fun `rescaling them starts from the basis, so it never drifts`() {
        val form = edit(crisps).withAmount("1").withAmount("7").withAmount("60")
        assertEquals("1.8", form.macros.saturatedFatG)
        assertEquals("330", form.macros.sodiumMg)
    }

    @Test fun `one typed by hand is the total for the weight beside it`() {
        val form = edit(crisps).withMacro(FoodEntryEdit.Field.SUGAR, "0.5").withAmount("120")
        assertEquals("1", form.macros.sugarG)
        assertEquals("660", form.macros.sodiumMg)
    }

    @Test fun `clearing one saves it as not recorded, never zero`() {
        val saved = edit(crisps).withMacro(FoodEntryEdit.Field.SODIUM, "").applyTo(crisps)!!
        assertNull(saved.sodiumMg)
        assertEquals(1.8, saved.saturatedFatG!!, 0.0)
    }

    @Test fun `by servings they stay per serving and servings multiplies them`() {
        val bar = legacy.copy(sugarG = 9.0, sodiumMg = 150.0)
        val saved = edit(bar).withAmount("3").applyTo(bar)!!
        assertEquals(9.0, saved.sugarG!!, 0.0)
        assertEquals(450.0, listOf(saved).nutrientTotals()!!.sodiumMg!!, 0.0)
    }

    // MARK: - A drink's amount (BACKUP-FORMAT food[].amountMl)

    /** 355 ml of a 42 kcal / 10.6 g carb per 100 ml cola, as the barcode path logs it. */
    private val cola = FoodEntry(
        id = "8E1C4C2A-0000-4000-8000-0000000000C0",
        name = "Cola, 355 ml",
        servings = 1.0,
        amountMl = 355.0,
        calories = 149, proteinG = 0, fatG = 0, carbsG = 38, fiberG = 0,
        sugarG = 37.6, sodiumMg = 14.2,
        date = "2026-12-11",
        loggedAt = 1_789_000_000_000L,
        meal = "SNACK"
    )

    @Test fun `a drink opens by volume, in milliliters or fluid ounces`() {
        val ml = edit(cola)
        assertTrue(ml.byWeight)
        assertTrue(ml.perMilliliter)
        assertEquals("355", ml.amount)
        assertEquals("ml", ml.amountUnit.abbreviation)
        val ounces = edit(cola, ServingUnit.OUNCES)
        assertEquals("12", ounces.amount)
        assertEquals("fl oz", ounces.amountUnit.abbreviation)
    }

    @Test fun `saving a drink untouched gives back the same entry, in either unit`() {
        assertEquals(cola, edit(cola).applyTo(cola))
        // 12 fl oz is shown, but the exact 355 ml is what is kept.
        assertEquals(cola, edit(cola, ServingUnit.OUNCES).applyTo(cola))
    }

    @Test fun `correcting a drink's amount rescales its figures by new over old, and stays a drink`() {
        val saved = edit(cola).withAmount("250").applyTo(cola)!!
        assertEquals(250.0, saved.amountMl!!, 0.0)
        assertNull(saved.amountGrams)
        assertEquals(1.0, saved.servings, 0.0)
        assertEquals(Math.round(149 * 250 / 355.0).toInt(), saved.calories)
        assertEquals(Math.round(38 * 250 / 355.0).toInt(), saved.carbsG)
        // Sugar to a tenth, sodium whole, as a weighed entry's are.
        assertEquals(26.5, saved.sugarG!!, 1e-9)
        assertEquals(10.0, saved.sodiumMg!!, 1e-9)
        assertEquals(saved.calories, listOf(saved).totals().calories)
    }

    @Test fun `fluid ounces convert to milliliters, and going back and forth never drifts`() {
        val saved = edit(cola, ServingUnit.OUNCES).withAmount("8").applyTo(cola)!!
        assertEquals(8 * 29.5735295625, saved.amountMl!!, 1e-9)
        val form = edit(cola).withAmount("1").withAmount("100").withAmount("355")
        assertEquals("149", form.macros.calories)
        assertEquals(cola.carbsG.toString(), form.macros.carbsG)
    }

    @Test fun `switching a drink's unit keeps the volume and the figures`() {
        val form = edit(cola).withUnit(ServingUnit.OUNCES)
        assertEquals("12", form.amount)
        assertEquals("149", form.macros.calories)
        assertEquals(355.0, form.applyTo(cola)!!.amountMl!!, 0.0)
    }

    @Test fun `a drink logged before the field stays a servings entry`() {
        val old = cola.copy(amountMl = null, name = "Cola, 355 ml")
        val form = edit(old)
        assertTrue(!form.byWeight && !form.perMilliliter)
        assertEquals(old, form.applyTo(old))
        assertNull(form.withAmount("2").applyTo(old)!!.amountMl)
    }

    @Test fun `correcting a drink's amount carries the new volume into its title`() {
        assertEquals("Cola, 500 ml", edit(cola).withAmount("500").applyTo(cola)!!.name)
        // In fluid ounces it is written in fluid ounces, as the add path writes it.
        assertEquals("Cola, 8 fl oz", edit(cola, ServingUnit.OUNCES).withAmount("8").applyTo(cola)!!.name)
        // Only the tail changes: a brand in parentheses and a size in the product's own name stay.
        val sized = cola.copy(name = "Coca-Cola Can, 12 fl oz (Coca-Cola), 355 ml")
        assertEquals("Coca-Cola Can, 12 fl oz (Coca-Cola), 500 ml", edit(sized).withAmount("500").applyTo(sized)!!.name)
    }

    @Test fun `a drink's title is left alone when the amount is not changed or the name has no volume`() {
        assertEquals(cola.name, edit(cola, ServingUnit.OUNCES).applyTo(cola)!!.name)
        assertEquals("Cola, 355 ml", edit(cola).withName("Cola, 355 ml").applyTo(cola)!!.name)
        val renamed = edit(cola).withName("My shake").withAmount("250").applyTo(cola)!!
        assertEquals("My shake", renamed.name)
        assertEquals(250.0, renamed.amountMl!!, 0.0)
        assertEquals("Cola 355 ml (diet)", edit(cola).withName("Cola 355 ml (diet)").withAmount("250").applyTo(cola)!!.name)
    }

    private val weighedOats = FoodEntry(
        id = "8E1C4C2A-0000-4000-8000-0000000000C1", name = "Oats, 40 g", servings = 1.0,
        amountGrams = 40.0, calories = 150, proteinG = 5, fatG = 3, carbsG = 27, fiberG = 4,
        date = "2026-12-11", loggedAt = 1_789_000_000_000L, meal = "BREAKFAST"
    )

    @Test fun `correcting a weighed entry's amount carries the new weight into its title`() {
        assertEquals("Oats, 80 g", edit(weighedOats).withAmount("80").applyTo(weighedOats)!!.name)
        // In ounces it is written in ounces, as the add path writes it.
        assertEquals("Oats, 2 oz", edit(weighedOats, ServingUnit.OUNCES).withAmount("2").applyTo(weighedOats)!!.name)
        // A tail written in ounces follows too, in the unit now shown.
        val inOunces = weighedOats.copy(name = "Oats, 1.4 oz")
        assertEquals("Oats, 80 g", edit(inOunces).withAmount("80").applyTo(inOunces)!!.name)
    }

    @Test fun `a weighed entry's title is left alone when the amount is not changed or the name has no weight`() {
        assertEquals("Oats, 40 g", edit(weighedOats, ServingUnit.OUNCES).applyTo(weighedOats)!!.name)
        assertEquals("Porridge", edit(weighedOats).withName("Porridge").withAmount("80").applyTo(weighedOats)!!.name)
        assertEquals("Oats 40 g (rolled)", edit(weighedOats).withName("Oats 40 g (rolled)").withAmount("80").applyTo(weighedOats)!!.name)
        // A volume is not a weight: "12 fl oz" in a weighed food's name is part of its name.
        assertEquals("Ice pop, 12 fl oz", edit(weighedOats).withName("Ice pop, 12 fl oz").withAmount("80").applyTo(weighedOats)!!.name)
    }

    @Test fun `a size in the name that is not the amount eaten is left alone`() {
        // "Bar, 60 g" is the product; 30 g of it was logged.
        val half = weighedOats.copy(name = "Bar, 60 g", amountGrams = 30.0)
        assertEquals("Bar, 60 g", edit(half).withAmount("45").applyTo(half)!!.name)
        val can = cola.copy(name = "Cola can, 355 ml", amountMl = 200.0)
        assertEquals("Cola can, 355 ml", edit(can).withAmount("250").applyTo(can)!!.name)
    }

    @Test fun `a blank or zero volume refuses the save rather than writing a zero`() {
        assertNull(edit(cola).withAmount("").applyTo(cola))
        assertNull(edit(cola).withAmount("0").applyTo(cola))
    }
}
