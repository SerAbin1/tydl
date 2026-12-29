package io.github.serabin1.tydl.domain.obsidian

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Ignore
import org.junit.Test
import java.time.LocalDateTime

class DailyNoteRolloverTest {
    private val now = LocalDateTime.of(2026, 11, 24, 10, 30)

    private val template =
        """
        Today

        - [ ] Routine

        ---

        -
        ---

        -
        """.trimIndent()

    private val previous =
        """
        Yesterday

        - [ ] Routine

        ---

        - [ ] Unfinished A
        - [x] Done B
        - [ ] Unfinished C

        ---

        -
        """.trimIndent()

    @Test
    fun `creates missing today and carries unchecked backlog`() =
        runBlocking {
            val vault = FakeDailyNoteVault(template = template, files = linkedMapOf("23-11-2026.md" to previous))

            val result = DailyNoteRollover(vault).ensureToday(now)

            assertEquals(RolloverResult.Carried(2, "23-11-2026.md"), result)
            val today = ObsidianNotes.parse(vault.files.getValue("24-11-2026.md"))
            assertEquals(listOf("Unfinished A", "Unfinished C"), today.carryOverTasks.map { it.text })
            val yesterday = ObsidianNotes.parse(vault.files.getValue("23-11-2026.md"))
            assertEquals(listOf("Done B"), yesterday.carryOverTasks.map { it.text })
        }

    @Test
    fun `second call does not write again`() =
        runBlocking {
            val vault = FakeDailyNoteVault(template = template, files = linkedMapOf("23-11-2026.md" to previous))
            val rollover = DailyNoteRollover(vault)

            rollover.ensureToday(now)
            val writesAfterFirst = vault.writes.toList()

            val second = rollover.ensureToday(now)

            assertEquals(RolloverResult.AlreadyCarried(2), second)
            assertEquals(writesAfterFirst, vault.writes)
        }

    @Test
    fun `picks up backlog added after an empty attempt`() =
        runBlocking {
            val emptyBacklog =
                """
                Yesterday

                - [ ] Routine

                ---

                - [x] Done B

                ---

                -
                """.trimIndent()
            val vault = FakeDailyNoteVault(template = template, files = linkedMapOf("23-11-2026.md" to emptyBacklog))
            val rollover = DailyNoteRollover(vault)

            assertEquals(RolloverResult.NothingToCarry, rollover.ensureToday(now))
            assertTrue(vault.writes.isEmpty())

            // The user later adds backlog to yesterday's note.
            vault.files["23-11-2026.md"] = previous
            // And today's note is gone again (deleted, failed create, etc.).
            vault.files.remove("24-11-2026.md")

            assertEquals(RolloverResult.Carried(2, "23-11-2026.md"), rollover.ensureToday(now))
            val today = ObsidianNotes.parse(vault.files.getValue("24-11-2026.md"))
            assertEquals(listOf("Unfinished A", "Unfinished C"), today.carryOverTasks.map { it.text })
        }

    @Test
    fun `nothing to carry when previous has only checked tasks`() =
        runBlocking {
            val checkedOnly =
                """
                Yesterday

                ---

                - [x] Done B

                ---

                -
                """.trimIndent()
            val vault = FakeDailyNoteVault(template = template, files = linkedMapOf("22-11-2026.md" to checkedOnly))

            val result = DailyNoteRollover(vault).ensureToday(now)

            assertEquals(RolloverResult.NothingToCarry, result)
            assertTrue(vault.writes.isEmpty())
            assertTrue(vault.files.containsKey("24-11-2026.md"))
        }

    @Test
    fun `not configured does nothing`() =
        runBlocking {
            val vault = FakeDailyNoteVault(configured = false, template = template)

            assertEquals(RolloverResult.NotConfigured, DailyNoteRollover(vault).ensureToday(now))
            assertEquals(0, vault.createAttempts)
            assertTrue(vault.files.isEmpty())
        }

    @Test
    fun `missing template fails and retries next time`() =
        runBlocking {
            val vault = FakeDailyNoteVault(template = null)
            val rollover = DailyNoteRollover(vault)

            assertEquals(
                RolloverResult.Failed("cannot create 24-11-2026.md from template"),
                rollover.ensureToday(now),
            )
            assertFalse(vault.files.containsKey("24-11-2026.md"))

            rollover.ensureToday(now)
            assertEquals(2, vault.createAttempts)
        }

    @Test
    fun `verify failure leaves previous note untouched`() =
        runBlocking {
            val vault =
                FakeDailyNoteVault(
                    template = template,
                    files = linkedMapOf("23-11-2026.md" to previous),
                    dropNextWrite = "24-11-2026.md",
                )

            val result = DailyNoteRollover(vault).ensureToday(now)

            assertEquals(RolloverResult.Failed("verify failed for 24-11-2026.md"), result)
            assertEquals(listOf("24-11-2026.md"), vault.writes)
            assertEquals(previous, vault.files.getValue("23-11-2026.md"))
        }

    @Test
    fun `write failure on today leaves previous note untouched`() =
        runBlocking {
            val vault =
                FakeDailyNoteVault(
                    template = template,
                    files = linkedMapOf("23-11-2026.md" to previous),
                    unwritable = mutableSetOf("24-11-2026.md"),
                )

            val result = DailyNoteRollover(vault).ensureToday(now)

            assertEquals(RolloverResult.Failed("cannot write 24-11-2026.md"), result)
            assertEquals(previous, vault.files.getValue("23-11-2026.md"))
        }

    @Test
    fun `carrying a backlog reads today's note only twice`() =
        runBlocking {
            val vault = FakeDailyNoteVault(template = template, files = linkedMapOf("23-11-2026.md" to previous))

            DailyNoteRollover(vault).ensureToday(now)

            assertEquals(2, vault.reads.count { it == "24-11-2026.md" })
        }

    @Test
    fun `a later read failure does not report a completed carry as failed`() =
        runBlocking {
            val unreadable = mutableSetOf<String>()
            val vault =
                FakeDailyNoteVault(
                    template = template,
                    files = linkedMapOf("23-11-2026.md" to previous),
                    unreadable = unreadable,
                )
            // Today's note becomes unreadable only after the carry has been verified and the
            // previous note is written — there is nothing left to read it for.
            vault.beforeWriteStore = { name, _ ->
                if (name == "23-11-2026.md") unreadable += "24-11-2026.md"
            }

            val snapshot = DailyNoteRollover(vault).ensureTodaySnapshot(now)

            assertEquals(RolloverResult.Carried(2, "23-11-2026.md"), snapshot.result)
            assertNotNull(snapshot.content)
        }

    @Test
    fun `the snapshot reports the pass result and the today's note`() =
        runBlocking {
            val vault = FakeDailyNoteVault(template = template, files = linkedMapOf("23-11-2026.md" to previous))

            val snapshot = DailyNoteRollover(vault).ensureTodaySnapshot(now)

            assertEquals(RolloverResult.Carried(2, "23-11-2026.md"), snapshot.result)
            assertEquals("24-11-2026.md", snapshot.fileName)
            val note = ObsidianNotes.parse(snapshot.content!!, snapshot.fileName!!)
            assertEquals(listOf("Unfinished A", "Unfinished C"), note.carryOverTasks.map { it.text })
        }

    @Test
    fun `the snapshot for an already carried day keeps the today's note`() =
        runBlocking {
            val vault = FakeDailyNoteVault(template = template, files = linkedMapOf("23-11-2026.md" to previous))
            val rollover = DailyNoteRollover(vault)
            rollover.ensureToday(now)

            val snapshot = rollover.ensureTodaySnapshot(now)

            assertEquals(RolloverResult.AlreadyCarried(2), snapshot.result)
            assertEquals("24-11-2026.md", snapshot.fileName)
            assertNotNull(snapshot.content)
        }

    @Test
    fun `a not configured vault snapshots nothing`() =
        runBlocking {
            val vault = FakeDailyNoteVault(configured = false, template = template)

            val snapshot = DailyNoteRollover(vault).ensureTodaySnapshot(now)

            assertEquals(RolloverResult.NotConfigured, snapshot.result)
            assertNull(snapshot.fileName)
            assertNull(snapshot.content)
        }

    @Test
    fun `an unreadable today note fails and snapshots nothing`() =
        runBlocking {
            val vault =
                FakeDailyNoteVault(
                    template = template,
                    files = linkedMapOf("24-11-2026.md" to template, "23-11-2026.md" to previous),
                    unreadable = setOf("24-11-2026.md"),
                )

            val snapshot = DailyNoteRollover(vault).ensureTodaySnapshot(now)

            assertEquals(RolloverResult.Failed("cannot read 24-11-2026.md"), snapshot.result)
            assertNull(snapshot.fileName)
            assertNull(snapshot.content)
        }

    @Test
    fun `an unreadable previous note fails but snapshots today's note`() =
        runBlocking {
            val vault =
                FakeDailyNoteVault(
                    template = template,
                    files = linkedMapOf("23-11-2026.md" to previous),
                    unreadable = setOf("23-11-2026.md"),
                )

            val snapshot = DailyNoteRollover(vault).ensureTodaySnapshot(now)

            assertEquals(RolloverResult.Failed("cannot read 23-11-2026.md"), snapshot.result)
            assertEquals("24-11-2026.md", snapshot.fileName)
            assertEquals(template, snapshot.content)
            assertEquals(previous, vault.files.getValue("23-11-2026.md"))
        }

    @Test
    fun `failing to write previous after today leaves today carried and previous untouched`() =
        runBlocking {
            val vault =
                FakeDailyNoteVault(
                    template = template,
                    files = linkedMapOf("23-11-2026.md" to previous),
                    unwritable = mutableSetOf("23-11-2026.md"),
                )

            val snapshot = DailyNoteRollover(vault).ensureTodaySnapshot(now)

            assertEquals(RolloverResult.Failed("cannot write 23-11-2026.md"), snapshot.result)
            assertEquals(template, snapshot.content) // snapshot is the pre-write today content
            // Today was already written with the carried tasks...
            val today = ObsidianNotes.parse(vault.files.getValue("24-11-2026.md"))
            assertEquals(listOf("Unfinished A", "Unfinished C"), today.carryOverTasks.map { it.text })
            // ...but previous still holds them.
            assertEquals(previous, vault.files.getValue("23-11-2026.md"))
        }

    @Ignore(
        "BUG: after today is written but the previous-note write fails, a retry short-circuits on AlreadyCarried and never cleans previous, so the same tasks carry again on later days. Awaiting approval to fix DailyNoteRollover.",
    )
    @Test
    fun `BUG retry after a failed previous-note write still cleans previous`() =
        runBlocking {
            val vault =
                FakeDailyNoteVault(
                    template = template,
                    files = linkedMapOf("23-11-2026.md" to previous),
                    unwritable = mutableSetOf("23-11-2026.md"),
                )
            val rollover = DailyNoteRollover(vault)
            rollover.ensureToday(now)

            vault.unwritable.remove("23-11-2026.md")
            rollover.ensureToday(now)

            val yesterday = ObsidianNotes.parse(vault.files.getValue("23-11-2026.md"))
            assertEquals(listOf("Done B"), yesterday.carryOverTasks.map { it.text })
        }

    @Test
    fun `a checked-only backlog in today's template counts as already carried`() =
        runBlocking {
            // Current behaviour: parse() includes checked tasks in carryOverTasks,
            // so a template whose backlog slot holds only a checked task blocks
            // the carry from yesterday entirely.
            val checkedToday =
                """
                Today

                - [ ] Routine

                ---

                - [x] Already done

                ---

                -
                """.trimIndent()
            val vault =
                FakeDailyNoteVault(
                    template = checkedToday,
                    files = linkedMapOf("23-11-2026.md" to previous),
                )

            val result = DailyNoteRollover(vault).ensureToday(now)

            assertEquals(RolloverResult.AlreadyCarried(1), result)
            assertTrue(vault.writes.isEmpty())
            assertEquals(previous, vault.files.getValue("23-11-2026.md"))
        }

    @Test
    fun `concurrent rollover calls carry exactly once`() =
        runBlocking {
            val vault =
                FakeDailyNoteVault(
                    template = template,
                    files = linkedMapOf("23-11-2026.md" to previous),
                )
            val rollover = DailyNoteRollover(vault)

            val results =
                coroutineScope {
                    (1..5).map { async(Dispatchers.Default) { rollover.ensureToday(now) } }.awaitAll()
                }

            assertEquals(1, results.count { it is RolloverResult.Carried })
            assertEquals(4, results.count { it is RolloverResult.AlreadyCarried })
            assertEquals(2, vault.writes.size) // today + previous, written once
            val today = ObsidianNotes.parse(vault.files.getValue("24-11-2026.md"))
            assertEquals(listOf("Unfinished A", "Unfinished C"), today.carryOverTasks.map { it.text })
            val yesterday = ObsidianNotes.parse(vault.files.getValue("23-11-2026.md"))
            assertEquals(listOf("Done B"), yesterday.carryOverTasks.map { it.text })
        }
}
