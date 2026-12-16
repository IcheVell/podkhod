package ru.nsu.podkhod.ui

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import java.time.LocalDate
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import ru.nsu.podkhod.data.WriteProblem
import ru.nsu.podkhod.data.WriteResult
import ru.nsu.podkhod.model.WorkoutExercise
import ru.nsu.podkhod.model.WorkoutSet

internal sealed interface Editor {
    val hasChanges: Boolean get() = false

    data class WorkoutForm(
        val initialDate: String,
        val initialTitle: String = "",
        val date: String = initialDate,
        val title: String = initialTitle,
        val calendarOpen: Boolean = false,
    ) : Editor {
        override val hasChanges: Boolean get() = date != initialDate || title != initialTitle
    }

    data object Picker : Editor

    data class NewExercise(val name: String = "") : Editor {
        override val hasChanges: Boolean get() = name.isNotEmpty()
    }

    data class SetForm(
        val exercise: WorkoutExercise,
        val setId: Long? = null,
        val initialWeight: String = "",
        val initialReps: String = "",
        val weight: String = initialWeight,
        val reps: String = initialReps,
    ) : Editor {
        override val hasChanges: Boolean get() = weight != initialWeight || reps != initialReps
    }

    data class Delete(val target: DeleteTarget) : Editor
}

internal sealed interface DeleteTarget {
    data class Training(val id: Long, val date: LocalDate, val title: String?) : DeleteTarget
    data class Exercise(val exercise: WorkoutExercise) : DeleteTarget
    data class Set(val exercise: WorkoutExercise, val set: WorkoutSet, val number: Int) : DeleteTarget
}

internal data class EditorState(
    val editor: Editor? = null,
    val problem: WriteProblem? = null,
    val saving: Boolean = false,
    val confirmDiscard: Boolean = false,
)

internal abstract class EditorViewModel : ViewModel() {
    private val mutableEditor = MutableStateFlow(EditorState())
    val editorState = mutableEditor.asStateFlow()

    fun changeDate(value: String) = change<Editor.WorkoutForm> { copy(date = value, calendarOpen = false) }
    fun changeTitle(value: String) = change<Editor.WorkoutForm> { copy(title = value) }
    fun showCalendar(open: Boolean) = change<Editor.WorkoutForm> { copy(calendarOpen = open) }
    fun changeExerciseName(value: String) = change<Editor.NewExercise> { copy(name = value) }
    fun changeWeight(value: String) = change<Editor.SetForm> { copy(weight = value) }
    fun changeReps(value: String) = change<Editor.SetForm> { copy(reps = value) }

    fun requestClose() {
        val state = mutableEditor.value
        if (state.saving) return
        if (state.editor?.hasChanges == true) {
            mutableEditor.value = state.copy(confirmDiscard = true)
        } else {
            discard()
        }
    }

    fun keepEditing() {
        mutableEditor.update { it.copy(confirmDiscard = false) }
    }

    fun discard() {
        val state = mutableEditor.value
        if (state.saving) return
        val next = if (state.editor is Editor.NewExercise) Editor.Picker else null
        mutableEditor.value = EditorState(next)
    }

    protected fun open(editor: Editor) {
        if (!mutableEditor.value.saving) mutableEditor.value = EditorState(editor)
    }

    protected fun problem(problem: WriteProblem) {
        mutableEditor.update { it.copy(problem = problem) }
    }

    protected open fun onMissing() = Unit

    protected fun <T> commit(operation: suspend () -> WriteResult<T>, onSaved: (T) -> Unit = {}) {
        val state = mutableEditor.value
        if (state.editor == null || state.saving || state.confirmDiscard) return
        mutableEditor.value = state.copy(saving = true, problem = null)
        viewModelScope.launch {
            try {
                when (val result = operation()) {
                    is WriteResult.Saved -> {
                        mutableEditor.value = EditorState()
                        onSaved(result.value)
                    }
                    is WriteResult.Failed -> {
                        if (result.problem == WriteProblem.Missing) {
                            mutableEditor.value = EditorState()
                            onMissing()
                        } else {
                            problem(result.problem)
                        }
                    }
                }
            } finally {
                mutableEditor.update { it.copy(saving = false) }
            }
        }
    }

    private inline fun <reified T : Editor> change(transform: T.() -> T) {
        val state = mutableEditor.value
        val editor = state.editor as? T ?: return
        if (!state.saving && !state.confirmDiscard) {
            mutableEditor.value = state.copy(editor = editor.transform(), problem = null)
        }
    }
}
