package com.dugcanlift.macrocalc

import com.dugcanlift.liftmap.RouteMap
import com.dugcanlift.macrocalc.ui.theme.dclAccentText
import com.dugcanlift.macrocalc.ui.theme.dclTextButtonColors
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.health.connect.client.PermissionController
import com.dugcanlift.macrocalc.data.HealthConnectManager
import com.dugcanlift.macrocalc.data.OutdoorActivity
import com.dugcanlift.macrocalc.data.OutdoorActivityRepository
import com.dugcanlift.macrocalc.data.RunHeartRateFinish
import com.dugcanlift.macrocalc.data.SettingsStore
import com.dugcanlift.macrocalc.data.formattedDistanceMiles
import com.dugcanlift.macrocalc.data.formattedDuration
import com.dugcanlift.macrocalc.data.formattedElevationGainFeet
import com.dugcanlift.macrocalc.data.formattedPace
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.launch
import androidx.compose.ui.res.stringResource

/**
 * A finished Run/Hike: its stats, its full route on the same bare-Canvas
 * polyline technique [RoutePolylineCanvas] as the live recording screen, an
 * Export-to-Health-Connect action, and a Discard action.
 *
 * [activity] must already be finished ([OutdoorActivity.endedAtEpochMs] set)
 * — this screen never records, only reviews what
 * [OutdoorRecordingScreen] already saved via the repository.
 */
@Composable
fun OutdoorReviewScreen(
    activity: OutdoorActivity,
    modifier: Modifier = Modifier,
    onDiscard: () -> Unit,
    onDone: () -> Unit
) {
    val context = LocalContext.current
    val repository = remember { OutdoorActivityRepository.get(context) }
    val scope = rememberCoroutineScope()

    var currentActivity by remember(activity.id) { mutableStateOf(activity) }
    var isExporting by remember { mutableStateOf(false) }
    var exportError by remember { mutableStateOf<String?>(null) }
    var hasWritePermission by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) {
        hasWritePermission = HealthConnectManager.hasWritePermission(context)
    }

    // A run with no heart rate yet, seen within seven days of its end, asks Health Connect once
    // per appearance: a watch syncs some time after a run. The write happens only after the
    // answer, only if this effect is still alive (cancelled when the screen leaves or the run
    // changes), and only if the stored run still exists and still has no figures -- so a run
    // deleted or discarded meanwhile is never written back, and nothing the review changed is
    // overwritten (the repository merges into what is stored now).
    LaunchedEffect(activity.id) {
        val setting = SettingsStore.get(context).heartRateSetting
        val record = RunHeartRateFinish.requery(
            currentActivity, setting, HealthConnectManager.History(context), System.currentTimeMillis()
        ) ?: return@LaunchedEffect
        ensureActive()
        val stored = repository.fillHeartRate(activity.id, record) ?: return@LaunchedEffect
        ensureActive()
        currentActivity = currentActivity.copy(
            averageBpm = stored.averageBpm, maxBpm = stored.maxBpm, heartRateSource = stored.heartRateSource
        )
    }
    // VO2 max is read for display, never stored: once per appearance, on or before the run's end.
    val vo2MaxLine = rememberVO2MaxLine(activity.id, activity.endedAtEpochMs)

    fun exportNow() {
        scope.launch {
            isExporting = true
            exportError = null
            val recordId = HealthConnectManager.exportOutdoorActivity(context, currentActivity)
            isExporting = false
            if (recordId != null) {
                val updated = currentActivity.copy(healthConnectRecordId = recordId)
                repository.save(updated)
                currentActivity = updated
            } else {
                exportError = L10n.s(R.string.hc_export_failed)
            }
        }
    }

    val healthConnectPermissionLauncher = rememberLauncherForActivityResult(
        contract = PermissionController.createRequestPermissionResultContract()
    ) { granted ->
        hasWritePermission = granted.containsAll(HealthConnectManager.writePermissions)
        if (hasWritePermission) {
            exportNow()
        } else {
            exportError = L10n.s(R.string.hc_export_needs_permission)
        }
    }

    RouteScreenLayout(
        modifier = modifier,
        title = currentActivity.activityType.displayName,
        route = { canvasModifier ->
            val mapPoints = remember(currentActivity.routePoints) { currentActivity.routePoints.map { it.latitude to it.longitude } }
            RouteMap(
                points = mapPoints,
                modifier = canvasModifier,
                aspectRatio = 1f,
                interactive = true,
                fallback = { m -> RoutePolylineCanvas(routePoints = currentActivity.routePoints, modifier = m) }
            )
        },
        details = {
            OutdoorStatRow(label = stringResource(R.string.outdoor_time), value = currentActivity.formattedDuration())
            OutdoorStatRow(label = stringResource(R.string.outdoor_distance), value = currentActivity.formattedDistanceMiles())
            OutdoorStatRow(label = stringResource(R.string.outdoor_pace), value = currentActivity.formattedPace())
            OutdoorStatRow(label = stringResource(R.string.outdoor_elevation), value = currentActivity.formattedElevationGainFeet())
            FinishedRunHeartRate(currentActivity, vo2MaxLine)

            Spacer(modifier = Modifier.height(16.dp))

            if (currentActivity.healthConnectRecordId != null) {
                Text(
                    text = stringResource(R.string.hc_exported),
                    style = MaterialTheme.typography.bodyMedium,
                    color = dclAccentText()
                )
            } else {
                Button(
                    onClick = {
                        when {
                            !HealthConnectManager.isAvailable(context) ->
                                exportError = L10n.s(R.string.hc_unavailable)
                            !hasWritePermission ->
                                healthConnectPermissionLauncher.launch(HealthConnectManager.writePermissions)
                            else -> exportNow()
                        }
                    },
                    enabled = !isExporting,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(stringResource(if (isExporting) R.string.hc_exporting else R.string.hc_export))
                }
            }

            exportError?.let { message ->
                Spacer(modifier = Modifier.height(8.dp))
                Text(
                    text = message,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.error
                )
            }
        },
        actions = {
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                TextButton(
                    onClick = {
                        scope.launch {
                            repository.delete(currentActivity.id)
                            onDiscard()
                        }
                    },
                    modifier = Modifier.weight(1f),
                    colors = dclTextButtonColors()
                ) {
                    Text(stringResource(R.string.common_discard))
                }
                Button(onClick = onDone, modifier = Modifier.weight(1f)) {
                    Text(stringResource(R.string.common_done))
                }
            }
        }
    )
}
