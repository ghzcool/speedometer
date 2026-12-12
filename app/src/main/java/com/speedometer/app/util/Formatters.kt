package com.speedometer.app.util

import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.math.roundToInt

/**
 * Locale-aware number formatting. Returns numbers only: units come from string resources,
 * so Russian gets decimal commas and short month names automatically.
 */
object Formatters {

    /** Displayed speed is a whole number; the UI never shows decimals of km/h. */
    fun speedKmh(mps: Double): Int =
        if (mps.isFinite() && mps > 0.0) (mps * 3.6).roundToInt() else 0

    fun kmhNumber(mps: Double): String =
        String.format(Locale.getDefault(), "%.1f", mps.coerceAtLeast(0.0) * 3.6)

    fun kmNumber(meters: Double): String =
        String.format(Locale.getDefault(), "%.1f", (meters / 1000.0).coerceAtLeast(0.0))

    /** Distance with an adaptive unit: meters below 1 km, one decimal of km above. */
    fun distanceValue(meters: Double, kmUnit: String, mUnit: String): String {
        val safe = meters.coerceAtLeast(0.0)
        return if (safe < 1000.0) {
            "${safe.roundToInt()} $mUnit"
        } else {
            String.format(Locale.getDefault(), "%.1f %s", safe / 1000.0, kmUnit)
        }
    }

    /** h:mm:ss for trips over an hour, mm:ss otherwise. */
    fun duration(ms: Long): String {
        val total = (ms.coerceAtLeast(0L)) / 1000L
        val hours = total / 3600L
        val minutes = (total % 3600L) / 60L
        val seconds = total % 60L
        return if (hours > 0) {
            String.format(Locale.ROOT, "%d:%02d:%02d", hours, minutes, seconds)
        } else {
            String.format(Locale.ROOT, "%02d:%02d", minutes, seconds)
        }
    }

    fun dateTime(epochMs: Long): String =
        DateTimeFormatter.ofPattern(bestPattern("MMMdHm"), Locale.getDefault())
            .format(Instant.ofEpochMilli(epochMs).atZone(ZoneId.systemDefault()))

    fun date(epochMs: Long): String =
        DateTimeFormatter.ofPattern(bestPattern("yMMMMd"), Locale.getDefault())
            .format(Instant.ofEpochMilli(epochMs).atZone(ZoneId.systemDefault()))

    /** Short "HH:mm" (or the locale's 12-hour equivalent) for chart axis labels. */
    fun timeShort(epochMs: Long): String =
        DateTimeFormatter.ofPattern(bestPattern("Hm"), Locale.getDefault())
            .format(Instant.ofEpochMilli(epochMs).atZone(ZoneId.systemDefault()))

    /**
     * Day/month/time order and 12/24-hour clock differ per locale. ICU knows the right
     * arrangement, so a fixed "d MMM, HH:mm" is not used.
     */
    private fun bestPattern(skeleton: String): String =
        android.text.format.DateFormat.getBestDateTimePattern(Locale.getDefault(), skeleton)

    /** ISO-8601 UTC timestamp used by GPX. */
    fun isoUtc(epochMs: Long): String = DateTimeFormatter.ISO_INSTANT.format(Instant.ofEpochMilli(epochMs))
}
