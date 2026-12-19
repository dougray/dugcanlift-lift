package com.dugcanlift.macrocalc

import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.ui.input.pointer.pointerInput
import com.dugcanlift.kit.DeloadRule
import com.dugcanlift.kit.PersonalBests
import com.dugcanlift.macrocalc.data.Gyms
import com.dugcanlift.macrocalc.data.LighterWeek
import com.dugcanlift.macrocalc.data.NewBests
import com.dugcanlift.macrocalc.data.RoutineEditing
import com.dugcanlift.macrocalc.data.StarterSplitChoice
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.ui.graphics.Color
import com.dugcanlift.macrocalc.data.EffortDisplay
import com.dugcanlift.macrocalc.data.WarmupSuggestion
import com.dugcanlift.liftmap.RouteMap
import com.dugcanlift.macrocalc.ui.theme.dclAccentText
import androidx.activity.compose.BackHandler
import com.dugcanlift.macrocalc.ui.theme.dclCardBorder
import com.dugcanlift.macrocalc.ui.theme.dclOutlinedButtonColors
import com.dugcanlift.macrocalc.ui.theme.dclTextButtonColors
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.FilterChip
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
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.IntrinsicSize
import com.dugcanlift.macrocalc.ui.adaptive.AdaptiveLayout
import com.dugcanlift.macrocalc.ui.adaptive.rememberMovablePart
import com.dugcanlift.macrocalc.ui.adaptive.GridRow
import com.dugcanlift.macrocalc.ui.adaptive.MeasuredPane
import com.dugcanlift.macrocalc.ui.adaptive.rowMajor
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.dugcanlift.macrocalc.data.COMMON_EQUIPMENT
import com.dugcanlift.macrocalc.data.focusSummary
import com.dugcanlift.macrocalc.data.HeartRateLines
import com.dugcanlift.macrocalc.data.LoggedExercise
import com.dugcanlift.macrocalc.data.LiveRunExtras
import com.dugcanlift.macrocalc.data.LiveRunStats
import com.dugcanlift.macrocalc.data.VO2MaxLookup
import com.dugcanlift.macrocalc.data.OutdoorActivity
import com.dugcanlift.macrocalc.data.RoutePoint
import com.dugcanlift.macrocalc.data.OutdoorActivityRepository
import com.dugcanlift.macrocalc.data.OutdoorActivityType
import com.dugcanlift.macrocalc.data.OutdoorRecords
import com.dugcanlift.macrocalc.data.Routine
import com.dugcanlift.macrocalc.data.StarterSplitStore
import com.dugcanlift.macrocalc.data.alreadyHas
import com.dugcanlift.macrocalc.data.RecipeRepository
import com.dugcanlift.macrocalc.data.RoutineRepository
import com.dugcanlift.macrocalc.data.ScheduledSessionRepository
import com.dugcanlift.macrocalc.data.PerSideLogging
import com.dugcanlift.macrocalc.data.PlanLog
import com.dugcanlift.macrocalc.data.PrescribedSet
import com.dugcanlift.macrocalc.data.ProgressionRule
import com.dugcanlift.macrocalc.data.RoutineRotation
import com.dugcanlift.macrocalc.data.SetKind
import com.dugcanlift.macrocalc.data.SetSide
import com.dugcanlift.macrocalc.data.SetTypes
import com.dugcanlift.macrocalc.data.groupedWithNext
import com.dugcanlift.macrocalc.data.withGroupedWithNext
import com.dugcanlift.macrocalc.data.SettingsStore
import com.dugcanlift.macrocalc.data.TrainingFocus
import com.dugcanlift.macrocalc.data.WorkoutRepository
import com.dugcanlift.macrocalc.data.WorkoutSession
import com.dugcanlift.macrocalc.data.WorkoutSet
import com.dugcanlift.macrocalc.data.byFolder
import com.dugcanlift.macrocalc.data.formattedDistanceMiles
import com.dugcanlift.macrocalc.data.formattedDuration
import com.dugcanlift.macrocalc.data.knownEquipment
import com.dugcanlift.macrocalc.data.knownExercises
import com.dugcanlift.macrocalc.data.lastPerformed
import com.dugcanlift.macrocalc.data.onDate
import com.dugcanlift.macrocalc.data.sessionsForDate
import com.dugcanlift.macrocalc.data.toRoutine
import com.dugcanlift.macrocalc.data.toSession
import com.dugcanlift.macrocalc.data.todayKey
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.focus.onFocusChanged
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import kotlin.math.roundToInt
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.toggleable
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.semantics.Role
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import com.dugcanlift.macrocalc.data.Duplicate
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import com.dugcanlift.macrocalc.data.BarKind
import com.dugcanlift.macrocalc.data.PlateSetup
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.res.pluralStringResource

/** How many recent outdoor activities show before "See all" is needed. */
private const val OUTDOOR_HISTORY_PREVIEW_COUNT = 3

@Composable
fun WorkoutScreen(modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val workouts = remember { WorkoutRepository.get(context) }
    val routineRepo = remember { RoutineRepository.get(context) }
    val settings = remember { SettingsStore.get(context) }
    val scheduledSessionRepo = remember { ScheduledSessionRepository.get(context) }
    val outdoorRepo = remember { OutdoorActivityRepository.get(context) }
    // The meal plan, for the week card: a coach can book meals as well as sessions, and the card
    // lists the ones a coach booked. Cook's own repository, loaded rather than re-read.
    val recipeRepo = remember { RecipeRepository.get(context) }
    val tracker = remember { LocationTracker.get(context) }
    val scope = rememberCoroutineScope()
    val feedback = LocalAppFeedback.current

    // The live session and its rest ([LiveSessionStore]): on this phone only, never in the log.
    val liveStore = remember { LiveSessionStore.get(context) }
    val live by liveStore.live.collectAsState()
    val restRunning by liveStore.timer.current.collectAsState()
    val restCue by liveStore.timer.cue.collectAsState()
    // Gyms (spec item 23): the current one's plates, dumbbells and equipment. "Gym: Home" at the top
    // of the day switches it, shown only with two or more.
    var gyms by remember { mutableStateOf(settings.gyms) }
    val plateSetup = gyms.currentGym.plates

    LaunchedEffect(Unit) {
        workouts.load()
        // A live workout deleted, or restored over by a backup, is not live any more.
        liveStore.reconcile(workouts.sessions.value)
        routineRepo.load()
        scheduledSessionRepo.load()
        outdoorRepo.load()
        recipeRepo.load()
    }

    val sessions by workouts.sessions.collectAsState()
    val routines by routineRepo.routines.collectAsState()
    // Duplicate: the routine whose name sheet is open, and the copy just made (it opens showing its
    // exercises). By id, across recreation.
    var duplicatingId by rememberSaveable { mutableStateOf<String?>(null) }
    var duplicatedId by rememberSaveable { mutableStateOf<String?>(null) }

    // Starter routines off a bundled file, for someone who has not written any.
    var starters by remember { mutableStateOf<List<Routine>>(emptyList()) }
    LaunchedEffect(Unit) { starters = StarterSplitStore.load(context) }
    val scheduledSessions by scheduledSessionRepo.sessions.collectAsState()
    val outdoorActivities by outdoorRepo.activities.collectAsState()
    val plannedMeals by recipeRepo.plan.collectAsState()

    var selectedDate by rememberSaveable { mutableStateOf(todayKey()) }
    var focus by remember { mutableStateOf(settings.focus) }
    // Read as Train opens; the switch is on Home, and leaving Train for Home disposes this screen.
    val suggestsNextWeight = remember { settings.suggestsNextWeight }
    val suggestsWarmups = remember { settings.suggestsWarmups }
    val suggestsLighterWeek = remember { settings.suggestsLighterWeek }
    var lighterWeeks by remember { mutableStateOf(settings.lighterWeeks) }
    // The routine editor and Arrange (item 28), opened from a routine card and a folder header.
    var editingRoutineId by rememberSaveable { mutableStateOf<String?>(null) }
    var arrangingFolder by rememberSaveable { mutableStateOf<String?>(null) }
    // Ready-made (item 29): "Show all splits" when nothing fits, for this visit only.
    var showsAllSplits by rememberSaveable { mutableStateOf(false) }
    var splitDays by remember { mutableStateOf(settings.splitDays) }
    var changingGym by rememberSaveable { mutableStateOf(false) }

    // The week the coach's-plan-beside-your-log card is showing, and the day of it it has open.
    // Both null means "follow Train": the week containing the day on screen, with that day open.
    // The card's own arrows set the first, a day row sets the second, and the date navigator clears
    // both -- moving a day should not leave the card describing a week the rest of the screen has
    // left. rememberSaveable, like selectedDate, so a rotation does not send the card back.
    var planWeekAnchor by rememberSaveable { mutableStateOf<String?>(null) }
    var planWeekOpen by rememberSaveable { mutableStateOf<String?>(null) }

    // Full-screen takeovers for recording/reviewing a Run or Hike, following the same state-based
    // screen-swap pattern MainActivity uses for showCalculator (no NavController anywhere in this
    // app). rememberSaveable survives a configuration change or process restart, but not a
    // bottom-tab switch: WorkoutScreen is disposed, and a returning run shows as the live card.
    // The type chosen on Train before Start is tapped. Once the run records, the tracker holds it.
    var recordingActivityType by rememberSaveable { mutableStateOf<OutdoorActivityType?>(null) }
    // Whether the person wants the full recording screen. A run does not need it: it ends only on
    // Cancel or Finish, and while the screen is closed Train's live card shows it. True when a
    // type is chosen or Open is tapped; false on Back to Train and the system Back gesture. A tab
    // switch loses it (WorkoutScreen is disposed), which lands on the card, never on a lost run.
    var screenWanted by rememberSaveable { mutableStateOf(false) }
    var reviewingActivityId by rememberSaveable { mutableStateOf<String?>(null) }
    var showAllOutdoorHistory by rememberSaveable { mutableStateOf(false) }

    val reviewingActivity = outdoorActivities.find { it.id == reviewingActivityId }

    // The tracker is the one source of truth for "is there a live recording".
    val isTrackerRecording by tracker.isRecording.collectAsState()
    val trackerActivityType by tracker.activityType.collectAsState()
    val trackerStartedAt by tracker.startedAtEpochMs.collectAsState()
    val trackerPoints by tracker.routePoints.collectAsState()
    val recordingScreenShown =
        RecordingScreenState.showScreen(isTrackerRecording, screenWanted) ||
            RecordingScreenState.showStartScreen(isTrackerRecording, recordingActivityType != null)
    val effectiveRecordingType = trackerActivityType.takeIf { isTrackerRecording } ?: recordingActivityType

    // Leaves the recording screen without touching the run.
    fun leaveRecordingScreen() {
        screenWanted = false
        recordingActivityType = null
    }

    BackHandler(enabled = recordingScreenShown || reviewingActivity != null) {
        when {
            reviewingActivity != null -> reviewingActivityId = null
            else -> leaveRecordingScreen()
        }
    }

    if (recordingScreenShown && effectiveRecordingType != null) {
        OutdoorRecordingScreen(
            activityType = effectiveRecordingType,
            modifier = modifier,
            onDiscard = { leaveRecordingScreen() },
            onFinished = { finished ->
                leaveRecordingScreen()
                reviewingActivityId = finished.id
            },
            onBackToTrain = { leaveRecordingScreen() }
        )
        return
    }

    reviewingActivity?.let { activity ->
        OutdoorReviewScreen(
            activity = activity,
            modifier = modifier,
            onDiscard = { reviewingActivityId = null },
            onDone = { reviewingActivityId = null }
        )
        return
    }

    val daysSessions = sessions.sessionsForDate(selectedDate)
    val known = remember(sessions) { sessions.knownExercises() }
    val equipmentOptions = remember(sessions) {
        (sessions.knownEquipment() + COMMON_EQUIPMENT).distinctBy { it.lowercase(Locale.US) }
    }
    val sortedOutdoorActivities = remember(outdoorActivities) {
        outdoorActivities.sortedByDescending { it.startedAtEpochMs }
    }

    // Each part once, placed by width: one column exactly as on the phone, or the day's lifting
    // beside Outdoor once two phone-width panes fit, with routines as a card grid below both.
    // The top of the day: "Gym: Home" (two or more gyms), then the lighter week (item 22).
    val trainTopBlock: @Composable () -> Unit = rememberMovablePart {
        if (gyms.showsMenu) {
            GymMenu(gyms) { id ->
                gyms = gyms.select(id)
                settings.gyms = gyms
            }
            Spacer(modifier = Modifier.height(12.dp))
        }
        val today = todayKey()
        val active = lighterWeeks.active(today)
        val offer = remember(sessions, routines, scheduledSessions, lighterWeeks) {
            LighterWeek.suggestion(suggestsLighterWeek, today, sessions, routines, scheduledSessions, lighterWeeks)
        }
        if (active != null || offer != null) {
            LighterWeekCard(
                active = active,
                lines = offer?.lines.orEmpty(),
                onStart = {
                    lighterWeeks = lighterWeeks.starting(today)
                    settings.lighterWeeks = lighterWeeks
                },
                onNotNow = {
                    lighterWeeks = lighterWeeks.snoozing(today)
                    settings.lighterWeeks = lighterWeeks
                },
                onEnd = {
                    lighterWeeks = lighterWeeks.ending(today)
                    settings.lighterWeeks = lighterWeeks
                }
            )
            Spacer(modifier = Modifier.height(16.dp))
        }
    }

    val focusBlock: @Composable () -> Unit = rememberMovablePart {
        Text(text = stringResource(R.string.train_focus), style = MaterialTheme.typography.labelLarge)
        Spacer(modifier = Modifier.height(8.dp))
        Row(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState())
        ) {
            TrainingFocus.entries.forEach { option ->
                FilterChip(
                    selected = option == focus,
                    onClick = {
                        focus = option
                        settings.focus = option
                    },
                    label = { Text(option.label) }
                )
            }
        }
    }

    val scheduledBlock: @Composable () -> Unit = rememberMovablePart {
        scheduledSessions.onDate(selectedDate).forEach { session ->
            val scheduledRoutine = routines.firstOrNull { it.id == session.routineId }
            Card(modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp), border = dclCardBorder()) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(stringResource(R.string.train_coach_scheduled, session.routineName), modifier = Modifier.weight(1f))
                    TextButton(
                        onClick = {
                            scheduledRoutine?.let { routine ->
                                scope.launch {
                                    // Which session answered which booking, recorded here because
                                    // this is the one place a booking becomes a session. Without it
                                    // the week card compares a booked day against everything logged
                                    // on it, and a second session of the lifter's own that repeats a
                                    // planned lift folds into the comparison instead of falling to
                                    // "Also logged". Only a dated booking is marked; starting a
                                    // routine from the library below is not one, and starting a
                                    // reusable template must not consume it.
                                    val started = routine.toSession(selectedDate)
                                    workouts.save(started)
                                    scheduledSessionRepo.markStarted(session.id, started.id)
                                }
                            }
                        },
                        enabled = scheduledRoutine != null,
                        colors = dclTextButtonColors()
                    ) { Text(stringResource(R.string.common_start)) }
                }
            }
            Spacer(modifier = Modifier.height(12.dp))
        }
    }

    // Which routines each date's sessions came from, as rotations read them: a recorded booking or
    // the session's name (RoutineRotation says what that cannot tell).
    val rotationDays = remember(sessions, scheduledSessions) { RoutineRotation.days(sessions, scheduledSessions) }

    /* "Up next: Pull · Push/Pull/Legs", on today's page while nothing has been logged on it and no
     * coach has booked it: the next routine of the rotation most recently trained. A suggestion,
     * started by a tap the way any routine is. Only today, because a rotation's next step is about
     * now: on a day gone by it would be a guess about what came after. */
    val upNextBlock: @Composable () -> Unit = rememberMovablePart {
        val suggestion = remember(routines, rotationDays, scheduledSessions, sessions, selectedDate) {
            if (selectedDate != todayKey() || scheduledSessions.onDate(selectedDate).isNotEmpty() ||
                sessions.sessionsForDate(selectedDate).any { it.exercises.isNotEmpty() }
            ) null
            else RoutineRotation.current(RoutineRotation.folders(routines), rotationDays)?.let { current ->
                routines.firstOrNull { it.id == current.upNext.routineId }?.let { it to current.folder }
            }
        }
        suggestion?.let { (routine, folder) ->
            Card(modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp), border = dclCardBorder()) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(RoutineRotation.offer(routine.name, folder), modifier = Modifier.weight(1f))
                    TextButton(
                        onClick = { scope.launch { workouts.save(routine.toSession(selectedDate)) } },
                        colors = dclTextButtonColors()
                    ) { Text(stringResource(R.string.common_start)) }
                }
            }
            Spacer(modifier = Modifier.height(12.dp))
        }
    }

    /* The coach's week beside your own log, under the coach's card for the day.
     *
     * A week rather than a marker on the day screen, because Train shows one day at a time and
     * cannot be moved past today: a booked Wednesday is invisible on Thursday and a booked Friday
     * can be read nowhere else on the phone. Every sentence is PlanLog's, and there is no card at
     * all when no plan books a day in the week on screen. */
    val planWeekBlock: @Composable () -> Unit = rememberMovablePart {
        val bookings = remember(scheduledSessions, routines) {
            PlanLog.bookings(scheduledSessions, routines)
        }
        val week = remember(bookings, sessions, plannedMeals, selectedDate, planWeekAnchor) {
            PlanLog.compare(
                bookings = bookings,
                sessions = sessions,
                today = todayKey(),
                anchor = planWeekAnchor ?: selectedDate,
                // Both kinds, a coach's and the lifter's own: which belong on the card is PlanLog's
                // decision and not a screen's.
                plan = plannedMeals
            )
        }
        if (week != null) {
            PlanWeekCard(
                week = week,
                // The coach who sent the week, when a plan link carried a name -- read off the
                // bookings the week holds, so a week nobody signed reads as it always did.
                sentBy = PlanLog.sentBy(week, bookings, plannedMeals),
                // Exactly one day is open, and by default it is the day the rest of Train is
                // showing -- so the card follows the screen rather than keeping a second idea of
                // where you are.
                openDay = planWeekOpen ?: selectedDate.takeIf { date -> week.days.any { it.key == date } },
                previousWeek = PlanLog.adjacentWeek(bookings, week.from, -1, plannedMeals),
                nextWeek = PlanLog.adjacentWeek(bookings, week.from, 1, plannedMeals),
                onStepWeek = { monday ->
                    planWeekAnchor = monday
                    planWeekOpen = null
                },
                onOpenDay = { day ->
                    planWeekOpen = day.key
                    // A day Train can show moves Train to it. A day that has not happened cannot be
                    // shown there, which is exactly why its prescription is printed here instead.
                    if (day.openable) {
                        selectedDate = day.key
                        planWeekAnchor = null
                    }
                }
            )
            Spacer(modifier = Modifier.height(16.dp))
        }
    }

    val outdoorBlock: @Composable () -> Unit = rememberMovablePart {
        Text(text = stringResource(R.string.train_outdoor), style = MaterialTheme.typography.labelLarge)
        Spacer(modifier = Modifier.height(8.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp), modifier = Modifier.fillMaxWidth()) {
            OutdoorActivityType.entries.forEach { type ->
                Button(
                    onClick = {
                        recordingActivityType = type
                        screenWanted = true
                    },
                    // One run at a time: the card above says which one is recording.
                    enabled = RecordingScreenState.runButtonsEnabled(isTrackerRecording),
                    modifier = Modifier.weight(1f),
                    // Three across: the default side padding broke "Senderismo" mid-word.
                    contentPadding = PaddingValues(horizontal = 8.dp)
                ) {
                    Text(type.displayName)
                }
            }
        }

        if (sortedOutdoorActivities.isNotEmpty()) {
            Spacer(modifier = Modifier.height(16.dp))
            val visibleOutdoorActivities = if (showAllOutdoorHistory) {
                sortedOutdoorActivities
            } else {
                sortedOutdoorActivities.take(OUTDOOR_HISTORY_PREVIEW_COUNT)
            }
            visibleOutdoorActivities.forEach { activity ->
                OutdoorActivityRow(
                    activity = activity,
                    onClick = { reviewingActivityId = activity.id }
                )
                Spacer(modifier = Modifier.height(8.dp))
            }
            if (sortedOutdoorActivities.size > OUTDOOR_HISTORY_PREVIEW_COUNT) {
                TextButton(onClick = { showAllOutdoorHistory = !showAllOutdoorHistory }, colors = dclTextButtonColors()) {
                    Text(
                        if (showAllOutdoorHistory) {
                            stringResource(R.string.train_show_less)
                        } else {
                            stringResource(R.string.train_see_all, sortedOutdoorActivities.size)
                        }
                    )
                }
            }
        }
    }

    val liveRun = if (RecordingScreenState.showLiveCard(isTrackerRecording)) {
        val type = trackerActivityType
        val startedAt = trackerStartedAt
        if (type != null && startedAt != null) LiveRunState(type, trackerPoints, startedAt) else null
    } else null

    val highlightsBlock: @Composable (sideBySide: Boolean) -> Unit = { sideBySide ->
        OutdoorHighlights(
            activities = outdoorActivities,
            onOpen = { reviewingActivityId = it.id },
            live = liveRun,
            onOpenLive = { screenWanted = true },
            onFinishLive = {
                // In the tracker's own scope: leaving Train during the Health Connect wait does not
                // cancel the Finish. Present, the review opens; gone, the run is saved and shows in
                // Last route. A null result (a second tap) says nothing: the first saves the run.
                RecordingFinisher.launchFinish(
                    context, tracker, outdoorRepo,
                    onSaved = { reviewingActivityId = it.id },
                    onFailed = { feedback.show(it) }
                )
            },
            sideBySide = sideBySide
        )
    }

    // Under Outdoor's highlights, where LIFT iPhone puts them: this week's muscles, then the year.
    // Side by side once two panes fit, as Last route and Personal bests are.
    val progressBlock: @Composable (sideBySide: Boolean) -> Unit = { sideBySide ->
        if (sideBySide) {
            Row(
                modifier = Modifier.fillMaxWidth().height(IntrinsicSize.Min),
                horizontalArrangement = Arrangement.spacedBy(AdaptiveLayout.PANE_GAP_DP.dp)
            ) {
                MusclesThisWeekCard(sessions, Modifier.weight(1f).fillMaxHeight())
                TrainingYearCard(sessions, Modifier.weight(1f).fillMaxHeight())
            }
        } else {
            MusclesThisWeekCard(sessions)
            Spacer(modifier = Modifier.height(16.dp))
            TrainingYearCard(sessions)
        }
    }

    val routinesBlock: @Composable (cardColumns: Int) -> Unit = { cardColumns ->
        duplicatingId?.let { id -> routines.firstOrNull { it.id == id } }?.let { routine ->
            DuplicateRoutineDialog(
                routine = routine,
                startName = Duplicate.routineName(routine, routines),
                onDuplicate = { name ->
                    duplicatingId = null
                    scope.launch { routineRepo.duplicate(routine.id, name)?.let { duplicatedId = it.id } }
                },
                onDismiss = { duplicatingId = null }
            )
        }
        if (routines.isNotEmpty()) {
            Text(text = stringResource(R.string.train_routines), style = MaterialTheme.typography.labelLarge)
            Spacer(modifier = Modifier.height(8.dp))

            val upNext = RoutineRotation.upNextIds(routines, rotationDays)
            val byFolder = routines.byFolder()
            // Said once, under the first folder it applies to.
            val firstRotation = byFolder.entries.firstOrNull { (_, list) -> list.any { it.id in upNext } }?.key
            byFolder.forEach { (folder, folderRoutines) ->
                // A named folder in rotation order, so it reads as the rotation it is.
                val list = RoutineRotation.listed(folderRoutines)
                Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = "$folder (${list.size})",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.weight(1f)
                    )
                    TextButton(onClick = { arrangingFolder = folder }, colors = dclTextButtonColors()) {
                        Text(RoutineEditing.ARRANGE)
                    }
                }
                Spacer(modifier = Modifier.height(8.dp))
                val routineCard: @Composable (Routine, Modifier) -> Unit = { routine, cardModifier ->
                    RoutineCard(
                        routine = routine,
                        isUpNext = routine.id in upNext,
                        modifier = cardModifier,
                        // A copy just made opens with its exercises showing: its detail, where its
                        // supersets and drop sets can be changed.
                        startOpen = routine.id == duplicatedId,
                        onStart = {
                            scope.launch { workouts.save(routine.toSession(selectedDate)) }
                        },
                        onChange = { updated -> scope.launch { routineRepo.save(updated) } },
                        onDelete = { scope.launch { routineRepo.delete(routine.id) } },
                        // A coach's routine has no Edit: those numbers are the coach's.
                        onEdit = if (RoutineEditing.isCoachBooked(routine, scheduledSessions)) null
                            else { { editingRoutineId = routine.id } },
                        onDuplicate = { duplicatingId = routine.id }
                    )
                }
                if (cardColumns == 1) {
                    list.forEach { routine ->
                        routineCard(routine, Modifier.fillMaxWidth())
                        Spacer(modifier = Modifier.height(12.dp))
                    }
                } else {
                    rowMajor(list, cardColumns).forEach { row ->
                        GridRow(cells = row, columns = cardColumns) { routineCard(it, Modifier.fillMaxSize()) }
                        Spacer(modifier = Modifier.height(12.dp))
                    }
                }
                if (folder == firstRotation) {
                    Text(
                        text = RoutineRotation.FOOTER,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(modifier = Modifier.height(12.dp))
                }
            }

            Spacer(modifier = Modifier.height(12.dp))
        }

        val unclaimed = starters.filterNot { routines.alreadyHas(it) }
        if (unclaimed.isNotEmpty()) {
            Text(text = stringResource(R.string.train_ready_made), style = MaterialTheme.typography.labelLarge)
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = if (routines.isEmpty()) {
                    stringResource(R.string.train_splits_start)
                } else {
                    stringResource(R.string.train_splits_not_added)
                },
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(modifier = Modifier.height(8.dp))

            // Item 29: days a week and the current gym's equipment pick the strength splits.
            Text(text = StarterSplitChoice.DAYS_LABEL, style = MaterialTheme.typography.bodyMedium)
            Spacer(modifier = Modifier.height(4.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                StarterSplitChoice.DAY_CHOICES.forEach { days ->
                    FilterChip(
                        selected = days == splitDays,
                        onClick = {
                            splitDays = days
                            settings.splitDays = days
                            showsAllSplits = false
                        },
                        label = { Text("$days") }
                    )
                }
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = StarterSplitChoice.gymLine(gyms.currentGym) + " ·",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                TextButton(onClick = { changingGym = true }, colors = dclTextButtonColors()) { Text(stringResource(R.string.common_change)) }
            }
            Spacer(modifier = Modifier.height(4.dp))

            val offer = StarterSplitChoice.offer(
                starters = unclaimed,
                splits = StarterSplitStore.splits,
                days = splitDays,
                notOwned = gyms.currentGym.notOwned,
                showAll = showsAllSplits
            )
            if (offer.fitting.isEmpty()) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = StarterSplitChoice.NOTHING_FITS,
                        style = MaterialTheme.typography.bodyMedium,
                        modifier = Modifier.weight(1f, fill = false)
                    )
                    TextButton(onClick = { showsAllSplits = true }, colors = dclTextButtonColors()) {
                        Text(StarterSplitChoice.SHOW_ALL + ".")
                    }
                }
                Spacer(modifier = Modifier.height(8.dp))
            }
            val splitCard: @Composable (Pair<String, List<Routine>>, Modifier) -> Unit = { (folder, list), cardModifier ->
                SplitOfferCard(
                    folder = folder,
                    routines = list,
                    modifier = cardModifier,
                    // Copied, not referenced: from here on they are ordinary routines of theirs.
                    onAdd = { scope.launch { list.forEach { routineRepo.save(it) } } }
                )
            }
            if (cardColumns == 1) {
                offer.fitting.forEach { split ->
                    splitCard(split, Modifier.fillMaxWidth())
                    Spacer(modifier = Modifier.height(12.dp))
                }
            } else {
                rowMajor(offer.fitting, cardColumns).forEach { row ->
                    GridRow(cells = row, columns = cardColumns) { splitCard(it, Modifier.fillMaxSize()) }
                    Spacer(modifier = Modifier.height(12.dp))
                }
            }

            if (offer.others.isNotEmpty()) {
                Spacer(modifier = Modifier.height(4.dp))
                Text(text = StarterSplitChoice.OTHERS_HEADING, style = MaterialTheme.typography.labelLarge)
                Spacer(modifier = Modifier.height(8.dp))
            }
            offer.others.forEach { (folder, list) ->
                Text(
                    text = folder,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(modifier = Modifier.height(8.dp))
                val starterCard: @Composable (Routine, Modifier) -> Unit = { starter, cardModifier ->
                    StarterSplitCard(
                        routine = starter,
                        modifier = cardModifier,
                        onAdd = { scope.launch { routineRepo.save(starter) } }
                    )
                }
                if (cardColumns == 1) {
                    list.forEach { starter ->
                        starterCard(starter, Modifier.fillMaxWidth())
                        Spacer(modifier = Modifier.height(12.dp))
                    }
                } else {
                    rowMajor(list, cardColumns).forEach { row ->
                        GridRow(cells = row, columns = cardColumns) { starterCard(it, Modifier.fillMaxSize()) }
                        Spacer(modifier = Modifier.height(12.dp))
                    }
                }
            }

            Spacer(modifier = Modifier.height(12.dp))
        }
    }

    val sessionsBlock: @Composable () -> Unit = rememberMovablePart {
        daysSessions.forEach { session ->
            val liveHere = live?.takeIf { it.sessionId == session.id }
            SessionCard(
                session = session,
                focus = focus,
                live = liveHere != null,
                done = liveHere?.done ?: emptySet(),
                // Today only, as on the iPhone: a live session is training now.
                canStartLive = session.date == todayKey(),
                plateSetup = plateSetup,
                onStartLive = { liveStore.start(session) },
                onEndLive = { liveStore.end() },
                onTick = { setId, isDone -> liveStore.setTicked(session, setId, isDone) },
                onSetsRemoved = { ids -> liveStore.setsRemoved(ids) },
                known = known,
                equipmentOptions = equipmentOptions,
                lastFor = { name, equipment -> sessions.lastPerformed(name, equipment) },
                logsPerSide = { matchKey -> settings.logsPerSide(matchKey) },
                onLogsPerSideChange = { matchKey, value -> settings.setLogsPerSide(matchKey, value) },
                nextWeight = { exercise, perSide ->
                    ProgressionRule.suggestion(
                        enabled = suggestsNextWeight,
                        perSide = perSide,
                        exercise = exercise,
                        session = session,
                        today = todayKey(),
                        all = sessions,
                        routines = routines,
                        bookings = scheduledSessions,
                        dumbbells = gyms.currentGym.dumbbells,
                        lighterWeeks = lighterWeeks
                    )
                },
                warmup = { exercise, perSide ->
                    WarmupSuggestion.line(suggestsWarmups, perSide, exercise, gyms.currentGym)
                },
                onChange = { scope.launch { workouts.save(it) } },
                // Never brings back a workout that was deleted while its name was pending.
                onSaveNow = { pending ->
                    if (workouts.sessions.value.any { it.id == pending.id }) workouts.save(pending)
                },
                onDelete = {
                    if (liveHere != null) liveStore.end()
                    scope.launch { workouts.delete(session.id) }
                },
                // Removed at once and offered back. Undo puts it back where it was in
                // whatever the session is by then, and only if it is not already there.
                onExerciseRemoved = { exercise, index ->
                    feedback.showUndo(L10n.s(R.string.common_removed_named, exercise.displayName)) {
                        val current = workouts.sessions.value.firstOrNull { it.id == session.id }
                            ?: return@showUndo
                        if (current.exercises.any { it.id == exercise.id }) return@showUndo
                        val restored = current.exercises.toMutableList()
                        restored.add(index.coerceIn(0, restored.size), exercise)
                        workouts.save(current.copy(exercises = restored))
                    }
                },
                onSaveAsRoutine = { name, folder ->
                    scope.launch { routineRepo.save(session.toRoutine(name, folder)) }
                }
            )
            Spacer(modifier = Modifier.height(16.dp))
        }

        // "New bests", the day's, under its last session (item 24). Worked out here, never stored.
        val bests = remember(sessions, selectedDate) { NewBests.results(selectedDate, sessions) }
        if (bests.isNotEmpty()) {
            NewBestsCard(bests)
            Spacer(modifier = Modifier.height(16.dp))
        }

        Button(
            onClick = { scope.launch { workouts.save(WorkoutSession(date = selectedDate)) } },
            modifier = Modifier.fillMaxWidth()
        ) {
            Text(stringResource(if (daysSessions.isEmpty()) R.string.train_start_empty else R.string.train_add_another))
        }
    }

    Box(modifier = modifier.fillMaxSize()) {
    MeasuredPane(modifier = Modifier.fillMaxSize()) { paneWidth ->
        val contentWidth = AdaptiveLayout.contentWidth(paneWidth)
        val twoPane = AdaptiveLayout.trainIsTwoPane(contentWidth)
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = AdaptiveLayout.sideGutter(paneWidth).dp, vertical = 16.dp)
        ) {
            WorkoutDateNavigator(
                date = selectedDate,
                // Moving a day brings the week card back to following Train: it would otherwise
                // keep describing a week the rest of the screen has left.
                onPrevious = {
                    selectedDate = shiftWorkoutDate(selectedDate, -1)
                    planWeekAnchor = null
                    planWeekOpen = null
                },
                onNext = {
                    selectedDate = shiftWorkoutDate(selectedDate, 1)
                    planWeekAnchor = null
                    planWeekOpen = null
                }
            )

            Spacer(modifier = Modifier.height(16.dp))

            if (!twoPane) {
                trainTopBlock()
                focusBlock()
                Spacer(modifier = Modifier.height(24.dp))
                scheduledBlock()
                upNextBlock()
                planWeekBlock()
                outdoorBlock()
                Spacer(modifier = Modifier.height(16.dp))
                highlightsBlock(false)
                Spacer(modifier = Modifier.height(16.dp))
                progressBlock(false)
                Spacer(modifier = Modifier.height(24.dp))
                routinesBlock(1)
                sessionsBlock()
            } else {
                Row(horizontalArrangement = Arrangement.spacedBy(AdaptiveLayout.PANE_GAP_DP.dp)) {
                    Column(modifier = Modifier.weight(1f)) {
                        trainTopBlock()
                        focusBlock()
                        Spacer(modifier = Modifier.height(24.dp))
                        scheduledBlock()
                        upNextBlock()
                        planWeekBlock()
                        sessionsBlock()
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        outdoorBlock()
                    }
                }
                Spacer(modifier = Modifier.height(24.dp))
                highlightsBlock(true)
                Spacer(modifier = Modifier.height(16.dp))
                progressBlock(true)
                Spacer(modifier = Modifier.height(24.dp))
                routinesBlock(AdaptiveLayout.cardColumns(contentWidth))
            }

            // Room for the rest banner, so it never sits over the last set.
            Spacer(modifier = Modifier.height(if (restRunning != null || restCue != null) 112.dp else 32.dp))
        }
    }
    RestBanner(modifier = Modifier.align(Alignment.BottomCenter))
    }

    editingRoutineId?.let { id ->
        routines.firstOrNull { it.id == id }?.let { routine ->
            RoutineEditorDialog(
                routine = routine,
                known = known,
                equipmentOptions = equipmentOptions,
                onDone = { edited ->
                    scope.launch { routineRepo.save(edited) }
                    editingRoutineId = null
                },
                onDismiss = { editingRoutineId = null }
            )
        }
    }
    arrangingFolder?.let { folder ->
        ArrangeDialog(
            folder = folder,
            all = routines,
            bookings = scheduledSessions,
            onDone = { changed ->
                scope.launch { changed.forEach { routineRepo.save(it) } }
                arrangingFolder = null
            },
            onDismiss = { arrangingFolder = null }
        )
    }
    if (changingGym) {
        androidx.compose.ui.window.Dialog(
            onDismissRequest = {
                changingGym = false
                gyms = settings.gyms
            },
            properties = androidx.compose.ui.window.DialogProperties(usePlatformDefaultWidth = false)
        ) {
            androidx.compose.material3.Surface(modifier = Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
                Column(modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp)) {
                    TextButton(onClick = {
                        changingGym = false
                        gyms = settings.gyms
                    }, colors = dclTextButtonColors()) { Text(stringResource(R.string.common_done)) }
                    GymsSettings(settings, startOpen = gyms.current)
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun RoutineCard(
    routine: Routine,
    /** The next routine of its folder's rotation ([RoutineRotation]). */
    isUpNext: Boolean,
    onStart: () -> Unit,
    /** The routine with an exercise joined to or split from the next: "Superset with next". */
    onChange: (Routine) -> Unit,
    onDelete: () -> Unit,
    /** Opens the routine editor; null for a routine a coach booked. */
    onEdit: (() -> Unit)? = null,
    /** Duplicate: asks for the copy's name first, since LIFT cannot rename a routine later. */
    onDuplicate: () -> Unit,
    modifier: Modifier = Modifier.fillMaxWidth(),
    /** Open with the exercises showing: a copy just made. */
    startOpen: Boolean = false
) {
    var confirmingDelete by rememberSaveable(routine.id) { mutableStateOf(false) }
    // Where you are on the screen, not something you chose, so it is not stored with the routine.
    var showingExercises by rememberSaveable(routine.id) { mutableStateOf(startOpen) }

    Card(modifier = modifier, border = dclCardBorder()) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = routine.name,
                    style = MaterialTheme.typography.titleMedium,
                    modifier = Modifier.weight(1f, fill = false)
                )
                if (isUpNext) {
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(text = stringResource(R.string.train_up_next), style = MaterialTheme.typography.labelLarge, color = dclAccentText())
                }
            }
            if (routine.preview.isNotBlank()) {
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = routine.preview,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            if (showingExercises) RoutineExercises(routine = routine, onChange = onChange)
            Spacer(modifier = Modifier.height(12.dp))
            // Wraps rather than squeezing a word in two: with Edit and Duplicate there are five
            // actions, and a phone's row fits three.
            FlowRow(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalArrangement = Arrangement.Center) {
                Button(onClick = onStart) { Text(stringResource(R.string.train_start_routine)) }
                if (routine.exercises.isNotEmpty()) {
                    TextButton(onClick = { showingExercises = !showingExercises }, colors = dclTextButtonColors()) {
                        Text(stringResource(if (showingExercises) R.string.train_hide_exercises else R.string.train_exercises), maxLines = 1)
                    }
                }
                onEdit?.let { edit ->
                    TextButton(onClick = edit, colors = dclTextButtonColors()) { Text(RoutineEditing.EDIT, maxLines = 1) }
                }
                TextButton(
                    onClick = onDuplicate,
                    colors = dclTextButtonColors(),
                    modifier = Modifier.semantics { contentDescription = Duplicate.accessibleName(routine.name) }
                ) { Text(Duplicate.LABEL, maxLines = 1) }
                TextButton(onClick = { confirmingDelete = true }, colors = dclTextButtonColors()) { Text(stringResource(R.string.common_delete), maxLines = 1) }
            }
        }
    }

    // A routine can be a coach's whole prescription, so it is asked about, not undone.
    if (confirmingDelete) {
        AlertDialog(
            onDismissRequest = { confirmingDelete = false },
            title = { Text(stringResource(R.string.common_delete_named_q, routine.name)) },
            text = { Text(stringResource(R.string.train_delete_routine_body)) },
            confirmButton = {
                TextButton(onClick = {
                    confirmingDelete = false
                    onDelete()
                }, colors = dclTextButtonColors()) { Text(stringResource(R.string.common_delete)) }
            },
            dismissButton = {
                TextButton(onClick = { confirmingDelete = false }, colors = dclTextButtonColors()) { Text(stringResource(R.string.common_keep)) }
            }
        )
    }
}

/**
 * A routine's exercises, opened from its card, with what this build lets you change in a routine:
 * which of them are done together, and which of their sets are drop sets or rest-pause.
 *
 * "Superset with next" is on every exercise but the last, and joins it to the next -- or splits
 * them, when they are already together. Joining onto a superset makes a circuit. The rules are
 * [SetTypes.setGroupedWithNext], Coach web's own.
 *
 * "Drop / rest-pause" opens a Straight / Drop / Rest-pause choice for each set after the first
 * ([com.dugcanlift.macrocalc.data.RoutineExercise.setKinds]) -- closed until asked for, so the
 * screen is no busier for someone who never uses it, and offered only on an exercise of two sets or
 * more that holds no coach's sets. A coach's kinds live on its own sets and are listed here with
 * them.
 */
@Composable
private fun RoutineExercises(routine: Routine, onChange: (Routine) -> Unit) {
    val labels = SetTypes.labels(routine.exercises.map { it.group })
    routine.exercises.forEachIndexed { index, exercise ->
        Spacer(modifier = Modifier.height(12.dp))
        GroupHeading(labels[index])
        Text(
            text = SetTypes.heading(exercise.displayName, labels[index]),
            style = MaterialTheme.typography.bodyLarge
        )
        Text(
            text = exercise.summary,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        SetTypeControls(routine, index, onChange)
    }
}

/**
 * "Superset with next" and "Drop / rest-pause" for exercise [index] of [routine]: on the card's
 * Exercises list and in the routine editor, the same controls in both.
 */
@Composable
internal fun SetTypeControls(routine: Routine, index: Int, onChange: (Routine) -> Unit) {
    val exercise = routine.exercises[index]
    val takesKinds = exercise.prescribed == null && exercise.targetSets >= 2
    // Where you are on the screen, like the card's own Exercises toggle: not stored.
    var showingKinds by rememberSaveable(routine.id, exercise.id) { mutableStateOf(false) }
    val joinable = index + 1 < routine.exercises.size
    if (joinable || takesKinds) {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            if (joinable) {
                val joined = routine.groupedWithNext(index)
                FilterChip(
                    selected = joined,
                    onClick = { onChange(routine.withGroupedWithNext(index, !joined)) },
                    label = { Text(stringResource(R.string.train_superset_with_next), maxLines = 1) }
                )
            }
            if (takesKinds) {
                TextButton(onClick = { showingKinds = !showingKinds }, colors = dclTextButtonColors()) {
                    Text(stringResource(if (showingKinds) R.string.train_hide_drop else R.string.train_drop_rest_pause), maxLines = 1)
                }
            }
        }
    }
    if (takesKinds && showingKinds) {
        for (set in 1 until exercise.targetSets) {
            val kind = exercise.setKind(set)
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = stringResource(R.string.train_set_n, set + 1),
                    style = MaterialTheme.typography.bodyMedium,
                    modifier = Modifier.width(52.dp)
                )
                Row(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    modifier = Modifier.horizontalScroll(rememberScrollState())
                ) {
                    listOf(null to stringResource(R.string.set_kind_straight), SetKind.DROP to stringResource(R.string.set_kind_drop), SetKind.REST_PAUSE to stringResource(R.string.set_kind_rest_pause))
                        .forEach { (choice, word) ->
                            FilterChip(
                                selected = kind == choice,
                                onClick = {
                                    onChange(routine.copy(exercises = routine.exercises.mapIndexed { i, e ->
                                        if (i == index) e.withSetKind(set, choice) else e
                                    }))
                                },
                                label = { Text(word, maxLines = 1) }
                            )
                        }
                }
            }
        }
    }
}

/** "Superset A" or "Circuit A", once, above a group's first member. Nothing for anything else. */
@Composable
private fun GroupHeading(label: SetTypes.GroupLabel?) {
    if (label == null || !label.first) return
    Text(text = label.group, style = MaterialTheme.typography.labelLarge, color = dclAccentText())
    Spacer(modifier = Modifier.height(2.dp))
}

/**
 * The space under Outdoor: the newest route and the best distance, time and
 * pace for each kind of activity. All-time rather than the selected day's, so
 * it is still there on a rest day. The rules are [OutdoorRecords].
 *
 * The route is a line on a plain canvas, not a street map — this app has no
 * maps dependency, and the recording and review screens draw it the same way.
 */
@Composable
private fun OutdoorHighlights(
    activities: List<OutdoorActivity>,
    onOpen: (OutdoorActivity) -> Unit,
    /** The run recording now, if any: its live card takes the place of Last route. */
    live: LiveRunState? = null,
    onOpenLive: () -> Unit = {},
    onFinishLive: () -> Unit = {},
    /**
     * Last route beside Personal bests, across the width under Train's two panes, with the map
     * drawn larger than a phone's. False is the phone's stack.
     */
    sideBySide: Boolean = false
) {
    val last = remember(activities) { OutdoorRecords.lastRoute(activities) }
    val bests = remember(activities) { OutdoorRecords.bests(activities) }

    val bestsCard: @Composable (Modifier) -> Unit = { cardModifier ->
        Card(modifier = cardModifier, border = dclCardBorder()) {
            Column(modifier = Modifier.padding(16.dp)) {
                Text(stringResource(R.string.train_personal_bests), style = MaterialTheme.typography.titleMedium,
                    color = dclAccentText())
                Spacer(modifier = Modifier.height(8.dp))
                if (bests.isEmpty()) {
                    Text(
                        stringResource(R.string.train_bests_empty),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                bests.forEachIndexed { index, best ->
                    if (index > 0) Spacer(modifier = Modifier.height(14.dp))
                    Text(
                        stringResource(R.string.train_type_count, best.type.displayName, pluralStringResource(R.plurals.count_activities, best.count, best.count)),
                        style = MaterialTheme.typography.titleSmall
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                    Row(modifier = Modifier.fillMaxWidth()) {
                        OutdoorStat(stringResource(R.string.train_farthest), best.longestDistanceMeters?.let(OutdoorRecords::distanceText) ?: "—")
                        OutdoorStat(stringResource(R.string.dash_longest), best.longestDurationMs?.let(OutdoorRecords::durationText) ?: "—")
                        OutdoorStat(stringResource(R.string.train_fastest_pace), best.fastestPaceSecondsPerMeter?.let(OutdoorRecords::paceText) ?: "—")
                    }
                }
            }
        }
    }

    val lastCard: @Composable (OutdoorActivity, Modifier) -> Unit = { last, cardModifier ->
        Card(
            modifier = cardModifier.clickable { onOpen(last) },
            border = dclCardBorder()
        ) {
            Column(modifier = Modifier.padding(16.dp)) {
                Text(stringResource(R.string.train_last_route), style = MaterialTheme.typography.titleMedium,
                    color = dclAccentText())
                Spacer(modifier = Modifier.height(12.dp))
                val lastAspect = if (sideBySide) 1.6f else 2f
                val lastPoints = remember(last.id, last.routePoints) { last.routePoints.map { it.latitude to it.longitude } }
                RouteMap(
                    points = lastPoints,
                    modifier = Modifier.fillMaxWidth(),
                    aspectRatio = lastAspect,
                    fallback = { m -> RoutePolylineCanvas(routePoints = last.routePoints, modifier = m, aspectRatio = lastAspect) }
                )
                Spacer(modifier = Modifier.height(12.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(last.activityType.displayName, style = MaterialTheme.typography.titleSmall)
                    Text(outdoorActivityDateLabel(last.startedAtEpochMs),
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                Spacer(modifier = Modifier.height(8.dp))
                Row(modifier = Modifier.fillMaxWidth()) {
                    OutdoorStat(stringResource(R.string.outdoor_distance), OutdoorRecords.distanceText(last.distanceMeters))
                    OutdoorStat(stringResource(R.string.outdoor_time), last.durationMs?.let(OutdoorRecords::durationText) ?: "—")
                    OutdoorStat(stringResource(R.string.outdoor_pace),
                        last.averagePaceSecondsPerMeter
                            ?.takeIf { last.distanceMeters >= OutdoorRecords.MINIMUM_PACE_DISTANCE_METERS }
                            ?.let(OutdoorRecords::paceText) ?: "—")
                }
                // Asked once per run shown, on or before its end: never a later estimate.
                FinishedRunHeartRate(last, rememberVO2MaxLine(last.id, last.endedAtEpochMs))
            }
        }
    }

    // While a run records its live card is the first card, in Last route's place.
    val firstCard: (@Composable (Modifier) -> Unit)? = when {
        live != null -> { m -> LiveRunCard(live, LocationTracker.get(LocalContext.current).heartRate, sideBySide, onOpenLive, onFinishLive, m) }
        last != null -> { m -> lastCard(last, m) }
        else -> null
    }

    if (firstCard != null && sideBySide) {
        Row(
            modifier = Modifier.fillMaxWidth().height(IntrinsicSize.Min),
            horizontalArrangement = Arrangement.spacedBy(AdaptiveLayout.PANE_GAP_DP.dp)
        ) {
            firstCard(Modifier.weight(1f).fillMaxHeight())
            bestsCard(Modifier.weight(1f).fillMaxHeight())
        }
    } else {
        if (firstCard != null) {
            firstCard(Modifier.fillMaxWidth())
            Spacer(modifier = Modifier.height(16.dp))
        }
        bestsCard(Modifier.fillMaxWidth())
    }
}

/** What Train's live card reads from the tracker. */
internal class LiveRunState(
    val type: OutdoorActivityType,
    val points: List<RoutePoint>,
    val startedAtEpochMs: Long
)

/**
 * Train's card for the run recording now: the route so far, Time, Distance and Pace, and the two
 * things a person does with it. It is shown whenever the tracker records, so a run is never
 * stranded with its screen closed. The numbers are [LiveRunStats], the same function the
 * recording screen reads; a once-a-second ticker keeps the time moving between fixes.
 */
@Composable
private fun LiveRunCard(
    live: LiveRunState,
    heartRate: RunHeartRateController,
    sideBySide: Boolean,
    onOpen: () -> Unit,
    onFinish: () -> Unit,
    modifier: Modifier = Modifier
) {
    var nowMs by remember { mutableStateOf(System.currentTimeMillis()) }
    LaunchedEffect(live.startedAtEpochMs) {
        while (true) {
            nowMs = System.currentTimeMillis()
            delay(1_000L)
        }
    }
    val stats = LiveRunStats.compute(live.points, live.startedAtEpochMs, nowMs)
    // Asked once while this card shows, held in state: the 1 s tick never queries.
    val vo2MaxLine = rememberVO2MaxLine(live.startedAtEpochMs, VO2MaxLookup.LATEST)
    val finishingRuns by heartRate.finishingRuns.collectAsState()
    val finishing = live.startedAtEpochMs in finishingRuns

    Card(modifier = modifier, border = dclCardBorder()) {
        Column(modifier = Modifier.padding(16.dp)) {
            Text(stringResource(R.string.train_recording, live.type.displayName), style = MaterialTheme.typography.titleMedium,
                color = dclAccentText())
            Spacer(modifier = Modifier.height(12.dp))
            val aspect = if (sideBySide) 1.6f else 2f
            // With no line yet the route view falls back to the canvas, which says "Waiting for GPS…".
            val mapPoints = remember(live.points) { live.points.map { it.latitude to it.longitude } }
            RouteMap(
                points = mapPoints,
                modifier = Modifier.fillMaxWidth(),
                aspectRatio = aspect,
                fallback = { m -> RoutePolylineCanvas(routePoints = live.points, modifier = m, aspectRatio = aspect) }
            )
            Spacer(modifier = Modifier.height(12.dp))
            Row(modifier = Modifier.fillMaxWidth()) {
                OutdoorStat(stringResource(R.string.outdoor_time), stats.elapsedText())
                OutdoorStat(stringResource(R.string.outdoor_distance), stats.distanceText())
                OutdoorStat(stringResource(R.string.outdoor_pace), stats.paceText())
            }
            // Read here, with this composable's own tick, so the number goes to a dash at ten
            // seconds without anything else changing.
            LiveRunExtrasBlock(LiveRunExtras(heartRate.liveHeartRate(nowMs), vo2MaxLine))
            Spacer(modifier = Modifier.height(12.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp), modifier = Modifier.fillMaxWidth()) {
                OutlinedButton(onClick = onOpen, modifier = Modifier.weight(1f), colors = dclOutlinedButtonColors()) {
                    Text(stringResource(R.string.common_open))
                }
                // Disabled while this run's Finish waits on Health Connect (up to 10 s), so a tap is
                // never silently ignored. Cancel stays live: a Discard in that window still wins.
                Button(onClick = onFinish, enabled = !finishing, modifier = Modifier.weight(1f)) {
                    Text(stringResource(R.string.rec_finish))
                }
            }
        }
    }
}

@Composable
private fun RowScope.OutdoorStat(label: String, value: String) {
    Column(modifier = Modifier.weight(1f)) {
        Text(label, style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(value, style = MaterialTheme.typography.titleMedium, maxLines = 1)
    }
}

@Composable
private fun OutdoorActivityRow(
    activity: OutdoorActivity,
    onClick: () -> Unit
) {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick), border = dclCardBorder()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column {
                Text(text = activity.activityType.displayName, style = MaterialTheme.typography.titleMedium)
                Text(
                    text = outdoorActivityDateLabel(activity.startedAtEpochMs),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Column(horizontalAlignment = Alignment.End) {
                Text(text = activity.formattedDistanceMiles(), style = MaterialTheme.typography.bodyLarge)
                Text(
                    text = activity.formattedDuration(),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

private fun outdoorActivityDateLabel(startedAtEpochMs: Long): String =
    L10n.dateFormat("EEE, MMM d", "EEEMMMd").format(Date(startedAtEpochMs))

@Composable
private fun SessionCard(
    session: WorkoutSession,
    focus: TrainingFocus,
    /** This workout is the live session: each set gets a done tick. */
    live: Boolean,
    /** The sets ticked done in it, on this phone only. */
    done: Set<String>,
    /** "Start live session" is offered: the workout is today's. */
    canStartLive: Boolean,
    plateSetup: PlateSetup,
    onStartLive: () -> Unit,
    onEndLive: () -> Unit,
    onTick: (setId: String, done: Boolean) -> Unit,
    onSetsRemoved: (Collection<String>) -> Unit,
    known: List<LoggedExercise>,
    equipmentOptions: List<String>,
    lastFor: (String, String) -> LoggedExercise?,
    logsPerSide: (String) -> Boolean,
    onLogsPerSideChange: (String, Boolean) -> Unit,
    /** The next weight for an exercise of this session, given whether it is logged per side. */
    nextWeight: (LoggedExercise, Boolean) -> ProgressionRule.Suggestion?,
    warmup: (LoggedExercise, Boolean) -> WarmupSuggestion.Line?,
    onChange: (WorkoutSession) -> Unit,
    /** Saves straight away, outside any screen scope: the name's last edit as the card goes. */
    onSaveNow: suspend (WorkoutSession) -> Unit,
    onDelete: () -> Unit,
    onExerciseRemoved: (LoggedExercise, index: Int) -> Unit,
    onSaveAsRoutine: (String, String) -> Unit
) {
    var addingExercise by rememberSaveable(session.id) { mutableStateOf(false) }

    var savingRoutine by rememberSaveable(session.id) { mutableStateOf(false) }
    var routineName by rememberSaveable(session.id) { mutableStateOf("") }
    var routineFolder by rememberSaveable(session.id) { mutableStateOf("") }
    var confirmingDelete by rememberSaveable(session.id) { mutableStateOf(false) }

    // The name is typed into local state and saved once typing pauses, or when the field
    // loses focus, or when the card leaves the screen. Saving every keystroke rewrote the
    // whole log file per character, and a slow write landing after a fast one could put
    // back letters already deleted.
    var nameText by rememberSaveable(session.id) { mutableStateOf(session.name) }
    var nameFocused by remember { mutableStateOf(false) }
    val latestSession by rememberUpdatedState(session)
    val latestOnChange by rememberUpdatedState(onChange)
    val feedback = LocalAppFeedback.current
    // A name changed from elsewhere (a restore) is taken up while nobody is typing here.
    LaunchedEffect(session.name) {
        if (!nameFocused && session.name != nameText) nameText = session.name
    }
    LaunchedEffect(nameText) {
        if (nameText == latestSession.name) return@LaunchedEffect
        delay(NAME_SAVE_DEBOUNCE_MS)
        latestOnChange(latestSession.copy(name = nameText))
    }
    DisposableEffect(session.id) {
        onDispose {
            // The screen's scope is going too, so the last few letters go out in the app's.
            val pending = latestSession.takeIf { it.name != nameText }?.copy(name = nameText)
            if (pending != null) feedback.scope.launch { onSaveNow(pending) }
        }
    }
    // Every other change to the session carries the name as typed, so an edit to a set
    // made inside the debounce window does not save the old name back over it.
    val commit: (WorkoutSession) -> Unit = { updated -> onChange(updated.copy(name = nameText)) }

    Card(modifier = Modifier.fillMaxWidth(), border = dclCardBorder()) {
        Column(modifier = Modifier.padding(16.dp)) {
            NameField(
                value = nameText,
                onValueChange = { nameText = it },
                label = stringResource(R.string.train_workout_name),
                modifier = Modifier.onFocusChanged { state ->
                    if (nameFocused && !state.isFocused && nameText != latestSession.name) {
                        latestOnChange(latestSession.copy(name = nameText))
                    }
                    nameFocused = state.isFocused
                }
            )

            if (session.setCount > 0) {
                Spacer(modifier = Modifier.height(8.dp))
                Text(
                    text = focusSummary(session, focus),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            // Only a session the watch ran and measured has one.
            HeartRateLines.session(session)?.let { line ->
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = line,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            Spacer(modifier = Modifier.height(12.dp))

            // Labelled as the routine or the coach's plan labelled them: a group is copied onto the
            // day when it starts. "Superset A" above the first member, "A1 · ..." on each.
            val groupLabels = SetTypes.labels(session.exercises.map { it.group })
            session.exercises.forEachIndexed { exerciseIndex, exercise ->
                ExerciseBlock(
                    exercise = exercise,
                    groupLabel = groupLabels[exerciseIndex],
                    focus = focus,
                    live = live,
                    done = done,
                    plateSetup = plateSetup,
                    onTick = onTick,
                    previous = lastFor(exercise.name, exercise.equipment)
                        .takeIf { it?.id != exercise.id },
                    logsPerSide = logsPerSide,
                    onLogsPerSideChange = onLogsPerSideChange,
                    nextWeight = nextWeight,
                    warmup = warmup,
                    onChange = { updated ->
                        // A set deleted takes its tick, and a rest it started, with it.
                        val gone = exercise.sets.map { it.id } - updated.sets.map { it.id }.toSet()
                        if (gone.isNotEmpty()) onSetsRemoved(gone)
                        commit(
                            session.copy(
                                exercises = session.exercises.map {
                                    if (it.id == updated.id) updated else it
                                }
                            )
                        )
                    },
                    onRemove = {
                        onSetsRemoved(exercise.sets.map { it.id })
                        val index = session.exercises.indexOfFirst { it.id == exercise.id }
                        commit(
                            session.copy(
                                exercises = session.exercises.filterNot { it.id == exercise.id }
                            )
                        )
                        onExerciseRemoved(exercise, index)
                    }
                )
                Spacer(modifier = Modifier.height(12.dp))
            }

            LiveSessionControl(live = live, canStart = canStartLive, onStart = onStartLive, onEnd = onEndLive)

            if (addingExercise) {
                ExercisePickerPanel(
                    known = known,
                    equipmentOptions = equipmentOptions,
                    onAdd = { name, equipment ->
                        commit(
                            session.copy(
                                exercises = session.exercises + LoggedExercise(
                                    name = name.trim(),
                                    equipment = equipment.trim()
                                )
                            )
                        )
                        addingExercise = false
                    },
                    onCancel = { addingExercise = false }
                )
            } else if (savingRoutine) {
                NameField(
                    value = routineName,
                    onValueChange = { routineName = it },
                    label = stringResource(R.string.routine_name)
                )
                Spacer(modifier = Modifier.height(12.dp))
                NameField(
                    value = routineFolder,
                    onValueChange = { routineFolder = it },
                    label = stringResource(R.string.train_folder_optional)
                )
                Spacer(modifier = Modifier.height(12.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    Button(
                        onClick = {
                            onSaveAsRoutine(routineName.trim(), routineFolder.trim())
                            routineName = ""
                            routineFolder = ""
                            savingRoutine = false
                        },
                        enabled = routineName.isNotBlank() && session.exercises.isNotEmpty()
                    ) {
                        Text(stringResource(R.string.train_save_routine))
                    }
                    OutlinedButton(onClick = { savingRoutine = false }, colors = dclOutlinedButtonColors()) { Text(stringResource(R.string.common_cancel)) }
                }
            } else {
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    OutlinedButton(onClick = { addingExercise = true }, colors = dclOutlinedButtonColors()) { Text(stringResource(R.string.train_add_exercise)) }
                    if (session.exercises.isNotEmpty()) {
                        OutlinedButton(onClick = {
                            routineName = nameText
                            savingRoutine = true
                        }, colors = dclOutlinedButtonColors()) {
                            Text(stringResource(R.string.train_save_as_routine))
                        }
                    }
                }
                Spacer(modifier = Modifier.height(4.dp))
                TextButton(onClick = { confirmingDelete = true }, colors = dclTextButtonColors()) { Text(stringResource(R.string.train_delete_workout)) }
            }
        }
    }

    // Every set in it goes, and the only other copy is a backup file someone may never
    // have saved: asked, not undone.
    if (confirmingDelete) {
        val label = nameText.trim().ifEmpty { stringResource(R.string.train_this_workout) }
        AlertDialog(
            onDismissRequest = { confirmingDelete = false },
            title = { Text(stringResource(R.string.common_delete_named_q, label)) },
            text = {
                Text(
                    pluralStringResource(R.plurals.train_delete_sets, session.setCount, session.setCount)
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    confirmingDelete = false
                    // Nothing pending, so the card going away has no name left to save.
                    nameText = session.name
                    onDelete()
                }, colors = dclTextButtonColors()) { Text(stringResource(R.string.common_delete)) }
            },
            dismissButton = {
                TextButton(onClick = { confirmingDelete = false }, colors = dclTextButtonColors()) { Text(stringResource(R.string.common_keep)) }
            }
        )
    }
}

/** How long the workout name waits after the last keystroke before it is saved. */
private const val NAME_SAVE_DEBOUNCE_MS = 500L

@Composable
private fun ExerciseBlock(
    exercise: LoggedExercise,
    /** Its place in a superset or circuit, or null. */
    groupLabel: SetTypes.GroupLabel?,
    focus: TrainingFocus,
    live: Boolean,
    done: Set<String>,
    plateSetup: PlateSetup,
    onTick: (setId: String, done: Boolean) -> Unit,
    previous: LoggedExercise?,
    logsPerSide: (String) -> Boolean,
    onLogsPerSideChange: (String, Boolean) -> Unit,
    nextWeight: (LoggedExercise, Boolean) -> ProgressionRule.Suggestion?,
    /** The warm-up line for an exercise, given whether it is logged per side ([WarmupSuggestion]). */
    warmup: (LoggedExercise, Boolean) -> WarmupSuggestion.Line?,
    onChange: (LoggedExercise) -> Unit,
    onRemove: () -> Unit
) {
    var addingSet by rememberSaveable(exercise.id) { mutableStateOf(false) }

    // Seeded from the stored preference, which falls back to the name's own
    // guess only while nobody has answered. Toggling writes the answer through,
    // so it is remembered for this lift everywhere, not for this card.
    var perSide by rememberSaveable(exercise.matchKey) {
        mutableStateOf(logsPerSide(exercise.matchKey))
    }

    Column(modifier = Modifier.fillMaxWidth()) {
        GroupHeading(groupLabel)
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            // The name takes the space that is left and wraps; Remove keeps
            // its own width. Without the weight they compete, and a long name
            // -- which every library name is -- squeezed "Remove" down to one
            // letter per line.
            Text(
                text = SetTypes.heading(exercise.displayName, groupLabel),
                style = MaterialTheme.typography.titleMedium,
                modifier = Modifier.weight(1f, fill = false)
            )
            Spacer(modifier = Modifier.width(8.dp))
            TextButton(onClick = onRemove, colors = dclTextButtonColors()) { Text(stringResource(R.string.common_remove), maxLines = 1) }
        }

        previous?.let { last ->
            if (last.sets.isNotEmpty()) {
                Text(
                    text = stringResource(R.string.train_last_time, last.sets.joinToString("  ") { formatSet(it) }),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }

        // Offered on every exercise, ticked to start only when the name looks
        // unilateral. With it off the rest of this block is exactly what it was
        // before sides existed.
        // What the coach asked for, when it said anything about sides: the
        // sided sets are not laid out as rows (nothing is logged until it is
        // done), so this is where their numbers are. "Each side · L 4 · R 3"
        // for the seven-set case, whose extra left set is listed with its L.
        exercise.prescribed?.takeIf { exercise.eachSide || it.any { set -> set.side != null } }?.let { asked ->
            val targets = PerSideLogging.prescribedTargets(asked, exercise.eachSide)
            Text(
                text = (if (exercise.eachSide) stringResource(R.string.train_each_side_targets, targets.left, targets.right) + "\n" else "") +
                    stringResource(R.string.train_coach_line, asked.indices.joinToString(", ") { i ->
                        formatPrescribed(asked[i]) + SetTypes.suffix(SetTypes.kindAt(asked, i) { it.kind })
                    }),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }

        // Against the coach's prescription when it has sides in it -- "L 1/3 ·
        // R 0/3", and "L 4/3" when over, never capped. On its own line: it is
        // longer than the plain count and would squeeze the chip beside it.
        PerSideLogging.targetsLabel(exercise)?.let { targets ->
            Text(
                text = targets,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }

        // The next weight, with why, for an exercise of the lifter's own routine (ProgressionRule):
        // none for a coach's booking, a lift logged a side at a time, or a first session. "Use" puts
        // it in the rows the routine laid out and nothing else.
        nextWeight(exercise, perSide)?.let { suggestion ->
            Text(
                text = ProgressionRule.line(suggestion.next),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            if (ProgressionRule.open(exercise.sets, suggestion.laidOut, suggestion.next.weight, done).isNotEmpty()) {
                TextButton(
                    onClick = { onChange(ProgressionRule.use(exercise, suggestion, done)) },
                    colors = dclTextButtonColors()
                ) { Text(ProgressionRule.useLabel(suggestion.next)) }
            }
        }

        // "Warmups for 225 lb: 45 x 10 · 90 x 5 · 135 x 3 · 180 x 2" with Add, under the next weight.
        // Add puts them before the first working set, not ticked; the line then goes.
        warmup(exercise, perSide)?.let { line ->
            Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = line.text,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.weight(1f)
                )
                TextButton(
                    onClick = { onChange(WarmupSuggestion.add(exercise, line)) },
                    colors = dclTextButtonColors()
                ) { Text(stringResource(R.string.common_add)) }
            }
        }

        Spacer(modifier = Modifier.height(4.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            // The preference itself, not whether L / R happens to be offered: a
            // named set from the coach offers them without switching this on.
            FilterChip(
                selected = perSide,
                onClick = {
                    perSide = !perSide
                    onLogsPerSideChange(exercise.matchKey, perSide)
                },
                label = { Text(stringResource(R.string.train_left_right_separately), maxLines = 1) }
            )
            if (perSide && exercise.prescribed == null) {
                PerSideLogging.sideCountLabel(exercise)?.let { counts ->
                    Spacer(modifier = Modifier.width(12.dp))
                    // The whole point of the line: a side one set behind is visible
                    // without counting rows.
                    Text(
                        text = counts,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(4.dp))

        // The bar this lift is loaded on, if it is, for the plate line.
        val bar = BarKind.of(exercise.name, exercise.equipment)
        exercise.sets.forEachIndexed { index, set ->
            val ticked = set.id in done
            var setMenu by remember(set.id) { mutableStateOf(false) }
            // Warmup or Working: a long press on the row, as LIFT iPhone's set editor has it. The
            // other way to say it is the Working / Warmup choice when the set is added.
            val markLabel = stringResource(if (set.isWarmup) R.string.train_mark_working else R.string.train_mark_warmup)
            val toggleWarmup = {
                onChange(exercise.copy(sets = exercise.sets.map { if (it.id == set.id) it.copy(isWarmup = !it.isWarmup) else it }))
            }
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .pointerInput(set.id) { detectTapGestures(onLongPress = { setMenu = true }) }
                    .semantics { customActions = listOf(CustomAccessibilityAction(markLabel) { toggleWarmup(); true }) }
                    .padding(vertical = 4.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        // "drop" or "rest-pause" when the plan asked for one: "3.  50 x 10 drop".
                        // A warm-up reads in the secondary color with "warmup" beside it.
                        text = "${index + 1}.  ${formatSet(set)}" +
                            SetTypes.suffix(SetTypes.kindAt(exercise.sets, index) { it.kind }) +
                            (if (set.isWarmup) stringResource(R.string.train_warmup_suffix) else ""),
                        style = MaterialTheme.typography.bodyLarge,
                        color = if (set.isWarmup) MaterialTheme.colorScheme.onSurfaceVariant else Color.Unspecified
                    )
                    DropdownMenu(expanded = setMenu, onDismissRequest = { setMenu = false }) {
                        DropdownMenuItem(text = { Text(markLabel) }, onClick = {
                            setMenu = false
                            toggleWarmup()
                        })
                    }
                    // The highest heart rate the watch measured around the set, when it measured
                    // one. Muted and nothing more: shown, never graded.
                    HeartRateLines.set(set.maxBpm)?.let { line ->
                        Text(
                            text = line,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    // What to load, on a set still to do: this build's rows have no editor to show it in.
                    if (live && !ticked && focus.showWeight) {
                        PlateLine(weightLb = set.weightLb, bar = bar, setup = plateSetup)
                    }
                }
                if (live) DoneTick(number = index + 1, ticked = ticked) { onTick(set.id, !ticked) }
                TextButton(onClick = {
                    onChange(exercise.copy(sets = exercise.sets.filterNot { it.id == set.id }))
                }, colors = dclTextButtonColors()) {
                    Text("x")
                }
            }
        }

        if (addingSet) {
            // A named set from the coach on a lift not logged per side offers L
            // and R, with Both, until it is logged.
            val pending = PerSideLogging.pendingNamedSide(exercise, perSide)
            // The side this set starts on: the one the next unfilled prescribed
            // set names, otherwise whichever has fewer today, so the control
            // alternates by itself and a pair costs one extra tap.
            val startingSide = if (perSide || pending) PerSideLogging.startingSide(exercise) else null
            SetForm(
                focus = focus,
                bar = BarKind.of(exercise.name, exercise.equipment),
                plateSetup = plateSetup,
                // "Same as last": this side's own last set if it has one,
                // otherwise the set just logged — which on the second side of a
                // pair is the first side's, the numbers most people are about
                // to match.
                previousSet = exercise.sets(startingSide).lastOrNull()
                    ?: exercise.sets.lastOrNull()
                    ?: previous?.sets?.lastOrNull { it.side == startingSide }
                    ?: previous?.sets?.lastOrNull(),
                // A coach's prescription for a side comes first: the next set it
                // asks for on that side is what the lifter is about to do.
                prescribedFor = { side ->
                    exercise.prescribed?.let { PerSideLogging.prescribedSetFor(it, exercise.eachSide, exercise.sets, side) }
                },
                startingSide = startingSide,
                offerBoth = pending,
                onAdd = { newSet ->
                    onChange(exercise.copy(sets = exercise.sets + newSet))
                    addingSet = false
                },
                onCancel = { addingSet = false }
            )
        } else {
            OutlinedButton(onClick = { addingSet = true }, colors = dclOutlinedButtonColors()) { Text(stringResource(R.string.train_add_set)) }
        }
    }
}

@Composable
private fun SetForm(
    focus: TrainingFocus,
    /** The bar the lift is loaded on, for the plate line under the weight; null for none. */
    bar: BarKind?,
    plateSetup: PlateSetup,
    previousSet: WorkoutSet?,
    /** The coach's next prescribed set on a side, to prefill from before [previousSet]; null for none. */
    prescribedFor: (SetSide?) -> PrescribedSet?,
    /**
     * Null means this exercise is not logged per side, and no L/R control is
     * drawn at all -- unless [offerBoth], where null is Both.
     */
    startingSide: SetSide?,
    /** L and R with Both beside them: a coach's named set on a lift not logged per side. */
    offerBoth: Boolean,
    onAdd: (WorkoutSet) -> Unit,
    onCancel: () -> Unit
) {
    // Held as the enum's name rather than the enum: what rememberSaveable can
    // put in a Bundle is what survives a rotation mid-set.
    var sideName by rememberSaveable { mutableStateOf(startingSide?.name) }
    val side = sideName?.let { name -> SetSide.entries.firstOrNull { it.name == name } }
    // The coach's set, when there is one for this side, is the whole guess: a
    // weight the coach left blank ("you pick") stays blank rather than being
    // filled from the last set.
    val asked = prescribedFor(startingSide)
    var weight by rememberSaveable {
        mutableStateOf((if (asked != null) asked.weightLb else previousSet?.weightLb)?.trimZero() ?: "")
    }
    // The set before is the best guess there is; the focus only has to answer
    // for the first one, where 5 and 10 are different training decisions.
    var reps by rememberSaveable {
        mutableStateOf(
            if (asked != null) asked.reps?.toString() ?: ""
            else previousSet?.reps?.toString() ?: focus.defaultReps?.toString() ?: ""
        )
    }
    var rpe by rememberSaveable { mutableStateOf(asked?.rpe?.let { EffortDisplay.fieldText(it) } ?: "") }
    // Working or Warmup, LIFT iPhone's two words. Working unless said.
    var warmup by rememberSaveable { mutableStateOf(false) }
    var time by rememberSaveable { mutableStateOf(asked?.durationSec?.let(::durationInput) ?: "") }
    var distance by rememberSaveable {
        mutableStateOf((if (asked != null) asked.distanceMeters else previousSet?.distanceMeters)?.trimZero() ?: "")
    }
    // Until a number is typed, switching sides refills the form from the
    // coach's next set on the new side, when there is one. After, what was
    // typed stays: the prescription suggests, the lifter decides.
    var typed by rememberSaveable { mutableStateOf(false) }
    fun chooseSide(option: SetSide?) {
        sideName = option?.name
        val next = prescribedFor(option) ?: return
        if (typed) return
        weight = next.weightLb?.trimZero() ?: ""
        reps = next.reps?.toString() ?: ""
        rpe = next.rpe?.let { EffortDisplay.fieldText(it) } ?: ""
        time = next.durationSec?.let(::durationInput) ?: ""
        distance = next.distanceMeters?.trimZero() ?: ""
    }

    Column(modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp)) {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            FilterChip(selected = !warmup, onClick = { warmup = false }, label = { Text(stringResource(R.string.train_working)) })
            FilterChip(selected = warmup, onClick = { warmup = true }, label = { Text(stringResource(R.string.train_warmup)) })
        }
        Spacer(modifier = Modifier.height(8.dp))
        if (startingSide != null || offerBoth) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                if (offerBoth) {
                    FilterChip(
                        selected = side == null,
                        onClick = { chooseSide(null) },
                        label = { Text(stringResource(R.string.side_both)) }
                    )
                }
                SetSide.entries.forEach { option ->
                    FilterChip(
                        selected = side == option,
                        onClick = { chooseSide(option) },
                        label = { Text(option.label) }
                    )
                }
            }
            Spacer(modifier = Modifier.height(8.dp))
        }
        if (focus.showWeight) {
            NumberField(value = weight, onValueChange = { weight = it; typed = true }, label = stringResource(R.string.field_weight_lb))
            PlateLine(weightLb = weight.toDoubleOrNull(), bar = bar, setup = plateSetup, modifier = Modifier.padding(top = 4.dp))
            Spacer(modifier = Modifier.height(8.dp))
        }
        if (focus.showReps) {
            NumberField(value = reps, onValueChange = { reps = it; typed = true }, label = stringResource(R.string.field_reps))
            Spacer(modifier = Modifier.height(8.dp))
        }
        if (focus.showRpe) {
            NumberField(value = rpe, onValueChange = { rpe = it; typed = true }, label = EffortDisplay.label())
            Spacer(modifier = Modifier.height(8.dp))
        }
        if (focus.showTime) {
            NameField(value = time, onValueChange = { time = it; typed = true }, label = stringResource(R.string.field_time_mmss))
            Spacer(modifier = Modifier.height(8.dp))
        }
        if (focus.showDistance) {
            NumberField(value = distance, onValueChange = { distance = it; typed = true }, label = stringResource(R.string.field_distance_m))
            Spacer(modifier = Modifier.height(8.dp))
        }

        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Button(onClick = {
                val set = WorkoutSet(
                    weightLb = weight.toDoubleOrNull(),
                    reps = reps.toIntOrNull(),
                    // A typed RIR is stored as the RPE it means: RIR 2 is RPE 8.
                    rpe = EffortDisplay.toStored(rpe),
                    durationSec = parseDuration(time),
                    distanceMeters = distance.toDoubleOrNull(),
                    side = side,
                    isWarmup = warmup,
                    // The kind of the coach's set this one answers, as a pre-filled set carries it:
                    // what was asked, so the row can say "drop". See SetTypes.
                    kind = prescribedFor(side)?.kind
                )
                if (!set.isEmpty) onAdd(set)
            }) {
                Text(stringResource(R.string.train_add_set))
            }
            OutlinedButton(onClick = onCancel, colors = dclOutlinedButtonColors()) { Text(stringResource(R.string.common_cancel)) }
        }
    }
}

/**
 * "Start live session" on today's workout, or "Live session" and End once it is: the iPhone's
 * optional overlay -- a workout is complete without ever starting one.
 */
@Composable
private fun LiveSessionControl(live: Boolean, canStart: Boolean, onStart: () -> Unit, onEnd: () -> Unit) {
    if (live) {
        Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text(
                text = stringResource(R.string.train_live_session),
                style = MaterialTheme.typography.titleSmall,
                color = dclAccentText(),
                modifier = Modifier.weight(1f)
            )
            TextButton(onClick = onEnd, colors = dclTextButtonColors()) { Text(stringResource(R.string.train_end)) }
        }
        Spacer(modifier = Modifier.height(4.dp))
    } else if (canStart) {
        TextButton(onClick = onStart, colors = dclTextButtonColors()) { Text(stringResource(R.string.train_start_live)) }
        Spacer(modifier = Modifier.height(4.dp))
    }
}

/** Done, during a live session. Ticking starts the rest; unticking takes back the rest this set started, and only that one. */
@Composable
private fun DoneTick(number: Int, ticked: Boolean, onToggle: () -> Unit) {
    val color = if (ticked) dclAccentText() else MaterialTheme.colorScheme.onSurfaceVariant
    val check = MaterialTheme.colorScheme.surface
    Box(
        modifier = Modifier
            .size(48.dp)
            .toggleable(value = ticked, role = Role.Checkbox, onValueChange = { onToggle() })
            .semantics {
                contentDescription = L10n.s(R.string.train_set_done_a11y, number)
                stateDescription = L10n.s(if (ticked) R.string.common_done else R.string.train_not_done)
            },
        contentAlignment = Alignment.Center
    ) {
        Canvas(modifier = Modifier.size(22.dp)) {
            val stroke = 2.dp.toPx()
            if (ticked) {
                drawCircle(color = color)
                val path = Path().apply {
                    moveTo(size.width * 0.28f, size.height * 0.52f)
                    lineTo(size.width * 0.44f, size.height * 0.68f)
                    lineTo(size.width * 0.73f, size.height * 0.36f)
                }
                drawPath(path, color = check, style = Stroke(width = stroke, cap = StrokeCap.Round))
            } else {
                drawCircle(color = color, radius = size.minDimension / 2 - stroke / 2, style = Stroke(width = stroke))
            }
        }
    }
}

/* ---------- formatting ---------- */

/**
 * One logged set: "185 x 5", "185 x 5 L", "5 reps".
 *
 * The numbers come from [PlanLog.setNumbers], which prints the asked and the logged rows of the
 * week card with them: a set has to read the same way here and there, or that card would be
 * comparing two different sentences rather than two sets. The side is added here because this list
 * is flat — the card groups its sets by side and would otherwise say it twice.
 */
private fun formatSet(set: WorkoutSet): String {
    val numbers = PlanLog.setNumbers(
        weightLb = set.weightLb,
        reps = set.reps,
        rpe = set.rpe,
        durationSec = set.durationSec,
        distanceMeters = set.distanceMeters
    ) ?: return "-"
    // "185 x 5 L". A both-sided set says nothing, because saying "both" on
    // every bench press set would be noise on every screen.
    return numbers + (set.side?.let { " ${it.short}" } ?: "")
}

/** A coach's set: "40 x 8", "40 x 8 L", "600 s"-style as [formatSet] writes a logged one. */
private fun formatPrescribed(set: PrescribedSet): String = formatSet(
    WorkoutSet(
        weightLb = set.weightLb,
        reps = set.reps,
        rpe = set.rpe,
        durationSec = set.durationSec,
        distanceMeters = set.distanceMeters,
        side = set.side
    )
).let { if (it == "-") L10n.s(R.string.train_as_written) else it }

private fun formatDuration(seconds: Int): String =
    if (seconds >= 60) "${seconds / 60}:${(seconds % 60).toString().padStart(2, '0')}"
    else "${seconds}s"

/** A duration as the Time field reads it back: "10:00", or plain seconds under a minute. */
private fun durationInput(seconds: Int): String =
    if (seconds >= 60) formatDuration(seconds) else seconds.toString()

private fun parseDuration(input: String): Int? {
    val text = input.trim()
    if (text.isEmpty()) return null
    if (text.contains(":")) {
        val bits = text.split(":")
        val minutes = bits.getOrNull(0)?.trim()?.toIntOrNull() ?: return null
        val seconds = bits.getOrNull(1)?.trim()?.toIntOrNull() ?: return null
        return minutes * 60 + seconds
    }
    return text.toIntOrNull()
}

private fun Double.trimZero(): String =
    if (this == this.roundToInt().toDouble()) this.roundToInt().toString() else this.toString()

/* ---------- date helpers ---------- */

private fun workoutFormatter() = SimpleDateFormat("yyyy-MM-dd", Locale.US)

private fun shiftWorkoutDate(key: String, days: Int): String {
    val fmt = workoutFormatter()
    val calendar = Calendar.getInstance()
    calendar.time = try {
        fmt.parse(key) ?: Date()
    } catch (e: Exception) {
        Date()
    }
    calendar.add(Calendar.DAY_OF_YEAR, days)
    return fmt.format(calendar.time)
}

private fun workoutDateLabel(key: String): String {
    val today = todayKey()
    return when (key) {
        today -> L10n.s(R.string.common_today)
        shiftWorkoutDate(today, -1) -> L10n.s(R.string.common_yesterday)
        else -> try {
            val parsed = workoutFormatter().parse(key)
            if (parsed != null) L10n.dateFormat("EEE, MMM d", "EEEMMMd").format(parsed) else key
        } catch (e: Exception) {
            key
        }
    }
}

@Composable
private fun WorkoutDateNavigator(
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
        Text(text = workoutDateLabel(date), style = MaterialTheme.typography.headlineSmall)
        TextButton(onClick = onNext, enabled = !isToday, colors = dclTextButtonColors()) { Text(stringResource(R.string.common_next)) }
    }
}

/**
 * A ready-made split, before it is yours.
 *
 * Deliberately not a [RoutineCard]: there is no Start and no Delete, because
 * neither means anything yet. Adding copies it into your routines, where the
 * real card takes over — so there is exactly one place that starts a workout
 * and one place that deletes one.
 */
@Composable
private fun StarterSplitCard(
    routine: Routine,
    onAdd: () -> Unit,
    modifier: Modifier = Modifier.fillMaxWidth()
) {
    Card(modifier = modifier, border = dclCardBorder()) {
        Column(modifier = Modifier.padding(16.dp)) {
            Text(text = routine.name, style = MaterialTheme.typography.titleMedium)
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = stringResource(
                    R.string.train_routine_summary,
                    pluralStringResource(R.plurals.count_exercises, routine.exercises.size, routine.exercises.size),
                    pluralStringResource(R.plurals.count_sets_always, routine.exercises.sumOf { it.targetSets }, routine.exercises.sumOf { it.targetSets })
                ),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(modifier = Modifier.height(2.dp))
            Text(
                // Names only, no equipment, clipped to two lines. The full
                // preview is unreadable here: these are library names, and
                // "Barbell Bench Press - Medium Grip (Barbell)" five times
                // over is a paragraph, not a summary. The detail is one tap
                // away once it is their routine.
                text = routine.exercises.joinToString(", ") { it.name },
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
            Spacer(modifier = Modifier.height(12.dp))
            OutlinedButton(onClick = onAdd, colors = dclOutlinedButtonColors()) { Text(stringResource(R.string.train_add_to_routines)) }
        }
    }
}

/**
 * A strength split that fits (item 29): its routines and their exercises, shown before anything is
 * saved, and "Add these 3 routines" -- only the ones not saved yet reach here.
 */
@Composable
private fun SplitOfferCard(
    folder: String,
    routines: List<Routine>,
    onAdd: () -> Unit,
    modifier: Modifier = Modifier.fillMaxWidth()
) {
    Card(modifier = modifier, border = dclCardBorder()) {
        Column(modifier = Modifier.padding(16.dp)) {
            Text(text = folder, style = MaterialTheme.typography.titleMedium)
            routines.forEach { routine ->
                Spacer(modifier = Modifier.height(8.dp))
                Text(text = routine.name, style = MaterialTheme.typography.bodyLarge)
                routine.exercises.forEach { exercise ->
                    Text(
                        text = "${exercise.name} · ${exercise.summary}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
            Spacer(modifier = Modifier.height(12.dp))
            OutlinedButton(onClick = onAdd, colors = dclOutlinedButtonColors()) {
                Text(StarterSplitChoice.addLabel(routines.size))
            }
        }
    }
}

/** "Gym: Home", a menu of every gym; choosing one makes it current. Two or more gyms only. */
@Composable
private fun GymMenu(gyms: Gyms, onSelect: (String) -> Unit) {
    var open by remember { mutableStateOf(false) }
    Box {
        OutlinedButton(onClick = { open = true }, colors = dclOutlinedButtonColors()) {
            Text(Gyms.menuLabel(gyms.currentGym))
        }
        DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
            gyms.gyms.forEach { gym ->
                DropdownMenuItem(
                    text = { Text(gym.name + if (gym.id == gyms.current) "  ✓" else "") },
                    onClick = {
                        open = false
                        onSelect(gym.id)
                    }
                )
            }
        }
    }
}

/**
 * "A lighter week?" (item 22): the kit's lines with "Start a lighter week" and "Not now", or during
 * one, "Lighter week until Tue, Dec 9" with "End it now". Never colored: a suggestion, not a grade.
 */
@Composable
private fun LighterWeekCard(
    active: LighterWeek.Window?,
    lines: List<String>,
    onStart: () -> Unit,
    onNotNow: () -> Unit,
    onEnd: () -> Unit
) {
    Card(modifier = Modifier.fillMaxWidth(), border = dclCardBorder()) {
        Column(modifier = Modifier.padding(16.dp)) {
            if (active != null) {
                Text(text = LighterWeek.untilLine(active), style = MaterialTheme.typography.titleMedium)
                TextButton(onClick = onEnd, colors = dclTextButtonColors()) { Text(LighterWeek.END) }
            } else {
                Text(text = stringResource(R.string.kit_deload_title), style = MaterialTheme.typography.titleMedium)
                lines.forEach { line ->
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = line,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Spacer(modifier = Modifier.height(8.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    Button(onClick = onStart) { Text(LighterWeek.START) }
                    TextButton(onClick = onNotNow, colors = dclTextButtonColors()) { Text(LighterWeek.NOT_NOW) }
                }
            }
        }
    }
}

/**
 * "New bests" (item 24): each lift's title and the kit's lines. No badge, no count, no streak, no
 * color: the lines say it.
 */
@Composable
private fun NewBestsCard(results: List<PersonalBests.Result>) {
    Card(modifier = Modifier.fillMaxWidth(), border = dclCardBorder()) {
        Column(modifier = Modifier.padding(16.dp)) {
            Text(text = NewBests.TITLE, style = MaterialTheme.typography.titleMedium)
            results.forEach { result ->
                Spacer(modifier = Modifier.height(8.dp))
                Text(text = result.title, style = MaterialTheme.typography.bodyLarge)
                result.lines.forEach { line ->
                    Text(
                        text = line,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
    }
}
