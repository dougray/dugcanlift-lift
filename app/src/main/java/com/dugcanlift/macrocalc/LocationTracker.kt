package com.dugcanlift.macrocalc

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.location.Location
import android.location.LocationListener
import android.location.LocationManager
import android.os.Bundle
import android.os.Looper
import android.util.Log
import androidx.core.content.ContextCompat
import com.dugcanlift.macrocalc.data.OutdoorActivityType
import com.dugcanlift.macrocalc.data.RoutePoint
import kotlin.math.abs
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Wraps the plain AOSP [LocationManager] (no Play Services, no
 * FusedLocationProviderClient — see the plan's architecture note) to record a
 * live route while a Run/Hike is in progress.
 *
 * Quality filter mirrors `LocationTracker.swift` exactly (plan's Global
 * Constraints): reject a fix if its accuracy is negative or worse than
 * [MAX_ACCURACY_METERS], or if it's already older than [MAX_FIX_AGE_MS] by
 * the time it's delivered. Updates are requested no closer together than
 * [MIN_DISTANCE_M], matching iOS's `distanceFilter`.
 *
 * A run has to keep recording after the phone locks or the user switches
 * apps, which on Android means a foreground service with a persistent
 * notification. [LocationRecordingService] exists purely to hold that
 * notification and the process's foreground priority; the actual
 * `LocationManager` registration lives here, in the same process, because
 * splitting "receive location updates" and "hold the OS's attention" across
 * a bound service would add ceremony without changing behavior for a
 * single-process app like this one.
 *
 * Permission handling is deliberately NOT this class's job beyond a plain
 * granted/not-granted check in [start]; the recording screen asks for it.
 *
 * The app does not declare `ACCESS_BACKGROUND_LOCATION` and does not need
 * it, on one condition: [start] must be called while the app is visible
 * (today, only from the recording screen's Start tap). A
 * `foregroundServiceType="location"` service started from the foreground
 * keeps the process's "while in use" location access after the screen locks
 * or the user leaves the app. Started from the background, the service would
 * get no location — so never add a background entry point to [start].
 */
class LocationTracker private constructor(context: Context) {

    private val appContext = context.applicationContext

    /**
     * Told when a run begins and when it stops, however it stops (Finish, Discard, a different type).
     * **Main thread only**: the heart rate controller reads the watch link from these calls, and the
     * link answers "unavailable" to any other thread, which would silently drop the watch as a source.
     */
    interface RunListener {
        fun onRunStarted(startedAtEpochMs: Long)
        fun onRunStopped(startedAtEpochMs: Long)
    }

    @Volatile var runListener: RunListener? = null

    /**
     * Outlives every screen: a Finish the person tapped completes (and saves) even if they switch
     * tabs or press Back while Health Connect answers.
     *
     * Its handler only logs what nothing else caught: a Finish's own failures (a save that threw)
     * are caught inside [RecordingFinisher.launchFinish] and said through [RunFinishCopy] first, so
     * the handler never swallows them; it stops a throw from past that point crashing the app.
     */
    val finishScope: CoroutineScope = CoroutineScope(
        SupervisorJob() + Dispatchers.Main.immediate +
            strayErrorHandler { Log.w(TAG, "Finish error outside its own handling", it) }
    )

    /**
     * This run's heart rate. Owned here, with the run, rather than by a screen: a screen leaving
     * (a tab switch) must not end or restart a run's heart rate, and a Discard that only calls
     * [stop] still lets the strap go.
     */
    var heartRate: RunHeartRateController = RunHeartRateController.forApp(appContext).also { runListener = it }
        private set

    /** For tests: a controller with a fake radio, listening to this tracker's runs. */
    internal fun installHeartRate(controller: RunHeartRateController) {
        heartRate = controller
        runListener = controller
    }

    private val locationManager =
        appContext.getSystemService(Context.LOCATION_SERVICE) as LocationManager

    private val _routePoints = MutableStateFlow<List<RoutePoint>>(emptyList())
    val routePoints: StateFlow<List<RoutePoint>> = _routePoints.asStateFlow()

    private val _isRecording = MutableStateFlow(false)
    val isRecording: StateFlow<Boolean> = _isRecording.asStateFlow()

    /**
     * The activity type of the in-progress recording, or `null` when idle.
     * This (together with [isRecording] and [startedAtEpochMs]) is the
     * source of truth for "is there an active recording" — living here
     * rather than on the Compose recording screen means a live recording
     * survives that screen briefly leaving composition (a bottom-tab switch)
     * or being torn down and recreated (a process restart while the
     * foreground service and GPS registration are still alive).
     */
    private val _activityType = MutableStateFlow<OutdoorActivityType?>(null)
    val activityType: StateFlow<OutdoorActivityType?> = _activityType.asStateFlow()

    /** Wall-clock start time of the in-progress recording. See [_activityType]'s doc comment. */
    private val _startedAtEpochMs = MutableStateFlow<Long?>(null)
    val startedAtEpochMs: StateFlow<Long?> = _startedAtEpochMs.asStateFlow()

    /**
     * True once the OS reports the active provider was switched off mid-recording
     * (e.g. the user toggled Location off from Quick Settings). Reset on the next
     * successful [start]. A recording is not stopped automatically when this fires —
     * [LocationManager] simply stops delivering updates — this exists purely so the
     * UI can show the user why their route has gone quiet instead of leaving it a
     * silent no-op.
     */
    private val _providerDisabled = MutableStateFlow(false)
    val providerDisabled: StateFlow<Boolean> = _providerDisabled.asStateFlow()

    /**
     * Carries the last known altitude forward across fixes that lack one, so a
     * momentarily-missing altitude reading never looks like "sea level" to
     * [com.dugcanlift.macrocalc.data.OutdoorActivityMath.elevationGainMeters]'s
     * hysteresis filter (see I-11 in the final-review fix wave).
     */
    private var lastKnownAltitudeMeters = 0.0

    /**
     * Explicit anonymous [LocationListener] rather than a SAM lambda: on API
     * 26-29 (this app's `minSdk`), `onStatusChanged`/`onProviderEnabled`/
     * `onProviderDisabled`/`onFlushComplete` are still abstract members of the
     * platform interface (they only became `default` methods in API 30), so a
     * SAM-converted lambda generates a class implementing only
     * `onLocationChanged` and crashes with `AbstractMethodError` the first
     * time the OS calls any of the other three — routine during real GPS use
     * (satellite acquisition/loss fires `onStatusChanged`; toggling Location
     * off fires `onProviderDisabled`).
     */
    private val listener = object : LocationListener {
        override fun onLocationChanged(location: Location) = onLocation(location)
        override fun onStatusChanged(provider: String?, status: Int, extras: Bundle?) {}
        override fun onProviderEnabled(provider: String) {
            _providerDisabled.value = false
        }
        override fun onProviderDisabled(provider: String) {
            _providerDisabled.value = true
        }
    }

    /**
     * Starts recording [activityType]: registers for location updates and
     * promotes the process via [LocationRecordingService]. Returns `false`
     * without side effects if foreground location permission isn't granted
     * yet, or if GPS is disabled, or if the OS refuses the foreground-service
     * start (e.g. restrictions on starting a foreground service while
     * backgrounded).
     *
     * A call for the *same* [activityType] while already recording is a
     * no-op success (idempotent re-entrant call). A call for a *different*
     * [activityType] while already recording first stops the in-progress
     * recording — a caller-supplied type that doesn't match what's already
     * running must never silently continue the old route into what looks
     * like a brand new recording (see C-2 in the final-review fix wave).
     */
    fun start(activityType: OutdoorActivityType): Boolean = begin(activityType, null, emptyList())

    /**
     * Puts a run [takeRecording] handed over back to recording, with the route and start time it
     * had, when saving it failed. False (nothing changes) if something else is recording now or
     * the device cannot record; the caller still holds [recording] then.
     */
    fun resume(recording: TakenRecording): Boolean {
        if (_isRecording.value) return false
        return begin(recording.activityType, recording.startedAtEpochMs, recording.routePoints)
    }

    @SuppressLint("MissingPermission") // checked explicitly via hasForegroundLocationPermission()
    private fun begin(activityType: OutdoorActivityType, startedAt: Long?, points: List<RoutePoint>): Boolean {
        if (_isRecording.value) {
            if (_activityType.value == activityType) return true
            stop()
        }
        if (!hasForegroundLocationPermission()) return false

        // NETWORK_PROVIDER is deliberately not used as a fallback here: every
        // network fix gets rejected by the accuracy filter below (~50m vs.
        // typical network-location accuracy of hundreds of meters to
        // kilometers), so it was a silent dead branch that recorded an empty
        // route while still running the foreground service. GPS-off is
        // reported as a plain failure instead (I-12 in the final-review fix
        // wave).
        if (!locationManager.isProviderEnabled(LocationManager.GPS_PROVIDER)) return false

        _routePoints.value = points
        _providerDisabled.value = false
        // A put-back run carries on from its last altitude: a fix without one must not read as sea level.
        lastKnownAltitudeMeters = points.lastOrNull()?.altitudeMeters ?: 0.0

        return try {
            locationManager.requestLocationUpdates(
                LocationManager.GPS_PROVIDER,
                MIN_TIME_MS,
                MIN_DISTANCE_M,
                listener,
                Looper.getMainLooper()
            )
            ContextCompat.startForegroundService(
                appContext,
                Intent(appContext, LocationRecordingService::class.java)
            )
            val began = startedAt ?: System.currentTimeMillis()
            _activityType.value = activityType
            _startedAtEpochMs.value = began
            _isRecording.value = true
            runListener?.onRunStarted(began)
            true
        } catch (e: SecurityException) {
            locationManager.removeUpdates(listener)
            false
        } catch (e: IllegalStateException) {
            // e.g. ForegroundServiceStartNotAllowedException on API 31+ when the
            // app is no longer in a state that's allowed to start one.
            locationManager.removeUpdates(listener)
            false
        }
    }

    /** Stops recording. Safe to call even if not currently recording. */
    fun stop() {
        if (!_isRecording.value) return
        val startedAt = _startedAtEpochMs.value
        locationManager.removeUpdates(listener)
        _isRecording.value = false
        _activityType.value = null
        _startedAtEpochMs.value = null
        appContext.stopService(Intent(appContext, LocationRecordingService::class.java))
        if (startedAt != null) runListener?.onRunStopped(startedAt)
    }

    /** A recording handed over by [takeRecording]. */
    class TakenRecording(
        val activityType: OutdoorActivityType,
        val startedAtEpochMs: Long,
        val routePoints: List<RoutePoint>
    )

    /**
     * Stops the recording and returns what it held, in one step; null if nothing was recording (or, when
     * [onlyStartedAtEpochMs] is given, if what records is not that run).
     * Synchronized so two callers (a double tap on Finish) cannot both receive the run.
     */
    @Synchronized
    fun takeRecording(onlyStartedAtEpochMs: Long? = null): TakenRecording? {
        if (!_isRecording.value) return null
        // A Finish names the run it began for: if that one is gone and another records, leave it be.
        if (onlyStartedAtEpochMs != null && _startedAtEpochMs.value != onlyStartedAtEpochMs) return null
        val type = _activityType.value
        val started = _startedAtEpochMs.value
        val points = _routePoints.value
        stop()
        if (type == null || started == null) return null
        return TakenRecording(type, started, points)
    }

    /**
     * What the run holds right now, without stopping it: the route and times Finish decides its
     * figures from, taken at the tap. Null if nothing is recording.
     */
    @Synchronized
    fun snapshotRecording(): TakenRecording? {
        if (!_isRecording.value) return null
        val type = _activityType.value ?: return null
        val started = _startedAtEpochMs.value ?: return null
        return TakenRecording(type, started, _routePoints.value)
    }

    private fun onLocation(location: Location) {
        if (location.accuracy < 0f || location.accuracy > MAX_ACCURACY_METERS) return
        val ageMs = System.currentTimeMillis() - location.time
        if (abs(ageMs) > MAX_FIX_AGE_MS) return

        val altitudeMeters = if (location.hasAltitude()) location.altitude else lastKnownAltitudeMeters
        lastKnownAltitudeMeters = altitudeMeters

        val point = RoutePoint(
            latitude = location.latitude,
            longitude = location.longitude,
            altitudeMeters = altitudeMeters,
            recordedAtEpochMs = location.time,
            horizontalAccuracyMeters = location.accuracy.toDouble(),
            verticalAccuracyMeters =
                if (location.hasVerticalAccuracy()) location.verticalAccuracyMeters.toDouble() else 0.0
        )
        _routePoints.value = _routePoints.value + point
    }

    private fun hasForegroundLocationPermission(): Boolean =
        ContextCompat.checkSelfPermission(appContext, Manifest.permission.ACCESS_FINE_LOCATION) ==
            PackageManager.PERMISSION_GRANTED ||
            ContextCompat.checkSelfPermission(appContext, Manifest.permission.ACCESS_COARSE_LOCATION) ==
            PackageManager.PERMISSION_GRANTED

    companion object {
        private const val TAG = "LocationTracker"

        /** Quality filter from the plan's Global Constraints. */
        const val MAX_ACCURACY_METERS = 50.0
        const val MAX_FIX_AGE_MS = 5_000L
        const val MIN_DISTANCE_M = 5f

        /**
         * LocationManager (unlike FusedLocationProviderClient) has no adaptive
         * interval, so this is a deliberate fixed choice rather than a default:
         * 3 seconds. A fast runner (6:00/mi) covers ~5m in a little over a
         * second, so at that pace the 5m distance filter is the binding
         * constraint and 3s never gets a chance to matter; at hiking pace the
         * distance filter fires far less often and 3s keeps the polyline from
         * going long stretches with no update at all, which matters more for
         * following tight switchbacks than shaving points off a straight
         * trail segment.
         */
        const val MIN_TIME_MS = 3_000L

        @Volatile private var instance: LocationTracker? = null

        fun get(context: Context): LocationTracker =
            instance ?: synchronized(this) {
                instance ?: LocationTracker(context).also { instance = it }
            }
    }
}
