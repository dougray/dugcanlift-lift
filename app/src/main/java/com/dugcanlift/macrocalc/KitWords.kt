package com.dugcanlift.macrocalc

import com.dugcanlift.kit.CookModeWords
import com.dugcanlift.kit.DeloadWords
import com.dugcanlift.kit.DoughFermentation
import com.dugcanlift.kit.DoughWords
import com.dugcanlift.kit.DoughYeastType
import com.dugcanlift.kit.FillWeekWords
import com.dugcanlift.kit.PersonalBestsWords
import com.dugcanlift.kit.PlanDayTotalsWords
import com.dugcanlift.kit.RecipeTextWords
import com.dugcanlift.kit.ShoppingAisle
import com.dugcanlift.kit.ShoppingTextWords
import com.dugcanlift.kit.TapeSite
import com.dugcanlift.kit.WarmupWords

/**
 * The kit's words from this app's string table. `liftcore` is pure JVM and writes English unless
 * told otherwise, so everything it puts on screen is handed its words from here; the enum names it
 * only holds ([ShoppingAisle], [TapeSite]) are mapped here too. Each is read when used, so a change
 * of the app's language is picked up. The English entries are the kit's own, character for
 * character (`KitWordsTest`).
 *
 * A saved dough's ingredient lines stay English: the kit's parser reads them back.
 */
object KitWords {

    val cookMode: CookModeWords
        get() = CookModeWords(step = { number, count -> L10n.s(R.string.kit_cook_step, number, count) })

    val recipeText: RecipeTextWords
        get() = RecipeTextWords(
            oneServing = L10n.s(R.string.kit_recipe_one_serving),
            servings = { L10n.s(R.string.kit_recipe_servings, it) },
            ingredients = L10n.s(R.string.kit_recipe_ingredients),
            steps = L10n.s(R.string.kit_recipe_steps),
            perServing = { calories, protein, carbs, fat ->
                L10n.s(R.string.kit_recipe_per_serving, calories, protein, carbs, fat)
            }
        )

    val shoppingText: ShoppingTextWords
        get() = ShoppingTextWords(
            title = L10n.s(R.string.kit_shopping_title),
            note = { L10n.s(R.string.kit_shopping_note, it) }
        )

    val planDayTotals: PlanDayTotalsWords
        get() = PlanDayTotalsWords(
            of = { total, goal -> L10n.s(R.string.kit_day_of, total, goal) },
            fromMeals = { covered, meals -> L10n.s(R.string.kit_day_from_meals, covered, meals) },
            macros = { protein, carbs, fat -> L10n.s(R.string.kit_day_macros, protein, carbs, fat) }
        )

    val fillWeek: FillWeekWords
        get() = FillWeekWords(
            suggested = { meals, days ->
                L10n.s(
                    R.string.kit_fill_suggested,
                    L10n.p(R.plurals.kit_fill_meals, meals, meals),
                    L10n.p(R.plurals.kit_fill_days, days, days)
                )
            },
            allPlanned = L10n.s(R.string.kit_fill_all_planned),
            nothing = L10n.s(R.string.kit_fill_nothing),
            leftNoRecipe = { L10n.p(R.plurals.kit_fill_no_recipe, it, it) },
            leftGoalReached = { L10n.p(R.plurals.kit_fill_goal_reached, it, it) },
            withoutMacros = { L10n.p(R.plurals.kit_fill_no_macros, it, it) },
            daysSkipped = { L10n.p(R.plurals.kit_fill_days_skipped, it, it) }
        )

    val dough: DoughWords
        get() = DoughWords(
            styleName = { style ->
                when (style.id) {
                    "neapolitan" -> L10n.s(R.string.kit_dough_style_neapolitan)
                    "newYork" -> L10n.s(R.string.kit_dough_style_new_york)
                    "thinCrispy" -> L10n.s(R.string.kit_dough_style_thin_crispy)
                    "pan" -> L10n.s(R.string.kit_dough_style_pan)
                    "loaf" -> L10n.s(R.string.kit_dough_style_loaf)
                    else -> style.name
                }
            },
            yeastName = {
                L10n.s(
                    when (it) {
                        DoughYeastType.INSTANT -> R.string.kit_dough_yeast_instant
                        DoughYeastType.ACTIVE_DRY -> R.string.kit_dough_yeast_active
                        DoughYeastType.FRESH -> R.string.kit_dough_yeast_fresh
                    }
                )
            },
            fermentationName = {
                L10n.s(
                    when (it) {
                        DoughFermentation.SAME_DAY -> R.string.kit_dough_ferment_same
                        DoughFermentation.OVERNIGHT -> R.string.kit_dough_ferment_overnight
                        DoughFermentation.COLD_MULTI -> R.string.kit_dough_ferment_cold
                    }
                )
            },
            fermentationLine = {
                L10n.s(
                    when (it) {
                        DoughFermentation.SAME_DAY -> R.string.kit_dough_line_same
                        DoughFermentation.OVERNIGHT -> R.string.kit_dough_line_overnight
                        DoughFermentation.COLD_MULTI -> R.string.kit_dough_line_cold
                    }
                )
            },
            fermentationStep = {
                L10n.s(
                    when (it) {
                        DoughFermentation.SAME_DAY -> R.string.kit_dough_step_same
                        DoughFermentation.OVERNIGHT -> R.string.kit_dough_step_overnight
                        DoughFermentation.COLD_MULTI -> R.string.kit_dough_step_cold
                    }
                )
            },
            flour = L10n.s(R.string.kit_dough_flour),
            water = L10n.s(R.string.kit_dough_water),
            salt = L10n.s(R.string.kit_dough_salt),
            oliveOil = L10n.s(R.string.kit_dough_olive_oil),
            sugar = L10n.s(R.string.kit_dough_sugar),
            pieces = { L10n.p(R.plurals.kit_dough_pieces, it, it) },
            summary = { pieces, each, total -> L10n.s(R.string.kit_dough_summary, pieces, each, total) },
            recipeTitle = { style, pieces, piece -> L10n.s(R.string.kit_dough_title, style, pieces, piece) },
            mix = L10n.s(R.string.kit_dough_mix),
            knead = L10n.s(R.string.kit_dough_knead),
            divide = { L10n.s(R.string.kit_dough_divide, it) },
            shapeOne = L10n.s(R.string.kit_dough_shape_one),
            bake = L10n.s(R.string.kit_dough_bake)
        )

    fun aisle(aisle: ShoppingAisle): String = L10n.s(
        when (aisle) {
            ShoppingAisle.PRODUCE -> R.string.kit_aisle_produce
            ShoppingAisle.MEAT -> R.string.kit_aisle_meat
            ShoppingAisle.DAIRY -> R.string.kit_aisle_dairy
            ShoppingAisle.BAKERY -> R.string.kit_aisle_bakery
            ShoppingAisle.FROZEN -> R.string.kit_aisle_frozen
            ShoppingAisle.CANNED -> R.string.kit_aisle_canned
            ShoppingAisle.PANTRY -> R.string.kit_aisle_pantry
            ShoppingAisle.SPICES -> R.string.kit_aisle_spices
            ShoppingAisle.DRINKS -> R.string.kit_aisle_drinks
            ShoppingAisle.OTHER -> R.string.kit_aisle_other
        }
    )

    fun tapeSite(site: TapeSite): String = L10n.s(
        when (site) {
            TapeSite.NECK -> R.string.kit_tape_neck
            TapeSite.SHOULDERS -> R.string.kit_tape_shoulders
            TapeSite.CHEST -> R.string.kit_tape_chest
            TapeSite.WAIST -> R.string.kit_tape_waist
            TapeSite.HIPS -> R.string.kit_tape_hips
            TapeSite.LEFT_ARM -> R.string.kit_tape_left_arm
            TapeSite.RIGHT_ARM -> R.string.kit_tape_right_arm
            TapeSite.LEFT_FOREARM -> R.string.kit_tape_left_forearm
            TapeSite.RIGHT_FOREARM -> R.string.kit_tape_right_forearm
            TapeSite.LEFT_THIGH -> R.string.kit_tape_left_thigh
            TapeSite.RIGHT_THIGH -> R.string.kit_tape_right_thigh
            TapeSite.LEFT_CALF -> R.string.kit_tape_left_calf
            TapeSite.RIGHT_CALF -> R.string.kit_tape_right_calf
        }
    )

    val deload: DeloadWords
        get() = DeloadWords(
            twoNames = { a, b -> L10n.s(R.string.kit_deload_two_names, a, b) },
            threeNames = { a, b, c -> L10n.s(R.string.kit_deload_three_names, a, b, c) },
            moreNames = { a, b, more -> L10n.s(R.string.kit_deload_more_names, a, b, more) },
            stalled = { names, sessions -> L10n.s(R.string.kit_deload_stalled, names, sessions) },
            explainer = L10n.s(R.string.kit_deload_explainer),
            sets = { L10n.p(R.plurals.kit_deload_sets, it, it) },
            line = { weight, sets, reps, from -> L10n.s(R.string.kit_deload_line, weight, sets, reps, from) }
        )

    val personalBests: PersonalBestsWords
        get() = PersonalBestsWords(
            heaviest = { now, was -> L10n.s(R.string.kit_best_heaviest, now, was) },
            mostReps = { now, was -> L10n.s(R.string.kit_best_reps, now, was) },
            mostRepsAt = { weight, now, was -> L10n.s(R.string.kit_best_reps_at, weight, now, was) },
            mostVolume = { now, was -> L10n.s(R.string.kit_best_volume, now, was) }
        )

    val warmup: WarmupWords
        get() = WarmupWords(line = { working, list -> L10n.s(R.string.kit_warmup_line, working, list) })
}
