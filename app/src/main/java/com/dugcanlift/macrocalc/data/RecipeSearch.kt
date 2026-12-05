package com.dugcanlift.macrocalc.data

import com.dugcanlift.macrocalc.R
import com.dugcanlift.macrocalc.L10n

/**
 * The recipe list's search: the title or any ingredient line as written, case-insensitive, a
 * plain substring. No ranking and no fuzzy match: the list is a person's own, and their own words
 * are what they will type. A blank query matches every recipe. LIFT web's `recipeMatchesQuery`,
 * rule for rule. Nothing is stored; the field clears when the Cook section changes.
 */
object RecipeSearch {

    fun matches(recipe: Recipe, query: String): Boolean {
        val q = query.trim().lowercase()
        if (q.isEmpty()) return true
        if (recipe.name.lowercase().contains(q)) return true
        return recipe.ingredients.any { it.rawText.lowercase().contains(q) }
    }

    /** What the list says when nothing matches, LIFT web's words. */
    fun noMatch(query: String): String = L10n.s(R.string.recipes_no_match, query.trim())
}
