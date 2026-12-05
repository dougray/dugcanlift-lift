package com.dugcanlift.macrocalc

import com.dugcanlift.macrocalc.ui.theme.dclAccentText
import androidx.compose.foundation.background
import com.dugcanlift.macrocalc.ui.theme.dclCardBorder
import com.dugcanlift.macrocalc.ui.theme.dclOutlinedButtonColors
import com.dugcanlift.macrocalc.ui.theme.dclTextButtonColors
import com.dugcanlift.macrocalc.ui.theme.dclTextFieldColors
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
import androidx.compose.foundation.horizontalScroll
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.FilterChip
import com.dugcanlift.macrocalc.data.AppearanceStore
import com.dugcanlift.macrocalc.data.AppAppearance
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Button
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.foundation.layout.widthIn
import com.dugcanlift.macrocalc.ui.adaptive.AdaptiveLayout
import com.dugcanlift.macrocalc.ui.adaptive.rememberMovablePart
import com.dugcanlift.macrocalc.ui.adaptive.MasonryColumns
import com.dugcanlift.macrocalc.ui.adaptive.MeasuredPane
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.health.connect.client.PermissionController
import com.dugcanlift.macrocalc.data.FoodEntry
import com.dugcanlift.macrocalc.data.FoodRepository
import com.dugcanlift.macrocalc.data.NutrientDetailsText
import com.dugcanlift.macrocalc.data.HealthConnectManager
import com.dugcanlift.macrocalc.data.FocusChart
import com.dugcanlift.macrocalc.data.SettingsStore
import com.dugcanlift.macrocalc.data.SideBalance
import com.dugcanlift.macrocalc.data.clockLabel
import com.dugcanlift.macrocalc.data.distanceLabel
import com.dugcanlift.macrocalc.data.totalMetres
import com.dugcanlift.macrocalc.data.totalReps
import com.dugcanlift.macrocalc.data.totalSeconds
import com.dugcanlift.macrocalc.data.WorkoutRepository
import com.dugcanlift.macrocalc.data.WorkoutSession
import com.dugcanlift.macrocalc.data.estimatedOneRepMax
import com.dugcanlift.macrocalc.data.forDate
import com.dugcanlift.macrocalc.data.historyFor
import com.dugcanlift.macrocalc.data.knownExercises
import com.dugcanlift.macrocalc.data.topWeightLb
import com.dugcanlift.macrocalc.data.sessionsForDate
import com.dugcanlift.macrocalc.data.OutdoorActivityRepository
import com.dugcanlift.macrocalc.data.ServingUnit
import com.dugcanlift.macrocalc.data.todayKey
import com.dugcanlift.macrocalc.data.totals
import com.dugcanlift.macrocalc.data.remainingFor
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import kotlin.math.roundToInt
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.res.pluralStringResource

@Composable
fun DashboardScreen(
    goal: MacroResult?,
    onOpenCalculator: () -> Unit,
    modifier: Modifier = Modifier,
    onRestored: () -> Unit = {}
) {
    val context = LocalContext.current
    val foods = remember { FoodRepository.get(context) }
    val workouts = remember { WorkoutRepository.get(context) }
    val outdoorRepo = remember { OutdoorActivityRepository.get(context) }
    val settings = remember { SettingsStore.get(context) }
    val scope = rememberCoroutineScope()

    LaunchedEffect(Unit) {
        foods.load()
        workouts.load()
        outdoorRepo.load()
    }

    var todaySteps by remember { mutableStateOf(0L) }
    var hasStepsAccess by remember { mutableStateOf(true) }
    var stepGoal by remember { mutableStateOf(settings.stepGoal) }
    var showingStepGoalEditor by remember { mutableStateOf(false) }
    var servingUnit by remember { mutableStateOf(settings.servingUnit) }
    val appearanceStore = remember { AppearanceStore.get(context) }
    val appearance by appearanceStore.appearance.collectAsState()

    val stepsPermissionLauncher = rememberLauncherForActivityResult(
        contract = PermissionController.createRequestPermissionResultContract()
    ) { granted ->
        hasStepsAccess = granted.containsAll(HealthConnectManager.permissions)
        if (hasStepsAccess) {
            scope.launch { todaySteps = HealthConnectManager.todaysStepCount(context) }
        }
    }

    // Never asks on its own. Health Connect's permission sheet opens only from the
    // Steps card's button, after the card has said what LIFT reads and why: a
    // sheet at first launch, before any explanation, is what Health Connect's
    // policy asks apps not to do.
    LaunchedEffect(Unit) {
        if (!HealthConnectManager.isAvailable(context)) return@LaunchedEffect
        hasStepsAccess = HealthConnectManager.hasPermission(context)
        if (hasStepsAccess) {
            todaySteps = HealthConnectManager.todaysStepCount(context)
        }
    }

    val allEntries by foods.entries.collectAsState()
    val allSessions by workouts.sessions.collectAsState()
    val outdoorActivities by outdoorRepo.activities.collectAsState()

    val today = remember { todayKey() }
    val eaten = allEntries.forDate(today).totals()
    val todaysSessions = allSessions.sessionsForDate(today)

    // Oldest first, so the charts read left to right like a calendar.
    val week = remember { lastSevenDays().reversed() }
    val shortLabels = remember(week) { week.map { shortLabel(it) } }

    val exerciseOptions = remember(allSessions) { allSessions.knownExercises(limit = 20) }
    var selectedExercise by remember(exerciseOptions) {
        mutableStateOf(exerciseOptions.firstOrNull()?.matchKey)
    }

    val weekEntries = allEntries.filter { it.date in week }
    val weekSessions = allSessions.filter { it.date in week }
    val daysLogged = weekEntries.map { it.date }.distinct().size
    val weekCalories = weekEntries.totals().calories
    val weekVolume = weekSessions.sumOf { it.volumeLb }

    // Each card once, placed by width: a single column exactly as the phone has always drawn it,
    // or packed two-up (ui/adaptive/WindowLayout.kt) once two phone-width columns fit.
    val goalCard: @Composable () -> Unit = rememberMovablePart {
        if (goal == null) {
            Card(modifier = Modifier.fillMaxWidth(), border = dclCardBorder()) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Text(text = stringResource(R.string.dash_no_goal), style = MaterialTheme.typography.bodyLarge)
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = stringResource(R.string.dash_no_goal_body),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(modifier = Modifier.height(16.dp))
                    // Filled, not outlined: the browser build renders a primary
                    // action as a solid accent pill and reserves the outline for
                    // its `.ghost` secondary. This is the call to action on an
                    // empty Home screen -- there is nothing else to do here.
                    Button(onClick = onOpenCalculator) { Text(stringResource(R.string.dash_set_goal)) }
                }
            }
        } else {
            Card(modifier = Modifier.fillMaxWidth(), border = dclCardBorder()) {
                Column(modifier = Modifier.padding(16.dp)) {
                    val remaining = remainingFor(goal, allEntries.forDate(today)).calories
                    Text(
                        text = if (remaining >= 0) stringResource(R.string.today_kcal_left, "$remaining")
                        else stringResource(R.string.today_kcal_over, "${-remaining}"),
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
                }
            }
        }
    }

    val stepsCard: @Composable () -> Unit = rememberMovablePart {
        Card(modifier = Modifier.fillMaxWidth(), border = dclCardBorder()) {
            Column(modifier = Modifier.padding(16.dp)) {
                Text(text = stringResource(R.string.dash_steps), style = MaterialTheme.typography.titleMedium, color = dclAccentText())
                Spacer(modifier = Modifier.height(8.dp))
                GoalProgressRow(stringResource(R.string.common_today), todaySteps.toInt(), stepGoal, unit = stringResource(R.string.dash_steps_unit))
                Spacer(modifier = Modifier.height(4.dp))
                if (!hasStepsAccess && HealthConnectManager.isAvailable(context)) {
                    StepsAccessExplanation(onConnect = {
                        stepsPermissionLauncher.launch(HealthConnectManager.permissionsToRequest)
                    })
                }
                TextButton(onClick = { showingStepGoalEditor = true }, colors = dclTextButtonColors()) { Text(stringResource(R.string.dash_edit_goal)) }
            }
        }
    }

    val trainingCard: @Composable () -> Unit = rememberMovablePart {
        Card(modifier = Modifier.fillMaxWidth(), border = dclCardBorder()) {
            Column(modifier = Modifier.padding(16.dp)) {
                Text(text = stringResource(R.string.dash_training), style = MaterialTheme.typography.titleMedium, color = dclAccentText())
                Spacer(modifier = Modifier.height(8.dp))
                if (todaysSessions.isEmpty()) {
                    Text(
                        text = stringResource(R.string.dash_nothing_today),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                } else {
                    todaysSessions.forEach { session ->
                        Text(
                            text = session.name.ifBlank { stringResource(R.string.dash_workout) },
                            style = MaterialTheme.typography.bodyLarge
                        )
                        Text(
                            text = stringResource(
                                R.string.dash_session_line,
                                pluralStringResource(R.plurals.count_exercises, session.exercises.size, session.exercises.size),
                                pluralStringResource(R.plurals.count_sets_always, session.setCount, session.setCount)
                            ) +
                                if (session.volumeLb > 0)
                                    stringResource(R.string.dash_volume_suffix, session.volumeLb.roundToInt()) else "",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Spacer(modifier = Modifier.height(8.dp))
                    }
                }
            }
        }
    }

    // Where LIFT iPhone has it: under Training, above Fuel so far today.
    val bodyWeightCard: @Composable () -> Unit = rememberMovablePart { BodyWeightCard() }

    val fuelCard: @Composable () -> Unit = rememberMovablePart {
        Card(modifier = Modifier.fillMaxWidth(), border = dclCardBorder()) {
            Column(modifier = Modifier.padding(16.dp)) {
                Text(text = stringResource(R.string.dash_fuel_today), style = MaterialTheme.typography.titleMedium, color = dclAccentText())
                Spacer(modifier = Modifier.height(8.dp))
                StatRow(stringResource(R.string.nutrient_calories), stringResource(R.string.kcal_value, "${eaten.calories}"))
                StatRow(stringResource(R.string.nutrient_protein), stringResource(R.string.grams_text, "${eaten.proteinG}"))
                StatRow(stringResource(R.string.nutrient_carbs), stringResource(R.string.grams_text, "${eaten.carbsG}"))
                StatRow(stringResource(R.string.nutrient_fat), stringResource(R.string.grams_text, "${eaten.fatG}"))
                StatRow(stringResource(R.string.nutrient_fiber), stringResource(R.string.grams_text, "${eaten.fiberG}"))
                // No goal and no bar: what was eaten, and how much of the day
                // each total covers when not every food recorded it.
                NutrientDetailsText.dayRows(allEntries.forDate(today)).forEach { StatRow(it.label, it.value) }
            }
        }
    }

    val workoutsSection: @Composable () -> Unit = rememberMovablePart {
        Column {
            Text(text = stringResource(R.string.dash_last7_workouts), style = MaterialTheme.typography.titleMedium, color = dclAccentText())

            Spacer(modifier = Modifier.height(12.dp))

            Card(modifier = Modifier.fillMaxWidth(), border = dclCardBorder()) {
                Column(modifier = Modifier.padding(16.dp)) {
                    StatRow(stringResource(R.string.dash_workouts), "${weekSessions.size}")
                    StatRow(
                        stringResource(R.string.dash_total_volume),
                        if (weekVolume > 0) stringResource(R.string.lb_value, "${weekVolume.roundToInt()}") else "-"
                    )
                    StatRow(stringResource(R.string.dash_total_sets), "${weekSessions.sumOf { it.setCount }}")

                    Spacer(modifier = Modifier.height(16.dp))

                    LineChart(
                        series = listOf(
                            ChartSeries(
                                stringResource(R.string.dash_top_weight),
                                ChartColors.Weight,
                                week.map { day -> topWeight(allSessions, day) }
                            ),
                            ChartSeries(
                                stringResource(R.string.field_reps),
                                ChartColors.Reps,
                                week.map { day -> totalReps(allSessions, day) }
                            ),
                            ChartSeries(
                                stringResource(R.string.field_sets),
                                ChartColors.Sets,
                                week.map { day -> totalSets(allSessions, day) }
                            )
                        ),
                        labels = shortLabels
                    )
                }
            }
        }
    }

    val progressionSection: @Composable () -> Unit = rememberMovablePart {
        Column {
            Text(text = stringResource(R.string.dash_exercise_progression), style = MaterialTheme.typography.titleMedium, color = dclAccentText())

            // Read at composition rather than held in state: the focus is changed on
            // the Train tab, and coming back here recomposes, which is when this card
            // should pick the change up. The browser behaves the same way -- the
            // chart is on Home and re-renders when Home is next drawn.
            val focus = settings.focus

            Spacer(modifier = Modifier.height(12.dp))

            if (exerciseOptions.isEmpty()) {
                Card(modifier = Modifier.fillMaxWidth(), border = dclCardBorder()) {
                    Text(
                        text = stringResource(R.string.dash_log_to_chart),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(16.dp)
                    )
                }
            } else {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState())
                ) {
                    exerciseOptions.forEach { option ->
                        FilterChip(
                            selected = option.matchKey == selectedExercise,
                            onClick = { selectedExercise = option.matchKey },
                            label = { Text(option.displayName) }
                        )
                    }
                }

                Spacer(modifier = Modifier.height(12.dp))

                val chosen = exerciseOptions.firstOrNull { it.matchKey == selectedExercise }
                if (chosen != null) {
                    val history = allSessions.historyFor(chosen.name, chosen.equipment).takeLast(10)

                    Card(modifier = Modifier.fillMaxWidth(), border = dclCardBorder()) {
                        Column(modifier = Modifier.padding(16.dp)) {
                            Text(
                                text = chosen.displayName,
                                style = MaterialTheme.typography.titleMedium
                            )
                            Spacer(modifier = Modifier.height(8.dp))

                            val best = history.mapNotNull { it.second.topWeightLb() }.maxOrNull()
                            val latest = history.lastOrNull()?.second?.topWeightLb()
                            val bestE1rm = history.mapNotNull { it.second.estimatedOneRepMax() }.maxOrNull()

                            StatRow(stringResource(R.string.dash_sessions), "${history.size}")

                            /* Which numbers matter depends on what you train for, and
                             * this card used to answer "top weight and estimated 1RM"
                             * for everyone — so a Hyrox or endurance user got two
                             * dashes and a flat line.
                             *
                             * LineChart scales every series against ONE shared maximum
                             * AND prints that maximum as the axis label, so a mode may
                             * only plot series sharing a unit. Pounds against pounds is
                             * fine; metres against minutes would pin the minutes to the
                             * baseline under a number that describes neither. Where
                             * nothing comparable exists, one series is the honest
                             * answer. */
                            val series = when (focus.chart) {
                                FocusChart.VOLUME -> {
                                    val volumes = history.map { it.second.volumeLb }.filter { it > 0 }
                                    StatRow(stringResource(R.string.dash_best_volume), volumes.maxOrNull()?.let { stringResource(R.string.lb_value, "${it.roundToInt()}") } ?: "-")
                                    StatRow(stringResource(R.string.dash_most_recent), volumes.lastOrNull()?.let { stringResource(R.string.lb_value, "${it.roundToInt()}") } ?: "-")
                                    StatRow(stringResource(R.string.dash_best_weight), best?.let { stringResource(R.string.lb_value, "${it.roundToInt()}") } ?: "-")
                                    listOf(
                                        ChartSeries(
                                            stringResource(R.string.dash_volume_lb),
                                            ChartColors.Fat,
                                            history.map { it.second.volumeLb.takeIf { v -> v > 0 }?.toFloat() }
                                        )
                                    )
                                }

                                FocusChart.WORK -> {
                                    val times = history.map { it.second.totalSeconds() }.filter { it > 0 }
                                    StatRow(stringResource(R.string.dash_longest), times.maxOrNull()?.let { clockLabel(it) } ?: "-")
                                    StatRow(stringResource(R.string.dash_most_recent), times.lastOrNull()?.let { clockLabel(it) } ?: "-")
                                    StatRow(stringResource(R.string.dash_total_reps), history.sumOf { it.second.totalReps() }.takeIf { it > 0 }?.toString() ?: "-")
                                    listOf(
                                        ChartSeries(
                                            stringResource(R.string.dash_working_time),
                                            ChartColors.Fiber,
                                            history.map { it.second.totalSeconds().takeIf { v -> v > 0 }?.let { v -> v / 60f } }
                                        )
                                    )
                                }

                                FocusChart.PACE -> {
                                    val metres = history.map { it.second.totalMetres() }.filter { it > 0 }
                                    val times = history.map { it.second.totalSeconds() }.filter { it > 0 }
                                    StatRow(stringResource(R.string.dash_furthest), metres.maxOrNull()?.let { distanceLabel(it) } ?: "-")
                                    StatRow(stringResource(R.string.dash_most_recent), metres.lastOrNull()?.let { distanceLabel(it) } ?: "-")
                                    StatRow(stringResource(R.string.dash_longest), times.maxOrNull()?.let { clockLabel(it) } ?: "-")
                                    listOf(
                                        ChartSeries(
                                            stringResource(R.string.dash_distance_km),
                                            ChartColors.Protein,
                                            history.map { it.second.totalMetres().takeIf { v -> v > 0 }?.let { v -> v.toFloat() / 1000f } }
                                        )
                                    )
                                }

                                FocusChart.STRENGTH -> {
                                    StatRow(stringResource(R.string.dash_best_weight), best?.let { stringResource(R.string.lb_value, "${it.roundToInt()}") } ?: "-")
                                    StatRow(stringResource(R.string.dash_most_recent), latest?.let { stringResource(R.string.lb_value, "${it.roundToInt()}") } ?: "-")
                                    StatRow(stringResource(R.string.dash_best_e1rm), bestE1rm?.let { stringResource(R.string.lb_value, "${it.roundToInt()}") } ?: "-")
                                    listOf(
                                        ChartSeries(
                                            stringResource(R.string.dash_top_weight),
                                            ChartColors.Weight,
                                            history.map { it.second.topWeightLb()?.toFloat() }
                                        ),
                                        ChartSeries(
                                            stringResource(R.string.dash_e1rm),
                                            ChartColors.Carbs,
                                            history.map { it.second.estimatedOneRepMax()?.toFloat() }
                                        )
                                    )
                                }
                            }

                            Spacer(modifier = Modifier.height(16.dp))

                            // Plotted per session, not per calendar day — an exercise
                            // trained twice a week would otherwise be mostly gaps.
                            LineChart(
                                series = series,
                                labels = history.map { shortLabel(it.first) }
                            )

                            /* Left and right, for a lift that is logged per side.
                             *
                             * Its own chart, below the one above rather than mixed
                             * into it: the chart above is this lift as a whole, both
                             * limbs' work together, and averaging the two sides into
                             * one line is exactly what hides the thing being looked
                             * for — the way one line once merged a cable pulldown
                             * with a machine pulldown. Two-sided lifts never reach
                             * this branch and are unchanged.
                             *
                             * Tracked and shown, never targeted: a number, which way
                             * it is going, and nothing else. No threshold, no colour,
                             * no advice. */
                            if (SideBalance.hasPerSideHistory(history)) {
                                val sideSessions = SideBalance.sessions(history)
                                val imbalance = SideBalance.lines(sideSessions)

                                Spacer(modifier = Modifier.height(20.dp))
                                Text(
                                    text = stringResource(R.string.dash_left_right),
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Spacer(modifier = Modifier.height(8.dp))
                                // Coach web's words, shared by all six apps. Under
                                // three sessions a side the headline is a dash and
                                // the line below says what is missing, rather than
                                // print a number one heavy day decided.
                                StatRow(stringResource(R.string.dash_imbalance), imbalance.headline)
                                Text(
                                    text = imbalance.detail,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                // Below three a side the line above already
                                // counts each side ("2 left, 2 right so far"),
                                // so the row would say it twice.
                                if (SideBalance.imbalance(sideSessions) != null) {
                                    StatRow(
                                        stringResource(R.string.dash_sessions_each),
                                        stringResource(
                                            R.string.dash_sessions_each_value,
                                            sideSessions.count { it.leftE1rm != null },
                                            sideSessions.count { it.rightE1rm != null }
                                        )
                                    )
                                }
                                Spacer(modifier = Modifier.height(8.dp))
                                LineChart(
                                    series = listOf(
                                        ChartSeries(
                                            stringResource(R.string.dash_left_e1rm),
                                            ChartColors.Weight,
                                            sideSessions.map { it.leftE1rm?.toFloat() }
                                        ),
                                        ChartSeries(
                                            stringResource(R.string.dash_right_e1rm),
                                            ChartColors.Carbs,
                                            sideSessions.map { it.rightE1rm?.toFloat() }
                                        )
                                    ),
                                    labels = history.map { shortLabel(it.first) }
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    val fuelingSection: @Composable () -> Unit = rememberMovablePart {
        Column {
            Text(text = stringResource(R.string.dash_last7_fueling), style = MaterialTheme.typography.titleMedium, color = dclAccentText())

            Spacer(modifier = Modifier.height(12.dp))

            Card(modifier = Modifier.fillMaxWidth(), border = dclCardBorder()) {
                Column(modifier = Modifier.padding(16.dp)) {
                    StatRow(stringResource(R.string.dash_days_logged), stringResource(R.string.dash_n_of_7, daysLogged))
                    // Averaged over days actually logged, not over seven — otherwise
                    // skipping a day looks like eating less rather than not tracking.
                    StatRow(
                        stringResource(R.string.dash_avg_calories),
                        if (daysLogged == 0) "-" else stringResource(R.string.kcal_value, "${weekCalories / daysLogged}")
                    )

                    Spacer(modifier = Modifier.height(16.dp))

                    Text(
                        text = stringResource(R.string.nutrient_calories),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    LineChart(
                        series = listOf(
                            ChartSeries(
                                stringResource(R.string.nutrient_calories),
                                ChartColors.Calories,
                                week.map { day -> dayValue(allEntries, day) { it.calories.toFloat() } }
                            )
                        ),
                        labels = shortLabels
                    )

                    Spacer(modifier = Modifier.height(20.dp))

                    // Macros get their own chart: on a shared axis with calories,
                    // fibre would sit flat on the floor and tell you nothing.
                    Text(
                        text = stringResource(R.string.dash_macros_g),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    LineChart(
                        series = listOf(
                            ChartSeries(
                                stringResource(R.string.nutrient_protein),
                                ChartColors.Protein,
                                week.map { day -> dayValue(allEntries, day) { it.proteinG.toFloat() } }
                            ),
                            ChartSeries(
                                stringResource(R.string.nutrient_carbs),
                                ChartColors.Carbs,
                                week.map { day -> dayValue(allEntries, day) { it.carbsG.toFloat() } }
                            ),
                            ChartSeries(
                                stringResource(R.string.nutrient_fat),
                                ChartColors.Fat,
                                week.map { day -> dayValue(allEntries, day) { it.fatG.toFloat() } }
                            ),
                            ChartSeries(
                                stringResource(R.string.nutrient_fiber),
                                ChartColors.Fiber,
                                week.map { day -> dayValue(allEntries, day) { it.fiberG.toFloat() } }
                            )
                        ),
                        labels = shortLabels
                    )
                }
            }
        }
    }

    val servingCard: @Composable () -> Unit = rememberMovablePart {
        Card(modifier = Modifier.fillMaxWidth(), border = dclCardBorder()) {
            Column(modifier = Modifier.padding(16.dp)) {
                Text(
                    text = stringResource(R.string.dash_serving_size),
                    style = MaterialTheme.typography.titleMedium,
                    color = dclAccentText()
                )
                Spacer(modifier = Modifier.height(8.dp))
                ChipRow(
                    options = ServingUnit.entries,
                    selected = servingUnit,
                    label = { it.abbreviation },
                    onSelect = {
                        servingUnit = it
                        settings.servingUnit = it
                    }
                )
            }
        }
    }

    val appearanceCard: @Composable () -> Unit = rememberMovablePart {
        Card(modifier = Modifier.fillMaxWidth(), border = dclCardBorder()) {
            Column(modifier = Modifier.padding(16.dp)) {
                Text(
                    text = stringResource(R.string.dash_appearance),
                    style = MaterialTheme.typography.titleMedium,
                    color = dclAccentText()
                )
                Spacer(modifier = Modifier.height(8.dp))
                ChipRow(
                    options = AppAppearance.entries,
                    selected = appearance,
                    label = { it.label },
                    onSelect = { appearanceStore.set(it) }
                )
                Text(
                    text = stringResource(R.string.dash_appearance_note),
                    style = MaterialTheme.typography.bodySmall
                )
                LanguageRow()
            }
        }
    }

    val coachCard: @Composable () -> Unit = rememberMovablePart {
        CoachCard(goal = goal, sessions = allSessions, entries = allEntries, outdoor = outdoorActivities)
    }

    val backupCard: @Composable () -> Unit = rememberMovablePart {
        BackupCard(onRestored = onRestored)
    }

    val watchCard: @Composable () -> Unit = rememberMovablePart {
        WatchCard()
    }

    val trainingSettingsCard: @Composable () -> Unit = rememberMovablePart {
        TrainingSettingsCard()
    }

    val heartRateCard: @Composable () -> Unit = rememberMovablePart {
        HeartRateSettingsCard()
    }

    val mapsCard: @Composable () -> Unit = rememberMovablePart {
        MapsSettingsCard(outdoor = outdoorActivities)
    }

    if (showingStepGoalEditor) {
        StepGoalDialog(
            initial = stepGoal,
            onSave = { value ->
                stepGoal = value
                settings.stepGoal = value
                showingStepGoalEditor = false
            },
            onDismiss = { showingStepGoalEditor = false }
        )
    }

    MeasuredPane(modifier = modifier.fillMaxSize()) { paneWidth ->
        val columns = AdaptiveLayout.homeColumns(AdaptiveLayout.contentWidth(paneWidth))
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = AdaptiveLayout.sideGutter(paneWidth).dp, vertical = 16.dp)
        ) {
            Text(
                text = "LIFT",
                style = MaterialTheme.typography.headlineMedium,
                color = dclAccentText()
            )

            Spacer(modifier = Modifier.height(16.dp))

            Text(text = stringResource(R.string.common_today), style = MaterialTheme.typography.titleMedium, color = dclAccentText())

            Spacer(modifier = Modifier.height(16.dp))

            if (columns == 1) {
                goalCard()
                Spacer(modifier = Modifier.height(16.dp))
                stepsCard()
                Spacer(modifier = Modifier.height(16.dp))
                trainingCard()
                Spacer(modifier = Modifier.height(16.dp))
                bodyWeightCard()
                Spacer(modifier = Modifier.height(16.dp))
                fuelCard()
                Spacer(modifier = Modifier.height(24.dp))
                workoutsSection()
                Spacer(modifier = Modifier.height(24.dp))
                progressionSection()
                Spacer(modifier = Modifier.height(24.dp))
                fuelingSection()
                Spacer(modifier = Modifier.height(16.dp))
                coachCard()
                Spacer(modifier = Modifier.height(16.dp))
                watchCard()
                Spacer(modifier = Modifier.height(16.dp))
                trainingSettingsCard()
                Spacer(modifier = Modifier.height(16.dp))
                heartRateCard()
                Spacer(modifier = Modifier.height(16.dp))
                mapsCard()
                Spacer(modifier = Modifier.height(16.dp))
                servingCard()
                Spacer(modifier = Modifier.height(16.dp))
                appearanceCard()
                Spacer(modifier = Modifier.height(16.dp))
                backupCard()
            } else {
                MasonryColumns(columns = columns) {
                    goalCard()
                    stepsCard()
                    trainingCard()
                    bodyWeightCard()
                    fuelCard()
                }
                Spacer(modifier = Modifier.height(24.dp))
                MasonryColumns(columns = columns, verticalGap = 24.dp) {
                    workoutsSection()
                    progressionSection()
                    fuelingSection()
                    coachCard()
                    watchCard()
                    trainingSettingsCard()
                    heartRateCard()
                    mapsCard()
                    servingCard()
                    appearanceCard()
                    backupCard()
                }
            }

            if (goal != null) {
                Spacer(modifier = Modifier.height(24.dp))
                OutlinedButton(
                    onClick = onOpenCalculator,
                    modifier = if (columns == 1) Modifier.fillMaxWidth()
                    else Modifier.align(Alignment.CenterHorizontally)
                        .widthIn(max = AdaptiveLayout.MAX_WIDE_BUTTON_DP.dp).fillMaxWidth(),
                    colors = dclOutlinedButtonColors()
                ) {
                    Text(stringResource(R.string.dash_recalculate))
                }
            }

            Spacer(modifier = Modifier.height(32.dp))
        }
    }
}

/* ---------- series builders ---------- */

/** Null when nothing was logged, so the chart shows a gap rather than a zero. */
private fun dayValue(
    entries: List<FoodEntry>,
    day: String,
    pick: (com.dugcanlift.macrocalc.data.DayTotals) -> Float
): Float? {
    val forDay = entries.forDate(day)
    if (forDay.isEmpty()) return null
    return pick(forDay.totals())
}

private fun topWeight(sessions: List<WorkoutSession>, day: String): Float? {
    val forDay = sessions.sessionsForDate(day)
    if (forDay.isEmpty()) return null
    return forDay.flatMap { it.exercises }.flatMap { it.sets }
        .mapNotNull { it.weightLb }.maxOrNull()?.toFloat() ?: 0f
}

private fun totalReps(sessions: List<WorkoutSession>, day: String): Float? {
    val forDay = sessions.sessionsForDate(day)
    if (forDay.isEmpty()) return null
    return forDay.flatMap { it.exercises }.flatMap { it.sets }
        .sumOf { it.reps ?: 0 }.toFloat()
}

private fun totalSets(sessions: List<WorkoutSession>, day: String): Float? {
    val forDay = sessions.sessionsForDate(day)
    if (forDay.isEmpty()) return null
    return forDay.sumOf { it.setCount }.toFloat()
}

/* ---------- small pieces ---------- */

@Composable
private fun StepGoalDialog(initial: Int, onSave: (Int) -> Unit, onDismiss: () -> Unit) {
    var text by remember { mutableStateOf(initial.toString()) }
    val value = text.toIntOrNull()

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.dash_step_goal)) },
        text = {
            OutlinedTextField(
                value = text,
                onValueChange = { text = it },
                label = { Text(stringResource(R.string.dash_steps_per_day)) },
                singleLine = true,
                colors = dclTextFieldColors()
            )
        },
        confirmButton = {
            TextButton(onClick = { value?.let(onSave) }, enabled = value != null && value > 0, colors = dclTextButtonColors()) {
                Text(stringResource(R.string.common_save))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss, colors = dclTextButtonColors()) { Text(stringResource(R.string.common_cancel)) }
        }
    )
}

@Composable
private fun StatRow(label: String, value: String) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 6.dp),
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(text = label, style = MaterialTheme.typography.bodyLarge)
        Text(text = value, style = MaterialTheme.typography.bodyLarge)
    }
}

/* ---------- dates ---------- */

private fun lastSevenDays(): List<String> {
    val format = SimpleDateFormat("yyyy-MM-dd", Locale.US)
    val calendar = Calendar.getInstance()
    calendar.time = Date()
    return (0 until 7).map {
        val key = format.format(calendar.time)
        calendar.add(Calendar.DAY_OF_YEAR, -1)
        key
    }
}

private fun shortLabel(key: String): String = try {
    val parsed = SimpleDateFormat("yyyy-MM-dd", Locale.US).parse(key)
    if (parsed != null) L10n.dateFormat("MMM d", "MMMd").format(parsed) else key
} catch (e: Exception) {
    key
}

/**
 * What the Steps card says before LIFT asks Health Connect for anything: what it
 * reads, why, and where the steps go. Home opens the steps permission sheet
 * only from this button; Send to Coach's steps choice is the one other place.
 */
@Composable
internal fun StepsAccessExplanation(onConnect: () -> Unit) {
    Column {
        Spacer(modifier = Modifier.height(8.dp))
        Text(
            text = STEPS_ACCESS_EXPLANATION,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Spacer(modifier = Modifier.height(8.dp))
        OutlinedButton(onClick = onConnect, colors = dclOutlinedButtonColors()) { Text(stringResource(R.string.dash_read_steps)) }
    }
}

internal val STEPS_ACCESS_EXPLANATION: String get() = L10n.s(R.string.dash_steps_explanation)

/**
 * Language, under Appearance: opens the system's own per-app language screen, where Android 13 and
 * later let LIFT be in Spanish while the phone stays in English. Not shown before Android 13, which
 * has no such screen.
 */
@Composable
private fun LanguageRow() {
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) return
    val context = LocalContext.current
    Spacer(modifier = Modifier.height(12.dp))
    Text(text = stringResource(R.string.dash_language), style = MaterialTheme.typography.bodyLarge)
    Text(text = stringResource(R.string.dash_language_note), style = MaterialTheme.typography.bodySmall)
    TextButton(
        onClick = {
            val intent = Intent(Settings.ACTION_APP_LOCALE_SETTINGS, Uri.fromParts("package", context.packageName, null))
            runCatching { context.startActivity(intent) }
        },
        colors = dclTextButtonColors()
    ) { Text(stringResource(R.string.dash_language_choose)) }
}
