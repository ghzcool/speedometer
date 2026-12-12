package com.speedometer.app.data

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

/**
 * One finished measurement. Aggregate speeds are stored in m/s, distance in meters.
 * Trips are never edited: a trip is written once when the user finishes the measurement.
 */
@Entity(tableName = "trips", indices = [Index("startedAt")])
data class Trip(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val startedAt: Long,
    val endedAt: Long,
    val distanceMeters: Double,
    val movingMillis: Long,
    val durationMillis: Long,
    val avgSpeedMps: Double,
    val maxSpeedMps: Double,
    val pointCount: Int
)
