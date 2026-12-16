package ru.nsu.podkhod.ui

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.viewModelScope
import java.time.Clock
import java.time.LocalDate
import java.time.ZoneId
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import ru.nsu.podkhod.data.TrainingRepository
import ru.nsu.podkhod.data.WriteProblem
import ru.nsu.podkhod.model.Checked
import ru.nsu.podkhod.model.Workout
import ru.nsu.podkhod.model.WorkoutExercise
import ru.nsu.podkhod.model.WorkoutSet
import ru.nsu.podkhod.model.WorkoutSummary
import ru.nsu.podkhod.model.checkSetInput
import ru.nsu.podkhod.model.formatDateInput
import ru.nsu.podkhod.model.formatWeight
import ru.nsu.podkhod.model.parseDateInput
import ru.nsu.podkhod.model.supportedDates

internal const val workoutArgument = "id"

internal sealed interface Reading<out T> {
    data object Loading : Reading<Nothing>
    data class Loaded<T>(val value: T) : Reading<T>
    data object Error : Reading<Nothing>
}

internal class HistoryViewModel(
    private val repository: TrainingRepository,
    private val clock: Clock = Clock.systemUTC(),
) : EditorViewModel() {
    private val refresh = MutableStateFlow(0)
    val history = refresh.observe(viewModelScope, repository::observeHistory)

    private val mutableCreatedId = MutableStateFlow<Long?>(null)
    val createdId = mutableCreatedId.asStateFlow()

    fun retry() = refresh.update { it + 1 }

    fun newWorkout() {
        if (mutableCreatedId.value != null) return
        val today = LocalDate.now(clock.withZone(ZoneId.systemDefault()))
        open(Editor.WorkoutForm(today.takeIf { it in supportedDates }?.let(::formatDateInput).orEmpty()))
    }

    fun saveWorkout() {
        val form = editorState.value.editor as? Editor.WorkoutForm ?: return
        commit({ repository.createWorkout(parseDateInput(form.date), form.title) }) {
            mutableCreatedId.value = it
        }
    }

    fun acknowledgeCreation(id: Long) {
        mutableCreatedId.compareAndSet(id, null)
    }

    fun askDelete(workout: WorkoutSummary) {
        open(Editor.Delete(DeleteTarget.Training(workout.id, workout.date, workout.title)))
    }

    fun deleteWorkout() {
        val target = (editorState.value.editor as? Editor.Delete)?.target as? DeleteTarget.Training ?: return
        commit({ repository.deleteWorkout(target.id) })
    }

    override fun onMissing() = retry()
}

internal class WorkoutViewModel(
    private val repository: TrainingRepository,
    savedState: SavedStateHandle,
) : EditorViewModel() {
    private val id = savedState.get<Long>(workoutArgument) ?: 0L
    private val refresh = MutableStateFlow(0)
    private val refreshCatalog = MutableStateFlow(0)

    val workout = refresh.observe(viewModelScope) {
        if (id > 0) repository.observeWorkout(id) else flowOf(null)
    }
    val catalog = refreshCatalog.observe(viewModelScope, repository::observeCatalog)

    private val mutableDeleted = MutableStateFlow(false)
    val deleted = mutableDeleted.asStateFlow()
    private val mutableMissingNotice = MutableStateFlow(false)
    val missingNotice = mutableMissingNotice.asStateFlow()

    fun retry() = refresh.update { it + 1 }
    fun retryCatalog() = refreshCatalog.update { it + 1 }

    fun editWorkout(workout: Workout) =
        open(Editor.WorkoutForm(formatDateInput(workout.date), workout.title.orEmpty()))

    fun chooseExercise() = open(Editor.Picker)

    fun newExercise() {
        if (editorState.value.editor == Editor.Picker) open(Editor.NewExercise())
    }

    fun pickExercise(catalogId: Long) {
        if (editorState.value.editor != Editor.Picker) return
        commit({ repository.addExercise(id, catalogId) })
    }

    fun useExistingExercise() {
        val state = editorState.value
        val duplicate = state.problem as? WriteProblem.DuplicateName ?: return
        if (state.editor is Editor.NewExercise) commit({ repository.addExercise(id, duplicate.existing.id) })
    }

    fun editSet(exercise: WorkoutExercise, set: WorkoutSet? = null) {
        open(
            Editor.SetForm(
                exercise = exercise,
                setId = set?.id,
                initialWeight = set?.result?.weightHundredthsKg?.let(::formatWeight).orEmpty(),
                initialReps = set?.result?.reps?.toString().orEmpty(),
            ),
        )
    }

    fun askDelete(target: DeleteTarget) = open(Editor.Delete(target))

    fun submit() {
        val state = editorState.value
        if (state.saving || state.confirmDiscard) return
        when (val form = state.editor) {
            is Editor.WorkoutForm -> commit({ repository.updateWorkout(id, parseDateInput(form.date), form.title) })
            is Editor.NewExercise -> commit({ repository.createAndAddExercise(id, form.name) })
            is Editor.SetForm -> saveSet(form)
            is Editor.Delete -> delete(form.target)
            Editor.Picker, null -> Unit
        }
    }

    fun acknowledgeDeletion() {
        mutableDeleted.value = false
    }

    fun dismissMissingNotice() {
        mutableMissingNotice.value = false
    }

    override fun onMissing() {
        retry()
        mutableMissingNotice.value = true
    }

    private fun saveSet(form: Editor.SetForm) {
        when (val result = checkSetInput(form.weight, form.reps)) {
            is Checked.Accepted -> commit({
                if (form.setId == null) repository.addSet(id, form.exercise.id, result.value)
                else repository.updateSet(id, form.exercise.id, form.setId, result.value)
            })
            is Checked.Invalid -> problem(WriteProblem.Invalid(result.problems))
        }
    }

    private fun delete(target: DeleteTarget) {
        when (target) {
            is DeleteTarget.Training -> commit({ repository.deleteWorkout(target.id) }) { mutableDeleted.value = true }
            is DeleteTarget.Exercise -> commit({ repository.deleteWorkoutExercise(id, target.exercise.id) })
            is DeleteTarget.Set -> commit({ repository.deleteSet(id, target.exercise.id, target.set.id) })
        }
    }
}

@OptIn(ExperimentalCoroutinesApi::class)
private fun <T> StateFlow<Int>.observe(
    scope: CoroutineScope,
    source: () -> Flow<T>,
): StateFlow<Reading<T>> = flatMapLatest {
    flow<Reading<T>> {
        emit(Reading.Loading)
        source().collect { emit(Reading.Loaded(it)) }
    }.catch { emit(Reading.Error) }
}.stateIn(scope, SharingStarted.WhileSubscribed(5_000), Reading.Loading)
