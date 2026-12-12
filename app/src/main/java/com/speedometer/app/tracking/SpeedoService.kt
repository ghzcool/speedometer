package com.speedometer.app.tracking

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.location.Location
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.os.SystemClock
import android.util.Log
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import com.speedometer.app.AppContainer
import com.speedometer.app.R
import com.speedometer.app.util.AppPermissions
import com.speedometer.app.util.Formatters
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

/**
 * Foreground location service and the only producer of live speed.
 *
 * The service always listens to location while running, so the speedometer works without a
 * trip. [startTrip] / [stopTrip] toggle the [RecordingEngine]; the finished trip is stored in
 * Room and its id is published through [RecordingState.lastSavedTripId].
 *
 * All state below is touched on the main thread: LocationManager callbacks, the watchdog and
 * lifecycle methods all arrive there. Persisting happens on [persistScope].
 */
class SpeedoService : Service() {

    private lateinit var container: AppContainer
    private lateinit var locationSource: LocationSource

    private val engine = RecordingEngine()
    private val handler = Handler(Looper.getMainLooper())

    /**
     * Outlives [onDestroy] on purpose: a trip finished while the service is being torn down
     * must still reach Room, so this scope is never cancelled.
     */
    private val persistScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    private var foregroundStarted = false
    private var locationStarted = false
    private var cachedFixShown = false
    private var lastFixElapsedMs = 0L
    private var lastNotificationElapsedMs = 0L

    private val watchdog = object : Runnable {
        override fun run() {
            if (!foregroundStarted) return
            val now = SystemClock.elapsedRealtime()
            val fixTimedOut = lastFixElapsedMs == 0L || now - lastFixElapsedMs > GPS_FIX_TIMEOUT_MS
            if (fixTimedOut && container.recording.state.value.gpsFix) {
                container.recording.update {
                    it.copy(gpsFix = false, speedKmh = 0.0, accuracyMeters = null)
                }
                updateNotification(force = true)
            }
            handler.postDelayed(this, WATCHDOG_INTERVAL_MS)
        }
    }

    override fun onCreate() {
        super.onCreate()
        container = AppContainer.get(this)
        createNotificationChannels()
        locationSource = LocationSource(this, ::handleLocation, ::handleLocationError)
        engine.resetLive()

        // A trip cannot survive process death: do not leave a stale "recording" flag behind.
        if (container.recording.state.value.recording) {
            container.recording.update { it.copy(recording = false, startedAt = null) }
        }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val action = intent?.action
        Log.i(TAG, "onStartCommand action=$action")

        if (!AppPermissions.hasAnyLocation(this)) {
            reportError(getString(R.string.error_location_permission))
            stopSelfSafely()
            return START_NOT_STICKY
        }

        if (!enterForeground()) {
            stopSelfSafely()
            return START_NOT_STICKY
        }

        when (action) {
            ACTION_STOP_TRIP -> {
                finishTrip()
                return START_NOT_STICKY
            }
            ACTION_STOP_TRIP_AND_STOP -> {
                // The notification action runs while the UI may be in the background: persist
                // the trip and tear the service down instead of leaving a live notification.
                finishTrip()
                stopSelfSafely()
                return START_NOT_STICKY
            }
        }

        if (!startLocation()) {
            stopSelfSafely()
            return START_NOT_STICKY
        }
        handler.removeCallbacks(watchdog)
        handler.postDelayed(watchdog, WATCHDOG_INTERVAL_MS)

        if (action == ACTION_START_TRIP) startTrip()
        return START_NOT_STICKY
    }

    override fun onDestroy() {
        if (engine.isRecording) finishTrip()
        stopLocation()
        handler.removeCallbacksAndMessages(null)
        if (foregroundStarted) {
            ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE)
            foregroundStarted = false
        }
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    // ---------------------------------------------------------------- location

    private fun startLocation(): Boolean {
        return try {
            // Safe to repeat: if the provider was disabled when the service started, a later
            // start (e.g. after the user turns location on) registers again.
            locationSource.start()
            locationStarted = true
            // Show the last cached speed at once instead of waiting for the first GPS fix.
            // Fed once per service lifetime and never after a trip starts, so the trip cannot
            // inherit distance from a stale cached position.
            if (!cachedFixShown && !engine.isRecording) {
                cachedFixShown = true
                val cached = LocationSource.lastKnown(this)
                if (cached != null &&
                    System.currentTimeMillis() - cached.time in 0..CACHED_FIX_MAX_AGE_MS
                ) {
                    handleLocation(cached, cached = true)
                }
            }
            true
        } catch (security: SecurityException) {
            Log.e(TAG, "location permission denied", security)
            reportError(getString(R.string.error_location_permission))
            false
        } catch (exception: Exception) {
            Log.e(TAG, "unable to start location", exception)
            reportError(getString(R.string.error_location_unavailable))
            false
        }
    }

    private fun stopLocation() {
        if (!locationStarted) return
        locationStarted = false
        runCatching { locationSource.stop() }
    }

    private fun handleLocation(location: Location, cached: Boolean = false) {
        val timeMs = if (location.time > 0L) location.time else System.currentTimeMillis()
        val accuracy = if (location.hasAccuracy()) location.accuracy else 0f
        val speed = if (location.hasSpeed()) location.speed.toDouble() else null

        val usable = engine.onSample(
            TripSample(
                timeMs = timeMs,
                lat = location.latitude,
                lon = location.longitude,
                speedMps = speed,
                accuracyM = accuracy
            )
        )
        if (!usable) return

        if (!cached) lastFixElapsedMs = SystemClock.elapsedRealtime()
        publishLiveState(accuracy)
        if (!cached) updateNotification()
    }

    private fun handleLocationError(message: String) {
        Log.w(TAG, "location error: $message")
        reportError(message)
    }

    private fun publishLiveState(accuracy: Float) {
        container.recording.update { state ->
            state.copy(
                speedKmh = engine.speedMps * 3.6,
                maxSpeedKmh = if (engine.isRecording) {
                    engine.currentMaxSpeedMps * 3.6
                } else {
                    state.maxSpeedKmh
                },
                distanceMeters = if (engine.isRecording) {
                    engine.currentDistanceMeters
                } else {
                    state.distanceMeters
                },
                gpsFix = true,
                accuracyMeters = accuracy.takeIf { it > 0f }
            )
        }
    }

    // ---------------------------------------------------------------- trip

    private fun startTrip() {
        if (engine.isRecording) return
        val startedAt = System.currentTimeMillis()
        // Drop the anchor from before the trip: without this the first fix would add the
        // distance travelled between the cached fix and "start".
        engine.resetLive()
        engine.startTrip(startedAt)
        container.recording.update {
            it.copy(
                recording = true,
                startedAt = startedAt,
                speedKmh = 0.0,
                maxSpeedKmh = 0.0,
                distanceMeters = 0.0,
                error = null,
                lastSavedTripId = null
            )
        }
        updateNotification(force = true)
    }

    private fun finishTrip() {
        if (!engine.isRecording) return
        val draft = engine.finishTrip(System.currentTimeMillis())
        container.recording.update {
            it.copy(
                recording = false,
                startedAt = null,
                speedKmh = engine.speedMps * 3.6,
                maxSpeedKmh = 0.0,
                distanceMeters = 0.0
            )
        }
        persist(draft)
        updateNotification(force = true)
    }

    private fun persist(draft: TripDraft) {
        if (draft.trip.pointCount == 0) {
            Log.i(TAG, "trip finished without points, nothing to save")
            container.recording.update {
                it.copy(error = getString(R.string.error_no_gps_data))
            }
            return
        }
        persistScope.launch {
            try {
                val id = container.repository.save(draft.trip, draft.points)
                Log.i(TAG, "trip saved id=$id points=${draft.trip.pointCount}")
                container.recording.update { it.copy(lastSavedTripId = id) }
                postSavedNotification(draft)
            } catch (exception: Exception) {
                Log.e(TAG, "unable to save trip", exception)
                container.recording.update { it.copy(error = getString(R.string.error_save_trip)) }
            }
        }
    }

    // ---------------------------------------------------------------- notifications

    private fun enterForeground(): Boolean {
        if (foregroundStarted) return true
        val type = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            ServiceInfo.FOREGROUND_SERVICE_TYPE_LOCATION
        } else {
            0
        }
        return try {
            ServiceCompat.startForeground(this, NOTIFICATION_ID, buildOngoingNotification(), type)
            foregroundStarted = true
            lastNotificationElapsedMs = SystemClock.elapsedRealtime()
            true
        } catch (security: SecurityException) {
            Log.e(TAG, "foreground start denied", security)
            reportError(getString(R.string.error_location_permission))
            false
        } catch (exception: Exception) {
            Log.e(TAG, "unable to enter foreground", exception)
            reportError(getString(R.string.error_location_unavailable))
            false
        }
    }

    private fun buildOngoingNotification(): Notification {
        val recording = engine.isRecording
        val speed = Formatters.speedKmh(engine.speedMps).toString()
        val hasFix = container.recording.state.value.gpsFix

        val title = if (recording) {
            getString(R.string.notification_trip_title)
        } else {
            getString(R.string.notification_live_title)
        }
        val text = when {
            recording && !hasFix -> getString(
                R.string.notification_trip_waiting,
                Formatters.kmNumber(engine.currentDistanceMeters)
            )
            recording -> getString(
                R.string.notification_trip_text,
                speed,
                Formatters.kmNumber(engine.currentDistanceMeters)
            )
            !hasFix -> getString(R.string.notification_live_waiting)
            else -> getString(R.string.notification_live_text, speed)
        }

        return NotificationCompat.Builder(this, CHANNEL_LIVE)
            .setSmallIcon(R.drawable.ic_stat_speed)
            .setContentTitle(title)
            .setContentText(text)
            .setContentIntent(openAppIntent())
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setSilent(true)
            .setShowWhen(false)
            .setCategory(NotificationCompat.CATEGORY_SERVICE)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .setForegroundServiceBehavior(NotificationCompat.FOREGROUND_SERVICE_IMMEDIATE)
            .apply {
                if (recording) {
                    addAction(
                        0,
                        getString(R.string.notification_action_stop),
                        finishPendingIntent()
                    )
                }
            }
            .build()
    }

    /** Live updates are throttled so the notification does not rebuild on every fix. */
    private fun updateNotification(force: Boolean = false) {
        if (!foregroundStarted) return
        val now = SystemClock.elapsedRealtime()
        if (!force && now - lastNotificationElapsedMs < NOTIFICATION_MIN_INTERVAL_MS) return
        lastNotificationElapsedMs = now
        if (!AppPermissions.hasNotifications(this)) return
        runCatching {
            NotificationManagerCompat.from(this).notify(NOTIFICATION_ID, buildOngoingNotification())
        }
    }

    private fun postSavedNotification(draft: TripDraft) {
        if (!AppPermissions.hasNotifications(this)) return
        val text = Formatters.distanceValue(
            draft.trip.distanceMeters,
            getString(R.string.unit_km),
            getString(R.string.unit_m)
        )
        val notification = NotificationCompat.Builder(this, CHANNEL_TRIP)
            .setSmallIcon(R.drawable.ic_stat_speed)
            .setContentTitle(getString(R.string.notification_trip_saved))
            .setContentText(text)
            .setContentIntent(openAppIntent())
            .setAutoCancel(true)
            .setCategory(NotificationCompat.CATEGORY_STATUS)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .build()
        runCatching {
            NotificationManagerCompat.from(this).notify(SAVED_NOTIFICATION_ID, notification)
        }
    }

    private fun openAppIntent(): PendingIntent? {
        val launch = packageManager.getLaunchIntentForPackage(packageName) ?: return null
        launch.addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP)
        return PendingIntent.getActivity(
            this,
            0,
            launch,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }

    private fun finishPendingIntent(): PendingIntent = PendingIntent.getService(
        this,
        1,
        Intent(this, SpeedoService::class.java).setAction(ACTION_STOP_TRIP_AND_STOP),
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
    )

    private fun createNotificationChannels() {
        val manager = getSystemService(NotificationManager::class.java) ?: return
        manager.createNotificationChannel(
            NotificationChannel(
                CHANNEL_LIVE,
                getString(R.string.notification_channel_live),
                NotificationManager.IMPORTANCE_LOW
            ).apply {
                setShowBadge(false)
                setSound(null, null)
            }
        )
        manager.createNotificationChannel(
            NotificationChannel(
                CHANNEL_TRIP,
                getString(R.string.notification_channel_trip),
                NotificationManager.IMPORTANCE_LOW
            ).apply {
                setShowBadge(false)
                setSound(null, null)
            }
        )
    }

    // ---------------------------------------------------------------- teardown

    private fun reportError(message: String) {
        container.recording.update { it.copy(error = message) }
    }

    private fun stopSelfSafely() {
        stopLocation()
        handler.removeCallbacks(watchdog)
        if (foregroundStarted) {
            ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE)
            foregroundStarted = false
        }
        stopSelf()
    }

    companion object {
        private const val TAG = "SpeedoService"

        private const val CHANNEL_LIVE = "live"
        private const val CHANNEL_TRIP = "trip"
        private const val NOTIFICATION_ID = 100
        private const val SAVED_NOTIFICATION_ID = 101

        private const val WATCHDOG_INTERVAL_MS = 1_000L
        private const val GPS_FIX_TIMEOUT_MS = 10_000L
        private const val NOTIFICATION_MIN_INTERVAL_MS = 1_000L
        private const val CACHED_FIX_MAX_AGE_MS = 120_000L

        private const val ACTION_START = "com.speedometer.app.action.START"
        private const val ACTION_START_TRIP = "com.speedometer.app.action.START_TRIP"
        private const val ACTION_STOP_TRIP = "com.speedometer.app.action.STOP_TRIP"
        private const val ACTION_STOP_TRIP_AND_STOP =
            "com.speedometer.app.action.STOP_TRIP_AND_STOP"

        /** Starts (or keeps) the live speedometer. Idempotent. */
        fun start(context: Context) {
            val app = context.applicationContext
            if (!AppPermissions.hasAnyLocation(app)) {
                AppContainer.get(app).recording.update {
                    it.copy(error = app.getString(R.string.error_location_permission))
                }
                return
            }
            // With location services off the screen shows its own banner; starting the
            // service would only add an "unavailable" toast on every launch.
            if (!AppPermissions.isLocationEnabled(app)) return
            send(app, ACTION_START)
        }

        /** Stops the live service unless a trip is being recorded. */
        fun stopIfNotRecording(context: Context) {
            val app = context.applicationContext
            if (AppContainer.get(app).recording.state.value.recording) return
            app.stopService(Intent(app, SpeedoService::class.java))
        }

        /** Starts a measurement, bringing the service up if needed. */
        fun startTrip(context: Context) {
            val app = context.applicationContext
            if (!AppPermissions.hasAnyLocation(app)) {
                AppContainer.get(app).recording.update {
                    it.copy(error = app.getString(R.string.error_location_permission))
                }
                return
            }
            if (!AppPermissions.isLocationEnabled(app)) return
            send(app, ACTION_START_TRIP)
        }

        /** Finishes the measurement and saves it; no-op when nothing is being recorded. */
        fun stopTrip(context: Context) {
            val app = context.applicationContext
            if (!AppContainer.get(app).recording.state.value.recording) return
            send(app, ACTION_STOP_TRIP)
        }

        private fun send(app: Context, action: String) {
            val intent = Intent(app, SpeedoService::class.java).setAction(action)
            try {
                ContextCompat.startForegroundService(app, intent)
            } catch (security: SecurityException) {
                Log.e(TAG, "foreground service start denied", security)
                AppContainer.get(app).recording.update {
                    it.copy(error = app.getString(R.string.error_location_permission))
                }
            } catch (notAllowed: IllegalStateException) {
                // ForegroundServiceStartNotAllowedException: the app is in the background.
                Log.e(TAG, "foreground service start not allowed", notAllowed)
                AppContainer.get(app).recording.update {
                    it.copy(error = app.getString(R.string.error_location_unavailable))
                }
            } catch (exception: Exception) {
                Log.e(TAG, "unable to start service", exception)
                AppContainer.get(app).recording.update {
                    it.copy(error = app.getString(R.string.error_location_unavailable))
                }
            }
        }
    }
}
