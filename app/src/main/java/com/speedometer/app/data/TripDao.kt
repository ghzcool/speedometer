package com.speedometer.app.data

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.Query
import androidx.room.Transaction
import kotlinx.coroutines.flow.Flow

@Dao
interface TripDao {

    @Query("SELECT * FROM trips ORDER BY startedAt DESC")
    fun observeTrips(): Flow<List<Trip>>

    @Query("SELECT * FROM trips WHERE id = :id")
    fun observeTrip(id: Long): Flow<Trip?>

    @Query("SELECT * FROM trip_points WHERE tripId = :id ORDER BY time ASC")
    fun observePoints(id: Long): Flow<List<TripPoint>>

    @Query("SELECT * FROM trips WHERE id = :id")
    suspend fun trip(id: Long): Trip?

    @Query("SELECT * FROM trip_points WHERE tripId = :id ORDER BY time ASC")
    suspend fun points(id: Long): List<TripPoint>

    @Insert
    suspend fun insertTrip(trip: Trip): Long

    @Insert
    suspend fun insertPoints(points: List<TripPoint>)

    /**
     * Inserts a trip and its route atomically. Points must carry the generated trip id;
     * the repository fills it from the insert result.
     */
    @Transaction
    suspend fun insertFull(trip: Trip, points: List<TripPoint>): Long {
        val tripId = insertTrip(trip)
        if (points.isNotEmpty()) {
            insertPoints(points.map { it.copy(tripId = tripId) })
        }
        return tripId
    }

    @Query("DELETE FROM trips WHERE id = :id")
    suspend fun deleteTrip(id: Long)

    @Query("DELETE FROM trips")
    suspend fun deleteAll()
}
