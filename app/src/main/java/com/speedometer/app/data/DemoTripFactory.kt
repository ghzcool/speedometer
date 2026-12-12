package com.speedometer.app.data

import com.speedometer.app.tracking.RecordingEngine
import com.speedometer.app.tracking.TripSample
import java.util.Random
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin

/**
 * Deterministic synthetic trip for the demo flavor.
 *
 * The route starts in central Moscow and is driven by a simple speed profile (cruise phases,
 * acceleration/braking limits, 2-3 standstills) that is integrated into coordinates. Samples
 * are pushed through [RecordingEngine], so a demo trip is aggregated exactly like a real one
 * and is stored in Room as an ordinary trip.
 */
object DemoTripFactory {

    private const val SEED = 7L
    private const val START_LAT = 55.7517
    private const val START_LON = 37.6178
    private const val METERS_PER_DEGREE = 111_320.0

    private const val MIN_MINUTES = 25
    private const val MAX_MINUTES = 35
    private const val STOP_MIN_MS = 60_000L
    private const val STOP_MAX_MS = 120_000L
    private const val ACCELERATION_MPS2 = 2.5
    private const val BRAKING_MPS2 = 3.5
    private const val SAMPLE_ACCURACY_M = 5f
    private const val TURN_PER_STEP_RAD = 0.05
    private const val BACKDATE_MS = 45 * 60_000L

    /** A generated trip without database ids: points carry `tripId = 0`. */
    data class GeneratedTrip(val trip: Trip, val points: List<TripPoint>)

    /** Generates a trip and stores it through [repository]; returns the new trip id. */
    suspend fun insert(repository: TripRepository): Long {
        val generated = generate(System.currentTimeMillis() - BACKDATE_MS)
        return repository.save(generated.trip, generated.points)
    }

    /**
     * Builds the same trip for the same [startedAt]. Exposed for tests: the generator must stay
     * inside the documented 25-35 min / 5-15 km / 2-3 stops envelope.
     */
    fun generate(startedAt: Long): GeneratedTrip {
        val random = Random(SEED)
        val durationMs = (MIN_MINUTES + random.nextInt(MAX_MINUTES - MIN_MINUTES + 1)) * 60_000L
        val stops = planStops(random, durationMs)

        val engine = RecordingEngine()
        engine.startTrip(startedAt)

        var elapsedMs = 0L
        var lat = START_LAT
        var lon = START_LON
        var headingRad = Math.toRadians(65.0)
        var speedMps = 0.0
        var targetSpeedMps = 7.0
        var nextTargetChangeMs = 0L

        while (elapsedMs < durationMs) {
            val stepMs = 2_000L + random.nextInt(1_001) // a fix every 2-3 s
            val inStop = stops.any { elapsedMs >= it.startMs && elapsedMs < it.startMs + it.durationMs }

            if (inStop) {
                targetSpeedMps = 0.0
                nextTargetChangeMs = elapsedMs
            } else if (elapsedMs >= nextTargetChangeMs) {
                targetSpeedMps = pickTargetSpeed(random)
                nextTargetChangeMs = elapsedMs + 15_000L + random.nextInt(45_001)
            }

            speedMps = approach(speedMps, targetSpeedMps, stepMs)
            if (speedMps < 0.2) speedMps = 0.0

            val stepMeters = speedMps * stepMs / 1_000.0
            headingRad += (random.nextDouble() - 0.5) * TURN_PER_STEP_RAD
            lat += stepMeters * cos(headingRad) / METERS_PER_DEGREE
            lon += stepMeters * sin(headingRad) /
                (METERS_PER_DEGREE * cos(Math.toRadians(lat)))

            elapsedMs += stepMs
            engine.onSample(
                TripSample(
                    timeMs = startedAt + elapsedMs,
                    lat = lat,
                    lon = lon,
                    speedMps = speedMps,
                    accuracyM = SAMPLE_ACCURACY_M
                )
            )
        }

        val draft = engine.finishTrip(startedAt + elapsedMs)
        return GeneratedTrip(draft.trip, draft.points)
    }

    private data class Stop(val startMs: Long, val durationMs: Long)

    private fun planStops(random: Random, durationMs: Long): List<Stop> {
        val count = 2 + random.nextInt(2) // 2-3 standstills
        val earliestMs = 4 * 60_000L
        val latestMs = durationMs - 3 * 60_000L
        val chosen = mutableListOf<Long>()
        var guard = 0
        while (chosen.size < count && guard++ < 200) {
            val candidate = earliestMs +
                (random.nextDouble() * (latestMs - earliestMs)).toLong()
            if (chosen.all { abs(it - candidate) >= 4 * 60_000L }) chosen += candidate
        }
        return chosen.sorted().map { startMs ->
            Stop(startMs, STOP_MIN_MS + random.nextInt(((STOP_MAX_MS - STOP_MIN_MS) / 1_000L).toInt() + 1) * 1_000L)
        }
    }

    private fun pickTargetSpeed(random: Random): Double =
        if (random.nextInt(5) == 0) {
            // Occasional fast stretch: up to ~83 km/h.
            15.0 + random.nextDouble() * 8.0
        } else {
            // City cruising: 18-43 km/h.
            5.0 + random.nextDouble() * 7.0
        }

    private fun approach(current: Double, target: Double, stepMs: Long): Double {
        val delta = target - current
        val maxChange = (if (delta > 0) ACCELERATION_MPS2 else BRAKING_MPS2) * stepMs / 1_000.0
        return when {
            abs(delta) <= maxChange -> target
            delta > 0 -> current + maxChange
            else -> current - maxChange
        }
    }
}
