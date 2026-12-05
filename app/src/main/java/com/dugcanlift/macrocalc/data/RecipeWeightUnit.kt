package com.dugcanlift.macrocalc.data

import com.dugcanlift.kit.DoughFormula
import com.dugcanlift.kit.DoughUnit
import java.math.BigDecimal
import java.math.RoundingMode
import androidx.annotation.StringRes
import com.dugcanlift.macrocalc.R
import com.dugcanlift.macrocalc.L10n

/**
 * How a recipe's weight is read and typed: grams or ounces, never a volume (a cup of oil and a cup
 * of flour are not the same mass, which is why only weights get costed). The recipe editor's total
 * weight and the Dough tool's piece weight both follow it. Coach's `recipeWeightUnit`, the same
 * preference under the same name and the same stored values, "g" and "oz".
 *
 * **Display only.** [Recipe.totalWeightGrams] and the dough's piece weight are always grams, and
 * switching the unit converts through grams: it never relabels the number (that turned 1200 g into
 * 1200 oz on Coach iPhone before the rule existed). An ounce is the kit's 28.349523125 g, so the
 * dough table and this field agree to the last digit.
 *
 * Separate from [ServingUnit], the food log's serving-size choice: a recipe weighed in ounces says
 * nothing about how a person logs a portion.
 */
enum class RecipeWeightUnit(val key: String, @StringRes private val labelRes: Int) {
    GRAMS("g", R.string.unit_grams),
    OUNCES("oz", R.string.unit_ounces);

    val label: String get() = L10n.s(labelRes)

    val abbreviation: String get() = key

    /** The kit's spelling of the same choice, for [DoughFormula]'s text. */
    val doughUnit: DoughUnit get() = if (this == GRAMS) DoughUnit.GRAMS else DoughUnit.OUNCES

    fun fromGrams(grams: Double): Double =
        if (this == GRAMS) grams else DoughFormula.ouncesFromGrams(grams)

    fun toGrams(value: Double): Double =
        if (this == GRAMS) value else DoughFormula.gramsFromOunces(value)

    /**
     * Grams shown in this unit for a field: at most two decimals (0.01 oz), trailing zeros
     * dropped, a `.` decimal in every locale -- what [normalizeDecimalInput] and `toDoubleOrNull`
     * read back. Half-up on the shortest decimal string, as every Cook number is.
     */
    fun fieldText(grams: Double): String {
        val value = fromGrams(grams)
        if (!value.isFinite()) return ""
        val rounded = BigDecimal.valueOf(value).setScale(2, RoundingMode.HALF_UP)
        if (rounded.signum() == 0) return "0"
        return rounded.stripTrailingZeros().toPlainString()
    }

    /** A typed weight in grams, or null when blank, junk, zero or negative: blank is "not weighed". */
    fun typedGrams(text: String): Double? =
        text.trim().toDoubleOrNull()?.takeIf { it.isFinite() && it > 0 }?.let { toGrams(it) }

    companion object {
        /** An unknown or missing key is grams, the default. */
        fun fromKey(key: String?): RecipeWeightUnit = entries.firstOrNull { it.key == key } ?: GRAMS
    }
}

/**
 * The recipe editor's total-weight field: the grams it holds and the text it shows.
 *
 * The grams are the truth. Typing sets both; switching the unit rewrites only the text, from the
 * grams, so grams to ounces to grams gives back exactly the weight that was there -- rounding the
 * ounce text and converting *that* back would drift a dish by a few hundredths every switch.
 */
data class RecipeWeightField(val grams: Double?, val text: String, val unit: RecipeWeightUnit) {

    fun typed(newText: String): RecipeWeightField =
        copy(text = newText, grams = unit.typedGrams(newText))

    fun inUnit(next: RecipeWeightUnit): RecipeWeightField {
        if (next == unit) return this
        // A weight that does not read (blank, "0") has nothing to convert; it stays as typed.
        val shown = grams?.let { next.fieldText(it) } ?: text
        return RecipeWeightField(grams, shown, next)
    }

    companion object {
        fun of(grams: Double?, unit: RecipeWeightUnit): RecipeWeightField {
            val weighed = grams?.takeIf { it.isFinite() && it > 0 }
            return RecipeWeightField(weighed, weighed?.let { unit.fieldText(it) } ?: "", unit)
        }
    }
}
