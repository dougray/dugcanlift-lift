package com.dugcanlift.macrocalc.data

import androidx.test.core.app.ApplicationProvider
import com.dugcanlift.kit.DoughFermentation
import com.dugcanlift.kit.DoughFormula
import com.dugcanlift.kit.DoughInput
import com.dugcanlift.kit.DoughPercents
import com.dugcanlift.kit.DoughStyles
import com.dugcanlift.kit.DoughUnit
import com.dugcanlift.kit.DoughYeastType
import com.dugcanlift.kit.IngredientParser
import kotlinx.coroutines.test.runTest
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import java.security.MessageDigest
import java.util.Locale

/**
 * Cook -> Dough: Save as recipe and the input rules, against dugcanlift-kit's
 * `data/dough-cases.json`, copied byte for byte with its `dough-cases.sha256` into
 * `src/test/resources/fixtures/`. Never edit either file here and never regenerate them from this
 * code: copy both from the kit together. The maths and the strings are the kit's and are tested
 * there; this checks what the app does with them.
 */
@RunWith(RobolectricTestRunner::class)
class DoughSaveTest {

    private val context get() = ApplicationProvider.getApplicationContext<android.content.Context>()

    private fun resourceBytes(name: String) =
        javaClass.classLoader!!.getResourceAsStream("fixtures/$name")!!.readBytes()

    private val table: JSONObject by lazy { JSONObject(String(resourceBytes("dough-cases.json"), Charsets.UTF_8)) }

    private val cases: List<JSONObject>
        get() = table.getJSONArray("cases").let { a -> (0 until a.length()).map { a.getJSONObject(it) } }

    private fun case(id: String) = cases.first { it.getString("id") == id }

    private fun input(c: JSONObject): DoughInput {
        val percents = if (c.isNull("percents")) null else c.getJSONObject("percents").let {
            DoughPercents(it.getDouble("hydration"), it.getDouble("salt"), it.getDouble("oil"),
                it.getDouble("sugar"), it.getDouble("yeast"))
        }
        return DoughInput(
            style = DoughStyles.style(c.getString("style"))!!,
            pieces = c.getInt("pieces"),
            pieceGrams = c.getDouble("pieceGrams"),
            yeastType = DoughYeastType.fromId(c.getString("yeastType"))!!,
            fermentation = DoughFermentation.fromId(c.getString("fermentation"))!!,
            percents = percents
        )
    }

    private fun unit(c: JSONObject) = RecipeWeightUnit.fromKey(c.getString("unit"))

    private fun strings(a: JSONArray) = (0 until a.length()).map { a.getString(it) }

    // See PlanImporterTest: RecipeRepository is a process-wide singleton Robolectric reuses.
    @Before
    fun resetSingleton() {
        val field = RecipeRepository::class.java.getDeclaredField("instance")
        field.isAccessible = true
        field.set(null, null)
    }

    // --- The fixture ----------------------------------------------------------

    @Test
    fun `the dough cases are the kit's bytes`() {
        val sum = String(resourceBytes("dough-cases.sha256"), Charsets.UTF_8).trim()
        assertTrue("dough-cases.sha256 should be one bare sha256", sum.matches(Regex("[0-9a-f]{64}")))
        val actual = MessageDigest.getInstance("SHA-256").digest(resourceBytes("dough-cases.json"))
            .joinToString("") { "%02x".format(it) }
        assertEquals(
            "dough-cases.json does not match dough-cases.sha256. Copy dugcanlift-kit/data/" +
                "dough-cases.json AND dough-cases.sha256 over together; never edit either here.",
            sum, actual
        )
    }

    // --- Save as recipe -------------------------------------------------------

    /** The spec's worked example, saved through the repository as the editor's Save does. */
    @Test
    fun `the spec example saves the fixture recipe`() = runTest {
        val c = case("spec-example")
        val expected = c.getJSONObject("expect").getJSONObject("recipe")
        val repo = RecipeRepository.get(context)

        val saved = DoughSave.save(repo, input(c), unit(c))

        val stored = repo.recipes.value.single()
        assertEquals(saved, stored)
        assertEquals("Neapolitan dough, 6 × 425 g", stored.name)
        assertEquals(expected.getString("title"), stored.name)
        assertEquals(expected.getDouble("servings"), stored.servings, 0.0)
        assertEquals(expected.getDouble("totalWeightGrams"), stored.totalWeightGrams!!, 1e-9)
        assertEquals(strings(expected.getJSONArray("lines")), stored.ingredients.map { it.rawText })
        assertEquals(strings(expected.getJSONArray("steps")), stored.steps)
        assertNull("no flour is assumed: the macros are not set", stored.nutritionPerServing)
    }

    /** Each saved line, read back through the parser, is the table's grams for its row. */
    @Test
    fun `the spec example's lines parse back to the table's grams`() {
        val recipe = DoughSave.recipe(input(case("spec-example")), RecipeWeightUnit.GRAMS)
        assertEquals(listOf(1545.0, 958.0, 43.0, 4.6), recipe.ingredients.map { it.grams })
        assertEquals(listOf("g", "g", "g", "g"), recipe.ingredients.map { it.unit })
        assertEquals(
            listOf("bread flour", "water", "salt", "instant dry yeast"),
            recipe.ingredients.map { it.item }
        )
    }

    /** Every case: the lines, the title in the case's unit, and each line's grams against its row. */
    @Test
    fun `every case saves its fixture recipe`() {
        cases.forEach { c ->
            val id = c.getString("id")
            val expected = c.getJSONObject("expect").getJSONObject("recipe")
            val recipe = DoughSave.recipe(input(c), unit(c))
            assertEquals(id, expected.getString("title"), recipe.name)
            assertEquals(id, expected.getDouble("servings"), recipe.servings, 0.0)
            assertEquals(id, expected.getDouble("totalWeightGrams"), recipe.totalWeightGrams!!, 1e-6)
            assertEquals(id, strings(expected.getJSONArray("lines")), recipe.ingredients.map { it.rawText })
            assertEquals(id, strings(expected.getJSONArray("steps")), recipe.steps)
            recipe.ingredients.forEach { ingredient ->
                val reread = IngredientParser.parse(ingredient.rawText)
                assertEquals("$id ${ingredient.rawText}", ingredient.grams, reread.grams)
                assertEquals("$id ${ingredient.rawText}", ingredient.rawText.substringBefore(" g ").toDouble(), reread.grams!!, 0.0)
            }
        }
    }

    /**
     * A German phone writes "1,5" for one and a half; the saved lines must not. They are written
     * locale-free and read back the same grams under de_DE as under en_US.
     */
    @Test
    fun `saved lines round trip in German`() {
        val c = case("overrides")
        val previous = Locale.getDefault()
        val inGerman = try {
            Locale.setDefault(Locale.GERMANY)
            DoughSave.recipe(input(c), unit(c))
        } finally {
            Locale.setDefault(previous)
        }
        val inEnglish = try {
            Locale.setDefault(Locale.US)
            DoughSave.recipe(input(c), unit(c))
        } finally {
            Locale.setDefault(previous)
        }
        assertEquals(inEnglish.ingredients, inGerman.ingredients)
        assertEquals(strings(c.getJSONObject("expect").getJSONObject("recipe").getJSONArray("lines")),
            inGerman.ingredients.map { it.rawText })
        assertTrue(inGerman.ingredients.none { it.rawText.contains(',') })
    }

    @Test
    fun `an ounce dough saves grams and titles in ounces`() {
        val c = case("ounces")
        val recipe = DoughSave.recipe(input(c), RecipeWeightUnit.OUNCES)
        assertEquals("New York dough, 2 × 14 oz", recipe.name)
        assertTrue(recipe.ingredients.all { it.unit == "g" })
    }

    // --- The input rules --------------------------------------------------------

    @Test
    fun `the calculator starts at Neapolitan's defaults`() {
        val s = DoughState.initial()
        assertEquals("neapolitan", s.styleId)
        assertEquals(4, s.pieces)
        assertEquals(249.0, s.pieceGrams, 0.0)
        assertEquals(12, s.diameter)
        assertEquals(DoughYeastType.INSTANT, s.yeastType)
        assertEquals(DoughFermentation.SAME_DAY, s.fermentation)
        assertNull(s.percents)
        assertEquals(case("neapolitan-defaults").getJSONObject("expect").getString("summary"),
            DoughFormula.summary(s.input, DoughUnit.GRAMS))
    }

    @Test
    fun `blankPercentReadsAsZero`() {
        val start = DoughState.initial().withStyle("newYork")
        listOf("", "  ", "abc", "-3", "NaN", "Infinity").forEach { typed ->
            assertEquals(typed, 0.0, DoughState.percentFromField(typed), 0.0)
        }

        // Oil and sugar cleared: their rows hide.
        val noOil = start.withPercent(DoughPercentField.OIL, "").withPercent(DoughPercentField.SUGAR, "")
        val names = DoughFormula.rows(noOil.input).map { it.name }
        assertFalse(names.contains("Olive oil"))
        assertFalse(names.contains("Sugar"))

        // Water, salt and yeast cleared: their rows stay, at 0, and the table still totals T.
        val bare = start.withPercent(DoughPercentField.WATER, "")
            .withPercent(DoughPercentField.SALT, "")
            .withPercent(DoughPercentField.YEAST, "")
        val rows = DoughFormula.rows(bare.input)
        assertEquals(listOf("Flour", "Water", "Salt", "Instant dry yeast", "Olive oil", "Sugar"), rows.map { it.name })
        assertEquals(0.0, rows[1].grams, 0.0)
        assertEquals(0.0, rows[2].grams, 0.0)
        assertEquals(0.0, rows[3].grams, 0.0)
        assertEquals(bare.input.totalGrams, rows.sumOf { it.grams }, 1e-9)
        rows.forEach { assertTrue(it.grams.isFinite() && it.grams >= 0) }
        assertEquals("0%", DoughFormula.percentText(rows[1].percent, false))
        assertFalse(DoughFormula.text(bare.input, DoughUnit.GRAMS).contains("NaN", ignoreCase = true))
    }

    @Test
    fun `one percent edited keeps the other four at the style's figures`() {
        val s = DoughState.initial().withPercent(DoughPercentField.WATER, "65")
        assertEquals(DoughPercents(65.0, 2.8, 0.0, 0.0, 0.3), s.percents)
        assertTrue(s.edited)
        assertEquals("65", DoughState.percentFieldText(s.shownPercents.hydration))
    }

    @Test
    fun `a new style resets everything but the yeast type and fermentation`() {
        val s = DoughState.initial()
            .withYeast(DoughYeastType.FRESH, DoughFermentation.OVERNIGHT)
            .withPieces("9")
            .withPieceWeight("300", RecipeWeightUnit.GRAMS)
            .withPercent(DoughPercentField.SALT, "3")
            .withStyle("pan")
        assertEquals("pan", s.styleId)
        assertEquals(1, s.pieces)
        assertEquals(900.0, s.pieceGrams, 0.0)
        assertNull(s.diameter)
        assertNull(s.percents)
        assertEquals(DoughYeastType.FRESH, s.yeastType)
        assertEquals(DoughFermentation.OVERNIGHT, s.fermentation)
    }

    @Test
    fun `a new yeast or fermentation keeps edits and puts the yeast back to the style's`() {
        val edited = DoughState.initial()
            .withPercent(DoughPercentField.WATER, "70")
            .withPercent(DoughPercentField.OIL, "2")
            .withPercent(DoughPercentField.YEAST, "1.5")
        val moved = edited.withYeast(DoughYeastType.ACTIVE_DRY, DoughFermentation.COLD_MULTI)
        val p = moved.percents!!
        assertEquals(70.0, p.hydration, 0.0)
        assertEquals(2.0, p.oil, 0.0)
        assertEquals(2.8, p.salt, 0.0)
        // (0.3 x 1.25) x 0.25, the kit's order; the typed 1.5 does not carry across.
        assertEquals((0.3 * 1.25) * 0.25, p.yeast, 0.0)

        // An unedited dough simply follows the style.
        val plain = DoughState.initial().withYeast(DoughYeastType.FRESH, DoughFermentation.SAME_DAY)
        assertNull(plain.percents)
        assertEquals(0.9, plain.shownPercents.yeast, 1e-12)
    }

    @Test
    fun `the yeast type keeps the dough's weight fixed`() {
        val c = case("fresh-overnight")
        val s = DoughState.initial().withPieces("6").withPieceWeight("425", RecipeWeightUnit.GRAMS)
            .withYeast(DoughYeastType.FRESH, DoughFermentation.OVERNIGHT)
        assertEquals(c.getJSONObject("expect").getString("text"), DoughFormula.text(s.input, DoughUnit.GRAMS))
        assertEquals(2550.0, DoughFormula.rows(s.input).sumOf { it.grams }, 1e-9)
    }

    @Test
    fun `use the style's percentages clears every edit`() {
        val s = DoughState.initial().withPercent(DoughPercentField.SALT, "2").withStylePercents()
        assertNull(s.percents)
        assertFalse(s.edited)
    }

    @Test
    fun `typing a piece weight clears the diameter, and a diameter sets its suggestion`() {
        val s = DoughState.initial()
        assertEquals(12, s.diameter)
        val typed = s.withPieceWeight("260", RecipeWeightUnit.GRAMS)
        assertNull(typed.diameter)
        assertEquals(260.0, typed.pieceGrams, 0.0)

        val sixteen = typed.withDiameter(16)
        assertEquals(16, sixteen.diameter)
        assertEquals(DoughStyles.suggestedPieceGrams(DoughStyles.style("neapolitan")!!, 16)!!, sixteen.pieceGrams, 0.0)

        // A loaf has no diameter to pick.
        val loaf = DoughState.initial().withStyle("loaf")
        assertEquals(loaf, loaf.withDiameter(12))
    }

    @Test
    fun `a piece weight typed in ounces is held in grams`() {
        val s = DoughState.initial().withPieceWeight("14", RecipeWeightUnit.OUNCES)
        assertEquals(14 * DoughFormula.GRAMS_PER_OUNCE, s.pieceGrams, 1e-9)
        assertEquals("14", RecipeWeightUnit.OUNCES.fieldText(s.pieceGrams))
    }

    @Test
    fun `pieces run from 1 to 24 and anything else keeps the last good figure`() {
        val s = DoughState.initial()
        assertEquals(1, s.withPieces("1").pieces)
        assertEquals(24, s.withPieces("24").pieces)
        assertEquals(4, s.withPieces("0").pieces)
        assertEquals(4, s.withPieces("25").pieces)
        assertEquals(4, s.withPieces("").pieces)
        assertEquals(4, s.withPieces("two").pieces)
        // And junk weights do the same.
        listOf("", "0", "-5", "abc").forEach {
            assertEquals(it, s, s.withPieceWeight(it, RecipeWeightUnit.GRAMS))
        }
    }
}
