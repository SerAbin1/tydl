package io.github.serabin1.tydl.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Locale

class SessionTest {
    private val t0 = 1_000_000L
    private val minute = 60_000L

    @Test
    fun `start grants the requested minutes from now`() {
        val session = Session.start(reason = "Email", minutes = 5, now = t0)

        assertEquals("Email", session.reason)
        assertEquals(t0, session.startedAt)
        assertEquals(t0 + 5 * minute, session.endsAt)
        assertEquals(5, session.requestedMinutes)
        assertEquals(0, session.extensionsUsed)
        assertEquals(false, session.lockIn)
    }

    @Test
    fun `start captures the leisure rate the session started with`() {
        val session =
            Session.start(
                reason = "Email",
                minutes = 5,
                now = t0,
                leisureRatePercent = 50,
            )

        assertEquals(50, session.leisureRatePercent)
    }

    @Test
    fun `start clamps the captured leisure rate into the supported range`() {
        assertEquals(0, Session.start("Email", 5, t0, leisureRatePercent = -1).leisureRatePercent)
        assertEquals(200, Session.start("Email", 5, t0, leisureRatePercent = 999).leisureRatePercent)
    }

    @Test
    fun `a lock-in start grants the requested minutes and flags the session`() {
        val session = Session.start(reason = "Email", minutes = 60, now = t0, lockIn = true)

        assertEquals(true, session.lockIn)
        assertEquals(60, session.requestedMinutes)
        assertEquals(t0 + 60 * minute, session.endsAt)
    }

    @Test
    fun `session is not overrun one millisecond before its end`() {
        val session = Session.start(reason = "Email", minutes = 5, now = t0)

        assertFalse(session.isOverrun(session.endsAt - 1))
    }

    @Test
    fun `session is overrun exactly at its end`() {
        val session = Session.start(reason = "Email", minutes = 5, now = t0)

        assertTrue(session.isOverrun(session.endsAt))
    }

    @Test
    fun `extending a live session adds time from the original end`() {
        val session = Session.start(reason = "Email", minutes = 5, now = t0)

        val extended = session.extend(now = t0 + 2 * minute, minutes = 5)

        assertEquals(session.endsAt + 5 * minute, extended.endsAt)
        assertEquals(1, extended.extensionsUsed)
    }

    @Test
    fun `extending an overrun session adds time from now, not from the stale end`() {
        val session = Session.start(reason = "Email", minutes = 5, now = t0)
        val now = t0 + 30 * minute

        val extended = session.extend(now = now, minutes = 5)

        assertEquals(now + 5 * minute, extended.endsAt)
    }

    @Test
    fun `a session allows two extensions`() {
        val twice =
            Session
                .start(reason = "Email", minutes = 5, now = t0)
                .extend(t0, 5)
                .extend(t0, 5)

        assertFalse(twice.canExtend())
        assertEquals(2, twice.extensionsUsed)
    }

    @Test
    fun `extending past the cap is refused without changing the end`() {
        val maxed = Session.start(reason = "Email", minutes = 5, now = t0).extend(t0, 5).extend(t0, 5)

        val attempted = maxed.extend(t0 + minute, 5)

        assertEquals(maxed, attempted)
    }

    @Test
    fun `start clamps requested minutes into the supported range`() {
        assertEquals(Session.MIN_MINUTES, Session.start(reason = "Email", minutes = 0, now = t0).requestedMinutes)
        assertEquals(Session.MAX_MINUTES_PER_GRANT, Session.start(reason = "Email", minutes = 999, now = t0).requestedMinutes)
    }

    @Test
    fun `extend clamps requested minutes into the supported range`() {
        val session = Session.start(reason = "Email", minutes = 5, now = t0)

        val huge = session.extend(t0, minutes = 999)
        assertEquals(t0 + 5 * minute + Session.MAX_MINUTES_PER_GRANT * minute, huge.endsAt)

        val tiny = session.extend(t0, minutes = 0)
        assertEquals(t0 + 5 * minute + Session.MIN_MINUTES * minute, tiny.endsAt)
    }

    @Test
    fun `remaining seconds count down at second resolution`() {
        val session = Session.start(reason = "Email", minutes = 5, now = t0)

        assertEquals(300L, session.remainingSeconds(t0))
        assertEquals(270L, session.remainingSeconds(t0 + 30_000))
        assertEquals(0L, session.remainingSeconds(session.endsAt))
        assertEquals(0L, session.remainingSeconds(session.endsAt + 60_000))
    }

    @Test
    fun `promptMinutes accepts minutes inside the grant range`() {
        assertEquals(Session.MIN_MINUTES, Session.promptMinutes(Session.MIN_MINUTES.toString()))
        assertEquals(30, Session.promptMinutes("30"))
        assertEquals(Session.MAX_MINUTES_PER_GRANT, Session.promptMinutes(Session.MAX_MINUTES_PER_GRANT.toString()))
    }

    @Test
    fun `promptMinutes rejects blank, non-numeric, and out-of-range minutes`() {
        assertNull(Session.promptMinutes(""))
        assertNull(Session.promptMinutes("abc"))
        assertNull(Session.promptMinutes("0"))
        assertNull(Session.promptMinutes((Session.MAX_MINUTES_PER_GRANT + 1).toString()))
    }

    @Test
    fun `formatClock renders minutes and seconds`() {
        assertEquals("00:00", Session.formatClock(0))
        assertEquals("00:59", Session.formatClock(59))
        assertEquals("59:59", Session.formatClock(59 * 60 + 59))
    }

    @Test
    fun `a break session is identified by the prefix`() {
        assertTrue(Session("Break: coffee", t0, t0 + minute).isBreakSession)
        assertTrue(Session("BREAK: lunch", t0, t0 + minute).isBreakSession)
        assertFalse(Session("Email", t0, t0 + minute).isBreakSession)
    }

    @Test
    fun `canExtend uses configurable maxExtensions`() {
        val session = Session("Email", t0, t0 + 5 * minute, extensionsUsed = 1)
        assertTrue(session.canExtend(maxExtensions = 2))
        assertFalse(session.canExtend(maxExtensions = 1))
    }

    @Test
    fun `pausing freezes remaining and elapsed time until resumed`() {
        val paused = Session.start(reason = "Email", minutes = 30, now = t0).paused(t0 + 5 * minute)

        assertEquals(25, paused.remainingMinutes(t0 + 50 * minute))
        assertEquals(5, paused.elapsedMinutes(t0 + 50 * minute))

        val resumed = paused.resumed(t0 + 15 * minute)
        assertEquals(t0 + 40 * minute, resumed.endsAt)
        assertEquals(10 * minute, resumed.pausedMs)
        assertEquals(25, resumed.remainingMinutes(t0 + 15 * minute))
        assertEquals(5, resumed.elapsedMinutes(t0 + 15 * minute))
    }
}
