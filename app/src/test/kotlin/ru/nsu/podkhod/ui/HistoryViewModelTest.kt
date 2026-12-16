package ru.nsu.podkhod.ui

import androidx.lifecycle.viewModelScope
import java.time.LocalDate
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import ru.nsu.podkhod.data.TrainingRepository
import ru.nsu.podkhod.data.WriteProblem
import ru.nsu.podkhod.data.WriteResult
import ru.nsu.podkhod.model.SetResult
import ru.nsu.podkhod.model.WorkoutSummary

@OptIn(ExperimentalCoroutinesApi::class)
class HistoryViewModelTest {
    @Test
    fun serializesSaveAndRetainsDraftAfterAWriteFailure() = runTest {
        val firstSave = CompletableDeferred<WriteResult<Long>>()
        val repository = FakeRepository { call ->
            if (call == 1) firstSave.await() else WriteResult.Saved(12)
        }
        Dispatchers.setMain(StandardTestDispatcher(testScheduler))
        val model = HistoryViewModel(repository)
        try {
            model.newWorkout()
            model.changeTitle("Тестовая тренировка")
            model.saveWorkout()
            model.saveWorkout()
            model.requestClose()
            runCurrent()

            assertEquals(1, repository.writes)
            assertTrue(model.editorState.value.saving)

            firstSave.complete(WriteResult.Failed(WriteProblem.Storage))
            runCurrent()
            assertEquals(WriteProblem.Storage, model.editorState.value.problem)
            assertEquals("Тестовая тренировка", (model.editorState.value.editor as Editor.WorkoutForm).title)
            assertNull(model.createdId.value)

            model.saveWorkout()
            runCurrent()
            assertEquals(2, repository.writes)
            assertNull(model.editorState.value.editor)
            assertEquals(12L, model.createdId.value)
            model.acknowledgeCreation(12)
            assertNull(model.createdId.value)
        } finally {
            model.viewModelScope.cancel()
            runCurrent()
            Dispatchers.resetMain()
        }
    }

    @Test
    fun distinguishesReadingErrorFromEmptyAndCanRetry() = runTest {
        Dispatchers.setMain(StandardTestDispatcher(testScheduler))
        val model = HistoryViewModel(FakeRepository { error("Unexpected write") })
        val initial = model.history.value
        val observer = backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { model.history.collect {} }
        try {
            assertEquals(Reading.Loading, initial)
            runCurrent()
            assertEquals(Reading.Error, model.history.value)
            model.retry()
            runCurrent()
            assertEquals(Reading.Loaded(emptyList<WorkoutSummary>()), model.history.value)
        } finally {
            observer.cancel()
            model.viewModelScope.cancel()
            runCurrent()
            Dispatchers.resetMain()
        }
    }

    private class FakeRepository(
        private val save: suspend (Int) -> WriteResult<Long>,
    ) : TrainingRepository {
        private var reads = 0
        var writes = 0
            private set

        override fun observeHistory() = flow {
            if (++reads == 1) error("Test read failure")
            emit(emptyList<WorkoutSummary>())
        }
        override suspend fun createWorkout(date: LocalDate?, title: String): WriteResult<Long> = save(++writes)
        override fun observeWorkout(workoutId: Long): Nothing = error("Unexpected workout read")
        override fun observeCatalog(): Nothing = error("Unexpected catalog read")
        override suspend fun updateWorkout(id: Long, date: LocalDate?, title: String): Nothing = error("Unexpected write")
        override suspend fun deleteWorkout(id: Long): Nothing = error("Unexpected write")
        override suspend fun addExercise(workoutId: Long, exerciseId: Long): Nothing = error("Unexpected write")
        override suspend fun createAndAddExercise(workoutId: Long, name: String): Nothing = error("Unexpected write")
        override suspend fun deleteWorkoutExercise(workoutId: Long, id: Long): Nothing = error("Unexpected write")
        override suspend fun addSet(workoutId: Long, exerciseId: Long, result: SetResult): Nothing = error("Unexpected write")
        override suspend fun updateSet(workoutId: Long, exerciseId: Long, id: Long, result: SetResult): Nothing =
            error("Unexpected write")
        override suspend fun deleteSet(workoutId: Long, exerciseId: Long, id: Long): Nothing = error("Unexpected write")
    }
}
