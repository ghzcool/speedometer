package com.speedometer.app.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.speedometer.app.R
import com.speedometer.app.data.Trip
import com.speedometer.app.data.TripPoint
import com.speedometer.app.ui.theme.SpeedoBorder
import com.speedometer.app.ui.theme.SpeedoDanger
import com.speedometer.app.ui.theme.SpeedoMuted
import com.speedometer.app.ui.theme.SpeedoWhite
import com.speedometer.app.util.Formatters
import kotlin.math.ceil
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/**
 * Full-bleed speed chart: white line with a soft gradient fill, red runs at the
 * zero line for stops, start/end time labels and the peak speed.
 */
@Composable
fun SpeedChart(
    trip: Trip,
    points: List<TripPoint>,
    modifier: Modifier = Modifier
) {
    val stopThreshold = 1.0
    val peak = remember(points, trip) {
        val fromPoints = points.maxOfOrNull { it.speedMps } ?: 0.0
        val raw = max(fromPoints * 3.6, trip.maxSpeedMps * 3.6)
        max(ceil(raw / 10.0) * 10.0, 10.0).coerceAtMost(400.0)
    }

    Column(modifier = modifier) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = stringResource(R.string.chart_title).uppercase(),
                style = MaterialTheme.typography.labelSmall,
                color = SpeedoMuted,
                fontWeight = FontWeight.SemiBold,
                letterSpacing = 1.4.sp
            )
            Text(
                text = stringResource(
                    R.string.speed_max,
                    (trip.maxSpeedMps * 3.6).roundToInt().coerceAtLeast(0)
                ),
                style = MaterialTheme.typography.labelMedium,
                color = SpeedoMuted
            )
        }
        Spacer(Modifier.height(10.dp))

        if (points.size < 2) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(150.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = stringResource(R.string.chart_no_data),
                    style = MaterialTheme.typography.bodySmall,
                    color = SpeedoMuted
                )
            }
        } else {
            val first = points.first()
            val last = points.last()
            Canvas(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(150.dp)
            ) {
                val verticalPad = 8.dp.toPx()
                val chartHeight = size.height - verticalPad * 2f
                val zeroY = verticalPad + chartHeight
                val firstTime = first.time
                val lastTime = last.time
                val span = (lastTime - firstTime).coerceAtLeast(1L).toFloat()
                val width = size.width

                fun xOf(time: Long): Float = ((time - firstTime) / span) * width
                fun yOf(kmh: Double): Float {
                    val fraction = (kmh / peak).coerceIn(0.0, 1.0).toFloat()
                    return verticalPad + chartHeight * (1f - fraction)
                }

                drawLine(
                    color = SpeedoBorder,
                    start = Offset(0f, verticalPad + chartHeight * 0.5f),
                    end = Offset(width, verticalPad + chartHeight * 0.5f),
                    strokeWidth = 1f
                )
                drawLine(
                    color = SpeedoBorder.copy(alpha = 0.7f),
                    start = Offset(0f, zeroY),
                    end = Offset(width, zeroY),
                    strokeWidth = 1f
                )

                val line = Path()
                val fill = Path()
                points.forEachIndexed { index, point ->
                    val x = xOf(point.time)
                    val y = yOf(point.speedMps * 3.6)
                    if (index == 0) {
                        line.moveTo(x, y)
                        fill.moveTo(x, y)
                    } else {
                        line.lineTo(x, y)
                        fill.lineTo(x, y)
                    }
                }
                fill.lineTo(xOf(lastTime), zeroY)
                fill.lineTo(xOf(firstTime), zeroY)
                fill.close()

                drawPath(
                    path = fill,
                    brush = Brush.verticalGradient(
                        colors = listOf(
                            SpeedoWhite.copy(alpha = 0.16f),
                            SpeedoWhite.copy(alpha = 0.0f)
                        ),
                        startY = verticalPad,
                        endY = zeroY
                    )
                )
                drawPath(
                    path = line,
                    color = SpeedoWhite,
                    style = Stroke(
                        width = 2.dp.toPx(),
                        cap = StrokeCap.Round,
                        join = StrokeJoin.Round
                    )
                )

                var stopStart: Float? = null
                var stopEnd = 0f

                fun drawStop(from: Float, to: Float) {
                    val startX = min(from, to)
                    val endX = max(to, startX + 3f)
                    drawLine(
                        color = SpeedoDanger,
                        start = Offset(startX, zeroY),
                        end = Offset(endX, zeroY),
                        strokeWidth = 3.dp.toPx(),
                        cap = StrokeCap.Round
                    )
                }

                points.forEachIndexed { index, point ->
                    val isStop = point.speedMps * 3.6 < stopThreshold
                    val x = xOf(point.time)
                    if (isStop) {
                        if (stopStart == null) stopStart = x
                        stopEnd = x
                    } else if (stopStart != null) {
                        drawStop(stopStart ?: 0f, stopEnd)
                        stopStart = null
                    }
                    if (index == points.lastIndex && stopStart != null) {
                        drawStop(stopStart ?: 0f, stopEnd)
                        stopStart = null
                    }
                }
            }
            // The chart itself is drawn left-to-right even in RTL locales, so the time
            // labels must keep LTR order to stay aligned with the line.
            CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 20.dp)
                        .padding(top = 7.dp, bottom = 2.dp),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = Formatters.timeShort(first.time),
                        style = MaterialTheme.typography.labelSmall,
                        color = SpeedoMuted
                    )
                    Text(
                        text = Formatters.timeShort(last.time),
                        style = MaterialTheme.typography.labelSmall,
                        color = SpeedoMuted
                    )
                }
            }
        }
    }
}
