package io.github.serabin1.tydl.domain.obsidian

import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.sync.Mutex
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDateTime

class TaskReminderDeliveryTest {
    private val now = LocalDateTime.of(2026, 12, 23, 8, 0)
    private val token = "(@23-12-2026 08:00)"

    private val template =
        """
        Today

        - [ ] Routine

        ---

        -

        > [!quote] Q
        """.trimIndent()

    private val previous =
        """
        Yesterday

        - [ ] Old routine

        ---

        - [ ] Buy milk $token

        ---

        -
        """.trimIndent()

    @Test
    fun `missing today note rolls over and notifies the carried reminder task`() =
        runBlocking {
            val vault =
                FakeDailyNoteVault(
                    template = template,
                    files = linkedMapOf("22-12-2026.md" to previous),
                    todayName = "23-12-2026.md",
                )

            val resolution =
                TaskReminderDelivery.resolve(
                    vault = vault,
                    now = now,
                    taskText = "Buy milk",
                    expectedAt = now,
                    lock = Mutex(),
                )

            val decided = resolution as TaskReminderDelivery.Resolution.Decided
            assertEquals("23-12-2026.md", decided.noteName)
            val decision = decided.decision as TaskReminders.Decision.Notify
            assertEquals("Buy milk", decision.task.text)
            assertEquals(now, decision.task.reminder)
            assertTrue(vault.files.getValue("23-12-2026.md").contains("- [ ] Buy milk $token"))
        }

    @Test
    fun `already carried today note notifies without rewriting`() =
        runBlocking {
            val vault =
                FakeDailyNoteVault(
                    template = template,
                    files = linkedMapOf("22-12-2026.md" to previous),
                    todayName = "23-12-2026.md",
                )

            TaskReminderDelivery.resolve(vault, now, "Buy milk", now, Mutex())
            val writesAfterFirst = vault.writes.toList()

            val second = TaskReminderDelivery.resolve(vault, now, "Buy milk", now, Mutex())

            val decided = second as TaskReminderDelivery.Resolution.Decided
            assertTrue(decided.decision is TaskReminders.Decision.Notify)
            assertEquals(writesAfterFirst, vault.writes)
        }

    @Test
    fun `missing today note skips when rollover cannot create it`() =
        runBlocking {
            val vault =
                FakeDailyNoteVault(
                    template = null,
                    files = linkedMapOf(),
                    todayName = "23-12-2026.md",
                )

            val resolution =
                TaskReminderDelivery.resolve(
                    vault = vault,
                    now = now,
                    taskText = "Buy milk",
                    expectedAt = now,
                    lock = Mutex(),
                )

            val missing = resolution as TaskReminderDelivery.Resolution.MissingNote
            assertTrue(missing.result is RolloverResult.Failed)
        }
}
