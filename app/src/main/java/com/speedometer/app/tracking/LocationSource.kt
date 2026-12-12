package com.speedometer.app.tracking

import android.annotation.SuppressLint
import android.content.Context
import android.location.Location
import android.location.LocationListener
import android.location.LocationManager
import android.os.Bundle
import android.os.Looper
import android.util.Log
import com.speedometer.app.R
import com.speedometer.app.util.AppPermissions

/**
 * Thin [LocationManager] wrapper for the speedometer.
 *
 * Requests `GPS_PROVIDER` at ~1 Hz with no distance filter (a speedometer needs even tiny
 * movements); falls back to `NETWORK_PROVIDER` when GPS is unavailable or disabled.
 * All callbacks arrive on the main looper, matching the service's threading model.
 */
class LocationSource(
    private val context: Context,
    private val onLocation: (Location) -> Unit,
    private val onError: (String) -> Unit
) {

    private val locationManager: LocationManager? =
        context.getSystemService(Context.LOCATION_SERVICE) as? LocationManager

    private var started = false
    private var reportedNoProvider = false
    private var registeredProvider: String? = null

    private val listener = object : LocationListener {
        override fun onLocationChanged(location: Location) {
            if (started) onLocation(location)
        }

        override fun onProviderEnabled(provider: String) {
            if (started) requestUpdates()
        }

        override fun onProviderDisabled(provider: String) {
            if (started) requestUpdates()
        }

        @Deprecated("Required by API 26-29 LocationListener")
        override fun onStatusChanged(provider: String?, status: Int, extras: Bundle?) = Unit
    }

    /** Starts (or restarts) delivering fixes; safe to call repeatedly. */
    fun start() {
        started = true
        requestUpdates()
    }

    /** Removes our listener. Safe to call repeatedly or after a failed start. */
    fun stop() {
        if (!started) return
        started = false
        registeredProvider = null
        runCatching { locationManager?.removeUpdates(listener) }
    }

    private fun requestUpdates() {
        val manager = locationManager
        if (manager == null) {
            reportUnavailable()
            return
        }

        val provider = when {
            isEnabled(manager, LocationManager.GPS_PROVIDER) -> LocationManager.GPS_PROVIDER
            isEnabled(manager, LocationManager.NETWORK_PROVIDER) -> LocationManager.NETWORK_PROVIDER
            else -> null
        }
        if (provider == null) {
            reportUnavailable()
            return
        }
        reportedNoProvider = false
        if (provider == registeredProvider) return

        // Provider changed: re-register instead of stacking listeners.
        runCatching { manager.removeUpdates(listener) }
        registeredProvider = null
        try {
            manager.requestLocationUpdates(
                provider,
                UPDATE_INTERVAL_MS,
                MIN_DISTANCE_M,
                listener,
                Looper.getMainLooper()
            )
            registeredProvider = provider
            Log.i(TAG, "requesting updates from $provider")
        } catch (security: SecurityException) {
            Log.e(TAG, "location permission denied", security)
            onError(context.getString(R.string.error_location_permission))
        } catch (exception: Exception) {
            Log.e(TAG, "unable to request location updates", exception)
            reportUnavailable()
        }
    }

    private fun reportUnavailable() {
        if (reportedNoProvider) return
        reportedNoProvider = true
        Log.w(TAG, "no location provider available")
        onError(context.getString(R.string.error_location_unavailable))
    }

    private fun isEnabled(manager: LocationManager, provider: String): Boolean =
        runCatching { manager.isProviderEnabled(provider) }.getOrDefault(false)

    companion object {
        private const val TAG = "LocationSource"
        private const val UPDATE_INTERVAL_MS = 1_000L
        private const val MIN_DISTANCE_M = 0f

        /**
         * Newest cached fix across enabled providers, used to show a speed immediately on
         * start instead of waiting for the first GPS fix. Null when nothing is cached or
         * location permission is missing.
         */
        @SuppressLint("MissingPermission")
        fun lastKnown(context: Context): Location? {
            if (!AppPermissions.hasAnyLocation(context)) return null
            val manager = context.getSystemService(Context.LOCATION_SERVICE) as? LocationManager
                ?: return null
            val providers = runCatching { manager.getProviders(true) }.getOrDefault(emptyList())
            return providers.mapNotNull { provider ->
                runCatching { manager.getLastKnownLocation(provider) }.getOrNull()
            }.maxByOrNull { it.time }
        }
    }
}
