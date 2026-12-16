package ru.nsu.podkhod.model

import java.time.LocalDate

data class WorkoutSummary(
    val id: Long,
    val date: LocalDate,
    val title: String?,
    val exerciseCount: Int,
    val setCount: Int,
)

data class Workout(
    val id: Long,
    val date: LocalDate,
    val title: String?,
    val exercises: List<WorkoutExercise>,
)

data class WorkoutExercise(
    val id: Long,
    val exerciseId: Long,
    val name: String,
    val sets: List<WorkoutSet>,
)

data class WorkoutSet(val id: Long, val result: SetResult)

data class SetResult(val weightHundredthsKg: Int, val reps: Int)

enum class ExerciseOrigin { BUILT_IN, CUSTOM }

data class CatalogExercise(
    val id: Long,
    val name: String,
    val origin: ExerciseOrigin,
)
