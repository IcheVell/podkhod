package ru.nsu.podkhod.model

import java.text.Normalizer
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.time.format.DateTimeParseException
import java.time.format.ResolverStyle
import java.util.Locale

internal val russian = Locale.forLanguageTag("ru-RU")
internal val supportedDates = LocalDate.of(1900, 1, 1)..LocalDate.of(2100, 12, 31)

private val dateTextFormat = DateTimeFormatter.ofPattern("dd.MM.uuuu", russian)
    .withResolverStyle(ResolverStyle.STRICT)
private val dateLabelFormat = DateTimeFormatter.ofPattern("d MMMM uuuu 'г.'", russian)
private val spaces = Regex("\\p{Zs}+")
private val weightPattern = Regex("[0-9]+(?:[.,][0-9]{1,2})?")
private val repsPattern = Regex("[0-9]+")
private const val maxNameLength = 80
private const val maxWeight = 99_999
private const val maxReps = 999

enum class InputProblem {
    DATE_FORMAT, DATE_RANGE, NAME_REQUIRED, NAME_LENGTH, NAME_LINE, WEIGHT, REPS,
}

internal sealed interface Checked<out T> {
    data class Accepted<T>(val value: T) : Checked<T>
    data class Invalid(val problems: Set<InputProblem>) : Checked<Nothing>
}

internal data class WorkoutInput(val date: LocalDate, val title: String?)

internal data class ExerciseName(val displayName: String, val key: String)

internal fun formatDateInput(date: LocalDate): String = dateTextFormat.format(date)

internal fun formatDateLabel(date: LocalDate): String = dateLabelFormat.format(date)

internal fun parseDateInput(text: String): LocalDate? = try {
    LocalDate.parse(text.trimSpaces(), dateTextFormat)
} catch (_: DateTimeParseException) {
    null
}

internal fun checkWorkout(date: LocalDate?, title: String): Checked<WorkoutInput> {
    val cleanedTitle = title.trimSpaces()
    val problems = buildSet {
        when {
            date == null -> add(InputProblem.DATE_FORMAT)
            date !in supportedDates -> add(InputProblem.DATE_RANGE)
        }
        checkNameLengthAndLine(cleanedTitle)?.let(::add)
    }
    return if (problems.isEmpty() && date != null) {
        Checked.Accepted(WorkoutInput(date, cleanedTitle.ifEmpty { null }))
    } else {
        Checked.Invalid(problems)
    }
}

internal fun checkExerciseName(raw: String): Checked<ExerciseName> {
    val name = nfc(raw.trimSpaces().replace(spaces, " "))
    val problem = if (name.isEmpty()) InputProblem.NAME_REQUIRED else checkNameLengthAndLine(name)
    return if (problem == null) {
        Checked.Accepted(ExerciseName(name, nfc(name.lowercase(Locale.ROOT))))
    } else {
        Checked.Invalid(setOf(problem))
    }
}

internal fun checkSetInput(weight: String, reps: String): Checked<SetResult> {
    val weightValue = parseWeight(weight.trimSpaces())
    val repsValue = reps.trimSpaces().takeIf(repsPattern::matches)?.toIntOrNull()
    val problems = checkSetValues(weightValue, repsValue)
    return if (problems.isEmpty() && weightValue != null && repsValue != null) {
        Checked.Accepted(SetResult(weightValue, repsValue))
    } else {
        Checked.Invalid(problems)
    }
}

internal fun checkSetValues(weight: Int?, reps: Int?): Set<InputProblem> = buildSet {
    if (weight == null || weight !in 0..maxWeight) add(InputProblem.WEIGHT)
    if (reps == null || reps !in 1..maxReps) add(InputProblem.REPS)
}

internal fun formatWeight(hundredths: Int): String {
    val whole = hundredths / 100
    val fraction = hundredths % 100
    return if (fraction == 0) whole.toString()
    else "$whole,${fraction.toString().padStart(2, '0').trimEnd('0')}"
}

private fun parseWeight(text: String): Int? {
    if (!weightPattern.matches(text)) return null
    val parts = text.split('.', ',')
    val whole = parts[0].toIntOrNull() ?: return null
    if (whole > maxWeight / 100) return null
    val fraction = parts.getOrNull(1)?.padEnd(2, '0')?.toInt() ?: 0
    return whole * 100 + fraction
}

private fun checkNameLengthAndLine(value: String): InputProblem? = when {
    value.any { it.isISOControl() || it == '\u2028' || it == '\u2029' } -> InputProblem.NAME_LINE
    value.codePointCount(0, value.length) > maxNameLength -> InputProblem.NAME_LENGTH
    else -> null
}

private fun String.trimSpaces(): String =
    trim { Character.getType(it) == Character.SPACE_SEPARATOR.toInt() }

private fun nfc(value: String): String = Normalizer.normalize(value, Normalizer.Form.NFC)
