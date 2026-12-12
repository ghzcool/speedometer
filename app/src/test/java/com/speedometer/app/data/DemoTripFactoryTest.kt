package com.speedometer.app.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** Checks the deterministic demo trip against the envelope promised by the contract. */
class DemoTripFactoryTest {

    private val start = 1_700_000_000_000L

    @Test
    fun `demo trip stays inside the documented envelope`() {
        val generated = DemoTripFactory.generate(start)
        val trip = generated.trip
        val points = generated.points

        val durationMinutes = trip.durationMillis / 60_000.0
        assertTrue("duration=$durationMinutes min", durationMinutes in 25.0..35.1)

        val distanceKm = trip.distanceMeters / 1_000.0
        assertTrue("distance=$distanceKm km", distanceKm in 5.0..15.0)

        assertEquals(start, trip.startedAt)
        assertEquals(start + trip.durationMillis, trip.endedAt)
        assertEquals(points.size, trip.pointCount)
        assertTrue("points=${points.size}", points.size > 500)
        assertEquals(0L, trip.id)
        assertTrue(points.all { it.id == 0L && it.tripId == 0L })

        for (index in 1 until points.size) {
            val delta = points[index].time - points[index - 1].time
            assertTrue("point interval=$delta ms", delta in 2_000L..3_000L)
        }

        val maxAllowedKmh = 85.0
        assertTrue(
            "max=${trip.maxSpeedMps * 3.6} km/h",
            trip.maxSpeedMps * 3.6 <= maxAllowedKmh
        )
        assertTrue(points.all { it.speedMps >= 0.0 && it.speedMps * 3.6 <= maxAllowedKmh })

        val stops = stoppedRuns(points)
        assertTrue("stops=${stops.size}", stops.size in 2..3)
        stops.forEach { assertTrue("stop=$it ms", it >= 40_000L) }
    }

    @Test
    fun `demo trip is deterministic`() {
        val first = DemoTripFactory.generate(start)
        val second = DemoTripFactory.generate(start)

        assertEquals(first.trip, second.trip)
        assertEquals(first.points, second.points)
    }

    /** Lengths (ms) of consecutive runs where the recorded speed is essentially zero. */
    private fun stoppedRuns(points: List<TripPoint>): List<Long> {
        val runs = mutableListOf<Long>()
        var runStart: Long? = null
        var runEnd = 0L
        for (point in points) {
            if (point.speedMps < 0.3) {
                if (runStart == null) runStart = point.time
                runEnd = point.time
            } else if (runStart != null) {
                runs += runEnd - runStart!!
                runStart = null
            }
        }
        runStart?.let { runs += runEnd - it }
        return runs.filter { it >= 40_000L }
    }
}
