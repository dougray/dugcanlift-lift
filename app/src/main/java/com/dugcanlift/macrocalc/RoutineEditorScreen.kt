package com.dugcanlift.macrocalc

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Card
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.dugcanlift.macrocalc.data.EffortDisplay
import com.dugcanlift.macrocalc.data.LoggedExercise
import com.dugcanlift.macrocalc.data.Routine
import com.dugcanlift.macrocalc.data.RoutineEditing
import com.dugcanlift.macrocalc.data.RoutineExercise
import com.dugcanlift.macrocalc.data.ScheduledSession
import com.dugcanlift.macrocalc.data.SetTypes
import com.dugcanlift.macrocalc.ui.theme.dclAccentText
import com.dugcanlift.macrocalc.ui.theme.dclCardBorder
import com.dugcanlift.macrocalc.ui.theme.dclOutlinedButtonColors
import com.dugcanlift.macrocalc.ui.theme.dclTextButtonColors
import androidx.compose.ui.res.stringResource

/**
 * The smallest routine editor (LIFT superproject spec
 * `2026-12-02-train-from-alpha-progression-design.md`, item 28): the name, the exercises in order,
 * "Add exercise" (the Add Exercise picker) and per exercise "Remove", and each exercise's targets --
 * sets, reps, weight, RPE (or RIR, through [EffortDisplay]), time and distance. Blank stays blank,
 * never 0. "Superset with next" and drop / rest-pause keep their own controls here. "Done" saves;
 * there is no separate save. The rules are [RoutineEditing]. Never offered for a coach's routine.
 */
@Composable
fun RoutineEditorDialog(
    routine: Routine,
    known: List<LoggedExercise>,
    equipmentOptions: List<String>,
    onDone: (Routine) -> Unit,
    onDismiss: () -> Unit
) {
    var draft by remember(routine.id) { mutableStateOf(routine) }
    var name by rememberSaveable(routine.id) { mutableStateOf(routine.name) }
    var adding by rememberSaveable(routine.id) { mutableStateOf(false) }

    FullScreen(
        title = routine.name,
        onDismiss = onDismiss,
        trailing = {
            TextButton(onClick = { onDone(RoutineEditing.renamed(draft, name)) }, colors = dclTextButtonColors()) {
                Text(RoutineEditing.DONE)
            }
        }
    ) {
        NameField(value = name, onValueChange = { name = it }, label = stringResource(R.string.routine_name))
        val labels = SetTypes.labels(draft.exercises.map { it.group })
        draft.exercises.forEachIndexed { index, exercise ->
            Spacer(modifier = Modifier.height(12.dp))
            Card(modifier = Modifier.fillMaxWidth(), border = dclCardBorder()) {
                Column(modifier = Modifier.padding(12.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            text = SetTypes.heading(exercise.displayName, labels[index]),
                            style = MaterialTheme.typography.titleMedium,
                            modifier = Modifier.weight(1f)
                        )
                        TextButton(
                            onClick = { draft = RoutineEditing.removing(draft, exercise.id) },
                            colors = dclTextButtonColors()
                        ) { Text(stringResource(R.string.common_remove)) }
                    }
                    TargetFields(exercise) { draft = RoutineEditing.replacing(draft, it) }
                    SetTypeControls(draft, index) { draft = it }
                }
            }
        }
        Spacer(modifier = Modifier.height(12.dp))
        if (adding) {
            ExercisePickerPanel(
                known = known,
                equipmentOptions = equipmentOptions,
                onAdd = { exerciseName, equipment ->
                    draft = RoutineEditing.adding(draft, exerciseName, equipment)
                    adding = false
                },
                onCancel = { adding = false }
            )
        } else {
            OutlinedButton(onClick = { adding = true }, colors = dclOutlinedButtonColors()) { Text(stringResource(R.string.train_add_exercise)) }
        }
    }
}

/** One exercise's targets, typed: blank is "not set" and stays blank. Sets is never blanked. */
@Composable
private fun TargetFields(exercise: RoutineExercise, onChange: (RoutineExercise) -> Unit) {
    var sets by remember(exercise.id) { mutableStateOf(exercise.targetSets.toString()) }
    var reps by remember(exercise.id) { mutableStateOf(exercise.targetReps?.toString() ?: "") }
    var weight by remember(exercise.id) { mutableStateOf(exercise.targetWeightLb?.let { PlateText(it) } ?: "") }
    var rpe by remember(exercise.id) { mutableStateOf(exercise.targetRpe?.let { EffortDisplay.fieldText(it) } ?: "") }
    var time by remember(exercise.id) { mutableStateOf(exercise.targetDurationSec?.toString() ?: "") }
    var distance by remember(exercise.id) { mutableStateOf(exercise.targetDistanceMeters?.let { PlateText(it) } ?: "") }
    // The latest exercise, so a field writes over the others' newest values, not the first ones.
    val current by androidx.compose.runtime.rememberUpdatedState(exercise)

    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Box(modifier = Modifier.weight(1f)) {
                NumberField(value = sets, onValueChange = { text ->
                    sets = text
                    RoutineEditing.wholeOrNull(text)?.let { onChange(current.withTargetSets(it)) }
                }, label = stringResource(R.string.field_sets))
            }
            Box(modifier = Modifier.weight(1f)) {
                NumberField(value = reps, onValueChange = { text ->
                    reps = text
                    onChange(current.copy(targetReps = RoutineEditing.wholeOrNull(text)))
                }, label = stringResource(R.string.field_reps))
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Box(modifier = Modifier.weight(1f)) {
                NumberField(value = weight, onValueChange = { text ->
                    weight = text
                    onChange(current.copy(targetWeightLb = RoutineEditing.decimalOrNull(text)))
                }, label = stringResource(R.string.field_weight_lb))
            }
            Box(modifier = Modifier.weight(1f)) {
                NumberField(value = rpe, onValueChange = { text ->
                    rpe = text
                    onChange(current.copy(targetRpe = EffortDisplay.toStored(text)?.takeIf { text.isNotBlank() }))
                }, label = EffortDisplay.label())
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Box(modifier = Modifier.weight(1f)) {
                NumberField(value = time, onValueChange = { text ->
                    time = text
                    onChange(current.copy(targetDurationSec = RoutineEditing.wholeOrNull(text)))
                }, label = stringResource(R.string.field_time_s))
            }
            Box(modifier = Modifier.weight(1f)) {
                NumberField(value = distance, onValueChange = { text ->
                    distance = text
                    onChange(current.copy(targetDistanceMeters = RoutineEditing.decimalOrNull(text)))
                }, label = stringResource(R.string.field_distance_m))
            }
        }
    }
}

private fun PlateText(value: Double): String = com.dugcanlift.macrocalc.data.PlateMath.text(value)

/**
 * Arrange (item 28): a folder's routines as sections of exercises. Each exercise has a menu, "Move
 * up" / "Move down" / "Move to Pull", for every hand and for TalkBack; a moved exercise leaves its
 * superset and both routines are regrouped. A routine a coach booked is shown marked "From your
 * coach" and moves nothing in or out. "Copy a routine in" lists every routine in other folders and
 * copies the one tapped into this folder. "Done" saves.
 */
@Composable
fun ArrangeDialog(
    folder: String,
    all: List<Routine>,
    bookings: List<ScheduledSession>,
    onDone: (changed: List<Routine>) -> Unit,
    onDismiss: () -> Unit
) {
    val original = remember(folder) { all.filter { it.folder.trim().equals(folder.trim(), ignoreCase = true) } }
    var routines by remember(folder) { mutableStateOf(original) }
    var copying by rememberSaveable(folder) { mutableStateOf(false) }

    FullScreen(
        title = folder.ifBlank { stringResource(R.string.train_routines) },
        onDismiss = onDismiss,
        trailing = {
            TextButton(
                onClick = { onDone(routines.filter { r -> original.none { it == r } }) },
                colors = dclTextButtonColors()
            ) { Text(RoutineEditing.DONE) }
        }
    ) {
        routines.forEach { routine ->
            val coach = RoutineEditing.isCoachBooked(routine, bookings)
            Spacer(modifier = Modifier.height(12.dp))
            Text(routine.name, style = MaterialTheme.typography.titleMedium)
            if (coach) {
                Text(RoutineEditing.FROM_YOUR_COACH, style = MaterialTheme.typography.labelLarge, color = dclAccentText())
            }
            val others = routines.filter { it.id != routine.id && !RoutineEditing.isCoachBooked(it, bookings) }
            routine.exercises.forEachIndexed { index, exercise ->
                var menu by remember(exercise.id) { mutableStateOf(false) }
                Box {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable(enabled = !coach, onClickLabel = stringResource(R.string.routine_move)) { menu = true }
                            .padding(vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(exercise.displayName, modifier = Modifier.weight(1f))
                        if (!coach) Text(stringResource(R.string.routine_move), color = dclAccentText(), style = MaterialTheme.typography.labelLarge)
                    }
                    DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                        if (index > 0) DropdownMenuItem(text = { Text(stringResource(R.string.routine_move_up)) }, onClick = {
                            menu = false
                            routines = routines.map { if (it.id == routine.id) RoutineEditing.moving(it, exercise.id, -1) else it }
                        })
                        if (index < routine.exercises.size - 1) DropdownMenuItem(text = { Text(stringResource(R.string.routine_move_down)) }, onClick = {
                            menu = false
                            routines = routines.map { if (it.id == routine.id) RoutineEditing.moving(it, exercise.id, 1) else it }
                        })
                        others.forEach { target ->
                            DropdownMenuItem(text = { Text(RoutineEditing.moveToLabel(target)) }, onClick = {
                                menu = false
                                RoutineEditing.movingTo(routine, target, exercise.id)?.let { (from, to) ->
                                    routines = routines.map { r -> if (r.id == from.id) from else if (r.id == to.id) to else r }
                                }
                            })
                        }
                    }
                }
                HorizontalDivider()
            }
        }
        Spacer(modifier = Modifier.height(16.dp))
        val copyable = RoutineEditing.copyable(all, folder)
        if (copyable.isNotEmpty()) {
            TextButton(onClick = { copying = !copying }, colors = dclTextButtonColors()) { Text(RoutineEditing.COPY_IN) }
            if (copying) {
                copyable.forEach { source ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable {
                                routines = routines + RoutineEditing.copyInto(source, folder, routines)
                                copying = false
                            }
                            .padding(vertical = 10.dp)
                    ) {
                        Text(source.name, modifier = Modifier.weight(1f))
                        Text(
                            source.folder.ifBlank { stringResource(R.string.routine_no_folder) },
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            style = MaterialTheme.typography.bodyMedium
                        )
                    }
                    HorizontalDivider()
                }
            }
        }
    }
}

/** A full-screen sheet: Cancel, the title, one action, and a scrolling column. */
@Composable
private fun FullScreen(
    title: String,
    onDismiss: () -> Unit,
    trailing: @Composable () -> Unit,
    content: @Composable () -> Unit
) {
    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Surface(modifier = Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
            Column(modifier = Modifier.fillMaxSize()) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 4.dp, vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    TextButton(onClick = onDismiss, colors = dclTextButtonColors()) { Text(stringResource(R.string.common_cancel)) }
                    Text(
                        title,
                        style = MaterialTheme.typography.titleMedium,
                        modifier = Modifier.weight(1f),
                        textAlign = TextAlign.Center
                    )
                    trailing()
                }
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .verticalScroll(rememberScrollState())
                        .padding(16.dp)
                        .widthIn(max = 720.dp)
                ) { content() }
            }
        }
    }
}
