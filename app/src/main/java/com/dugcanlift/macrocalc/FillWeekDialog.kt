package com.dugcanlift.macrocalc

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.Checkbox
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.dugcanlift.kit.FillWeek
import com.dugcanlift.kit.RecipeTags
import com.dugcanlift.macrocalc.data.FillSuggestion
import com.dugcanlift.macrocalc.data.FillWeekInput
import com.dugcanlift.macrocalc.data.FillWeekReview
import com.dugcanlift.macrocalc.data.Meal
import com.dugcanlift.macrocalc.data.PlannedMeal
import com.dugcanlift.macrocalc.data.Recipe
import com.dugcanlift.macrocalc.data.RecipeRepository
import com.dugcanlift.macrocalc.data.SettingsStore
import com.dugcanlift.macrocalc.data.todayKey
import com.dugcanlift.macrocalc.data.cookDisplay
import com.dugcanlift.macrocalc.ui.adaptive.AdaptiveLayout
import com.dugcanlift.macrocalc.ui.theme.dclCardBorder
import com.dugcanlift.macrocalc.ui.theme.dclOutlinedButtonColors
import com.dugcanlift.macrocalc.ui.theme.dclTextButtonColors
import kotlinx.coroutines.launch

/**
 * Fill my week (LIFT superproject spec `2026-12-02-cook-fill-week-drag-collections-duplicate-design.md`,
 * "19"): the settings and Suggest, then the review, where every suggestion can be re-served, changed
 * or removed before "Add N meals to the plan" books what is left in one write. Back and Cancel book
 * nothing. The search is the kit's [FillWeek]; the inputs and words are [FillWeekInput].
 */
@Composable
internal fun FillWeekDialog(
    repo: RecipeRepository,
    goal: MacroResult?,
    /** The plan's shown days. */
    days: List<String>,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val settings = remember { SettingsStore.get(context) }
    val scope = rememberCoroutineScope()
    val recipes by repo.recipes.collectAsState()
    val plan by repo.plan.collectAsState()

    var slots by remember { mutableStateOf(settings.fillWeekSlots.toSet()) }
    // The Recipes chip, All to start: the recipe list's own chips. Not remembered.
    var chip by remember { mutableStateOf<String?>(null) }
    var review by remember { mutableStateOf<FillWeekReview?>(null) }
    // The suggestion whose Change is open, by key.
    var changing by remember { mutableStateOf<String?>(null) }

    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Surface(modifier = Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState())
                    .padding(16.dp)
                    .widthIn(max = AdaptiveLayout.READABLE_DP.dp)
            ) {
                Text(
                    FillWeekInput.TITLE,
                    style = MaterialTheme.typography.titleLarge,
                    modifier = Modifier.semantics { heading() }
                )
                Spacer(modifier = Modifier.height(8.dp))
                val current = review
                if (current == null) {
                    FillSettings(
                        recipes = recipes,
                        slots = slots,
                        onSlots = {
                            slots = it
                            settings.fillWeekSlots = it.toList()
                        },
                        chip = chip,
                        onChip = { chip = it },
                        onSuggest = {
                            val result = FillWeek.suggest(
                                FillWeekInput.request(todayKey(), days, slots, goal, chip, recipes, plan)
                            )
                            review = FillWeekReview.of(result, recipes)
                        },
                        onCancel = onDismiss
                    )
                } else {
                    FillReview(
                        review = current,
                        plan = plan,
                        recipes = recipes,
                        goal = goal,
                        onChange = { review = it },
                        onChangeRecipe = { changing = it },
                        onAdd = {
                            val meals = current.meals(recipes)
                            scope.launch {
                                repo.planAll(meals)
                                onDismiss()
                            }
                        },
                        // Back drops the suggestions: Suggest runs again from the plan as it is.
                        onBack = { review = null },
                        onCancel = onDismiss
                    )
                }
            }
        }

        val current = review
        changing?.let { key -> current?.suggestions?.firstOrNull { it.key == key } }?.let { suggestion ->
            RecipePickerDialog(
                recipes = recipes,
                onDismiss = { changing = null },
                onPick = { recipe, servings, grams ->
                    review = current?.changed(suggestion.key, recipe, servings, grams)
                    changing = null
                }
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun FillSettings(
    recipes: List<Recipe>,
    slots: Set<Meal>,
    onSlots: (Set<Meal>) -> Unit,
    chip: String?,
    onChip: (String?) -> Unit,
    onSuggest: () -> Unit,
    onCancel: () -> Unit
) {
    Text(FillWeekInput.INTRO, style = MaterialTheme.typography.bodyMedium)
    Text(FillWeekInput.NOTHING_PLANNED, style = MaterialTheme.typography.bodyMedium)
    Spacer(modifier = Modifier.height(16.dp))

    Text(FillWeekInput.MEALS_TO_FILL, style = MaterialTheme.typography.labelLarge)
    FlowRow {
        Meal.entries.forEach { meal ->
            Row(verticalAlignment = Alignment.CenterVertically) {
                Checkbox(
                    checked = meal in slots,
                    onCheckedChange = { on -> onSlots(if (on) slots + meal else slots - meal) },
                    modifier = Modifier.semantics { contentDescription = meal.label }
                )
                Text(meal.label, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.padding(end = 8.dp))
            }
        }
    }

    // The recipe list's own chips, All selected, only when some recipe has a tag.
    val chips = RecipeTags.chips(recipes.map { it.tags })
    if (chips.isNotEmpty()) {
        Spacer(modifier = Modifier.height(12.dp))
        Text(FillWeekInput.RECIPES, style = MaterialTheme.typography.labelLarge)
        Spacer(modifier = Modifier.height(4.dp))
        ChipRow(
            options = listOf<String?>(null) + chips,
            selected = RecipeTags.selection(chip, chips),
            label = { it ?: FillWeekInput.ALL },
            onSelect = onChip
        )
    }

    Spacer(modifier = Modifier.height(12.dp))
    Text(FillWeekInput.RULES, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    Text(FillWeekInput.MEAL_TAG_RULE, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    Spacer(modifier = Modifier.height(16.dp))
    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Button(onClick = onSuggest, enabled = FillWeekInput.canSuggest(slots)) { Text(FillWeekInput.SUGGEST) }
        TextButton(onClick = onCancel, colors = dclTextButtonColors()) { Text(FillWeekInput.CANCEL) }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun FillReview(
    review: FillWeekReview,
    plan: List<PlannedMeal>,
    recipes: List<Recipe>,
    goal: MacroResult?,
    onChange: (FillWeekReview) -> Unit,
    onChangeRecipe: (String) -> Unit,
    onAdd: () -> Unit,
    onBack: () -> Unit,
    onCancel: () -> Unit
) {
    review.summary.forEach { Text(it, style = MaterialTheme.typography.bodyMedium) }
    Spacer(modifier = Modifier.height(12.dp))

    val names = recipes.associate { it.id to it.name }
    review.days.forEach { day ->
        Card(modifier = Modifier.fillMaxWidth().padding(bottom = 12.dp), border = dclCardBorder()) {
            Column(modifier = Modifier.padding(16.dp)) {
                Text(dayLabel(day), style = MaterialTheme.typography.titleMedium, modifier = Modifier.semantics { heading() })
                // The day as it would read: day totals over what is planned plus what stands here.
                review.lines(plan, day, goal, recipes).forEach { line ->
                    Text(line, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                Spacer(modifier = Modifier.height(8.dp))
                Meal.entries.forEach { meal ->
                    plan.filter { it.date == day && it.mealOrDefault == meal }.forEach { planned ->
                        Column(modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp)) {
                            Text(meal.label, style = MaterialTheme.typography.bodySmall)
                            Text(
                                FillWeekInput.alreadyPlanned(planned.recipeName),
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                    review.suggestions.filter { it.day == day && it.meal == meal }.forEach { s ->
                        SuggestionRow(
                            suggestion = s,
                            name = names[s.recipeId] ?: "",
                            dayLabel = dayLabel(day),
                            onServings = { onChange(review.withServings(s.key, it)) },
                            onChangeRecipe = { onChangeRecipe(s.key) },
                            onRemove = { onChange(review.without(s.key)) }
                        )
                    }
                }
            }
        }
    }

    FlowRow(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        val count = review.meals(recipes).size
        if (count > 0) Button(onClick = onAdd) { Text(FillWeekInput.addLabel(count)) }
        TextButton(onClick = onBack, colors = dclTextButtonColors()) { Text(FillWeekInput.BACK) }
        TextButton(onClick = onCancel, colors = dclTextButtonColors()) { Text(FillWeekInput.CANCEL) }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun SuggestionRow(
    suggestion: FillSuggestion,
    name: String,
    dayLabel: String,
    onServings: (Double) -> Unit,
    onChangeRecipe: () -> Unit,
    onRemove: () -> Unit
) {
    var menu by remember { mutableStateOf(false) }
    Column(modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp)) {
        Text(suggestion.meal.label, style = MaterialTheme.typography.bodySmall)
        Text(name, style = MaterialTheme.typography.bodyMedium)
        FlowRow(verticalArrangement = Arrangement.Center) {
            val grams = suggestion.amountGrams
            if (grams != null) {
                // Changed to a recipe planned by weight: grams, and no servings menu.
                Text(
                    "${grams.cookDisplay()} g",
                    style = MaterialTheme.typography.bodyMedium,
                    modifier = Modifier.padding(vertical = 12.dp, horizontal = 4.dp)
                )
            } else {
                Column {
                    OutlinedButton(
                        onClick = { menu = true },
                        colors = dclOutlinedButtonColors(),
                        modifier = Modifier.semantics { contentDescription = FillWeekInput.servingsLabel(name) }
                    ) { Text("${servingsLabel(suggestion.servings)}  ▾") }
                    DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                        FillWeekInput.SERVING_OPTIONS.forEach { option ->
                            DropdownMenuItem(text = { Text(servingsLabel(option)) }, onClick = {
                                menu = false
                                onServings(option)
                            })
                        }
                    }
                }
            }
            TextButton(
                onClick = onChangeRecipe,
                colors = dclTextButtonColors(),
                modifier = Modifier.semantics { contentDescription = FillWeekInput.changeLabel(dayLabel, suggestion.meal) }
            ) { Text(FillWeekInput.CHANGE) }
            TextButton(
                onClick = onRemove,
                colors = dclTextButtonColors(),
                modifier = Modifier.semantics { contentDescription = FillWeekInput.removeLabel(name) }
            ) { Text(FillWeekInput.REMOVE) }
        }
    }
}
