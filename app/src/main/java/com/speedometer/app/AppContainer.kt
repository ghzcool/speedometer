package com.speedometer.app

import android.content.Context
import com.speedometer.app.data.AppDatabase
import com.speedometer.app.data.TripRepository
import com.speedometer.app.tracking.RecordingStateHolder
import com.speedometer.app.tracking.SpeedoService

/**
 * Process-wide singletons. The app is small, so service and UI share the same
 * repository and state holder instead of using dependency injection.
 */
class AppContainer private constructor(private val appContext: Context) {

    val database: AppDatabase = AppDatabase.build(appContext)
    val repository: TripRepository = TripRepository(database.tripDao())
    val recording: RecordingStateHolder = RecordingStateHolder()

    val trips = repository.trips

    fun startLive() = SpeedoService.start(appContext)

    fun stopLiveIfIdle() = SpeedoService.stopIfNotRecording(appContext)

    fun startTrip() = SpeedoService.startTrip(appContext)

    fun stopTrip() = SpeedoService.stopTrip(appContext)

    fun consumeSavedTrip() = recording.consumeSavedTrip()

    companion object {
        @Volatile
        private var instance: AppContainer? = null

        fun get(context: Context): AppContainer =
            instance ?: synchronized(this) {
                instance ?: AppContainer(context.applicationContext).also { instance = it }
            }
    }
}
