package ru.nsu.podkhod.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.createSavedStateHandle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import ru.nsu.podkhod.data.TrainingRepository

private const val historyRoute = "history"
private const val workoutRoute = "workout"

@Composable
internal fun DiaryNavigation(repository: TrainingRepository) {
    val nav = rememberNavController()
    val factory = remember(repository) {
        viewModelFactory {
            initializer { HistoryViewModel(repository) }
            initializer { WorkoutViewModel(repository, createSavedStateHandle()) }
        }
    }

    NavHost(nav, startDestination = historyRoute) {
        composable(historyRoute) { entry ->
            val model = viewModel<HistoryViewModel>(viewModelStoreOwner = entry, factory = factory)
            val createdId by model.createdId.collectAsStateWithLifecycle()
            val openWorkout: (Long) -> Unit = { id ->
                if (nav.currentBackStackEntry == entry) {
                    nav.navigate("$workoutRoute/$id") { launchSingleTop = true }
                }
            }

            LaunchedEffect(createdId) {
                val id = createdId ?: return@LaunchedEffect
                openWorkout(id)
                model.acknowledgeCreation(id)
            }

            HistoryScreen(model, onOpenWorkout = openWorkout)
        }

        composable(
            "$workoutRoute/{$workoutArgument}",
            arguments = listOf(navArgument(workoutArgument) { type = NavType.LongType }),
        ) { entry ->
            val model = viewModel<WorkoutViewModel>(viewModelStoreOwner = entry, factory = factory)
            val deleted by model.deleted.collectAsStateWithLifecycle()
            val backToHistory: () -> Unit = {
                if (nav.currentBackStackEntry == entry && !nav.popBackStack(historyRoute, inclusive = false)) {
                    nav.navigate(historyRoute) {
                        popUpTo(nav.graph.startDestinationId) { inclusive = true }
                        launchSingleTop = true
                    }
                }
            }

            LaunchedEffect(deleted) {
                if (deleted) {
                    backToHistory()
                    model.acknowledgeDeletion()
                }
            }

            WorkoutScreen(model, onBack = backToHistory)
        }
    }
}
