package com.dugcanlift.macrocalc.data

import com.dugcanlift.kit.FillWeek
import com.dugcanlift.kit.PlanDayTotals
import com.dugcanlift.macrocalc.KitWords
import com.dugcanlift.macrocalc.MacroResult
import java.util.UUID
import com.dugcanlift.macrocalc.R
import com.dugcanlift.macrocalc.L10n

/**
 * Fill my week (LIFT superproject spec `2026-12-02-cook-fill-week-drag-collections-duplicate-design.md`,
 * "19"): what LIFT hands the kit's [FillWeek], and the words around it. The search, its summary and
 * every pick are the kit's, checked against dugcanlift-kit's `fill-week-cases.json`; never a local
 * copy. This file only says which figures LIFT hands it -- the ones day totals read ([PlanTotals]):
 * a planned meal's own scaled snapshot, a recipe's per-serving macros, and the goal Home reads.
 *
 * It ranks recipes and books nothing: the review ([FillWeekReview]) is the gate, and nothing here
 * says "best" or grades a day.
 */
object FillWeekInput {

    val TITLE: String get() = L10n.s(R.string.fill_title)
    val INTRO: String get() = L10n.s(R.string.fill_intro)
    val NOTHING_PLANNED: String get() = L10n.s(R.string.fill_nothing_planned)
    val MEALS_TO_FILL: String get() = L10n.s(R.string.fill_meals_to_fill)
    val RECIPES: String get() = L10n.s(R.string.cook_recipes)
    val RULES: String get() = L10n.s(R.string.fill_rules)
    val MEAL_TAG_RULE: String get() = L10n.s(R.string.fill_meal_tag_rule)
    val SUGGEST: String get() = L10n.s(R.string.fill_suggest)
    val NEEDS_GOAL: String get() = L10n.s(R.string.fill_needs_goal)
    val NO_MACROS: String get() = L10n.s(R.string.fill_no_macros)
    val CHANGE: String get() = L10n.s(R.string.common_change)
    val REMOVE: String get() = L10n.s(R.string.common_remove)
    val BACK: String get() = L10n.s(R.string.common_back)
    val CANCEL: String get() = L10n.s(R.string.common_cancel)
    /** The chip that narrows nothing: the recipe list's own word. */
    val ALL: String get() = L10n.s(R.string.cook_tag_all)

    /** Breakfast, lunch and dinner on, snack off, until the person chooses. */
    val DEFAULT_SLOTS = listOf(Meal.BREAKFAST, Meal.LUNCH, Meal.DINNER)

    /** The review's servings menu (Coach iPhone's `servingOptions`); the search itself tries 0.5-2. */
    val SERVING_OPTIONS = listOf(0.5, 1.0, 1.5, 2.0, 3.0, 4.0)

    fun addLabel(count: Int) = L10n.p(R.plurals.fill_add, count, count)
    fun alreadyPlanned(recipeName: String) = L10n.s(R.string.fill_already_planned, recipeName)
    fun servingsLabel(recipeName: String) = L10n.s(R.string.fill_servings_of, recipeName)
    fun changeLabel(dayLabel: String, meal: Meal) = L10n.s(R.string.fill_change, dayLabel, meal.label.lowercase(L10n.locale()))
    fun removeLabel(recipeName: String) = L10n.s(R.string.fill_remove, recipeName)

    /** Every fixed string Fill shows, for the test that no word of it grades. */
    fun allWords(): List<String> = listOf(
        TITLE, INTRO, NOTHING_PLANNED, MEALS_TO_FILL, RECIPES, RULES, MEAL_TAG_RULE, SUGGEST,
        NEEDS_GOAL, NO_MACROS, CHANGE, REMOVE, BACK, CANCEL, ALL,
        addLabel(1), addLabel(18), alreadyPlanned("x"), servingsLabel("x"), changeLabel("Tuesday", Meal.DINNER),
        removeLabel("x")
    )

    /** The slot word the kit reads for a meal: "breakfast", "lunch", "dinner", "snack". */
    fun slotWord(meal: Meal): String = meal.name.lowercase()

    /** The meal for a slot word, or null for a word that is not one. */
    fun meal(word: String): Meal? = Meal.entries.firstOrNull { slotWord(it) == word }

    /** Suggest waits for one meal to fill. */
    fun canSuggest(slots: Set<Meal>): Boolean = slots.isNotEmpty()

    /**
     * The line under a disabled Fill my week, or null when it can run: no goal (or one whose
     * calories are not above 0), then no recipe with macros (none, or only the all-zero shape).
     */
    fun unavailable(goal: MacroResult?, recipes: List<Recipe>): String? = when {
        goal == null || goal.calories <= 0 -> NEEDS_GOAL
        recipes.none { PlanDayTotals.hasNutrition(perServing(it)) } -> NO_MACROS
        else -> null
    }

    private fun perServing(recipe: Recipe): PlanDayTotals.Figures? =
        recipe.nutritionPerServing?.let { PlanDayTotals.Figures(it) }

    /**
     * The kit's request: the shown [days] from [today], the chosen [slots], the goal day totals
     * read against, the selected [chip] (null for All), every recipe with its per-serving macros and
     * tags, and the planned meals of those days at their own scaled snapshots.
     */
    fun request(
        today: String,
        days: List<String>,
        slots: Set<Meal>,
        goal: MacroResult?,
        chip: String?,
        recipes: List<Recipe>,
        plan: List<PlannedMeal>
    ): FillWeek.Request {
        val shown = days.toSet()
        return FillWeek.Request(
            today = today,
            days = days,
            slots = Meal.entries.filter { it in slots }.map(::slotWord),
            goal = PlanTotals.goal(goal),
            chip = chip,
            recipes = recipes.map { FillWeek.Recipe(it.id, it.name, perServing(it), it.tags) },
            planned = plan.filter { it.date in shown }.map {
                FillWeek.Planned(it.date, slotWord(it.mealOrDefault), it.recipeId, PlanTotals.figures(it))
            }
        )
    }
}

/**
 * One suggestion in the review: a day, a meal, a recipe and how much. [key] is the row's own, so an
 * edit reaches the right one. [amountGrams] is set only when Change picked a recipe by weight; the
 * row then shows grams and no servings menu.
 */
data class FillSuggestion(
    val key: String,
    val day: String,
    val meal: Meal,
    val recipeId: String,
    val servings: Double,
    val amountGrams: Double? = null
)

/**
 * The review: what the search picked, edited by the person, before anything is booked. A value, so
 * Suggest, every edit, Back and Cancel write nothing; only "Add N meals to the plan" books, through
 * [RecipeRepository.planAll] with [meals].
 */
data class FillWeekReview(
    /** The kit's summary of the search, as it ran: edits after it do not change it. */
    val summary: List<String>,
    /** The days the search picked for, in order. */
    val days: List<String>,
    val suggestions: List<FillSuggestion>
) {
    fun withServings(key: String, servings: Double) =
        copy(suggestions = suggestions.map { if (it.key == key) it.copy(servings = servings, amountGrams = null) else it })

    fun without(key: String) = copy(suggestions = suggestions.filterNot { it.key == key })

    /** Change: the plan's own picker for that day and meal; what it returns is what is booked. */
    fun changed(key: String, recipe: Recipe, servings: Double, amountGrams: Double?) =
        copy(suggestions = suggestions.map {
            if (it.key == key) it.copy(recipeId = recipe.id, servings = servings, amountGrams = amountGrams) else it
        })

    /**
     * The suggestions as the meals they would book: [PlannedMeal.of], the plan's own, so the review
     * reads the figures the booked meals will have. A suggestion whose recipe has gone is dropped.
     */
    fun meals(recipes: List<Recipe>): List<PlannedMeal> {
        val byId = recipes.associateBy { it.id }
        return suggestions.mapNotNull { s ->
            byId[s.recipeId]?.let { PlannedMeal.of(it, s.day, s.meal, s.servings, s.amountGrams) }
        }
    }

    /** The day's lines as they would read: day totals over its planned meals plus the suggestions. */
    fun lines(plan: List<PlannedMeal>, day: String, goal: MacroResult?, recipes: List<Recipe>): List<String> =
        PlanTotals.lines(plan + meals(recipes).filter { it.date == day }, day, goal)

    companion object {
        fun of(result: FillWeek.Result, recipes: List<Recipe>): FillWeekReview {
            val known = recipes.map { it.id }.toSet()
            return FillWeekReview(
                summary = FillWeek.summary(result, KitWords.fillWeek),
                days = result.picks.map { it.day }.distinct(),
                suggestions = result.picks.filter { it.recipeId in known }.mapNotNull { pick ->
                    FillWeekInput.meal(pick.slot)?.let { meal ->
                        FillSuggestion(UUID.randomUUID().toString(), pick.day, meal, pick.recipeId, pick.servings)
                    }
                }
            )
        }
    }
}
