package ru.nsu.podkhod

import android.app.Application
import androidx.room.Room
import ru.nsu.podkhod.data.RoomTrainingRepository
import ru.nsu.podkhod.data.TrainingDatabase
import ru.nsu.podkhod.data.TrainingRepository

class PodkhodApplication : Application() {
    internal val repository: TrainingRepository by lazy {
        RoomTrainingRepository(Room.databaseBuilder(this, TrainingDatabase::class.java, "podkhod.db").build())
    }
}
