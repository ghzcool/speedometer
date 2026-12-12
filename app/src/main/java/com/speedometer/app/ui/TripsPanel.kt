package com.speedometer.app.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.History
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.ButtonDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import com.speedometer.app.R
import com.speedometer.app.data.Trip
import com.speedometer.app.ui.theme.SpeedoBorder
import com.speedometer.app.ui.theme.SpeedoCard
import com.speedometer.app.ui.theme.SpeedoDanger
import com.speedometer.app.ui.theme.SpeedoLime
import com.speedometer.app.ui.theme.SpeedoMuted
import com.speedometer.app.ui.theme.SpeedoSurface
import com.speedometer.app.ui.theme.SpeedoWhite
import com.speedometer.app.util.Formatters

/**
 * Right-side overlay with saved trips. Backed by the Room flow collected in the caller.
 */
@Composable
fun TripsPanel(
    trips: List<Trip>,
    demoEnabled: Boolean,
    demoBusy: Boolean,
    onClose: () -> Unit,
    onOpenTrip: (Long) -> Unit,
    onDelete: (Long) -> Unit,
    onAddDemo: () -> Unit,
    modifier: Modifier = Modifier
) {
    var pendingDelete by remember { mutableStateOf<Trip?>(null) }

    Column(
        modifier = modifier
            .fillMaxHeight()
            .background(SpeedoSurface)
            .drawBehind {
                drawLine(
                    color = SpeedoBorder,
                    start = Offset(0f, 0f),
                    end = Offset(0f, size.height),
                    strokeWidth = 1.dp.toPx()
                )
            }
            .statusBarsPadding()
            .navigationBarsPadding()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 20.dp, end = 12.dp, top = 12.dp, bottom = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = stringResource(R.string.trips_title),
                    style = MaterialTheme.typography.titleLarge,
                    color = SpeedoWhite
                )
            }
            CircleIconButton(
                icon = Icons.Outlined.Close,
                contentDescription = stringResource(R.string.trips_close),
                onClick = onClose
            )
        }

        if (trips.isEmpty()) {
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .padding(horizontal = 24.dp),
                contentAlignment = Alignment.Center
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Icon(
                        imageVector = Icons.Outlined.History,
                        contentDescription = null,
                        tint = SpeedoMuted,
                        modifier = Modifier.size(34.dp)
                    )
                    Spacer(Modifier.height(14.dp))
                    Text(
                        text = stringResource(R.string.trips_empty_title),
                        style = MaterialTheme.typography.titleMedium,
                        color = SpeedoWhite,
                        textAlign = TextAlign.Center
                    )
                    Spacer(Modifier.height(6.dp))
                    Text(
                        text = stringResource(R.string.trips_empty_hint),
                        style = MaterialTheme.typography.bodyMedium,
                        color = SpeedoMuted,
                        textAlign = TextAlign.Center
                    )
                }
            }
        } else {
            LazyColumn(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth(),
                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                items(trips, key = { it.id }) { trip ->
                    TripRow(
                        trip = trip,
                        onOpen = { onOpenTrip(trip.id) },
                        onDelete = { pendingDelete = trip }
                    )
                }
            }
        }

        if (demoEnabled) {
            val shape = RoundedCornerShape(16.dp)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp)
                    .padding(top = 8.dp, bottom = 12.dp)
                    .clip(shape)
                    .border(1.dp, SpeedoLime.copy(alpha = 0.35f), shape)
                    .clickable(enabled = !demoBusy, onClick = onAddDemo)
                    .padding(vertical = 13.dp),
                horizontalArrangement = Arrangement.Center,
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (demoBusy) {
                    CircularProgressIndicator(
                        color = SpeedoLime,
                        strokeWidth = 2.dp,
                        modifier = Modifier.size(16.dp)
                    )
                } else {
                    Icon(
                        imageVector = Icons.Outlined.Add,
                        contentDescription = null,
                        tint = SpeedoLime,
                        modifier = Modifier.size(17.dp)
                    )
                }
                Spacer(Modifier.width(8.dp))
                Text(
                    text = stringResource(R.string.demo_add),
                    style = MaterialTheme.typography.labelLarge,
                    color = SpeedoLime
                )
            }
        }
    }

    pendingDelete?.let { trip ->
        ConfirmDeleteDialog(
            onDismiss = { pendingDelete = null },
            onConfirm = {
                pendingDelete = null
                onDelete(trip.id)
            }
        )
    }
}

@Composable
private fun TripRow(
    trip: Trip,
    onOpen: () -> Unit,
    onDelete: () -> Unit
) {
    val shape = RoundedCornerShape(16.dp)
    val unitKmh = stringResource(R.string.unit_kmh)
    val km = stringResource(R.string.unit_km)
    val m = stringResource(R.string.unit_m)
    val summary = buildString {
        append(Formatters.distanceValue(trip.distanceMeters, km, m))
        append(" · ")
        append(Formatters.duration(trip.durationMillis))
        append(" · ")
        append(Formatters.kmhNumber(trip.avgSpeedMps))
        append(' ')
        append(unitKmh)
    }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(shape)
            .background(SpeedoCard)
            .border(1.dp, SpeedoBorder, shape)
            .clickable(onClick = onOpen)
            .padding(start = 14.dp, end = 4.dp, top = 12.dp, bottom = 12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = Formatters.dateTime(trip.startedAt),
                style = MaterialTheme.typography.titleSmall,
                color = SpeedoWhite,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Spacer(Modifier.height(3.dp))
            Text(
                text = summary,
                style = MaterialTheme.typography.bodySmall,
                color = SpeedoMuted,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
        Box(
            modifier = Modifier
                .size(40.dp)
                .clip(CircleShape)
                .clickable(onClick = onDelete),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = Icons.Outlined.DeleteOutline,
                contentDescription = stringResource(R.string.action_delete),
                tint = SpeedoMuted,
                modifier = Modifier.size(19.dp)
            )
        }
    }
}

@Composable
private fun ConfirmDeleteDialog(
    onDismiss: () -> Unit,
    onConfirm: () -> Unit
) {
    val shape = RoundedCornerShape(24.dp)
    Dialog(onDismissRequest = onDismiss) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(shape)
                .background(SpeedoCard)
                .border(1.dp, SpeedoBorder, shape)
                .padding(22.dp)
        ) {
            Text(
                text = stringResource(R.string.delete_title),
                style = MaterialTheme.typography.titleMedium,
                color = SpeedoWhite
            )
            Spacer(Modifier.height(8.dp))
            Text(
                text = stringResource(R.string.delete_message),
                style = MaterialTheme.typography.bodyMedium,
                color = SpeedoMuted
            )
            Spacer(Modifier.height(16.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.End,
                verticalAlignment = Alignment.CenterVertically
            ) {
                TextButton(
                    onClick = onDismiss,
                    colors = ButtonDefaults.textButtonColors(contentColor = SpeedoMuted)
                ) {
                    Text(stringResource(R.string.action_cancel), fontSize = 14.sp)
                }
                Spacer(Modifier.width(4.dp))
                TextButton(
                    onClick = onConfirm,
                    colors = ButtonDefaults.textButtonColors(contentColor = SpeedoDanger)
                ) {
                    Text(
                        text = stringResource(R.string.action_delete),
                        fontSize = 14.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = SpeedoDanger
                    )
                }
            }
        }
    }
}

