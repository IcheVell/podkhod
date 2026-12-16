package ru.nsu.podkhod.ui

import android.content.res.Configuration
import androidx.annotation.StringRes
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.DateRange
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DatePicker
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset
import ru.nsu.podkhod.R
import ru.nsu.podkhod.data.WriteProblem
import ru.nsu.podkhod.model.ExerciseOrigin
import ru.nsu.podkhod.model.InputProblem
import ru.nsu.podkhod.model.Workout
import ru.nsu.podkhod.model.formatDateInput
import ru.nsu.podkhod.model.formatDateLabel
import ru.nsu.podkhod.model.formatWeight
import ru.nsu.podkhod.model.parseDateInput
import ru.nsu.podkhod.model.russian
import ru.nsu.podkhod.model.supportedDates

@Composable
internal fun WorkoutDialogs(state: EditorState, workout: Workout?, model: WorkoutViewModel) {
    when (val form = state.editor) {
        is Editor.WorkoutForm -> WorkoutFormDialog(form, state, model, R.string.edit_workout, model::submit)
        Editor.Picker -> ExercisePickerDialog(state, workout, model)
        is Editor.NewExercise -> NewExerciseDialog(form, state, workout, model)
        is Editor.SetForm -> SetFormDialog(form, state, model)
        is Editor.Delete -> DeleteDialog(form.target, state, model::requestClose, model::submit)
        null -> Unit
    }
    DiscardDialog(state, model)
}

@Composable
internal fun WorkoutFormDialog(
    form: Editor.WorkoutForm,
    state: EditorState,
    model: EditorViewModel,
    @StringRes title: Int,
    onSave: () -> Unit,
) {
    if (form.calendarOpen) {
        CalendarDialog(
            initial = parseDateInput(form.date),
            onClose = { model.showCalendar(false) },
            onSelect = { model.changeDate(formatDateInput(it)) },
        )
        return
    }

    EditorDialog(title, state, model::requestClose, R.string.save, onSave) {
        Field(
            value = form.date,
            onValueChange = model::changeDate,
            label = R.string.date,
            hint = R.string.date_format,
            error = state.fieldProblem(InputProblem.DATE_FORMAT, InputProblem.DATE_RANGE),
            enabled = !state.saving,
            imeAction = ImeAction.Next,
            trailingIcon = {
                IconButton(enabled = !state.saving, onClick = { model.showCalendar(true) }) {
                    Icon(Icons.Default.DateRange, stringResource(R.string.open_calendar))
                }
            },
        )
        Field(
            value = form.title,
            onValueChange = model::changeTitle,
            label = R.string.workout_title,
            hint = R.string.optional,
            error = state.fieldProblem(InputProblem.NAME_LENGTH, InputProblem.NAME_LINE),
            enabled = !state.saving,
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun CalendarDialog(initial: LocalDate?, onClose: () -> Unit, onSelect: (LocalDate) -> Unit) {
    val selected = initial?.takeIf { it in supportedDates }
    val displayed = selected ?: LocalDate.now().coerceIn(supportedDates.start, supportedDates.endInclusive)

    DialogFrame(R.string.choose_date, onClose, saving = false, horizontalPadding = 12) {
        val configuration = LocalConfiguration.current
        val calendarConfiguration = remember(configuration) {
            Configuration(configuration).apply { setLocale(russian) }
        }
        val context = LocalContext.current
        val calendarContext = remember(context, calendarConfiguration) {
            context.createConfigurationContext(calendarConfiguration)
        }
        CompositionLocalProvider(
            LocalContext provides calendarContext,
            LocalConfiguration provides calendarConfiguration,
        ) {
            val state = rememberDatePickerState(
                initialSelectedDateMillis = selected?.atStartOfDay(ZoneOffset.UTC)?.toInstant()?.toEpochMilli(),
                initialDisplayedMonthMillis = displayed.withDayOfMonth(1).atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli(),
                yearRange = supportedDates.start.year..supportedDates.endInclusive.year,
            )
            BoxWithConstraints(Modifier.weight(1f, fill = false).fillMaxWidth()) {
                val calendarWidth = maxOf(maxWidth, 336.dp)
                Box(Modifier.horizontalScroll(rememberScrollState()).verticalScroll(rememberScrollState())) {
                    DatePicker(
                        state = state,
                        modifier = Modifier.width(calendarWidth),
                        title = null,
                        headline = null,
                        showModeToggle = false,
                    )
                }
            }
            DialogButtons(
                onClose = onClose,
                action = R.string.select,
                enabled = state.selectedDateMillis != null,
                onAction = {
                    state.selectedDateMillis?.let {
                        onSelect(Instant.ofEpochMilli(it).atOffset(ZoneOffset.UTC).toLocalDate())
                    }
                },
            )
        }
    }
}

@Composable
private fun ExercisePickerDialog(
    state: EditorState,
    workout: Workout?,
    model: WorkoutViewModel,
) {
    val catalog by model.catalog.collectAsStateWithLifecycle()
    val added = workout?.exercises.orEmpty().map { it.exerciseId }.toSet()
    DialogFrame(R.string.add_exercise, model::requestClose, state.saving) {
        when (val reading = catalog) {
            Reading.Loading -> {
                val label = stringResource(R.string.loading)
                Box(Modifier.fillMaxWidth().padding(16.dp), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator(modifier = Modifier.semantics { contentDescription = label })
                }
            }
            Reading.Error -> {
                Text(stringResource(R.string.catalog_load_error))
                TextButton(onClick = model::retryCatalog) { Text(stringResource(R.string.retry)) }
            }
            is Reading.Loaded -> {
                LazyColumn(Modifier.weight(1f, fill = false)) {
                    ExerciseOrigin.entries.forEach { origin ->
                        val group = reading.value.filter { it.origin == origin }
                        if (group.isNotEmpty()) item(key = origin.name) {
                            Text(
                                stringResource(
                                    if (origin == ExerciseOrigin.BUILT_IN) R.string.built_in else R.string.custom,
                                ),
                                modifier = Modifier.padding(vertical = 8.dp).semantics { heading() },
                                color = MaterialTheme.colorScheme.primary,
                                style = MaterialTheme.typography.titleSmall,
                            )
                        }
                        items(group, key = { it.id }) { exercise ->
                            val available = exercise.id !in added
                            ListItem(
                                headlineContent = { Text(exercise.name) },
                                supportingContent = if (available) null else {
                                    { Text(stringResource(R.string.already_added)) }
                                },
                                modifier = Modifier.heightIn(min = 48.dp).clickable(
                                    enabled = available && !state.saving,
                                    role = Role.Button,
                                    onClick = { model.pickExercise(exercise.id) },
                                ),
                                colors = ListItemDefaults.colors(containerColor = MaterialTheme.colorScheme.surface),
                            )
                        }
                    }
                }
            }
        }
        OperationProblem(state.problem)
        if (state.saving) SavingIndicator()
        DialogButtons(
            onClose = model::requestClose,
            action = R.string.new_exercise.takeIf { catalog is Reading.Loaded },
            enabled = !state.saving,
            onAction = model::newExercise,
            allowClose = !state.saving,
        )
    }
}

@Composable
private fun NewExerciseDialog(
    form: Editor.NewExercise,
    state: EditorState,
    workout: Workout?,
    model: WorkoutViewModel,
) {
    EditorDialog(R.string.new_exercise, state, model::requestClose, R.string.create_and_add, model::submit) {
        Field(
            value = form.name,
            onValueChange = model::changeExerciseName,
            label = R.string.exercise_name,
            error = state.fieldProblem(InputProblem.NAME_REQUIRED, InputProblem.NAME_LENGTH, InputProblem.NAME_LINE),
            enabled = !state.saving,
        )
        val duplicate = state.problem as? WriteProblem.DuplicateName
        if (duplicate != null) {
            IssueText(stringResource(R.string.duplicate_name, duplicate.existing.name))
            if (workout != null && workout.exercises.none { it.exerciseId == duplicate.existing.id }) {
                TextButton(onClick = model::useExistingExercise) { Text(stringResource(R.string.use_existing)) }
            } else if (workout != null) {
                Text(stringResource(R.string.already_added), style = MaterialTheme.typography.bodyMedium)
            }
        }
    }
}

@Composable
private fun SetFormDialog(form: Editor.SetForm, state: EditorState, model: WorkoutViewModel) {
    val title = if (form.setId == null) R.string.add_set else R.string.edit_set
    EditorDialog(title, state, model::requestClose, R.string.save, model::submit) {
        Text(form.exercise.name, style = MaterialTheme.typography.bodyMedium)
        Field(
            value = form.weight,
            onValueChange = model::changeWeight,
            label = R.string.weight,
            error = state.fieldProblem(InputProblem.WEIGHT),
            enabled = !state.saving,
            keyboard = KeyboardType.Decimal,
            imeAction = ImeAction.Next,
        )
        Field(
            value = form.reps,
            onValueChange = model::changeReps,
            label = R.string.reps,
            error = state.fieldProblem(InputProblem.REPS),
            enabled = !state.saving,
            keyboard = KeyboardType.Number,
        )
    }
}

@Composable
internal fun DeleteDialog(
    target: DeleteTarget,
    state: EditorState,
    onClose: () -> Unit,
    onDelete: () -> Unit,
) {
    val title: Int
    val message: String
    when (target) {
        is DeleteTarget.Training -> {
            title = R.string.delete_workout
            message = stringResource(
                R.string.delete_workout_message,
                target.title ?: stringResource(R.string.workout),
                formatDateLabel(target.date),
            )
        }
        is DeleteTarget.Exercise -> {
            title = R.string.delete_exercise
            message = stringResource(R.string.delete_exercise_message, target.exercise.name)
        }
        is DeleteTarget.Set -> {
            title = R.string.delete_set
            message = stringResource(
                R.string.delete_set_message, target.number,
                stringResource(R.string.set_result, formatWeight(target.set.result.weightHundredthsKg), target.set.result.reps),
            )
        }
    }
    EditorDialog(title, state, onClose, R.string.delete, onDelete, destructive = true) {
        Text(message)
    }
}

@Composable
internal fun DiscardDialog(state: EditorState, model: EditorViewModel) {
    if (!state.confirmDiscard) return
    AlertDialog(
        onDismissRequest = model::keepEditing,
        title = { Text(stringResource(R.string.confirm_discard)) },
        dismissButton = { TextButton(onClick = model::keepEditing) { Text(stringResource(R.string.keep_editing)) } },
        confirmButton = { TextButton(onClick = model::discard) { Text(stringResource(R.string.discard)) } },
    )
}

@Composable
private fun EditorDialog(
    @StringRes title: Int,
    state: EditorState,
    onClose: () -> Unit,
    @StringRes action: Int,
    onAction: () -> Unit,
    destructive: Boolean = false,
    content: @Composable ColumnScope.() -> Unit,
) {
    val focus = LocalFocusManager.current
    DialogFrame(title, onClose, state.saving) {
        Column(
            modifier = Modifier.weight(1f, fill = false).fillMaxWidth().verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            content()
            OperationProblem(state.problem, destructive)
        }
        if (state.saving) SavingIndicator()
        DialogButtons(
            onClose = onClose,
            action = action,
            enabled = !state.saving,
            allowClose = !state.saving,
            destructive = destructive,
            onAction = {
                focus.clearFocus()
                onAction()
            },
        )
    }
}

@Composable
private fun DialogFrame(
    @StringRes title: Int,
    onClose: () -> Unit,
    saving: Boolean,
    horizontalPadding: Int = 20,
    content: @Composable ColumnScope.() -> Unit,
) {
    Dialog(
        onDismissRequest = onClose,
        properties = DialogProperties(
            dismissOnBackPress = !saving,
            dismissOnClickOutside = false,
            usePlatformDefaultWidth = false,
        ),
    ) {
        Surface(
            modifier = Modifier.widthIn(max = 540.dp).fillMaxWidth().padding(12.dp),
            color = MaterialTheme.colorScheme.surface,
            shape = RoundedCornerShape(24.dp),
        ) {
            Column(
                modifier = Modifier.heightIn(max = 620.dp).padding(horizontal = horizontalPadding.dp, vertical = 16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Text(
                    stringResource(title),
                    modifier = Modifier.semantics { heading() },
                    style = MaterialTheme.typography.headlineSmall,
                )
                content()
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun DialogButtons(
    onClose: () -> Unit,
    @StringRes action: Int?,
    enabled: Boolean,
    onAction: () -> Unit,
    allowClose: Boolean = true,
    destructive: Boolean = false,
) {
    FlowRow(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End),
    ) {
        TextButton(onClick = onClose, enabled = allowClose, modifier = Modifier.heightIn(min = 48.dp)) {
            Text(stringResource(R.string.cancel))
        }
        if (action != null) {
            Button(
                onClick = onAction,
                enabled = enabled,
                modifier = Modifier.heightIn(min = 48.dp),
                colors = if (destructive) {
                    ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.error,
                        contentColor = MaterialTheme.colorScheme.onError,
                    )
                } else ButtonDefaults.buttonColors(),
            ) {
                Text(stringResource(action))
            }
        }
    }
}

@Composable
private fun Field(
    value: String,
    onValueChange: (String) -> Unit,
    @StringRes label: Int,
    error: InputProblem?,
    enabled: Boolean,
    @StringRes hint: Int? = null,
    keyboard: KeyboardType = KeyboardType.Text,
    imeAction: ImeAction = ImeAction.Done,
    trailingIcon: @Composable (() -> Unit)? = null,
) {
    val helper = error?.message() ?: hint
    OutlinedTextField(
        value = value,
        onValueChange = onValueChange,
        modifier = Modifier.fillMaxWidth().testTag("input-$label"),
        enabled = enabled,
        label = { Text(stringResource(label)) },
        supportingText = helper?.let { message -> { Text(stringResource(message)) } },
        trailingIcon = trailingIcon,
        singleLine = true,
        isError = error != null,
        keyboardOptions = KeyboardOptions(keyboardType = keyboard, imeAction = imeAction),
    )
}

@Composable
private fun SavingIndicator() {
    val label = stringResource(R.string.saving)
    LinearProgressIndicator(
        modifier = Modifier.fillMaxWidth().semantics { contentDescription = label },
    )
}

@Composable
private fun OperationProblem(problem: WriteProblem?, destructive: Boolean = false) {
    when (problem) {
        WriteProblem.Storage -> IssueText(stringResource(if (destructive) R.string.delete_error else R.string.save_error))
        WriteProblem.AlreadyAdded -> IssueText(stringResource(R.string.already_added))
        else -> Unit
    }
}

@Composable
private fun IssueText(text: String) {
    Text(
        text,
        color = MaterialTheme.colorScheme.error,
        style = MaterialTheme.typography.bodyMedium,
        modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
    )
}

private fun EditorState.fieldProblem(vararg input: InputProblem): InputProblem? =
    (problem as? WriteProblem.Invalid)?.fields?.firstOrNull { it in input }

@StringRes
private fun InputProblem.message(): Int = when (this) {
    InputProblem.DATE_FORMAT -> R.string.error_date_format
    InputProblem.DATE_RANGE -> R.string.error_date_range
    InputProblem.NAME_REQUIRED -> R.string.error_name_required
    InputProblem.NAME_LENGTH -> R.string.error_name_length
    InputProblem.NAME_LINE -> R.string.error_name_line
    InputProblem.WEIGHT -> R.string.error_weight
    InputProblem.REPS -> R.string.error_reps
}
