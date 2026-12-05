package com.dugcanlift.macrocalc

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material3.Card
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.OutlinedTextField
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.KeyboardType
import com.dugcanlift.macrocalc.data.BarKind
import com.dugcanlift.macrocalc.data.EffortDisplay
import com.dugcanlift.macrocalc.data.Gym
import com.dugcanlift.macrocalc.data.Gyms
import com.dugcanlift.macrocalc.data.LighterWeek
import com.dugcanlift.macrocalc.data.WarmupSuggestion
import androidx.compose.material3.AlertDialog
import com.dugcanlift.macrocalc.data.MyEquipment
import com.dugcanlift.macrocalc.data.PlateMath
import com.dugcanlift.macrocalc.data.PlateSetup
import com.dugcanlift.macrocalc.data.RestBetweenSets
import com.dugcanlift.macrocalc.data.RestCountdown
import com.dugcanlift.macrocalc.data.normalizeDecimalInput
import com.dugcanlift.macrocalc.ui.theme.dclTextFieldColors
import com.dugcanlift.macrocalc.data.ProgressionRule
import com.dugcanlift.macrocalc.data.SettingsStore
import com.dugcanlift.macrocalc.ui.theme.dclAccentText
import com.dugcanlift.macrocalc.ui.theme.dclCardBorder
import com.dugcanlift.macrocalc.ui.theme.dclTextButtonColors
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.res.pluralStringResource

/**
 * Home's training settings: "Suggest the next weight" ([ProgressionRule]) and My equipment
 * ([MyEquipment]), a switch per kind of equipment in the bundled exercise data -- LIFT iPhone's
 * Settings → Training, as a card beside Serving Size and Appearance, which is where this build keeps
 * its settings. The equipment list opens from its own button, so twelve switches are not a standing
 * part of Home.
 */
@Composable
fun TrainingSettingsCard() {
    val context = LocalContext.current
    val settings = remember { SettingsStore.get(context) }
    var suggests by remember { mutableStateOf(settings.suggestsNextWeight) }
    var suggestsLighter by remember { mutableStateOf(settings.suggestsLighterWeek) }
    var suggestsWarmups by remember { mutableStateOf(settings.suggestsWarmups) }
    var rir by remember { mutableStateOf(settings.showsEffortAsRir) }
    val live = remember { LiveSessionStore.get(context) }
    var restSeconds by remember { mutableStateOf(settings.restBetweenSetsStored ?: RestBetweenSets.DEFAULT_SECONDS) }
    var keepsScreenOn by remember { mutableStateOf(settings.keepsScreenOn) }

    Card(modifier = Modifier.fillMaxWidth(), border = dclCardBorder()) {
        Column(modifier = Modifier.padding(16.dp)) {
            Text(text = stringResource(R.string.ts_title), style = MaterialTheme.typography.titleMedium, color = dclAccentText())
            Spacer(modifier = Modifier.height(8.dp))
            SwitchRow(label = stringResource(R.string.ts_suggest_next), checked = suggests) {
                suggests = it
                settings.suggestsNextWeight = it
            }
            SwitchRow(label = LighterWeek.SETTINGS_LABEL, checked = suggestsLighter) {
                suggestsLighter = it
                settings.suggestsLighterWeek = it
            }
            Text(
                text = ProgressionRule.SETTINGS_TEXT,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(modifier = Modifier.height(12.dp))
            SwitchRow(label = stringResource(R.string.ts_suggest_warmups), checked = suggestsWarmups) {
                suggestsWarmups = it
                settings.suggestsWarmups = it
            }
            Text(
                text = WarmupSuggestion.SETTINGS_FOOTER,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(modifier = Modifier.height(12.dp))
            SwitchRow(label = stringResource(R.string.ts_rir), checked = rir) {
                rir = it
                settings.showsEffortAsRir = it
            }
            Text(
                text = EffortDisplay.SETTINGS_FOOTER,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            // The live session: LIFT iPhone's Settings › Training rows, in its order.
            Spacer(modifier = Modifier.height(12.dp))
            Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text(text = stringResource(R.string.ts_rest_between), style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f))
                TextButton(
                    onClick = {
                        restSeconds = (restSeconds - RestBetweenSets.STEP).coerceIn(RestBetweenSets.RANGE)
                        settings.restBetweenSetsStored = restSeconds
                    },
                    enabled = restSeconds > RestBetweenSets.RANGE.first,
                    colors = dclTextButtonColors(),
                    modifier = Modifier.semantics { contentDescription = L10n.s(R.string.rest_less_15) }
                ) { Text("−") }
                Text(text = RestCountdown.clock(restSeconds.toDouble()), style = MaterialTheme.typography.bodyLarge)
                TextButton(
                    onClick = {
                        restSeconds = (restSeconds + RestBetweenSets.STEP).coerceIn(RestBetweenSets.RANGE)
                        settings.restBetweenSetsStored = restSeconds
                    },
                    enabled = restSeconds < RestBetweenSets.RANGE.last,
                    colors = dclTextButtonColors(),
                    modifier = Modifier.semantics { contentDescription = L10n.s(R.string.rest_more_15) }
                ) { Text("+") }
            }
            SwitchRow(label = stringResource(R.string.ts_keep_screen_on), checked = keepsScreenOn) {
                keepsScreenOn = it
                live.setKeepsScreenOn(it)
            }
            Text(
                text = LIVE_SESSION_SETTINGS_TEXT,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            Spacer(modifier = Modifier.height(12.dp))
            GymsSettings(settings)
        }
    }
}

/**
 * Gyms (spec item 23): "Plates and bars" and "My equipment" became this. Each gym opens Equipment,
 * Plates and bars and Dumbbells; "Add a gym"; "Delete gym", not the last, after a confirmation.
 */
@Composable
internal fun GymsSettings(settings: SettingsStore, startOpen: String? = null) {
    var gyms by remember { mutableStateOf(settings.gyms) }
    var open by rememberSaveable { mutableStateOf(startOpen) }
    var deleting by remember { mutableStateOf<Gym?>(null) }
    fun save(updated: Gyms) {
        gyms = updated
        settings.gyms = updated
    }

    Text(text = stringResource(R.string.gyms_title), style = MaterialTheme.typography.bodyLarge)
    Text(
        text = stringResource(R.string.gyms_note),
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant
    )
    gyms.gyms.forEach { gym ->
        Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Column(modifier = Modifier.weight(1f)) {
                Text(text = gym.name, style = MaterialTheme.typography.bodyLarge)
                Text(
                    text = if (gym.id == gyms.current) stringResource(R.string.gyms_current) else "",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            TextButton(onClick = { open = if (open == gym.id) null else gym.id }, colors = dclTextButtonColors()) {
                Text(stringResource(if (open == gym.id) R.string.common_done else R.string.common_open), maxLines = 1)
            }
        }
        if (open == gym.id) {
            GymEditor(gym, onChange = { changed -> save(gyms.update(gym.id) { changed }) })
            if (gyms.canDelete(gym.id)) {
                TextButton(onClick = { deleting = gym }, colors = dclTextButtonColors()) { Text(stringResource(R.string.gyms_delete)) }
            }
        }
    }
    TextButton(onClick = {
        val updated = gyms.adding("")
        save(updated)
        open = updated.current
    }, colors = dclTextButtonColors()) { Text(stringResource(R.string.gyms_add)) }

    deleting?.let { gym ->
        AlertDialog(
            onDismissRequest = { deleting = null },
            title = { Text(Gyms.deleteQuestion(gym.name)) },
            text = { Text(Gyms.DELETE_TEXT) },
            confirmButton = {
                TextButton(onClick = {
                    save(gyms.deleting(gym.id))
                    if (open == gym.id) open = null
                    deleting = null
                }, colors = dclTextButtonColors()) { Text(stringResource(R.string.common_delete)) }
            },
            dismissButton = {
                TextButton(onClick = { deleting = null }, colors = dclTextButtonColors()) { Text(stringResource(R.string.common_cancel)) }
            }
        )
    }
}

@Composable
private fun GymEditor(gym: Gym, onChange: (Gym) -> Unit) {
    var name by remember(gym.id) { mutableStateOf(gym.name) }
    var showing by rememberSaveable(gym.id) { mutableStateOf<String?>(null) }
    Column(modifier = Modifier.fillMaxWidth().padding(start = 8.dp, bottom = 8.dp)) {
        OutlinedTextField(
            value = name,
            onValueChange = { input ->
                name = input
                input.trim().takeIf { it.isNotEmpty() }?.let { onChange(gym.copy(name = it)) }
            },
            label = { Text(stringResource(R.string.gyms_name)) },
            singleLine = true,
            colors = dclTextFieldColors(),
            modifier = Modifier.fillMaxWidth()
        )
        listOf("Equipment", "Plates and bars", "Dumbbells").forEach { section ->
            Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(text = stringResource(gymSectionLabel(section)), style = MaterialTheme.typography.bodyLarge)
                    val detail = when (section) {
                        "Equipment" -> if (gym.notOwned.isEmpty()) stringResource(R.string.gyms_all_of_it)
                            else stringResource(R.string.gyms_n_of_m, MyEquipment.kinds.count { it.id !in gym.notOwned }, MyEquipment.kinds.size)
                        "Dumbbells" -> if (gym.dumbbells.isEmpty()) stringResource(R.string.gyms_none)
                            else stringResource(
                                R.string.gyms_dumbbell_range,
                                PlateMath.text(gym.dumbbells.first()),
                                PlateMath.text(gym.dumbbells.last()),
                                pluralStringResource(R.plurals.count_pairs_always, gym.dumbbells.size, gym.dumbbells.size)
                            )
                        else -> ""
                    }
                    if (detail.isNotEmpty()) {
                        Text(
                            text = detail,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
                TextButton(onClick = { showing = if (showing == section) null else section }, colors = dclTextButtonColors()) {
                    Text(stringResource(if (showing == section) R.string.common_done else R.string.gyms_choose), maxLines = 1)
                }
            }
            if (showing == section) when (section) {
                "Equipment" -> {
                    MyEquipment.kinds.forEach { kind ->
                        SwitchRow(label = kind.displayName, checked = kind.id !in gym.notOwned) { owned ->
                            onChange(gym.copy(notOwned = if (owned) gym.notOwned - kind.id else gym.notOwned + kind.id))
                        }
                    }
                    Text(
                        text = MyEquipment.SETTINGS_FOOTER,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    if (gym.notOwned.isNotEmpty()) {
                        TextButton(onClick = { onChange(gym.copy(notOwned = emptySet())) }, colors = dclTextButtonColors()) {
                            Text(stringResource(R.string.gyms_have_all))
                        }
                    }
                }
                "Plates and bars" -> PlateSettings(gym.plates) { onChange(gym.copy(plates = it)) }
                else -> DumbbellSettings(gym) { onChange(gym.copy(dumbbells = it)) }
            }
        }
    }
}

/** The dumbbells owned, as weights typed in a list: "5, 10, 15". Kept sorted, once each. */
@Composable
private fun DumbbellSettings(gym: Gym, onChange: (List<Double>) -> Unit) {
    var text by remember(gym.id) { mutableStateOf(gym.dumbbells.joinToString(", ") { PlateMath.text(it) }) }
    OutlinedTextField(
        value = text,
        onValueChange = { input ->
            text = input
            onChange(Gyms.sortedWeights(input.split(',', ' ').mapNotNull { it.trim().toDoubleOrNull() }))
        },
        label = { Text(stringResource(R.string.gyms_dumbbells_lb)) },
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
        colors = dclTextFieldColors(),
        modifier = Modifier.fillMaxWidth()
    )
    Text(
        text = stringResource(R.string.gyms_dumbbells_note),
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant
    )
    TextButton(onClick = {
        text = Gyms.DEFAULT_DUMBBELLS_LB.joinToString(", ") { PlateMath.text(it) }
        onChange(Gyms.DEFAULT_DUMBBELLS_LB)
    }, colors = dclTextButtonColors()) { Text(stringResource(R.string.gyms_default_dumbbells)) }
}

/**
 * LIFT iPhone's Settings › Training footer, word for word but for its Apple Watch sentence: this
 * build's watch rests for its own default, not this setting.
 */
internal val LIVE_SESSION_SETTINGS_TEXT: String get() = L10n.s(R.string.ts_live_session_text)

/** The words for a gym's section; the section names themselves are keys. */
private fun gymSectionLabel(section: String): Int = when (section) {
    "Equipment" -> R.string.gyms_equipment
    "Plates and bars" -> R.string.gyms_plates_bars
    else -> R.string.gyms_dumbbells
}

/**
 * Plates and bars: what each bar weighs and which plates are on the rack, in pounds. LIFT iPhone's
 * `PlateSettingsView`, word for word.
 */
@Composable
private fun PlateSettings(setup: PlateSetup, onChange: (PlateSetup) -> Unit) {
    Column(modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp)) {
        Text(text = stringResource(R.string.plates_bars), style = MaterialTheme.typography.labelLarge)
        BarKind.entries.forEach { bar ->
            // Typed into local text, so a half-typed "4" is not stored as a 4 lb bar and re-shown.
            var text by remember(bar) { mutableStateOf(PlateMath.text(setup.barWeight(bar))) }
            Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text(text = bar.displayName, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f))
                OutlinedTextField(
                    value = text,
                    onValueChange = { input ->
                        text = normalizeDecimalInput(input)
                        text.toDoubleOrNull()?.takeIf { it.isFinite() }?.let { onChange(setup.withBar(bar, it)) }
                    },
                    singleLine = true,
                    suffix = { Text(stringResource(R.string.unit_lb)) },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    colors = dclTextFieldColors(),
                    modifier = Modifier.width(120.dp).semantics { contentDescription = L10n.s(R.string.plates_bar_weight_a11y, bar.displayName) }
                )
            }
            Spacer(modifier = Modifier.height(4.dp))
        }
        Text(
            text = stringResource(R.string.plates_bar_note),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Spacer(modifier = Modifier.height(8.dp))
        Text(text = stringResource(R.string.plates_plates), style = MaterialTheme.typography.labelLarge)
        setup.plates.forEach { plate ->
            Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(text = stringResource(R.string.plates_weight_lb, PlateMath.text(plate.weight)), style = MaterialTheme.typography.bodyLarge)
                    Text(
                        text = if (plate.pairs == 0) stringResource(R.string.gyms_none) else pluralStringResource(R.plurals.count_pairs, plate.pairs, plate.pairs),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                TextButton(
                    onClick = { onChange(setup.withPairs(plate.pairs - 1, plate.weight)) },
                    enabled = plate.pairs > 0,
                    colors = dclTextButtonColors(),
                    modifier = Modifier.semantics { contentDescription = L10n.s(R.string.plates_fewer_a11y, PlateMath.text(plate.weight)) }
                ) { Text("−") }
                TextButton(
                    onClick = { onChange(setup.withPairs(plate.pairs + 1, plate.weight)) },
                    enabled = plate.pairs < PlateSetup.MOST_PAIRS,
                    colors = dclTextButtonColors(),
                    modifier = Modifier.semantics { contentDescription = L10n.s(R.string.plates_more_a11y, PlateMath.text(plate.weight)) }
                ) { Text("+") }
            }
        }
        Text(
            text = stringResource(R.string.plates_pairs_note),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        TextButton(onClick = { onChange(PlateSetup.standard()) }, colors = dclTextButtonColors()) {
            Text(stringResource(R.string.plates_reset))
        }
    }
}

/** A label and its switch, the whole row the touch target. */
@Composable
internal fun SwitchRow(label: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .toggleable(value = checked, role = Role.Switch, onValueChange = onChange)
            .padding(vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(text = label, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f))
        // Null: the row is the control, so the switch does not take a second, separate tap target.
        Switch(checked = checked, onCheckedChange = null)
    }
}
