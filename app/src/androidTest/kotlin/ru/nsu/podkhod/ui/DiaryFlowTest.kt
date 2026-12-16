package ru.nsu.podkhod.ui

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTextReplacement
import androidx.test.ext.junit.runners.AndroidJUnit4
import java.time.LocalDate
import java.time.format.TextStyle
import java.util.UUID
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import ru.nsu.podkhod.MainActivity
import ru.nsu.podkhod.R
import ru.nsu.podkhod.model.formatDateLabel
import ru.nsu.podkhod.model.russian

@RunWith(AndroidJUnit4::class)
class DiaryFlowTest {
    @get:Rule
    val compose = createAndroidComposeRule<MainActivity>()

    @Test
    fun recordsEditsAndDeletesAWorkoutFromHistory() {
        val title = "Тренировка ${UUID.randomUUID().toString().take(6)}"
        val today = LocalDate.now()
        click(R.string.new_workout)
        compose.onNodeWithContentDescription(text(R.string.open_calendar)).performClick()
        val month = today.month.getDisplayName(TextStyle.FULL_STANDALONE, russian)
        compose.waitUntil(10_000) {
            compose.onAllNodesWithText(month, substring = true, ignoreCase = true).fetchSemanticsNodes().isNotEmpty()
        }
        click(R.string.select)
        compose.onNodeWithTag("input-${R.string.workout_title}").performTextInput(title)
        compose.activityRule.scenario.recreate()
        click(R.string.save)

        click(R.string.add_exercise)
        compose.waitUntil(10_000) { compose.onAllNodesWithText("Жим лёжа").fetchSemanticsNodes().isNotEmpty() }
        compose.onNodeWithText("Жим лёжа").performClick()
        enterSet("60", "10")
        waitForSet("Подход 1, вес 60 кг, повторения 10")
        enterSet("65", "8")
        waitForSet("Подход 2, вес 65 кг, повторения 8")

        val deleteFromHistory = compose.activity.getString(R.string.delete_history_workout, title, formatDateLabel(today))
        click(R.string.history)
        clickDescription(deleteFromHistory)
        click(R.string.cancel)
        compose.onNodeWithText(title).performClick()
        waitForSet("Подход 2, вес 65 кг, повторения 8")
        compose.onNodeWithContentDescription("Изменить подход 2, Жим лёжа").performClick()
        compose.onNodeWithTag("input-${R.string.weight}").performTextReplacement("67,5")
        click(R.string.save)
        waitForSet("Подход 2, вес 67,5 кг, повторения 8")
        compose.onNodeWithContentDescription("Подход 1, вес 60 кг, повторения 10").assertIsDisplayed()

        clickDescription(text(R.string.delete_workout))
        click(R.string.cancel)
        click(R.string.history)
        clickDescription(deleteFromHistory)
        click(R.string.delete)
        compose.waitUntil(10_000) { compose.onAllNodesWithText(title).fetchSemanticsNodes().isEmpty() }
        compose.onNodeWithText(text(R.string.new_workout)).assertIsDisplayed()
    }

    private fun enterSet(weight: String, reps: String) {
        click(R.string.add_set)
        compose.onNodeWithTag("input-${R.string.weight}").performTextInput(weight)
        compose.onNodeWithTag("input-${R.string.reps}").performTextInput(reps)
        click(R.string.save)
    }

    private fun waitForSet(description: String) {
        compose.waitUntil(10_000) {
            compose.onAllNodesWithContentDescription(description).fetchSemanticsNodes().isNotEmpty()
        }
    }

    private fun click(id: Int) {
        val value = text(id)
        compose.waitUntil(10_000) { compose.onAllNodesWithText(value).fetchSemanticsNodes().isNotEmpty() }
        compose.onNodeWithText(value).performClick()
    }

    private fun clickDescription(description: String) {
        compose.waitUntil(10_000) {
            compose.onAllNodesWithContentDescription(description).fetchSemanticsNodes().isNotEmpty()
        }
        compose.onNodeWithContentDescription(description).performClick()
    }

    private fun text(id: Int): String = compose.activity.getString(id)
}
