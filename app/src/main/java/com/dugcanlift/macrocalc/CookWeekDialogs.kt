package com.dugcanlift.macrocalc

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.dugcanlift.macrocalc.data.AddAll
import com.dugcanlift.macrocalc.data.AddIngredients
import com.dugcanlift.macrocalc.data.Duplicate
import com.dugcanlift.macrocalc.data.Meal
import com.dugcanlift.macrocalc.data.PlanMove
import com.dugcanlift.macrocalc.data.PlannedMeal
import com.dugcanlift.macrocalc.data.Recipe
import com.dugcanlift.macrocalc.data.Routine
import com.dugcanlift.macrocalc.ui.theme.dclOutlinedButtonColors
import com.dugcanlift.macrocalc.ui.theme.dclTextButtonColors
import com.dugcanlift.macrocalc.ui.theme.dclTextFieldColors

/*
 * Cook week tools' dialogs: Move, Add all to the list, and Duplicate routine. LIFT superproject spec
 * `2026-12-02-cook-fill-week-drag-collections-duplicate-design.md`; the rules and words are
 * data/CookWeekTools.kt.
 */

/**
 * A labelled choice that opens a menu: "Day [Tuesday v]". A button, so it is reached by touch,
 * keyboard, switch and screen reader alike; its spoken name says what it chooses and what is chosen.
 */
@Composable
internal fun <T> MenuField(
    label: String,
    options: List<T>,
    selected: T,
    text: (T) -> String,
    onSelect: (T) -> Unit,
    modifier: Modifier = Modifier
) {
    var open by remember { mutableStateOf(false) }
    Row(modifier = modifier, verticalAlignment = Alignment.CenterVertically) {
        Text(label, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.width(56.dp))
        Column {
            OutlinedButton(
                onClick = { open = true },
                colors = dclOutlinedButtonColors(),
                modifier = Modifier.semantics { contentDescription = L10n.s(R.string.a11y_label_value, label, text(selected)) }
            ) { Text("${text(selected)}  ▾") }
            DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
                options.forEach { option ->
                    DropdownMenuItem(text = { Text(text(option)) }, onClick = {
                        open = false
                        onSelect(option)
                    })
                }
            }
        }
    }
}

/**
 * Move a planned meal: the plan's shown days, with the plan's own labels, and the four meals. It
 * starts on the meal's own day and meal, and Move waits until one changes.
 */
@Composable
internal fun MoveMealDialog(
    planned: PlannedMeal,
    days: List<String>,
    dayLabel: (String) -> String,
    onMove: (day: String, meal: Meal) -> Unit,
    onDismiss: () -> Unit
) {
    var day by rememberSaveable(planned.id) { mutableStateOf(planned.date) }
    var meal by rememberSaveable(planned.id) { mutableStateOf(planned.mealOrDefault) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(PlanMove.title(planned.recipeName)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                MenuField(PlanMove.DAY, days, day, dayLabel, { day = it })
                MenuField(PlanMove.MEAL, Meal.entries, meal, { it.label }, { meal = it })
            }
        },
        confirmButton = {
            TextButton(
                onClick = { onMove(day, meal) },
                enabled = PlanMove.changes(planned, day, meal),
                colors = dclTextButtonColors()
            ) { Text(PlanMove.LABEL) }
        },
        dismissButton = { TextButton(onClick = onDismiss, colors = dclTextButtonColors()) { Text(PlanMove.CANCEL) } }
    )
}

/**
 * "Add all to the list": the recipes shown under the selected tag (and any search), each with Add
 * ingredients' stepper starting at its own servings. Add puts one aggregate of them on the list.
 */
@Composable
internal fun AddAllDialog(
    tag: String,
    recipes: List<Recipe>,
    onAdd: (List<Pair<Recipe, Double>>) -> Unit,
    onDismiss: () -> Unit
) {
    val servings = remember(recipes.map { it.id }) {
        mutableStateMapOf<String, Double>().apply { putAll(AddAll.startingServings(recipes)) }
    }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(AddAll.TITLE) },
        text = {
            Column(modifier = Modifier.verticalScroll(rememberScrollState())) {
                Text(AddAll.heading(tag, recipes.size), style = MaterialTheme.typography.bodyMedium)
                Spacer(modifier = Modifier.height(8.dp))
                recipes.forEach { recipe ->
                    val value = servings[recipe.id] ?: recipe.safeServings
                    Column(modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp)) {
                        Text(recipe.name, style = MaterialTheme.typography.bodyMedium)
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            OutlinedButton(
                                onClick = { servings[recipe.id] = AddIngredients.down(value) },
                                enabled = value > AddIngredients.STEP,
                                colors = dclOutlinedButtonColors(),
                                modifier = Modifier.semantics { contentDescription = L10n.s(R.string.cook_fewer_servings_of, recipe.name) }
                            ) { Text("−") }
                            Text(
                                text = servingsLabel(value),
                                style = MaterialTheme.typography.bodyMedium,
                                modifier = Modifier.padding(horizontal = 12.dp)
                            )
                            OutlinedButton(
                                onClick = { servings[recipe.id] = AddIngredients.up(value) },
                                colors = dclOutlinedButtonColors(),
                                modifier = Modifier.semantics { contentDescription = L10n.s(R.string.cook_more_servings_of, recipe.name) }
                            ) { Text("+") }
                        }
                        if (!AddIngredients.canAdd(recipe)) {
                            Text(
                                AddAll.NO_INGREDIENTS,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(
                onClick = { onAdd(recipes.map { it to (servings[it.id] ?: it.safeServings) }) },
                colors = dclTextButtonColors()
            ) { Text(AddAll.ADD) }
        },
        dismissButton = { TextButton(onClick = onDismiss, colors = dclTextButtonColors()) { Text(AddAll.CANCEL) } }
    )
}

/**
 * Duplicate routine: LIFT cannot rename a routine later, so the copy's name is asked for first,
 * starting at the kit's copy name. A routine in a named folder says the copy joins its rotation.
 */
@Composable
internal fun DuplicateRoutineDialog(
    routine: Routine,
    startName: String,
    onDuplicate: (String) -> Unit,
    onDismiss: () -> Unit
) {
    var name by rememberSaveable(routine.id) { mutableStateOf(startName) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(Duplicate.ROUTINE_TITLE) },
        text = {
            Column {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text(Duplicate.NAME) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                    colors = dclTextFieldColors()
                )
                Duplicate.rotationLine(routine)?.let { line ->
                    Spacer(modifier = Modifier.height(8.dp))
                    Text(line, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        },
        confirmButton = {
            TextButton(
                onClick = { onDuplicate(name.trim()) },
                enabled = Duplicate.canDuplicate(name),
                colors = dclTextButtonColors()
            ) { Text(Duplicate.LABEL) }
        },
        dismissButton = { TextButton(onClick = onDismiss, colors = dclTextButtonColors()) { Text(Duplicate.CANCEL) } }
    )
}
