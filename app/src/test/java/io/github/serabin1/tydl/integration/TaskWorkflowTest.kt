package io.github.serabin1.tydl.integration

import io.github.serabin1.tydl.domain.obsidian.FakeDailyNoteVault
import io.github.serabin1.tydl.domain.obsidian.ObsidianNotes
import io.github.serabin1.tydl.domain.obsidian.TaskReminderDelivery
import io.github.serabin1.tydl.domain.obsidian.TaskReminders
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.sync.Mutex
import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.LocalDateTime

class TaskWorkflowTest {
    private val initialNote =
        listOf(
            "Today, 31-12-2026",
            "",
            "- [ ] Write parser",
            "",
            "---",
            "",
            "- [x] Old done",
            "- [ ] carry over",
            "",
            "---",
            "-",
            "> [!quote] Consistency Before Greatness",
        ).joinToString("\n")

    @Test
    fun `tasks added, reminded and completed through the note store round-trip and drive reminder delivery`() =
        runBlocking {
            val harness = NoteLifecycleHarness(initialNote)

            harness.addTask("Buy milk")
            harness.addTask("Buy milk")
            harness.addTask("   ")
            val reminderAt = LocalDateTime.of(2026, 12, 31, 14, 30)
            harness.setTaskReminder("Buy milk", reminderAt)
            harness.completeTask("Write parser", at = 0L)

            val expected =
                listOf(
                    "Today, 31-12-2026",
                    "",
                    "- [x] Write parser",
                    "",
                    "---",
                    "",
                    "- [x] Old done",
                    "- [ ] Buy milk (@31-12-2026 14:30)",
                    "- [ ] carry over",
                    "",
                    "---",
                    "-",
                    "> [!quote] Consistency Before Greatness",
                ).joinToString("\n")
            assertEquals(expected, harness.store.content)

            val parsed = ObsidianNotes.parse(harness.store.content, "31-12-2026.md")
            assertEquals(listOf("Buy milk", "carry over"), parsed.pendingTasks.map { it.text })
            assertEquals(reminderAt, parsed.pendingTasks.first().reminder)
            assertEquals(2, ObsidianNotes.checkedTaskCount(harness.store.content))

            val vault =
                FakeDailyNoteVault(
                    template = "Today\n\n---\n\n-\n",
                    todayName = "31-12-2026.md",
                    files = linkedMapOf("31-12-2026.md" to harness.store.content),
                )
            val resolution =
                TaskReminderDelivery.resolve(
                    vault = vault,
                    now = reminderAt,
                    taskText = "Buy milk",
                    expectedAt = reminderAt,
                    lock = Mutex(),
                )
            val decided = resolution as TaskReminderDelivery.Resolution.Decided
            val decision = decided.decision as TaskReminders.Decision.Notify
            assertEquals("Buy milk", decision.task.text)
            assertEquals(reminderAt, decision.task.reminder)
        }
}
