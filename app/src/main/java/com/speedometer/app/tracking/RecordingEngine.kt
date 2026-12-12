package com.speedometer.app.tracking

import com.speedometer.app.data.Trip
import com.speedometer.app.data.TripPoint
import com.speedometer.app.util.Geo

/**
 * One raw GPS reading as delivered by [LocationSource].
 *
 * [speedMps] is `null` when the fix does not carry a speed (then the engine derives it from
 * displacement); [accuracyM] is the horizontal accuracy in meters, `0` when unknown.
 */
data class TripSample(
    val timeMs: Long,
    val lat: Double,
    val lon: Double,
    val speedMps: Double? = null,
    val accuracyM: Float = 0f
)

/** A finished trip that has not been written to Room yet: the trip and its points have id 0. */
data class TripDraft(
    val trip: Trip,
    val points: List<TripPoint>
)

/**
 * Pure-Kotlin trip recorder: turns a stream of [TripSample]s into a [Trip] plus route points.
 *
 * The engine is deliberately free of Android classes so it can be covered by JVM tests.
 * It is meant to be used from a single thread (the service main thread).
 *
 * Filtering rules:
 * - samples with horizontal accuracy worse than [maxAccuracyM] are ignored completely;
 * - segments faster than [maxSegmentSpeedMps] are treated as GPS teleports: the position is
 *   re-anchored so the next sample is measured from the new place, but neither distance nor
 *   speed are affected;
 * - speed is the reported GPS speed when present, otherwise displacement / time, smoothed with
 *   an exponential moving average;
 * - smoothed speeds below 1 km/h are shown as zero (standstill dead zone);
 * - movement time counts a segment as moving when it covers at least [movingSpeedMps].
 */
class RecordingEngine(
    private val maxAccuracyM: Double = 100.0,
    private val maxSegmentSpeedMps: Double = 75.0,
    private val movingSpeedMps: Double = 0.8,
    private val smoothingAlpha: Double = 0.35
) {

    private var startedAtMs: Long? = null
    private var recordingNow = false

    private var distanceMeters = 0.0
    private var movingMillis = 0L
    private var maxSpeedMps = 0.0

    private var smoothedSpeedMps = 0.0
    private var hasSpeed = false

    private var reference: TripSample? = null
    private val points = ArrayList<TripPoint>()

    /** True between [startTrip] and [finishTrip]. */
    val isRecording: Boolean get() = recordingNow

    /** Smoothed live speed after the dead zone, in m/s. Also valid while no trip is recorded. */
    val speedMps: Double
        get() = if (hasSpeed && smoothedSpeedMps >= DEAD_ZONE_MPS) smoothedSpeedMps else 0.0

    /** Highest smoothed speed seen during the current trip, in m/s. */
    val currentMaxSpeedMps: Double get() = maxSpeedMps

    /** Distance accumulated during the current trip, in meters. */
    val currentDistanceMeters: Double get() = distanceMeters

    /** Number of route points already collected for the current trip. */
    val currentPointCount: Int get() = points.size

    /** Resets the trip accumulators. Live speed keeps its previous value until the next fix. */
    fun startTrip(startedAtMs: Long) {
        this.startedAtMs = startedAtMs
        recordingNow = true
        distanceMeters = 0.0
        movingMillis = 0L
        maxSpeedMps = 0.0
        points.clear()
    }

    /**
     * Consumes one sample.
     *
     * @return true when the sample is a usable fix. A teleport fix is usable but never reaches
     *         the route; samples rejected by accuracy or timestamp return false.
     */
    fun onSample(sample: TripSample): Boolean {
        if (!sample.lat.isFinite() || !sample.lon.isFinite() || sample.timeMs < 0L) {
            return false
        }
        if (sample.accuracyM > maxAccuracyM) return false

        val anchor = reference
        if (anchor == null) {
            // First usable fix: it defines the origin and is stored as the first route point.
            reference = sample
            if (recordingNow) appendPoint(sample)
            return true
        }

        val deltaMs = sample.timeMs - anchor.timeMs
        if (deltaMs <= 0L) return false

        val segmentMeters = Geo.distanceMeters(anchor.lat, anchor.lon, sample.lat, sample.lon)
        val segmentMps = segmentMeters / (deltaMs / 1000.0)

        if (segmentMps > maxSegmentSpeedMps) {
            // Teleport: move the anchor without polluting distance, speed or moving time.
            reference = sample
            return true
        }

        val reported = sample.speedMps?.takeIf { it.isFinite() && it >= 0.0 }
        // GPS speed can be stale at standstill (especially emulators and cold starts):
        // a large reported speed with no displacement is not real motion. Conversely, a
        // provider that reports 0 while the position clearly moves must not freeze the
        // speedometer. Displacement wins in both edge cases.
        val instantMps = when {
            reported == null -> segmentMps
            reported <= 0.3 && segmentMps > 0.5 -> segmentMps
            segmentMeters < 3.0 && reported * (deltaMs / 1000.0) > 10.0 -> 0.0
            else -> reported
        }.coerceAtMost(maxSegmentSpeedMps)
        smoothedSpeedMps = if (hasSpeed) {
            smoothedSpeedMps + smoothingAlpha * (instantMps - smoothedSpeedMps)
        } else {
            instantMps
        }
        hasSpeed = true

        if (recordingNow) {
            distanceMeters += segmentMeters
            // The consistency-corrected instant speed decides whether the segment was motion.
            if (instantMps >= movingSpeedMps) movingMillis += deltaMs
            // The peak is the best instant reading, not the smoothed display value:
            // smoothing intentionally lags and would understate a short top speed.
            // Sub-dead-zone noise is not a speed.
            if (instantMps >= DEAD_ZONE_MPS && instantMps > maxSpeedMps) {
                maxSpeedMps = instantMps
            }
            appendPoint(sample)
        }

        reference = sample
        return true
    }

    /**
     * Ends the current trip and returns the draft to store.
     *
     * The engine keeps the live position/speed reference, so a trip started right after this
     * call continues smoothly from the last fix instead of "teleporting" in its first segment.
     * When the trip collected no points, a zero trip is returned and the caller can skip saving.
     */
    fun finishTrip(endedAtMs: Long): TripDraft {
        val start = startedAtMs ?: endedAtMs
        val end = endedAtMs.coerceAtLeast(start)
        val duration = end - start
        val distance = distanceMeters
        val draftPoints = points.toList()

        val trip = Trip(
            id = 0L,
            startedAt = start,
            endedAt = end,
            distanceMeters = distance,
            movingMillis = movingMillis.coerceIn(0L, duration),
            durationMillis = duration,
            avgSpeedMps = if (duration > 0L) distance / (duration / 1000.0) else 0.0,
            maxSpeedMps = maxSpeedMps,
            pointCount = draftPoints.size
        )

        recordingNow = false
        startedAtMs = null
        distanceMeters = 0.0
        movingMillis = 0L
        maxSpeedMps = 0.0
        points.clear()

        return TripDraft(trip, draftPoints)
    }

    /** Forgets the position anchor, e.g. when the service stops listening. */
    fun resetLive() {
        reference = null
        hasSpeed = false
        smoothedSpeedMps = 0.0
    }

    private fun appendPoint(sample: TripSample) {
        points += TripPoint(
            id = 0L,
            tripId = 0L,
            time = sample.timeMs,
            lat = sample.lat,
            lon = sample.lon,
            speedMps = speedMps,
            accuracyM = sample.accuracyM
        )
    }

    private companion object {
        /** 1 km/h expressed in m/s: below this the speedometer shows 0. */
        const val DEAD_ZONE_MPS = 1.0 / 3.6
    }
}
