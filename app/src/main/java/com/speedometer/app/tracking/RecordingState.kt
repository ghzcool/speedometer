package com.speedometer.app.tracking

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

/**
 * Live state shared between the location service and the UI.
 * [speedKmh] is updated even when no trip is being recorded, so the speedometer works
 * without starting a measurement.
 */
data class RecordingState(
    val recording: Boolean = false,
    val speedKmh: Double = 0.0,
    val maxSpeedKmh: Double = 0.0,
    val distanceMeters: Double = 0.0,
    val startedAt: Long? = null,
    val gpsFix: Boolean = false,
    val accuracyMeters: Float? = null,
    val error: String? = null,
    val lastSavedTripId: Long? = null
)

class RecordingStateHolder {

    private val _state = MutableStateFlow(RecordingState())
    val state: StateFlow<RecordingState> = _state.asStateFlow()

    fun update(transform: (RecordingState) -> RecordingState) {
        _state.update(transform)
    }

    /** Called by the UI after it has navigated to the freshly saved trip. */
    fun consumeSavedTrip() {
        _state.update { it.copy(lastSavedTripId = null) }
    }

    fun clearError() {
        _state.update { it.copy(error = null) }
    }
}
