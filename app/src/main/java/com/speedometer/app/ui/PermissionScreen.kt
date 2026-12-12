package com.speedometer.app.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.GpsFixed
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.speedometer.app.R
import com.speedometer.app.ui.theme.SpeedoBlack
import com.speedometer.app.ui.theme.SpeedoBorder
import com.speedometer.app.ui.theme.SpeedoCard
import com.speedometer.app.ui.theme.SpeedoDanger
import com.speedometer.app.ui.theme.SpeedoLime
import com.speedometer.app.ui.theme.SpeedoMuted
import com.speedometer.app.ui.theme.SpeedoWhite

/**
 * Full-screen gate shown while location permission is missing. After a denial it
 * switches to a settings-first action; the rest of the app stays unreachable until
 * access exists.
 */
@Composable
fun PermissionScreen(
    denied: Boolean,
    onRequest: () -> Unit,
    onOpenSettings: () -> Unit,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .fillMaxSize()
            .background(SpeedoBlack)
            .statusBarsPadding()
            .navigationBarsPadding()
            .padding(horizontal = 28.dp)
    ) {
        Spacer(Modifier.weight(1f))
        Box(
            modifier = Modifier
                .size(58.dp)
                .clip(CircleShape)
                .background(SpeedoLime.copy(alpha = 0.12f)),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = Icons.Outlined.GpsFixed,
                contentDescription = null,
                tint = SpeedoLime,
                modifier = Modifier.size(28.dp)
            )
        }
        Spacer(Modifier.height(26.dp))
        Text(
            text = stringResource(R.string.permission_title),
            style = MaterialTheme.typography.headlineMedium,
            color = SpeedoWhite
        )
        Spacer(Modifier.height(14.dp))
        Text(
            text = stringResource(R.string.permission_message),
            style = MaterialTheme.typography.bodyLarge,
            color = SpeedoMuted
        )
        if (denied) {
            Spacer(Modifier.height(14.dp))
            Text(
                text = stringResource(R.string.permission_denied_message),
                style = MaterialTheme.typography.bodyMedium,
                color = SpeedoDanger
            )
        }
        Spacer(Modifier.weight(1f))
        PrimaryButton(
            text = stringResource(
                if (denied) R.string.permission_settings else R.string.permission_grant
            ),
            background = SpeedoLime,
            contentColor = SpeedoBlack,
            onClick = if (denied) onOpenSettings else onRequest
        )
        if (denied) {
            Spacer(Modifier.height(2.dp))
            TextButton(
                onClick = onRequest,
                modifier = Modifier.fillMaxWidth(),
                colors = ButtonDefaults.textButtonColors(contentColor = SpeedoMuted)
            ) {
                Text(
                    text = stringResource(R.string.permission_grant),
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Medium
                )
            }
        }
        Spacer(Modifier.height(20.dp))
    }
}

/** Slim inline hint shown above the speedometer when location services are off. */
@Composable
fun LocationOffBanner(
    onOpenSettings: () -> Unit,
    modifier: Modifier = Modifier
) {
    val shape = RoundedCornerShape(16.dp)
    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 20.dp)
            .padding(top = 10.dp)
            .clip(shape)
            .background(SpeedoCard)
            .border(1.dp, SpeedoBorder, shape)
            .clickable(onClick = onOpenSettings)
            .padding(horizontal = 14.dp, vertical = 11.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .size(7.dp)
                .background(SpeedoDanger, CircleShape)
        )
        Spacer(Modifier.width(10.dp))
        Text(
            text = stringResource(R.string.location_off_message),
            style = MaterialTheme.typography.bodySmall,
            color = SpeedoMuted,
            modifier = Modifier.weight(1f)
        )
        Spacer(Modifier.width(10.dp))
        Text(
            text = stringResource(R.string.action_settings),
            style = MaterialTheme.typography.labelMedium,
            color = SpeedoLime,
            fontWeight = FontWeight.SemiBold
        )
    }
}
