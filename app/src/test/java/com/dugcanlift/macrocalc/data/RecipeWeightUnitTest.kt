package com.dugcanlift.macrocalc.data

import androidx.test.core.app.ApplicationProvider
import com.dugcanlift.kit.DoughFormula
import com.dugcanlift.kit.DoughUnit
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/**
 * The recipe weight unit: grams or ounces, display only, and switching converts through grams --
 * it never relabels the number (Coach's rule, spec "Behavior to pin in tests" 18).
 */
@RunWith(RobolectricTestRunner::class)
class RecipeWeightUnitTest {

    private val context get() = ApplicationProvider.getApplicationContext<android.content.Context>()

    @Test
    fun `recipe weight unit converts through grams`() {
        val grams = RecipeWeightField.of(1200.0, RecipeWeightUnit.GRAMS)
        assertEquals("1200", grams.text)

        val ounces = grams.inUnit(RecipeWeightUnit.OUNCES)
        assertEquals("42.33", ounces.text)
        assertEquals("the mass is unchanged, never relabelled", 1200.0, ounces.grams!!, 0.0)

        val back = ounces.inUnit(RecipeWeightUnit.GRAMS)
        assertEquals("grams to ounces to grams is exact", "1200", back.text)
        assertEquals(1200.0, back.grams!!, 0.0)
    }

    @Test
    fun `a weight typed in ounces is stored in grams`() {
        val typed = RecipeWeightField.of(null, RecipeWeightUnit.OUNCES).typed("14")
        assertEquals(14 * 28.349523125, typed.grams!!, 1e-9)
        assertEquals("396.89", typed.inUnit(RecipeWeightUnit.GRAMS).text)
    }

    @Test
    fun `an ounce is the kit's ounce`() {
        assertEquals(DoughFormula.GRAMS_PER_OUNCE, RecipeWeightUnit.OUNCES.toGrams(1.0), 0.0)
        assertEquals(DoughUnit.OUNCES, RecipeWeightUnit.OUNCES.doughUnit)
        assertEquals(DoughUnit.GRAMS, RecipeWeightUnit.GRAMS.doughUnit)
    }

    @Test
    fun `blank, zero and junk are not weighed`() {
        listOf("", " ", "0", "-3", "abc").forEach {
            assertNull(it, RecipeWeightField.of(500.0, RecipeWeightUnit.GRAMS).typed(it).grams)
        }
        assertEquals("", RecipeWeightField.of(null, RecipeWeightUnit.GRAMS).text)
        assertEquals("", RecipeWeightField.of(0.0, RecipeWeightUnit.GRAMS).text)
        // Nothing to convert: a blank stays blank in the other unit.
        assertEquals("", RecipeWeightField.of(null, RecipeWeightUnit.GRAMS).inUnit(RecipeWeightUnit.OUNCES).text)
    }

    @Test
    fun `field text is two decimals with a point in every locale`() {
        val previous = java.util.Locale.getDefault()
        try {
            java.util.Locale.setDefault(java.util.Locale.GERMANY)
            assertEquals("600.5", RecipeWeightUnit.GRAMS.fieldText(600.5))
            assertEquals("0.16", RecipeWeightUnit.OUNCES.fieldText(4.6))
        } finally {
            java.util.Locale.setDefault(previous)
        }
    }

    @Test
    fun `the preference is stored as g or oz and starts at grams`() {
        val prefs = context.getSharedPreferences("dcl_settings", android.content.Context.MODE_PRIVATE)
        prefs.edit().clear().commit()
        val settings = SettingsStore.get(context)
        assertEquals(RecipeWeightUnit.GRAMS, settings.recipeWeightUnit)
        settings.recipeWeightUnit = RecipeWeightUnit.OUNCES
        assertEquals("oz", prefs.getString("recipeWeightUnit", null))
        assertEquals(RecipeWeightUnit.OUNCES, settings.recipeWeightUnit)
        settings.recipeWeightUnit = RecipeWeightUnit.GRAMS
        assertEquals("g", prefs.getString("recipeWeightUnit", null))
        assertEquals(RecipeWeightUnit.GRAMS, RecipeWeightUnit.fromKey("stone"))
    }
}
