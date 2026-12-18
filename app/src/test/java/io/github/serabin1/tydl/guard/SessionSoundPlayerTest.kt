package io.github.serabin1.tydl.guard

import io.github.serabin1.tydl.data.TydlSettings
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
}
