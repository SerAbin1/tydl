package io.github.serabin1.tydl.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Ignore
import org.junit.Test

class GuardEngineTest {

    private val t0 = 1_000_000L
    private val minute = 60_000L

    private fun unlocked(state: GuardState, now: Long) =
        GuardEngine.reduce(state, GuardEvent.Unlocked(now))

    private fun deadline(state: GuardState, now: Long) =
        GuardEngine.reduce(state, GuardEvent.DeadlineReached(now))

    private fun wake(state: GuardState, now: Long) = GuardEngine.nextWakeAt(state, now)

    private fun started(minutes: Int = 5, lockIn: Boolean = false) =
        GuardEngine.reduce(GuardState(), GuardEvent.Start("Email", minutes, t0, lockIn = lockIn)).state

    @Test
    fun `unlocking with no session asks for a reason`() {
        val step = unlocked(GuardState(), t0)

        assertEquals(GuardEffect.ShowReasonTime, step.effect)
    }

    @Test
    fun `unlocking during a live session does not ask again`() {
        val state = started()

        val step = unlocked(state, t0 + 2 * minute)

        assertEquals(GuardEffect.None, step.effect)
        assertEquals(state.session, step.state.session)
    }

    @Test
    fun `unlocking an overrun session shows the expiry overlay`() {
        val step = unlocked(started(), t0 + 6 * minute)

        assertEquals(GuardEffect.ShowExpiry, step.effect)
    }

    @Test
    fun `a deadline during a live session does nothing`() {
        val step = deadline(started(), t0 + 4 * minute)

        assertEquals(GuardEffect.None, step.effect)
    }

    @Test
    fun `expiry is shown when the session runs out`() {
        val step = deadline(started(), t0 + 5 * minute)

        assertEquals(GuardEffect.ShowExpiry, step.effect)
    }

    @Test
    fun `a lock-in start shows the lock-in timer`() {
        val step = GuardEngine.reduce(GuardState(), GuardEvent.Start("Email", 60, t0, lockIn = true))

        assertEquals(GuardEffect.ShowLockInTimer, step.effect)
        assertEquals(true, step.state.session!!.lockIn)
    }

    @Test
    fun `a normal start shows no overlay and does not lock in`() {
        val step = GuardEngine.reduce(GuardState(), GuardEvent.Start("Email", 5, t0))

        assertEquals(GuardEffect.None, step.effect)
        assertEquals(false, step.state.session!!.lockIn)
    }

    @Test
    fun `a lock-in session still ends into the expiry flow`() {
        val step = deadline(started(minutes = 5, lockIn = true), t0 + 5 * minute)

        assertEquals(GuardEffect.ShowExpiry, step.effect)
        assertEquals(true, step.state.session!!.lockIn)
    }

    @Test
    fun `ending a lock-in session early shows the done flow`() {
        val ended = GuardEngine.reduce(started(minutes = 5, lockIn = true), GuardEvent.EndEarly)

        assertNull(ended.state.session)
        assertEquals(true, ended.state.completedSession!!.lockIn)
        assertEquals(GuardEffect.ShowDone, ended.effect)
    }

    @Test
    fun `a late deadline still shows the expiry`() {
        // The wake was deferred: process killed, device asleep, or the timer simply missed.
        val step = deadline(started(), t0 + 40 * minute)

        assertEquals(GuardEffect.ShowExpiry, step.effect)
    }

    @Test
    fun `a stale deadline after an extend does nothing`() {
        val extended = GuardEngine
            .reduce(started(), GuardEvent.Extend(t0 + 2 * minute, reason = "checking the upload right now"))
            .state

        assertEquals(GuardEffect.None, deadline(extended, t0 + 5 * minute).effect)
    }

    @Test
    fun `ending a session returns to idle and the next unlock asks again`() {
        val ended = GuardEngine.reduce(started(), GuardEvent.End)

        assertNull(ended.state.session)
        assertEquals(GuardEffect.None, ended.effect)
        assertEquals(GuardEffect.ShowReasonTime, unlocked(ended.state, t0 + minute).effect)
    }

    @Test
    fun `extending a session revives it`() {
        val expired = deadline(started(), t0 + 5 * minute).state

        val step = GuardEngine.reduce(expired, GuardEvent.Extend(t0 + 5 * minute, reason = "still writing the notes"))

        assertEquals(GuardEffect.None, step.effect)
        assertEquals(t0 + 10 * minute, step.state.session!!.endsAt)
        assertEquals(GuardEffect.None, deadline(step.state, t0 + 9 * minute).effect)
    }

    @Test
    fun `extending a lock-in session re-shows the lock-in timer`() {
        val expired = deadline(started(minutes = 5, lockIn = true), t0 + 5 * minute).state

        val step = GuardEngine.reduce(
            expired,
            GuardEvent.Extend(t0 + 5 * minute, reason = "still writing the notes"),
        )

        assertEquals(GuardEffect.ShowLockInTimer, step.effect)
        val session = step.state.session
        assertEquals(true, session!!.lockIn)
        assertEquals(t0 + 10 * minute, session.endsAt)
    }

    @Test
    fun `extending without a reason is ignored`() {
        val expired = deadline(started(), t0 + 5 * minute).state

        val step = GuardEngine.reduce(expired, GuardEvent.Extend(t0 + 5 * minute, reason = "   "))

        assertEquals(GuardEffect.None, step.effect)
        assertEquals(expired.session, step.state.session)
    }

    @Test
    fun `extending with a short reason is ignored`() {
        val expired = deadline(started(), t0 + 5 * minute).state

        val step = GuardEngine.reduce(expired, GuardEvent.Extend(t0 + 5 * minute, reason = "call mom"))

        assertEquals(GuardEffect.None, step.effect)
        assertEquals(expired.session, step.state.session)
    }

    @Test
    fun `extending with a four-word reason is accepted`() {
        val expired = deadline(started(), t0 + 5 * minute).state

        val step = GuardEngine.reduce(expired, GuardEvent.Extend(t0 + 5 * minute, reason = "call mom right now"))

        val session = step.state.session
        assertEquals(t0 + 5 * minute + Session.EXTENSION_MINUTES * Session.MINUTE_MS, session!!.endsAt)
        assertEquals(1, session.extensionsUsed)
        assertEquals(GuardEffect.None, step.effect)
    }

    @Test
    fun `an extension is applied and counts toward the day`() {
        val expired = deadline(started(), t0 + 5 * minute).state

        val step = GuardEngine.reduce(expired, GuardEvent.Extend(t0 + 5 * minute, reason = "one more lap right now"))

        val session = step.state.session
        assertEquals(t0 + 5 * minute + Session.EXTENSION_MINUTES * Session.MINUTE_MS, session!!.endsAt)
        assertEquals(1, session.extensionsUsed)
        assertEquals(GuardEffect.None, step.effect)
    }

    @Test
    fun `extending beyond the cap changes nothing`() {
        val maxed = GuardState(
            session = Session.start("Email", 5, t0).extend(t0).extend(t0),
        )

        val step = GuardEngine.reduce(maxed, GuardEvent.Extend(t0 + 5 * minute, reason = "more time right now"))

        assertEquals(maxed, step.state)
        assertEquals(GuardEffect.None, step.effect)
    }

    @Test
    fun `pausing silences both prompts and nags until it expires`() {
        val paused = GuardEngine
            .reduce(GuardState(), GuardEvent.Paused(until = t0 + 15 * minute))
            .state

        assertEquals(GuardEffect.None, unlocked(paused, t0 + minute).effect)
        assertEquals(GuardEffect.None, deadline(paused, t0 + 1 * minute).effect)
        assertEquals(GuardEffect.ShowReasonTime, unlocked(paused, t0 + 15 * minute).effect)
    }

    private fun quickPaused() = GuardEngine.reduce(
        GuardState(),
        GuardEvent.Paused(QuickPause.until(t0), promptOnPauseEnd = true),
    ).state

    @Test
    fun `a quick pause stays silent until its deadline`() {
        val paused = quickPaused()

        assertEquals(GuardEffect.None, unlocked(paused, QuickPause.until(t0) - 1).effect)
        assertEquals(GuardEffect.None, deadline(paused, QuickPause.until(t0) - 1).effect)
    }

    @Test
    fun `a quick pause prompts at its deadline, exactly once`() {
        val paused = quickPaused()

        val step = deadline(paused, QuickPause.until(t0))

        assertEquals(GuardEffect.ShowReasonTime, step.effect)
        assertFalse(step.state.promptOnPauseEnd)
        assertEquals(GuardEffect.None, deadline(step.state, QuickPause.until(t0) + 1).effect)
    }

    @Test
    fun `an unlock during a quick pause keeps the pending prompt`() {
        val paused = quickPaused()

        val during = unlocked(paused, QuickPause.until(t0) - 1)

        assertEquals(GuardEffect.None, during.effect)
        assertEquals(paused, during.state)
        val after = unlocked(paused, QuickPause.until(t0))
        assertEquals(GuardEffect.ShowReasonTime, after.effect)
        assertFalse(after.state.promptOnPauseEnd)
    }

    @Test
    fun `an ordinary pause does not prompt when its deadline arrives`() {
        val until = QuickPause.until(t0)
        val paused = GuardEngine.reduce(GuardState(), GuardEvent.Paused(until)).state

        assertFalse(paused.promptOnPauseEnd)
        assertEquals(GuardEffect.None, deadline(paused, until).effect)
    }

    @Test
    fun `resuming clears a quick pause`() {
        val resumed = GuardEngine.reduce(quickPaused(), GuardEvent.Resume)

        assertFalse(resumed.state.promptOnPauseEnd)
        assertEquals(GuardEffect.None, deadline(resumed.state, QuickPause.until(t0)).effect)
    }

    @Test
    fun `starting a session clears a pending quick prompt`() {
        val step = GuardEngine.reduce(quickPaused(), GuardEvent.Start("check the time", 5, t0))

        assertFalse(step.state.promptOnPauseEnd)
    }

    @Test
    fun `ending a session clears a pending quick prompt`() {
        val step = GuardEngine.reduce(quickPaused(), GuardEvent.End)

        assertFalse(step.state.promptOnPauseEnd)
    }

    @Test
    fun `a quick pause with a live session does not prompt at its end`() {
        val state = started().copy(
            pausedUntil = QuickPause.until(t0),
            promptOnPauseEnd = true,
        )

        val step = deadline(state, QuickPause.until(t0))

        assertEquals(GuardEffect.None, step.effect)
        assertFalse(step.state.promptOnPauseEnd)
    }

    @Test
    fun `starting a session records the reason, requested minutes, and the end time`() {
        val step = GuardEngine.reduce(GuardState(), GuardEvent.Start("Look something up", 7, t0))

        assertEquals("Look something up", step.state.session!!.reason)
        assertEquals(7, step.state.session.requestedMinutes)
        assertEquals(t0 + 7 * minute, step.state.session.endsAt)
        assertEquals(GuardEffect.None, step.effect)
    }

    @Test
    fun `a deadline with no session does nothing`() {
        assertEquals(GuardEffect.None, deadline(GuardState(), t0).effect)
    }

    @Test
    fun `screen off after expiry moves session to completed`() {
        val expired = deadline(started(), t0 + 5 * minute).state
        val step = GuardEngine.reduce(expired, GuardEvent.ScreenOff(t0 + 6 * minute))

        assertNull(step.state.session)
        assertEquals(expired.session, step.state.completedSession)
    }

    @Test
    fun `unlock with completed session asks how it went`() {
        val state = GuardState(completedSession = Session.start("Email", 5, t0))
        val step = unlocked(state, t0 + minute)

        assertEquals(GuardEffect.ShowDone, step.effect)
    }

    @Test
    fun `starting a task session records the task`() {
        val step = GuardEngine.reduce(
            GuardState(),
            GuardEvent.Start("Write the design doc", 5, t0, task = PickedTask(raw = "[[Tydl]]: Write the design doc", display = "Write the design doc")),
        )

        assertEquals(PickedTask(raw = "[[Tydl]]: Write the design doc", display = "Write the design doc"), step.state.selectedTask)
        assertEquals("Write the design doc", step.state.session?.reason)
    }

    @Test
    fun `ending a task session clears the selected task`() {
        val started = GuardEngine.reduce(
            GuardState(),
            GuardEvent.Start("Write the design doc", 5, t0, task = PickedTask(raw = "Write the design doc", display = "Write the design doc")),
        )
        val ended = GuardEngine.reduce(started.state, GuardEvent.End)

        assertNull(ended.state.selectedTask)
        assertNull(ended.state.session)
    }

    @Test
    fun `a free text session clears the selected task`() {
        val started = GuardEngine.reduce(GuardState(), GuardEvent.Start("Look something up", 5, t0))

        assertNull(started.state.selectedTask)
    }

    @Test
    fun `an idle guard schedules no wake`() {
        assertNull(wake(GuardState(), t0))
    }

    @Test
    fun `a live session schedules a wake at its end`() {
        assertEquals(t0 + 15 * minute, wake(started(15), t0))
    }

    @Test
    fun `extending moves the scheduled wake to the new end`() {
        val extended = GuardEngine
            .reduce(started(), GuardEvent.Extend(t0 + 2 * minute, reason = "checking the upload right now"))
            .state

        assertEquals(t0 + 10 * minute, wake(extended, t0 + 2 * minute))
    }

    @Test
    fun `an overrun session schedules no further wake`() {
        assertEquals(t0 + 5 * minute, wake(started(), t0 + 5 * minute - 1))
        assertNull(wake(started(), t0 + 5 * minute))
    }

    @Test
    fun `a pause schedules a wake for when it ends`() {
        val paused = GuardEngine
            .reduce(GuardState(), GuardEvent.Paused(until = t0 + 15 * minute))
            .state

        assertEquals(t0 + 15 * minute, wake(paused, t0 + minute))
        assertNull(wake(paused, t0 + 15 * minute))
    }

    @Test
    fun `ending early with no session does nothing`() {
        val step = GuardEngine.reduce(GuardState(), GuardEvent.EndEarly)

        assertEquals(GuardState(), step.state)
        assertEquals(GuardEffect.None, step.effect)
    }

    @Test
    fun `extending with no session does nothing`() {
        val step = GuardEngine.reduce(GuardState(), GuardEvent.Extend(t0, reason = "one more lap right now"))

        assertEquals(GuardState(), step.state)
        assertEquals(GuardEffect.None, step.effect)
    }

    @Test
    fun `screen off during a live session leaves it running`() {
        val state = started()
        val step = GuardEngine.reduce(state, GuardEvent.ScreenOff(t0 + minute))

        assertEquals(state, step.state)
        assertEquals(GuardEffect.None, step.effect)
    }

    @Test
    fun `screen off with no session does nothing`() {
        val step = GuardEngine.reduce(GuardState(), GuardEvent.ScreenOff(t0))

        assertEquals(GuardState(), step.state)
        assertEquals(GuardEffect.None, step.effect)
    }

    @Test
    fun `screen off after expiry still completes the session while paused`() {
        // onScreenOff does not consult the pause: an overrun session is
        // completed even though the guard is paused.
        val pausedExpired = started().copy(pausedUntil = t0 + 30 * minute)
        val step = GuardEngine.reduce(pausedExpired, GuardEvent.ScreenOff(t0 + 6 * minute))

        assertNull(step.state.session)
        assertEquals(pausedExpired.session, step.state.completedSession)
    }

    @Test
    fun `a deadline arriving before a quick pause ends keeps the pending prompt`() {
        val paused = quickPaused()

        val step = deadline(paused, QuickPause.until(t0) - 1)

        assertEquals(GuardEffect.None, step.effect)
        assertEquals(true, step.state.promptOnPauseEnd)
    }

    @Test
    fun `a pause schedules its wake ahead of a live session end`() {
        val state = started(minutes = 5).copy(pausedUntil = t0 + 2 * minute)

        assertEquals(t0 + 2 * minute, wake(state, t0))
    }

    @Test
    fun `an expired pause over an overrun session schedules no wake`() {
        val state = started().copy(pausedUntil = t0 + minute)

        assertNull(wake(state, t0 + 6 * minute))
    }

    @Test
    fun `extending with custom minutes honours the requested length`() {
        val step = GuardEngine.reduce(started(), GuardEvent.Extend(t0, minutes = 30, reason = "one more lap right now"))

        assertEquals(t0 + 5 * minute + 30 * minute, step.state.session!!.endsAt)
        assertEquals(1, step.state.session!!.extensionsUsed)
    }

    @Test
    fun `extending with an out-of-range minute count is clamped`() {
        val huge = GuardEngine.reduce(started(), GuardEvent.Extend(t0, minutes = 999, reason = "one more lap right now"))
        assertEquals(t0 + 5 * minute + 180 * minute, huge.state.session!!.endsAt)

        val tiny = GuardEngine.reduce(started(), GuardEvent.Extend(t0, minutes = 0, reason = "one more lap right now"))
        assertEquals(t0 + 5 * minute + 1 * minute, tiny.state.session!!.endsAt)
    }

    @Test
    fun `extending while paused still extends the session and stays paused`() {
        val paused = started().copy(pausedUntil = t0 + 30 * minute)

        val step = GuardEngine.reduce(paused, GuardEvent.Extend(t0 + minute, reason = "one more lap right now"))

        assertEquals(t0 + 5 * minute + 5 * minute, step.state.session!!.endsAt)
        assertEquals(t0 + 30 * minute, step.state.pausedUntil)
    }

    @Test
    fun `starting a session keeps an active pause in place`() {
        val paused = GuardEngine.reduce(GuardState(), GuardEvent.Paused(t0 + 15 * minute)).state

        val step = GuardEngine.reduce(paused, GuardEvent.Start("Email", 5, t0))

        assertEquals(t0 + 15 * minute, step.state.pausedUntil)
        assertEquals(t0 + 15 * minute, wake(step.state, t0))
    }

    @Test
    fun `an expired quick-prompt beats a completed session once, then done shows`() {
        // onUnlocked checks the pending prompt before completedSession.
        val state = GuardState(
            completedSession = Session.start("old", 5, t0),
            pausedUntil = QuickPause.until(t0),
            promptOnPauseEnd = true,
        )

        val first = unlocked(state, QuickPause.until(t0))
        assertEquals(GuardEffect.ShowReasonTime, first.effect)
        assertEquals(false, first.state.promptOnPauseEnd)

        val second = unlocked(first.state, QuickPause.until(t0) + minute)
        assertEquals(GuardEffect.ShowDone, second.effect)
    }

    @Test
    fun `ending clears a completed session with no live session`() {
        val state = GuardState(completedSession = Session.start("old", 5, t0))

        val step = GuardEngine.reduce(state, GuardEvent.End)

        assertEquals(GuardState(), step.state)
        assertEquals(GuardEffect.None, step.effect)
    }

    @Ignore("BUG confirmed: Start does not clear completedSession, and onUnlocked checks it before the live session, so unlocking during the new session wrongly shows the done flow. Awaiting approval to fix GuardEngine.")
    @Test
    fun `BUG starting a session clears any completed session`() {
        val withCompleted = GuardState(completedSession = Session.start("old", 5, t0))

        val started = GuardEngine.reduce(withCompleted, GuardEvent.Start("new", 5, t0)).state
        val unlock = unlocked(started, t0 + minute)

        assertEquals(GuardEffect.None, unlock.effect)
    }
}
