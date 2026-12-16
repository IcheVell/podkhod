package ru.nsu.podkhod.data

import android.content.Context
import androidx.room.Room
import androidx.room.withTransaction
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import java.time.LocalDate
import java.util.UUID
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import ru.nsu.podkhod.model.ExerciseOrigin
import ru.nsu.podkhod.model.SetResult

@RunWith(AndroidJUnit4::class)
class TrainingRepositoryTest {
    private val context = ApplicationProvider.getApplicationContext<Context>()
    private val day = LocalDate.of(2026, 12, 11)
    private lateinit var db: TrainingDatabase
    private lateinit var repository: RoomTrainingRepository

    @Before
    fun open() {
        db = Room.inMemoryDatabaseBuilder(context, TrainingDatabase::class.java).build()
        repository = RoomTrainingRepository(db)
    }

    @After
    fun close() {
        db.close()
    }

    @Test
    fun sortingCountsAndCascade() = runBlocking {
        val old = repository.createWorkout(day.minusDays(1), "").saved()
        val empty = repository.createWorkout(day, "").saved()
        val workout = repository.createWorkout(day, "Грудь").saved()
        val catalog = repository.observeCatalog().first()
        assertEquals(10, catalog.size)
        val bench = catalog.single { it.name == "Жим лёжа" }
        val entry = repository.addExercise(workout, bench.id).saved()
        val first = repository.addSet(workout, entry, SetResult(6000, 10)).saved()
        val second = repository.addSet(workout, entry, SetResult(6000, 10)).saved()

        val summaries = repository.observeHistory().first()
        assertEquals(listOf(workout, empty, old), summaries.map { it.id })
        assertEquals(1, summaries.first().exerciseCount)
        assertEquals(2, summaries.first().setCount)
        assertEquals(0, summaries[1].exerciseCount)
        assertNotEquals(first, second)
        assertEquals(WriteResult.Failed(WriteProblem.AlreadyAdded), repository.addExercise(workout, bench.id))
        assertEquals(WriteResult.Failed(WriteProblem.Missing), repository.deleteSet(old, entry, first))

        repository.updateSet(workout, entry, second, SetResult(6750, 8)).saved()
        val exercise = repository.observeWorkout(workout).first()!!.exercises.single()
        assertEquals(entry, exercise.id)
        assertEquals(bench.name, exercise.name)
        assertEquals(listOf(SetResult(6000, 10), SetResult(6750, 8)), exercise.sets.map { it.result })

        repository.updateWorkout(workout, day.minusDays(2), "").saved()
        assertEquals(listOf(empty, old, workout), repository.observeHistory().first().map { it.id })
        val edited = repository.observeWorkout(workout).first()!!
        assertNull(edited.title)
        assertEquals(exercise, edited.exercises.single())

        repository.deleteSet(workout, entry, first).saved()
        assertEquals(second, repository.observeWorkout(workout).first()!!.exercises.single().sets.single().id)
        repository.deleteWorkoutExercise(workout, entry).saved()
        assertEquals(0, rowCount("workout_sets"))
        val next = repository.addExercise(workout, bench.id).saved()
        repository.addSet(workout, next, SetResult(0, 12)).saved()
        repository.deleteWorkout(workout).saved()
        assertNull(repository.observeWorkout(workout).first())
        assertEquals(0, rowCount("workout_exercises"))
        assertEquals(0, rowCount("workout_sets"))
        assertEquals(10, repository.observeCatalog().first().size)
        assertEquals(listOf(empty, old), repository.observeHistory().first().map { it.id })
    }

    @Test
    fun customExerciseIsUniqueAndBothInsertsRollBackTogether() = runBlocking {
        val workout = repository.createWorkout(day, "").saved()
        val other = repository.createWorkout(day, "").saved()
        val dbConnection = db.openHelper.writableDatabase
        dbConnection.execSQL(
            "CREATE TRIGGER reject_attachment BEFORE INSERT ON workout_exercises " +
                "BEGIN SELECT RAISE(ABORT, 'test rejection'); END",
        )
        assertEquals(WriteResult.Failed(WriteProblem.Storage), repository.createAndAddExercise(workout, "Махи"))
        assertTrue(repository.observeCatalog().first().none { it.name == "Махи" })
        assertTrue(repository.observeWorkout(workout).first()!!.exercises.isEmpty())
        dbConnection.execSQL("DROP TRIGGER reject_attachment")

        repository.createAndAddExercise(workout, "Махи").saved()
        val result = repository.createAndAddExercise(other, " МАХИ\u00a0")
        assertTrue(result is WriteResult.Failed && result.problem is WriteProblem.DuplicateName)
        val saved = repository.observeCatalog().first().single { it.origin == ExerciseOrigin.CUSTOM }
        repository.addExercise(other, saved.id).saved()
        assertEquals(saved.id, repository.observeWorkout(other).first()!!.exercises.single().exerciseId)
        assertEquals(1, repository.observeCatalog().first().count { it.origin == ExerciseOrigin.CUSTOM })
    }

    @Test
    fun committedDataSurvivesReopeningAFileDatabase() = runBlocking {
        val name = "test-diary-${UUID.randomUUID()}.db"
        val firstDb = Room.databaseBuilder(context, TrainingDatabase::class.java, name).build()
        try {
            val firstRepository = RoomTrainingRepository(firstDb)
            val workout = firstRepository.createWorkout(day, "Тест").saved()
            val entry = firstRepository.createAndAddExercise(workout, "Мой жим").saved()
            firstRepository.addSet(workout, entry, SetResult(6255, 8)).saved()
            firstDb.close()
            val reopened = Room.databaseBuilder(context, TrainingDatabase::class.java, name).build()
            try {
                val secondRepository = RoomTrainingRepository(reopened)
                val details = secondRepository.observeWorkout(workout).first()!!
                assertEquals(day, details.date)
                assertEquals(SetResult(6255, 8), details.exercises.single().sets.single().result)
                assertEquals(11, secondRepository.observeCatalog().first().size)
            } finally {
                reopened.close()
            }
        } finally {
            if (firstDb.isOpen) firstDb.close()
            context.deleteDatabase(name)
        }
    }

    @Test
    fun largeHistoryIncludesOldWorkoutsAndUpdatesOnlyTheirTotals() = runBlocking {
        repository.observeCatalog().first()
        db.withTransaction {
            val sqlite = db.openHelper.writableDatabase
            sqlite.execSQL(
                """
                WITH RECURSIVE seq(n) AS (SELECT 1 UNION ALL SELECT n + 1 FROM seq WHERE n < 1000)
                INSERT INTO workouts(workout_date) SELECT 20000 + n FROM seq
                """.trimIndent(),
            )
            sqlite.execSQL(
                """
                INSERT INTO workout_exercises(workout_id, exercise_id, position)
                SELECT workouts.id, catalog.id, catalog.id
                FROM workouts CROSS JOIN (SELECT id FROM exercises ORDER BY id LIMIT 6) AS catalog
                """.trimIndent(),
            )
            sqlite.execSQL(
                """
                WITH RECURSIVE seq(n) AS (SELECT 1 UNION ALL SELECT n + 1 FROM seq WHERE n < 5)
                INSERT INTO workout_sets(workout_exercise_id, position, weight_hundredths_kg, reps)
                SELECT workout_exercises.id, seq.n, 6000, 10 FROM workout_exercises CROSS JOIN seq
                """.trimIndent(),
            )
        }
        val history = repository.observeHistory().first()
        assertEquals(1_000, history.size)
        assertEquals(6, history.last().exerciseCount)
        assertEquals(30, history.last().setCount)
        val oldest = repository.observeWorkout(history.last().id).first()!!
        repository.addSet(oldest.id, oldest.exercises.first().id, SetResult(6750, 8)).saved()
        val updated = repository.observeHistory().first()
        assertEquals(31, updated.last().setCount)
        assertEquals(history.dropLast(1), updated.dropLast(1))
    }

    private fun rowCount(table: String): Int =
        db.openHelper.readableDatabase.query("SELECT COUNT(*) FROM $table").use {
            check(it.moveToFirst())
            it.getInt(0)
        }

    private fun <T> WriteResult<T>.saved(): T = (this as? WriteResult.Saved<T>)?.value
        ?: error("Expected successful test write: $this")
}
