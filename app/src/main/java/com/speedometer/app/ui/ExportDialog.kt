package com.speedometer.app.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import com.speedometer.app.R
import com.speedometer.app.ui.theme.SpeedoBorder
import com.speedometer.app.ui.theme.SpeedoCard
import com.speedometer.app.ui.theme.SpeedoLime
import com.speedometer.app.ui.theme.SpeedoMuted
import com.speedometer.app.ui.theme.SpeedoWhite

/**
 * Export choice: GPX can be saved through the system file picker (always available) or
 * sent to another app. Sharing alone is unreliable because a phone may have no app
 * registered for the GPX MIME type.
 */
@Composable
fun ExportDialog(
    fileName: String,
    onSave: () -> Unit,
    onShare: () -> Unit,
    onDismiss: () -> Unit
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
                text = stringResource(R.string.export_gpx),
                style = MaterialTheme.typography.titleMedium,
                color = SpeedoWhite
            )
            Spacer(Modifier.height(8.dp))
            Text(
                text = fileName,
                style = MaterialTheme.typography.bodySmall,
                color = SpeedoMuted,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Spacer(Modifier.height(18.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.End,
                verticalAlignment = androidx.compose.ui.Alignment.CenterVertically
            ) {
                TextButton(
                    onClick = onDismiss,
                    colors = ButtonDefaults.textButtonColors(contentColor = SpeedoMuted)
                ) {
                    Text(stringResource(R.string.action_cancel), fontSize = 14.sp)
                }
                Spacer(Modifier.width(2.dp))
                TextButton(
                    onClick = onShare,
                    colors = ButtonDefaults.textButtonColors(contentColor = SpeedoWhite)
                ) {
                    Text(
                        text = stringResource(R.string.export_share),
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Medium
                    )
                }
                Spacer(Modifier.width(2.dp))
                TextButton(
                    onClick = onSave,
                    colors = ButtonDefaults.textButtonColors(contentColor = SpeedoLime)
                ) {
                    Text(
                        text = stringResource(R.string.export_save),
                        fontSize = 14.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }
        }
    }
}
