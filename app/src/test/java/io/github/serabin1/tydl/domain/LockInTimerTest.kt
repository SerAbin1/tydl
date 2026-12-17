package io.github.serabin1.tydl.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class LockInTimerTest {

    private val t0 = 1_000_000L
    private val minute = 60_000L

    @Test
    fun `a fresh lock-in session shows its full clock and is not finished`() {
        val session = Session.start(reason = "Email", minutes = 60, now = t0, lockIn = true)

        val timer = LockInTimer.of(session, t0)

        assertEquals("60:00", timer.clock)
        assertFalse(timer.finished)
    }

    @Test
    fun `the clock follows the session end at second resolution`() {
        val session = Session.start(reason = "Email", minutes = 5, now = t0, lockIn = true)

        val timer = LockInTimer.of(session, t0 + 30_000)

        assertEquals("04:30", timer.clock)
        assertFalse(timer.finished)
    }

    @Test
    fun `the last whole second is still shown before finishing`() {
        val session = Session.start(reason = "Email", minutes = 1, now = t0, lockIn = true)

        val timer = LockInTimer.of(session, t0 + minute - 1_000)

        assertEquals("00:01", timer.clock)
        assertFalse(timer.finished)
    }

    @Test
    fun `at the end the clock reads zero and the countdown is finished`() {
        val session = Session.start(reason = "Email", minutes = 5, now = t0, lockIn = true)

        val timer = LockInTimer.of(session, session.endsAt)

        assertEquals("00:00", timer.clock)
        assertTrue(timer.finished)
    }

    @Test
    fun `a past end clamps to zero instead of showing negative time`() {
        val session = Session.start(reason = "Email", minutes = 5, now = t0, lockIn = true)

        val timer = LockInTimer.of(session, session.endsAt + minute)

        assertEquals("00:00", timer.clock)
        assertTrue(timer.finished)
    }
}