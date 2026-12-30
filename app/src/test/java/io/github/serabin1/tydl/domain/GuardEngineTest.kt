package io.github.serabin1.tydl.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Ignore
import org.junit.Test

class GuardEngineTest {
    private val t0 = 1_000_000L
    private val minute = 60_000L

    private fun unlocked(
        state: GuardState,
        now: Long,
    ) = GuardEngine.reduce(state, GuardEvent.Unlocked(now))

    private fun deadline(
        state: GuardState,
        now: Long,
    ) = GuardEngine.reduce(state, GuardEvent.DeadlineReached(now))

    private fun wake(
        state: GuardState,
        now: Long,
    ) = GuardEngine.nextWakeAt(state, now)

    private fun started(
        minutes: Int = 5,
        lockIn: Boolean = false,
    ) = GuardEngine.reduce(GuardState(), GuardEvent.Start("Email", minutes, t0, lockIn = lockIn)).state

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
    fun `starting a session snapshots the earn rate passed by the shell`() {
        val step =
            GuardEngine.reduce(
                GuardState(),
                GuardEvent.Start("Email", 5, t0, leisureRatePercent = 50),
            )

        assertEquals(50, step.state.session!!.leisureRatePercent)
    }

    @Test
    fun `a lock-in session still ends into the expiry flow`() {
        val step = deadline(started(minutes = 5, lockIn = true), t0 + 5 * minute)

        assertEquals(GuardEffect.ShowExpiry, step.effect)
        assertEquals(true, step.state.session!!.lockIn)
    }

    @Test
    fun `a late deadline still shows the expiry`() {
        // The wake was deferred: process killed, device asleep, or the timer simply missed.
        val step = deadline(started(), t0 + 40 * minute)

        assertEquals(GuardEffect.ShowExpiry, step.effect)
    }

    @Test
    fun `ending a session early shows the done flow`() {
        val ended = GuardEngine.reduce(started(), GuardEvent.EndEarly)

        assertNull(ended.state.session)
        assertEquals(GuardEffect.ShowDone, ended.effect)
    }

    @Test
    fun `ending with no session does nothing`() {
        val step = GuardEngine.reduce(GuardState(), GuardEvent.End)

        assertEquals(GuardEffect.None, step.effect)
    }

    @Test
    fun `extending with a valid reason is accepted`() {
        val expired = deadline(started(), t0 + 5 * minute).state

        val step = GuardEngine.reduce(expired, GuardEvent.Extend(t0 + 5 * minute, minutes = 5, reason = "still writing the notes"))

        val session = step.state.session
        assertEquals(t0 + 5 * minute + 5 * minute, session!!.endsAt)
        assertEquals(1, session.extensionsUsed)
        assertEquals(GuardEffect.None, step.effect)
    }

    @Test
    fun `extending with a typed reason that is too short is refused`() {
        val expired = deadline(started(), t0 + 5 * minute).state

        val step = GuardEngine.reduce(expired, GuardEvent.Extend(t0 + 5 * minute, minutes = 5, reason = "   "))

        assertEquals(expired, step.state)
        assertEquals(GuardEffect.None, step.effect)
    }

    @Test
    fun `extension minimum zero accepts an empty reason`() {
        val expired = deadline(started(), t0 + 5 * minute).state

        val step =
            GuardEngine.reduce(
                expired,
                GuardEvent.Extend(t0 + 5 * minute, minutes = 5, reason = ""),
                extensionReasonMinWords = 0,
            )

        assertEquals(1, step.state.session!!.extensionsUsed)
    }

    @Test
    fun `extension accepts a reason at its configured minimum`() {
        val expired = deadline(started(), t0 + 5 * minute).state
        val extend = GuardEvent.Extend(t0 + 5 * minute, minutes = 5, reason = "ok")

        val rejected = GuardEngine.reduce(expired, extend, extensionReasonMinWords = 4)
        val accepted = GuardEngine.reduce(expired, extend, extensionReasonMinWords = 1)

        assertEquals(expired, rejected.state)
        assertEquals(1, accepted.state.session!!.extensionsUsed)
    }

    @Test
    fun `extending with a four-word reason is accepted`() {
        val expired = deadline(started(), t0 + 5 * minute).state

        val step = GuardEngine.reduce(expired, GuardEvent.Extend(t0 + 5 * minute, minutes = 5, reason = "call mom right now"))

        val session = step.state.session
        assertEquals(t0 + 5 * minute + 5 * minute, session!!.endsAt)
        assertEquals(1, session.extensionsUsed)
        assertEquals(GuardEffect.None, step.effect)
    }

    @Test
    fun `an extension is applied and counts toward the day`() {
        val expired = deadline(started(), t0 + 5 * minute).state

        val step = GuardEngine.reduce(expired, GuardEvent.Extend(t0 + 5 * minute, minutes = 5, reason = "one more lap right now"))

        val session = step.state.session
        assertEquals(t0 + 5 * minute + 5 * minute, session!!.endsAt)
        assertEquals(1, session.extensionsUsed)
        assertEquals(GuardEffect.None, step.effect)
    }

    @Test
    fun `extending beyond the cap changes nothing`() {
        val maxed =
            GuardState(
                session = Session.start(reason = "Email", minutes = 5, now = t0).extend(t0, 5).extend(t0, 5),
            )

        val step = GuardEngine.reduce(maxed, GuardEvent.Extend(t0 + 5 * minute, minutes = 5, reason = "more time right now"))

        assertEquals(maxed, step.state)
        assertEquals(GuardEffect.None, step.effect)
    }

    @Test
    fun `pausing silences both prompts and nags until it expires`() {
        val paused =
            GuardEngine
                .reduce(GuardState(), GuardEvent.Paused(now = t0, until = t0 + 15 * minute))
                .state

        assertEquals(GuardEffect.None, unlocked(paused, t0 + minute).effect)
        assertEquals(GuardEffect.None, deadline(paused, t0 + 1 * minute).effect)
        assertEquals(GuardEffect.ShowReasonTime, unlocked(paused, t0 + 15 * minute).effect)
    }

    @Test
    fun `resuming after a pause restores normal behavior`() {
        val paused =
            GuardEngine
                .reduce(GuardState(), GuardEvent.Paused(now = t0, until = t0 + 15 * minute))
                .state
        val resumed = GuardEngine.reduce(paused, GuardEvent.Resume(now = t0 + minute)).state

        assertEquals(GuardEffect.ShowReasonTime, unlocked(resumed, t0 + 1 * minute).effect)
    }

    @Test
    fun `a quick pause shows the reason prompt when its minute ends`() {
        val quickPaused =
            GuardEngine
                .reduce(
                    GuardState(),
                    GuardEvent.Paused(now = t0, until = t0 + 1 * minute, promptOnPauseEnd = true),
                ).state

        assertEquals(GuardEffect.None, unlocked(quickPaused, t0 + 30_000).effect)
        assertEquals(GuardEffect.ShowReasonTime, unlocked(quickPaused, t0 + 1 * minute).effect)
    }

    @Test
    fun `a quick pause can be resumed early like a normal pause`() {
        val quickPaused =
            GuardEngine
                .reduce(
                    GuardState(),
                    GuardEvent.Paused(now = t0, until = t0 + 1 * minute, promptOnPauseEnd = true),
                ).state
        val resumed = GuardEngine.reduce(quickPaused, GuardEvent.Resume(now = t0 + 30_000)).state

        assertEquals(GuardEffect.ShowReasonTime, unlocked(resumed, t0 + 1 * minute).effect)
    }

    @Test
    fun `a quick pause session starts fresh after its prompt`() {
        val quickPaused =
            GuardEngine
                .reduce(
                    GuardState(),
                    GuardEvent.Paused(now = t0, until = t0 + 1 * minute, promptOnPauseEnd = true),
                ).state
        val started = GuardEngine.reduce(quickPaused, GuardEvent.Start("check the time", 5, t0)).state

        assertEquals("check the time", started.session!!.reason)
        assertEquals(5, started.session!!.requestedMinutes)
    }

    @Test
    fun `a quick pause then end clears state`() {
        val quickPaused =
            GuardEngine
                .reduce(
                    GuardState(),
                    GuardEvent.Paused(now = t0, until = t0 + 1 * minute, promptOnPauseEnd = true),
                ).state
        val ended = GuardEngine.reduce(quickPaused, GuardEvent.End).state

        assertNull(ended.session)
        assertNull(ended.completedSession)
    }

    @Test
    fun `screen-off with no session does nothing`() {
        val step = GuardEngine.reduce(GuardState(), GuardEvent.ScreenOff(t0))

        assertEquals(GuardEffect.None, step.effect)
    }

    @Test
    fun `screen-off keeps an overrun session for the next unlock`() {
        val expired = deadline(started(), t0 + 6 * minute).state
        val step = GuardEngine.reduce(expired, GuardEvent.ScreenOff(t0 + 6 * minute))

        assertEquals(expired.session, step.state.session)
        assertNull(step.state.completedSession)
        assertEquals(GuardEffect.None, step.effect)
    }

    @Test
    fun `screen-off keeps a live session running`() {
        val live = started()
        val step = GuardEngine.reduce(live, GuardEvent.ScreenOff(t0 + 2 * minute))

        assertEquals(live.session, step.state.session)
    }

    @Test
    fun `a session that runs out while the screen is off shows expiry on next unlock`() {
        val live = started()
        val off = GuardEngine.reduce(live, GuardEvent.ScreenOff(t0 + 2 * minute)).state

        val nextUnlock = unlocked(off, t0 + 7 * minute)
        assertEquals(GuardEffect.ShowExpiry, nextUnlock.effect)
        assertEquals(live.session, nextUnlock.state.session)
    }

    @Test
    fun `every unlock while overrun after screen-off still shows expiry`() {
        val expired = deadline(started(), t0 + 6 * minute).state
        val off = GuardEngine.reduce(expired, GuardEvent.ScreenOff(t0 + 6 * minute)).state
        val first = unlocked(off, t0 + 7 * minute)
        val offAgain = GuardEngine.reduce(first.state, GuardEvent.ScreenOff(t0 + 8 * minute)).state
        val second = unlocked(offAgain, t0 + 9 * minute)

        assertEquals(GuardEffect.ShowExpiry, first.effect)
        assertEquals(GuardEffect.ShowExpiry, second.effect)
        assertEquals(expired.session, second.state.session)
    }

    @Test
    fun `an overrun session can still be extended after screen-off and unlock`() {
        val expired = deadline(started(), t0 + 6 * minute).state
        val off = GuardEngine.reduce(expired, GuardEvent.ScreenOff(t0 + 6 * minute)).state
        val shown = unlocked(off, t0 + 7 * minute).state

        val step = GuardEngine.reduce(shown, GuardEvent.Extend(t0 + 7 * minute, minutes = 5, reason = "still writing the notes"))

        // Overrun extensions count from now, not from the old end: t0+7min + 5min.
        assertEquals(t0 + 12 * minute, step.state.session!!.endsAt)
    }

    @Test
    fun `ending a session clears the completed session`() {
        val withCompleted = GuardState(completedSession = Session(reason = "done", startedAt = t0, endsAt = t0 + 5 * minute))
        val step = GuardEngine.reduce(withCompleted, GuardEvent.End)

        assertNull(step.state.completedSession)
    }

    @Test
    fun `ending with no session or completed does nothing`() {
        val step = GuardEngine.reduce(GuardState(), GuardEvent.End)

        assertEquals(GuardEffect.None, step.effect)
    }

    @Test
    fun `extending with an out-of-range minute count is clamped`() {
        val huge = GuardEngine.reduce(started(), GuardEvent.Extend(t0, minutes = 999, reason = "one more lap right now"))
        assertEquals(t0 + 5 * minute + 180 * minute, huge.state.session!!.endsAt)

        val tiny = GuardEngine.reduce(started(), GuardEvent.Extend(t0, minutes = 0, reason = "one more lap right now"))
        assertEquals(t0 + 5 * minute + 1 * minute, tiny.state.session!!.endsAt)
    }

    @Test
    fun `extending a paused session is refused`() {
        val paused = GuardEngine.reduce(GuardState(), GuardEvent.Paused(now = t0, until = t0 + 15 * minute)).state
        val step = GuardEngine.reduce(paused, GuardEvent.Extend(t0 + minute, minutes = 5, reason = "one more lap right now"))

        assertEquals(paused, step.state)
        assertEquals(GuardEffect.None, step.effect)
    }

    @Test
    fun `completed session does not block a new start`() {
        val withCompleted = GuardState(completedSession = Session(reason = "done", startedAt = t0, endsAt = t0 + 5 * minute))
        val step = GuardEngine.reduce(withCompleted, GuardEvent.Start("new", 5, t0)).state

        assertEquals("new", step.session!!.reason)
        assertNull(step.completedSession)
    }

    @Test
    fun `started helper uses default minutes and no lock in`() {
        val state = started()

        assertEquals(5, state.session!!.requestedMinutes)
        assertEquals(false, state.session!!.lockIn)
    }

    @Test
    fun `started helper accepts custom minutes and lock in`() {
        val state = started(minutes = 30, lockIn = true)

        assertEquals(30, state.session!!.requestedMinutes)
        assertEquals(true, state.session!!.lockIn)
    }

    @Test
    fun `a paused session does not prompt on unlock`() {
        val paused =
            GuardEngine
                .reduce(GuardState(), GuardEvent.Paused(now = t0, until = t0 + 15 * minute))
                .state

        assertEquals(GuardEffect.None, unlocked(paused, t0 + 1 * minute).effect)
    }

    @Test
    fun `quick pause has promptOnPauseEnd true`() {
        val quickPaused =
            GuardEngine
                .reduce(
                    GuardState(),
                    GuardEvent.Paused(now = t0, until = t0 + 1 * minute, promptOnPauseEnd = true),
                ).state

        assertTrue(quickPaused.promptOnPauseEnd)
    }

    @Test
    fun `pausing a session freezes its remaining time`() {
        val running = GuardEngine.reduce(GuardState(), GuardEvent.Start("Email", 30, t0)).state
        // 5 minutes in, 25 remain. Pause for 10 minutes.
        val paused = GuardEngine.reduce(running, GuardEvent.Paused(now = t0 + 5 * minute, until = t0 + 15 * minute)).state
        val resumed = GuardEngine.reduce(paused, GuardEvent.Resume(now = t0 + 15 * minute)).state
        val atResume = t0 + 15 * minute

        assertEquals(25, resumed.session!!.remainingMinutes(atResume))
    }

    @Test
    fun `normal pause has promptOnPauseEnd false`() {
        val paused = GuardEngine.reduce(GuardState(), GuardEvent.Paused(now = t0, until = t0 + 15 * minute)).state

        assertFalse(paused.promptOnPauseEnd)
    }

    @Test
    fun `ending a pause early freezes only the actual paused duration`() {
        val running = GuardEngine.reduce(GuardState(), GuardEvent.Start("Email", 30, t0)).state
        val paused =
            GuardEngine
                .reduce(
                    running,
                    GuardEvent.Paused(now = t0 + 5 * minute, until = t0 + 20 * minute, reason = "coffee"),
                ).state

        val step = GuardEngine.reduce(paused, GuardEvent.Resume(now = t0 + 10 * minute))

        assertEquals(t0 + 35 * minute, step.state.session!!.endsAt)
        assertEquals(25, step.state.session!!.remainingMinutes(t0 + 10 * minute))
        assertEquals(5, step.pauseEnded!!.pausedMinutes)
        assertEquals("coffee", step.pauseEnded!!.reason)
        assertEquals(true, step.pauseEnded!!.recordReflection)
    }

    @Test
    fun `a pause that runs its full length reports the planned duration even when the wake is late`() {
        val running = GuardEngine.reduce(GuardState(), GuardEvent.Start("Email", 30, t0)).state
        val paused =
            GuardEngine
                .reduce(
                    running,
                    GuardEvent.Paused(now = t0 + 5 * minute, until = t0 + 15 * minute, reason = "coffee"),
                ).state

        val step = GuardEngine.reduce(paused, GuardEvent.DeadlineReached(t0 + 25 * minute))

        assertEquals(t0 + 40 * minute, step.state.session!!.endsAt)
        assertEquals(15, step.state.session!!.remainingMinutes(t0 + 25 * minute))
        assertEquals(10, step.pauseEnded!!.pausedMinutes)
        assertEquals("coffee", step.pauseEnded!!.reason)
    }
}
