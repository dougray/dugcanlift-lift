package com.dugcanlift.macrocalc.data

import org.robolectric.RobolectricTestRunner
import org.junit.runner.RunWith
import com.dugcanlift.kit.IngredientParser
import com.dugcanlift.kit.ShoppingAisle
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * The shopping list by aisle (LIFT superproject plan `2026-11-12-recime-2-cook-mode-and-aisles.md`
 * Task 7, and the execution plan's Phase B deltas). The matcher is the kit's [ShoppingAisle]; these
 * pin what this build feeds it and that grouping changes nothing but where a line sits.
 */
@RunWith(RobolectricTestRunner::class)
class ShoppingAisleLineTest {

    private fun recipe(vararg lines: String, servings: Double = 1.0) = Recipe(
        name = "R",
        servings = servings,
        ingredients = lines.map { IngredientParser.parse(it) }
    )

    private fun lines(vararg recipes: Recipe): List<ShoppingListLine> {
        val meals = recipes.map { PlannedMeal(recipeId = it.id, date = "2026-12-01", servings = it.servings) }
        return ShoppingList.build(meals, recipes.associateBy { it.id })
    }

    @Test
    fun anUnparsedLineIsOther() {
        // No parsed item, so no name to match: Other, whatever the sentence mentions.
        val line = lines(recipe("Salt to taste")).single()
        assertTrue(line.unparsed.isNotEmpty())
        assertEquals(ShoppingAisle.OTHER, line.aisle)
    }

    @Test
    fun aParsedLineCarriesItsAisle() {
        val line = lines(recipe("2 cups coconut milk")).single()
        assertEquals(ShoppingAisle.of("coconut milk"), line.aisle)
        assertEquals(ShoppingAisle.CANNED, line.aisle)
    }

    @Test
    fun aCanUnitIsCanned() {
        // The parser moves "can" into the unit, leaving "tomatoes", which alone is produce.
        val parsed = IngredientParser.parse("1 can (14 oz) tomatoes")
        assertEquals("can", parsed.unit)
        assertEquals(ShoppingAisle.CANNED, lines(recipe("1 can (14 oz) tomatoes")).single().aisle)
        // A can on any ingredient behind the line wins.
        val merged = lines(recipe("2 tomatoes"), recipe("1 can tomatoes")).single()
        assertEquals(ShoppingAisle.CANNED, merged.aisle)
        // Tomatoes with no can are produce, the same name.
        assertEquals(ShoppingAisle.PRODUCE, lines(recipe("2 tomatoes")).single().aisle)
        assertEquals(ShoppingAisle.CANNED, ShoppingAisle.ofAddedText("2 cans black beans"))
    }

    @Test
    fun anAddedItemWithNoParsedItemIsOther() {
        val added = ShoppingRow.Added(AddedShoppingItem(id = "a", text = "paper towels", addedAt = 1))
        assertEquals(ShoppingAisle.ofAddedText("paper towels"), added.aisle)
        assertEquals(ShoppingAisle.OTHER, added.aisle)
    }

    @Test
    fun addedAndDerivedOfOneNameShareAnAisle() {
        val derived = lines(recipe("600 g chicken thigh")).single()
        val item = AddedShoppingItem(id = "b", text = "Chicken thigh, 600 g", addedAt = 5)
        val rows = ShoppingRows.merge(listOf(derived), listOf(item), emptyMap())
        val groups = ShoppingRows.grouped(rows)
        val meat = groups.single { it.first == ShoppingAisle.MEAT }.second
        // Same aisle, adjacent, the derived line first.
        assertEquals(listOf("chicken thigh", ShoppingRows.addedTickKey("b")), meat.map { it.tickKey })
        // Their ticks are independent keys in the one table.
        assertFalse(meat[0].tickKey == meat[1].tickKey)
    }

    @Test
    fun groupingKeepsTicksAndAmounts() {
        val derived = lines(
            recipe("2 cups rice", "300 g chicken breast", "1 can chickpeas", "salt to taste", "2 lemons", servings = 2.0)
        )
        val added = listOf(
            AddedShoppingItem(id = "x", text = "2 lemons", addedAt = 1),
            AddedShoppingItem(id = "y", text = "paper towels", addedAt = 2)
        )
        val rows = ShoppingRows.merge(derived, added, mapOf("rice" to "basmati"))
        val grouped = ShoppingRows.grouped(rows)
        // Every row once, nothing changed: same keys, amounts, unparsed and notes.
        assertEquals(rows.toSet(), grouped.flatMap { it.second }.toSet())
        assertEquals(rows.size, grouped.sumOf { it.second.size })
        // Aisles in the kit's order, none empty.
        assertEquals(grouped.map { it.first }, grouped.map { it.first }.sortedBy { it.ordinal })
        assertTrue(grouped.all { it.second.isNotEmpty() })
        // Within an aisle the list's own order.
        grouped.forEach { (_, inAisle) -> assertEquals(rows.filter { it in inAisle }, inAisle) }
    }

    @Test
    fun noteStaysWithItsLineWhenGrouped() {
        val derived = lines(recipe("300 g chicken breast", "2 lemons"))
        val notes = mapOf("chicken breast" to "skin on")
        val grouped = ShoppingRows.grouped(ShoppingRows.merge(derived, emptyList(), notes))
        val chicken = grouped.flatMap { it.second }.single { it.tickKey == "chicken breast" }
        assertEquals("skin on", chicken.note)
        val text = ShoppingRows.text(ShoppingRows.merge(derived, emptyList(), notes), emptySet(), groupByAisle = true)
        val at = text.lines().indexOfFirst { it.contains("chicken breast") }
        assertTrue(text, text.lines()[at + 1].contains("skin on"))
    }

    @Test
    fun sharedTextFollowsTheSwitch() {
        val derived = lines(recipe("300 g chicken breast", "2 lemons", "1 can chickpeas"))
        val rows = ShoppingRows.merge(derived, listOf(AddedShoppingItem(id = "z", text = "paper towels", addedAt = 1)), emptyMap())
        val on = ShoppingRows.text(rows, emptySet(), groupByAisle = true)
        val off = ShoppingRows.text(rows, emptySet(), groupByAisle = false)
        // On: a heading per non-empty aisle, in the kit's order.
        val headings = ShoppingRows.grouped(rows).map { it.first.title }
        val at = headings.map { heading -> on.lines().indexOf(heading) }
        assertTrue(on, at.all { it >= 0 })
        assertEquals(at, at.sorted())
        // Off: today's flat list, no heading at all, and the same as the old call.
        assertTrue(headings.none { it in off.lines() })
        assertEquals(ShoppingRows.text(rows, emptySet()), off)
    }

    @Test
    fun theSwitchWordsAreTheSpecs() {
        assertEquals("Group by aisle", ShoppingRows.GROUP_BY_AISLE)
        assertEquals(
            listOf("Produce", "Meat & seafood", "Dairy & eggs", "Bakery", "Frozen", "Canned & jarred",
                "Pantry", "Spices", "Drinks", "Other"),
            ShoppingAisle.entries.map { it.title }
        )
    }
}

/**
 * Every case in dugcanlift-kit's `data/aisles-cases.json` through **this app's own** shopping
 * builder, so the rule the kit pins is the rule this list shows. The fixture and its `.sha256` are
 * the kit's bytes: copy both from `dugcanlift-kit/data/` together, never edit either here and never
 * regenerate them from this code.
 */
class AisleFixtureTest {

    private fun bytes(name: String) = javaClass.classLoader!!.getResourceAsStream("fixtures/$name")!!.readBytes()

    private val cases: List<org.json.JSONObject> by lazy {
        val all = org.json.JSONObject(String(bytes("aisles-cases.json"), Charsets.UTF_8)).getJSONArray("cases")
        (0 until all.length()).map { all.getJSONObject(it) }
    }

    @Test
    fun theFixtureIsTheKitsBytes() {
        val sum = String(bytes("aisles-cases.sha256"), Charsets.UTF_8).trim().split(Regex("\\s+")).first()
        val actual = java.security.MessageDigest.getInstance("SHA-256").digest(bytes("aisles-cases.json"))
            .joinToString("") { "%02x".format(it) }
        assertEquals(
            "aisles-cases.json does not match aisles-cases.sha256. Copy dugcanlift-kit/data/aisles-cases.json " +
                "AND aisles-cases.sha256 over together; never edit either here.",
            sum, actual
        )
    }

    @Test
    fun everyCaseThroughThisAppsShoppingBuilder() {
        assertTrue(cases.size >= 160)
        val wrong = cases.mapNotNull { c ->
            val input = c.getString("input")
            val expected = ShoppingAisle.fromId(c.getString("aisle"))!!
            val unit = if (c.isNull("unit")) null else c.optString("unit", "").ifEmpty { null }
            val got = when (c.getString("kind")) {
                "name", "note" -> {
                    val r = Recipe(name = "R", ingredients = listOf(
                        com.dugcanlift.kit.RecipeIngredient(rawText = input, item = input, qty = 1.0, unit = unit)
                    ))
                    ShoppingList.build(listOf(PlannedMeal(recipeId = r.id)), mapOf(r.id to r)).single().aisle
                }
                "noItem" -> {
                    val r = Recipe(name = "R", ingredients = listOf(IngredientParser.parse(input)))
                    ShoppingList.build(listOf(PlannedMeal(recipeId = r.id)), mapOf(r.id to r)).single().aisle
                }
                "added" -> ShoppingRow.Added(AddedShoppingItem(id = "x", text = input, addedAt = 0)).aisle
                else -> error("unknown kind ${c.getString("kind")}")
            }
            if (got == expected) null else "${c.getString("kind")} \"$input\": expected $expected, got $got"
        }
        assertTrue(wrong.joinToString("\n"), wrong.isEmpty())
    }

    @Test
    fun aNoItemCaseIsOther() {
        assertTrue(cases.filter { it.getString("kind") == "noItem" }.all { it.getString("aisle") == "other" })
    }
}
