package com.speedometer.app.data

import kotlinx.coroutines.flow.Flow

/** Single point of access to recorded trips. */
class TripRepository(private val dao: TripDao) {

    val trips: Flow<List<Trip>> = dao.observeTrips()

    fun observeTrip(id: Long): Flow<Trip?> = dao.observeTrip(id)

    fun observePoints(id: Long): Flow<List<TripPoint>> = dao.observePoints(id)

    /** Saves a finished trip together with its route and returns the new trip id. */
    suspend fun save(trip: Trip, points: List<TripPoint>): Long = dao.insertFull(trip, points)

    suspend fun delete(id: Long) = dao.deleteTrip(id)

    suspend fun load(id: Long): Pair<Trip, List<TripPoint>>? {
        val trip = dao.trip(id) ?: return null
        return trip to dao.points(id)
    }
}
