package com.dugcanlift.macrocalc.data

import com.dugcanlift.kit.NutrientDetails
import kotlin.math.roundToInt

/** These figures for [amount] grams (or milliliters), rounded once, after scaling. */
fun Per100.nutriments(amount: Double): Nutriments {
    val factor = amount / 100.0
    return Nutriments(
        calories = (calories * factor).roundToInt(),
        proteinG = (proteinG * factor).roundToInt(),
        fatG = (fatG * factor).roundToInt(),
        carbsG = (carbsG * factor).roundToInt(),
        fiberG = ((fiberG ?: 0.0) * factor).roundToInt(),
        details = NutrientDetailsText.scaled(NutrientDetails(saturatedFatG, sugarG, sodiumMg), factor)
    )
}

/** What an amount is typed in: weight for food, volume for a drink listed per 100 ml. */
data class AmountUnit(val abbreviation: String, private val base: Double) {
    /** Grams, or milliliters for a drink. */
    fun toBase(typed: Double): Double = typed * base
    fun fromBase(amount: Double): Double = amount / base

    companion object {
        private const val ML_PER_FLUID_OUNCE = 29.5735295625

        fun of(serving: ServingUnit, perMilliliter: Boolean): AmountUnit = when {
            !perMilliliter -> AmountUnit(serving.abbreviation, serving.toGrams(1.0))
            serving == ServingUnit.OUNCES -> AmountUnit("fl oz", ML_PER_FLUID_OUNCE)
            else -> AmountUnit("ml", 1.0)
        }
    }
}

/**
 * A logged food from a barcode or a name. A drink has no weight to record, so [FoodEntry.amountGrams]
 * stays null: its volume is [FoodEntry.amountMl] (milliliters, whatever the person sees) and the
 * macros are the totals for that volume, with servings 1.
 */
fun barcodeFoodEntry(
    date: String, displayName: String, amount: Double, perMilliliter: Boolean,
    nutrition: Nutriments, amountLabel: String
): FoodEntry = FoodEntry(
    name = "$displayName, $amountLabel",
    servings = 1.0,
    amountGrams = amount.takeUnless { perMilliliter },
    amountMl = amount.takeIf { perMilliliter },
    calories = nutrition.calories,
    proteinG = nutrition.proteinG,
    fatG = nutrition.fatG,
    carbsG = nutrition.carbsG,
    fiberG = nutrition.fiberG,
    date = date,
    saturatedFatG = nutrition.details.saturatedFatG,
    sugarG = nutrition.details.sugarG,
    sodiumMg = nutrition.details.sodiumMg
)

/**
 * The per-100 g form against a barcode: for a code LIFT does not know ([logs], so it is logged and
 * remembered) or for changing what is remembered (not logged). Blank is "not known", never zero,
 * and the four macros are required, as the backup format requires them.
 */
data class BarcodeFoodDraft(
    val barcode: Barcode,
    val name: String = "",
    val calories: String = "",
    val protein: String = "",
    val fat: String = "",
    val carbs: String = "",
    val fiber: String = "",
    val saturatedFat: String = "",
    val sugar: String = "",
    val sodium: String = "",
    val amount: String = "",
    val logs: Boolean = true,
    /** The serving of the food being corrected, kept with it. Not typed in this form. */
    val servingGrams: Double? = null
) {
    fun per100(): Per100? {
        if (name.isBlank()) return null
        return Per100(
            calories = NutrientDetailsText.parse(calories) ?: return null,
            proteinG = NutrientDetailsText.parse(protein) ?: return null,
            carbsG = NutrientDetailsText.parse(carbs) ?: return null,
            fatG = NutrientDetailsText.parse(fat) ?: return null,
            fiberG = NutrientDetailsText.parse(fiber),
            saturatedFatG = NutrientDetailsText.parse(saturatedFat),
            sugarG = NutrientDetailsText.parse(sugar),
            sodiumMg = NutrientDetailsText.parse(sodium)
        )
    }

    fun amountGrams(unit: ServingUnit): Double? =
        amount.trim().toDoubleOrNull()?.let(unit::toGrams)?.takeIf { it.isFinite() && it > 0.0 }

    fun canSave(unit: ServingUnit): Boolean = per100() != null && (!logs || amountGrams(unit) != null)

    companion object {
        fun unknown(barcode: Barcode, unit: ServingUnit): BarcodeFoodDraft {
            val hundred = (unit.fromGrams(100.0) * 10.0).roundToInt() / 10.0
            return BarcodeFoodDraft(barcode, amount = NutrientDetailsText.field(hundred))
        }

        fun editing(barcode: Barcode, name: String, per100: Per100, servingGrams: Double? = null) = BarcodeFoodDraft(
            barcode = barcode,
            name = name,
            calories = NutrientDetailsText.field(per100.calories),
            protein = NutrientDetailsText.field(per100.proteinG),
            fat = NutrientDetailsText.field(per100.fatG),
            carbs = NutrientDetailsText.field(per100.carbsG),
            fiber = NutrientDetailsText.field(per100.fiberG),
            saturatedFat = NutrientDetailsText.field(per100.saturatedFatG),
            sugar = NutrientDetailsText.field(per100.sugarG),
            sodium = NutrientDetailsText.field(per100.sodiumMg),
            logs = false,
            servingGrams = servingGrams
        )
    }
}
