package ru.nsu.podkhod.model

import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class TrainingInputTest {
    @Test
    fun weightAndRepetitionsStayExact() {
        assertEquals(Checked.Accepted(SetResult(6250, 8)), checkSetInput("62.50", "08"))
        assertEquals(Checked.Accepted(SetResult(6250, 8)), checkSetInput(" 62,50\u00a0", "08"))
        assertEquals(Checked.Accepted(SetResult(0, 1)), checkSetInput("0", "1"))
        assertEquals(Checked.Accepted(SetResult(99_999, 999)), checkSetInput("999,99", "999"))
        assertEquals("62,5", formatWeight(6250))
        assertEquals("60,06", formatWeight(6006))
        assertEquals("60", formatWeight(6000))
    }

    @Test
    fun invalidSetFieldsAreReportedTogether() {
        for (weight in listOf("", "-1", "+5", ",5", "60,", "60,001", "1 000", "1000", "1e2")) {
            assertEquals(Checked.Invalid(setOf(InputProblem.WEIGHT)), checkSetInput(weight, "10"))
        }
        for (reps in listOf("", "0", "-2", "1.5", "1,5", "1000")) {
            assertEquals(Checked.Invalid(setOf(InputProblem.REPS)), checkSetInput("60", reps))
        }
        assertEquals(Checked.Invalid(setOf(InputProblem.WEIGHT, InputProblem.REPS)), checkSetInput("", ""))
    }

    @Test
    fun normalizesSpacesUnicodeAndCaseInCatalogKeys() {
        val normalized = ExerciseName("ЖИМ ЛЁЖА", "жим лёжа")
        assertEquals(Checked.Accepted(normalized), checkExerciseName(" ЖИМ\u00a0 \u00a0ЛЕ\u0308ЖА "))
        assertEquals(Checked.Accepted(ExerciseName("Жим лежа", "жим лежа")), checkExerciseName("Жим лежа"))
        assertEquals(Checked.Invalid(setOf(InputProblem.NAME_REQUIRED)), checkExerciseName("\u00a0 "))
        assertEquals(Checked.Invalid(setOf(InputProblem.NAME_LINE)), checkExerciseName("два\nслова"))
        assertTrue(checkExerciseName("💪".repeat(80)) is Checked.Accepted)
        assertEquals(Checked.Invalid(setOf(InputProblem.NAME_LENGTH)), checkExerciseName("💪".repeat(81)))
    }

    @Test
    fun checksRealCalendarDatesAndKeepsTitleOptional() {
        val leapDay = LocalDate.of(2028, 2, 29)
        assertEquals(leapDay, parseDateInput("29.02.2028"))
        assertNull(parseDateInput("29.02.2027"))
        assertEquals("29.02.2028", formatDateInput(leapDay))
        assertEquals("29 февраля 2028 г.", formatDateLabel(leapDay))
        assertEquals(Checked.Accepted(WorkoutInput(leapDay, null)), checkWorkout(leapDay, "  \u00a0"))
        assertTrue(checkWorkout(supportedDates.start, "") is Checked.Accepted)
        assertTrue(checkWorkout(supportedDates.endInclusive, "") is Checked.Accepted)
        assertEquals(Checked.Invalid(setOf(InputProblem.DATE_RANGE)), checkWorkout(supportedDates.endInclusive.plusDays(1), ""))
        assertEquals(Checked.Invalid(setOf(InputProblem.DATE_FORMAT)), checkWorkout(null, ""))
    }
}
