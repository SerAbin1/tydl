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
    fun `a lock-in start grants the requested minutes and flags the session`() {
        val session = Session.start(reason = "Email", minutes = 60, now = t0, lockIn = true)

        assertEquals(true, session.lockIn)
        assertEquals(60, session.requestedMinutes)
        assertEquals(t0 + 60 * minute, session.endsAt)
    }

    @Test
    fun `session is not overrun one millisecond before its end`() {
        val session = Session.start("Email", 5, t0)

        assertFalse(session.isOverrun(session.endsAt - 1))
    }

    @Test
    fun `session is overrun exactly at its end`() {
        val session = Session.start("Email", 5, t0)

        assertTrue(session.isOverrun(session.endsAt))
    }

    @Test
    fun `extending a live session adds time from the original end`() {
        val session = Session.start("Email", 5, t0)

        val extended = session.extend(now = t0 + 2 * minute)

        assertEquals(session.endsAt + 5 * minute, extended.endsAt)
        assertEquals(1, extended.extensionsUsed)
    }

    @Test
    fun `extending an overrun session adds time from now, not from the stale end`() {
        val session = Session.start("Email", 5, t0)
        val now = t0 + 30 * minute

        val extended = session.extend(now = now)

        assertEquals(now + 5 * minute, extended.endsAt)
    }

    @Test
    fun `a session allows two extensions`() {
        val twice = Session.start("Email", 5, t0)
            .extend(t0)
            .extend(t0)

        assertFalse(twice.canExtend())
        assertEquals(2, twice.extensionsUsed)
    }

    @Test
    fun `extending past the cap is refused without changing the end`() {
        val maxed = Session.start("Email", 5, t0).extend(t0).extend(t0)

        val attempted = maxed.extend(t0 + minute)

        assertEquals(maxed, attempted)
    }

    @Test
    fun `start clamps requested minutes into the supported range`() {
        assertEquals(Session.MIN_MINUTES, Session.start("Email", 0, t0).requestedMinutes)
        assertEquals(Session.MAX_MINUTES_PER_GRANT, Session.start("Email", 999, t0).requestedMinutes)
    }

    @Test
    fun `remaining seconds count down at second resolution`() {
        val session = Session.start("Email", 5, t0)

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
        assertEquals("60:00", Session.formatClock(60 * 60))
    }

    @Test
    fun `a break session is recognised by its prefix case-insensitively`() {
        assertEquals(true, Session.start("Break: rest", 5, t0).isBreakSession)
        assertEquals(true, Session.start("break: rest", 5, t0).isBreakSession)
        assertEquals(false, Session.start("Breakfast prep", 5, t0).isBreakSession)
        assertEquals(false, Session.start("Email", 5, t0).isBreakSession)
    }

    @Test
    fun `remaining minutes floor to whole minutes and clamp at zero`() {
        val session = Session.start("Email", 5, t0)

        assertEquals(5, session.remainingMinutes(t0))
        assertEquals(4, session.remainingMinutes(t0 + 30_000)) // 4.5 min left floors to 4
        assertEquals(0, session.remainingMinutes(session.endsAt))
        assertEquals(0, session.remainingMinutes(session.endsAt + minute))
    }

    @Test
    fun `elapsed minutes floor and never go negative before the start`() {
        val session = Session.start("Email", 5, t0)

        assertEquals(0, session.elapsedMinutes(t0))
        assertEquals(1, session.elapsedMinutes(t0 + 90_000))
        assertEquals(0, session.elapsedMinutes(t0 - minute))
    }

    @Test
    fun `extend honours custom minutes and clamps them into the grant range`() {
        val session = Session.start("Email", 5, t0)

        assertEquals(t0 + 35 * minute, session.extend(t0, minutes = 30).endsAt)
        assertEquals(t0 + 185 * minute, session.extend(t0, minutes = 999).endsAt) // clamped to 180
        assertEquals(t0 + 6 * minute, session.extend(t0, minutes = 0).endsAt) // clamped to 1
    }

    @Test
    fun `promptMinutes rejects surrounding whitespace overflow and negatives`() {
        // toIntOrNull does not trim: padded input is rejected as typed.
        assertNull(Session.promptMinutes(" 30"))
        assertNull(Session.promptMinutes("30 "))
        assertNull(Session.promptMinutes("-5"))
        assertNull(Session.promptMinutes("999999999999")) // int overflow -> null
        assertEquals(30, Session.promptMinutes("+30"))
    }

    @Test
    fun `formatClock clamps negative seconds to zero`() {
        assertEquals("00:00", Session.formatClock(-90))
    }

    @Test
    fun `formatClock uses ASCII digits regardless of the default locale`() {
        val previous = Locale.getDefault()
        try {
            // Arabic-Indic digits: a locale-sensitive format would render "٦٠:٠٠".
            Locale.setDefault(Locale.forLanguageTag("ar-EG"))
            assertEquals("60:00", Session.formatClock(60 * 60))
        } finally {
            Locale.setDefault(previous)
        }
    }
}
