package com.speedometer.app.tracking

import com.speedometer.app.util.Geo
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** JVM tests for the pure-Kotlin trip recorder. Thresholds come from docs/ARCHITECTURE.md. */
class RecordingEngineTest {

    private val lat0 = 55.7517
    private val lon0 = 37.6178
    private val start = 1_700_000_000_000L

    /** Roughly 11.12 m of latitude. */
    private val stepLat = 0.0001

    @Test
    fun `distance and average speed follow haversine over accepted points`() {
        val engine = RecordingEngine()
        engine.startTrip(start)

        var expectedMeters = 0.0
        for (index in 0..9) {
            val lat = lat0 + index * stepLat
            val accepted = engine.onSample(
                TripSample(start + index * 2_000L, lat, lon0, speedMps = null, accuracyM = 5f)
            )
            assertTrue("sample $index must be accepted", accepted)
            if (index > 0) {
                expectedMeters += Geo.distanceMeters(lat0 + (index - 1) * stepLat, lon0, lat, lon0)
            }
        }

        val draft = engine.finishTrip(start + 18_000L)
        assertEquals(expectedMeters, draft.trip.distanceMeters, 1e-6)
        assertEquals(10, draft.trip.pointCount)
        assertEquals(10, draft.points.size)
        assertEquals(18_000L, draft.trip.durationMillis)
        assertEquals(expectedMeters / 18.0, draft.trip.avgSpeedMps, 1e-9)
        assertEquals(0L, draft.trip.id)
        assertTrue(draft.points.all { it.id == 0L && it.tripId == 0L })
        assertTrue(draft.trip.maxSpeedMps > 0.0)
        assertFalse(engine.isRecording)
    }

    @Test
    fun `teleport segment is ignored but re-anchors the position`() {
        val engine = RecordingEngine()
        engine.startTrip(start)

        engine.onSample(TripSample(start, lat0, lon0, speedMps = 5.0, accuracyM = 5f))
        engine.onSample(
            TripSample(start + 1_000L, lat0 + stepLat, lon0, speedMps = 5.0, accuracyM = 5f)
        )

        val distanceBefore = engine.currentDistanceMeters
        val speedBefore = engine.speedMps
        val pointsBefore = engine.currentPointCount
        assertTrue(distanceBefore > 0.0)

        // ~11 km in one second: a GPS teleport, not a real movement.
        val jumpLat = lat0 + 1.0
        engine.onSample(TripSample(start + 2_000L, jumpLat, lon0, speedMps = 500.0, accuracyM = 5f))

        assertEquals(distanceBefore, engine.currentDistanceMeters, 1e-9)
        assertEquals(speedBefore, engine.speedMps, 1e-9)
        assertEquals(pointsBefore, engine.currentPointCount)

        // The next fix is measured from the new place, so it is accepted normally.
        engine.onSample(
            TripSample(start + 3_000L, jumpLat + stepLat, lon0, speedMps = 5.0, accuracyM = 5f)
        )
        assertEquals(pointsBefore + 1, engine.currentPointCount)
        assertTrue(engine.currentDistanceMeters > distanceBefore)
        assertTrue(engine.currentDistanceMeters - distanceBefore < 20.0)
    }

    @Test
    fun `samples with accuracy worse than 100 m are rejected`() {
        val engine = RecordingEngine()
        engine.startTrip(start)

        assertFalse(
            engine.onSample(TripSample(start, lat0, lon0, speedMps = 10.0, accuracyM = 101f))
        )
        assertEquals(0, engine.currentPointCount)
        assertEquals(0.0, engine.currentDistanceMeters, 0.0)

        assertTrue(
            engine.onSample(TripSample(start + 1_000L, lat0, lon0, speedMps = 10.0, accuracyM = 100f))
        )
        assertEquals(1, engine.currentPointCount)
    }

    @Test
    fun `speed is derived from displacement when the fix has no speed`() {
        val engine = RecordingEngine()
        engine.startTrip(start)

        // 5 m every second -> 5 m/s.
        val step = 5.0 / 111_320.0
        for (index in 0..20) {
            engine.onSample(
                TripSample(start + index * 1_000L, lat0 + index * step, lon0, speedMps = null)
            )
        }

        assertEquals(5.0, engine.speedMps, 0.1)
        val draft = engine.finishTrip(start + 20_000L)
        assertTrue(draft.trip.maxSpeedMps in 4.5..5.5)
        assertTrue(draft.points.all { it.speedMps <= 6.0 })
        assertEquals(engine.speedMps, draft.points.last().speedMps, 1e-9)
    }

    @Test
    fun `moving time counts only segments at or above 0_8 m per second`() {
        val engine = RecordingEngine()
        engine.startTrip(start)

        // 5 s of movement: 10 m every 2 s.
        val movingStep = 10.0 / 111_320.0
        engine.onSample(TripSample(start, lat0, lon0, speedMps = 5.0))
        for (index in 1..5) {
            engine.onSample(
                TripSample(
                    start + index * 2_000L,
                    lat0 + index * movingStep,
                    lon0,
                    speedMps = 5.0
                )
            )
        }
        val movedMeters = engine.currentDistanceMeters

        // 20 s of standstill: same point, zero speed.
        for (index in 6..15) {
            engine.onSample(
                TripSample(
                    start + index * 2_000L,
                    lat0 + 5 * movingStep,
                    lon0,
                    speedMps = 0.0
                )
            )
        }

        val draft = engine.finishTrip(start + 30_000L)
        assertEquals(10_000L, draft.trip.movingMillis)
        assertEquals(movedMeters, draft.trip.distanceMeters, 1e-6)
        assertEquals(30_000L, draft.trip.durationMillis)
        assertEquals(0.0, draft.trip.maxSpeedMps - 5.0, 0.2)
    }

    @Test
    fun `stale reported speed at standstill does not become a max speed`() {
        val engine = RecordingEngine()
        engine.startTrip(start)

        // First fix is only the anchor. The second one repeats the position but still
        // reports 104 km/h, as emulators and cold GPS often do.
        engine.onSample(TripSample(start, lat0, lon0, speedMps = 28.9, accuracyM = 5f))
        engine.onSample(TripSample(start + 1_000L, lat0, lon0, speedMps = 28.9, accuracyM = 5f))

        assertEquals(0.0, engine.speedMps, 0.0)
        assertEquals(0.0, engine.currentMaxSpeedMps, 0.0)

        val draft = engine.finishTrip(start + 2_000L)
        assertEquals(0.0, draft.trip.distanceMeters, 1e-9)
        assertEquals(0L, draft.trip.movingMillis)
        assertEquals(0.0, draft.trip.maxSpeedMps, 0.0)
    }

    @Test
    fun `zero reported speed does not freeze the speedometer while moving`() {
        val engine = RecordingEngine()
        engine.startTrip(start)

        engine.onSample(TripSample(start, lat0, lon0, speedMps = 0.0, accuracyM = 5f))
        engine.onSample(
            TripSample(start + 1_000L, lat0 + 0.0001, lon0, speedMps = 0.0, accuracyM = 5f)
        )

        // ~11 m in one second: displacement is used when the provider reports zero.
        assertTrue(engine.speedMps > 10.0)
        assertTrue(engine.currentDistanceMeters > 10.0)
    }

    @Test
    fun `empty trip produces zeros`() {
        val engine = RecordingEngine()
        engine.startTrip(start)

        val draft = engine.finishTrip(start + 60_000L)

        assertEquals(0.0, draft.trip.distanceMeters, 0.0)
        assertEquals(0.0, draft.trip.avgSpeedMps, 0.0)
        assertEquals(0.0, draft.trip.maxSpeedMps, 0.0)
        assertEquals(0L, draft.trip.movingMillis)
        assertEquals(60_000L, draft.trip.durationMillis)
        assertEquals(0, draft.trip.pointCount)
        assertTrue(draft.points.isEmpty())
        assertEquals(start, draft.trip.startedAt)
    }

    @Test
    fun `speed below 1 km per hour reads as zero`() {
        val engine = RecordingEngine()
        engine.startTrip(start)

        // Creeping at ~0.18 km/h.
        val creepStep = 0.1 / 111_320.0
        engine.onSample(TripSample(start, lat0, lon0, speedMps = null))
        for (index in 1..10) {
            engine.onSample(
                TripSample(start + index * 2_000L, lat0 + index * creepStep, lon0, speedMps = null)
            )
        }

        assertEquals(0.0, engine.speedMps, 0.0)
        assertEquals(0.0, engine.currentMaxSpeedMps, 0.0)
    }

    @Test
    fun `live speed survives the end of a trip`() {
        val engine = RecordingEngine()
        engine.startTrip(start)
        val step = 5.0 / 111_320.0
        for (index in 0..10) {
            engine.onSample(
                TripSample(start + index * 1_000L, lat0 + index * step, lon0, speedMps = 5.0)
            )
        }
        engine.finishTrip(start + 10_000L)

        assertTrue(engine.speedMps > 4.0)
        assertEquals(0.0, engine.currentDistanceMeters, 0.0)
    }
}
