package com.dugcanlift.macrocalc.data

import com.dugcanlift.kit.PlanDayTotals
import com.dugcanlift.macrocalc.KitWords
import com.dugcanlift.macrocalc.MacroResult

/**
 * A planned day's calories, protein, carbs and fat in Cook -> Plan: the two lines under each day's
 * heading, or none. LIFT superproject spec `2026-11-30-plan-day-totals-design.md`.
 *
 * The words and the maths are the kit's [PlanDayTotals] (liftcore 1.13.0), checked against
 * dugcanlift-kit's `plan-day-totals-cases.json`. This file only says which figures LIFT hands it:
 * each meal's own snapshot scaled by its servings or grams ([PlannedMeal.scaledNutrition], the
 * figure the plan row shows), and the goal Home and the food log read ([GoalStore]). No view in
 * it, so `PlanTotalsTest` can check what reaches the kit.
 */
object PlanTotals {

    /** One planned meal's unrounded figures, or null when its recipe never had macros. */
    fun figures(planned: PlannedMeal): PlanDayTotals.Figures? =
        planned.scaledNutrition?.let { PlanDayTotals.Figures(it) }

    /**
     * Every meal planned for [day], in the plan's order, as the totals read them: a meal without
     * nutrition stays in the list as null, so it is counted in "from N of M meals" and never as zero.
     */
    fun meals(plan: List<PlannedMeal>, day: String): List<PlanDayTotals.Figures?> =
        plan.filter { it.date == day }.map(::figures)

    /**
     * The saved goal, or null when there is none. [GoalStore.get] is already null until a goal is
     * saved (`goal_set`), so no placeholder ever reaches a day; a goal of 0 kcal is no goal too,
     * which the kit decides.
     */
    fun goal(saved: MacroResult?): PlanDayTotals.Figures? = saved?.let {
        PlanDayTotals.Figures(
            calories = it.calories.toDouble(),
            proteinG = it.proteinG.toDouble(),
            carbsG = it.carbsG.toDouble(),
            fatG = it.fatG.toDouble()
        )
    }

    /** Zero or two lines for [day]. */
    fun lines(plan: List<PlannedMeal>, day: String, saved: MacroResult?): List<String> =
        PlanDayTotals.lines(meals(plan, day), goal(saved), KitWords.planDayTotals)
}
