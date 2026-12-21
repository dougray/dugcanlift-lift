package com.dugcanlift.macrocalc.data

import com.dugcanlift.kit.DoughFermentation
import com.dugcanlift.kit.DoughFormula
import com.dugcanlift.kit.DoughInput
import com.dugcanlift.kit.DoughPercents
import com.dugcanlift.kit.DoughStyle
import com.dugcanlift.kit.DoughStyles
import com.dugcanlift.kit.DoughYeastType
import com.dugcanlift.macrocalc.KitWords
import java.math.BigDecimal
import java.math.RoundingMode
import androidx.annotation.StringRes
import com.dugcanlift.macrocalc.R
import com.dugcanlift.macrocalc.L10n

/*
 * Cook -> Dough. The maths, the seed table and every string are the kit's (`DoughFormula`,
 * `DoughStyles`, pinned by dugcanlift-kit's `data/dough-cases.json`); this file holds only what an
 * app decides around them, as values with no view in them so the rules can be tested:
 *
 * - [DoughState], how the inputs change. The rules are the two web builds', which every build
 *   follows (LIFT superproject plan `2026-11-29-dough-and-shopping-list.md`, Phase A).
 * - [DoughSave], Save as recipe.
 */

/**
 * The calculator's inputs. In memory only, starting from Neapolitan's defaults; nothing is kept
 * until Save as recipe makes an ordinary recipe.
 *
 * [pieceGrams] is always grams: the person's unit changes only what is shown and typed.
 * [percents] null means the style's own, with the yeast converted for the type and fermentation;
 * once any field is edited it holds all five.
 */
data class DoughState(
    val styleId: String,
    val pieces: Int,
    val pieceGrams: Double,
    /** The pizza diameter whose suggestion the piece weight is, or null once a weight is typed. */
    val diameter: Int?,
    val yeastType: DoughYeastType,
    val fermentation: DoughFermentation,
    val percents: DoughPercents?
) {
    val style: DoughStyle get() = DoughStyles.style(styleId) ?: DoughStyles.all.first()

    val input: DoughInput
        get() = DoughInput(style, pieces, pieceGrams, yeastType, fermentation, percents)

    /** What the five percentage fields show: the edits, or the style's figures converted. */
    val shownPercents: DoughPercents get() = input.effectivePercents

    val edited: Boolean get() = percents != null

    /**
     * A new style resets pieces, piece weight, diameter and percentages to that style's defaults,
     * and keeps the yeast type and fermentation.
     */
    fun withStyle(id: String): DoughState {
        val next = DoughStyles.style(id) ?: return this
        return copy(
            styleId = next.id,
            pieces = next.defaultPieces,
            pieceGrams = next.defaultPieceGrams,
            diameter = next.defaultDiameter,
            percents = null
        )
    }

    /**
     * A new yeast type or fermentation keeps any edited water, salt, oil and sugar, and puts the
     * yeast back to the style's figure converted for the new choice. An edited yeast figure does
     * not carry across, and an unedited dough already follows the style.
     */
    fun withYeast(type: DoughYeastType, fermentation: DoughFermentation): DoughState {
        val moved = copy(yeastType = type, fermentation = fermentation)
        val edits = percents ?: return moved
        val converted = moved.copy(percents = null).input.effectivePercents.yeast
        return moved.copy(percents = edits.copy(yeast = converted))
    }

    /** Picking a diameter sets the piece weight to its suggestion. A style with none ignores it. */
    fun withDiameter(inches: Int): DoughState {
        val suggested = DoughStyles.suggestedPieceGrams(style, inches) ?: return this
        return copy(diameter = inches, pieceGrams = suggested)
    }

    /** Pieces from 1 to 24; anything else leaves the last good figure. */
    fun withPieces(text: String): DoughState {
        val n = text.trim().toIntOrNull() ?: return this
        return if (n in MIN_PIECES..MAX_PIECES) copy(pieces = n) else this
    }

    /**
     * A piece weight typed in the person's unit. A weight typed by hand is no longer the
     * diameter's suggestion, so the diameter clears. Blank, junk, zero or negative leaves the
     * last good figure.
     */
    fun withPieceWeight(text: String, unit: RecipeWeightUnit): DoughState {
        val grams = unit.typedGrams(text) ?: return this
        return copy(pieceGrams = grams, diameter = null)
    }

    /** One percentage field as typed. Blank, junk or negative reads as 0; the others stay. */
    fun withPercent(field: DoughPercentField, text: String): DoughState {
        val value = percentFromField(text)
        val base = shownPercents
        return copy(
            percents = when (field) {
                DoughPercentField.WATER -> base.copy(hydration = value)
                DoughPercentField.SALT -> base.copy(salt = value)
                DoughPercentField.YEAST -> base.copy(yeast = value)
                DoughPercentField.OIL -> base.copy(oil = value)
                DoughPercentField.SUGAR -> base.copy(sugar = value)
            }
        )
    }

    /** "Use the style's percentages" clears every edit. */
    fun withStylePercents(): DoughState = copy(percents = null)

    companion object {
        const val MIN_PIECES = 1
        const val MAX_PIECES = 24

        /** Neapolitan's defaults, instant yeast, same day. */
        fun initial(): DoughState {
            val style = DoughStyles.all.first()
            return DoughState(
                styleId = style.id,
                pieces = style.defaultPieces,
                pieceGrams = style.defaultPieceGrams,
                diameter = style.defaultDiameter,
                yeastType = DoughYeastType.INSTANT,
                fermentation = DoughFermentation.SAME_DAY,
                percents = null
            )
        }

        /**
         * A percentage field as typed. Blank reads as 0 -- an oil row cleared to nothing means no
         * oil -- and so does anything that is not a number above zero, so a field can never put
         * NaN or a negative weight in the table.
         */
        fun percentFromField(text: String): Double {
            val v = text.trim().toDoubleOrNull() ?: return 0.0
            return if (v.isFinite() && v > 0) v else 0.0
        }

        /** A percentage as its field shows it: up to five decimals, trailing zeros dropped. */
        fun percentFieldText(value: Double): String {
            if (!value.isFinite()) return "0"
            val rounded = BigDecimal.valueOf(value).setScale(5, RoundingMode.HALF_UP)
            if (rounded.signum() == 0) return "0"
            return rounded.stripTrailingZeros().toPlainString()
        }
    }
}

/** The five editable percentages, in the order the fields show them, with their labels. */
enum class DoughPercentField(@StringRes private val labelRes: Int) {
    WATER(R.string.dough_water_pct),
    SALT(R.string.dough_salt_pct),
    YEAST(R.string.dough_yeast_pct),
    OIL(R.string.dough_oil_pct),
    SUGAR(R.string.dough_sugar_pct);

    val label: String get() = L10n.s(labelRes)

    fun of(p: DoughPercents): Double = when (this) {
        WATER -> p.hydration
        SALT -> p.salt
        YEAST -> p.yeast
        OIL -> p.oil
        SUGAR -> p.sugar
    }
}

/**
 * Save as recipe: an ordinary recipe, made the way the editor's Save makes one, so the plan, the
 * shopping list and costing treat it like any other.
 *
 * - the title from `recipeTitle`, in the person's unit ("Neapolitan dough, 6 × 425 g")
 * - servings = pieces
 * - one ingredient per `recipeLines` entry -- always grams, no grouping, no locale ("1545 g bread
 *   flour") -- through [ingredientsFromLines], the editor's own path, so each line is parsed
 *   exactly as a typed one is and reads back the table's grams
 * - steps from `steps`
 * - title and steps in the app's language ([KitWords.dough]); the ingredient lines stay English,
 *   because the parser reads them back
 * - `totalWeightGrams` = `T`
 * - nutrition left unknown. No flour is assumed: macros come only if the person costs it later.
 */
object DoughSave {

    fun recipe(input: DoughInput, unit: RecipeWeightUnit): Recipe = Recipe(
        name = DoughFormula.recipeTitle(input, unit.doughUnit, KitWords.dough),
        servings = input.pieces.toDouble(),
        totalWeightGrams = input.totalGrams,
        ingredients = ingredientsFromLines(DoughFormula.recipeLines(input)),
        steps = DoughFormula.steps(input, KitWords.dough),
        nutritionPerServing = null
    )

    /** Saves it through [RecipeRepository.addRecipe], as the editor's Save does, and returns it. */
    suspend fun save(repo: RecipeRepository, input: DoughInput, unit: RecipeWeightUnit): Recipe {
        val recipe = recipe(input, unit)
        repo.addRecipe(recipe)
        return recipe
    }
}
