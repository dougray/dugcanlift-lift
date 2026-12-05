package com.dugcanlift.macrocalc

import com.dugcanlift.macrocalc.ui.theme.dclAccentText
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.health.connect.client.PermissionController
import com.dugcanlift.macrocalc.ui.theme.dclCardBorder
import com.dugcanlift.macrocalc.ui.theme.dclTextButtonColors
import com.dugcanlift.macrocalc.ui.theme.dclTextFieldColors
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.ui.unit.dp
import com.dugcanlift.macrocalc.data.CoachShare
import com.dugcanlift.macrocalc.data.CoachStore
import com.dugcanlift.macrocalc.data.FoodEntry
import com.dugcanlift.macrocalc.data.HealthConnectManager
import com.dugcanlift.macrocalc.data.OutdoorActivity
import com.dugcanlift.macrocalc.data.SettingsStore
import com.dugcanlift.macrocalc.data.WorkoutSession
import androidx.compose.ui.res.stringResource

/**
 * "Send to Coach" — one tap opens the email app with the whole thing written.
 *
 * The final Send is the mail app's, not this app's. Sending mail silently
 * would mean holding the person's mail credentials or standing up a server,
 * and neither belongs in a tracker that otherwise keeps everything on the
 * phone. Nothing has to be typed or attached, which is the part that matters.
 */
@Composable
fun CoachCard(
    goal: MacroResult?,
    sessions: List<WorkoutSession>,
    entries: List<FoodEntry>,
    outdoor: List<OutdoorActivity> = emptyList(),
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val store = remember { CoachStore.get(context) }
    val settings = remember { SettingsStore.get(context) }
    // Tape readings ride on their days as `tm` (SHARE-FORMAT "Tape measurements").
    val tape by remember { com.dugcanlift.macrocalc.data.TapeStore.get(context) }.days.collectAsState()

    var editing by remember { mutableStateOf(!store.isConfigured) }
    var email by remember { mutableStateOf(store.email) }
    var emailError by remember { mutableStateOf(false) }
    val feedback = LocalAppFeedback.current
    var name by remember { mutableStateOf(store.lifterName) }
    var weeks by remember { mutableStateOf(store.weeks) }
    var itemised by remember { mutableStateOf(store.itemisedFood) }
    var sendRoute by remember { mutableStateOf(store.sendLastRoute) }
    var sendSteps by remember { mutableStateOf(store.sendSteps) }
    var sizeNote by remember { mutableStateOf("") }

    val healthConnectAvailable = remember { HealthConnectManager.isAvailable(context) }
    var hasStepsAccess by remember { mutableStateOf(false) }
    // Bumped when the permission sheet returns, so the steps are read again.
    var accessChecks by remember { mutableIntStateOf(0) }

    // Step history is read from Health Connect rather than stored here, so it
    // is whatever Health Connect believes right now — including steps logged
    // by a watch this app never sees. Read only while "Send" is chosen: steps
    // are Health Connect data, and they go to a coach only with that opt-in.
    var steps by remember { mutableStateOf<Map<String, Long>>(emptyMap()) }

    val stepsPermissionLauncher = rememberLauncherForActivityResult(
        contract = PermissionController.createRequestPermissionResultContract()
    ) { accessChecks++ }

    LaunchedEffect(weeks, editing, sendSteps, accessChecks) {
        if (editing || !healthConnectAvailable) return@LaunchedEffect
        hasStepsAccess = HealthConnectManager.hasPermission(context)
        steps = if (sendSteps && hasStepsAccess) {
            HealthConnectManager.dailyStepCounts(context, weeks * 7)
        } else emptyMap()
    }

    // Recomputed rather than guessed: the person deserves to know how long the
    // email is before they send one their coach's mail app might mangle.
    LaunchedEffect(weeks, itemised, sendRoute, sendSteps, sessions, entries, steps, outdoor, tape, editing) {
        if (editing) return@LaunchedEffect
        val link = CoachShare.buildLink(store, settings, goal, sessions, entries, steps, outdoor, tape)
        val kb = link.length / 1024.0
        sizeNote = L10n.s(R.string.coach_size_note, String.format("%.1f", kb)) +
            if (CoachShare.linkIsRisky(link))
                L10n.s(R.string.coach_size_risky)
            else ""
    }

    Card(modifier = modifier.fillMaxWidth(), border = dclCardBorder()) {
        Column(modifier = Modifier.padding(16.dp)) {
            Text(
                text = stringResource(R.string.coach_title),
                style = MaterialTheme.typography.titleMedium,
                color = dclAccentText()
            )
            Spacer(modifier = Modifier.height(8.dp))

            if (editing) {
                Text(
                    text = stringResource(R.string.coach_intro),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(modifier = Modifier.height(12.dp))

                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text(stringResource(R.string.coach_your_name)) },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Words),
                    modifier = Modifier.fillMaxWidth(),
                    colors = dclTextFieldColors()
                )
                Spacer(modifier = Modifier.height(8.dp))
                OutlinedTextField(
                    value = email,
                    onValueChange = {
                        email = it
                        emailError = false
                    },
                    label = { Text(stringResource(R.string.coach_email)) },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email),
                    // Said beside the field, and kept until it is edited, rather than a
                    // two-second toast somewhere else on the screen.
                    isError = emailError,
                    supportingText = if (emailError) {
                        { Text(stringResource(R.string.coach_email_bad)) }
                    } else null,
                    modifier = Modifier.fillMaxWidth(),
                    colors = dclTextFieldColors()
                )
                // Steps come from Health Connect, and Health Connect data goes to
                // someone else only with explicit consent: so it is a choice,
                // off until chosen, and named below in what the email includes.
                if (healthConnectAvailable) {
                    Spacer(modifier = Modifier.height(12.dp))
                    Text(text = stringResource(R.string.coach_daily_steps), style = MaterialTheme.typography.bodyMedium)
                    Spacer(modifier = Modifier.height(4.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FilterChip(
                            selected = !sendSteps,
                            onClick = { sendSteps = false; store.sendSteps = false },
                            label = { Text(stringResource(R.string.coach_dont_send)) }
                        )
                        FilterChip(
                            selected = sendSteps,
                            onClick = {
                                sendSteps = true
                                store.sendSteps = true
                                if (!hasStepsAccess) {
                                    stepsPermissionLauncher.launch(HealthConnectManager.permissionsToRequest)
                                }
                            },
                            label = { Text(stringResource(R.string.coach_send)) }
                        )
                    }
                    Text(
                        text = if (sendSteps && !hasStepsAccess)
                            stringResource(R.string.coach_steps_not_allowed)
                        else stringResource(R.string.coach_steps_note),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                Spacer(modifier = Modifier.height(12.dp))
                Text(
                    text = CoachShare.includedSummary(
                        store, goal, stepsAvailable = healthConnectAvailable && hasStepsAccess,
                        hasTape = tape.isNotEmpty()
                    ),
                    style = MaterialTheme.typography.bodyMedium
                )

                Spacer(modifier = Modifier.height(12.dp))
                Button(
                    onClick = {
                        val trimmed = email.trim()
                        if (!trimmed.contains("@") || !trimmed.contains(".")) {
                            emailError = true
                            return@Button
                        }
                        store.email = trimmed
                        store.lifterName = name.trim()
                        editing = false
                    },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(stringResource(R.string.common_save))
                }
            } else {
                Text(
                    text = stringResource(R.string.coach_goes_to, store.email),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(modifier = Modifier.height(12.dp))

                Text(text = stringResource(R.string.coach_how_much), style = MaterialTheme.typography.bodyMedium)
                Spacer(modifier = Modifier.height(4.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    CoachShare.WINDOW_CHOICES.forEach { choice ->
                        FilterChip(
                            selected = weeks == choice,
                            onClick = { weeks = choice; store.weeks = choice },
                            label = { Text(if (choice == 26) stringResource(R.string.coach_six_months) else stringResource(R.string.coach_weeks_short, choice)) }
                        )
                    }
                }

                Spacer(modifier = Modifier.height(8.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(
                        selected = !itemised,
                        onClick = { itemised = false; store.itemisedFood = false },
                        label = { Text(stringResource(R.string.coach_daily_totals)) }
                    )
                    FilterChip(
                        selected = itemised,
                        onClick = { itemised = true; store.itemisedFood = true },
                        label = { Text(stringResource(R.string.coach_every_food)) }
                    )
                }

                // The route is the one part of a link that says where someone
                // lives, so it is asked for rather than assumed. Same words as
                // LIFT web, so the choice reads the same on every build.
                Spacer(modifier = Modifier.height(12.dp))
                Text(text = stringResource(R.string.coach_last_route), style = MaterialTheme.typography.bodyMedium)
                Spacer(modifier = Modifier.height(4.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(
                        selected = !sendRoute,
                        onClick = { sendRoute = false; store.sendLastRoute = false },
                        label = { Text(stringResource(R.string.coach_dont_send)) }
                    )
                    FilterChip(
                        selected = sendRoute,
                        onClick = { sendRoute = true; store.sendLastRoute = true },
                        label = { Text(stringResource(R.string.coach_send_trimmed)) }
                    )
                }
                Text(
                    text = stringResource(R.string.coach_route_note),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                // Steps come from Health Connect, and Health Connect data goes to
                // someone else only with explicit consent: so it is a choice,
                // off until chosen, and named below in what the email includes.
                if (healthConnectAvailable) {
                    Spacer(modifier = Modifier.height(12.dp))
                    Text(text = stringResource(R.string.coach_daily_steps), style = MaterialTheme.typography.bodyMedium)
                    Spacer(modifier = Modifier.height(4.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FilterChip(
                            selected = !sendSteps,
                            onClick = { sendSteps = false; store.sendSteps = false },
                            label = { Text(stringResource(R.string.coach_dont_send)) }
                        )
                        FilterChip(
                            selected = sendSteps,
                            onClick = {
                                sendSteps = true
                                store.sendSteps = true
                                if (!hasStepsAccess) {
                                    stepsPermissionLauncher.launch(HealthConnectManager.permissionsToRequest)
                                }
                            },
                            label = { Text(stringResource(R.string.coach_send)) }
                        )
                    }
                    Text(
                        text = if (sendSteps && !hasStepsAccess)
                            stringResource(R.string.coach_steps_not_allowed)
                        else stringResource(R.string.coach_steps_note),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                Spacer(modifier = Modifier.height(12.dp))
                Text(
                    text = CoachShare.includedSummary(
                        store, goal, stepsAvailable = healthConnectAvailable && hasStepsAccess,
                        hasTape = tape.isNotEmpty()
                    ),
                    style = MaterialTheme.typography.bodyMedium
                )

                Spacer(modifier = Modifier.height(12.dp))
                Button(
                    onClick = {
                        val opened = CoachShare.sendEmail(
                            context, store, settings, goal, sessions, entries, steps, outdoor, tape
                        )
                        if (!opened) {
                            feedback.show(L10n.s(R.string.coach_no_email_app), long = true)
                        }
                    },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(stringResource(R.string.coach_send_to_coach))
                }

                if (sizeNote.isNotBlank()) {
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = sizeNote,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                TextButton(onClick = { editing = true }, colors = dclTextButtonColors()) { Text(stringResource(R.string.coach_change_details)) }
            }
        }
    }
}
