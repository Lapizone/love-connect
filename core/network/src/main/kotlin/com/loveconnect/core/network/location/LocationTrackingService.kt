package com.loveconnect.core.network.location

import android.Manifest
import android.annotation.SuppressLint
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.Service
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.content.pm.ServiceInfo
import android.location.Location
import android.os.BatteryManager
import android.os.Build
import android.os.IBinder
import android.os.Looper
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import com.google.android.gms.location.FusedLocationProviderClient
import com.google.android.gms.location.Granularity
import com.google.android.gms.location.LocationCallback
import com.google.android.gms.location.LocationRequest
import com.google.android.gms.location.LocationResult
import com.google.android.gms.location.LocationServices
import com.google.android.gms.location.Priority
import com.loveconnect.core.common.location.LocationFixSample
import com.loveconnect.core.common.location.LocationSanityFilter
import com.loveconnect.core.common.model.LocationMode
import com.loveconnect.core.common.model.LocationTelemetry
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

/**
 * Hardened Android 14/15/16 compliant Adaptive 3-Tier Location Foreground Service:
 *  - Verifies location permissions before `ServiceCompat.startForeground(..., FOREGROUND_SERVICE_TYPE_LOCATION)`.
 *  - Catches `SecurityException` & `ForegroundServiceStartNotAllowedException` safely calling `stopSelf()`.
 *  - Uses `START_NOT_STICKY` unless background location is granted; stops FGS cleanly on Surprise Pause.
 */
class LocationTrackingService : Service() {

    companion object {
        const val ACTION_START_AMBIENT = "com.loveconnect.action.LOC_AMBIENT"
        const val ACTION_BOOST_LIVE_WATCH = "com.loveconnect.action.LOC_LIVE_WATCH"
        const val ACTION_SET_PRECISE_MODE = "com.loveconnect.action.LOC_SET_PRECISE"
        const val EXTRA_PRECISE_ENABLED = "extra_precise_enabled"
        const val ACTION_PAUSE_SURPRISE = "com.loveconnect.action.LOC_PAUSE"
        const val ACTION_STOP = "com.loveconnect.action.LOC_STOP"

        private const val CHANNEL_ID = "love_connect_location_live"
        private const val NOTIF_ID = 4102

        private val _myTelemetry = MutableStateFlow(
            LocationTelemetry(
                latitude = 14.5995,
                longitude = 120.9842,
                accuracyMeters = 6f,
                speedMps = 0f,
                bearingDeg = 0f,
                batteryPercent = 86,
                isCharging = false,
                placeLabel = "Home",
                activityLabel = "Stationary",
                mode = LocationMode.AMBIENT,
                updatedAtEpochMs = System.currentTimeMillis(),
            ),
        )
        val myTelemetry: StateFlow<LocationTelemetry> = _myTelemetry.asStateFlow()

        fun readLiveBatterySnapshot(ctx: Context): Pair<Int, Boolean> {
            val intent = runCatching { ctx.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED)) }.getOrNull()
            val level = intent?.getIntExtra(BatteryManager.EXTRA_LEVEL, -1) ?: -1
            val scale = intent?.getIntExtra(BatteryManager.EXTRA_SCALE, 100) ?: 100
            val status = intent?.getIntExtra(BatteryManager.EXTRA_STATUS, -1) ?: -1
            val bm = ctx.getSystemService(BatteryManager::class.java)
            val propPct = runCatching { bm?.getIntProperty(BatteryManager.BATTERY_PROPERTY_CAPACITY) ?: -1 }.getOrDefault(-1)
            val pct = when {
                level >= 0 && scale > 0 -> ((level * 100f) / scale).toInt().coerceIn(0, 100)
                propPct in 0..100 -> propPct
                else -> _myTelemetry.value.batteryPercent
            }
            val charging = status == BatteryManager.BATTERY_STATUS_CHARGING ||
                status == BatteryManager.BATTERY_STATUS_FULL ||
                (intent?.getIntExtra(BatteryManager.EXTRA_PLUGGED, 0) ?: 0) != 0
            return pct to charging
        }

        fun refreshBatteryNow(ctx: Context) {
            val (pct, charging) = readLiveBatterySnapshot(ctx)
            val cur = _myTelemetry.value
            if (cur.batteryPercent != pct || cur.isCharging != charging) {
                _myTelemetry.value = cur.copy(
                    batteryPercent = pct,
                    isCharging = charging,
                    updatedAtEpochMs = System.currentTimeMillis(),
                )
            }
        }

        fun hasForegroundLocationPermission(context: Context): Boolean {
            val fine = ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED
            val coarse = ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_COARSE_LOCATION) == PackageManager.PERMISSION_GRANTED
            return fine || coarse
        }

        fun hasBackgroundLocationPermission(context: Context): Boolean {
            if (!hasForegroundLocationPermission(context)) return false
            return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_BACKGROUND_LOCATION) == PackageManager.PERMISSION_GRANTED
            } else {
                true
            }
        }
    }

    private lateinit var fusedClient: FusedLocationProviderClient
    private val serviceScope = CoroutineScope(Dispatchers.IO + SupervisorJob())
    private var liveWatchDecayJob: Job? = null
    private var currentMode: LocationMode = LocationMode.AMBIENT

    private val locationCallback = object : LocationCallback() {
        override fun onLocationResult(result: LocationResult) {
            result.lastLocation?.let(::handleLocation)
        }
    }

    private val batteryReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            val ctx = context ?: return
            refreshBatteryNow(ctx)
        }
    }
    private var batteryReceiverRegistered = false

    override fun onCreate() {
        super.onCreate()
        fusedClient = LocationServices.getFusedLocationProviderClient(this)
        refreshBatteryNow(this)
        runCatching {
            val filter = IntentFilter().apply {
                addAction(Intent.ACTION_BATTERY_CHANGED)
                addAction(Intent.ACTION_POWER_CONNECTED)
                addAction(Intent.ACTION_POWER_DISCONNECTED)
            }
            ContextCompat.registerReceiver(this, batteryReceiver, filter, ContextCompat.RECEIVER_NOT_EXPORTED)
            batteryReceiverRegistered = true
        }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_STOP, null -> {
                stopTracking()
                stopSelf()
                return START_NOT_STICKY
            }
            ACTION_PAUSE_SURPRISE -> {
                // Stop active GPS & FGS cleanly while marking honest Surprise Mode state
                currentMode = LocationMode.PAUSED_SURPRISE
                sanityFilter.reset()
                stopTracking()
                _myTelemetry.value = _myTelemetry.value.copy(
                    mode = LocationMode.PAUSED_SURPRISE,
                    placeLabel = "Paused for a surprise",
                    updatedAtEpochMs = System.currentTimeMillis(),
                )
                stopSelf()
                return START_NOT_STICKY
            }
            ACTION_SET_PRECISE_MODE -> {
                if (!hasForegroundLocationPermission(this)) {
                    stopSelf()
                    return START_NOT_STICKY
                }
                val enabled = intent?.getBooleanExtra(EXTRA_PRECISE_ENABLED, false) ?: false
                preciseLiveMode = enabled
                liveWatchDecayJob?.cancel()
                val nextMode = if (enabled) LocationMode.LIVE_WATCH else LocationMode.AMBIENT
                currentMode = nextMode
                val text = if (enabled) "Precise live tracking active" else "Sharing accurate location with partner"
                if (!promoteForegroundSafely(text)) {
                    stopSelf()
                    return START_NOT_STICKY
                }
                requestUpdates(nextMode)
                return if (hasBackgroundLocationPermission(this)) START_STICKY else START_NOT_STICKY
            }
            ACTION_BOOST_LIVE_WATCH -> {
                if (!hasForegroundLocationPermission(this)) {
                    stopSelf()
                    return START_NOT_STICKY
                }
                currentMode = LocationMode.LIVE_WATCH
                if (!promoteForegroundSafely("Live precision active for partner")) {
                    stopSelf()
                    return START_NOT_STICKY
                }
                requestUpdates(LocationMode.LIVE_WATCH)
                scheduleWatchDecay()
                return START_NOT_STICKY
            }
            else -> {
                if (!hasForegroundLocationPermission(this)) {
                    stopSelf()
                    return START_NOT_STICKY
                }
                preciseLiveMode = false
                currentMode = LocationMode.AMBIENT
                if (!promoteForegroundSafely("Sharing ambient location with partner")) {
                    stopSelf()
                    return START_NOT_STICKY
                }
                requestUpdates(LocationMode.AMBIENT)
                return if (hasBackgroundLocationPermission(this)) START_STICKY else START_NOT_STICKY
            }
        }
    }

    private fun scheduleWatchDecay() {
        liveWatchDecayJob?.cancel()
        liveWatchDecayJob = serviceScope.launch {
            delay(60_000L)
            if (currentMode == LocationMode.LIVE_WATCH && !preciseLiveMode) {
                currentMode = LocationMode.AMBIENT
                if (promoteForegroundSafely("Sharing accurate location with partner")) {
                    requestUpdates(LocationMode.AMBIENT)
                } else {
                    stopSelf()
                }
            }
        }
    }

    private fun promoteForegroundSafely(statusText: String): Boolean {
        val manager = getSystemService(NotificationManager::class.java)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                CHANNEL_ID,
                "Live Partner Location",
                NotificationManager.IMPORTANCE_LOW,
            ).apply {
                description = "Battery-efficient live location sharing between paired partners"
            }
            manager.createNotificationChannel(channel)
        }

        val notif = NotificationCompat.Builder(this, CHANNEL_ID)
            .setContentTitle("Love Connect")
            .setContentText(statusText)
            .setSmallIcon(android.R.drawable.ic_menu_mylocation)
            .setOngoing(true)
            .setSilent(true)
            .build()

        val fgsType = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            ServiceInfo.FOREGROUND_SERVICE_TYPE_LOCATION
        } else {
            0
        }
        return try {
            ServiceCompat.startForeground(this, NOTIF_ID, notif, fgsType)
            true
        } catch (_: SecurityException) {
            false
        } catch (_: IllegalStateException) {
            // Covers ForegroundServiceStartNotAllowedException on API 31+
            false
        }
    }

    @SuppressLint("MissingPermission")
    private fun requestUpdates(mode: LocationMode) {
        if (!hasForegroundLocationPermission(this)) return
        fusedClient.removeLocationUpdates(locationCallback)
        val req = when (mode) {
            LocationMode.LIVE_WATCH -> LocationRequest.Builder(Priority.PRIORITY_HIGH_ACCURACY, 2_000L)
                .setMinUpdateIntervalMillis(1_200L)
                .setMinUpdateDistanceMeters(2f)
                .setGranularity(Granularity.GRANULARITY_FINE)
                .setMaxUpdateAgeMillis(5_000L)
                .build()
            LocationMode.MOVING -> LocationRequest.Builder(Priority.PRIORITY_HIGH_ACCURACY, 15_000L)
                .setMinUpdateDistanceMeters(10f)
                .setGranularity(Granularity.GRANULARITY_FINE)
                .setMaxUpdateAgeMillis(10_000L)
                .build()
            LocationMode.AMBIENT -> LocationRequest.Builder(Priority.PRIORITY_HIGH_ACCURACY, 45_000L)
                .setMinUpdateIntervalMillis(20_000L)
                .setMinUpdateDistanceMeters(20f)
                .setGranularity(Granularity.GRANULARITY_FINE)
                .setMaxUpdateAgeMillis(15_000L)
                .build()
            LocationMode.PAUSED_SURPRISE -> return
        }
        runCatching {
            fusedClient.requestLocationUpdates(req, locationCallback, Looper.getMainLooper())
        }
    }

    private val sanityFilter = LocationSanityFilter()
    @Volatile private var preciseLiveMode: Boolean = false

    private fun handleLocation(loc: Location) {
        val now = System.currentTimeMillis()
        val decision = sanityFilter.evaluate(
            LocationFixSample(
                latitude = loc.latitude,
                longitude = loc.longitude,
                accuracyMeters = if (loc.hasAccuracy()) loc.accuracy else 999f,
                speedMps = if (loc.hasSpeed()) loc.speed else 0f,
                timestampMs = now,
            ),
        )
        if (!decision.accept) return

        val (batteryPct, charging) = readLiveBatterySnapshot(this)
        val speedKmh = loc.speed * 3.6f
        val activity = when {
            speedKmh >= 18f -> "Driving · ${speedKmh.toInt()} km/h"
            speedKmh >= 3.5f -> "Walking"
            else -> "Stationary"
        }

        if (currentMode == LocationMode.AMBIENT && loc.speed >= 1.8f) {
            currentMode = LocationMode.MOVING
            requestUpdates(LocationMode.MOVING)
        }

        _myTelemetry.value = LocationTelemetry(
            latitude = decision.effectiveLatitude,
            longitude = decision.effectiveLongitude,
            accuracyMeters = loc.accuracy,
            speedMps = loc.speed,
            bearingDeg = loc.bearing,
            batteryPercent = batteryPct,
            isCharging = charging,
            placeLabel = if (loc.accuracy <= 25f) "Precise GPS fix" else "Nearby",
            activityLabel = activity,
            mode = currentMode,
            updatedAtEpochMs = now,
        )
    }

    private fun stopTracking() {
        liveWatchDecayJob?.cancel()
        runCatching { fusedClient.removeLocationUpdates(locationCallback) }
    }

    override fun onDestroy() {
        stopTracking()
        if (batteryReceiverRegistered) {
            runCatching { unregisterReceiver(batteryReceiver) }
            batteryReceiverRegistered = false
        }
        serviceScope.cancel()
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null
}
