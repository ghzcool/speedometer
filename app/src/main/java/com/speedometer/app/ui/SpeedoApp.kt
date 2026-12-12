package com.speedometer.app.ui

import android.Manifest
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.speedometer.app.AppContainer
import com.speedometer.app.ui.theme.SpeedoBlack
import com.speedometer.app.util.AppPermissions

/**
 * Single-activity navigation root. `detailsTripId == 0L` means the speedometer screen.
 */
@Composable
fun SpeedoApp(
    container: AppContainer,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val state by container.recording.state.collectAsStateWithLifecycle()

    var hasLocation by remember { mutableStateOf(AppPermissions.hasAnyLocation(context)) }
    var locationEnabled by remember { mutableStateOf(AppPermissions.isLocationEnabled(context)) }
    var denied by rememberSaveable { mutableStateOf(false) }
    var detailsTripId by rememberSaveable { mutableStateOf(0L) }

    val permissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) {
        val granted = AppPermissions.hasAnyLocation(context)
        hasLocation = granted
        denied = !granted
        locationEnabled = AppPermissions.isLocationEnabled(context)
        if (granted) {
            container.startLive()
        }
    }

    val requestPermissions: () -> Unit = {
        val permissions = buildList {
            add(Manifest.permission.ACCESS_FINE_LOCATION)
            add(Manifest.permission.ACCESS_COARSE_LOCATION)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                add(Manifest.permission.POST_NOTIFICATIONS)
            }
        }
        permissionLauncher.launch(permissions.toTypedArray())
    }

    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                hasLocation = AppPermissions.hasAnyLocation(context)
                locationEnabled = AppPermissions.isLocationEnabled(context)
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    LaunchedEffect(state.error) {
        val message = state.error ?: return@LaunchedEffect
        Toast.makeText(context, message, Toast.LENGTH_SHORT).show()
        container.recording.clearError()
    }

    LaunchedEffect(state.lastSavedTripId) {
        val savedId = state.lastSavedTripId ?: return@LaunchedEffect
        detailsTripId = savedId
        container.consumeSavedTrip()
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(SpeedoBlack),
        contentAlignment = Alignment.TopCenter
    ) {
        when {
            !hasLocation -> PermissionScreen(
                denied = denied,
                onRequest = requestPermissions,
                onOpenSettings = { openAppSettings(context) },
                modifier = Modifier.fillMaxSize()
            )

            detailsTripId != 0L -> {
                TripDetailsScreen(
                    container = container,
                    tripId = detailsTripId,
                    onBack = { detailsTripId = 0L },
                    modifier = Modifier.fillMaxSize()
                )
            }

            else -> SpeedScreen(
                container = container,
                state = state,
                locationEnabled = locationEnabled,
                onStartTrip = { container.startTrip() },
                onStopTrip = { container.stopTrip() },
                onOpenTrip = { detailsTripId = it },
                onOpenLocationSettings = { openLocationSettings(context) },
                modifier = Modifier.fillMaxSize()
            )
        }
    }
}

private fun openAppSettings(context: Context) {
    val intent = Intent(
        Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
        Uri.fromParts("package", context.packageName, null)
    ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    runCatching { context.startActivity(intent) }
}

private fun openLocationSettings(context: Context) {
    val intent = Intent(Settings.ACTION_LOCATION_SOURCE_SETTINGS)
        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    runCatching { context.startActivity(intent) }
}
