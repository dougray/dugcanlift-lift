package com.dugcanlift.macrocalc.data

import com.dugcanlift.kit.CopyName
import com.dugcanlift.kit.RecipeTags
import com.dugcanlift.macrocalc.R
import com.dugcanlift.macrocalc.L10n

/*
 * Cook week tools: Duplicate, Move and Add all to the list. LIFT superproject spec
 * `2026-12-02-cook-fill-week-drag-collections-duplicate-design.md`, sections 20, 30 and 31; Fill my
 * week (19) is FillWeekInput.kt. The rules, with no view in them, so tests can reach them. The
 * words are the spec's, shared by every Cook build: change them in all six or in none.
 */

/** Duplicate a recipe or a routine (spec "31"). */
object Duplicate {

    /** The copy's name: the kit's [CopyName] over every recipe's name. */
    fun recipeName(original: Recipe, all: List<Recipe>): String = CopyName.next(original.name, all.map { it.name })

    /** The copy's name: the kit's [CopyName] over every routine's name, in every folder. */
    fun routineName(original: Routine, all: List<Routine>): String = CopyName.next(original.name, all.map { it.name })

    val LABEL: String get() = L10n.s(R.string.dup_label)

    /** "Duplicate Turkey chili": so a screen reader does not hear a row of identical "Duplicate"s. */
    fun accessibleName(name: String) = L10n.s(R.string.dup_named, name)

    /** The routine sheet. LIFT cannot rename a routine later, so Duplicate asks for the name first. */
    val ROUTINE_TITLE: String get() = L10n.s(R.string.dup_routine_title)
    val NAME: String get() = L10n.s(R.string.gyms_name)
    val CANCEL: String get() = L10n.s(R.string.common_cancel)

    /** Duplicate waits for a name. */
    fun canDuplicate(name: String): Boolean = name.isNotBlank()

    /**
     * The sentence under the name, only for a routine in a named folder: the copy keeps its folder,
     * and a named folder is a rotation ([RoutineRotation]).
     */
    fun rotationLine(routine: Routine): String? =
        routine.folder.trim().takeIf { it.isNotEmpty() }
            ?.let { L10n.s(R.string.dup_rotation_line, it) }
}

/** Move a planned meal to another day or meal of the shown week (spec "20"). */
object PlanMove {

    val LABEL: String get() = L10n.s(R.string.routine_move)
    val DAY: String get() = L10n.s(R.string.move_day)
    val MEAL: String get() = L10n.s(R.string.move_meal)
    val CANCEL: String get() = L10n.s(R.string.common_cancel)

    /** The dialog's title, and the Move button's accessible name. */
    fun title(recipeName: String) = L10n.s(R.string.move_title, recipeName)

    /** What a screen reader hears after a move, by drag or by the dialog. */
    fun announcement(recipeName: String, dayLabel: String, meal: Meal) =
        L10n.s(R.string.move_announcement, recipeName, dayLabel, meal.label.lowercase(L10n.locale()))

    /** A logged meal is in the food log on its day: it has no Move and does not drag. */
    fun canMove(meal: PlannedMeal): Boolean = !meal.isLogged

    /** Whether [date] and [meal] are somewhere else: the dialog's Move waits for one to change. */
    fun changes(planned: PlannedMeal, date: String, meal: Meal): Boolean =
        planned.date != date || planned.mealOrDefault != meal

    /**
     * The plan with meal [id] on [date] at [meal]: the same row in the same place, only its day and
     * meal changed. A slot that already holds meals gains this one beside them; nothing is swapped.
     * Returns [plan] itself, unchanged, for a meal not here, a logged meal or its own slot.
     */
    fun move(plan: List<PlannedMeal>, id: String, date: String, meal: Meal): List<PlannedMeal> {
        val target = plan.firstOrNull { it.id == id } ?: return plan
        if (!canMove(target) || !changes(target, date, meal)) return plan
        return plan.map { if (it.id == id) it.copy(date = date, meal = meal.name) else it }
    }

    /**
     * The drag's label. A drag carries the meal's id under this label and nothing else, and stays
     * inside the app (no global drag flag); a drop reads only a drag of ours.
     */
    const val DRAG_LABEL = "dugcanlift-meal"

    fun idFromDrag(label: CharSequence?, text: CharSequence?): String? =
        if (label?.toString() == DRAG_LABEL) text?.toString()?.takeIf { it.isNotEmpty() } else null
}

/** "Add all to the list": every recipe shown under a tag chip, at chosen servings (spec "30"). */
object AddAll {

    val TITLE: String get() = L10n.s(R.string.addall_title)
    val NO_INGREDIENTS: String get() = L10n.s(R.string.addall_no_ingredients)
    val ADD: String get() = L10n.s(R.string.common_add)
    val CANCEL: String get() = L10n.s(R.string.common_cancel)

    /** "Thanksgiving · 5 recipes". */
    fun heading(tag: String, count: Int) = L10n.p(R.plurals.addall_heading, count, tag, count)

    /** Each recipe's stepper starts at its own servings, as Add ingredients does, never under a step. */
    fun startingServings(recipes: List<Recipe>): Map<String, Double> =
        recipes.associate { it.id to maxOf(it.safeServings, AddIngredients.STEP) }

    /**
     * The added lines: one aggregate over every portion ([ShoppingList.forPortions], the plan's
     * own), each line in Add ingredients' words. Added lines never merge with what is on the list.
     */
    fun texts(portions: List<Pair<Recipe, Double>>): List<String> =
        ShoppingList.forPortions(portions).map(ShoppingRows::addedItemText)
}

/**
 * The recipe list as it is shown: the search text and the tag chip both narrow it, in name order.
 * "Add all to the list" adds exactly these.
 */
fun RecipeSearch.shown(recipes: List<Recipe>, query: String, tag: String?): List<Recipe> =
    recipes.filter { matches(it, query) && RecipeTags.matches(it.tags, tag) }.sortedBy { it.name.lowercase() }
