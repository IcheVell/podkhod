package ru.nsu.podkhod.data

import androidx.room.withTransaction
import java.text.Collator
import java.time.LocalDate
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import ru.nsu.podkhod.model.CatalogExercise
import ru.nsu.podkhod.model.Checked
import ru.nsu.podkhod.model.ExerciseOrigin
import ru.nsu.podkhod.model.InputProblem
import ru.nsu.podkhod.model.SetResult
import ru.nsu.podkhod.model.Workout
import ru.nsu.podkhod.model.WorkoutExercise
import ru.nsu.podkhod.model.WorkoutSet
import ru.nsu.podkhod.model.WorkoutSummary
import ru.nsu.podkhod.model.checkExerciseName
import ru.nsu.podkhod.model.checkSetValues
import ru.nsu.podkhod.model.checkWorkout
import ru.nsu.podkhod.model.russian

internal sealed interface WriteProblem {
    data class Invalid(val fields: Set<InputProblem>) : WriteProblem
    data class DuplicateName(val existing: CatalogExercise) : WriteProblem
    data object AlreadyAdded : WriteProblem
    data object Missing : WriteProblem
    data object Storage : WriteProblem
}

internal sealed interface WriteResult<out T> {
    data class Saved<T>(val value: T) : WriteResult<T>
    data class Failed(val problem: WriteProblem) : WriteResult<Nothing>
}

internal interface TrainingRepository {
    fun observeHistory(): Flow<List<WorkoutSummary>>
    fun observeWorkout(workoutId: Long): Flow<Workout?>
    fun observeCatalog(): Flow<List<CatalogExercise>>

    suspend fun createWorkout(date: LocalDate?, title: String): WriteResult<Long>
    suspend fun updateWorkout(id: Long, date: LocalDate?, title: String): WriteResult<Unit>
    suspend fun deleteWorkout(id: Long): WriteResult<Unit>
    suspend fun addExercise(workoutId: Long, exerciseId: Long): WriteResult<Long>
    suspend fun createAndAddExercise(workoutId: Long, name: String): WriteResult<Long>
    suspend fun deleteWorkoutExercise(workoutId: Long, id: Long): WriteResult<Unit>
    suspend fun addSet(workoutId: Long, exerciseId: Long, result: SetResult): WriteResult<Long>
    suspend fun updateSet(workoutId: Long, exerciseId: Long, id: Long, result: SetResult): WriteResult<Unit>
    suspend fun deleteSet(workoutId: Long, exerciseId: Long, id: Long): WriteResult<Unit>
}

internal class RoomTrainingRepository(private val database: TrainingDatabase) : TrainingRepository {
    private val dao = database.trainingDao()
    private val catalogLock = Mutex()
    private var catalogInitialized = false

    override fun observeHistory(): Flow<List<WorkoutSummary>> = dao.observeHistory()
        .map { rows ->
            rows.map {
                WorkoutSummary(it.id, LocalDate.ofEpochDay(it.epochDay), it.title, it.exerciseCount, it.setCount)
            }
        }
        .distinctUntilChanged()
        .flowOn(Dispatchers.Default)

    override fun observeWorkout(workoutId: Long): Flow<Workout?> = dao.observeWorkout(workoutId)
        .map { it.toWorkout() }
        .distinctUntilChanged()
        .flowOn(Dispatchers.Default)

    override fun observeCatalog(): Flow<List<CatalogExercise>> = flow {
        prepareCatalog()
        val collator = Collator.getInstance(russian)
        emitAll(
            dao.observeCatalog().map { rows ->
                rows.sortedWith { first, second ->
                    collator.compare(first.name, second.name).takeIf { it != 0 }
                        ?: first.nameKey.compareTo(second.nameKey).takeIf { it != 0 }
                        ?: first.id.compareTo(second.id)
                }.map(ExerciseRow::toCatalogExercise)
            },
        )
    }.distinctUntilChanged().flowOn(Dispatchers.Default)

    override suspend fun createWorkout(date: LocalDate?, title: String): WriteResult<Long> = write {
        val input = checkWorkout(date, title).requireValid()
        dao.insertWorkout(WorkoutRow(epochDay = input.date.toEpochDay(), title = input.title))
    }

    override suspend fun updateWorkout(id: Long, date: LocalDate?, title: String): WriteResult<Unit> = write {
        val input = checkWorkout(date, title).requireValid()
        requireChanged(dao.updateWorkout(id, input.date.toEpochDay(), input.title))
    }

    override suspend fun deleteWorkout(id: Long): WriteResult<Unit> = write {
        requireChanged(dao.deleteWorkout(id))
    }

    override suspend fun addExercise(workoutId: Long, exerciseId: Long): WriteResult<Long> = write {
        requirePresent(dao.workoutExists(workoutId) && dao.exerciseExists(exerciseId))
        appendExercise(workoutId, exerciseId)
    }

    override suspend fun createAndAddExercise(workoutId: Long, name: String): WriteResult<Long> =
        write(ensureCatalog = true) {
            val input = checkExerciseName(name).requireValid()
            requirePresent(dao.workoutExists(workoutId))
            dao.findExerciseByKey(input.key)?.let { abort(WriteProblem.DuplicateName(it.toCatalogExercise())) }

            val exerciseId = dao.insertExercise(
                ExerciseRow(name = input.displayName, nameKey = input.key, origin = ExerciseOrigin.CUSTOM.name),
            )
            appendExercise(workoutId, exerciseId)
        }

    override suspend fun deleteWorkoutExercise(workoutId: Long, id: Long): WriteResult<Unit> = write {
        requireChanged(dao.deleteWorkoutExercise(workoutId, id))
    }

    override suspend fun addSet(workoutId: Long, exerciseId: Long, result: SetResult): WriteResult<Long> = write {
        result.requireValid()
        requirePresent(dao.workoutExerciseExists(workoutId, exerciseId))
        dao.insertSet(
            SetRow(
                workoutExerciseId = exerciseId,
                position = dao.nextSetPosition(exerciseId),
                weight = result.weightHundredthsKg,
                reps = result.reps,
            ),
        )
    }

    override suspend fun updateSet(
        workoutId: Long,
        exerciseId: Long,
        id: Long,
        result: SetResult,
    ): WriteResult<Unit> = write {
        result.requireValid()
        requirePresent(dao.workoutExerciseExists(workoutId, exerciseId))
        requireChanged(dao.updateSet(exerciseId, id, result.weightHundredthsKg, result.reps))
    }

    override suspend fun deleteSet(workoutId: Long, exerciseId: Long, id: Long): WriteResult<Unit> = write {
        requirePresent(dao.workoutExerciseExists(workoutId, exerciseId))
        requireChanged(dao.deleteSet(exerciseId, id))
    }

    private suspend fun appendExercise(workoutId: Long, exerciseId: Long): Long {
        if (dao.findWorkoutExercise(workoutId, exerciseId) != null) abort(WriteProblem.AlreadyAdded)
        return dao.insertWorkoutExercise(
            WorkoutExerciseRow(
                workoutId = workoutId,
                exerciseId = exerciseId,
                position = dao.nextExercisePosition(workoutId),
            ),
        )
    }

    private suspend fun prepareCatalog() = catalogLock.withLock {
        if (!catalogInitialized) {
            database.withTransaction {
                dao.seedExercises(
                    builtInExercises.map { name ->
                        val input = checkExerciseName(name).requireValid()
                        ExerciseRow(name = input.displayName, nameKey = input.key, origin = ExerciseOrigin.BUILT_IN.name)
                    },
                )
            }
            catalogInitialized = true
        }
    }

    private suspend fun <T> write(
        ensureCatalog: Boolean = false,
        block: suspend () -> T,
    ): WriteResult<T> = try {
        if (ensureCatalog) prepareCatalog()
        WriteResult.Saved(database.withTransaction(block))
    } catch (cancelled: CancellationException) {
        throw cancelled
    } catch (abort: WriteAborted) {
        WriteResult.Failed(abort.problem)
    } catch (_: android.database.SQLException) {
        WriteResult.Failed(WriteProblem.Storage)
    } catch (_: IllegalStateException) {
        WriteResult.Failed(WriteProblem.Storage)
    }
}

private fun ExerciseRow.toCatalogExercise() =
    CatalogExercise(id, name, ExerciseOrigin.valueOf(origin))

private fun List<WorkoutDetailRow>.toWorkout(): Workout? {
    val first = firstOrNull() ?: return null
    val exercises = filter { it.workoutExerciseId != null }.groupBy { it.workoutExerciseId }
        .values.map { rows ->
            val exercise = rows.first()
            WorkoutExercise(
                id = requireNotNull(exercise.workoutExerciseId),
                exerciseId = requireNotNull(exercise.exerciseId),
                name = requireNotNull(exercise.exerciseName),
                sets = rows.mapNotNull { row ->
                    row.setId?.let { WorkoutSet(it, SetResult(requireNotNull(row.weight), requireNotNull(row.reps))) }
                },
            )
        }
    return Workout(first.workoutId, LocalDate.ofEpochDay(first.epochDay), first.title, exercises)
}

private class WriteAborted(val problem: WriteProblem) : RuntimeException()

private fun abort(problem: WriteProblem): Nothing = throw WriteAborted(problem)

private fun requireChanged(count: Int) = requirePresent(count > 0)

private fun requirePresent(present: Boolean) {
    if (!present) abort(WriteProblem.Missing)
}

private fun <T> Checked<T>.requireValid(): T = when (this) {
    is Checked.Accepted -> value
    is Checked.Invalid -> abort(WriteProblem.Invalid(problems))
}

private fun SetResult.requireValid() {
    val problems = checkSetValues(weightHundredthsKg, reps)
    if (problems.isNotEmpty()) abort(WriteProblem.Invalid(problems))
}

private val builtInExercises = listOf(
    "Жим лёжа",
    "Приседания со штангой",
    "Становая тяга",
    "Жим штанги стоя",
    "Тяга штанги в наклоне",
    "Подтягивания",
    "Отжимания на брусьях",
    "Жим ногами",
    "Тяга верхнего блока",
    "Сгибание рук со штангой",
)
