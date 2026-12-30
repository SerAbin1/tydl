package io.github.serabin1.tydl.guard

import io.github.serabin1.tydl.data.TydlSettings
import io.github.serabin1.tydl.domain.GuardEvent
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SessionSoundPlayerTest {
    @Test
    fun `sound on by default plays once per episode`() {
        val settings = TydlSettings(sessionEndSoundEnabled = true)
        assertTrue(SessionSoundPlayer.shouldPlay(settings, alreadySounded = false))
        assertFalse(SessionSoundPlayer.shouldPlay(settings, alreadySounded = true))
    }

    @Test
    fun `sound disabled never plays`() {
        val settings = TydlSettings(sessionEndSoundEnabled = false)
        assertFalse(SessionSoundPlayer.shouldPlay(settings, alreadySounded = false))
        assertFalse(SessionSoundPlayer.shouldPlay(settings, alreadySounded = true))
    }

    @Test
    fun `new session resets the episode so it can clang again`() {
        val settings = TydlSettings(sessionEndSoundEnabled = true)
        // First expiry of the episode clangs.
        assertTrue(SessionSoundPlayer.shouldPlay(settings, alreadySounded = false))
        // Subsequent expiries in the same episode stay silent.
        assertFalse(SessionSoundPlayer.shouldPlay(settings, alreadySounded = true))
        // A new session resets the episode: clang again.
        assertTrue(SessionSoundPlayer.shouldPlay(settings, alreadySounded = false))
    }

    @Test
    fun `starting a session opens a new expiry episode`() {
        assertTrue(SessionSoundPlayer.startsNewExpiryEpisode(GuardEvent.Start(reason = "x", minutes = 5, now = 0L)))
    }

    @Test
    fun `extending re-arms the clang for the new deadline`() {
        assertTrue(SessionSoundPlayer.startsNewExpiryEpisode(GuardEvent.Extend(now = 0L, minutes = 3)))
    }

    @Test
    fun `other events do not reset the sounded episode`() {
        assertFalse(SessionSoundPlayer.startsNewExpiryEpisode(GuardEvent.Unlocked(now = 0L)))
        assertFalse(SessionSoundPlayer.startsNewExpiryEpisode(GuardEvent.DeadlineReached(now = 0L)))
        assertFalse(SessionSoundPlayer.startsNewExpiryEpisode(GuardEvent.ScreenOff(now = 0L)))
        assertFalse(SessionSoundPlayer.startsNewExpiryEpisode(GuardEvent.End))
        assertFalse(SessionSoundPlayer.startsNewExpiryEpisode(GuardEvent.EndEarly))
        assertFalse(SessionSoundPlayer.startsNewExpiryEpisode(GuardEvent.Resume(0)))
        assertFalse(SessionSoundPlayer.startsNewExpiryEpisode(GuardEvent.Paused(now = 0, until = 60_000L)))
    }
}
