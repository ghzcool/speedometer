package com.speedometer.app.data

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey

/**
 * A single GPS sample of a trip route. Points are ordered by [time] and are deleted
 * together with their [Trip] (CASCADE).
 */
@Entity(
    tableName = "trip_points",
    foreignKeys = [
        ForeignKey(
            entity = Trip::class,
            parentColumns = ["id"],
            childColumns = ["tripId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [Index("tripId")]
)
data class TripPoint(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val tripId: Long,
    val time: Long,
    val lat: Double,
    val lon: Double,
    val speedMps: Double,
    val accuracyM: Float = 0f
)
