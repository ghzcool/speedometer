package com.speedometer.app.ui

import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.FormatListBulleted
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.input.pointer.pointerInput
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.speedometer.app.AppContainer
import com.speedometer.app.BuildConfig
import com.speedometer.app.R
import com.speedometer.app.data.DemoTripFactory
import com.speedometer.app.tracking.RecordingState
import com.speedometer.app.ui.theme.DsegFontFamily
import com.speedometer.app.ui.theme.SpeedoBlack
import com.speedometer.app.ui.theme.SpeedoBorder
import com.speedometer.app.ui.theme.SpeedoCard
import com.speedometer.app.ui.theme.SpeedoDanger
import com.speedometer.app.ui.theme.SpeedoLime
import com.speedometer.app.ui.theme.SpeedoMuted
import com.speedometer.app.ui.theme.SpeedoScrim
import com.speedometer.app.ui.theme.SpeedoSurface
import com.speedometer.app.ui.theme.SpeedoWhite
import com.speedometer.app.util.Formatters
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.math.min
import kotlin.math.roundToInt

/**
 * Main speedometer screen: live speed, GPS chip, start/stop action and the trips panel.
 */
@Composable
fun SpeedScreen(
    container: AppContainer,
    state: RecordingState,
    locationEnabled: Boolean,
    onStartTrip: () -> Unit,
    onStopTrip: () -> Unit,
    onOpenTrip: (Long) -> Unit,
    onOpenLocationSettings: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val view = LocalView.current
    val scope = rememberCoroutineScope()
    val trips by container.trips.collectAsStateWithLifecycle(initialValue = emptyList())

    var panelOpen by rememberSaveable { mutableStateOf(false) }
    var demoBusy by remember { mutableStateOf(false) }
    var now by remember { mutableLongStateOf(System.currentTimeMillis()) }

    val recording = state.recording

    DisposableEffect(recording) {
        val previous = view.keepScreenOn
        view.keepScreenOn = recording
        onDispose { view.keepScreenOn = previous }
    }

    LaunchedEffect(recording) {
        while (recording) {
            now = System.currentTimeMillis()
            delay(1_000L)
        }
    }

    BackHandler(enabled = panelOpen) { panelOpen = false }

    val onAddDemo: () -> Unit = {
        if (!demoBusy) {
            demoBusy = true
            scope.launch {
                val result = runCatching {
                    withContext(Dispatchers.IO) {
                        DemoTripFactory.insert(container.repository)
                    }
                }
                demoBusy = false
                Toast.makeText(
                    context,
                    if (result.isSuccess) R.string.demo_added else R.string.demo_failed,
                    Toast.LENGTH_SHORT
                ).show()
            }
        }
    }

    BoxWithConstraints(
        modifier = modifier
            .fillMaxSize()
            .background(SpeedoBlack)
    ) {
        val panelWidth = minOf(360.dp, maxWidth * 0.88f)

        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 20.dp, end = 16.dp, top = 10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                GpsChip(
                    state = state,
                    locationEnabled = locationEnabled,
                    onClick = onOpenLocationSettings
                )
                Spacer(Modifier.weight(1f))
                CircleIconButton(
                    icon = Icons.AutoMirrored.Outlined.FormatListBulleted,
                    contentDescription = stringResource(R.string.trips_title),
                    onClick = { panelOpen = true }
                )
            }

            AnimatedVisibility(visible = !locationEnabled) {
                LocationOffBanner(onOpenSettings = onOpenLocationSettings)
            }

            Column(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center
            ) {
                AnimatedVisibility(visible = recording) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        RecordingBadge()
                        Spacer(Modifier.height(22.dp))
                    }
                }
                SpeedDigits(kmh = displayedSpeed(state))
                Spacer(Modifier.height(2.dp))
                Text(
                    text = stringResource(R.string.unit_kmh).uppercase(),
                    modifier = Modifier.padding(start = 6.dp),
                    color = SpeedoMuted,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Medium,
                    letterSpacing = 3.sp
                )
                AnimatedVisibility(visible = recording) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Spacer(Modifier.height(30.dp))
                        LiveStats(state = state, now = now)
                    }
                }
            }

            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp)
                    .padding(bottom = 20.dp)
            ) {
                PrimaryButton(
                    text = stringResource(
                        if (recording) R.string.action_stop_trip else R.string.action_start_trip
                    ),
                    background = if (recording) SpeedoDanger else SpeedoLime,
                    contentColor = if (recording) SpeedoWhite else Color.Black,
                    onClick = if (recording) onStopTrip else onStartTrip
                )
            }
        }

        AnimatedVisibility(
            visible = panelOpen,
            enter = fadeIn(tween(180)),
            exit = fadeOut(tween(140))
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(SpeedoScrim)
                    .pointerInput(Unit) {
                        detectTapGestures { panelOpen = false }
                    }
            )
        }

        AnimatedVisibility(
            visible = panelOpen,
            modifier = Modifier.align(Alignment.CenterEnd),
            enter = slideInHorizontally(
                initialOffsetX = { it },
                animationSpec = tween(240)
            ) + fadeIn(tween(140)),
            exit = slideOutHorizontally(
                targetOffsetX = { it },
                animationSpec = tween(200)
            ) + fadeOut(tween(140))
        ) {
            TripsPanel(
                trips = trips,
                demoEnabled = BuildConfig.DEMO_ENABLED,
                demoBusy = demoBusy,
                onClose = { panelOpen = false },
                onOpenTrip = { id ->
                    panelOpen = false
                    onOpenTrip(id)
                },
                onDelete = { id ->
                    scope.launch { container.repository.delete(id) }
                },
                onAddDemo = onAddDemo,
                modifier = Modifier
                    .fillMaxHeight()
                    .width(panelWidth)
            )
        }
    }
}

private fun displayedSpeed(state: RecordingState): Int {
    val value = state.speedKmh
    return if (value.isFinite()) value.roundToInt().coerceAtLeast(0) else 0
}

@Composable
private fun GpsChip(
    state: RecordingState,
    locationEnabled: Boolean,
    onClick: () -> Unit
) {
    val hasFix = locationEnabled && state.gpsFix
    val dotColor = when {
        !locationEnabled -> SpeedoMuted
        hasFix -> SpeedoLime
        else -> SpeedoMuted
    }
    val shape = RoundedCornerShape(50)
    Row(
        modifier = Modifier
            .clip(shape)
            .background(SpeedoSurface)
            .border(1.dp, SpeedoBorder, shape)
            .clickable(enabled = !locationEnabled, onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .size(7.dp)
                .background(dotColor, CircleShape)
        )
        Spacer(Modifier.width(8.dp))
        if (!locationEnabled) {
            Text(
                text = stringResource(R.string.gps_off),
                fontSize = 12.sp,
                color = SpeedoMuted,
                maxLines = 1
            )
        } else if (!hasFix) {
            // Search strings already mention GPS in every translation; showing the "GPS"
            // label too would read "GPS Searching for GPS".
            Text(
                text = stringResource(R.string.gps_searching),
                fontSize = 12.sp,
                color = SpeedoMuted,
                maxLines = 1
            )
        } else {
            Text(
                text = stringResource(R.string.gps),
                fontSize = 12.sp,
                fontWeight = FontWeight.SemiBold,
                letterSpacing = 0.6.sp,
                color = SpeedoWhite
            )
            val accuracy = state.accuracyMeters
            if (accuracy != null) {
                Spacer(Modifier.width(6.dp))
                Text(
                    text = stringResource(R.string.gps_accuracy, accuracy.roundToInt()),
                    fontSize = 12.sp,
                    color = SpeedoMuted,
                    maxLines = 1
                )
            }
        }
    }
}

/**
 * DSEG7 digits fitted to the available width. The reference string is always three
 * glyphs, so the size (and therefore the visual weight) never changes with the value.
 */
@Composable
private fun SpeedDigits(kmh: Int) {
    val density = LocalDensity.current
    val measurer = rememberTextMeasurer()
    BoxWithConstraints(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(max = 330.dp),
        contentAlignment = Alignment.Center
    ) {
        val fontSp = remember(constraints, density, measurer, kmh) {
            // Two digits set the size for 0-99 so the height does not jump at 9 -> 10;
            // a three-digit speed uses a smaller grid. Without this the size would be
            // fixed by "888" and single digits would look lost on the screen.
            val referenceText = if (kmh >= 100) "888" else "88"
            val reference = measurer.measure(
                text = AnnotatedString(referenceText),
                style = TextStyle(
                    fontFamily = DsegFontFamily,
                    fontSize = 100.sp,
                    fontWeight = FontWeight.Normal
                ),
                maxLines = 1,
                softWrap = false
            )
            val byWidth = if (reference.size.width > 0) {
                constraints.maxWidth.toFloat() / reference.size.width
            } else {
                1f
            }
            val byHeight = if (constraints.maxHeight != Constraints.Infinity &&
                reference.size.height > 0
            ) {
                constraints.maxHeight.toFloat() / reference.size.height
            } else {
                byWidth
            }
            (100f * min(byWidth, byHeight) * 0.96f).coerceIn(36f, 240f)
        }
        Text(
            text = kmh.toString(),
            modifier = Modifier.fillMaxWidth(),
            color = SpeedoWhite,
            fontFamily = DsegFontFamily,
            fontSize = fontSp.sp,
            fontWeight = FontWeight.Normal,
            textAlign = TextAlign.Center,
            maxLines = 1,
            softWrap = false
        )
    }
}

@Composable
private fun RecordingBadge() {
    val transition = rememberInfiniteTransition(label = "recording")
    val dotAlpha by transition.animateFloat(
        initialValue = 0.35f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(900),
            repeatMode = RepeatMode.Reverse
        ),
        label = "dot"
    )
    val shape = RoundedCornerShape(50)
    Row(
        modifier = Modifier
            .clip(shape)
            .background(SpeedoLime.copy(alpha = 0.10f))
            .border(1.dp, SpeedoLime.copy(alpha = 0.28f), shape)
            .padding(horizontal = 12.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .size(7.dp)
                .background(SpeedoLime.copy(alpha = dotAlpha), CircleShape)
        )
        Spacer(Modifier.width(8.dp))
        Text(
            text = stringResource(R.string.recording_badge),
            fontSize = 11.sp,
            fontWeight = FontWeight.SemiBold,
            letterSpacing = 0.8.sp,
            color = SpeedoLime
        )
    }
}

@Composable
private fun LiveStats(state: RecordingState, now: Long) {
    val km = stringResource(R.string.unit_km)
    val m = stringResource(R.string.unit_m)
    val elapsed = state.startedAt?.let { (now - it).coerceAtLeast(0L) } ?: 0L
    val maxKmh = state.maxSpeedKmh
        .takeIf { it.isFinite() }
        ?.roundToInt()
        ?.coerceAtLeast(0) ?: 0
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(
            text = Formatters.duration(elapsed),
            style = TextStyle(
                fontSize = 16.sp,
                fontWeight = FontWeight.Medium,
                color = SpeedoWhite,
                fontFeatureSettings = "tnum"
            )
        )
        StatDot()
        Text(
            text = Formatters.distanceValue(state.distanceMeters, km, m),
            style = TextStyle(
                fontSize = 16.sp,
                fontWeight = FontWeight.Medium,
                color = SpeedoWhite
            )
        )
        StatDot()
        Text(
            text = stringResource(R.string.speed_max, maxKmh),
            style = TextStyle(
                fontSize = 16.sp,
                fontWeight = FontWeight.Medium,
                color = SpeedoWhite
            )
        )
    }
}

@Composable
private fun StatDot() {
    Box(
        modifier = Modifier
            .padding(horizontal = 10.dp)
            .size(3.dp)
            .background(SpeedoMuted, CircleShape)
    )
}
