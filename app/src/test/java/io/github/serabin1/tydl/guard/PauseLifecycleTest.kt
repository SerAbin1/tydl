package io.github.serabin1.tydl.guard

import io.github.serabin1.tydl.data.DailyStatsStore
import io.github.serabin1.tydl.data.FakeContext
import io.github.serabin1.tydl.data.TydlSettings
import io.github.serabin1.tydl.domain.GuardEngine
import io.github.serabin1.tydl.domain.GuardEvent
import io.github.serabin1.tydl.domain.GuardState
import io.github.serabin1.tydl.domain.Session
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.sync.Mutex
import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.LocalDateTime
import java.time.ZoneId

private val initialSessionNote =
    """
    Today, 31-12-2026

    - [ ] post test sesssion

    ---

    - [ ] carry over

    ---

    -
    > [!quote] Consistency Before Greatness
    """.trimIndent()

private val noteAfterSessionStart =
    """
    Today, 31-12-2026

    - [ ] post test sesssion

    ---

    - [ ] carry over

    ---
    - 10:13 → post test sesssion
    > [!quote] Consistency Before Greatness
    """.trimIndent()

private val noteAfterNestedPause =
    """
    Today, 31-12-2026

    - [ ] post test sesssion

    ---

    - [ ] carry over

    ---
    - 10:13 → post test sesssion
    	- Pause (2 min): Testing of this session pause works
    > [!quote] Consistency Before Greatness
    """.trimIndent()

private val noteAfterSessionDone =
    """
    Today, 31-12-2026

    - [ ] post test sesssion

    ---

    - [ ] carry over

    ---
    - 10:13 to 10:20 → post test sesssion
    	- Pause (2 min): Testing of this session pause works
    	- Failure, me thinks
    	- tydl-leisure-rate: 37%
    > [!quote] Consistency Before Greatness
    """.trimIndent()

private val sessionlessPauseNote =
    """
    Today, 31-12-2026

    - [ ] carry over

    ---

    - [ ] backlog

    ---

    -
    > [!quote] Consistency Before Greatness
    """.trimIndent()

private val sessionlessPauseNoteAfterEnd =
    """
    Today, 31-12-2026

    - [ ] carry over

    ---

    - [ ] backlog

    ---
    - Pause (2 min): Morning tea time
    > [!quote] Consistency Before Greatness
    """.trimIndent()

class PauseLifecycleTest {
    private val minute = Session.MINUTE_MS
    private val zone = ZoneId.systemDefault()

    private fun at(
        hour: Int,
        minute: Int,
    ): Long =
        LocalDateTime
            .of(2026, 12, 31, hour, minute)
            .atZone(zone)
            .toInstant()
            .toEpochMilli()

    private fun sessionNotes(store: FakeNoteStore): SessionNotes {
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Unconfined)
        val writer =
            NoteWriter(
                vault = store,
                scope = scope,
                dailyStatsStore = DailyStatsStore(FakeContext()) { 4 },
                settingsLoader = { TydlSettings.defaults().copy(dailyStatsEnabled = false) },
                now = { at(10, 20) },
                lock = Mutex(),
                ioDispatcher = Dispatchers.Unconfined,
                log = { _, _ -> },
            )
        return SessionNotes(writer)
    }

    @Test
    fun `pausing an active session writes one nested pause bullet and no top-level one`() {
        val start = at(10, 13)
        val store = FakeNoteStore(initialSessionNote)
        val notes = sessionNotes(store)
        val started =
            GuardEngine.reduce(
                GuardState(),
                GuardEvent.Start("post test sesssion", 4, start, leisureRatePercent = 37),
            )
        notes.sessionStarted(started.state.session!!)
        assertEquals(noteAfterSessionStart, store.content)

        val pauseAt = at(10, 15)
        val pauseEvent =
            GuardEvent.Paused(
                now = pauseAt,
                until = pauseAt + 2 * minute,
                reason = "Testing of this session pause works",
                minutes = 2,
            )
        val paused = GuardEngine.reduce(started.state, pauseEvent)
        notes.onGuardEvent(pauseEvent, paused)
        assertEquals("pause start must not write a reflection", noteAfterSessionStart, store.content)

        val resumeEvent = GuardEvent.DeadlineReached(pauseAt + 2 * minute)
        val resumed = GuardEngine.reduce(paused.state, resumeEvent)
        notes.onGuardEvent(resumeEvent, resumed)
        assertEquals(noteAfterNestedPause, store.content)

        notes.sessionDone("Failure, me thinks", resumed.state.session, at(10, 20))
        assertEquals(noteAfterSessionDone, store.content)
    }

    @Test
    fun `a manual pause with no active session writes one top-level bullet when it ends`() {
        val pauseAt = at(10, 15)
        val store = FakeNoteStore(sessionlessPauseNote)
        val notes = sessionNotes(store)

        val pauseEvent =
            GuardEvent.Paused(
                now = pauseAt,
                until = pauseAt + 2 * minute,
                reason = "Morning tea time",
                minutes = 2,
            )
        val paused = GuardEngine.reduce(GuardState(), pauseEvent)
        notes.onGuardEvent(pauseEvent, paused)
        assertEquals(sessionlessPauseNote, store.content)

        val resumeEvent = GuardEvent.DeadlineReached(pauseAt + 2 * minute)
        val resumed = GuardEngine.reduce(paused.state, resumeEvent)
        notes.onGuardEvent(resumeEvent, resumed)
        assertEquals(sessionlessPauseNoteAfterEnd, store.content)
    }
}
