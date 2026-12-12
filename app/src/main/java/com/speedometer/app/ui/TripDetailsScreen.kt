package com.speedometer.app.ui

import android.content.Intent
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.IosShare
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.speedometer.app.AppContainer
import com.speedometer.app.R
import com.speedometer.app.data.Trip
import com.speedometer.app.export.GpxExporter
import com.speedometer.app.ui.theme.SpeedoBlack
import com.speedometer.app.ui.theme.SpeedoDanger
import com.speedometer.app.ui.theme.SpeedoLime
import com.speedometer.app.ui.theme.SpeedoMuted
import com.speedometer.app.ui.theme.SpeedoWhite
import com.speedometer.app.util.Formatters
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.math.roundToInt

/**
 * Trip details: map, speed chart, six statistics cards, GPX export.
 */
@Composable
fun TripDetailsScreen(
    container: AppContainer,
    tripId: Long,
    onBack: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val trip by remember(tripId) {
        container.repository.observeTrip(tripId)
    }.collectAsStateWithLifecycle(initialValue = null)
    val points by remember(tripId) {
        container.repository.observePoints(tripId)
    }.collectAsStateWithLifecycle(initialValue = emptyList())
    var exporting by remember { mutableStateOf(false) }
    var exportFile by remember { mutableStateOf<GpxExporter.ExportFile?>(null) }
    var pendingSave by remember { mutableStateOf<GpxExporter.ExportFile?>(null) }

    val saveLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("application/gpx+xml")
    ) { target ->
        val file = pendingSave
        pendingSave = null
        if (target != null && file != null) {
            val saved = GpxExporter.copyTo(context, file, target)
            Toast.makeText(
                context,
                if (saved) R.string.export_saved else R.string.export_failed,
                Toast.LENGTH_SHORT
            ).show()
        }
    }

    BackHandler(onBack = onBack)

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(SpeedoBlack)
    ) {
        val current = trip
        if (current == null) {
            CircularProgressIndicator(
                color = SpeedoLime,
                strokeWidth = 2.dp,
                modifier = Modifier
                    .align(Alignment.Center)
                    .size(28.dp)
            )
        } else {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .statusBarsPadding()
            ) {
                DetailsTopBar(
                    trip = current,
                    exporting = exporting,
                    onBack = onBack,
                    onExport = {
                        if (!exporting) {
                            exporting = true
                            scope.launch {
                                val result = runCatching {
                                    withContext(Dispatchers.IO) {
                                        val loaded = container.repository.load(tripId)
                                            ?: error("trip $tripId not found")
                                        GpxExporter.export(context, loaded.first, loaded.second)
                                    }
                                }
                                exporting = false
                                result.onSuccess { file ->
                                    exportFile = file
                                }.onFailure {
                                    Toast.makeText(
                                        context,
                                        R.string.export_failed,
                                        Toast.LENGTH_SHORT
                                    ).show()
                                }
                            }
                        }
                    }
                )
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .navigationBarsPadding()
                        .verticalScroll(rememberScrollState())
                ) {
                    TripMap(
                        points = points,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(300.dp)
                    )
                    Spacer(Modifier.height(18.dp))
                    SpeedChart(
                        trip = current,
                        points = points,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Spacer(Modifier.height(22.dp))
                    StatsGrid(trip = current)
                    Spacer(Modifier.height(16.dp))
                    Text(
                        text = stringResource(R.string.trip_points, current.pointCount),
                        style = MaterialTheme.typography.bodySmall,
                        color = SpeedoMuted,
                        textAlign = TextAlign.Center,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(bottom = 40.dp)
                    )
                }
            }
        }
    }

    exportFile?.let { file ->
        ExportDialog(
            fileName = file.name,
            onSave = {
                pendingSave = file
                exportFile = null
                saveLauncher.launch(file.name)
            },
            onShare = {
                exportFile = null
                runCatching {
                    context.startActivity(
                        Intent.createChooser(
                            GpxExporter.shareIntent(context, file),
                            context.getString(R.string.export_share_title)
                        )
                    )
                }.onFailure {
                    Toast.makeText(context, R.string.export_failed, Toast.LENGTH_SHORT).show()
                }
            },
            onDismiss = { exportFile = null }
        )
    }
}

@Composable
private fun DetailsTopBar(
    trip: Trip,
    exporting: Boolean,
    onBack: () -> Unit,
    onExport: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = 12.dp, end = 12.dp, top = 8.dp, bottom = 6.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        CircleIconButton(
            icon = Icons.AutoMirrored.Outlined.ArrowBack,
            contentDescription = stringResource(R.string.action_back),
            onClick = onBack
        )
        Spacer(Modifier.size(14.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = stringResource(R.string.details_title).uppercase(),
                style = MaterialTheme.typography.labelSmall,
                color = SpeedoMuted,
                letterSpacing = 1.4.sp
            )
            Spacer(Modifier.height(2.dp))
            Text(
                text = Formatters.dateTime(trip.startedAt),
                style = MaterialTheme.typography.titleMedium,
                color = SpeedoWhite,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
        CircleIconButton(
            icon = Icons.Outlined.IosShare,
            contentDescription = stringResource(R.string.export_gpx),
            onClick = onExport,
            enabled = !exporting,
            tint = if (exporting) SpeedoMuted else SpeedoWhite
        )
    }
}

@Composable
private fun StatsGrid(trip: Trip) {
    val km = stringResource(R.string.unit_km)
    val m = stringResource(R.string.unit_m)
    val unitKmh = stringResource(R.string.unit_kmh)

    val distance = Formatters.distanceValue(trip.distanceMeters, km, m)
    val duration = Formatters.duration(trip.durationMillis)
    val average = Formatters.kmhNumber(trip.avgSpeedMps) + " " + unitKmh
    val maximum = Formatters.speedKmh(trip.maxSpeedMps).toString() + " " + unitKmh
    val moving = Formatters.duration(trip.movingMillis)
    val stopped = Formatters.duration(
        (trip.durationMillis - trip.movingMillis).coerceAtLeast(0L)
    )

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 20.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            StatCard(
                label = stringResource(R.string.stat_distance),
                value = distance,
                modifier = Modifier.weight(1f)
            )
            StatCard(
                label = stringResource(R.string.stat_duration),
                value = duration,
                modifier = Modifier.weight(1f)
            )
        }
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            StatCard(
                label = stringResource(R.string.stat_avg_speed),
                value = average,
                modifier = Modifier.weight(1f)
            )
            StatCard(
                label = stringResource(R.string.stat_max_speed),
                value = maximum,
                modifier = Modifier.weight(1f)
            )
        }
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            StatCard(
                label = stringResource(R.string.stat_moving_time),
                value = moving,
                modifier = Modifier.weight(1f)
            )
            StatCard(
                label = stringResource(R.string.stat_stopped_time),
                value = stopped,
                modifier = Modifier.weight(1f)
            )
        }
    }
}
