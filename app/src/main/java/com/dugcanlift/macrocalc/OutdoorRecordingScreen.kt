package com.dugcanlift.macrocalc

import com.dugcanlift.liftmap.RouteMap
import android.Manifest
import com.dugcanlift.macrocalc.ui.theme.dclCardBorder
import com.dugcanlift.macrocalc.ui.theme.dclOutlinedButtonColors
import com.dugcanlift.macrocalc.ui.theme.dclTextButtonColors
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import com.dugcanlift.macrocalc.ui.adaptive.MeasuredPane
import com.dugcanlift.macrocalc.ui.adaptive.AdaptiveLayout
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import com.dugcanlift.macrocalc.data.OutdoorActivity
import com.dugcanlift.macrocalc.data.LiveRunStats
import com.dugcanlift.macrocalc.data.OutdoorActivityMath
import com.dugcanlift.macrocalc.data.LiveRunExtras
import com.dugcanlift.macrocalc.data.OutdoorActivityRepository
import com.dugcanlift.macrocalc.data.VO2MaxLookup
import com.dugcanlift.macrocalc.data.OutdoorActivityType
import com.dugcanlift.macrocalc.data.RoutePoint
import com.dugcanlift.macrocalc.data.formattedElevationGainFeet
import kotlinx.coroutines.delay
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import androidx.compose.ui.res.stringResource

/**
 * Live Run/Hike recording.
 *
 * Owns the permission ceremony carried forward from Task 4's review, then
 * drives [LocationTracker] and shows elapsed time, distance, pace and a live
 * route polyline drawn on a bare [Canvas] in the same style as
 * `LineChart.kt` (a `Path` built from projected points, no charting
 * library).
 *
 * Permission ceremony, in the order the OS forces:
 *  1. `ACCESS_FINE_LOCATION` (+`ACCESS_COARSE_LOCATION`, +`POST_NOTIFICATIONS`
 *     on API 33+ — all three fit in one dialog, so they're requested
 *     together). A user can grant only "Approximate location" here — that's
 *     COARSE, not FINE — so [hasFineLocationPermission] checks
 *     `ACCESS_FINE_LOCATION` specifically. Getting only COARSE does *not*
 *     unlock the Start button; `LocationTracker`'s own accuracy filter
 *     (Task 4) would silently reject every fix past 50m, and COARSE fixes on
 *     Android 12+ are obfuscated well past that, so recording would run and
 *     drain battery while producing an empty route.
 *
 * There is deliberately no second step for `ACCESS_BACKGROUND_LOCATION`, and
 * the app does not declare it. Recording keeps going with the screen locked
 * or another app open without it: [LocationTracker.start] runs only from the
 * Start tap (or the permission dialog's result, which returns to this visible
 * screen), and starts [LocationRecordingService] — a
 * `foregroundServiceType="location"` service — right then. A location
 * foreground service started while the app is visible keeps "while in use"
 * access for as long as it runs. Never start a recording from anywhere the
 * app is not on screen (a broadcast, a notification action, a restart after
 * process death): that start would get no location at all, and fixing it by
 * declaring background location brings back Play's declaration and video.
 */
@Composable
fun OutdoorRecordingScreen(
    activityType: OutdoorActivityType,
    modifier: Modifier = Modifier,
    onDiscard: () -> Unit,
    onFinished: (OutdoorActivity) -> Unit,
    /**
     * Leaves this screen and leaves the run alone: it keeps recording and Train's card shows it.
     * The app bar's Back to Train and the system Back gesture (handled by the caller) both end here.
     */
    onBackToTrain: () -> Unit = {}
) {
    val context = LocalContext.current
    val tracker = remember { LocationTracker.get(context) }
    val repository = remember { OutdoorActivityRepository.get(context) }
    val feedback = LocalAppFeedback.current

    var selectedActivityType by remember { mutableStateOf(activityType) }
    // Source of truth for "is a recording live" lives on the tracker, not
    // here — see LocationTracker's doc comment. That's what lets a recording
    // survive this screen being recreated while GPS keeps running.
    val startedAtEpochMs by tracker.startedAtEpochMs.collectAsState()
    val trackerActivityType by tracker.activityType.collectAsState()
    val providerDisabled by tracker.providerDisabled.collectAsState()
    val finishingRuns by tracker.heartRate.finishingRuns.collectAsState()
    var nowMs by remember { mutableStateOf(System.currentTimeMillis()) }
    var statusMessage by remember { mutableStateOf<String?>(null) }
    var statusNeedsSettings by remember { mutableStateOf(false) }
    var showDiscardConfirmation by remember { mutableStateOf(false) }

    var hasFineLocation by remember { mutableStateOf(hasFineLocationPermission(context)) }

    fun refreshPermissions() {
        hasFineLocation = hasFineLocationPermission(context)
    }

    // "Open Settings" (precise location denied, or latched "don't ask again")
    // has no result callback, so pick a grant up whenever this screen resumes.
    rememberLocationPermissionRefresher { refreshPermissions() }

    val isRecordingActive = startedAtEpochMs != null
    // While a recording is active, the tracker's own activity type (set at
    // the moment start() actually succeeded) is canonical; selectedActivityType
    // is only meaningful for the pre-start chip selection.
    val activeActivityType = trackerActivityType ?: selectedActivityType
    val routePoints by tracker.routePoints.collectAsState()

    fun startTracking() {
        val started = tracker.start(selectedActivityType)
        statusNeedsSettings = false
        statusMessage = if (started) {
            null
        } else {
            L10n.s(R.string.rec_cant_start)
        }
    }

    val foregroundPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions()
    ) { result ->
        refreshPermissions()
        val fineGranted = result[Manifest.permission.ACCESS_FINE_LOCATION] == true
        val coarseGranted = result[Manifest.permission.ACCESS_COARSE_LOCATION] == true
        when {
            fineGranted -> {
                statusMessage = null
                statusNeedsSettings = false
                startTracking()
            }
            coarseGranted -> {
                statusMessage = L10n.s(R.string.rec_needs_precise)
                statusNeedsSettings = true
            }
            else -> {
                // Fully denied — commonly means Android has latched "don't
                // ask again", so the in-app request dialog won't come back;
                // Settings is the only remaining way out, same as the
                // COARSE-only branch above.
                statusMessage = L10n.s(R.string.rec_needs_permission)
                statusNeedsSettings = true
            }
        }
    }

    fun onStartClicked() {
        statusMessage = null
        when {
            !hasFineLocation -> requestForegroundLocation(context, foregroundPermissionLauncher)
            else -> startTracking()
        }
    }

    LaunchedEffect(isRecordingActive) {
        while (isRecordingActive) {
            nowMs = System.currentTimeMillis()
            delay(1_000L)
        }
    }

    // The numbers come from the same pure function Train's live card reads.
    val liveStats = LiveRunStats.compute(routePoints, startedAtEpochMs, nowMs)
    val elevationText = OutdoorActivity(
        activityType = activeActivityType,
        startedAtEpochMs = startedAtEpochMs ?: nowMs,
        endedAtEpochMs = nowMs,
        elevationGainMeters = OutdoorActivityMath.elevationGainMeters(routePoints)
    ).formattedElevationGainFeet()

    // Asked once while this run records, held in state; no query per tick.
    val liveVo2Line = rememberVO2MaxLine(startedAtEpochMs, if (isRecordingActive) VO2MaxLookup.LATEST else null)

    val activityChips: @Composable () -> Unit = {
        if (!isRecordingActive) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutdoorActivityType.entries.forEach { option ->
                    FilterChip(
                        selected = option == selectedActivityType,
                        onClick = { selectedActivityType = option },
                        label = { Text(option.displayName) }
                    )
                }
            }
            Spacer(modifier = Modifier.height(16.dp))
        }
    }

    val details: @Composable () -> Unit = {
        if (isRecordingActive) {
            OutdoorStatRow(label = stringResource(R.string.outdoor_time), value = liveStats.elapsedText())
            OutdoorStatRow(label = stringResource(R.string.outdoor_distance), value = liveStats.distanceText())
            OutdoorStatRow(label = stringResource(R.string.outdoor_pace), value = liveStats.paceText())
            OutdoorStatRow(label = stringResource(R.string.outdoor_elevation), value = elevationText)
            // The same lines Train's card shows. Read with this screen's own once-a-second `nowMs`.
            LiveRunExtrasBlock(LiveRunExtras(tracker.heartRate.liveHeartRate(nowMs), liveVo2Line))
            if (providerDisabled) {
                Spacer(modifier = Modifier.height(8.dp))
                Text(
                    text = stringResource(R.string.rec_gps_off),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.error
                )
            }
        }

        statusMessage?.let { message ->
            Spacer(modifier = Modifier.height(8.dp))
            Card(modifier = Modifier.fillMaxWidth(), border = dclCardBorder()) {
                Column(modifier = Modifier.padding(12.dp)) {
                    Text(text = message, style = MaterialTheme.typography.bodyMedium)
                    if (statusNeedsSettings) {
                        Spacer(modifier = Modifier.height(8.dp))
                        TextButton(onClick = { openAppLocationSettings(context) }, colors = dclTextButtonColors()) {
                            Text(stringResource(R.string.rec_open_settings))
                        }
                    }
                }
            }
        }
    }

    val actions: @Composable () -> Unit = {
        if (isRecordingActive) {
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                OutlinedButton(
                    onClick = { showDiscardConfirmation = true },
                    modifier = Modifier.weight(1f),
                    colors = dclOutlinedButtonColors()
                ) {
                    Text(stringResource(R.string.common_cancel))
                }
                Button(
                    onClick = {
                        // The same finish Train's card runs. A second tap finds nothing
                        // recording and is ignored without a word: the first one saved.
                        // The tracker's own scope: Back during the Health Connect wait does not
                        // cancel it. A second tap finds one waiting and says nothing.
                        RecordingFinisher.launchFinish(
                            context, tracker, repository,
                            onSaved = onFinished,
                            onFailed = { feedback.show(it) }
                        )
                    },
                    // Disabled while this run's Finish waits on Health Connect (up to 10 s); Cancel
                    // stays live, so a Discard in that window still wins.
                    enabled = startedAtEpochMs?.let { it !in finishingRuns } ?: true,
                    modifier = Modifier.weight(1f)
                ) {
                    Text(stringResource(R.string.rec_finish))
                }
            }
        } else {
            Button(onClick = { onStartClicked() }, modifier = Modifier.fillMaxWidth()) {
                Text(stringResource(R.string.rec_start_type, selectedActivityType.displayName))
            }
        }
    }

    if (showDiscardConfirmation) {
        AlertDialog(
            onDismissRequest = { showDiscardConfirmation = false },
            title = { Text(stringResource(R.string.rec_discard_q)) },
            text = { Text(stringResource(R.string.rec_discard_body)) },
            confirmButton = {
                TextButton(onClick = {
                    tracker.stop()
                    showDiscardConfirmation = false
                    onDiscard()
                }, colors = dclTextButtonColors()) {
                    Text(stringResource(R.string.common_discard))
                }
            },
            dismissButton = {
                TextButton(onClick = { showDiscardConfirmation = false }, colors = dclTextButtonColors()) {
                    Text(stringResource(R.string.rec_keep_recording))
                }
            }
        )
    }

    RouteScreenLayout(
        modifier = modifier,
        title = stringResource(R.string.rec_title),
        backLabel = stringResource(R.string.rec_back_to_train),
        onBack = onBackToTrain,
        route = { canvasModifier ->
            val mapPoints = remember(routePoints) { routePoints.map { it.latitude to it.longitude } }
            RouteMap(
                points = mapPoints,
                modifier = canvasModifier,
                aspectRatio = 1f,
                fallback = { m -> RoutePolylineCanvas(routePoints = routePoints, modifier = m) }
            )
        },
        top = activityChips,
        details = details,
        actions = actions
    )
}

/** Shared by [OutdoorRecordingScreen] (live) and `OutdoorReviewScreen` (finished route). */
@Composable
internal fun OutdoorStatRow(label: String, value: String) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(text = label, style = MaterialTheme.typography.bodyLarge)
        Text(text = value, style = MaterialTheme.typography.bodyLarge)
    }
    Spacer(modifier = Modifier.height(4.dp))
}

/**
 * The recording and review screens' shared shape. On a phone (a pane under 600 dp) it is the
 * column both screens always drew: title, [top], the square route, [details], and [actions] pinned
 * to the bottom. From 600 dp -- a tablet, an unfolded foldable, a phone turned sideways, where a
 * square the width of the window would push everything else off the screen -- the route sits
 * beside the numbers, as large as the height allows, and only the numbers scroll.
 */
@Composable
internal fun RouteScreenLayout(
    modifier: Modifier,
    title: String,
    /** An app-bar button above the title that leaves the screen, when the screen has somewhere to go. */
    backLabel: String? = null,
    onBack: (() -> Unit)? = null,
    route: @Composable (Modifier) -> Unit,
    top: @Composable () -> Unit = {},
    details: @Composable () -> Unit,
    actions: @Composable () -> Unit
) {
    MeasuredPane(modifier = modifier.fillMaxSize()) { paneWidth ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(16.dp)
        ) {
            if (backLabel != null && onBack != null) {
                TextButton(onClick = onBack, colors = dclTextButtonColors()) { Text(backLabel) }
            }
            Text(text = title, style = MaterialTheme.typography.headlineSmall)
            Spacer(modifier = Modifier.height(16.dp))

            if (!AdaptiveLayout.routeBesideStats(paneWidth)) {
                top()
                route(Modifier.fillMaxWidth())
                Spacer(modifier = Modifier.height(16.dp))
                details()
                Spacer(modifier = Modifier.weight(1f))
                actions()
            } else {
                Row(
                    modifier = Modifier.weight(1f).fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(AdaptiveLayout.PANE_GAP_DP.dp)
                ) {
                    // No size of its own: the square takes the pane's width or its height,
                    // whichever runs out first.
                    Box(modifier = Modifier.weight(1f).fillMaxHeight(), contentAlignment = Alignment.TopCenter) {
                        route(Modifier)
                    }
                    Column(modifier = Modifier.weight(1f).fillMaxHeight()) {
                        Column(modifier = Modifier.weight(1f).verticalScroll(rememberScrollState())) {
                            top()
                            details()
                        }
                        Spacer(modifier = Modifier.height(16.dp))
                        actions()
                    }
                }
            }
        }
    }
}

/**
 * A route's polyline on a bare [Canvas], in `LineChart.kt`'s style (a
 * [Path] built up point-by-point, colors pulled from [MaterialTheme] before
 * entering the draw scope). Points are projected with a simple equirectangular
 * projection — longitude scaled by cos(latitude) so east-west and
 * north-south distances stay proportional — which is a fine approximation at
 * the scale of a single run or hike and needs no external dependency.
 *
 * Shared by [OutdoorRecordingScreen] (live) and `OutdoorReviewScreen`
 * (finished route) rather than duplicated, since both draw the same route
 * data the same way.
 */
@Composable
internal fun RoutePolylineCanvas(
    routePoints: List<RoutePoint>,
    modifier: Modifier = Modifier,
    /** Width over height. Square on the recording and review screens; wider
     *  on Train's Last route card, where a square would fill the screen. */
    aspectRatio: Float = 1f
) {
    val lineColor = MaterialTheme.colorScheme.primary
    val startColor = lineColor.copy(alpha = 0.5f)
    val backgroundColor = MaterialTheme.colorScheme.surface

    Box(
        modifier = modifier
            .aspectRatio(aspectRatio)
            .clip(RoundedCornerShape(12.dp))
            .background(backgroundColor),
        contentAlignment = Alignment.Center
    ) {
        if (routePoints.size < 2) {
            Text(
                text = stringResource(R.string.rec_waiting_gps),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        } else {
            Canvas(modifier = Modifier.fillMaxSize()) {
                val offsets = projectRoutePoints(routePoints, size.width, size.height)
                val path = Path()
                offsets.forEachIndexed { index, offset ->
                    if (index == 0) path.moveTo(offset.x, offset.y) else path.lineTo(offset.x, offset.y)
                }
                drawPath(
                    path = path,
                    color = lineColor,
                    style = Stroke(width = 6f, cap = StrokeCap.Round, join = StrokeJoin.Round)
                )
                drawCircle(color = startColor, radius = 8f, center = offsets.first())
                drawCircle(color = lineColor, radius = 10f, center = offsets.last())
            }
        }
    }
}

/**
 * Projects [points] onto a square drawing area [drawableDimension] on a
 * side, preserving real-world proportions (never stretching a route to fill
 * a non-square aspect). A minimum span guards against a division blow-up
 * when every fix so far is nearly the same point (e.g. right after Start).
 */
internal fun projectRoutePoints(points: List<RoutePoint>, drawableDimension: Float): List<Offset> =
    projectRoutePoints(points, drawableDimension, drawableDimension)

/**
 * The same projection into a [width] x [height] box. One scale for both axes,
 * so a route is never stretched; the spare room on the longer side is split
 * evenly, which centres the route.
 */
internal fun projectRoutePoints(points: List<RoutePoint>, width: Float, height: Float): List<Offset> {
    val avgLatRadians = Math.toRadians(points.map { it.latitude }.average())
    val lonScale = cos(avgLatRadians)

    val xs = points.map { it.longitude * lonScale }
    val ys = points.map { it.latitude }

    val minX = xs.min()
    val maxX = xs.max()
    val minY = ys.min()
    val maxY = ys.max()

    val spanX = max(maxX - minX, MIN_SPAN_DEGREES)
    val spanY = max(maxY - minY, MIN_SPAN_DEGREES)

    val padding = min(width, height) * 0.1f
    val drawableWidth = width - (padding * 2f)
    val drawableHeight = height - (padding * 2f)
    // Degrees per pixel: whichever axis is tighter decides.
    val scale = max(spanX / drawableWidth, spanY / drawableHeight)
    val offsetX = (drawableWidth - (maxX - minX) / scale) / 2
    val offsetY = (drawableHeight - (maxY - minY) / scale) / 2

    return points.map { point ->
        Offset(
            x = padding + (offsetX + (point.longitude * lonScale - minX) / scale).toFloat(),
            // Screen Y grows downward; latitude grows northward, so flip.
            y = padding + (offsetY + (maxY - point.latitude) / scale).toFloat()
        )
    }
}

/** ~11m at the equator — keeps a nearly-stationary route from a wild zoom. */
private const val MIN_SPAN_DEGREES = 0.0001

/* ---------- permission plumbing ---------- */

private fun hasFineLocationPermission(context: Context): Boolean =
    ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_FINE_LOCATION) ==
        PackageManager.PERMISSION_GRANTED

private fun requestForegroundLocation(
    context: Context,
    launcher: androidx.activity.result.ActivityResultLauncher<Array<String>>
) {
    val permissions = buildList {
        add(Manifest.permission.ACCESS_FINE_LOCATION)
        add(Manifest.permission.ACCESS_COARSE_LOCATION)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            add(Manifest.permission.POST_NOTIFICATIONS)
        }
    }
    launcher.launch(permissions.toTypedArray())
}

private fun openAppLocationSettings(context: Context) {
    context.startActivity(
        Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", context.packageName, null))
    )
}

/**
 * A location grant made on the app's Settings page (after "Open Settings")
 * has no `ActivityResultLauncher` callback —
 * the user backs out of Settings straight back into this screen with no
 * signal beyond the activity resuming. Re-checking permission state on every
 * `ON_RESUME` is the standard pattern for that gap.
 */
@Composable
private fun rememberLocationPermissionRefresher(onResume: () -> Unit) {
    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) onResume()
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }
}
