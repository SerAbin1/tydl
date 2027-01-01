package io.github.serabin1.tydl.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SessionSoundMomentTest {
    private val t0 = 1_000_000L

    @Test
    fun `every moment round-trips through its storage key`() {
        for (moment in SessionSoundMoment.entries) {
            assertEquals(moment, SessionSoundMoment.fromKey(moment.key))
        }
    }

    @Test
    fun `unknown or missing key has no moment`() {
        assertNull(SessionSoundMoment.fromKey(null))
        assertNull(SessionSoundMoment.fromKey(""))
        assertNull(SessionSoundMoment.fromKey("bogus"))
    }

    @Test
    fun `all moments have distinct keys and non-blank labels`() {
        val keys = SessionSoundMoment.entries.map { it.key }
        assertEquals(keys.size, keys.toSet().size)
        SessionSoundMoment.entries.forEach { assertTrue(it.label.isNotBlank()) }
    }

    @Test
    fun `lock-in takes precedence over break and focus`() {
        assertEquals(
            SessionSoundMoment.LOCK_IN_END,
            SessionSoundMoment.forSession(Session.start("Email", 5, t0, lockIn = true)),
        )
        assertEquals(
            SessionSoundMoment.LOCK_IN_END,
            SessionSoundMoment.forSession(Session.start("Break: rest", 5, t0, lockIn = true)),
        )
    }

    @Test
    fun `taskless break sessions use the leisure moment`() {
        assertEquals(
            SessionSoundMoment.LEISURE_BREAK_END,
            SessionSoundMoment.forSession(Session.start("Break: rest", 5, t0)),
        )
    }

    @Test
    fun `task-backed sessions use the focus moment`() {
        assertEquals(
            SessionSoundMoment.FOCUS_SESSION_END,
            SessionSoundMoment.forSession(Session.start("Email", 5, t0)),
        )
    }

    @Test
    fun `pause end moments split on whether a session is live`() {
        assertEquals(SessionSoundMoment.PAUSE_END_NO_SESSION, SessionSoundMoment.forPauseEnd(withSession = false))
        assertEquals(SessionSoundMoment.PAUSE_END_WITH_SESSION, SessionSoundMoment.forPauseEnd(withSession = true))
    }

    @Test
    fun `sound settings default off with the default sound`() {
        val setting = SessionSoundSetting()
        assertFalse(setting.enabled)
        assertEquals(SessionEndSound.DEFAULT, setting.sound)
    }
}
