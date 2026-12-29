package io.github.serabin1.tydl.domain.obsidian

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withTimeoutOrNull
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDateTime
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit

class TodayTasksTest {
    private val now = LocalDateTime.of(2026, 11, 24, 10, 30)
    private val todayName = "24-11-2026.md"

    private val emptyTemplate =
        """
        Today

        ---

        -
        ---

        -
        """.trimIndent()

    private val previous =
        """
        Yesterday

        ---

        - [ ] Unfinished A
        - [x] Done B
        - [ ] Unfinished C

        ---

        -
        """.trimIndent()

    @Test
    fun `pending tasks wait for an in flight rollover`() =
        runBlocking {
            val writeStarted = CountDownLatch(1)
            val releaseWrite = CountDownLatch(1)
            val vault =
                FakeDailyNoteVault(
                    template = emptyTemplate,
                    files = linkedMapOf("23-11-2026.md" to previous),
                ).apply {
                    beforeWriteStore = { _, _ ->
                        writeStarted.countDown()
                        releaseWrite.await(5, TimeUnit.SECONDS)
                    }
                }
            val lock = Mutex()
            val rollover = DailyNoteRollover(vault, lock)
            val todayTasks = TodayTasks(vault, lock, now = { now })

            val rolloverJob = todayTasks.startRollover(this) { rollover.ensureTodaySnapshot(now) }
            assertTrue(writeStarted.await(5, TimeUnit.SECONDS))

            val read = async(Dispatchers.IO) { todayTasks.pendingTasks() }
            // The template has no pending tasks; the read must wait for the carry-over write.
            assertNull(withTimeoutOrNull(200) { read.await() })
            releaseWrite.countDown()

            val snapshot = read.await()
            assertEquals(todayName, snapshot.fileName)
            assertEquals(listOf("Unfinished A", "Unfinished C"), snapshot.tasks.map { it.text })
            assertEquals(todayName, rolloverJob.await().fileName)
        }

    @Test
    fun `pending tasks never read while a write holds the note gate`() =
        runBlocking {
            val writeStarted = CountDownLatch(1)
            val releaseWrite = CountDownLatch(1)
            val todayContent =
                """
                Today

                - [ ] Routine A
                - [ ] Routine B

                ---

                - [ ] Backlog A

                ---

                -
                """.trimIndent()
            val vault =
                FakeDailyNoteVault(
                    files = linkedMapOf(todayName to todayContent),
                ).apply {
                    truncateBeforeWrite = true
                    beforeWriteStore = { _, _ ->
                        writeStarted.countDown()
                        releaseWrite.await(5, TimeUnit.SECONDS)
                    }
                }
            val lock = Mutex()
            val todayTasks = TodayTasks(vault, lock, now = { now })

            val writer =
                launch(Dispatchers.IO) {
                    lock.withLock {
                        // A write that truncates then holds the file open, like SAF "wt".
                        vault.writeNote(todayName, todayContent)
                    }
                }
            assertTrue(writeStarted.await(5, TimeUnit.SECONDS))

            val read = async(Dispatchers.IO) { todayTasks.pendingTasks() }
            assertNull(withTimeoutOrNull(200) { read.await() })
            releaseWrite.countDown()

            val snapshot = read.await()
            assertEquals(
                listOf("Routine A", "Routine B", "Backlog A"),
                snapshot.tasks.map { it.text },
            )
            writer.join()
        }
}
