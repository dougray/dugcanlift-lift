package com.dugcanlift.macrocalc.data

import com.dugcanlift.kit.ShareNutrients
import kotlin.math.abs
import kotlin.math.roundToInt

/**
 * What the edit form holds while a logged entry is being changed, and the
 * arithmetic that turns it back into a [FoodEntry]. A value type with no view in
 * it, so the rules that decide what a day's total becomes can be tested.
 *
 * An entry is edited in the shape it was logged in, because the two shapes mean
 * different things by the same numbers (see [FoodEntry.amountGrams]):
 *
 * - **By weight** (`amountGrams` set): servings is 1 and the macros are already
 *   the totals for that weight. The form shows those totals. Changing the weight
 *   rescales them in proportion, from the weight and macros they were last
 *   *typed* for, and rounds once -- so nudging the weight back and forth never
 *   drifts a number, and a macro typed by hand is taken as the total for the
 *   weight shown beside it.
 * - **By servings** (legacy, `amountGrams` null): the macros are per serving and
 *   the servings count multiplies them, as [FoodEntry.totalCalories] does.
 *   Changing servings leaves the per-serving numbers alone.
 *
 * A drink logged from a per-100 ml product is the first shape with milliliters for its weight
 * ([FoodEntry.amountMl], [perMilliliter]): the same rescaling, by new over old volume.
 *
 * There is no switching between the two. A serving has no weight, and inventing
 * one to convert would put a number in someone's log that nobody measured.
 *
 * Blank stays blank: a blank macro field is never rescaled into a number, and a
 * blank or unreadable amount or calories refuses the save rather than writing a
 * zero nobody entered. FoodEntry's protein/fat/carbs/fibre are not nullable, so
 * a blank one saves as 0, the same as the add form does. Saturated fat, sugar
 * and sodium are nullable, and blank saves as null -- not recorded -- because
 * a zero there would count as a food with no sodium in a day's total. They
 * rescale with the weight like the macros, rounded to one decimal of a gram
 * and to a whole milligram.
 */
data class FoodEntryEdit(
    val name: String,
    val meal: Meal,
    val byWeight: Boolean,
    /** Weight in [unit] when [byWeight], otherwise a servings count. */
    val amount: String,
    val unit: ServingUnit,
    val macros: MacroText,
    /** The grams [basisMacros] were last typed for. Null when unknown. */
    val basisGrams: Double?,
    val basisMacros: MacroText,
    /**
     * The exact weight, while the amount field only shows it rounded -- on
     * opening, and after a unit switch. Without it, opening a 150 g entry in
     * ounces and saving untouched would store 5.3 oz, which is 150.25 g.
     * Cleared the moment the amount is typed.
     */
    val exactGrams: Double? = null,
    /**
     * A drink logged from a per-100 ml product: [byWeight] is still true (it means "by amount"),
     * but the amount is milliliters or fluid ounces, and [grams], [exactGrams] and [basisGrams]
     * hold milliliters. Saved as [FoodEntry.amountMl], never [FoodEntry.amountGrams].
     */
    val perMilliliter: Boolean = false,
) {
    data class MacroText(
        val calories: String,
        val proteinG: String,
        val fatG: String,
        val carbsG: String,
        val fiberG: String,
        val saturatedFatG: String = "",
        val sugarG: String = "",
        val sodiumMg: String = "",
    ) {
        /** Every field scaled from one weight to another. Blank stays blank. */
        fun rescaled(fromGrams: Double, toGrams: Double) = MacroText(
            rescale(calories, fromGrams, toGrams), rescale(proteinG, fromGrams, toGrams),
            rescale(fatG, fromGrams, toGrams), rescale(carbsG, fromGrams, toGrams),
            rescale(fiberG, fromGrams, toGrams),
            rescaleDetail(saturatedFatG, fromGrams, toGrams, milligrams = false),
            rescaleDetail(sugarG, fromGrams, toGrams, milligrams = false),
            rescaleDetail(sodiumMg, fromGrams, toGrams, milligrams = true),
        )
    }

    enum class Field { CALORIES, PROTEIN, FAT, CARBS, FIBER, SATURATED_FAT, SUGAR, SODIUM }

    /** What the amount field is typed in: grams or ounces, or milliliters or fluid ounces for a drink. */
    val amountUnit: AmountUnit get() = AmountUnit.of(unit, perMilliliter)

    /** The weight the amount field currently reads as, in grams (milliliters for a drink). */
    val grams: Double?
        get() = if (!byWeight) null
            else exactGrams ?: amount.toDoubleOrNull()?.let(amountUnit::toBase)?.takeIf(::positive)

    val servings: Double?
        get() = if (byWeight) null else amount.toDoubleOrNull()?.takeIf(::positive)

    fun withName(value: String) = copy(name = value)

    fun withMeal(value: Meal) = copy(meal = value)

    /** A new amount. By weight, the macros follow it from their basis. */
    fun withAmount(text: String): FoodEntryEdit {
        val next = copy(amount = text, exactGrams = null)
        if (!byWeight) return next
        val newGrams = next.grams ?: return next
        val base = basisGrams
            // Macros typed while the amount was blank belong to this weight.
            ?: return next.copy(basisGrams = newGrams, basisMacros = macros)
        return next.copy(macros = basisMacros.rescaled(base, newGrams))
    }

    /** Switches the weight unit. The same weight, so nothing rescales. */
    fun withUnit(newUnit: ServingUnit): FoodEntryEdit {
        if (!byWeight || newUnit == unit) return copy(unit = newUnit)
        val g = grams
        return if (g == null) copy(unit = newUnit)
            else copy(
                unit = newUnit, exactGrams = g,
                amount = trimOneDecimal(AmountUnit.of(newUnit, perMilliliter).fromBase(g))
            )
    }

    /** A macro typed by hand. It becomes the basis for any later weight change. */
    fun withMacro(field: Field, text: String): FoodEntryEdit {
        val next = when (field) {
            Field.CALORIES -> macros.copy(calories = text)
            Field.PROTEIN -> macros.copy(proteinG = text)
            Field.FAT -> macros.copy(fatG = text)
            Field.CARBS -> macros.copy(carbsG = text)
            Field.FIBER -> macros.copy(fiberG = text)
            Field.SATURATED_FAT -> macros.copy(saturatedFatG = text)
            Field.SUGAR -> macros.copy(sugarG = text)
            Field.SODIUM -> macros.copy(sodiumMg = text)
        }
        return copy(macros = next, basisMacros = next, basisGrams = grams)
    }

    /**
     * The name to save. A food added by weight or a drink by volume is logged with its amount at
     * the end ("Oats, 40 g", "Cola, 355 ml"), and that tail is the only place a share link to a
     * coach carries it, so when the amount is corrected the tail follows, in the unit the person
     * sees. Only a changed amount rewrites it, and only a tail that states the amount the entry
     * held, in grams or ounces by weight, milliliters or fluid ounces by volume: "Bar, 60 g" eaten
     * as 30 g is the product's size, and a name the person wrote is theirs. Saving untouched gives
     * the same name back.
     */
    private fun titled(original: FoodEntry): String {
        val trimmed = name.trim()
        val amount = grams?.takeIf { byWeight } ?: return trimmed
        val before = (if (perMilliliter) original.amountMl else original.amountGrams) ?: return trimmed
        if (abs(before - amount) < 1e-9) return trimmed
        val tail = (if (perMilliliter) VOLUME_TAIL else WEIGHT_TAIL).find(trimmed) ?: return trimmed
        val (number, written) = tail.destructured
        val ounces = written.lowercase().endsWith("oz")
        val size = AmountUnit.of(if (ounces) ServingUnit.OUNCES else ServingUnit.GRAMS, perMilliliter).toBase(1.0)
        // The tail was written to one decimal, so it may be off by half a tenth of its unit.
        if (abs(number.toDouble() * size - before) > 0.05 * size + 1e-6) return trimmed
        return trimmed.substring(0, tail.range.first) +
            ", ${trimOneDecimal(amountUnit.fromBase(amount))} ${amountUnit.abbreviation}"
    }

    /**
     * The edited entry, keeping the original's id, date and logged time so it
     * stays the same record in the same place. Null when it cannot be saved.
     */
    fun applyTo(original: FoodEntry): FoodEntry? {
        if (name.isBlank()) return null
        val calories = whole(macros.calories) ?: return null
        val common = original.copy(
            name = titled(original),
            meal = meal.name,
            calories = calories,
            proteinG = whole(macros.proteinG) ?: 0,
            fatG = whole(macros.fatG) ?: 0,
            carbsG = whole(macros.carbsG) ?: 0,
            fiberG = whole(macros.fiberG) ?: 0,
            saturatedFatG = NutrientDetailsText.parse(macros.saturatedFatG),
            sugarG = NutrientDetailsText.parse(macros.sugarG),
            sodiumMg = NutrientDetailsText.parse(macros.sodiumMg),
        )
        return if (byWeight) {
            val amount = grams ?: return null
            if (perMilliliter) common.copy(servings = 1.0, amountGrams = null, amountMl = amount)
            else common.copy(servings = 1.0, amountGrams = amount, amountMl = null)
        } else {
            common.copy(servings = servings ?: return null, amountGrams = null, amountMl = null)
        }
    }

    companion object {
        fun from(entry: FoodEntry, unit: ServingUnit): FoodEntryEdit {
            val macros = MacroText(
                entry.calories.toString(), entry.proteinG.toString(), entry.fatG.toString(),
                entry.carbsG.toString(), entry.fiberG.toString(),
                NutrientDetailsText.field(entry.saturatedFatG), NutrientDetailsText.field(entry.sugarG),
                NutrientDetailsText.field(entry.sodiumMg),
            )
            // A weight wins over a volume, as when a backup is read; neither is a servings entry.
            val milliliters = entry.amountMl.takeIf { entry.amountGrams == null }
            val grams = entry.amountGrams ?: milliliters
            val perMilliliter = milliliters != null
            return FoodEntryEdit(
                name = entry.name,
                meal = entry.mealOrDefault,
                byWeight = grams != null,
                amount = if (grams != null) trimOneDecimal(AmountUnit.of(unit, perMilliliter).fromBase(grams))
                    else trimOneDecimal(entry.servings, places = 2),
                unit = unit,
                macros = macros,
                basisGrams = grams,
                basisMacros = macros,
                exactGrams = grams,
                perMilliliter = perMilliliter,
            )
        }

        /** Scales a macro from one weight to another, rounding once. Blank stays blank. */
        internal fun rescale(text: String, fromGrams: Double, toGrams: Double): String {
            if (text.isBlank()) return text
            val value = text.toDoubleOrNull() ?: return text
            if (!positive(fromGrams) || !positive(toGrams)) return text
            return (value * toGrams / fromGrams).roundToInt().toString()
        }

        /**
         * Saturated fat, sugar or sodium scaled from one weight to another:
         * grams to one decimal, milligrams whole, rounding once from the basis.
         * Blank stays blank.
         */
        internal fun rescaleDetail(text: String, fromGrams: Double, toGrams: Double, milligrams: Boolean): String {
            if (text.isBlank()) return text
            val value = text.toDoubleOrNull() ?: return text
            if (!positive(fromGrams) || !positive(toGrams)) return text
            val scaled = value * toGrams / fromGrams
            return NutrientDetailsText.field(
                if (milligrams) ShareNutrients.roundMilligrams(scaled) else ShareNutrients.roundGrams(scaled)
            )
        }

        private fun whole(text: String): Int? =
            text.trim().toDoubleOrNull()?.takeIf { it.isFinite() && it >= 0.0 }?.roundToInt()

        private fun positive(value: Double) = value.isFinite() && value > 0.0

        /** The volume a drink's name ends with: ", 355 ml" or ", 12 fl oz". */
        private val VOLUME_TAIL = Regex(""",\s*(\d+(?:\.\d+)?)\s*(ml|fl oz)\s*$""", RegexOption.IGNORE_CASE)

        /** The weight a food's name ends with: ", 40 g" or ", 1.4 oz". Not ", 12 fl oz". */
        private val WEIGHT_TAIL = Regex(""",\s*(\d+(?:\.\d+)?)\s*(g|oz)\s*$""", RegexOption.IGNORE_CASE)

        private fun trimOneDecimal(value: Double, places: Int = 1): String {
            val factor = if (places == 2) 100.0 else 10.0
            val rounded = (value * factor).roundToInt() / factor
            return if (rounded == rounded.roundToInt().toDouble()) rounded.roundToInt().toString()
            else rounded.toString()
        }
    }
}
