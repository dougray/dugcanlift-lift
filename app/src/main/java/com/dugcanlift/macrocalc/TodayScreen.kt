package com.dugcanlift.macrocalc

import com.dugcanlift.macrocalc.ui.theme.dclAccentText
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.foundation.clickable
import com.dugcanlift.macrocalc.ui.theme.dclCardBorder
import com.dugcanlift.macrocalc.ui.theme.dclOutlinedButtonColors
import com.dugcanlift.macrocalc.ui.theme.dclTextButtonColors
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.material3.AssistChip
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import com.dugcanlift.macrocalc.ui.adaptive.AdaptiveLayout
import com.dugcanlift.macrocalc.ui.adaptive.rememberMovablePart
import com.dugcanlift.macrocalc.ui.adaptive.MeasuredPane
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.dugcanlift.macrocalc.data.Remaining
import com.dugcanlift.macrocalc.data.RoadFoodStore
import com.dugcanlift.macrocalc.data.remainingFor
import com.dugcanlift.macrocalc.data.FoodEntry
import com.dugcanlift.macrocalc.data.AmountUnit
import com.dugcanlift.macrocalc.data.FoodEntryEdit
import com.dugcanlift.macrocalc.data.FoodRepository
import com.dugcanlift.macrocalc.data.Meal
import com.dugcanlift.macrocalc.data.NutrientDetailsText
import com.dugcanlift.kit.NutrientDetails
import com.dugcanlift.macrocalc.data.mealForHour
import com.dugcanlift.macrocalc.data.forDate
import com.dugcanlift.macrocalc.data.ServingUnit
import com.dugcanlift.macrocalc.data.SettingsStore
import com.dugcanlift.macrocalc.data.todayKey
import com.dugcanlift.macrocalc.data.totals
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import kotlin.math.roundToInt
import com.dugcanlift.macrocalc.data.scaleFrom100g
import com.dugcanlift.macrocalc.data.Per100g
import androidx.compose.ui.res.stringResource

@Composable
fun TodayScreen(
    goal: MacroResult?,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val repo = remember { FoodRepository.get(context) }
    val scope = rememberCoroutineScope()
    val feedback = LocalAppFeedback.current

    LaunchedEffect(Unit) { repo.load() }

    val allEntries by repo.entries.collectAsState()

    var selectedDate by rememberSaveable { mutableStateOf(todayKey()) }

    // Road Food opens over Food and belongs to it. Offered only when this build
    // carries its list (RoadFoodStore): a release made before the real file is
    // added has no entry point rather than an empty screen.
    var showRoadFood by rememberSaveable { mutableStateOf(false) }
    val hasRoadFood = remember { RoadFoodStore.isBundled(context) }
    val entries = allEntries.forDate(selectedDate)
    val detailRows = NutrientDetailsText.dayRows(entries)

    // Most people eat the same handful of things. Anything logged before can be
    // re-logged in one tap, which removes most of the manual entry pain.
    val recent = remember(allEntries) {
        allEntries
            .sortedByDescending { it.loggedAt }
            .distinctBy { it.name.trim().lowercase(Locale.US) }
            .take(10)
    }

    // Saveable, and the entry being edited by id, so an open form outlives the activity being
    // recreated (a density or theme change; rotation and resizing do not recreate it).
    var panel by rememberSaveable { mutableStateOf(Panel.NONE) }
    var prefill by remember { mutableStateOf<FoodEntry?>(null) }
    var editingId by rememberSaveable { mutableStateOf<String?>(null) }
    val editing = editingId?.let { id -> allEntries.firstOrNull { it.id == id } }

    // Back closes an open add, search or edit panel, the way its Cancel does, rather than
    // leaving Food (and, before Back went Home, the app) with the form's contents in it.
    BackHandler(enabled = panel != Panel.NONE && !showRoadFood) {
        panel = Panel.NONE
        prefill = null
        editingId = null
    }

    // Each part once, placed by width: one column exactly as on the phone, or the day's totals and
    // the add/edit forms beside the meal list once two phone-width panes fit (ui/adaptive).
    val summary: @Composable () -> Unit = rememberMovablePart {
        if (goal == null) {
            Text(
                text = stringResource(R.string.today_set_goal),
                style = MaterialTheme.typography.bodyMedium
            )
            // Tracked without a goal, so they have no reason to wait for one.
            if (detailRows.isNotEmpty()) {
                Spacer(modifier = Modifier.height(12.dp))
                Card(modifier = Modifier.fillMaxWidth(), border = dclCardBorder()) {
                    Column(modifier = Modifier.padding(16.dp)) { NutrientDetailRows(detailRows) }
                }
            }
        } else {
            SummaryCard(goal = goal, remaining = remainingFor(goal, entries), detailRows = detailRows)
    }
    }

    val panelArea: @Composable () -> Unit = rememberMovablePart {
        val editingEntry = editing
        if (panel == Panel.EDIT && editingEntry != null) {
            EditFoodForm(
                entry = editingEntry,
                onSave = { updated ->
                    scope.launch { repo.update(updated) }
                    panel = Panel.NONE
                    editingId = null
                },
                onCancel = {
                    panel = Panel.NONE
                    editingId = null
                }
            )
        } else if (panel == Panel.FORM) {
            AddFoodForm(
                onAdd = { entry ->
                    scope.launch { repo.add(entry) }
                    panel = Panel.NONE
                    prefill = null
                },
                onCancel = {
                    panel = Panel.NONE
                    prefill = null
                },
                date = selectedDate,
                initial = prefill
            )
        } else if (panel == Panel.SEARCH) {
            // Gram-based entries are already fully determined (amount and
            // macros both) by the time the amount-entry dialog confirms, so
            // this skips AddFoodForm entirely rather than routing through it
            // pre-filled — there's nothing left for that form to add.
            FoodSearchPanel(
                date = selectedDate,
                onConfirm = { entry ->
                    scope.launch { repo.add(entry) }
                    panel = Panel.NONE
                },
                onCancel = { panel = Panel.NONE }
            )
        } else {
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Button(
                    onClick = {
                        prefill = null
                        panel = Panel.FORM
                    },
                    modifier = Modifier.fillMaxWidth(0.5f)
                ) {
                    Text(stringResource(R.string.today_add_food))
                }
                OutlinedButton(
                    onClick = { panel = Panel.SEARCH },
                    modifier = Modifier.fillMaxWidth(),
                    colors = dclOutlinedButtonColors()
                ) {
                    Text(stringResource(R.string.common_search))
                }
            }

            if (hasRoadFood) {
                Spacer(modifier = Modifier.height(12.dp))
                OutlinedButton(onClick = { showRoadFood = true }, modifier = Modifier.fillMaxWidth(), colors = dclOutlinedButtonColors()) {
                    Text(stringResource(R.string.today_road_food))
                }
            }

            if (recent.isNotEmpty()) {
                Spacer(modifier = Modifier.height(20.dp))

                Text(text = stringResource(R.string.today_recent), style = MaterialTheme.typography.labelLarge)

                Spacer(modifier = Modifier.height(8.dp))

                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState())
                ) {
                    recent.forEach { item ->
                        AssistChip(
                            onClick = {
                                scope.launch {
                                    repo.add(
                                        item.copy(
                                            id = java.util.UUID.randomUUID().toString(),
                                            date = selectedDate,
                                            loggedAt = System.currentTimeMillis()
                                        )
                                    )
                                }
                            },
                            label = { Text(item.name) }
                        )
                    }
                }
            }
    }
    }

    val mealList: @Composable () -> Unit = rememberMovablePart {
        if (entries.isEmpty()) {
            Text(
                text = stringResource(R.string.today_nothing_logged),
                style = MaterialTheme.typography.bodyMedium
            )
        } else {
            // Grouped by meal, in the order you'd eat them rather than the
            // order they happened to be entered.
            Meal.entries.forEach { meal ->
                val forMeal = entries.filter { it.mealOrDefault == meal }
                if (forMeal.isEmpty()) return@forEach

                val mealCalories = forMeal.sumOf { it.totalCalories }

                Spacer(modifier = Modifier.height(8.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = meal.label,
                        style = MaterialTheme.typography.labelLarge,
                        color = dclAccentText()
                    )
                    Text(
                        text = stringResource(R.string.kcal_value, "$mealCalories"),
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Spacer(modifier = Modifier.height(4.dp))

                forMeal.sortedBy { it.loggedAt }.forEach { entry ->
                    EntryRow(
                        entry = entry,
                        onEdit = {
                            editingId = entry.id
                            panel = Panel.EDIT
                        },
                        onDelete = {
                            if (editingId == entry.id) {
                                editingId = null
                                panel = Panel.NONE
                            }
                            // Removed now, offered back for the snackbar's lifetime. Undo
                            // puts the same entry back -- same id, meal and time logged.
                            scope.launch { repo.delete(entry.id) }
                            feedback.showUndo(L10n.s(R.string.today_deleted, entry.name)) { repo.add(entry) }
                        }
                    )
                }

                Spacer(modifier = Modifier.height(12.dp))
            }
    }
    }

    if (showRoadFood) {
        RoadFoodScreen(
            goal = goal,
            onClose = { loggedAny ->
                showRoadFood = false
                // What was just logged went to today; show it.
                if (loggedAny) selectedDate = todayKey()
            },
            modifier = modifier
        )
        return
    }

    MeasuredPane(modifier = modifier.fillMaxSize()) { paneWidth ->
        val twoPane = AdaptiveLayout.foodIsTwoPane(AdaptiveLayout.contentWidth(paneWidth))
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = AdaptiveLayout.sideGutter(paneWidth).dp, vertical = 16.dp)
        ) {
            DateNavigator(
                date = selectedDate,
                onPrevious = { selectedDate = shiftDate(selectedDate, -1) },
                onNext = { selectedDate = shiftDate(selectedDate, 1) }
            )

            Spacer(modifier = Modifier.height(20.dp))

            if (!twoPane) {
                summary()
                Spacer(modifier = Modifier.height(20.dp))
                panelArea()
                Spacer(modifier = Modifier.height(24.dp))
                mealList()
            } else {
                Row(horizontalArrangement = Arrangement.spacedBy(AdaptiveLayout.PANE_GAP_DP.dp)) {
                    Column(modifier = Modifier.weight(1f)) {
                        summary()
                        Spacer(modifier = Modifier.height(20.dp))
                        panelArea()
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        mealList()
                    }
                }
            }

            Spacer(modifier = Modifier.height(32.dp))
        }
    }
}

@Composable
private fun DateNavigator(
    date: String,
    onPrevious: () -> Unit,
    onNext: () -> Unit
) {
    val isToday = date == todayKey()

    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        TextButton(onClick = onPrevious, colors = dclTextButtonColors()) { Text(stringResource(R.string.common_previous)) }

        Text(
            text = dateLabel(date),
            style = MaterialTheme.typography.headlineSmall
        )

        TextButton(onClick = onNext, enabled = !isToday, colors = dclTextButtonColors()) { Text(stringResource(R.string.common_next)) }
    }
}

@Composable
private fun SummaryCard(goal: MacroResult, remaining: Remaining, detailRows: List<NutrientDetailsText.Row>) {
    Card(modifier = Modifier.fillMaxWidth(), border = dclCardBorder()) {
        Column(modifier = Modifier.padding(16.dp)) {
            val eaten = remaining.eaten
            val left = remaining.calories
            Text(
                text = if (left >= 0) stringResource(R.string.today_kcal_left, "$left") else stringResource(R.string.today_kcal_over, "${-left}"),
                style = MaterialTheme.typography.headlineSmall
            )
            Text(
                text = stringResource(R.string.today_of, "${eaten.calories}", "${goal.calories}"),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            Spacer(modifier = Modifier.height(16.dp))

            GoalProgressRow(stringResource(R.string.nutrient_protein), eaten.proteinG, goal.proteinG)
            GoalProgressRow(stringResource(R.string.nutrient_fat), eaten.fatG, goal.fatG)
            GoalProgressRow(stringResource(R.string.nutrient_carbs), eaten.carbsG, goal.carbsG)
            GoalProgressRow(stringResource(R.string.nutrient_fiber), eaten.fiberG, goal.fiberG)

            if (detailRows.isNotEmpty()) {
                Spacer(modifier = Modifier.height(8.dp))
                NutrientDetailRows(detailRows)
            }
        }
    }
}

@Composable
private fun EntryRow(entry: FoodEntry, onEdit: () -> Unit, onDelete: () -> Unit) {
    val context = LocalContext.current
    val settings = remember { SettingsStore.get(context) }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        // weight(1f) lets the text take the space that's left instead of a
        // fixed fraction, which was squeezing the button into one letter
        // per line.
        Column(
            modifier = Modifier
                .weight(1f)
                .clickable(onClickLabel = stringResource(R.string.common_edit_named, entry.name), onClick = onEdit)
        ) {
            val amountText = formatEntryAmount(entry, settings.servingUnit)
            Text(
                text = if (amountText != null || entry.servings == 1.0) entry.name
                else "${entry.name} x${formatServings(entry.servings)}",
                style = MaterialTheme.typography.bodyLarge
            )
            Text(
                text = if (amountText != null) {
                    "$amountText - " +
                        stringResource(R.string.food_macro_line_full, "${entry.totalCalories}", "${entry.totalProteinG}", "${entry.totalFatG}", "${entry.totalCarbsG}", "${entry.totalFiberG}")
                } else {
                    stringResource(R.string.food_macro_line_full, "${entry.totalCalories}", "${entry.totalProteinG}", "${entry.totalFatG}", "${entry.totalCarbsG}", "${entry.totalFiberG}")
                },
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            NutrientDetailsText.entryLine(entry)?.let { line ->
                Text(
                    text = line,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
        // Still the small "x" on screen, but announced as what it does and to what:
        // TalkBack used to read "x, button" after every food.
        TextButton(
            onClick = onDelete,
            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
            modifier = Modifier.semantics { contentDescription = L10n.s(R.string.common_delete_named, entry.name) },
            colors = dclTextButtonColors()
        ) {
            Text(
                text = "x",
                style = MaterialTheme.typography.bodyLarge,
                modifier = Modifier.clearAndSetSemantics {}
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun AddFoodForm(
    onAdd: (FoodEntry) -> Unit,
    onCancel: () -> Unit,
    date: String,
    initial: FoodEntry? = null
) {
    // Keyed on the prefill so picking a different search result refills the
    // fields rather than keeping the previous one's numbers.
    val context = LocalContext.current
    val settingsStore = remember { SettingsStore.get(context) }
    var unit by rememberSaveable { mutableStateOf(settingsStore.servingUnit) }

    var name by rememberSaveable(initial) { mutableStateOf(initial?.name ?: "") }

    // Food is logged by weight. Servings is gone as something you type; the
    // amount is a real weight in the person's own unit, and grams are what
    // gets stored. Entries logged before this keep their old multiplier.
    var amount by rememberSaveable(initial, unit) {
        mutableStateOf(trimAmount(unit.fromGrams(100.0)))
    }
    var calories by rememberSaveable(initial) { mutableStateOf(initial?.calories?.toString() ?: "") }
    var protein by rememberSaveable(initial) { mutableStateOf(initial?.proteinG?.toString() ?: "") }
    var fat by rememberSaveable(initial) { mutableStateOf(initial?.fatG?.toString() ?: "") }
    var carbs by rememberSaveable(initial) { mutableStateOf(initial?.carbsG?.toString() ?: "") }
    var fiber by rememberSaveable(initial) { mutableStateOf(initial?.fiberG?.toString() ?: "") }
    // Per 100 g, like the macros above. Blank is not recorded, never zero.
    var saturatedFat by rememberSaveable(initial) { mutableStateOf("") }
    var sugar by rememberSaveable(initial) { mutableStateOf("") }
    var sodium by rememberSaveable(initial) { mutableStateOf("") }
    var moreNutrients by rememberSaveable(initial) { mutableStateOf(false) }
    val per100Details = NutrientDetails(
        NutrientDetailsText.parse(saturatedFat), NutrientDetailsText.parse(sugar), NutrientDetailsText.parse(sodium)
    )

    // Defaults to whatever meal it currently is, so most of the time nobody
    // has to touch this.
    var meal by rememberSaveable(initial) {
        mutableStateOf(
            mealForHour(
                java.util.Calendar.getInstance().get(java.util.Calendar.HOUR_OF_DAY)
            )
        )
    }

    val amountGrams = amount.toDoubleOrNull()?.let { unit.toGrams(it) }
    val valid = name.isNotBlank() && calories.toIntOrNull() != null &&
        amountGrams != null && amountGrams > 0.0

    Card(modifier = Modifier.fillMaxWidth(), border = dclCardBorder()) {
        Column(modifier = Modifier.padding(16.dp)) {
            Text(text = stringResource(R.string.today_add_food), style = MaterialTheme.typography.titleMedium)

            Spacer(modifier = Modifier.height(12.dp))

            NameField(value = name, onValueChange = { name = it }, label = stringResource(R.string.gyms_name))

            Spacer(modifier = Modifier.height(12.dp))

            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Meal.entries.forEach { option ->
                    FilterChip(
                        selected = option == meal,
                        onClick = { meal = option },
                        label = { Text(option.label) }
                    )
                }
            }

            Spacer(modifier = Modifier.height(12.dp))

            Text(
                text = stringResource(R.string.today_log_by),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(modifier = Modifier.height(4.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                ServingUnit.entries.forEach { option ->
                    FilterChip(
                        selected = option == unit,
                        onClick = {
                            // Keep the amount meaning the same weight, so
                            // switching to ounces mid-entry does not silently
                            // re-scale what is about to be logged.
                            val grams = amount.toDoubleOrNull()?.let { unit.toGrams(it) }
                            unit = option
                            settingsStore.servingUnit = option
                            if (grams != null) amount = trimAmount(option.fromGrams(grams))
                        },
                        label = { Text(option.label) }
                    )
                }
            }

            Spacer(modifier = Modifier.height(12.dp))

            Text(
                text = stringResource(R.string.today_per_100g_note),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            Spacer(modifier = Modifier.height(12.dp))

            NumberField(value = amount, onValueChange = { amount = it },
                        label = stringResource(R.string.food_amount_unit, unit.abbreviation))

            Spacer(modifier = Modifier.height(12.dp))

            NumberField(value = calories, onValueChange = { calories = it },
                        label = stringResource(R.string.today_calories_per_100))

            Spacer(modifier = Modifier.height(12.dp))

            NumberField(value = protein, onValueChange = { protein = it }, label = stringResource(R.string.today_protein_per_100))

            Spacer(modifier = Modifier.height(12.dp))

            NumberField(value = fat, onValueChange = { fat = it }, label = stringResource(R.string.today_fat_per_100))

            Spacer(modifier = Modifier.height(12.dp))

            NumberField(value = carbs, onValueChange = { carbs = it }, label = stringResource(R.string.today_carbs_per_100))

            Spacer(modifier = Modifier.height(12.dp))

            NumberField(value = fiber, onValueChange = { fiber = it }, label = stringResource(R.string.today_fiber_per_100))

            MoreNutrientsFields(
                expanded = moreNutrients,
                onToggle = { moreNutrients = !moreNutrients },
                label = { name, unit -> "$name ($unit/100g)" },
                saturatedFat = saturatedFat, onSaturatedFat = { saturatedFat = it },
                sugar = sugar, onSugar = { sugar = it },
                sodium = sodium, onSodium = { sodium = it }
            )

            // What it will actually count as, before it is committed. The
            // iPhone's food search and both watches have always shown this
            // while you set the amount; this form made you save first and
            // find out afterwards. It also makes a typo in the per-100 g
            // numbers obvious at entry rather than in the day's total.
            val preview = amountGrams?.let { g ->
                calories.toIntOrNull()?.let { kcal ->
                    scaleFrom100g(
                        Per100g(
                            calories = kcal,
                            proteinG = protein.toIntOrNull() ?: 0,
                            fatG = fat.toIntOrNull() ?: 0,
                            carbsG = carbs.toIntOrNull() ?: 0,
                            fiberG = fiber.toIntOrNull() ?: 0,
                            details = per100Details,
                        ),
                        g
                    )
                }
            }
            if (preview != null) {
                Spacer(modifier = Modifier.height(12.dp))
                Text(
                    text = "${formatAmount(amountGrams, unit)} = " +
                        stringResource(R.string.food_macro_line_full, "${preview.calories}", "${preview.proteinG}", "${preview.fatG}", "${preview.carbsG}", "${preview.fiberG}"),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                NutrientDetailsText.line(preview.details)?.let { line ->
                    Text(
                        text = line,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            Spacer(modifier = Modifier.height(20.dp))

            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Button(
                    onClick = {
                        // amountGrams is authoritative, servings stays 1,
                        // and the macros are already the totals for this
                        // amount -- FoodEntry's own contract, and the one the
                        // browser and iPhone builds write too.
                        val scaled = scaleFrom100g(
                            Per100g(
                                calories = calories.toIntOrNull() ?: 0,
                                proteinG = protein.toIntOrNull() ?: 0,
                                fatG = fat.toIntOrNull() ?: 0,
                                carbsG = carbs.toIntOrNull() ?: 0,
                                fiberG = fiber.toIntOrNull() ?: 0,
                                details = per100Details,
                            ),
                            amountGrams ?: return@Button
                        ) ?: return@Button

                        onAdd(
                            FoodEntry(
                                name = name.trim(),
                                servings = 1.0,
                                amountGrams = amountGrams,
                                calories = scaled.calories,
                                proteinG = scaled.proteinG,
                                fatG = scaled.fatG,
                                carbsG = scaled.carbsG,
                                fiberG = scaled.fiberG,
                                date = date,
                                meal = meal.name,
                                saturatedFatG = scaled.details.saturatedFatG,
                                sugarG = scaled.details.sugarG,
                                sodiumMg = scaled.details.sodiumMg
                            )
                        )
                    },
                    enabled = valid
                ) {
                    Text(stringResource(R.string.common_save))
                }
                OutlinedButton(onClick = onCancel, colors = dclOutlinedButtonColors()) { Text(stringResource(R.string.common_cancel)) }
            }
        }
    }
}

/**
 * Changes an entry already in the log. Shaped like the entry was logged -- by
 * weight with the totals for that weight, or by servings with per-serving
 * macros -- because those numbers mean different things; the rules live in
 * [FoodEntryEdit], where they are tested.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun EditFoodForm(
    entry: FoodEntry,
    onSave: (FoodEntry) -> Unit,
    onCancel: () -> Unit
) {
    val context = LocalContext.current
    val settingsStore = remember { SettingsStore.get(context) }
    var form by remember(entry) { mutableStateOf(FoodEntryEdit.from(entry, settingsStore.servingUnit)) }
    val saved = form.applyTo(entry)
    val per = stringResource(if (form.byWeight) R.string.today_for_this_amount else R.string.food_per_serving)
    // Open already when the entry recorded any, so they are never hidden from
    // someone who is here to change them.
    var moreNutrients by remember(entry) { mutableStateOf(!entry.details.isEmpty) }

    Card(modifier = Modifier.fillMaxWidth(), border = dclCardBorder()) {
        Column(modifier = Modifier.padding(16.dp)) {
            Text(text = stringResource(R.string.today_edit_food), style = MaterialTheme.typography.titleMedium)

            Spacer(modifier = Modifier.height(12.dp))

            NameField(value = form.name, onValueChange = { form = form.withName(it) }, label = stringResource(R.string.gyms_name))

            Spacer(modifier = Modifier.height(12.dp))

            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Meal.entries.forEach { option ->
                    FilterChip(
                        selected = option == form.meal,
                        onClick = { form = form.withMeal(option) },
                        label = { Text(option.label) }
                    )
                }
            }

            Spacer(modifier = Modifier.height(12.dp))

            if (form.byWeight) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    ServingUnit.entries.forEach { option ->
                        FilterChip(
                            selected = option == form.unit,
                            onClick = {
                                form = form.withUnit(option)
                                settingsStore.servingUnit = option
                            },
                            // A drink is measured in milliliters or fluid ounces: the same two
                            // choices, in the person's own preference.
                            label = {
                                Text(
                                    if (!form.perMilliliter) option.label
                                    else L10n.s(if (option == ServingUnit.GRAMS) R.string.unit_milliliters else R.string.unit_fluid_ounces)
                                )
                            }
                        )
                    }
                }
                Spacer(modifier = Modifier.height(12.dp))
                Text(
                    text = stringResource(R.string.today_totals_note),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(modifier = Modifier.height(12.dp))
                NumberField(value = form.amount, onValueChange = { form = form.withAmount(it) },
                            label = stringResource(R.string.food_amount_unit, form.amountUnit.abbreviation))
            } else {
                Text(
                    text = stringResource(R.string.today_servings_note),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(modifier = Modifier.height(12.dp))
                NumberField(value = form.amount, onValueChange = { form = form.withAmount(it) },
                            label = stringResource(R.string.field_servings))
            }

            listOf(
                Triple(FoodEntryEdit.Field.CALORIES, form.macros.calories, stringResource(R.string.today_calories_per, per)),
                Triple(FoodEntryEdit.Field.PROTEIN, form.macros.proteinG, stringResource(R.string.today_protein_per, per)),
                Triple(FoodEntryEdit.Field.FAT, form.macros.fatG, stringResource(R.string.today_fat_per, per)),
                Triple(FoodEntryEdit.Field.CARBS, form.macros.carbsG, stringResource(R.string.today_carbs_per, per)),
                Triple(FoodEntryEdit.Field.FIBER, form.macros.fiberG, stringResource(R.string.today_fiber_per, per)),
            ).forEach { (field, value, label) ->
                Spacer(modifier = Modifier.height(12.dp))
                NumberField(value = value, onValueChange = { form = form.withMacro(field, it) }, label = label)
            }

            MoreNutrientsFields(
                expanded = moreNutrients,
                onToggle = { moreNutrients = !moreNutrients },
                label = { name, unit -> "$name ($unit, $per)" },
                saturatedFat = form.macros.saturatedFatG,
                onSaturatedFat = { form = form.withMacro(FoodEntryEdit.Field.SATURATED_FAT, it) },
                sugar = form.macros.sugarG,
                onSugar = { form = form.withMacro(FoodEntryEdit.Field.SUGAR, it) },
                sodium = form.macros.sodiumMg,
                onSodium = { form = form.withMacro(FoodEntryEdit.Field.SODIUM, it) }
            )

            if (saved != null) {
                Spacer(modifier = Modifier.height(12.dp))
                val amountText = formatEntryAmount(saved, form.unit)
                    ?: "x${formatServings(saved.servings)}"
                Text(
                    text = "$amountText = " +
                        stringResource(R.string.food_macro_line_full, "${saved.totalCalories}", "${saved.totalProteinG}", "${saved.totalFatG}", "${saved.totalCarbsG}", "${saved.totalFiberG}"),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                NutrientDetailsText.entryLine(saved)?.let { line ->
                    Text(
                        text = line,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            Spacer(modifier = Modifier.height(20.dp))

            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Button(onClick = { saved?.let(onSave) }, enabled = saved != null) {
                    Text(stringResource(R.string.common_save))
                }
                OutlinedButton(onClick = onCancel, colors = dclOutlinedButtonColors()) { Text(stringResource(R.string.common_cancel)) }
            }
        }
    }
}

private enum class Panel { NONE, FORM, SEARCH, EDIT }

/* ---------- date helpers ---------- */

private fun formatter() = SimpleDateFormat("yyyy-MM-dd", Locale.US)

private fun shiftDate(key: String, days: Int): String {
    val fmt = formatter()
    val calendar = Calendar.getInstance()
    calendar.time = try {
        fmt.parse(key) ?: Date()
    } catch (e: Exception) {
        Date()
    }
    calendar.add(Calendar.DAY_OF_YEAR, days)
    return fmt.format(calendar.time)
}

private fun dateLabel(key: String): String {
    val today = todayKey()
    return when (key) {
        today -> L10n.s(R.string.common_today)
        shiftDate(today, -1) -> L10n.s(R.string.common_yesterday)
        else -> try {
            val parsed = formatter().parse(key)
            if (parsed != null) L10n.dateFormat("EEE, MMM d", "EEEMMMd").format(parsed) else key
        } catch (e: Exception) {
            key
        }
    }
}

private fun formatServings(value: Double): String =
    if (value == value.roundToInt().toDouble()) value.roundToInt().toString()
    else value.toString()

/**
 * Formats a gram amount in the given [unit] for display, e.g. "140 g" or
 * "4.9 oz" — converted from the canonical gram value stored on the entry,
 * not whatever unit was active when it was logged. Mirrors LIFT iOS's
 * `FoodEntryDisplay.amountText(for:preferredUnit:)`.
 */
/** An amount for a text field: one decimal at most, never a trailing ".0". */
internal fun trimAmount(value: Double): String {
    val rounded = (value * 10.0).roundToInt() / 10.0
    return if (rounded == rounded.roundToInt().toDouble()) rounded.roundToInt().toString()
    else rounded.toString()
}

/**
 * A drink's volume for display: milliliters, or fluid ounces when the person's unit is ounces,
 * converted from the milliliters stored on the entry ([FoodEntry.amountMl]).
 */
internal fun formatVolume(amountMl: Double, unit: ServingUnit): String {
    val typedIn = AmountUnit.of(unit, perMilliliter = true)
    return "${trimAmount(typedIn.fromBase(amountMl))} ${typedIn.abbreviation}"
}

/** The amount a logged food carries, as the person reads it: a weight, a volume, or null (servings). */
internal fun formatEntryAmount(entry: FoodEntry, unit: ServingUnit): String? =
    entry.amountGrams?.let { formatAmount(it, unit) } ?: entry.amountMl?.let { formatVolume(it, unit) }

internal fun formatAmount(amountGrams: Double, unit: ServingUnit): String {
    val converted = unit.fromGrams(amountGrams)
    val rounded = (converted * 10.0).roundToInt() / 10.0
    val text = if (rounded == rounded.roundToInt().toDouble()) rounded.roundToInt().toString()
        else rounded.toString()
    return "$text ${unit.abbreviation}"
}
