package ru.nsu.podkhod.ui

import androidx.annotation.StringRes
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import ru.nsu.podkhod.R
import ru.nsu.podkhod.model.Workout
import ru.nsu.podkhod.model.WorkoutExercise
import ru.nsu.podkhod.model.WorkoutSet
import ru.nsu.podkhod.model.WorkoutSummary
import ru.nsu.podkhod.model.formatDateLabel
import ru.nsu.podkhod.model.formatWeight

@Composable
internal fun HistoryScreen(model: HistoryViewModel, onOpenWorkout: (Long) -> Unit) {
    val history by model.history.collectAsStateWithLifecycle()
    val editorState by model.editorState.collectAsStateWithLifecycle()
    val listState = rememberLazyListState()

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = { DiaryTopBar(R.string.history) },
        bottomBar = {
            if (history is Reading.Loaded) PrimaryAction(R.string.new_workout, model::newWorkout)
        },
    ) { padding ->
        ScreenBody(padding) {
            when (val reading = history) {
                Reading.Loading -> LoadingIndicator()
                Reading.Error -> ScreenMessage(R.string.history_load_error, R.string.retry, model::retry)
                is Reading.Loaded -> {
                    if (reading.value.isEmpty()) {
                        ScreenMessage(R.string.empty_history)
                    } else {
                        val groups = remember(reading.value) { reading.value.groupBy(WorkoutSummary::date) }
                        LazyColumn(
                            modifier = Modifier.widthIn(max = 680.dp).fillMaxSize(),
                            state = listState,
                            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 16.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            groups.forEach { (date, workouts) ->
                                item(key = "date-${date.toEpochDay()}") {
                                    Text(
                                        formatDateLabel(date),
                                        modifier = Modifier.padding(start = 6.dp, top = 12.dp, bottom = 2.dp)
                                            .semantics { heading() },
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        style = MaterialTheme.typography.titleSmall,
                                    )
                                }
                                items(workouts, key = WorkoutSummary::id) { workout ->
                                    HistoryCard(
                                        workout = workout,
                                        onClick = { onOpenWorkout(workout.id) },
                                        onDelete = { model.askDelete(workout) },
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    when (val form = editorState.editor) {
        is Editor.WorkoutForm -> WorkoutFormDialog(
            form, editorState, model, R.string.new_workout, model::saveWorkout,
        )
        is Editor.Delete -> DeleteDialog(form.target, editorState, model::requestClose, model::deleteWorkout)
        else -> Unit
    }
    DiscardDialog(editorState, model)
}

@Composable
internal fun WorkoutScreen(model: WorkoutViewModel, onBack: () -> Unit) {
    val reading by model.workout.collectAsStateWithLifecycle()
    val editorState by model.editorState.collectAsStateWithLifecycle()
    val missingNotice by model.missingNotice.collectAsStateWithLifecycle()
    val workout = (reading as? Reading.Loaded)?.value
    val snackbar = remember { SnackbarHostState() }
    val missingMessage = stringResource(R.string.missing_record)

    LaunchedEffect(missingNotice) {
        if (missingNotice) {
            snackbar.showSnackbar(missingMessage)
            model.dismissMissingNotice()
        }
    }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            DiaryTopBar(R.string.history, onBack) {
                if (workout != null) {
                    IconButton(onClick = { model.editWorkout(workout) }) {
                        Icon(Icons.Default.Edit, stringResource(R.string.edit_workout))
                    }
                    IconButton(
                        onClick = { model.askDelete(DeleteTarget.Training(workout.id, workout.date, workout.title)) },
                    ) {
                        Icon(Icons.Default.Delete, stringResource(R.string.delete_workout))
                    }
                }
            }
        },
        snackbarHost = { SnackbarHost(snackbar) },
        bottomBar = {
            if (workout != null) PrimaryAction(R.string.add_exercise) { model.chooseExercise() }
        },
    ) { padding ->
        ScreenBody(padding) {
            when (reading) {
                Reading.Loading -> LoadingIndicator()
                Reading.Error -> ScreenMessage(R.string.workout_load_error, R.string.retry, model::retry)
                is Reading.Loaded -> {
                    if (workout == null) ScreenMessage(R.string.no_workout, R.string.to_history, onBack)
                    else WorkoutContent(workout, model)
                }
            }
        }
    }

    WorkoutDialogs(editorState, workout, model)
}

@Composable
private fun HistoryCard(workout: WorkoutSummary, onClick: () -> Unit, onDelete: () -> Unit) {
    val title = workout.title ?: stringResource(R.string.workout)
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(
                modifier = Modifier.weight(1f)
                    .clickable(role = Role.Button, onClick = onClick)
                    .padding(horizontal = 18.dp, vertical = 14.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Text(title, style = MaterialTheme.typography.titleMedium)
                Text(
                    stringResource(R.string.history_counts, workout.exerciseCount, workout.setCount),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            IconButton(onClick = onDelete, modifier = Modifier.padding(end = 6.dp)) {
                Icon(
                    Icons.Default.Delete,
                    stringResource(R.string.delete_history_workout, title, formatDateLabel(workout.date)),
                )
            }
        }
    }
}

@Composable
private fun WorkoutContent(workout: Workout, model: WorkoutViewModel) {
    val colors = MaterialTheme.colorScheme
    LazyColumn(
        modifier = Modifier.widthIn(max = 680.dp).fillMaxSize(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 10.dp, bottom = 14.dp),
    ) {
        item("workout-title") {
            Surface(
                modifier = Modifier.fillMaxWidth(),
                color = colors.primaryContainer,
                contentColor = colors.onPrimaryContainer,
                shape = RoundedCornerShape(24.dp),
            ) {
                Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(formatDateLabel(workout.date), style = MaterialTheme.typography.bodyMedium)
                    Text(
                        workout.title ?: stringResource(R.string.workout),
                        modifier = Modifier.semantics { heading() },
                        style = MaterialTheme.typography.headlineSmall,
                        fontWeight = FontWeight.SemiBold,
                    )
                }
            }
        }
        if (workout.exercises.isEmpty()) {
            item("empty-exercises") {
                Text(
                    stringResource(R.string.empty_workout),
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 26.dp),
                    color = colors.onSurfaceVariant,
                    style = MaterialTheme.typography.bodyLarge,
                )
            }
        }

        workout.exercises.forEach { exercise ->
            item("exercise-${exercise.id}") {
                Row(
                    Modifier.fillMaxWidth().padding(start = 6.dp, top = 22.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        exercise.name,
                        modifier = Modifier.weight(1f).semantics { heading() },
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.SemiBold,
                    )
                    IconButton(onClick = { model.askDelete(DeleteTarget.Exercise(exercise)) }) {
                        Icon(Icons.Default.Delete, stringResource(R.string.delete_exercise_description, exercise.name))
                    }
                }
            }
            if (exercise.sets.isEmpty()) {
                item("empty-sets-${exercise.id}") {
                    Text(
                        stringResource(R.string.empty_sets),
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 8.dp),
                        style = MaterialTheme.typography.bodyMedium,
                        color = colors.onSurfaceVariant,
                    )
                }
            }
            items(exercise.sets.size, key = { index -> "set-${exercise.sets[index].id}" }) { index ->
                val set = exercise.sets[index]
                SetLine(
                    exercise, set, index + 1,
                    onEdit = { model.editSet(exercise, set) },
                    onDelete = { model.askDelete(DeleteTarget.Set(exercise, set, index + 1)) },
                )
            }
            item("add-set-${exercise.id}") {
                TextButton(onClick = { model.editSet(exercise) }, modifier = Modifier.heightIn(min = 48.dp)) {
                    Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.padding(end = 6.dp))
                    Text(stringResource(R.string.add_set))
                }
            }
        }
    }
}

@Composable
private fun SetLine(
    exercise: WorkoutExercise,
    set: WorkoutSet,
    number: Int,
    onEdit: () -> Unit,
    onDelete: () -> Unit,
) {
    val weight = formatWeight(set.result.weightHundredthsKg)
    val result = stringResource(R.string.set_result, weight, set.result.reps)
    val description = stringResource(R.string.set_description, number, weight, set.result.reps)

    Surface(
        modifier = Modifier.fillMaxWidth().padding(vertical = 3.dp),
        color = MaterialTheme.colorScheme.surface,
        shape = RoundedCornerShape(14.dp),
    ) {
        Row(
            Modifier.padding(start = 12.dp, end = 2.dp).heightIn(min = 56.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Row(
                Modifier.weight(1f).clearAndSetSemantics { contentDescription = description },
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Text(
                    stringResource(R.string.set_number, number),
                    modifier = Modifier.widthIn(min = 18.dp),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    style = MaterialTheme.typography.labelLarge,
                )
                Text(result, style = MaterialTheme.typography.titleMedium)
            }
            IconButton(onClick = onEdit) {
                Icon(Icons.Default.Edit, stringResource(R.string.edit_set_description, number, exercise.name))
            }
            IconButton(onClick = onDelete) {
                Icon(Icons.Default.Delete, stringResource(R.string.delete_set_description, number, exercise.name))
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun DiaryTopBar(
    @StringRes title: Int,
    onBack: (() -> Unit)? = null,
    actions: @Composable RowScope.() -> Unit = {},
) {
    TopAppBar(
        title = {
            if (onBack == null) {
                Text(
                    stringResource(title),
                    style = MaterialTheme.typography.headlineSmall,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        },
        navigationIcon = {
            if (onBack != null) TextButton(onClick = onBack, modifier = Modifier.heightIn(min = 48.dp)) {
                Icon(
                    Icons.AutoMirrored.Filled.ArrowBack,
                    contentDescription = null,
                    modifier = Modifier.padding(end = 8.dp),
                )
                Text(stringResource(title))
            }
        },
        actions = actions,
        colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.background),
    )
}

@Composable
private fun PrimaryAction(@StringRes label: Int, onClick: () -> Unit) {
    Surface(color = MaterialTheme.colorScheme.background) {
        Box(
            Modifier.fillMaxWidth().navigationBarsPadding().padding(horizontal = 16.dp, vertical = 10.dp),
            contentAlignment = Alignment.Center,
        ) {
            Button(
                onClick = onClick,
                modifier = Modifier.widthIn(max = 648.dp).fillMaxWidth().heightIn(min = 52.dp),
                shape = RoundedCornerShape(14.dp),
            ) {
                Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.padding(end = 8.dp))
                Text(stringResource(label), textAlign = TextAlign.Center)
            }
        }
    }
}

@Composable
private fun ScreenBody(padding: PaddingValues, content: @Composable () -> Unit) {
    Box(
        modifier = Modifier.fillMaxSize().padding(padding).consumeWindowInsets(padding),
        contentAlignment = Alignment.TopCenter,
    ) {
        content()
    }
}

@Composable
private fun ScreenMessage(@StringRes message: Int, @StringRes action: Int? = null, onAction: () -> Unit = {}) {
    Box(Modifier.fillMaxSize().padding(24.dp), contentAlignment = Alignment.Center) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Text(
                stringResource(message),
                style = MaterialTheme.typography.titleLarge,
                textAlign = TextAlign.Center,
            )
            if (action != null) TextButton(onClick = onAction) { Text(stringResource(action)) }
        }
    }
}

@Composable
private fun LoadingIndicator() {
    val label = stringResource(R.string.loading)
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        CircularProgressIndicator(modifier = Modifier.semantics { contentDescription = label })
    }
}
