package io.github.serabin1.tydl.domain.obsidian

import io.github.serabin1.tydl.domain.Reflections
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId

class TaskRemindersTest {
    private val note =
        """
        Today, 22-11-2026

        - [ ] Write the design doc
        - [ ] Polish the settings screen

        ---

        - [ ] Buy groceries

        ---

        -
        > [!quote] Consistency Before Greatness
        """.trimIndent()

    private val template =
        """
        Today, 22-11-2026

        - [ ] Write the design doc
        - [ ] Polish the settings screen

        ---

        -

        > [!quote] Consistency Before Greatness
        """.trimIndent()

    private val reminderAt = LocalDateTime.of(2026, 11, 25, 14, 30)
    private val reminderToken = "(@25-11-2026 14:30)"
    private val noteWithReminder =
        note.replace(
            "- [ ] Write the design doc",
            "- [ ] Write the design doc $reminderToken",
        )

    @Test
    fun `format and parse round trip the exact reminder token`() {
        assertEquals("(@25-11-2026 14:30)", TaskReminders.format(reminderAt))
        assertEquals(reminderAt, TaskReminders.parse("Write the design doc $reminderToken"))
        assertEquals(
            TaskReminders.Split("Write the design doc", reminderAt),
            TaskReminders.split("Write the design doc $reminderToken"),
        )
        assertEquals(
            TaskReminders.Split("Write the design doc", null),
            TaskReminders.split("Write the design doc"),
        )
    }

    @Test
    fun `adding a reminder writes the token onto the task line in the note`() {
        val updated = NoteMutations.withTaskReminder(note, "Write the design doc", reminderAt)

        assertEquals(noteWithReminder, updated)
        val task = ObsidianNotes.parse(updated).routineTasks.first { it.text == "Write the design doc" }
        assertEquals(reminderAt, task.reminder)
        assertEquals("Write the design doc", TaskDisplay.display(task))
        assertEquals("Polish the settings screen", ObsidianNotes.parse(updated).routineTasks[1].text)
    }

    @Test
    fun `editing a reminder modifies the existing line without duplicating the token`() {
        val editedAt = LocalDateTime.of(2026, 11, 26, 8, 15)
        val expected =
            note.replace(
                "- [ ] Write the design doc",
                "- [ ] Write the design doc (@26-11-2026 08:15)",
            )

        val updated = NoteMutations.withTaskReminder(noteWithReminder, "Write the design doc", editedAt)

        assertEquals(expected, updated)
        assertEquals(
            1,
            Regex("""\(@\d{2}-\d{2}-\d{4} \d{2}:\d{2}\)""").findAll(updated).count(),
        )
        val task = ObsidianNotes.parse(updated).routineTasks.first { it.text == "Write the design doc" }
        assertEquals(editedAt, task.reminder)
    }

    @Test
    fun `removing a reminder cleans the task line`() {
        val updated = NoteMutations.withTaskReminder(noteWithReminder, "Write the design doc", null)

        assertEquals(note, updated)
        val task = ObsidianNotes.parse(updated).routineTasks.first { it.text == "Write the design doc" }
        assertEquals(null, task.reminder)
    }

    @Test
    fun `leaving the reminder untouched keeps the exact note and token`() {
        assertEquals(
            noteWithReminder,
            NoteMutations.withTaskReminder(noteWithReminder, "Write the design doc", reminderAt),
        )
        val task = ObsidianNotes.parse(noteWithReminder).pendingTasks.first { it.text == "Write the design doc" }
        assertEquals(reminderAt, task.reminder)
    }

    @Test
    fun `session end checks the task off and keeps the reminder text`() {
        val updated = NoteMutations.withTaskChecked(noteWithReminder, "Write the design doc")
        val expected =
            noteWithReminder.replace(
                "- [ ] Write the design doc $reminderToken",
                "- [x] Write the design doc $reminderToken",
            )

        assertEquals(expected, updated)
        val task = ObsidianNotes.parse(updated).routineTasks.first { it.text == "Write the design doc" }
        assertTrue(task.checked)
        assertEquals(reminderAt, task.reminder)
    }

    @Test
    fun `reflection never contains reminder text while the task line keeps it`() {
        val zone = ZoneId.of("UTC")
        val startedAt =
            LocalDateTime
                .of(2026, 11, 24, 10, 30)
                .atZone(zone)
                .toInstant()
                .toEpochMilli()
        val task = ObsidianNotes.parse(noteWithReminder).pendingTasks.first { it.text == "Write the design doc" }
        val reason = NoteMutations.sessionReason(picked = task.text, reason = TaskDisplay.display(task))
        assertEquals("Write the design doc", reason)

        val header = Reflections.session(startedAt, reason, zone)
        val endedHeader = Reflections.sessionTime(startedAt, startedAt + 15 * 60_000L, reason, zone)
        val started = ReflectionNotes.withSessionStarted(noteWithReminder, header)
        val completed = ReflectionNotes.withSessionDone(started, header, endedHeader, "\t- Took 15 min.")

        val reflection = ObsidianNotes.parse(completed).reflection
        assertNotNull(reflection)
        assertFalse(reflection!!.contains("(@"))
        assertFalse(reflection.contains("25-11-2026 14:30"))
        assertTrue(completed.contains("- [ ] Write the design doc $reminderToken"))

        val checked = NoteMutations.withTaskChecked(completed, task.text)
        val checkedReflection = ObsidianNotes.parse(checked).reflection
        assertNotNull(checkedReflection)
        assertFalse(checkedReflection!!.contains("(@"))
        assertTrue(checked.contains("- [x] Write the design doc $reminderToken"))
    }

    @Test
    fun `rollover carries the reminder token with the backlog task`() {
        val previous =
            """
            Today, 21-11-2026

            - [ ] Write the design doc

            ---

            - [ ] Buy groceries $reminderToken
            - [x] Already done

            ---

            -
            > [!quote] Consistency Before Greatness
            """.trimIndent()
        val expectedToday =
            template.replace(
                "---\n\n-",
                "---\n- [ ] Buy groceries $reminderToken\n\n-",
            )

        val plan = NoteMutations.planRollover(template, previous)
        assertNotNull(plan)
        assertEquals(expectedToday, plan!!.updatedToday)
        assertFalse(plan.updatedPrevious.contains("Buy groceries"))
        assertTrue(plan.updatedPrevious.contains("- [x] Already done"))
        val carried = ObsidianNotes.parse(plan.updatedToday).carryOverTasks.single()
        assertEquals("Buy groceries", carried.text)
        assertEquals(reminderAt, carried.reminder)
    }

    @Test
    fun `past times are blocked and future times are accepted`() {
        val today = LocalDate.of(2026, 11, 24)
        val now = LocalDateTime.of(2026, 11, 24, 10, 30)

        assertEquals(
            TaskReminders.ReminderInput.Valid(LocalDateTime.of(2026, 11, 24, 14, 30)),
            TaskReminders.validate("14:30", today, now),
        )
        assertEquals(
            TaskReminders.ReminderInput.Valid(LocalDateTime.of(2026, 11, 25, 9, 30)),
            TaskReminders.validate("09:30", today.plusDays(1), now),
        )
        assertEquals(
            TaskReminders.ReminderInput.Invalid(TaskReminders.ReminderInputError.PAST),
            TaskReminders.validate("09:30", today, now),
        )
        assertEquals(
            TaskReminders.ReminderInput.Invalid(TaskReminders.ReminderInputError.PAST),
            TaskReminders.validate("10:30", today, now),
        )
        assertEquals(
            TaskReminders.ReminderInput.Invalid(TaskReminders.ReminderInputError.PAST),
            TaskReminders.validate("14:30", today.minusDays(1), now),
        )
        assertEquals(
            TaskReminders.ReminderInput.Invalid(TaskReminders.ReminderInputError.INVALID_TIME),
            TaskReminders.validate("25:00", today, now),
        )
        assertEquals(
            TaskReminders.ReminderInput.Invalid(TaskReminders.ReminderInputError.INVALID_TIME),
            TaskReminders.validate("not a time", today, now),
        )
    }

    @Test
    fun `alarm decision notifies when the task still has the expected reminder`() {
        val task = ObsidianNotes.parse(noteWithReminder).routineTasks.first { it.text == "Write the design doc" }

        val decision =
            TaskReminders.decide(
                tasks = listOf(task),
                taskText = task.text,
                expectedAt = reminderAt,
                now = reminderAt.plusSeconds(5),
            )

        assertEquals(TaskReminders.Decision.Notify(task), decision)
    }

    @Test
    fun `alarm decision reschedules when the reminder moved later`() {
        val later = LocalDateTime.of(2026, 11, 25, 16, 0)
        val noteWithLater =
            note.replace(
                "- [ ] Write the design doc",
                "- [ ] Write the design doc (@25-11-2026 16:00)",
            )
        val task = ObsidianNotes.parse(noteWithLater).routineTasks.first { it.text == "Write the design doc" }

        val decision =
            TaskReminders.decide(
                tasks = listOf(task),
                taskText = task.text,
                expectedAt = reminderAt,
                now = reminderAt.minusMinutes(1),
            )

        assertEquals(TaskReminders.Decision.Reschedule(task, later), decision)
    }

    @Test
    fun `alarm decision skips a done task`() {
        val checkedNote = NoteMutations.withTaskChecked(noteWithReminder, "Write the design doc")
        val tasks = ObsidianNotes.parse(checkedNote).let { it.routineTasks + it.carryOverTasks }

        val decision =
            TaskReminders.decide(
                tasks = tasks,
                taskText = "Write the design doc",
                expectedAt = reminderAt,
                now = reminderAt,
            )

        assertEquals(TaskReminders.Decision.Skip(TaskReminders.SkipReason.DONE), decision)
    }

    @Test
    fun `alarm decision skips a removed task`() {
        val removed = NoteMutations.withTaskRemoved(noteWithReminder, "Write the design doc")
        val tasks = ObsidianNotes.parse(removed).let { it.routineTasks + it.carryOverTasks }

        val decision =
            TaskReminders.decide(
                tasks = tasks,
                taskText = "Write the design doc",
                expectedAt = reminderAt,
                now = reminderAt,
            )

        assertEquals(TaskReminders.Decision.Skip(TaskReminders.SkipReason.REMOVED), decision)
    }

    @Test
    fun `alarm decision skips when the reminder was removed from the task`() {
        val tasks = ObsidianNotes.parse(note).let { it.routineTasks + it.carryOverTasks }

        val decision =
            TaskReminders.decide(
                tasks = tasks,
                taskText = "Write the design doc",
                expectedAt = reminderAt,
                now = reminderAt,
            )

        assertEquals(TaskReminders.Decision.Skip(TaskReminders.SkipReason.NO_REMINDER), decision)
    }

    @Test
    fun `alarm decision skips a stale past reminder that does not match the alarm`() {
        val past = LocalDateTime.of(2026, 11, 25, 9, 0)
        val staleNote =
            note.replace(
                "- [ ] Write the design doc",
                "- [ ] Write the design doc (@25-11-2026 09:00)",
            )
        val task = ObsidianNotes.parse(staleNote).routineTasks.first { it.text == "Write the design doc" }

        val decision =
            TaskReminders.decide(
                tasks = listOf(task),
                taskText = task.text,
                expectedAt = reminderAt,
                now = LocalDateTime.of(2026, 11, 25, 10, 0),
            )

        assertEquals(TaskReminders.Decision.Skip(TaskReminders.SkipReason.STALE), decision)
        assertEquals(past, task.reminder)
    }

    @Test
    fun `sync plan contains only future reminders on pending tasks`() {
        val now = LocalDateTime.of(2026, 11, 25, 10, 0)
        val future = LocalDateTime.of(2026, 11, 25, 14, 30)
        val past = LocalDateTime.of(2026, 11, 25, 9, 0)
        val tasks =
            listOf(
                Task("Future task", checked = false, reminder = future),
                Task("Past task", checked = false, reminder = past),
                Task("Checked task", checked = true, reminder = future),
                Task("No reminder", checked = false),
            )

        val plan = TaskReminders.syncPlan(tasks, now)

        assertEquals(listOf(TaskReminders.AlarmSpec("Future task", future)), plan)
    }
}
