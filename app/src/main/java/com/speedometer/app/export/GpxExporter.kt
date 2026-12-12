package com.speedometer.app.export

import android.content.ClipData
import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.core.content.FileProvider
import com.speedometer.app.R
import com.speedometer.app.data.Trip
import com.speedometer.app.data.TripPoint
import com.speedometer.app.util.Formatters
import java.io.File
import java.io.OutputStreamWriter
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

/**
 * Writes a finished trip as GPX 1.1 and shares it through [FileProvider].
 *
 * Files live in `cacheDir/exports` (see `res/xml/file_paths.xml`) and are named after the trip
 * and its local start minute, so repeated exports of the same trip reuse the same file.
 * Only coordinates and time are written: importers derive speed from them.
 */
object GpxExporter {

    private const val MIME_TYPE = "application/gpx+xml"
    private const val AUTHORITY_SUFFIX = ".fileprovider"
    private const val FILE_NAME_TIME_PATTERN = "yyyyMMdd-HHmm"

    data class ExportFile(val uri: Uri, val name: String)

    fun export(context: Context, trip: Trip, points: List<TripPoint>): ExportFile {
        val directory = File(context.cacheDir, "exports").apply { mkdirs() }
        val name = "trip-${trip.id}-${fileStamp(trip.startedAt)}.gpx"
        val file = File(directory, name)

        OutputStreamWriter(file.outputStream(), Charsets.UTF_8).use { writer ->
            writer.write(buildGpx(context, trip, points))
        }

        val uri = FileProvider.getUriForFile(
            context,
            context.packageName + AUTHORITY_SUFFIX,
            file
        )
        return ExportFile(uri = uri, name = name)
    }

    /** Intent for the system share sheet; the caller wraps it in a chooser. */
    fun shareIntent(context: Context, file: ExportFile): Intent =
        Intent(Intent.ACTION_SEND).apply {
            type = MIME_TYPE
            putExtra(Intent.EXTRA_STREAM, file.uri)
            clipData = ClipData.newUri(context.contentResolver, file.name, file.uri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }

    /**
     * Copies the cached GPX to a destination picked through the Storage Access Framework
     * (`ACTION_CREATE_DOCUMENT`). This path always works, even when no app handles the
     * GPX MIME type for sharing.
     */
    fun copyTo(context: Context, file: ExportFile, target: Uri): Boolean = runCatching {
        val input = context.contentResolver.openInputStream(file.uri) ?: return@runCatching false
        input.use { source ->
            val output = context.contentResolver.openOutputStream(target) ?: return@runCatching false
            output.use { destination -> source.copyTo(destination) }
        }
        true
    }.getOrDefault(false)

    private fun buildGpx(context: Context, trip: Trip, points: List<TripPoint>): String {
        val tripName = context.getString(R.string.details_title) + " " +
            Formatters.date(trip.startedAt)
        val track = StringBuilder(points.size * 96 + 512)
        track.append("<?xml version=\"1.0\" encoding=\"UTF-8\"?>\n")
        track.append("<gpx version=\"1.1\" creator=\"Speedometer\"")
        track.append(" xmlns=\"http://www.topografix.com/GPX/1/1\"")
        track.append(" xmlns:xsi=\"http://www.w3.org/2001/XMLSchema-instance\"")
        track.append(" xsi:schemaLocation=\"http://www.topografix.com/GPX/1/1")
        track.append(" http://www.topografix.com/GPX/1/1/gpx.xsd\">\n")
        track.append("  <metadata>\n")
        track.append("    <name>").append(escape(tripName)).append("</name>\n")
        track.append("    <time>").append(Formatters.isoUtc(trip.startedAt)).append("</time>\n")
        track.append("  </metadata>\n")
        track.append("  <trk>\n")
        track.append("    <name>").append(escape(tripName)).append("</name>\n")
        track.append("    <trkseg>\n")
        for (point in points) {
            track.append("      <trkpt lat=\"")
                .append(formatCoordinate(point.lat))
                .append("\" lon=\"")
                .append(formatCoordinate(point.lon))
                .append("\">")
            track.append("<time>").append(Formatters.isoUtc(point.time)).append("</time>")
            track.append("</trkpt>\n")
        }
        track.append("    </trkseg>\n")
        track.append("  </trk>\n")
        track.append("</gpx>\n")
        return track.toString()
    }

    private fun fileStamp(epochMs: Long): String =
        DateTimeFormatter.ofPattern(FILE_NAME_TIME_PATTERN, Locale.US)
            .format(Instant.ofEpochMilli(epochMs).atZone(ZoneId.systemDefault()))

    private fun formatCoordinate(value: Double): String =
        String.format(Locale.US, "%.6f", value)

    /** Minimal XML escaping for text nodes and attribute values. */
    private fun escape(text: String): String = buildString(text.length + 16) {
        for (char in text) {
            when (char) {
                '&' -> append("&amp;")
                '<' -> append("&lt;")
                '>' -> append("&gt;")
                '"' -> append("&quot;")
                '\'' -> append("&apos;")
                else -> append(char)
            }
        }
    }
}
