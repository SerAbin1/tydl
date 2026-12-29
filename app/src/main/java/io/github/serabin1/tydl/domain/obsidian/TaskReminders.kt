package io.github.serabin1.tydl.domain.obsidian

import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.format.DateTimeFormatter
import java.util.Locale

/**
 * Pure rules for task reminders written inline as `(@DD-MM-YYYY HH:mm)`.
 *
 * The token is Obsidian Reminder-compatible and lives on the task line; [Task.text] stays the
 * clean task identity while [Task.reminder] carries the parsed time. Everything here is pure so
 * the note mutations and the alarm receiver decide from the same rules.
 */
object TaskReminders {
    private val TOKEN_FORMAT = DateTimeFormatter.ofPattern("dd-MM-yyyy HH:mm", Locale.ROOT)
    private val TOKEN_REGEX = Regex("""\(@(\d{2})-(\d{2})-(\d{4}) (\d{2}):(\d{2})\)""")
    private val TIME_REGEX = Regex("""^([01]?\d|2[0-3]):([0-5]\d)$""")
    private val SPACES = Regex("""[ \t]{2,}""")

    data class Split(
        val text: String,
        val reminder: LocalDateTime?,
    )

    sealed interface ReminderInput {
        data class Valid(
            val at: LocalDateTime,
        ) : ReminderInput

        data class Invalid(
            val error: ReminderInputError,
        ) : ReminderInput
    }

    enum class ReminderInputError { INVALID_TIME, PAST }

    data class AlarmSpec(
        val taskText: String,
        val at: LocalDateTime,
    )

    enum class SkipReason { DONE, REMOVED, NO_REMINDER, STALE }

    sealed interface Decision {
        data class Notify(
            val task: Task,
        ) : Decision

        data class Reschedule(
            val task: Task,
            val at: LocalDateTime,
        ) : Decision

        data class Skip(
            val reason: SkipReason,
        ) : Decision
    }

    fun format(at: LocalDateTime): String = "(@${TOKEN_FORMAT.format(at)})"

    fun parse(text: String): LocalDateTime? = TOKEN_REGEX.findAll(text).firstNotNullOfOrNull { parseMatch(it) }

    fun split(text: String): Split {
        var reminder: LocalDateTime? = null
        val cleaned =
            TOKEN_REGEX.replace(text) { match ->
                val at = parseMatch(match)
                if (at == null) {
                    match.value
                } else {
                    reminder = at
                    ""
                }
            }
        return Split(
            text = cleaned.replace(SPACES, " ").trim(),
            reminder = reminder,
        )
    }

    fun withReminder(
        text: String,
        at: LocalDateTime,
    ): String {
        val clean = split(text).text
        return if (clean.isEmpty()) format(at) else "$clean ${format(at)}"
    }

    fun withoutReminder(text: String): String = split(text).text

    fun validate(
        timeText: String,
        date: LocalDate,
        now: LocalDateTime,
    ): ReminderInput {
        val match =
            TIME_REGEX.matchEntire(timeText.trim())
                ?: return ReminderInput.Invalid(ReminderInputError.INVALID_TIME)
        val hour = match.groupValues[1].toInt()
        val minute = match.groupValues[2].toInt()
        val at = LocalDateTime.of(date, LocalTime.of(hour, minute))
        return if (at.isAfter(now)) {
            ReminderInput.Valid(at)
        } else {
            ReminderInput.Invalid(ReminderInputError.PAST)
        }
    }

    fun decide(
        tasks: List<Task>,
        taskText: String,
        expectedAt: LocalDateTime,
        now: LocalDateTime,
    ): Decision {
        val matching = tasks.filter { it.text == taskText }
        if (matching.isEmpty()) return Decision.Skip(SkipReason.REMOVED)
        val task =
            matching.firstOrNull { !it.checked }
                ?: return Decision.Skip(SkipReason.DONE)
        val reminder =
            task.reminder
                ?: return Decision.Skip(SkipReason.NO_REMINDER)
        return when {
            reminder == expectedAt -> Decision.Notify(task)
            reminder.isAfter(now) -> Decision.Reschedule(task, reminder)
            else -> Decision.Skip(SkipReason.STALE)
        }
    }

    fun syncPlan(
        tasks: List<Task>,
        now: LocalDateTime,
    ): List<AlarmSpec> =
        tasks.mapNotNull { task ->
            val reminder = task.reminder
            if (!task.checked && reminder != null && reminder.isAfter(now)) {
                AlarmSpec(task.text, reminder)
            } else {
                null
            }
        }

    private fun parseMatch(match: MatchResult): LocalDateTime? {
        val day = match.groupValues[1].toInt()
        val month = match.groupValues[2].toInt()
        val year = match.groupValues[3].toInt()
        val hour = match.groupValues[4].toInt()
        val minute = match.groupValues[5].toInt()
        return runCatching {
            LocalDateTime.of(LocalDate.of(year, month, day), LocalTime.of(hour, minute))
        }.getOrNull()
    }
}
